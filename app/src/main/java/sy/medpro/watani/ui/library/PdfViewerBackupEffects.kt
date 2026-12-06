package sy.medpro.watani.ui.library

// Reader backup + named-bookmark + highlight-load effects, split
// out of PdfViewerEffects.kt (1.2.75): these nine functions live
// here so the effects file stays under detekt's TooManyFunctions
// cap. Same package, same behaviour - only the file changed.

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import sy.medpro.watani.data.PdfTextEngine

/** (1.2.75, P1-1) Debounce between a highlight/bookmark change
 * and its backup upload — the fingerprint check inside the sync
 * makes no-change triggers no-ops, so this only paces real ones. */
private const val READER_BACKUP_DEBOUNCE_MS = 15_000L

/** (1.2.75, P1-1) The exact JSON of the last successfully
 * uploaded backup document — the upload fingerprint. */
private const val READER_BACKUP_LAST_JSON_KEY = "reader_backup_last_json"

internal fun PdfOpenScope.loadTextHighlightsOnOpen() {
    try {
        // Length-aware key first (1.2.50); the legacy
        // bare-name key is read once and migrated
        // forward by the save below, so existing
        // highlights survive the key change.
        val bookName = pdfFile.nameWithoutExtension
        val newKey = ReaderMarkingKeys.textHighlightsKey(
            bookName, pdfFile.length()
        )
        val legacyKey = ReaderMarkingKeys.legacyTextHighlightsKey(bookName)
        val stored = prefs.getString(newKey, null)
        val legacy = if (stored == null) {
            prefs.getString(legacyKey, null)
        } else {
            null
        }
        (stored ?: legacy)?.let {
            textHighlights = textHighlightAdapter?.fromJson(it) ?: emptyList()
        }
        if (legacy != null && textHighlights.isNotEmpty()) {
            saveTextHighlights()
        }
        // (1.2.75, P0-4) Colour migration: highlights stored
        // before the colour + note fields carry null for both. A
        // null colour already draws as the default, and a null
        // note legitimately means «no note» — only the colour is
        // normalized here, once, so the backup payload and the
        // export always see the explicit colour, and the
        // migration never runs again for this book.
        if (textHighlights.any { it.color == null }) {
            textHighlights = textHighlights.map { th ->
                th.copy(color = HighlightColor.keyOrDefault(th.color))
            }
            saveTextHighlights()
        }
    } catch (_: Exception) {
        // Corrupt text-highlight JSON must never block opening the book.
    }
}

/** Named bookmarks (1.2.75, P2-5): same length-aware key family
 * as the text highlights, so a re-downloaded booklet never
 * inherits another file's named bookmarks. A corrupt payload
 * degrades to an empty list, like every other reader payload. */
internal fun namedBookmarksKey(nameWithoutExtension: String, fileLength: Long): String =
    "namedbookmarks_${nameWithoutExtension}_$fileLength"

internal fun PdfOpenScope.loadNamedBookmarksOnOpen() {
    try {
        val key = namedBookmarksKey(
            pdfFile.nameWithoutExtension, pdfFile.length()
        )
        namedBookmarks = prefs.getString(key, null)?.let {
            namedBookmarkAdapter?.fromJson(it)
        } ?: emptyList()
    } catch (_: Exception) {
        namedBookmarks = emptyList()
    }
}

/** Persists the named bookmarks of this book (1.2.75, P2-5). */
internal fun PdfReaderScope.saveNamedBookmarks() {
    val adapter = namedBookmarkAdapter ?: return
    runCatching {
        prefs.edit().putString(
            namedBookmarksKey(
                pdfFile.nameWithoutExtension, pdfFile.length()
            ),
            adapter.toJson(namedBookmarks)
        ).apply()
    }
}

/** Loads the book's clickable links once the text layer is
 * ready (1.2.75, P2-6): a single background PDFBox walk, off the
 * main thread, stored in scope for the tap handler. A failure
 * yields an empty list — links are a convenience, never a reason
 * to fail the book. */
@Composable
internal fun PdfReaderScope.PdfLinksEffect() {
    LaunchedEffect(textLayerState, totalPages) {
        if (textLayerState == TextLayerState.READY && totalPages > 0 && pdfLinks.isEmpty()) {
            pdfLinks = PdfTextEngine.extractLinks(context, pdfFile)
        }
    }
}

/**
 * Reader backup sync (1.2.75, P1-1): the student's highlights,
 * named + quick bookmarks and reading positions, per book, as one
 * versioned document on the gateway (PUT/GET /v1/reader/backup —
 * the student's own data, signed-in users only, no activation
 * gate, like /v1/user/me).
 *
 * Safety rules, mirroring the progress sync's «never overwrite
 * with less» discipline:
 * - the upload only fires when the local document actually changed
 *   since the last successful upload (fingerprint = the exact JSON
 *   string), so idle opens cost no network;
 * - the download is ADDITIVE: a remote book is restored only when
 *   this device has nothing for that book yet — a phone that
 *   already has highlights never has them overwritten by an older
 *   cloud copy, and a fresh phone restores everything;
 * - every failure is silent and best-effort: local data is the
 *   source of truth, the next trigger retries.
 */
@Composable
internal fun PdfReaderScope.PdfReaderBackupEffect() {
    // Once per open: download first (additive restore), then
    // upload the merged state when it differs.
    LaunchedEffect(totalPages) {
        if (totalPages > 0) syncReaderBackup(downloadFirst = true)
    }
    // Debounced upload after highlight/bookmark changes: the
    // fingerprint check inside makes no-change triggers no-ops.
    LaunchedEffect(textHighlights, namedBookmarks) {
        kotlinx.coroutines.delay(READER_BACKUP_DEBOUNCE_MS)
        syncReaderBackup(downloadFirst = false)
    }
}

/** One backup round-trip (download-first or upload-only). */
internal suspend fun PdfReaderScope.syncReaderBackup(downloadFirst: Boolean) {
    val user = try {
        com.google.firebase.auth.FirebaseAuth.getInstance().currentUser
    } catch (_: Exception) {
        null
    } ?: return
    try {
        if (downloadFirst) {
            val remoteJson = sy.medpro.watani.data.WorkerActivationApi.getReaderBackup(user)
            val remote = remoteJson?.let { ReaderBackupCodec.fromJson(it) }
            if (remote != null) restoreReaderBackupAdditive(remote)
        }
        val doc = collectReaderBackup()
        val json = ReaderBackupCodec.toJson(doc)
        val lastJson = runCatching {
            prefs.getString(READER_BACKUP_LAST_JSON_KEY, null)
        }.getOrNull()
        if (json != lastJson) {
            val ok = sy.medpro.watani.data.WorkerActivationApi.putReaderBackup(user, json)
            if (ok) {
                runCatching {
                    prefs.edit().putString(READER_BACKUP_LAST_JSON_KEY, json).apply()
                }
            }
        }
    } catch (_: Exception) {
        // Silent best-effort: the next trigger retries.
    }
}

/** Builds the backup document from this device's reader prefs:
 * every book that has highlights, bookmarks or a saved position.
 * Corrupt entries are skipped, never fatal. */
internal fun PdfReaderScope.collectReaderBackup(): ReaderBackupCodec.BackupDoc {
    val books = LinkedHashMap<String, ReaderBackupCodec.BackupBook>()
    val all = runCatching { prefs.all }.getOrNull().orEmpty()
    for ((prefKey, value) in all) {
        val raw = value as? String ?: continue
        applyBackupPrefEntry(prefKey, raw, books)
    }
    // The open book's live state is fresher than its prefs row
    // (saves are debounced through the same prefs, but the in-memory
    // list is the newest truth while the reader is open).
    val currentKey = ReaderMarkingKeys.textHighlightsKey(
        pdfFile.nameWithoutExtension, pdfFile.length()
    ).removePrefix("texthighlights_")
    val current = books[currentKey]
    if (current != null || textHighlights.isNotEmpty() || namedBookmarks.isNotEmpty()) {
        val prev = current ?: ReaderBackupCodec.BackupBook(
            key = currentKey,
            name = pdfFile.nameWithoutExtension,
            fileLength = pdfFile.length(),
            highlights = emptyList(),
            bookmarks = emptyList(),
            namedBookmarks = emptyList(),
            lastPage = 0,
            totalPages = 0
        )
        books[currentKey] = prev.copy(
            highlights = textHighlights,
            namedBookmarks = namedBookmarks,
            lastPage = currentPage,
            totalPages = totalPages
        )
    }
    return ReaderBackupCodec.BackupDoc(
        version = ReaderBackupCodec.VERSION,
        updatedAt = System.currentTimeMillis(),
        books = books.values.toList()
    )
}

/** Additive restore: a remote book lands only when this device
 * has nothing for that book yet (no highlights, no bookmarks, no
 * saved position). The open book's live state refreshes too, so a
 * fresh phone shows its restored highlights immediately. */
internal fun PdfReaderScope.restoreReaderBackupAdditive(remote: ReaderBackupCodec.BackupDoc) {
    val currentKey = ReaderMarkingKeys.textHighlightsKey(
        pdfFile.nameWithoutExtension, pdfFile.length()
    ).removePrefix("texthighlights_")
    for (book in remote.books) {
        restoreBackupBook(book, currentKey)
    }
}
