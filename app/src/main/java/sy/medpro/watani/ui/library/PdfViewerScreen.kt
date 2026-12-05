package sy.medpro.watani.ui.library

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.ParcelFileDescriptor
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.IntSize
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExecutorCoroutineDispatcher
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.launch
import sy.medpro.watani.data.BookTextIndex
import sy.medpro.watani.data.PdfPagePoints
import sy.medpro.watani.data.SearchHit
import java.util.concurrent.Executors

/** Hard cap on simultaneously held page bitmaps (build 1.2.37):
 * the cache keeps the visible pages ±1 plus at most one
 * zoom-resolution replacement per visible page — never more
 * than this many bitmaps alive; eviction always recycles.
 * (1.2.52: the cap rose from 4 to 6 because the vertical stack
 * legitimately shows more pages at once than the old pager —
 * a tall page plus parts of both neighbours, with one more
 * composed beyond each edge. The per-bitmap pixel budgets are
 * unchanged, so the worst case grows by the same pages the
 * student can actually see.) */
internal const val READER_MAX_CACHED_BITMAPS = 6

/** Fallback page size (A4 points) for a page whose size the
 * engine could not report — layout only; the render itself
 * always uses the page's real size (build 1.2.52). */
internal const val DEFAULT_PAGE_WIDTH_PT = 595
internal const val DEFAULT_PAGE_HEIGHT_PT = 842

/** The seam between stacked pages in the vertical reader
 * (build 1.2.52): enough to read as a page boundary while
 * scrolling, never a layout band. */
internal const val READER_PAGE_GAP_DP = 6

/** Settle delay before a zoom level earns its hi-res re-render
 * (1.2.46): pinch movements stream zoom values continuously, and
 * only the level the student actually stops at is rendered. */
internal const val READER_HIRES_DEBOUNCE_MS = 250L

/** How long the "drag over the words themselves" hint stays in
 * the highlight panel after a selection matched nothing
 * (1.2.50). */
internal const val SELECTION_MISS_HINT_MS = 2500L

/**
 * Whether the book's text layer — the extracted words that
 * search and yellow text highlighting run on — is still
 * extracting, ready, or absent (1.2.50). Before this the two
 * non-ready states were the same null: the highlight pen
 * simply did not exist while extraction ran (or after it
 * failed), with no explanation to the student.
 */
enum class TextLayerState { LOADING, READY, UNAVAILABLE }

// Catch convention (docs/CATCH_CONVENTION.md §1.1): S9 documented keep — uid failure degrades to the signed-out "" suffix for reading-progress prefs only.
@Suppress("SwallowedException", "TooGenericExceptionCaught")
private fun getFirebaseUid(): String {
    return try {
        com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid ?: ""
    } catch (e: Exception) {
        ""
    }
}

/**
 * Book reader, fixed (Oct 2026): the old version rendered one page at a time
 * with page-turn buttons hidden behind a bar that auto-hid after 3 seconds,
 * no swipe and no zoom at all. This version flips pages with a swipe
 * (HorizontalPager), zooms with double-tap and +/- buttons, pans while
 * zoomed, and jumps with a page slider. Rendered bitmaps are cached for
 * the current page ±1 and recycled on eviction (the old version never
 * recycled bitmaps on page change and never closed the file descriptor).
 *
 * Build 1.2.52 (the doctor's order of 27 Nov 2026, after the
 * 1.2.50/1.2.51 reader fixes did not settle his device's
 * «جارٍ تجهيز الصفحة» complaint): the engine is now PDFium
 * (PdfiumAndroidKt, Apache 2.0) — rendering AND the FPDFText
 * text layer — replacing PdfRenderer outright, and browsing
 * is a continuous VERTICAL stack (page under page, one
 * downward scroll) instead of the horizontal pager. MuPDF was
 * rejected for the engine role: AGPL. PDFBox remains only as
 * the text-layer fallback (see PdfiumTextEngine).
 */
@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
// Catch convention (docs/CATCH_CONVENTION.md §1.1): documented keep — see CLUSTER2 disposition plan. S9/T18: uid read
// fails to the same "" as signed-out (reading-progress prefs only); the open failure sets a visible error state.
@Suppress("SwallowedException", "TooGenericExceptionCaught")
fun PdfViewerScreen(args: PdfViewerArgs) {
    val pdfFile = args.pdfFile
    val title = args.title
    val onBack = args.onBack
    val onDeleteCorrupt = args.onDeleteCorrupt
    val onFullscreenChange = args.onFullscreenChange
    val onProgress = args.onProgress
    val onOpenRecent = args.onOpenRecent
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var totalPages by remember { mutableStateOf(0) }
    var savedPage by remember { mutableStateOf(0) }
    // The open PDFium document (1.2.52) and its page sizes in
    // points, in page order: the sizes lay out the vertical
    // stack (each page's height follows its aspect ratio) and
    // feed the text engine's fraction conversion.
    // (D16-G fix 4: the document lives in the untyped
    // PdfDocSlot holder — see PdfDocSlot.kt. A local state
    // typed with the document class made every preamble lambda
    // capturing it carry a capture field of that type, and
    // creating those lambdas at entry loaded the class.)
    val pdfDocSlot = remember { PdfDocSlot() }
    var pageSizesPt by remember { mutableStateOf<List<PdfPagePoints>>(emptyList()) }
    var parcelFd by remember { mutableStateOf<ParcelFileDescriptor?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var brightness by remember { mutableStateOf(1f) }
    var showBars by remember { mutableStateOf(true) }
    var showBookmarks by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var bookmarks by remember { mutableStateOf(setOf<Int>()) }
    var hideBarJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    // Fullscreen (tablets + landscape reading): hides the system bars and
    // the app bars; a floating exit button + Back are the way back, and
    // leaving the reader always restores the system bars.
    var isFullscreen by remember { mutableStateOf(false) }
    fun setSystemBarsVisible(visible: Boolean) {
        val activity = context as? android.app.Activity ?: return
        val controller = WindowInsetsControllerCompat(activity.window, activity.window.decorView)
        if (visible) {
            controller.show(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.hide(WindowInsetsCompat.Type.systemBars())
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }
    BackHandler(enabled = isFullscreen) {
        isFullscreen = false
        setSystemBarsVisible(true)
        showBars = true
    }
    // Landscape reading (Nov 2026, doctor's order): in landscape the
    // maroon top bar eats a big share of the short height, while
    // fullscreen lays the page out correctly — so landscape reading
    // behaves like fullscreen for chrome: the reader bars start hidden
    // and the Scaffold bars hide too. A tap still brings bars back.
    // (The effect itself sits further down, next to the other chrome
    // effects, because it must not hide the bars mid text-highlight
    // session — 1.2.38.)
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    // Reader chrome diet (1.2.38, item هـ): the reader is a full
    // takeover for its whole lifetime — the app Scaffold's top and
    // bottom bars stay hidden from open to dispose in BOTH hosts
    // (Library booklets and First Aid booklets), not only in
    // landscape/fullscreen as before. The dispose effect below
    // reports false on the way out.
    LaunchedEffect(Unit) {
        // True fullscreen for the reader's whole lifetime (1.2.46):
        // the SYSTEM bars hide too (transient reveal by edge
        // swipe), so the page inherits the physical screen end to
        // end — the manual fullscreen toggle used to be the only
        // way to win those strips back, and the dispose effect
        // below restores the bars on the way out.
        setSystemBarsVisible(false)
        onFullscreenChange?.invoke(true)
    }
    val prefs = remember { context.getSharedPreferences("watani_library_${getFirebaseUid()}", Context.MODE_PRIVATE) }

    // Dedicated single-thread render dispatcher (1.2.50): every
    // engine call of this reader (open + page renders) runs
    // on its own thread, so renders serialize naturally instead
    // of convoying behind one monitor on the shared
    // Dispatchers.Default pool — one of the mechanisms behind
    // the eternal «جارٍ تجهيز الصفحة» (see ReaderPagePipeline).
    // Closed with the reader in the dispose effect below.
    // (1.2.52: the engine is PDFium now; the discipline is the
    // same — one thread owns the document's renders.)
    val renderDispatcher = remember {
        Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    }

    // Highlighter persistence (outer scope so the open effect can restore it).
    // CRASH ARMOR (Crashlytics c3b30976, build 1.2.37): adapter creation
    // used to run bare inside remember{} during composition — when the
    // Moshi adapter for a marking DTO could not be built, composition
    // itself died and the book never opened. Adapter creation is now
    // runCatching-wrapped: on ANY failure the adapter is null, marking
    // persistence is disabled for this session (loads yield empty,
    // saves no-op) and the book still opens normally.
    val highlightAdapter = remember {
        runCatching {
            Moshi.Builder().add(KotlinJsonAdapterFactory()).build()
                .adapter<List<HighlightStrokeDto>>(
                    Types.newParameterizedType(List::class.java, HighlightStrokeDto::class.java)
                )
        }.getOrNull()
    }
    // 1.2.38: no stroke state and no stroke saving remain — the
    // adapter above is kept ONLY so the open effect can parse-and-
    // ignore legacy payloads (see the load block below).

    // Shape/text annotations (outer scope so the open effect restores them).
    val annotationAdapter = remember {
        runCatching {
            Moshi.Builder().add(KotlinJsonAdapterFactory()).build()
                .adapter<List<PdfAnnotationDto>>(
                    Types.newParameterizedType(List::class.java, PdfAnnotationDto::class.java)
                )
        }.getOrNull()
    }
    // 1.2.38: same parse-and-ignore treatment as the strokes — no
    // annotation state or saving remains in the reader.

    // Text highlights (1.2.37): whole-word highlights from the PDF
    // text layer, persisted per book like the strokes/annotations.
    val textHighlightAdapter = remember {
        runCatching {
            Moshi.Builder().add(KotlinJsonAdapterFactory()).build()
                .adapter<List<TextHighlightDto>>(
                    Types.newParameterizedType(List::class.java, TextHighlightDto::class.java)
                )
        }.getOrNull()
    }
    var textHighlights by remember { mutableStateOf<List<TextHighlightDto>>(emptyList()) }

    // Text-highlight mode state lives in the OUTER scope (1.2.38) so
    // the chrome auto-hide can consult it. Root cause of the «إنهاء
    // doesn't stop the mode» defect: the mode flag and the chrome
    // visibility used to be independent states — the panel carrying
    // the only visible exit sits inside the auto-hiding chrome, and
    // fullscreen entry (showBars = false), landscape rotation
    // (showBars = false) or the 3-second timer could hide that exit
    // while the mode's drag layer stayed live and its tap handler
    // was deliberately inert, so no gesture could bring the exit
    // back. Now: while the mode is on, auto-hide is fully suspended
    // (see scheduleHideBar and the mode effect below), and every
    // exit path funnels through one exit function.
    var textHighlightMode by remember { mutableStateOf(false) }

    // Recent books (1.2.37): reader-wide, most-recent-first, cap 12,
    // one entry per absolute path. Same crash armor as the marking
    // adapters: creation is runCatching-wrapped and nullable, every
    // read/write is runCatching-guarded — a corrupt recents payload
    // degrades to an empty list and never blocks opening a book.
    val recentAdapter = remember {
        runCatching {
            Moshi.Builder().add(KotlinJsonAdapterFactory()).build()
                .adapter<List<ReaderRecentDto>>(
                    Types.newParameterizedType(List::class.java, ReaderRecentDto::class.java)
                )
        }.getOrNull()
    }
    var recents by remember { mutableStateOf<List<ReaderRecentDto>>(emptyList()) }

    // Display mode (1.2.37): a READER-WIDE tri-state preference —
    // NORMAL / WARM (sepia paper) / NIGHT (inversion) — stored under
    // "reader_display_mode". Migration: the old boolean key
    // "reader_night_mode" seeds the first value (true -> NIGHT) and
    // is kept in sync on every change for downgrade safety. Filters
    // apply ONLY to the page bitmap; the chrome and every marking
    // layer stay exactly as they are in all three modes.
    var displayMode by remember {
        mutableStateOf(
            runCatching { prefs.getString("reader_display_mode", null) }.getOrNull()
                ?: if (prefs.getBoolean("reader_night_mode", false)) "NIGHT" else "NORMAL"
        )
    }
    val nightMode = displayMode == "NIGHT"
    val warmMode = displayMode == "WARM"
    // Girl mode (1.2.66, doctor's scope): warm-pink paper and a
    // PINK highlighter inside this mode only. The yellow highlighter
    // stays the only marker in light/dark, and the reader's own
    // WARM/NIGHT display modes keep their exact look — the pink
    // paper applies to the NORMAL display mode.
    val girlReader = sy.medpro.watani.ui.theme.wataniGirlTheme()
    val girlPaperMode = girlReader && displayMode == "NORMAL"
    val highlightMarkColor = if (girlReader) sy.medpro.watani.ui.theme.GirlPetalMid else sy.medpro.watani.ui.theme.ReaderHighlightYellow
    @Suppress("MagicNumber") val nightColorFilter = remember { // D4: the 255f offsets ARE the published inversion matrix
        ColorFilter.colorMatrix(
            ColorMatrix(
                floatArrayOf(
                    -1f, 0f, 0f, 0f, 255f,
                    0f, -1f, 0f, 0f, 255f,
                    0f, 0f, -1f, 0f, 255f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )
    }
    // Warm paper: the classic sepia matrix (no inversion) — warm
    // tint on the page image only, over a warm page background.
    @Suppress("MagicNumber") val warmColorFilter = remember { // D4: the coefficients ARE the classic published sepia matrix
        ColorFilter.colorMatrix(
            ColorMatrix(
                floatArrayOf(
                    0.393f, 0.769f, 0.189f, 0f, 0f,
                    0.349f, 0.686f, 0.168f, 0f, 0f,
                    0.272f, 0.534f, 0.131f, 0f, 0f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )
    }
    // Girl mode (research spec): NO tint filter over the page —
    // medical figures and tables keep their true colours; the
    // paper pink lives in the page-slot surface (#FBEBEF) only.
    val pageColorFilter = when {
        nightMode -> nightColorFilter
        warmMode -> warmColorFilter
        else -> null
    }

    // The book's text index (words + outline), extracted/cached by
    // PdfTextEngine in the background. Null = no text layer features
    // for this book (still loading, or extraction failed): search,
    // text highlighting and the outline button stay silently absent
    // and the reader behaves exactly as before.
    var textIndex by remember { mutableStateOf<BookTextIndex?>(null) }
    // Text-layer readiness (1.2.50): extraction starts only
    // after the first page has painted — at open it used to run
    // concurrently with the first renders, and PDFBox chewing a
    // whole book competed with them for CPU and memory on
    // exactly the devices that could least afford it. The
    // readiness is an explicit state (see TextLayerState), so
    // the highlight pen can always be present and can say WHY
    // highlighting is not usable yet.
    var textLayerState by remember { mutableStateOf(TextLayerState.LOADING) }
    var firstPagePainted by remember { mutableStateOf(false) }

    // The old code built a raw adapter(List::class.java) on every
    // save/load — untyped reflective plumbing of exactly the family
    // that crashed in Crashlytics c3b30976. The stored format is the
    // same JSON array of page numbers, so old bookmarks load as-is.
    val bookmarkAdapter = remember {
        runCatching {
            Moshi.Builder().build()
                .adapter<List<Int>>(
                    Types.newParameterizedType(List::class.java, Integer::class.java)
                )
        }.getOrNull()
    }

    // D16-G: the reader's helpers/effects/hosts live in their own
    // files now (Wave 5 / D-16 split); every state variable stays
    // owned here and is wired into the scopes below.
    val outerScope = PdfOuterScope().apply {
        this.prefs = prefs
        this.pdfFile = pdfFile
        this.title = title
        this.textHighlightAdapter = textHighlightAdapter
        this.recentAdapter = recentAdapter
        this.bookmarkAdapter = bookmarkAdapter
        this.coroutineScope = coroutineScope
        this.getTextHighlights = { textHighlights }
        this.setTextHighlights = { textHighlights = it }
        this.getRecents = { recents }
        this.setRecents = { recents = it }
        this.getBookmarks = { bookmarks }
        this.setBookmarks = { bookmarks = it }
        this.getDisplayMode = { displayMode }
        this.setDisplayMode = { displayMode = it }
        this.getHideBarJob = { hideBarJob }
        this.setHideBarJob = { hideBarJob = it }
        this.getShowBars = { showBars }
        this.setShowBars = { showBars = it }
        this.getTextHighlightMode = { textHighlightMode }
    }
    val textFxScope = PdfTextFxScope().apply {
        this.context = context
        this.pdfFile = pdfFile
        this.docSlot = pdfDocSlot
        this.getPageSizesPt = { pageSizesPt }
        this.getFirstPagePainted = { firstPagePainted }
        this.getTextLayerState = { textLayerState }
        this.setTextLayerState = { textLayerState = it }
        this.setTextIndex = { textIndex = it }
        this.loadPdfiumIndex = { doc ->
            loadPdfiumTextIndex(context, pdfFile, doc, pageSizesPt)
        }
    }
    textFxScope.PdfTextLayerEffect()
    val openScope = PdfOpenScope().apply {
        this.context = context
        this.prefs = prefs
        this.renderDispatcher = renderDispatcher
        this.pdfFile = pdfFile
        this.highlightAdapter = highlightAdapter
        this.annotationAdapter = annotationAdapter
        this.textHighlightAdapter = textHighlightAdapter
        this.loadBookmarks = { with(outerScope) { loadBookmarks() } }
        this.loadRecents = { with(outerScope) { loadRecents() } }
        this.saveTextHighlights = { with(outerScope) { saveTextHighlights() } }
        this.recordRecent = { page, total -> with(outerScope) { recordRecent(page, total) } }
        this.getTextHighlights = { textHighlights }
        this.setTextHighlights = { textHighlights = it }
        this.setParcelFd = { parcelFd = it }
        this.openBook = { openPdfBook(context, pdfFile) }
        this.applyOpenedBook = { book ->
            unpackOpenedBook(
                book, pdfDocSlot,
                { parcelFd = it },
                { pageSizesPt = it },
                { totalPages = it }
            )
        }
        this.setPageSizesPt = { pageSizesPt = it }
        this.getTotalPages = { totalPages }
        this.setTotalPages = { totalPages = it }
        this.setSavedPage = { savedPage = it }
        this.setError = { error = it }
        this.setIsLoading = { isLoading = it }
    }
    openScope.PdfBookOpenEffect()

    LaunchedEffect(showBars) {
        if (showBars && !textHighlightMode) outerScope.run { scheduleHideBar() }
    }

    // Text-highlight session chrome rule (1.2.38): entering the mode
    // pins the bars visible for the WHOLE session; leaving it (via
    // the single exit function) re-arms the normal 3s auto-hide.
    LaunchedEffect(textHighlightMode) {
        if (textHighlightMode) {
            hideBarJob?.cancel()
            showBars = true
        } else if (showBars) {
            outerScope.run { scheduleHideBar() }
        }
    }

    // Landscape starts with the reader bars hidden (Nov 2026) —
    // except mid text-highlight session, where hiding the bars would
    // hide the mode's exit with them (1.2.38).
    LaunchedEffect(isLandscape) {
        if (isLandscape && !textHighlightMode) showBars = false
    }

    // Keep the screen awake for the whole reading session
    // (1.2.37): the flag is set on the activity window while the
    // reader is composed and always cleared on dispose.
    DisposableEffect(Unit) {
        val activity = context as? android.app.Activity
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            hideBarJob?.cancel()
            setSystemBarsVisible(true)
            onFullscreenChange?.invoke(false)
            // The document closes before its descriptor (1.2.52):
            // PDFium reads through the fd, so the fd must outlive
            // the document, never the other way round.
            // (1.2.54): the close itself is a native FPDF call —
            // closing on the main thread while the text engine
            // walks the same document on IO threads is one of
            // the documented heap-corruption vectors, so the
            // close is handed to a detached IO scope that passes
            // through the same global PdfiumGate as every render
            // and text walk; it lands as soon as in-flight native
            // work drains, and never races it.
            val docToClose = pdfDocSlot.doc
            val fdToClose = parcelFd
            if (docToClose != null || fdToClose != null) {
                kotlinx.coroutines.CoroutineScope(
                    kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO
                ).launch {
                    closePdfBook(docToClose, fdToClose)
                }
            }
            // The render thread dies with the reader (1.2.50).
            (renderDispatcher as? ExecutorCoroutineDispatcher)?.close()
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (isLoading || error != null) {
            PdfViewerStatus(isLoading, error, onDeleteCorrupt)
        } else if (totalPages > 0 && !isLoading) {
            // The VERTICAL page stack (1.2.52): pages compose in
            // one LazyColumn, top to bottom, starting at the
            // saved page. The stack's current page — the one the
            // indicator, the slider, the saved position and the
            // progress callback all follow — is the page occupying
            // the largest visible slice of the viewport
            // (ReaderScrollMath, from the list's own layout info).
            val listState = rememberLazyListState(
                initialFirstVisibleItemIndex = savedPage
            )
            val currentPage by remember {
                derivedStateOf {
                    val info = listState.layoutInfo
                    ReaderScrollMath.currentPageFromVisible(
                        info.visibleItemsInfo.map { item ->
                            val visiblePx = (
                                minOf(
                                    item.offset + item.size,
                                    info.viewportEndOffset
                                ) - maxOf(item.offset, info.viewportStartOffset)
                                ).coerceAtLeast(0)
                            ReaderScrollMath.VisibleSlice(item.index, visiblePx)
                        }
                    )
                }
            }
            ReaderStateProbe(showBars = showBars, currentPage = currentPage) // D-03 seam (see ReaderStateProbe.kt)
            var zoom by remember { mutableStateOf(1f) }
            var pan by remember { mutableStateOf(Offset.Zero) }
            var boxSize by remember { mutableStateOf(IntSize.Zero) }
            // The column's measured width: page heights and the
            // touch normalization derive from it (1.2.52).
            var columnWidthPx by remember { mutableStateOf(0) }
            // A second finger is down (1.2.52): the column stops
            // scrolling so the pinch owns the gesture — written
            // by the viewport's non-consuming pointer observer,
            // read by the column's userScrollEnabled.
            var multiTouch by remember { mutableStateOf(false) }
            // A pinch/pan gesture in progress (1.2.50): written
            // by the viewport's pointer observer (1.2.52), read
            // by the hi-res gate below. Before this, the hi-res
            // debounce ran from the last zoom VALUE change, so
            // a slow pinch pausing mid-gesture fired a full
            // hi-res render whose bitmap swap (and immediate
            // recycle of the old bitmap) flickered mid-gesture
            // — part of the reported zoom shake.
            var pinchActive by remember { mutableStateOf(false) }
            // Per-page hi-res marks (1.2.52): page -> the target
            // width its cache slot was last zoom-rendered at.
            // The vertical stack zoom-renders EVERY visible page
            // (the pager rendered only the current one), so the
            // marks are per page; eviction clears a page's mark
            // with its bitmap.
            val hiResApplied = remember { mutableStateMapOf<Int, Int>() }
            var sliderPos by remember { mutableStateOf<Float?>(null) }
            val bitmapCache = remember { mutableStateMapOf<Int, Bitmap>() }
            // Page render failures (1.2.47): a page whose render
            // returns null is marked here and its slot shows an
            // explicit error + retry (bumping the attempt re-runs
            // the render effect). Before this, a failed render left
            // a lone spinner on the black canvas forever — the
            // silent black screen of the doctor's device report.
            val failedPages = remember { mutableStateMapOf<Int, Boolean>() }
            val pageRenderAttempts = remember { mutableStateMapOf<Int, Int>() }
            // Pages whose FULL render already landed (or was
            // attempted) over the fast paint (1.2.50 staged
            // pipeline — see ReaderPagePipeline): the full stage
            // runs at most once per page per cache lifetime, and
            // eviction clears the mark with the bitmap.
            val fullResPages = remember { mutableStateMapOf<Int, Boolean>() }
            // PDFium calls are serialized twice over (1.2.52):
            // the library guards its native side with its own
            // global lock, and this reader additionally runs
            // every openPage/render/close sequence (base renders
            // + zoom re-renders) on its single render thread
            // under this lock, with every opened Page handle
            // closed in a finally block (1.2.37 hardening, kept).
            val renderLock = remember { Any() }

            var showRecents by remember { mutableStateOf(false) }
            var showGoToPage by remember { mutableStateOf(false) }
            var goToPageText by remember { mutableStateOf("") }

            // Text-layer UI state (1.2.37). Search hits are recomputed
            // (debounced) from the text index; currentHitIndex is the
            // hit prev/next navigation walks and the one drawn strong.
            var searchHits by remember { mutableStateOf<List<SearchHit>>(emptyList()) }
            var currentHitIndex by remember { mutableStateOf(-1) }
            // Text-highlight selection state (the mode flag itself is
            // hoisted to the outer scope — see its declaration). The
            // live selection rect is kept normalized like the saved
            // highlights.
            var selectionStart by remember { mutableStateOf<Offset?>(null) }
            var selectionEnd by remember { mutableStateOf<Offset?>(null) }
            // The page the live selection belongs to (1.2.52):
            // in the vertical stack several pages are composed
            // at once, so the selection is owned by ONE page —
            // the one the drag started on — and only that page
            // draws the live rect. -1 = no live selection.
            var selectionPage by remember { mutableStateOf(-1) }
            // A selection drag that matched no word (1.2.50):
            // the panel shows the corrective hint for a few
            // seconds instead of the drag silently doing
            // nothing (the old "the highlighter doesn't work"
            // experience).
            var selectionMissed by remember { mutableStateOf(false) }
            var showTextHighlights by remember { mutableStateOf(false) }
            var showOutline by remember { mutableStateOf(false) }
            // On-demand chrome popups (1.2.38 diet): zoom and
            // brightness live behind these, never as stacked sliders.
            var showZoomPopup by remember { mutableStateOf(false) }
            var showBrightnessPopup by remember { mutableStateOf(false) }
            // Premium chrome: the secondary tools (bookmark, display
            // mode, recents, outline, fullscreen) live ONLY behind
            // the top bar's single overflow button — this panel is
            // composed on demand and never as permanent chrome.
            var showToolsPanel by remember { mutableStateOf(false) }

            val renderScope = PdfRenderScope().apply {
                this.docSlot = pdfDocSlot
                this.renderDispatcher = renderDispatcher
                this.renderLock = renderLock
                this.getBoxSize = { boxSize }
                this.bitmapCache = bitmapCache
                this.coroutineScope = coroutineScope
            }
            val readerScope = PdfReaderScope().apply {
                this.listState = listState
                this.bitmapCache = bitmapCache
                this.failedPages = failedPages
                this.pageRenderAttempts = pageRenderAttempts
                this.fullResPages = fullResPages
                this.hiResApplied = hiResApplied
                this.coroutineScope = coroutineScope
                this.prefs = prefs
                this.pdfFile = pdfFile
                this.title = title
                this.onBack = onBack
                this.onProgress = onProgress
                this.onOpenRecent = onOpenRecent
                this.pageColorFilter = pageColorFilter
                this.highlightMarkColor = highlightMarkColor
                this.nightMode = nightMode
                this.warmMode = warmMode
                this.girlPaperMode = girlPaperMode
                this.saveTextHighlights = { with(outerScope) { saveTextHighlights() } }
                this.toggleBookmark = { page -> with(outerScope) { toggleBookmark(page) } }
                this.cycleDisplayMode = { with(outerScope) { cycleDisplayMode() } }
                this.resetHideBarTimer = { with(outerScope) { resetHideBarTimer() } }
                this.updateRecentPage = { page -> with(outerScope) { updateRecentPage(page) } }
                this.setSystemBarsVisible = { visible -> setSystemBarsVisible(visible) }
                this.renderStage = { page, stage -> with(renderScope) { renderStage(page, stage) } }
                this.recycleAfterFrame = { replaced, page, current -> with(renderScope) { recycleAfterFrame(replaced, page, current) } }
                this.renderPageBitmapFn = { page, scale, targetWidth, maxPx -> with(renderScope) { renderPageBitmap(page, scale, targetWidth, maxPx) } }
                this.getCurrentPage = { currentPage }
                this.getTotalPages = { totalPages }
                this.docSlot = pdfDocSlot
                this.getPageSizesPt = { pageSizesPt }
                this.getTextIndex = { textIndex }
                this.getTextLayerState = { textLayerState }
                this.getDisplayMode = { displayMode }
                this.getRecents = { recents }
                this.getZoom = { zoom }
                this.setZoom = { zoom = it }
                this.getPan = { pan }
                this.setPan = { pan = it }
                this.getBoxSize = { boxSize }
                this.setBoxSize = { boxSize = it }
                this.getColumnWidthPx = { columnWidthPx }
                this.setColumnWidthPx = { columnWidthPx = it }
                this.getMultiTouch = { multiTouch }
                this.setMultiTouch = { multiTouch = it }
                this.getPinchActive = { pinchActive }
                this.setPinchActive = { pinchActive = it }
                this.getSliderPos = { sliderPos }
                this.setSliderPos = { sliderPos = it }
                this.getTextHighlightMode = { textHighlightMode }
                this.setTextHighlightMode = { textHighlightMode = it }
                this.getShowBars = { showBars }
                this.setShowBars = { showBars = it }
                this.getBrightness = { brightness }
                this.setBrightness = { brightness = it }
                this.getIsFullscreen = { isFullscreen }
                this.setIsFullscreen = { isFullscreen = it }
                this.getShowBookmarks = { showBookmarks }
                this.setShowBookmarks = { showBookmarks = it }
                this.getShowSearch = { showSearch }
                this.setShowSearch = { showSearch = it }
                this.getSearchQuery = { searchQuery }
                this.setSearchQuery = { searchQuery = it }
                this.getBookmarks = { bookmarks }
                this.getShowRecents = { showRecents }
                this.setShowRecents = { showRecents = it }
                this.getShowGoToPage = { showGoToPage }
                this.setShowGoToPage = { showGoToPage = it }
                this.getGoToPageText = { goToPageText }
                this.setGoToPageText = { goToPageText = it }
                this.getSearchHits = { searchHits }
                this.setSearchHits = { searchHits = it }
                this.getCurrentHitIndex = { currentHitIndex }
                this.setCurrentHitIndex = { currentHitIndex = it }
                this.getSelectionStart = { selectionStart }
                this.setSelectionStart = { selectionStart = it }
                this.getSelectionEnd = { selectionEnd }
                this.setSelectionEnd = { selectionEnd = it }
                this.getSelectionPage = { selectionPage }
                this.setSelectionPage = { selectionPage = it }
                this.getSelectionMissed = { selectionMissed }
                this.setSelectionMissed = { selectionMissed = it }
                this.getShowTextHighlights = { showTextHighlights }
                this.setShowTextHighlights = { showTextHighlights = it }
                this.getShowOutline = { showOutline }
                this.setShowOutline = { showOutline = it }
                this.getShowZoomPopup = { showZoomPopup }
                this.setShowZoomPopup = { showZoomPopup = it }
                this.getShowBrightnessPopup = { showBrightnessPopup }
                this.setShowBrightnessPopup = { showBrightnessPopup = it }
                this.getShowToolsPanel = { showToolsPanel }
                this.setShowToolsPanel = { showToolsPanel = it }
                this.getTextHighlights = { textHighlights }
                this.setTextHighlights = { textHighlights = it }
                this.getFirstPagePainted = { firstPagePainted }
                this.setFirstPagePainted = { firstPagePainted = it }
            }
            readerScope.PdfPageTurnEffects()
            readerScope.PdfSearchEffects()
            readerScope.PdfEvictionEffect()
            readerScope.PdfHiResEffects()
            readerScope.PdfPagesViewport()
            PdfViewerChrome(readerScope)
            readerScope.PdfViewerDialogs()
        }
    }
}
