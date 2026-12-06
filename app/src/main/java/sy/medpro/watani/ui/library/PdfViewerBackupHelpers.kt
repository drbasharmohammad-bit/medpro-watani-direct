package sy.medpro.watani.ui.library

// Reader-backup collect/restore helpers, split out of
// PdfViewerBackupEffects.kt (1.2.75): the per-book and per-row
// helpers live here so the backup-effects file stays under
// detekt's TooManyFunctions cap. Same package, same behaviour -
// only the file changed.


/** One book's backup row, created on first sight: the key's
 * trailing `_length` suffix (when present) gives the file name and
 * length, so a re-downloaded booklet never inherits another
 * file's highlights. */
internal fun backupBookFor(
    books: MutableMap<String, ReaderBackupCodec.BackupBook>,
    key: String
): ReaderBackupCodec.BackupBook {
    return books.getOrPut(key) {
        val lastUnder = key.lastIndexOf('_')
        val hasLengthSuffix = lastUnder > 0 &&
            key.substring(lastUnder + 1).isNotEmpty() &&
            key.substring(lastUnder + 1).all { it.isDigit() }
        val name = if (hasLengthSuffix) key.substring(0, lastUnder) else key
        val length = if (hasLengthSuffix) key.substring(lastUnder + 1).toLong() else 0L
        ReaderBackupCodec.BackupBook(
            key = key,
            name = name,
            fileLength = length,
            highlights = emptyList(),
            bookmarks = emptyList(),
            namedBookmarks = emptyList(),
            lastPage = 0,
            totalPages = 0
        )
    }
}

/** Folds one SharedPreferences row into [books]: a highlights,
 * named-bookmarks, bookmarks or last-page row updates its book's
 * copy; any other key is ignored. */
internal fun PdfReaderScope.applyBackupPrefEntry(
    prefKey: String,
    raw: String,
    books: MutableMap<String, ReaderBackupCodec.BackupBook>
) {
    when {
        prefKey.startsWith("texthighlights_") -> {
            val key = prefKey.removePrefix("texthighlights_")
            val list = runCatching { textHighlightAdapter?.fromJson(raw) }.getOrNull().orEmpty()
            val prev = backupBookFor(books, key)
            books[key] = prev.copy(highlights = list)
        }
        prefKey.startsWith("namedbookmarks_") -> {
            val key = prefKey.removePrefix("namedbookmarks_")
            val list = runCatching { namedBookmarkAdapter?.fromJson(raw) }.getOrNull().orEmpty()
            val prev = backupBookFor(books, key)
            books[key] = prev.copy(namedBookmarks = list)
        }
        prefKey.startsWith("bookmarks_") -> {
            val key = prefKey.removePrefix("bookmarks_")
            val list = runCatching {
                org.json.JSONArray(raw).let { arr ->
                    (0 until arr.length()).map { arr.optInt(it) }
                }
            }.getOrNull().orEmpty()
            val prev = backupBookFor(books, key)
            books[key] = prev.copy(bookmarks = list)
        }
        prefKey.startsWith("last_page_") -> {
            val key = prefKey.removePrefix("last_page_")
            val page = raw.toIntOrNull() ?: return
            val prev = backupBookFor(books, key)
            books[key] = prev.copy(lastPage = page)
        }
    }
}

/** Restores one remote book additively: it lands only when this
 * device has nothing for that book yet, and the open book itself
 * adopts the restored highlights into its live state (its prefs
 * row was empty, so the open effect loaded nothing for it). */
internal fun PdfReaderScope.restoreBackupBook(
    book: ReaderBackupCodec.BackupBook,
    currentKey: String
) {
    if (hasLocalBackup(book)) return
    writeBackupBookToPrefs(book)
    // The open book itself: adopt the restored highlights into
    // the live state (its prefs row was empty, so the open
    // effect loaded nothing for it).
    adoptRestoredBookIntoLiveState(book, currentKey)
}

/** Whether this device already holds anything for [book]:
 * any highlights, named-bookmarks, bookmarks or last-page
 * row means the restore must not overwrite local state
 * (split out of [restoreBackupBook], 1.2.75 detekt cure). */
internal fun PdfReaderScope.hasLocalBackup(book: ReaderBackupCodec.BackupBook): Boolean {
    return runCatching {
        prefs.getString("texthighlights_${book.key}", null) != null ||
            prefs.getString("namedbookmarks_${book.key}", null) != null ||
            prefs.getString("bookmarks_${book.key}", null) != null ||
            prefs.contains("last_page_${book.key}")
    }.getOrNull() ?: false
}

/** Writes one restored book's rows into SharedPreferences
 * (split out of [restoreBackupBook], 1.2.75 detekt cure):
 * only the non-empty collections are written, and the
 * last page is clamped inside the book's page range. */
internal fun PdfReaderScope.writeBackupBookToPrefs(book: ReaderBackupCodec.BackupBook) {
    runCatching {
        val editor = prefs.edit()
        val highlightAdapter = textHighlightAdapter
        val namedAdapter = namedBookmarkAdapter
        if (book.highlights.isNotEmpty() && highlightAdapter != null) {
            editor.putString("texthighlights_${book.key}", highlightAdapter.toJson(book.highlights))
        }
        if (book.namedBookmarks.isNotEmpty() && namedAdapter != null) {
            editor.putString("namedbookmarks_${book.key}", namedAdapter.toJson(book.namedBookmarks))
        }
        if (book.bookmarks.isNotEmpty()) {
            editor.putString(
                "bookmarks_${book.key}",
                org.json.JSONArray(book.bookmarks).toString()
            )
        }
        if (book.totalPages > 0) {
            editor.putInt("last_page_${book.key}", book.lastPage.coerceIn(0, book.totalPages - 1))
        }
        editor.apply()
    }
}

/** Adopts a restored book into the open book's live state
 * (split out of [restoreBackupBook], 1.2.75 detekt cure):
 * only when this IS the open book, and only the lists the
 * live state still has empty. */
internal fun PdfReaderScope.adoptRestoredBookIntoLiveState(
    book: ReaderBackupCodec.BackupBook,
    currentKey: String
) {
    if (book.key == currentKey) {
        if (textHighlights.isEmpty() && book.highlights.isNotEmpty()) {
            textHighlights = book.highlights
        }
        if (namedBookmarks.isEmpty() && book.namedBookmarks.isNotEmpty()) {
            namedBookmarks = book.namedBookmarks
        }
    }
}
