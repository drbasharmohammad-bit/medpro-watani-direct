package sy.medpro.watani.ui.library

import android.os.ParcelFileDescriptor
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
import kotlinx.coroutines.withContext
import io.legere.pdfiumandroid.PdfDocument
import io.legere.pdfiumandroid.PdfiumCore
import sy.medpro.watani.data.PdfPagePoints
import sy.medpro.watani.data.PdfTextEngine
import sy.medpro.watani.data.PdfiumTextEngine
import kotlin.math.abs

// D16-G: reader effects moved verbatim from PdfViewerScreen
// (Wave 5 / D-16); see PdfViewerBundles.kt.

/**
 * One successfully opened book (build 1.2.52): the descriptor
 * the PDFium document reads through (kept open for the
 * document's whole lifetime, closed after it on dispose), the
 * document itself, its page count and its page sizes in
 * points. Produced by the open effect's armored PDFium open —
 * see the call site for why the armor catches Throwable.
 * (D16-G fix 2: this declaration lives here, with the open
 * effect that produces it — its only constructor — instead of
 * PdfViewerModels.kt, so the PdfDocument it carries is first
 * touched behind the open effect's guarded boundary, exactly
 * as at the parent d4b2544, where it was a private declaration
 * of the reader's own file next to that same open code.)
 */
internal data class OpenedBook(
    val fd: ParcelFileDescriptor,
    val document: PdfDocument,
    val pageCount: Int,
    val sizes: List<PdfPagePoints>
)

// Catch convention (docs/CATCH_CONVENTION.md §1.1): documented keep — see CLUSTER2 disposition plan. S9/T18: uid read
// fails to the same "" as signed-out (reading-progress prefs only); the open failure sets a visible error state.
// (This body moved out of PdfViewerScreen in D16-G, whose function-level §1.1 cover no longer reaches it.)
@Suppress("SwallowedException", "TooGenericExceptionCaught")
@Composable
internal fun PdfOpenScope.PdfBookOpenEffect() {
    LaunchedEffect(pdfFile) {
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
                } catch (_: Exception) {
                    // Corrupt text-highlight JSON must never block opening the book.
                }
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
                // one, so a previous book's still-draining text
                // walk or close can never overlap it.
                val opened = sy.medpro.watani.data.PdfiumGate.run {
                    runCatching {
                    val fd = ParcelFileDescriptor.open(
                        pdfFile, ParcelFileDescriptor.MODE_READ_ONLY
                    )
                    var handedOff = false
                    try {
                        val core = PdfiumCore(context)
                        val doc = core.newDocument(fd)
                        val count = doc.getPageCount()
                        val sizes = if (count > 0) {
                            // Page sizes in points (build
                            // 1.2.52): pdfiumandroid is pinned
                            // at 2.0.1 — the newest release
                            // whose AAR metadata accepts this
                            // project's compileSdk 36 (2.0.2+
                            // demand 37). 2.0.1 has no bulk
                            // getPageSizes call (that arrived
                            // in 2.0.2+), so sizes are read
                            // per page through the core's point
                            // getters, which return PDF points
                            // directly — the same numbers a
                            // bulk call at 72 dpi would have
                            // produced. A page whose size
                            // cannot be read stays null here
                            // and takes the fallback chain
                            // below (a sibling page's size,
                            // then the A4 default).
                            val raw = (0 until count).map { i ->
                                runCatching {
                                    val w = core.getPageWidthPoint(doc, i)
                                    val h = core.getPageHeightPoint(doc, i)
                                    if (w > 0 && h > 0) {
                                        PdfPagePoints(w, h)
                                    } else {
                                        null
                                    }
                                }.getOrNull()
                            }
                            (0 until count).map { i ->
                                raw.getOrNull(i)
                                    ?: raw.firstOrNull { it != null }
                                    ?: PdfPagePoints(
                                        DEFAULT_PAGE_WIDTH_PT, DEFAULT_PAGE_HEIGHT_PT
                                    )
                            }
                        } else {
                            emptyList()
                        }
                        handedOff = true
                        OpenedBook(fd, doc, count, sizes)
                    } finally {
                        if (!handedOff) runCatching { fd.close() }
                    }
                    }
                }
                opened.fold(
                    onSuccess = { book ->
                        parcelFd = book.fd
                        pdfiumDoc = book.document
                        pageSizesPt = book.sizes
                        totalPages = book.pageCount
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
                        error = "تعذر فتح الملف: ${failure.message ?: failure.javaClass.simpleName}"
                        isLoading = false
                    }
                )
            } catch (e: Exception) {
                error = "تعذر فتح الملف: ${e.localizedMessage}"
                isLoading = false
            }
        }
    }
}

@Composable
internal fun PdfTextFxScope.PdfTextLayerEffect() {
    LaunchedEffect(pdfFile, firstPagePainted) {
        if (firstPagePainted && textLayerState == TextLayerState.LOADING) {
            // PDFium first (1.2.52): the text layer comes from
            // the engine that renders, so word geometry and
            // pixels share one coordinate truth. The PDFBox
            // engine is the fallback — it runs only when the
            // PDFium pass produced nothing usable (policy:
            // PdfiumTextEngine.shouldFallbackToPdfBox), and its
            // result wins whenever it has words; a wordless
            // PDFium index (outline only) still survives a
            // failed fallback.
            val doc = pdfiumDoc as? PdfDocument
            val fromPdfium = if (doc != null) {
                runCatching {
                    PdfiumTextEngine.load(context, pdfFile, doc, pageSizesPt)
                }.getOrNull()
            } else {
                null
            }
            val index = if (PdfiumTextEngine.shouldFallbackToPdfBox(fromPdfium)) {
                PdfTextEngine.load(context, pdfFile) ?: fromPdfium
            } else {
                fromPdfium
            }
            textIndex = index
            textLayerState =
                if (index != null) TextLayerState.READY else TextLayerState.UNAVAILABLE
        }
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
            listState.animateScrollToItem(hit.page)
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
                val keep = (firstVisible - 1..lastVisible + 1).toSet()
                bitmapCache.keys.filter { it !in keep }.forEach { key ->
                    bitmapCache.remove(key)?.recycle()
                    // The full-render and hi-res marks
                    // die with their bitmap (1.2.50): a
                    // page that comes back re-earns both
                    // stages.
                    fullResPages.remove(key)
                    hiResApplied.remove(key)
                }
                while (bitmapCache.size > READER_MAX_CACHED_BITMAPS) {
                    val farthest = bitmapCache.keys.maxByOrNull { abs(it - currentPage) } ?: break
                    bitmapCache.remove(farthest)?.recycle()
                    fullResPages.remove(farthest)
                    hiResApplied.remove(farthest)
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            bitmapCache.values.forEach { try { it.recycle() } catch (_: Exception) {} }
            bitmapCache.clear()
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

