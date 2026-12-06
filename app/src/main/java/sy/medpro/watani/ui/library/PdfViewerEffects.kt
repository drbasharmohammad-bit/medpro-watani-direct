package sy.medpro.watani.ui.library

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.geometry.Offset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import sy.medpro.watani.data.PdfTextEngine
import sy.medpro.watani.data.PdfiumTextEngine
import kotlin.math.abs

/** (1.2.75, P1-1) Debounce between a highlight/bookmark change
 * and its backup upload — the fingerprint check inside the sync
 * makes no-change triggers no-ops, so this only paces real ones. */
private const val READER_BACKUP_DEBOUNCE_MS = 15_000L

/** (1.2.75, P1-1) The exact JSON of the last successfully
 * uploaded backup document — the upload fingerprint. */
private const val READER_BACKUP_LAST_JSON_KEY = "reader_backup_last_json"

// D16-G: reader effects moved verbatim from PdfViewerScreen
// (Wave 5 / D-16); see PdfViewerBundles.kt.

// Catch convention (docs/CATCH_CONVENTION.md §1.1): documented keep — see CLUSTER2 disposition plan. S9/T18: uid read
// fails to the same "" as signed-out (reading-progress prefs only); the open failure sets a visible error state.
// (This body moved out of PdfViewerScreen in D16-G, whose function-level §1.1 cover no longer reaches it.)
@Suppress("SwallowedException", "TooGenericExceptionCaught")
@Composable
internal fun PdfOpenScope.PdfBookOpenEffect() {
    // (1.2.75, P1-7) The open re-runs on a password retry: the
    // attempt count is the effect key, and the open lambda reads
    // the current password through the scope getter.
    val passwordAttempt = getPasswordAttempt()
    LaunchedEffect(pdfFile, passwordAttempt) {
        withContext(renderDispatcher) {
            try {
                loadBookmarks()
                // Legacy freehand strokes + shape/text annotations
                // (1.2.38): PARSED and deliberately DISCARDED — the
                // modes are deleted, the payloads are never rendered
                // or mutated, and a corrupt payload still never
                // blocks opening the book. Text highlights below are
                // untouched by this: they load and save as before.
                runCatching {
                    prefs.getString("highlights_${pdfFile.nameWithoutExtension}", null)?.let {
                        highlightAdapter?.fromJson(it)
                    }
                }
                runCatching {
                    prefs.getString("annotations_${pdfFile.nameWithoutExtension}", null)?.let {
                        annotationAdapter?.fromJson(it)
                    }
                }
                loadTextHighlightsOnOpen()
                loadNamedBookmarksOnOpen()
                // Recents load (armored inside loadRecents itself).
                loadRecents()
                // The PDFium open (1.2.52), armored with
                // runCatching — which catches Throwable, not just
                // Exception: a native library that cannot load
                // (a missing ABI build, a broken update) surfaces
                // as an UnsatisfiedLinkError, an Error, and the
                // reader must still land on its error state
                // instead of dying mid-composition. The
                // descriptor is closed again on every failure
                // path; on success it stays open for the
                // document's lifetime (PDFium reads through it)
                // and closes after the document on dispose.
                // (1.2.54): the open is a native FPDF entry too —
                // it takes the global PdfiumGate like every other
                // one, inside openPdfBook (PdfEngineTouch.kt), so
                // a previous book's still-draining text walk or
                // close can never overlap it. (D16-G fix 3: the
                // open itself lives in the engine-touch file,
                // reached only through this stored lambda, so no
                // instruction in this file touches the document
                // type — see PdfEngineTouch.kt.)
                val opened = runCatching { openBook() }
                opened.fold(
                    onSuccess = { book ->
                        applyOpenedBook(book)
                        // 1.2.47: a file that "opens" with zero pages used to
                        // fall past every state branch and show the bare black
                        // canvas forever — it is an open failure, full stop.
                        // (1.2.50: the old body called error("...") here,
                        // which resolved to kotlin.error and threw its way
                        // into the catch below; the state is now assigned
                        // directly, as intended all along.)
                        if (totalPages <= 0) {
                            // Same «تعذر فتح الملف» prefix as the catch
                            // below: one open-failure wording for every
                            // way a book can fail to open.
                            error = "تعذر فتح الملف: بلا صفحات قابلة للعرض"
                            isLoading = false
                        } else {
                            savedPage = prefs.getInt("last_page_${pdfFile.nameWithoutExtension}", 0)
                                .coerceIn(0, (totalPages - 1).coerceAtLeast(0))
                            // Successful open: this book becomes the most recent.
                            recordRecent(savedPage, totalPages)
                            isLoading = false
                        }
                    },
                    onFailure = { failure ->
                        // (1.2.75, P1-7) A password failure is not
                        // an open error at all: it opens the
                        // password prompt (or marks the typed
                        // password wrong on a retry) and the reader
                        // waits there instead of failing.
                        if (isPdfPasswordFailure(failure)) {
                            isLoading = false
                            if (passwordAttempt > 0) {
                                onPasswordRejected()
                            } else {
                                onPasswordNeeded()
                            }
                        } else {
                            error = "تعذر فتح الملف: ${failure.message ?: failure.javaClass.simpleName}"
                            isLoading = false
                        }
                    }
                )
            } catch (e: Exception) {
                error = "تعذر فتح الملف: ${e.localizedMessage}"
                isLoading = false
            }
        }
    }
}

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

@Composable
internal fun PdfTextFxScope.PdfTextLayerEffect() {
    LaunchedEffect(pdfFile, firstPagePainted) {
        if (firstPagePainted && textLayerState == TextLayerState.LOADING) {
            // PDFium first (1.2.52): the text layer comes from
            // the engine that renders, so word geometry and
            // pixels share one coordinate truth.
            //
            // (1.2.75, P1-4) The pass is LAZY now: pages extract
            // one PdfiumGate acquisition at a time — the current
            // page first — and each finished page lands in the
            // index at once, with progress reported to the chrome.
            // Between two page acquisitions the gate is free, so
            // a visible page's render interleaves instead of
            // queueing behind a whole-book walk. The PDFBox
            // engine is the fallback — it runs only when the
            // PDFium pass produced nothing usable (policy:
            // PdfiumTextEngine.shouldFallbackToPdfBox), and its
            // result wins whenever it has words; a wordless
            // PDFium index (outline only) still survives a
            // failed fallback.
            val fromPdfium = loadPdfiumIndexProgressive(pdfiumDoc, currentPage) { index, done, total ->
                textIndex = index
                setTextExtractProgress(done, total)
            }
            val index = if (PdfiumTextEngine.shouldFallbackToPdfBox(fromPdfium)) {
                PdfTextEngine.load(context, pdfFile) ?: fromPdfium
            } else {
                fromPdfium
            }
            textIndex = index
            textLayerState =
                if (index != null) TextLayerState.READY else TextLayerState.UNAVAILABLE
            if (index != null) {
                setTextExtractProgress(index.pages.size, index.pages.size)
            }
        }
    }
}

/**
 * Scrolls the stack to [page], translating through the spread
 * numbering when the two-page spread is on (1.2.75, P2-1): every
 * navigation in the reader — search, outline, highlights, recents,
 * go-to-page, links — goes through here instead of addressing
 * listState directly, so a page number always means a page number
 * whatever the layout mode. [animate] picks the animated variant.
 */
internal fun PdfReaderScope.scrollToPage(page: Int, animate: Boolean = false) {
    val target = page.coerceIn(0, (totalPages - 1).coerceAtLeast(0))
    val item = if (spreadMode) ReaderScrollMath.spreadRowForPage(target) else target
    coroutineScope.launch {
        if (animate) listState.animateScrollToItem(item) else listState.scrollToItem(item)
    }
}

@Composable
internal fun PdfReaderScope.PdfPageTurnEffects() {
    // Save the reading position and reset zoom on every page turn.
    LaunchedEffect(currentPage) {
        zoom = 1f
        pan = Offset.Zero
        // A gesture interrupted by the page turn must not
        // leave the hi-res gate shut (1.2.50).
        pinchActive = false
        prefs.edit().putInt("last_page_${pdfFile.nameWithoutExtension}", currentPage).apply()
        // The recents entry tracks the live page too (1.2.37).
        updateRecentPage(currentPage)
        // (1.2.75, P2-4) Reading stats: this distinct page counts
        // once for today, whatever book it belongs to.
        sy.medpro.watani.data.ReadingStats.notePageRead(
            context, pdfFile.absolutePath, currentPage
        )
    }

    // Reading progress for the caller (library booklet cards):
    // snapshotFlow emits the saved start page on collection —
    // that is the on-open report — then every page turn.
    LaunchedEffect(listState, totalPages) {
        snapshotFlow { currentPage }.collect { page ->
            onProgress?.invoke(page, totalPages)
        }
    }

    // The selection-miss hint clears itself (1.2.50).
    LaunchedEffect(selectionMissed) {
        if (selectionMissed) {
            kotlinx.coroutines.delay(SELECTION_MISS_HINT_MS)
            selectionMissed = false
        }
    }
}

@Composable
internal fun PdfReaderScope.PdfSearchEffects() {
    // Real search (1.2.37): debounce the query ~300ms, run the
    // pure search off the main thread, land on the first hit.
    LaunchedEffect(searchQuery, textIndex) {
        val index = textIndex
        if (index == null || searchQuery.isBlank()) {
            searchHits = emptyList()
            currentHitIndex = -1
        } else {
            kotlinx.coroutines.delay(SEARCH_DEBOUNCE_MS)
            val hits = withContext(Dispatchers.Default) {
                PdfTextEngine.search(index, searchQuery)
            }
            searchHits = hits
            currentHitIndex = if (hits.isNotEmpty()) 0 else -1
        }
    }

    // Prev/next (and the initial landing) scroll to the
    // current hit's page.
    LaunchedEffect(currentHitIndex, searchHits) {
        val hit = searchHits.getOrNull(currentHitIndex)
        if (hit != null && hit.page != currentPage) {
            scrollToPage(hit.page, animate = true)
        }
    }

    // System Back leaves the text-highlight mode first (via
    // the single exit function), then fullscreen, then the
    // book — one predictable chain. (The fullscreen
    // BackHandler in the outer scope is composed earlier, so
    // this later one wins while the mode is on.)
    BackHandler(enabled = textHighlightMode) {
        exitTextHighlightMode()
    }
}

// Catch convention (docs/CATCH_CONVENTION.md §1.1): documented keep — this body moved out of
// PdfViewerScreen, whose function-level §1.1 cover no longer reaches it; a failed bitmap
// recycle on dispose is ignored (the bitmaps die with the reader).
@Suppress("SwallowedException", "TooGenericExceptionCaught")
@Composable
internal fun PdfReaderScope.PdfEvictionEffect() {
    // Eviction runs ONLY once the stack has settled
    // (1.2.46 discipline, kept): evicting mid-scroll
    // recycled bitmaps still on their way out of the
    // viewport — the outgoing page lost its image
    // mid-gesture and flashed a spinner, and a fast
    // fling back re-rendered from scratch. The keep
    // window is the visible range ±1, and the explicit
    // memory ceiling (READER_MAX_CACHED_BITMAPS) still
    // applies: evict the pages farthest from the
    // current one, recycling each.
    LaunchedEffect(listState, totalPages) {
        snapshotFlow { listState.isScrollInProgress }.collect { scrolling ->
            if (!scrolling) {
                val visibleItems = listState.layoutInfo.visibleItemsInfo
                val firstVisible = visibleItems.firstOrNull()?.index ?: currentPage
                val lastVisible = visibleItems.lastOrNull()?.index ?: currentPage
                // (1.2.75, P2-1) In spread mode the visible items
                // are ROWS: the keep window is the rows' pages.
                val keep = if (spreadMode) {
                    (firstVisible..lastVisible).flatMap { row ->
                        val pages = ReaderScrollMath.spreadPagesForRow(row, totalPages)
                        val extra = if (row > 0) ReaderScrollMath.spreadPagesForRow(row - 1, totalPages) else emptyList()
                        val extraAfter = ReaderScrollMath.spreadPagesForRow(row + 1, totalPages)
                        pages + extra + extraAfter
                    }.toSet()
                } else {
                    (firstVisible - 1..lastVisible + 1).toSet()
                }
                bitmapCache.keys.filter { it !in keep }.forEach { key ->
                    bitmapCache.remove(key)?.recycle()
                    // The full-render and hi-res marks
                    // die with their bitmap (1.2.50): a
                    // page that comes back re-earns both
                    // stages.
                    fullResPages.remove(key)
                    hiResApplied.remove(key)
                    // (1.2.75, P2-2) A page's tiles die with it.
                    tileCache.keys.filter { it.startsWith("$key:") }.forEach { tileKey ->
                        tileCache.remove(tileKey)?.recycle()
                    }
                    tileGrids.remove(key)
                }
                // (1.2.75, P0-2) Thumbnail eviction: keep the
                // strip's neighbourhood (current page ±12) and
                // the hard cap; a thumbnail that comes back
                // re-renders cheaply from the THUMB stage.
                val thumbKeep = (currentPage - 12..currentPage + 12).toSet()
                thumbCache.keys.filter { it !in thumbKeep }.forEach { key ->
                    thumbCache.remove(key)?.recycle()
                }
                while (thumbCache.size > ReaderPagePipeline.THUMB_CACHE_MAX) {
                    val farthest = thumbCache.keys.maxByOrNull { abs(it - currentPage) } ?: break
                    thumbCache.remove(farthest)?.recycle()
                }
                while (bitmapCache.size > READER_MAX_CACHED_BITMAPS) {
                    val farthest = bitmapCache.keys.maxByOrNull { abs(it - currentPage) } ?: break
                    bitmapCache.remove(farthest)?.recycle()
                    fullResPages.remove(farthest)
                    hiResApplied.remove(farthest)
                    tileCache.keys.filter { it.startsWith("$farthest:") }.forEach { tileKey ->
                        tileCache.remove(tileKey)?.recycle()
                    }
                    tileGrids.remove(farthest)
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            bitmapCache.values.forEach { try { it.recycle() } catch (_: Exception) {} }
            bitmapCache.clear()
            // (1.2.75) The thumbnail + tile caches die with the
            // reader too — same discipline as the page bitmaps.
            thumbCache.values.forEach { try { it.recycle() } catch (_: Exception) {} }
            thumbCache.clear()
            tileCache.values.forEach { try { it.recycle() } catch (_: Exception) {} }
            tileCache.clear()
            tileGrids.clear()
        }
    }
}

@Composable
internal fun PdfReaderScope.PdfHiResEffects() {
    var hiResTargetWidth by remember { mutableStateOf(0) }
    LaunchedEffect(zoom, boxSize, pinchActive) {
        if (!pinchActive) {
            kotlinx.coroutines.delay(READER_HIRES_DEBOUNCE_MS)
            hiResTargetWidth = ReaderRenderMath.hiResTargetWidthPx(boxSize.width, zoom)
        }
    }
    LaunchedEffect(hiResTargetWidth) {
        val target = hiResTargetWidth
        // The live zoom is re-checked at execution time:
        // a page turn resets it to 1x, and a stale target
        // must not fire zoom renders at 1x.
        if (target > 0 && zoom > ReaderRenderMath.HIRES_MIN_ZOOM) {
            val visiblePages = listState.layoutInfo.visibleItemsInfo
                .map { it.index }
            for (page in (visiblePages + currentPage).distinct()) {
                if (bitmapCache[page] != null && hiResApplied[page] != target) {
                    val bmp = renderPageBitmap(
                        page,
                        ReaderRenderMath.FALLBACK_SCALE,
                        targetWidthPx = target,
                        maxPixels = ReaderRenderMath.HIRES_MAX_PIXELS
                    )
                    if (bmp != null) {
                        val old = bitmapCache[page]
                        bitmapCache[page] = bmp
                        // The replaced bitmap is recycled only
                        // after the sharper one has had a frame
                        // on screen (1.2.50) — no swap flicker.
                        recycleAfterFrame(old, page, bmp)
                        hiResApplied[page] = target
                    }
                }
            }
        }
    }
    // (1.2.75, P2-2) Deep-zoom tiling: at TILE_MIN_ZOOM and above
    // the single hi-res bitmap is capped by HIRES_MAX_PIXELS and
    // stays soft, so each visible page is additionally rendered in
    // tiles — one bounded native render per tile, each tile drawn
    // OVER the base bitmap (PdfPageContent) so a missing tile never
    // blanks the page, it only leaves that region at base sharpness.
    // In spread mode the visible items are rows: their pages are
    // translated before tiling, exactly like the eviction window.
    LaunchedEffect(hiResTargetWidth) {
        val target = hiResTargetWidth
        if (target > 0 && zoom >= ReaderRenderMath.TILE_MIN_ZOOM) {
            val visibleRows = listState.layoutInfo.visibleItemsInfo.map { it.index }
            val visiblePages = if (spreadMode) {
                visibleRows.flatMap { ReaderScrollMath.spreadPagesForRow(it, totalPages) }
            } else {
                visibleRows
            }
            for (page in (visiblePages + currentPage).distinct()) {
                val sizePt = pageSizesPt.getOrNull(page) ?: continue
                if (sizePt.widthPt <= 0 || sizePt.heightPt <= 0) continue
                val fullHeight = (target.toLong() * sizePt.heightPt / sizePt.widthPt).toInt()
                val grid = ReaderRenderMath.tileGrid(target, fullHeight)
                tileGrids[page] = grid
                for (tile in grid.allTiles()) {
                    val key = "$page:${tile.col}:${tile.row}"
                    if (tileCache[key] == null) {
                        val bmp = renderPageTile(page, tile, grid.renderWidthPx, grid.renderHeightPx)
                        if (bmp != null) tileCache[key] = bmp
                    }
                }
            }
        }
    }
}

/** THE exit from text-highlight mode (1.2.38): every exit
 * path — the panel's «إنهاء ✓», the top-bar toggle,
 * system Back, opening another tool (search / bookmarks /
 * recents / outline / go-to-page / fullscreen) — calls
 * this one function, so no path can leave a stuck session
 * behind: the mode flag drops (the selection drag layer
 * is keyed on it and disposes), the live selection clears,
 * the saved highlights are flushed through the armored
 * save, and the outer mode effect re-arms the normal
 * chrome auto-hide. */
internal fun PdfReaderScope.exitTextHighlightMode() {
    if (!textHighlightMode) return
    textHighlightMode = false
    selectionStart = null
    selectionEnd = null
    selectionPage = -1
    saveTextHighlights()
}

/** Text-highlight undo (1.2.38): pops the newest text
 * highlight on the CURRENT page and saves immediately.
 * (The 1.2.37 unified undo also covered freehand strokes
 * and shape/text annotations — both deleted with their
 * mode; text highlights are the only markings left.) */
internal fun PdfReaderScope.undoLastTextHighlight() {
    val idx = textHighlights.indexOfLast { it.page == currentPage }
    if (idx < 0) return
    textHighlights = textHighlights.toMutableList().also { it.removeAt(idx) }
    saveTextHighlights()
}

// ── 1.2.75: clickable links, reading-session time, backup ──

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

/** Reading-session clock (1.2.75, P2-4): every minute of this
 * reader session accrues to today's reading time, and the
 * remainder is flushed on dispose — so «دقائق اليوم» counts
 * real reading, not wall-clock since install. */
@Composable
internal fun PdfReaderScope.PdfReadingSessionEffect() {
    val tickHolder = remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(60_000L)
            val now = System.currentTimeMillis()
            val elapsed = (now - tickHolder.value) / 1000L
            if (elapsed > 0) {
                sy.medpro.watani.data.ReadingStats.noteReadingSeconds(context, elapsed)
            }
            tickHolder.value = now
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            val now = System.currentTimeMillis()
            val elapsed = (now - tickHolder.value) / 1000L
            if (elapsed > 0) {
                sy.medpro.watani.data.ReadingStats.noteReadingSeconds(context, elapsed)
            }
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
    val highlightAdapter = textHighlightAdapter
    val namedAdapter = namedBookmarkAdapter
    val all = runCatching { prefs.all }.getOrNull().orEmpty()
    fun bookFor(key: String): ReaderBackupCodec.BackupBook {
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
    for ((prefKey, value) in all) {
        val raw = value as? String ?: continue
        when {
            prefKey.startsWith("texthighlights_") -> {
                val key = prefKey.removePrefix("texthighlights_")
                val list = runCatching { highlightAdapter?.fromJson(raw) }.getOrNull().orEmpty()
                val prev = bookFor(key)
                books[key] = prev.copy(highlights = list)
            }
            prefKey.startsWith("namedbookmarks_") -> {
                val key = prefKey.removePrefix("namedbookmarks_")
                val list = runCatching { namedAdapter?.fromJson(raw) }.getOrNull().orEmpty()
                val prev = bookFor(key)
                books[key] = prev.copy(namedBookmarks = list)
            }
            prefKey.startsWith("bookmarks_") -> {
                val key = prefKey.removePrefix("bookmarks_")
                val list = runCatching {
                    org.json.JSONArray(raw).let { arr ->
                        (0 until arr.length()).map { arr.optInt(it) }
                    }
                }.getOrNull().orEmpty()
                val prev = bookFor(key)
                books[key] = prev.copy(bookmarks = list)
            }
            prefKey.startsWith("last_page_") -> {
                val key = prefKey.removePrefix("last_page_")
                val page = raw.toIntOrNull() ?: continue
                val prev = bookFor(key)
                books[key] = prev.copy(lastPage = page)
            }
        }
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
    val highlightAdapter = textHighlightAdapter
    val namedAdapter = namedBookmarkAdapter
    for (book in remote.books) {
        val hasLocal = runCatching {
            prefs.getString("texthighlights_${book.key}", null) != null ||
                prefs.getString("namedbookmarks_${book.key}", null) != null ||
                prefs.getString("bookmarks_${book.key}", null) != null ||
                prefs.contains("last_page_${book.key}")
        }.getOrNull() ?: false
        if (hasLocal) continue
        runCatching {
            val editor = prefs.edit()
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
        // The open book itself: adopt the restored highlights into
        // the live state (its prefs row was empty, so the open
        // effect loaded nothing for it).
        val currentKey = ReaderMarkingKeys.textHighlightsKey(
            pdfFile.nameWithoutExtension, pdfFile.length()
        ).removePrefix("texthighlights_")
        if (book.key == currentKey) {
            if (textHighlights.isEmpty() && book.highlights.isNotEmpty()) {
                textHighlights = book.highlights
            }
            if (namedBookmarks.isEmpty() && book.namedBookmarks.isNotEmpty()) {
                namedBookmarks = book.namedBookmarks
            }
        }
    }
}

