package sy.medpro.watani.ui.library

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.unit.IntSize
import com.squareup.moshi.JsonAdapter
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import sy.medpro.watani.data.BookTextIndex
import sy.medpro.watani.data.PdfPagePoints
import sy.medpro.watani.data.SearchHit
import java.io.File

/**
 * D16-G host bundles for the PdfViewerScreen split (Wave 5 / D-16,
 * HostBundles pattern from D16-F): the reader's state stays owned by
 * PdfViewerScreen; the extracted hosts receive it through these scope
 * classes. Value properties are backed by getter/setter lambdas the
 * parent wires to its own delegated state, so an unqualified name
 * inside an extracted body reads and writes the parent's variable —
 * the moved bodies stay verbatim.
 *
 * Lazy PdfDocument geography (D16-G fix 3, CI runs 47444321679 +
 * 47448791730): no scope in this file names
 * io.legere.pdfiumandroid.PdfDocument in any field, property or
 * lambda signature — the document travels as Any? through these
 * bundles and is cast back only inside PdfEngineTouch.kt (open +
 * text layer) and PdfPageRender.kt (render path), files loaded
 * only on a successful open/render path. Fix 2 carried Any? here
 * too but left a checkcast and the OpenedBook type inside
 * PdfViewerEffects.kt; loading that file's class at the
 * text-layer effect call (PdfViewerScreen line 402) dragged
 * PdfDocument in, so the cure also moves every document touch
 * behind the stored lambdas below (openBook / loadPdfiumIndex),
 * built by PdfViewerScreen and invoked only under the parent's
 * (d4b2544) effect conditions. At the parent the document was a
 * local of the single PdfViewerScreen file and no type built at
 * composable entry carried it; a PdfDocument-typed member here
 * loads the class (compiled for Java 21) on the unit-test
 * runtime (Java 17) the moment the composable is entered,
 * before the open effect's armor can turn the failure into the
 * reader's error state.
 *
 * Fix 4 (CI run 47452448291) generalises the invariant: fix 3
 * left the host's own state declaration typed PdfDocument? in
 * PdfViewerScreen, and every preamble lambda that captured
 * that local — first of all the line-402 textFxScope
 * getPdfiumDoc lambda `{ pdfiumDoc }` — was a synthetic class
 * carrying a PdfDocument-typed capture field, created
 * unconditionally at entry for every book, corrupt ones
 * included. The document now lives in PdfDocSlot (a holder
 * whose snapshot field is Any? and which names no engine type
 * at all); every scope below holds the slot instead of a
 * document getter lambda, the PdfOpenScope open / apply fields
 * carry Any? instead of OpenedBook (whose document field made
 * its class load the same way), and the only casts back live
 * in PdfEngineTouch.kt and PdfPageRender.kt. */
internal class PdfOuterScope {
    lateinit var prefs: SharedPreferences
    lateinit var pdfFile: File
    lateinit var title: String
    var textHighlightAdapter: JsonAdapter<List<TextHighlightDto>>? = null
    var recentAdapter: JsonAdapter<List<ReaderRecentDto>>? = null
    var bookmarkAdapter: JsonAdapter<List<Int>>? = null
    lateinit var coroutineScope: CoroutineScope
    lateinit var getTextHighlights: () -> List<TextHighlightDto>
    lateinit var setTextHighlights: (List<TextHighlightDto>) -> Unit
    var textHighlights: List<TextHighlightDto>
        get() = getTextHighlights()
        set(value) { setTextHighlights(value) }
    lateinit var getRecents: () -> List<ReaderRecentDto>
    lateinit var setRecents: (List<ReaderRecentDto>) -> Unit
    var recents: List<ReaderRecentDto>
        get() = getRecents()
        set(value) { setRecents(value) }
    lateinit var getBookmarks: () -> Set<Int>
    lateinit var setBookmarks: (Set<Int>) -> Unit
    var bookmarks: Set<Int>
        get() = getBookmarks()
        set(value) { setBookmarks(value) }
    lateinit var getDisplayMode: () -> String
    lateinit var setDisplayMode: (String) -> Unit
    var displayMode: String
        get() = getDisplayMode()
        set(value) { setDisplayMode(value) }
    lateinit var getHideBarJob: () -> kotlinx.coroutines.Job?
    lateinit var setHideBarJob: (kotlinx.coroutines.Job?) -> Unit
    var hideBarJob: kotlinx.coroutines.Job?
        get() = getHideBarJob()
        set(value) { setHideBarJob(value) }
    lateinit var getShowBars: () -> Boolean
    lateinit var setShowBars: (Boolean) -> Unit
    var showBars: Boolean
        get() = getShowBars()
        set(value) { setShowBars(value) }
    lateinit var getTextHighlightMode: () -> Boolean
    val textHighlightMode: Boolean
        get() = getTextHighlightMode()
}

/** Scope for the book-open effect (PdfViewerEffects.kt). */
internal class PdfOpenScope {
    lateinit var context: Context
    lateinit var prefs: SharedPreferences
    lateinit var renderDispatcher: CoroutineDispatcher
    lateinit var pdfFile: File
    var highlightAdapter: JsonAdapter<List<HighlightStrokeDto>>? = null
    var annotationAdapter: JsonAdapter<List<PdfAnnotationDto>>? = null
    var textHighlightAdapter: JsonAdapter<List<TextHighlightDto>>? = null
    lateinit var loadBookmarks: () -> Unit
    lateinit var loadRecents: () -> Unit
    lateinit var saveTextHighlights: () -> Unit
    lateinit var recordRecent: (Int, Int) -> Unit
    lateinit var getTextHighlights: () -> List<TextHighlightDto>
    lateinit var setTextHighlights: (List<TextHighlightDto>) -> Unit
    var textHighlights: List<TextHighlightDto>
        get() = getTextHighlights()
        set(value) { setTextHighlights(value) }
    lateinit var setParcelFd: (ParcelFileDescriptor?) -> Unit
    var parcelFd: ParcelFileDescriptor?
        get() = null
        set(value) { setParcelFd(value) }
    lateinit var openBook: suspend () -> Any?
    lateinit var applyOpenedBook: (Any?) -> Unit
    lateinit var setPageSizesPt: (List<PdfPagePoints>) -> Unit
    var pageSizesPt: List<PdfPagePoints>
        get() = emptyList()
        set(value) { setPageSizesPt(value) }
    lateinit var getTotalPages: () -> Int
    lateinit var setTotalPages: (Int) -> Unit
    var totalPages: Int
        get() = getTotalPages()
        set(value) { setTotalPages(value) }
    lateinit var setSavedPage: (Int) -> Unit
    var savedPage: Int
        get() = 0
        set(value) { setSavedPage(value) }
    lateinit var setError: (String?) -> Unit
    var error: String?
        get() = null
        set(value) { setError(value) }
    lateinit var setIsLoading: (Boolean) -> Unit
    var isLoading: Boolean
        get() = false
        set(value) { setIsLoading(value) }
}

/** Scope for the text-layer extraction effect (PdfViewerEffects.kt). */
internal class PdfTextFxScope {
    lateinit var context: Context
    lateinit var pdfFile: File
    lateinit var docSlot: PdfDocSlot
    val pdfiumDoc: Any?
        get() = docSlot.doc
    lateinit var getPageSizesPt: () -> List<PdfPagePoints>
    val pageSizesPt: List<PdfPagePoints>
        get() = getPageSizesPt()
    lateinit var getFirstPagePainted: () -> Boolean
    val firstPagePainted: Boolean
        get() = getFirstPagePainted()
    lateinit var getTextLayerState: () -> TextLayerState
    lateinit var setTextLayerState: (TextLayerState) -> Unit
    var textLayerState: TextLayerState
        get() = getTextLayerState()
        set(value) { setTextLayerState(value) }
    lateinit var setTextIndex: (BookTextIndex?) -> Unit
    var textIndex: BookTextIndex?
        get() = null
        set(value) { setTextIndex(value) }
    lateinit var loadPdfiumIndex: suspend (Any?) -> BookTextIndex?
}

/** Scope for the page-render pipeline helpers (PdfPageRender.kt). */
internal class PdfRenderScope {
    lateinit var docSlot: PdfDocSlot
    val pdfiumDoc: Any?
        get() = docSlot.doc
    lateinit var renderDispatcher: CoroutineDispatcher
    lateinit var renderLock: Any
    lateinit var getBoxSize: () -> IntSize
    val boxSize: IntSize
        get() = getBoxSize()
    lateinit var bitmapCache: SnapshotStateMap<Int, Bitmap>
    lateinit var coroutineScope: CoroutineScope
}

/** Scope for the whole reading session: viewport, pages, chrome and
 * dialogs (PdfViewerPages.kt / PdfTextLayer.kt / PdfViewerChrome.kt /
 * PdfViewerPanels.kt / PdfViewerDialogs.kt / PdfViewerEffects.kt). */
internal class PdfReaderScope {
    lateinit var listState: LazyListState
    lateinit var bitmapCache: SnapshotStateMap<Int, Bitmap>
    lateinit var failedPages: SnapshotStateMap<Int, Boolean>
    lateinit var pageRenderAttempts: SnapshotStateMap<Int, Int>
    lateinit var fullResPages: SnapshotStateMap<Int, Boolean>
    lateinit var hiResApplied: SnapshotStateMap<Int, Int>
    lateinit var coroutineScope: CoroutineScope
    lateinit var prefs: SharedPreferences
    lateinit var pdfFile: File
    lateinit var title: String
    lateinit var onBack: () -> Unit
    var onProgress: ((Int, Int) -> Unit)? = null
    var onOpenRecent: ((File, String) -> Unit)? = null
    var pageColorFilter: ColorFilter? = null
    // Not lateinit: Color is a value class and lateinit is forbidden on
    // value-class-typed properties. The parent wires this at scope
    // construction (PdfViewerScreen) before any use, exactly as it did
    // the lateinit fields; Color.Unspecified is the never-read default.
    var highlightMarkColor: Color = Color.Unspecified
    var nightMode: Boolean = false
    var warmMode: Boolean = false
    var girlPaperMode: Boolean = false
    lateinit var saveTextHighlights: () -> Unit
    lateinit var toggleBookmark: (Int) -> Unit
    lateinit var cycleDisplayMode: () -> Unit
    lateinit var resetHideBarTimer: () -> Unit
    lateinit var updateRecentPage: (Int) -> Unit
    lateinit var setSystemBarsVisible: (Boolean) -> Unit
    lateinit var renderStage: suspend (Int, ReaderPagePipeline.Stage) -> Bitmap?
    lateinit var recycleAfterFrame: (Bitmap?, Int, Bitmap) -> Unit
    lateinit var renderPageBitmapFn: suspend (Int, Float, Int, Int) -> Bitmap?

    /** Delegates to the PdfRenderScope extension of the same name in
     * PdfPageRender.kt (wired by the parent through
     * [renderPageBitmapFn], the renderStage/recycleAfterFrame pattern):
     * the hi-res effect calls it with named arguments, which a lambda
     * property cannot accept, so the member carries the real signature. */
    suspend fun renderPageBitmap(
        page: Int,
        scaleFactor: Float,
        targetWidthPx: Int = 0,
        maxPixels: Int = 0
    ): Bitmap? = renderPageBitmapFn(page, scaleFactor, targetWidthPx, maxPixels)
    lateinit var getCurrentPage: () -> Int
    val currentPage: Int
        get() = getCurrentPage()
    lateinit var getTotalPages: () -> Int
    val totalPages: Int
        get() = getTotalPages()
    lateinit var docSlot: PdfDocSlot
    val pdfiumDoc: Any?
        get() = docSlot.doc
    lateinit var getPageSizesPt: () -> List<PdfPagePoints>
    val pageSizesPt: List<PdfPagePoints>
        get() = getPageSizesPt()
    lateinit var getTextIndex: () -> BookTextIndex?
    val textIndex: BookTextIndex?
        get() = getTextIndex()
    lateinit var getTextLayerState: () -> TextLayerState
    val textLayerState: TextLayerState
        get() = getTextLayerState()
    lateinit var getDisplayMode: () -> String
    val displayMode: String
        get() = getDisplayMode()
    lateinit var getRecents: () -> List<ReaderRecentDto>
    val recents: List<ReaderRecentDto>
        get() = getRecents()
    lateinit var getZoom: () -> Float
    lateinit var setZoom: (Float) -> Unit
    var zoom: Float
        get() = getZoom()
        set(value) { setZoom(value) }
    lateinit var getPan: () -> Offset
    lateinit var setPan: (Offset) -> Unit
    var pan: Offset
        get() = getPan()
        set(value) { setPan(value) }
    lateinit var getBoxSize: () -> IntSize
    lateinit var setBoxSize: (IntSize) -> Unit
    var boxSize: IntSize
        get() = getBoxSize()
        set(value) { setBoxSize(value) }
    lateinit var getColumnWidthPx: () -> Int
    lateinit var setColumnWidthPx: (Int) -> Unit
    var columnWidthPx: Int
        get() = getColumnWidthPx()
        set(value) { setColumnWidthPx(value) }
    lateinit var getMultiTouch: () -> Boolean
    lateinit var setMultiTouch: (Boolean) -> Unit
    var multiTouch: Boolean
        get() = getMultiTouch()
        set(value) { setMultiTouch(value) }
    lateinit var getPinchActive: () -> Boolean
    lateinit var setPinchActive: (Boolean) -> Unit
    var pinchActive: Boolean
        get() = getPinchActive()
        set(value) { setPinchActive(value) }
    lateinit var getSliderPos: () -> Float?
    lateinit var setSliderPos: (Float?) -> Unit
    var sliderPos: Float?
        get() = getSliderPos()
        set(value) { setSliderPos(value) }
    lateinit var getTextHighlightMode: () -> Boolean
    lateinit var setTextHighlightMode: (Boolean) -> Unit
    var textHighlightMode: Boolean
        get() = getTextHighlightMode()
        set(value) { setTextHighlightMode(value) }
    lateinit var getShowBars: () -> Boolean
    lateinit var setShowBars: (Boolean) -> Unit
    var showBars: Boolean
        get() = getShowBars()
        set(value) { setShowBars(value) }
    lateinit var getBrightness: () -> Float
    lateinit var setBrightness: (Float) -> Unit
    var brightness: Float
        get() = getBrightness()
        set(value) { setBrightness(value) }
    lateinit var getIsFullscreen: () -> Boolean
    lateinit var setIsFullscreen: (Boolean) -> Unit
    var isFullscreen: Boolean
        get() = getIsFullscreen()
        set(value) { setIsFullscreen(value) }
    lateinit var getShowBookmarks: () -> Boolean
    lateinit var setShowBookmarks: (Boolean) -> Unit
    var showBookmarks: Boolean
        get() = getShowBookmarks()
        set(value) { setShowBookmarks(value) }
    lateinit var getShowSearch: () -> Boolean
    lateinit var setShowSearch: (Boolean) -> Unit
    var showSearch: Boolean
        get() = getShowSearch()
        set(value) { setShowSearch(value) }
    lateinit var getSearchQuery: () -> String
    lateinit var setSearchQuery: (String) -> Unit
    var searchQuery: String
        get() = getSearchQuery()
        set(value) { setSearchQuery(value) }
    lateinit var getBookmarks: () -> Set<Int>
    var bookmarks: Set<Int>
        get() = getBookmarks()
        set(_) {}
    lateinit var getShowRecents: () -> Boolean
    lateinit var setShowRecents: (Boolean) -> Unit
    var showRecents: Boolean
        get() = getShowRecents()
        set(value) { setShowRecents(value) }
    lateinit var getShowGoToPage: () -> Boolean
    lateinit var setShowGoToPage: (Boolean) -> Unit
    var showGoToPage: Boolean
        get() = getShowGoToPage()
        set(value) { setShowGoToPage(value) }
    lateinit var getGoToPageText: () -> String
    lateinit var setGoToPageText: (String) -> Unit
    var goToPageText: String
        get() = getGoToPageText()
        set(value) { setGoToPageText(value) }
    lateinit var getSearchHits: () -> List<SearchHit>
    lateinit var setSearchHits: (List<SearchHit>) -> Unit
    var searchHits: List<SearchHit>
        get() = getSearchHits()
        set(value) { setSearchHits(value) }
    lateinit var getCurrentHitIndex: () -> Int
    lateinit var setCurrentHitIndex: (Int) -> Unit
    var currentHitIndex: Int
        get() = getCurrentHitIndex()
        set(value) { setCurrentHitIndex(value) }
    lateinit var getSelectionStart: () -> Offset?
    lateinit var setSelectionStart: (Offset?) -> Unit
    var selectionStart: Offset?
        get() = getSelectionStart()
        set(value) { setSelectionStart(value) }
    lateinit var getSelectionEnd: () -> Offset?
    lateinit var setSelectionEnd: (Offset?) -> Unit
    var selectionEnd: Offset?
        get() = getSelectionEnd()
        set(value) { setSelectionEnd(value) }
    lateinit var getSelectionPage: () -> Int
    lateinit var setSelectionPage: (Int) -> Unit
    var selectionPage: Int
        get() = getSelectionPage()
        set(value) { setSelectionPage(value) }
    lateinit var getSelectionMissed: () -> Boolean
    lateinit var setSelectionMissed: (Boolean) -> Unit
    var selectionMissed: Boolean
        get() = getSelectionMissed()
        set(value) { setSelectionMissed(value) }
    lateinit var getShowTextHighlights: () -> Boolean
    lateinit var setShowTextHighlights: (Boolean) -> Unit
    var showTextHighlights: Boolean
        get() = getShowTextHighlights()
        set(value) { setShowTextHighlights(value) }
    lateinit var getShowOutline: () -> Boolean
    lateinit var setShowOutline: (Boolean) -> Unit
    var showOutline: Boolean
        get() = getShowOutline()
        set(value) { setShowOutline(value) }
    lateinit var getShowZoomPopup: () -> Boolean
    lateinit var setShowZoomPopup: (Boolean) -> Unit
    var showZoomPopup: Boolean
        get() = getShowZoomPopup()
        set(value) { setShowZoomPopup(value) }
    lateinit var getShowBrightnessPopup: () -> Boolean
    lateinit var setShowBrightnessPopup: (Boolean) -> Unit
    var showBrightnessPopup: Boolean
        get() = getShowBrightnessPopup()
        set(value) { setShowBrightnessPopup(value) }
    lateinit var getShowToolsPanel: () -> Boolean
    lateinit var setShowToolsPanel: (Boolean) -> Unit
    var showToolsPanel: Boolean
        get() = getShowToolsPanel()
        set(value) { setShowToolsPanel(value) }
    lateinit var getTextHighlights: () -> List<TextHighlightDto>
    lateinit var setTextHighlights: (List<TextHighlightDto>) -> Unit
    var textHighlights: List<TextHighlightDto>
        get() = getTextHighlights()
        set(value) { setTextHighlights(value) }
    lateinit var getFirstPagePainted: () -> Boolean
    lateinit var setFirstPagePainted: (Boolean) -> Unit
    var firstPagePainted: Boolean
        get() = getFirstPagePainted()
        set(value) { setFirstPagePainted(value) }
}
