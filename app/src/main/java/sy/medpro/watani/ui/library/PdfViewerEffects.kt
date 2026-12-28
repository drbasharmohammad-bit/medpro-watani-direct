@file:Suppress("MagicNumber", "LongMethod") // مهلة فتح القارئ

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
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.delay
import sy.medpro.watani.data.PdfTextEngine
import sy.medpro.watani.data.PdfiumTextEngine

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
    // Watchdog: even if the render thread itself is wedged
    // in native code, the reader resolves to its error
    // state instead of an eternal spinner.
    DisposableEffect(pdfFile, passwordAttempt) {
        val watchdog = Thread {
            try {
                Thread.sleep(6_000)
                if (isLoading && error == null) {
                    error = "تعذر فتح الملف: انتهت مهلة الفتح"
                    isLoading = false
                }
            } catch (_: InterruptedException) {
            }
        }
        watchdog.isDaemon = true
        watchdog.start()
        onDispose { watchdog.interrupt() }
    }
    LaunchedEffect(pdfFile, passwordAttempt) {
        val finished = withTimeoutOrNull(6_000) {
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
                // A hung native open must still resolve to the
                // error state, never an eternal spinner
                // (1.2.50 contract).
                val opened = runCatching { withTimeout(6_000) { openBook() } }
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
        true
        }
        if (finished == null && isLoading && error == null) {
            error = "تعذر فتح الملف: انتهت مهلة الفتح"
            isLoading = false
        }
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
                val keep = computeKeepWindow(firstVisible, lastVisible)
                bitmapCache.keys.filter { it !in keep }.forEach { key ->
                    evictBitmapPage(key)
                }
                evictThumbnails()
                enforceBitmapCap()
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
            // (1.2.76) A pinch that started during the settle
            // must not earn a render: re-check the gate after
            // the delay, not only before it.
            if (!pinchActive) {
                hiResTargetWidth = ReaderRenderMath.hiResTargetWidthPx(boxSize.width, zoom)
            }
        }
    }
    // (1.2.76) The passes re-fire when the pinch ends
    // (pinchActive is a key), so a pass aborted by a new pinch
    // is re-run on the settle instead of being dropped — and
    // they run only while the target still matches the live
    // zoom, so a stale target never swaps bitmaps in
    // mid-gesture (the remaining zoom flicker: a render that
    // started during a settle kept swapping bitmaps even after
    // the student started pinching again).
    LaunchedEffect(hiResTargetWidth, pinchActive) {
        if (!pinchActive && hiResTargetWidth > 0 &&
            hiResTargetWidth == ReaderRenderMath.hiResTargetWidthPx(boxSize.width, zoom)
        ) {
            applyHiResToVisiblePages(hiResTargetWidth)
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
    LaunchedEffect(hiResTargetWidth, pinchActive) {
        if (!pinchActive && hiResTargetWidth > 0 &&
            hiResTargetWidth == ReaderRenderMath.hiResTargetWidthPx(boxSize.width, zoom)
        ) {
            renderTilesForVisiblePages(hiResTargetWidth)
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

/** Reading-session clock (1.2.75, P2-4): every minute of this
 * reader session accrues to today's reading time, and the
 * remainder is flushed on dispose — so «دقائق اليوم» counts
 * real reading, not wall-clock since install. */
/** Thumbnail eviction keeps the strip's neighbourhood
 * (current page +/- this many pages). */
internal const val THUMBNAIL_KEEP_RADIUS: Int = 12
/** The reading-session clock ticks once a minute. */
private const val READING_SESSION_TICK_MS: Long = 60_000L
/** Milliseconds per second (the tick's elapsed time). */
private const val MILLIS_PER_SECOND: Long = 1000L

@Composable
internal fun PdfReaderScope.PdfReadingSessionEffect() {
    val tickHolder = remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(READING_SESSION_TICK_MS)
            val now = System.currentTimeMillis()
            val elapsed = (now - tickHolder.value) / MILLIS_PER_SECOND
            if (elapsed > 0) {
                sy.medpro.watani.data.ReadingStats.noteReadingSeconds(context, elapsed)
            }
            tickHolder.value = now
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            val now = System.currentTimeMillis()
            val elapsed = (now - tickHolder.value) / MILLIS_PER_SECOND
            if (elapsed > 0) {
                sy.medpro.watani.data.ReadingStats.noteReadingSeconds(context, elapsed)
            }
        }
    }
}
