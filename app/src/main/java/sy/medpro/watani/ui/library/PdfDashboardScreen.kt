@file:Suppress(
    "MagicNumber", "LongParameterList", "LongMethod",
    "CyclomaticComplexMethod", "TooGenericExceptionCaught",
    "SwallowedException"
) // dashboard layout/geometry literals

package sy.medpro.watani.ui.library

import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.ThmanyahFontFamily
import java.io.File

/**
 * قارئ PDF الوحيد (1.2.101، أمر المالك): وضع القراءة القديم
 * محذوف نهائياً. التقليب عمودي دائماً بصفحة صفحة، وزر
 * «داشبورد» وضع تفعيلي فقط: يظهر الحواف المنقطة الموسعة
 * وأدوات الكتابة، وإيقافه يرجع صفحة نظيفة تملأ الشاشة مع
 * بقاء التقليب العمودي والتكبير بإصبعين وتظليل الكلمة.
 */

private val DashPaper = Color(0xFFFBF6EC)
internal val DashInkColors = listOf(
    Color(0xFF5E1224), Color(0xFF1D4ED8), Color(0xFF15803D),
    Color(0xFFDC2626), Color(0xFF111111), Color(0xFFC2A059)
)
internal val DashWidths = listOf(0.0022f, 0.004f, 0.007f)

internal class DashEditState {
    var tool by mutableStateOf(DashTool.PEN)
    var penType by mutableStateOf(DashPenType.FOUNTAIN)
    var color by mutableStateOf(DashInkColors.first())
    var widthFrac by mutableStateOf(DashWidths[1])
    var fingerprint by mutableStateOf<String?>(null)
    var transform by mutableStateOf(DashTransform())
    var live by mutableStateOf<DashStroke?>(null)
    var liveTick by mutableStateOf(0)
    var paperStyle by mutableStateOf(DashPaperStyle.DOTTED)
    var lassoRect by mutableStateOf<FloatArray?>(null)
    var spaceLineY by mutableStateOf<Float?>(null)
    val strokesByPage = mutableStateMapOf<Int, List<DashStroke>>()
    val undoByPage = mutableStateMapOf<Int, List<List<DashStroke>>>()
    val redoByPage = mutableStateMapOf<Int, List<List<DashStroke>>>()
}

/** Recycle [old] only when this surface rendered it: never the
 * shared reading-cache seed, never the bitmap just installed. */
private fun recycleOwned(old: Bitmap?, installed: Bitmap, seed: Bitmap?) {
    if (old == null || old === installed || old === seed) return
    if (!old.isRecycled) old.recycle()
}

@Composable
internal fun PdfDashboardEditSurface(
    pdfFile: File,
    title: String,
    initialPage: Int,
    initialBitmap: Bitmap? = null,
    totalPages: Int,
    pageAspectFor: (Int) -> Float,
    renderPageFast: suspend (Int) -> Bitmap?,
    renderPageFull: suspend (Int) -> Bitmap?,
    notesFor: (Int) -> List<String>,
    onClose: (Int) -> Unit,
    onTextSelect: (Int, DashPoint, DashPoint) -> Unit = { _, _, _ -> },
    onTapPage: (Int, DashPoint) -> Unit = { _, _ -> },
    onPageChange: (Int) -> Unit = {},
    onPagePainted: () -> Unit = {},
    nightMode: Boolean = false,
    onReaderError: (Throwable) -> Unit = {},
    password: String? = null,
    textHighlightRectsFor: (Int) -> List<sy.medpro.watani.data.WordBox> = { emptyList() }
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state = remember(pdfFile.absolutePath) {
        DashEditState().also { it.tool = DashTool.HAND }
    }
    // 1.2.101: one vertical-flipping surface. The dashboard
    // is an activation toggle (dotted expanded margins +
    // writing), never a separate reading mode.
    var dashboardActive by remember(pdfFile.absolutePath) { mutableStateOf(false) }
    var fullscreen by remember(pdfFile.absolutePath) { mutableStateOf(false) }
    val safeTotal = totalPages.coerceAtLeast(1)
    val pagerState = rememberPagerState(
        initialPage = initialPage.coerceIn(0, safeTotal - 1)
    ) { safeTotal }
    // 1.2.113: in plain reading the pager is not composed, so its
    // currentPage never moved and the fullscreen counter/buttons
    // froze on page 1. displayPage is the one source of truth,
    // fed by the open reader, the pager and the page buttons.
    var displayPage by rememberSaveable(pdfFile.absolutePath) {
        mutableStateOf(initialPage.coerceIn(0, safeTotal - 1))
    }
    val page = displayPage
    var plainTarget by rememberSaveable(pdfFile.absolutePath) {
        mutableStateOf(initialPage.coerceIn(0, safeTotal - 1))
    }
    var pagerLive by remember(pdfFile.absolutePath) { mutableStateOf(false) }
    LaunchedEffect(dashboardActive, state.tool) {
        if (dashboardActive || state.tool != DashTool.HAND) {
            pagerState.scrollToPage(displayPage)
            pagerLive = true
        } else {
            pagerLive = false
        }
    }
    val bitmaps = remember(pdfFile.absolutePath) {
        mutableStateMapOf<Int, Bitmap>().apply {
            initialBitmap?.takeIf { !it.isRecycled }?.let {
                put(initialPage.coerceIn(0, safeTotal - 1), it)
            }
        }
    }
    val renderFailedPages = remember(pdfFile.absolutePath) {
        mutableStateMapOf<Int, Boolean>()
    }
    val renderAttempts = remember(pdfFile.absolutePath) {
        mutableStateMapOf<Int, Int>()
    }
    val marginFrac by animateFloatAsState(
        targetValue = if (dashboardActive) 0.075f else 0f,
        animationSpec = tween(260),
        label = sy.medpro.watani.data.tr("dashboardMargins")
    )

    BackHandler {
        if (fullscreen) {
            fullscreen = false
        } else if (dashboardActive) {
            dashboardActive = false
            state.tool = DashTool.HAND
        } else {
            onClose(page)
        }
    }

    // Fingerprint once per book (not per page), off the main thread.
    LaunchedEffect(pdfFile.absolutePath) {
        state.fingerprint = withContext(Dispatchers.IO) {
            runCatching { PdfDashboardStore.fingerprint(pdfFile) }.getOrNull()
        }
    }

    // Settled page = the page the student is on: report it,
    // reset zoom for the new page, and bound bitmap memory to
    // the neighbourhood (vertical flipping renders neighbours).
    LaunchedEffect(pagerState.settledPage) {
        val settled = pagerState.settledPage
        if (pagerLive) {
            displayPage = settled
            plainTarget = settled
        }
        state.live = null
        state.transform = DashTransform()
        onPageChange(settled)
        val far = bitmaps.keys.filter { kotlin.math.abs(it - settled) > 2 }
        far.forEach { pg ->
            bitmaps.remove(pg)?.let {
                if (it !== initialBitmap && !it.isRecycled) it.recycle()
            }
        }
    }
    DisposableEffect(pdfFile.absolutePath) {
        onDispose {
            bitmaps.values.forEach {
                if (it !== initialBitmap && !it.isRecycled) it.recycle()
            }
            bitmaps.clear()
        }
    }

    // Ordered single-thread saves: two rapid strokes can never
    // land out of order and resurrect older ink (reader audit).
    val saveDispatcher = remember {
        Dispatchers.IO.limitedParallelism(1)
    }

    fun autosave(forPage: Int) {
        val fp = state.fingerprint ?: return
        val snapshot = state.strokesByPage[forPage].orEmpty()
        scope.launch(saveDispatcher) {
            PdfDashboardStore.save(context, fp, forPage, snapshot)
        }
    }

    fun commit(forPage: Int, next: List<DashStroke>) {
        state.undoByPage[forPage] =
            state.undoByPage[forPage].orEmpty() +
            listOf(state.strokesByPage[forPage].orEmpty())
        state.redoByPage[forPage] = emptyList()
        state.strokesByPage[forPage] = next
        autosave(forPage)
    }

    fun goToPage(target: Int) {
        val clamped = target.coerceIn(0, safeTotal - 1)
        if (clamped != page) {
            displayPage = clamped
            plainTarget = clamped
            onPageChange(clamped)
            autosave(page)
            state.live = null
            state.transform = DashTransform()
            scope.launch { pagerState.animateScrollToPage(clamped) }
        }
    }

    var wasLandscape by remember(pdfFile.absolutePath) {
        mutableStateOf<Boolean?>(null)
    }
    Box(
        Modifier.fillMaxSize().background(DashPaper)
            .onSizeChanged { sz ->
                val land = sz.width > sz.height
                if (wasLandscape != null && wasLandscape != land) {
                    state.transform = DashTransform()
                }
                wasLandscape = land
            }
            .semantics {
                contentDescription = sy.medpro.watani.data.tr("داشبورد تعديل الصفحة $PDF_DASHBOARD_MARKER")
            }
    ) {
        if (!dashboardActive && state.tool == DashTool.HAND) {
            // 1.2.112: plain reading on the ready-made
            // open-source reader; dashboard/text-select keep
            // our ink surface at the same page.
            PdfOpenReader(
                pdfFile = pdfFile,
                initialPage = page,
                targetPage = plainTarget,
                nightMode = nightMode,
                password = password,
                onPageChange = { newPage ->
                    plainTarget = newPage
                    if (newPage != displayPage) {
                        displayPage = newPage
                        scope.launch { pagerState.scrollToPage(newPage) }
                        onPageChange(newPage)
                    }
                },
                onError = onReaderError
            )
        } else VerticalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize()
                .semantics { contentDescription = sy.medpro.watani.data.tr("تقليب عمودي بين الصفحات") },
            beyondViewportPageCount = 1,
            // Hand flips vertically; writing/text-select own
            // the finger, zoomed hand pans. Buttons always flip.
            userScrollEnabled = state.tool == DashTool.HAND &&
                state.transform.scale <= 1.05f
        ) { pg ->
            DashboardPage(
                page = pg,
                state = state,
                dashboardActive = dashboardActive,
                marginFrac = marginFrac,
                isCurrent = pg == page,
                bitmap = bitmaps[pg],
                renderFailed = renderFailedPages[pg] == true,
                renderAttempt = renderAttempts[pg] ?: 0,
                pageAspect = pageAspectFor(pg),
                textHighlightRects = textHighlightRectsFor(pg),
                fingerprint = state.fingerprint,
                pdfFile = pdfFile,
                renderPageFast = renderPageFast,
                renderPageFull = renderPageFull,
                onBitmap = { bmp ->
                    val old = bitmaps[pg]
                    bitmaps[pg] = bmp
                    recycleOwned(old, bmp, initialBitmap)
                    renderFailedPages[pg] = false
                    if (pg == page) onPagePainted()
                },
                onRenderFailed = { renderFailedPages[pg] = true },
                onRetry = { renderAttempts[pg] = (renderAttempts[pg] ?: 0) + 1 },
                onCommit = { next -> commit(pg, next) },
                onLiveStrokes = { next -> state.strokesByPage[pg] = next },
                onEraseDone = { before ->
                    state.undoByPage[pg] =
                        state.undoByPage[pg].orEmpty() + listOf(before)
                    state.redoByPage[pg] = emptyList()
                    autosave(pg)
                },
                onTextSelect = { a, b -> onTextSelect(pg, a, b) },
                onTapPage = { point -> onTapPage(pg, point) }
            )
        }
        if (!fullscreen) DashTopBar(
            title = title,
            page = page,
            totalPages = totalPages,
            state = state,
            dashboardActive = dashboardActive,
            onDone = {
                if (dashboardActive) {
                    autosave(page)
                    dashboardActive = false
                    state.tool = DashTool.HAND
                } else {
                    onClose(page)
                }
            },
            onPrev = { goToPage(page - 1) },
            onNext = { goToPage(page + 1) }
        )
        // Big side page buttons (1.2.93): page turning without
        // hunting the small top arrows.
        if (!fullscreen) DashSideNavButton(
            label = sy.medpro.watani.data.tr("↑"), description = "الصفحة السابقة عمودياً",
            enabled = page > 0,
            modifier = Modifier.align(Alignment.CenterStart)
                .padding(start = 6.dp)
        ) { goToPage(page - 1) }
        if (!fullscreen) DashSideNavButton(
            label = sy.medpro.watani.data.tr("↓"), description = "الصفحة التالية عمودياً",
            enabled = page < totalPages - 1,
            modifier = Modifier.align(Alignment.CenterEnd)
                .padding(end = 6.dp)
        ) { goToPage(page + 1) }
        if (fullscreen) {
            // Fullscreen keeps page turning (owner trapped with
            // no way to change pages): thin exit + counter on
            // top, thin prev/next at the sides, swipe also turns.
            Row(
                Modifier.align(Alignment.TopEnd).statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(sy.medpro.watani.data.tr("${page + 1} / $totalPages"),
                    Modifier.clip(RoundedCornerShape(50))
                        .background(MaroonPrimary.copy(alpha = 0.85f))
                        .border(1.dp, GoldAccent, RoundedCornerShape(50))
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                        .semantics { contentDescription = sy.medpro.watani.data.tr("رقم الصفحة بملء الشاشة") },
                    fontFamily = ThmanyahFontFamily, fontSize = 12.sp,
                    fontWeight = FontWeight.Bold, color = Color.White,
                    maxLines = 1
                )
                Text(sy.medpro.watani.data.tr("خروج من ملء الشاشة"),
                    Modifier.clip(RoundedCornerShape(50))
                        .background(MaroonPrimary.copy(alpha = 0.85f))
                        .border(1.dp, GoldAccent, RoundedCornerShape(50))
                        .clickable { fullscreen = false }
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                        .semantics { contentDescription = sy.medpro.watani.data.tr("خروج من ملء الشاشة") },
                    fontFamily = ThmanyahFontFamily, fontSize = 12.sp,
                    fontWeight = FontWeight.Bold, color = Color.White,
                    maxLines = 1
                )
            }
            DashSideNavButton(
                label = sy.medpro.watani.data.tr("↑"), description = "الصفحة السابقة بملء الشاشة",
                enabled = page > 0,
                modifier = Modifier.align(Alignment.CenterStart)
                    .padding(start = 6.dp)
            ) { goToPage(page - 1) }
            DashSideNavButton(
                label = sy.medpro.watani.data.tr("↓"), description = "الصفحة التالية بملء الشاشة",
                enabled = page < totalPages - 1,
                modifier = Modifier.align(Alignment.CenterEnd)
                    .padding(end = 6.dp)
            ) { goToPage(page + 1) }
        } else if (!dashboardActive) {
            DashReadingBar(
                selecting = state.tool == DashTool.TEXT_SELECT,
                modifier = Modifier.align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                onDashboard = { dashboardActive = true; state.tool = DashTool.PEN },
                onToggleSelect = {
                    state.tool = if (state.tool == DashTool.TEXT_SELECT) {
                        DashTool.HAND
                    } else {
                        DashTool.TEXT_SELECT
                    }
                },
                onFullscreen = { state.transform = DashTransform(); fullscreen = true }
            )
        } else DashFloatingToolbar(
            state = state,
            modifier = Modifier.align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            onUndo = {
                val prev = state.undoByPage[page]?.lastOrNull()
                if (prev != null) {
                    state.redoByPage[page] = state.redoByPage[page].orEmpty() +
                        listOf(state.strokesByPage[page].orEmpty())
                    state.undoByPage[page] = state.undoByPage[page].orEmpty().dropLast(1)
                    state.strokesByPage[page] = prev
                    autosave(page)
                }
            },
            onRedo = {
                val next = state.redoByPage[page]?.lastOrNull()
                if (next != null) {
                    state.undoByPage[page] = state.undoByPage[page].orEmpty() +
                        listOf(state.strokesByPage[page].orEmpty())
                    state.redoByPage[page] = state.redoByPage[page].orEmpty().dropLast(1)
                    state.strokesByPage[page] = next
                    autosave(page)
                }
            },
            onResetView = { state.transform = DashTransform() },
            onFullscreen = { state.transform = DashTransform(); fullscreen = true },
            onSave = {
                if (state.fingerprint == null) {
                    Toast.makeText(
                        context, "جهّز الملف أولًا ثم احفظ",
                        Toast.LENGTH_SHORT
                    ).show()
                } else {
                    state.strokesByPage.keys.forEach { autosave(it) }
                    autosave(page)
                    Toast.makeText(
                        context, "انحفظت تعديلاتك على الجهاز",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            },
            onExport = {
                val fp = state.fingerprint
                if (fp == null) {
                    Toast.makeText(context, "جهّز الملف أولًا ثم صدّر", Toast.LENGTH_SHORT).show()
                } else {
                    val inkSnapshot = state.strokesByPage.toMap()
                    scope.launch {
                        val file = withContext(Dispatchers.IO) {
                            // Flush the newest ink BEFORE exporting —
                            // the exporter reads the store, so an
                            // async autosave could lose the last
                            // stroke from the exported file.
                            inkSnapshot.forEach { (pg, strokes) ->
                                PdfDashboardStore.save(context, fp, pg, strokes)
                            }
                            PdfDashboardExport.export(context, pdfFile, title, fp, notesFor)
                        }
                        if (file != null) {
                            PdfDashboardExport.share(context, file)
                        } else {
                            Toast.makeText(
                                context,
                                "تعذّر التصدير — الملف مقفل أو تالف",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                }
            }
        )
    }
}


@Composable
@Suppress("LongParameterList")
private fun DashboardPage(
    page: Int,
    state: DashEditState,
    dashboardActive: Boolean,
    marginFrac: Float,
    isCurrent: Boolean,
    bitmap: Bitmap?,
    renderFailed: Boolean,
    renderAttempt: Int,
    pageAspect: Float,
    textHighlightRects: List<sy.medpro.watani.data.WordBox>,
    fingerprint: String?,
    pdfFile: File,
    renderPageFast: suspend (Int) -> Bitmap?,
    renderPageFull: suspend (Int) -> Bitmap?,
    onBitmap: (Bitmap) -> Unit,
    onRenderFailed: () -> Unit,
    onRetry: () -> Unit,
    onCommit: (List<DashStroke>) -> Unit,
    onLiveStrokes: (List<DashStroke>) -> Unit,
    onEraseDone: (List<DashStroke>) -> Unit,
    onTextSelect: (DashPoint, DashPoint) -> Unit,
    onTapPage: (DashPoint) -> Unit
) {
    val context = LocalContext.current
    LaunchedEffect(pdfFile.absolutePath, page, renderAttempt, isCurrent) {
        val fast = try {
            renderPageFast(page)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        var gotBitmap = bitmap != null
        if (fast != null && !fast.isRecycled) {
            onBitmap(fast)
            gotBitmap = true
        }
        if (!isCurrent) return@LaunchedEffect
        val full = try {
            renderPageFull(page)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        if (full != null && !full.isRecycled) {
            onBitmap(full)
        } else if (!gotBitmap) {
            onRenderFailed()
        }
    }
    LaunchedEffect(fingerprint, page) {
        val fp = fingerprint ?: return@LaunchedEffect
        if (state.strokesByPage[page] == null) {
            state.strokesByPage[page] = withContext(Dispatchers.IO) {
                PdfDashboardStore.load(context, fp, page)
            }
        }
    }
    Box(Modifier.fillMaxSize()) {
        DashCanvas(
            state = state,
            strokes = state.strokesByPage[page].orEmpty(),
            pageBitmap = bitmap,
            pageAspect = pageAspect,
            onCommit = onCommit,
            onLiveStrokes = onLiveStrokes,
            onEraseDone = onEraseDone,
            reading = !dashboardActive,
            dashboardActive = dashboardActive,
            marginFrac = marginFrac,
            showLive = isCurrent,
            textHighlightRects = textHighlightRects,
            onTextSelect = onTextSelect,
            onTapPage = onTapPage
        )
        if (bitmap == null && !renderFailed) {
            CircularProgressIndicator(
                color = MaroonPrimary,
                modifier = Modifier.align(Alignment.Center)
            )
        }
        if (renderFailed) {
            Column(
                Modifier.align(Alignment.Center).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(sy.medpro.watani.data.tr("تعذّر رسم هذه الصفحة"),
                    fontFamily = ThmanyahFontFamily, fontSize = 16.sp,
                    fontWeight = FontWeight.Bold, color = MaroonPrimary
                )
                Text(sy.medpro.watani.data.tr("إعادة المحاولة"),
                    Modifier.clip(RoundedCornerShape(50)).background(MaroonPrimary)
                        .clickable { onRetry() }
                        .padding(horizontal = 20.dp, vertical = 9.dp),
                    fontFamily = ThmanyahFontFamily, fontSize = 14.sp,
                    fontWeight = FontWeight.Bold, color = Color.White
                )
            }
        }
    }
}

@Composable
private fun DashTopBar(
    title: String,
    page: Int,
    totalPages: Int,
    state: DashEditState,
    dashboardActive: Boolean = false,
    onDone: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit
) {
    // Quantised zoom % read in THIS composition only: pinch/pan
    // never recomposes the whole edit surface (smoothness fix).
    val scalePct by remember {
        androidx.compose.runtime.derivedStateOf {
            (state.transform.scale * 20).toInt() * 5
        }
    }
    Row(
        Modifier.fillMaxWidth().statusBarsPadding()
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(sy.medpro.watani.data.tr(if (dashboardActive) "✓ إيقاف الداشبورد" else "رجوع"),
            Modifier.clip(RoundedCornerShape(50)).background(MaroonPrimary)
                .border(1.dp, GoldAccent, RoundedCornerShape(50))
                .clickable { onDone() }
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .semantics { contentDescription = sy.medpro.watani.data.tr("إيقاف الداشبورد") },
            fontFamily = ThmanyahFontFamily, fontSize = 14.sp,
            fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1
        )
        // «داشبورد» lives in the small top bar (owner's order),
        // never as an element over the page face.
        Text(sy.medpro.watani.data.tr("داشبورد"),
            Modifier.clip(RoundedCornerShape(50))
                .background(GoldAccent)
                .padding(horizontal = 10.dp, vertical = 4.dp)
                .semantics { contentDescription = sy.medpro.watani.data.tr("داشبورد") },
            fontFamily = ThmanyahFontFamily, fontSize = 12.sp,
            fontWeight = FontWeight.Bold, color = MaroonPrimary,
            maxLines = 1
        )
        Column(Modifier.weight(1f)) {
            Text(sy.medpro.watani.data.tr(title), fontFamily = ThmanyahFontFamily, fontSize = 15.sp,
                fontWeight = FontWeight.Bold, color = MaroonPrimary, maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
            Text(sy.medpro.watani.data.tr("صفحة ${page + 1} من $totalPages — " +
                    (if (dashboardActive) {
                        "الداشبورد مفعّل: إصبع للكتابة وإصبعان للتحريك والتكبير"
                    } else {
                        "مرّر عمودياً للتقليب، وإصبعان للتقريب، واضغط كلمة لتظليلها"
                    }) +
                    if (scalePct != 100) {
                        " — $scalePct٪"
                    } else {
                        ""
                    }),
                fontFamily = ThmanyahFontFamily, fontSize = 11.sp,
                color = MaroonPrimary.copy(alpha = 0.7f), maxLines = 1
            )
        }
        DashNavButton("↑", "الصفحة السابقة", onPrev)
        DashNavButton("↓", "الصفحة التالية", onNext)
    }
}

@Composable
private fun DashNavButton(label: String, description: String, onClick: () -> Unit) {
    Text(sy.medpro.watani.data.tr(label),
        Modifier.size(38.dp).clip(CircleShape).background(Color.White)
            .border(1.dp, GoldAccent, CircleShape)
            .clickable { onClick() }
            .padding(top = 4.dp)
            .semantics { contentDescription = description },
        fontFamily = ThmanyahFontFamily, fontSize = 20.sp,
        fontWeight = FontWeight.Bold, color = MaroonPrimary,
        textAlign = androidx.compose.ui.text.style.TextAlign.Center
    )
}

@Composable
private fun DashSideNavButton(
    label: String,
    description: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Text(sy.medpro.watani.data.tr(label),
        modifier.size(48.dp).clip(CircleShape)
            .background(
                if (enabled) MaroonPrimary else MaroonPrimary.copy(alpha = 0.25f)
            )
            .border(1.dp, GoldAccent, CircleShape)
            .clickable(enabled = enabled) { onClick() }
            .padding(top = 6.dp)
            .semantics { contentDescription = description },
        fontFamily = ThmanyahFontFamily, fontSize = 26.sp,
        fontWeight = FontWeight.Bold, color = Color.White,
        textAlign = androidx.compose.ui.text.style.TextAlign.Center
    )
}

/** Small edge toolbar: dashboard activation, text-select,
 * tools. Never a floating button over the page centre. */
@Composable
private fun DashReadingBar(
    selecting: Boolean,
    modifier: Modifier = Modifier,
    onDashboard: () -> Unit,
    onToggleSelect: () -> Unit,
    onFullscreen: () -> Unit = {}
) {
    Row(
        modifier.clip(RoundedCornerShape(50)).background(MaroonPrimary)
            .border(1.dp, GoldAccent, RoundedCornerShape(50))
            .padding(horizontal = 6.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        DashReadingButton("✎ داشبورد", false, onDashboard)
        DashReadingButton(
            if (selecting) "تظليل نص ✓" else "تظليل نص",
            selecting, onToggleSelect
        )
        DashReadingButton("⛶ ملء الشاشة", false, onFullscreen)
    }
}

@Composable
private fun DashReadingButton(label: String, active: Boolean, onClick: () -> Unit) {
    Text(sy.medpro.watani.data.tr(label),
        Modifier.clip(RoundedCornerShape(50))
            .background(if (active) GoldAccent else Color.Transparent)
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 5.dp)
            .semantics { contentDescription = label },
        fontFamily = ThmanyahFontFamily, fontSize = 14.sp,
        fontWeight = FontWeight.Bold,
        color = if (active) MaroonPrimary else Color.White, maxLines = 1
    )
}
