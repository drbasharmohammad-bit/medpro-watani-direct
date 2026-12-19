@file:Suppress("MagicNumber", "LongParameterList", "LongMethod", "CyclomaticComplexMethod") // layout/geometry literals of the dashboard

package sy.medpro.watani.ui.library

import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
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
 * وضع تعديل الكتاب كله (1.2.90) بنموذج تطبيقات الملاحظات
 * الحقيقية (GoodNotes/Kilonotes): طبقة عرض/تحويل واحدة تملك
 * التكبير والتحريك، وطبقة حبر واحدة فوقها بإحداثيات صفحة،
 * ومستهلك لمس واحد فقط — إصبع واحد للأداة، إصبعان للتحريك
 * والتكبير أثناء التحرير، ولمسة الإصبع الثاني تلغي الضربة
 * الجارية. الصفحة كبيرة تملأ الشاشة ومحتواها الحقيقي ظاهر
 * دائماً: السطح يرسم صفحته بنفسه عبر [renderPageFast]/[renderPageFull] ولا يعتمد
 * على كاش القراءة (سبب الصفحة البيضاء بـ1.2.89: دخول التعديل
 * فكّ مؤثر إخلاء الكاش فأتلف صور الصفحات وبقيت صفحة بيضاء).
 * شريط أدوات صغير عائم واحد، وزر «تم — قراءة» واضح يحفظ
 * ويخرج بلا إلغاء وبلا فقدان حبر، وتنقل بين الصفحات داخل
 * التحرير نفسه.
 */

private val DashPaper = Color(0xFFFBF6EC)
private val DashDot = Color(0xFFD8C9A8)
private val DashInkColors = listOf(
    Color(0xFF5E1224), Color(0xFF1D4ED8), Color(0xFF15803D),
    Color(0xFFDC2626), Color(0xFF111111), Color(0xFFC2A059)
)
private val DashWidths = listOf(0.0022f, 0.004f, 0.007f)
private const val HIGHLIGHT_WIDTH_FRAC = 0.028f
private const val UNDERLINE_WIDTH_FRAC = 0.0035f
private const val ERASER_RADIUS_FRAC = 0.03f
private const val SPACE_MIN_GAP = 0.03f
private const val DOT_STEP_PX = 34f
private const val DOT_RADIUS_PX = 2.2f

internal class DashEditState {
    var tool by mutableStateOf(DashTool.PEN)
    var color by mutableStateOf(DashInkColors.first())
    var widthFrac by mutableStateOf(DashWidths[1])
    var fingerprint by mutableStateOf<String?>(null)
    var transform by mutableStateOf(DashTransform())
    var live by mutableStateOf<DashStroke?>(null)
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
    onClose: (Int) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state = remember(pdfFile.absolutePath) { DashEditState() }
    var page by remember(pdfFile.absolutePath) {
        mutableStateOf(initialPage.coerceIn(0, (totalPages - 1).coerceAtLeast(0)))
    }
    var pageBitmap by remember(pdfFile.absolutePath) {
        mutableStateOf(initialBitmap)
    }
    var renderFailed by remember(pdfFile.absolutePath) { mutableStateOf(false) }
    var renderAttempt by remember(pdfFile.absolutePath) { mutableStateOf(0) }

    BackHandler { onClose(page) }

    // Fingerprint once per book (not per page), off the main thread.
    LaunchedEffect(pdfFile.absolutePath) {
        state.fingerprint = withContext(Dispatchers.IO) {
            runCatching { PdfDashboardStore.fingerprint(pdfFile) }.getOrNull()
        }
    }

    // The edit surface renders its OWN page bitmap through the
    // reader's bounded pipeline — content is always the real
    // page, never a recycled reading-cache bitmap.
    LaunchedEffect(pdfFile.absolutePath, page, renderAttempt) {
        renderFailed = false
        // Two stages like reading: the fast paint lands first so
        // the real page is visible at once, then the full render
        // swaps in sharper — never a blank page while waiting.
        val fast = runCatching { renderPageFast(page) }.getOrNull()
        if (fast != null && !fast.isRecycled) {
            val old = pageBitmap
            pageBitmap = fast
            recycleOwned(old, fast, initialBitmap)
        }
        val full = runCatching { renderPageFull(page) }.getOrNull()
        if (full != null && !full.isRecycled) {
            val old = pageBitmap
            pageBitmap = full
            recycleOwned(old, full, initialBitmap)
        } else if (pageBitmap == null) {
            renderFailed = true
        }
    }
    DisposableEffect(pdfFile.absolutePath) {
        onDispose {
            pageBitmap?.let {
                if (it !== initialBitmap && !it.isRecycled) it.recycle()
            }
        }
    }

    // Ink for the current page, loaded once per page per session.
    LaunchedEffect(state.fingerprint, page) {
        val fp = state.fingerprint ?: return@LaunchedEffect
        if (state.strokesByPage[page] == null) {
            state.strokesByPage[page] = withContext(Dispatchers.IO) {
                PdfDashboardStore.load(context, fp, page)
            }
        }
    }

    fun autosave(forPage: Int) {
        val fp = state.fingerprint ?: return
        val snapshot = state.strokesByPage[forPage].orEmpty()
        scope.launch(Dispatchers.IO) {
            PdfDashboardStore.save(context, fp, forPage, snapshot)
        }
    }

    fun commit(next: List<DashStroke>) {
        state.undoByPage[page] =
            state.undoByPage[page].orEmpty() + listOf(state.strokesByPage[page].orEmpty())
        state.redoByPage[page] = emptyList()
        state.strokesByPage[page] = next
        autosave(page)
    }

    fun goToPage(target: Int) {
        val clamped = target.coerceIn(0, (totalPages - 1).coerceAtLeast(0))
        if (clamped != page) {
            autosave(page)
            pageBitmap?.let {
                if (it !== initialBitmap && !it.isRecycled) it.recycle()
            }
            pageBitmap = null
            state.live = null
            page = clamped
        }
    }

    Box(
        Modifier.fillMaxSize().background(DashPaper)
            .semantics {
                contentDescription = "داشبورد تعديل الصفحة $PDF_DASHBOARD_MARKER"
            }
    ) {
        DashCanvas(
            state = state,
            strokes = state.strokesByPage[page].orEmpty(),
            pageBitmap = pageBitmap,
            pageAspect = pageAspectFor(page),
            onCommit = ::commit,
            onLiveStrokes = { next -> state.strokesByPage[page] = next },
            onEraseDone = { before ->
                state.undoByPage[page] =
                    state.undoByPage[page].orEmpty() + listOf(before)
                state.redoByPage[page] = emptyList()
                autosave(page)
            }
        )
        if (pageBitmap == null && !renderFailed) {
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
                Text(
                    "تعذّر رسم هذه الصفحة",
                    fontFamily = ThmanyahFontFamily, fontSize = 16.sp,
                    fontWeight = FontWeight.Bold, color = MaroonPrimary
                )
                Text(
                    "إعادة المحاولة",
                    Modifier.clip(RoundedCornerShape(50)).background(MaroonPrimary)
                        .clickable { renderAttempt++ }
                        .padding(horizontal = 20.dp, vertical = 9.dp),
                    fontFamily = ThmanyahFontFamily, fontSize = 14.sp,
                    fontWeight = FontWeight.Bold, color = Color.White
                )
            }
        }
        DashTopBar(
            title = title,
            page = page,
            totalPages = totalPages,
            scale = state.transform.scale,
            onDone = { autosave(page); onClose(page) },
            onPrev = { goToPage(page - 1) },
            onNext = { goToPage(page + 1) }
        )
        DashFloatingToolbar(
            state = state,
            modifier = Modifier.align(Alignment.BottomCenter)
                .padding(horizontal = 10.dp, vertical = 10.dp),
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
            onExport = {
                val fp = state.fingerprint
                if (fp == null) {
                    Toast.makeText(context, "جهّز الملف أولاً ثم صدّر", Toast.LENGTH_SHORT).show()
                } else {
                    autosave(page)
                    scope.launch {
                        val file = withContext(Dispatchers.IO) {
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
private fun DashTopBar(
    title: String,
    page: Int,
    totalPages: Int,
    scale: Float,
    onDone: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            "✓ تم — قراءة",
            Modifier.clip(RoundedCornerShape(50)).background(MaroonPrimary)
                .border(1.dp, GoldAccent, RoundedCornerShape(50))
                .clickable { onDone() }
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .semantics { contentDescription = "تم الخروج من التحرير إلى القراءة" },
            fontFamily = ThmanyahFontFamily, fontSize = 14.sp,
            fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1
        )
        Column(Modifier.weight(1f)) {
            Text(
                title, fontFamily = ThmanyahFontFamily, fontSize = 15.sp,
                fontWeight = FontWeight.Bold, color = MaroonPrimary, maxLines = 1
            )
            Text(
                "صفحة ${page + 1} من $totalPages — إصبع للكتابة وإصبعان للتحريك والتكبير" +
                    if (scale > 1.01f || scale < 0.99f) {
                        " — ${(scale * 100).toInt()}٪"
                    } else {
                        ""
                    },
                fontFamily = ThmanyahFontFamily, fontSize = 11.sp,
                color = MaroonPrimary.copy(alpha = 0.7f), maxLines = 1
            )
        }
        DashNavButton("›", "الصفحة السابقة", onPrev)
        DashNavButton("‹", "الصفحة التالية", onNext)
    }
}

@Composable
private fun DashNavButton(label: String, description: String, onClick: () -> Unit) {
    Text(
        label,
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
private fun DashCanvas(
    state: DashEditState,
    strokes: List<DashStroke>,
    pageBitmap: Bitmap?,
    pageAspect: Float,
    onCommit: (List<DashStroke>) -> Unit,
    onLiveStrokes: (List<DashStroke>) -> Unit,
    onEraseDone: (List<DashStroke>) -> Unit
) {
    val aspect = if (pageAspect > 0f) pageAspect else 1.414f
    val currentStrokes by rememberUpdatedState(strokes)
    val currentCommit by rememberUpdatedState(onCommit)
    val currentLive by rememberUpdatedState(onLiveStrokes)
    val currentEraseDone by rememberUpdatedState(onEraseDone)
    Canvas(
        Modifier.fillMaxSize()
            .semantics { contentDescription = "هامش الكتابة حول الصفحة" }
            .pointerInput(state.tool, state.color, state.widthFrac) {
                // ONE touch consumer for the whole edit surface:
                // one finger = tool, two fingers = pan+pinch.
                var mode = DashGestureMode.IDLE
                var points = mutableListOf<DashPoint>()
                var start: DashPoint? = null
                var last: DashPoint? = null
                var eraseBefore: List<DashStroke>? = null
                var prevCentroid: FloatArray? = null
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        val base = DashGestureMath.basePageRect(
                            size.width.toFloat(), size.height.toFloat(), aspect
                        )
                        fun norm(offset: Offset, pressure: Float): DashPoint {
                            val (px, py) = DashGestureMath.screenToPage(
                                offset.x, offset.y, base, state.transform
                            )
                            return DashPoint(
                                px, py,
                                pressure.coerceIn(0f, 1f).takeIf { it > 0f } ?: 0.5f
                            )
                        }
                        when {
                            pressed.size >= 2 -> {
                                if (DashGestureMath.cancelsStrokeOnSecondFinger(mode)) {
                                    // Second finger cancels the live
                                    // stroke — no stray line, and an
                                    // in-progress erase is undone.
                                    state.live = null
                                    state.spaceLineY = null
                                    eraseBefore?.let { currentLive(it) }
                                    eraseBefore = null
                                    points = mutableListOf()
                                    start = null
                                }
                                mode = DashGestureMode.TRANSFORMING
                                val cd = DashGestureMath.centroidAndDistance(
                                    pressed[0].position.x, pressed[0].position.y,
                                    pressed[1].position.x, pressed[1].position.y
                                )
                                prevCentroid?.let { prev ->
                                    state.transform = DashGestureMath.pinch(
                                        state.transform,
                                        prev[0], prev[1], prev[2],
                                        cd[0], cd[1], cd[2]
                                    )
                                }
                                prevCentroid = cd
                                pressed.forEach { it.consume() }
                            }
                            pressed.size == 1 -> {
                                prevCentroid = null
                                val change = pressed[0]
                                if (mode == DashGestureMode.IDLE) {
                                    mode = DashGestureMode.DRAWING
                                    val p = norm(change.position, change.pressure)
                                    start = p
                                    last = p
                                    points = mutableListOf(p)
                                    if (state.tool == DashTool.ERASER) {
                                        eraseBefore = currentStrokes
                                        currentLive(
                                            DashInkMath.eraseAt(
                                                currentStrokes, p.x, p.y,
                                                ERASER_RADIUS_FRAC, aspect
                                            )
                                        )
                                    }
                                } else if (mode == DashGestureMode.DRAWING) {
                                    val point = norm(change.position, change.pressure)
                                    last = point
                                    when (state.tool) {
                                        DashTool.PEN -> {
                                            points.add(point)
                                            state.live = DashStroke(
                                                0L, DashTool.PEN, state.color.toArgb(),
                                                state.widthFrac, points.toList()
                                            )
                                        }
                                        DashTool.ERASER -> currentLive(
                                            DashInkMath.eraseAt(
                                                currentStrokes, point.x, point.y,
                                                ERASER_RADIUS_FRAC, aspect
                                            )
                                        )
                                        DashTool.SPACE ->
                                            state.spaceLineY = start?.y
                                        else -> start?.let { s ->
                                            state.live = DashStroke(
                                                0L, state.tool, liveColor(state),
                                                liveWidth(state), listOf(s, point)
                                            )
                                        }
                                    }
                                }
                                // TRANSFORMING/WAIT_ALL_UP with one
                                // finger left: wait for full lift so
                                // no stroke starts mid-gesture.
                                if (mode == DashGestureMode.TRANSFORMING) {
                                    mode = DashGestureMode.WAIT_ALL_UP
                                }
                                change.consume()
                            }
                            else -> {
                                prevCentroid = null
                                if (mode == DashGestureMode.DRAWING) {
                                    val s = start
                                    val l = last
                                    state.live = null
                                    state.spaceLineY = null
                                    when (state.tool) {
                                        DashTool.PEN -> if (points.isNotEmpty()) {
                                            currentCommit(
                                                currentStrokes + DashStroke(
                                                    System.nanoTime(), DashTool.PEN,
                                                    state.color.toArgb(),
                                                    state.widthFrac, points.toList()
                                                )
                                            )
                                        }
                                        DashTool.ERASER ->
                                            eraseBefore?.let { currentEraseDone(it) }
                                        DashTool.SPACE -> if (s != null && l != null) {
                                            val gap = (l.y - s.y)
                                                .coerceAtLeast(SPACE_MIN_GAP)
                                            currentCommit(
                                                DashInkMath.insertSpace(currentStrokes, s.y, gap)
                                            )
                                        }
                                        else -> if (s != null && l != null) {
                                            currentCommit(
                                                currentStrokes + DashStroke(
                                                    System.nanoTime(), state.tool,
                                                    liveColor(state), liveWidth(state),
                                                    listOf(s, l)
                                                )
                                            )
                                        }
                                    }
                                }
                                eraseBefore = null
                                points = mutableListOf()
                                start = null
                                last = null
                                mode = DashGestureMode.IDLE
                            }
                        }
                    }
                }
            }
    ) {
        val base = DashGestureMath.basePageRect(size.width, size.height, aspect)
        val rect = DashGestureMath.transformedRect(base, state.transform)
        // Dotted margin paper, drawn in page space so it moves
        // and zooms with the page (one transform for everything).
        val step = DOT_STEP_PX * state.transform.scale
        var dx = rect[0] - step * 14
        val right = rect[0] + rect[2] + step * 14
        val bottom = rect[1] + rect[3] + step * 8
        while (dx < right) {
            var dy = rect[1] - step * 8
            while (dy < bottom) {
                drawCircle(
                    DashDot, DOT_RADIUS_PX * state.transform.scale, Offset(dx, dy)
                )
                dy += step
            }
            dx += step
        }
        // Page shadow + the real page content, always.
        drawRoundRect(
            Color(0x22000000),
            Offset(rect[0] + 6f, rect[1] + 8f), Size(rect[2], rect[3]),
            CornerRadius(10f, 10f)
        )
        drawRoundRect(
            Color.White, Offset(rect[0], rect[1]), Size(rect[2], rect[3]),
            CornerRadius(10f, 10f)
        )
        if (pageBitmap != null && !pageBitmap.isRecycled) {
            drawImage(
                pageBitmap.asImageBitmap(),
                dstOffset = IntOffset(rect[0].toInt(), rect[1].toInt()),
                dstSize = IntSize(
                    rect[2].toInt().coerceAtLeast(1),
                    rect[3].toInt().coerceAtLeast(1)
                )
            )
        }
        drawRect(
            GoldAccent.copy(alpha = 0.55f),
            Offset(rect[0], rect[1]), Size(rect[2], rect[3]),
            style = Stroke(width = 1.6f)
        )
        for (stroke in strokes + listOfNotNull(state.live)) {
            drawDashStroke(stroke, rect)
        }
        state.spaceLineY?.let { y ->
            val py = rect[1] + y * rect[3]
            drawLine(
                GoldAccent, Offset(0f, py), Offset(size.width, py),
                strokeWidth = 2.5f
            )
        }
    }
}

private fun liveColor(state: DashEditState): Int = when (state.tool) {
    DashTool.HIGHLIGHT -> Color(0xFFFACC15).toArgb()
    DashTool.HIDE -> MaroonPrimary.toArgb()
    else -> state.color.toArgb()
}

private fun liveWidth(state: DashEditState): Float = when (state.tool) {
    DashTool.HIGHLIGHT -> HIGHLIGHT_WIDTH_FRAC
    DashTool.UNDERLINE -> UNDERLINE_WIDTH_FRAC
    else -> state.widthFrac
}

private fun DrawScope.drawDashStroke(stroke: DashStroke, rect: FloatArray) {
    fun px(p: DashPoint) = Offset(rect[0] + p.x * rect[2], rect[1] + p.y * rect[3])
    when (stroke.tool) {
        DashTool.HIDE -> {
            val r = DashInkMath.hideRect(stroke)
            drawRoundRect(
                Color(stroke.colorArgb),
                Offset(rect[0] + r[0] * rect[2], rect[1] + r[1] * rect[3]),
                Size((r[2] - r[0]) * rect[2], (r[3] - r[1]) * rect[3]),
                CornerRadius(8f, 8f)
            )
            drawRoundRect(
                GoldAccent,
                Offset(rect[0] + r[0] * rect[2], rect[1] + r[1] * rect[3]),
                Size((r[2] - r[0]) * rect[2], (r[3] - r[1]) * rect[3]),
                CornerRadius(8f, 8f),
                style = Stroke(width = 2f)
            )
        }
        DashTool.HIGHLIGHT, DashTool.UNDERLINE -> {
            val a = stroke.points.firstOrNull() ?: return
            val b = stroke.points.lastOrNull() ?: return
            drawLine(
                Color(stroke.colorArgb).copy(
                    alpha = if (stroke.tool == DashTool.HIGHLIGHT) 0.38f else 1f
                ),
                px(a), px(b),
                strokeWidth = stroke.widthFrac * rect[2],
                cap = StrokeCap.Round
            )
        }
        else -> {
            if (stroke.points.size == 1) {
                val p = stroke.points.first()
                drawCircle(
                    Color(stroke.colorArgb),
                    DashInkMath.sampleWidth(stroke.widthFrac, p.pressure) * rect[2] / 2f,
                    px(p)
                )
            }
            for (i in 1 until stroke.points.size) {
                val a = stroke.points[i - 1]
                val b = stroke.points[i]
                drawLine(
                    Color(stroke.colorArgb), px(a), px(b),
                    strokeWidth = DashInkMath.sampleWidth(
                        stroke.widthFrac, b.pressure
                    ) * rect[2],
                    cap = StrokeCap.Round
                )
            }
        }
    }
}

/** شريط واحد صغير عائم قابل للتمرير أفقياً — لا يأكل الشاشة. */
@Composable
private fun DashFloatingToolbar(
    state: DashEditState,
    modifier: Modifier = Modifier,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onResetView: () -> Unit,
    onExport: () -> Unit
) {
    Row(
        modifier.clip(RoundedCornerShape(50)).background(MaroonPrimary)
            .border(1.dp, GoldAccent, RoundedCornerShape(50))
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        DashToolButton("قلم", state.tool == DashTool.PEN) { state.tool = DashTool.PEN }
        DashToolButton("تظليل", state.tool == DashTool.HIGHLIGHT) {
            state.tool = DashTool.HIGHLIGHT
        }
        DashToolButton("تسطير", state.tool == DashTool.UNDERLINE) {
            state.tool = DashTool.UNDERLINE
        }
        DashToolButton("ممحاة", state.tool == DashTool.ERASER) {
            state.tool = DashTool.ERASER
        }
        DashToolButton("إخفاء إجابة", state.tool == DashTool.HIDE) {
            state.tool = DashTool.HIDE
        }
        DashToolButton("إدراج مساحة", state.tool == DashTool.SPACE) {
            state.tool = DashTool.SPACE
        }
        for (color in DashInkColors) {
            Box(
                Modifier.size(26.dp).clip(CircleShape).background(color)
                    .border(
                        if (state.color == color) 3.dp else 1.dp,
                        if (state.color == color) GoldAccent else Color.White,
                        CircleShape
                    )
                    .clickable { state.color = color; state.tool = DashTool.PEN }
                    .semantics { contentDescription = "لون الحبر" }
            )
        }
        DashToolButton("سماكة", false) {
            val idx = DashWidths.indexOf(state.widthFrac)
            state.widthFrac = DashWidths[(idx + 1) % DashWidths.size]
        }
        DashToolButton("تراجع", false, onUndo)
        DashToolButton("إعادة", false, onRedo)
        DashToolButton("ملء الشاشة", false, onResetView)
        DashToolButton("تصدير PDF", false, onExport)
    }
}

@Composable
private fun DashToolButton(label: String, active: Boolean, onClick: () -> Unit) {
    Text(
        label,
        Modifier.clip(RoundedCornerShape(50))
            .background(if (active) GoldAccent else Color.Transparent)
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 7.dp),
        fontFamily = ThmanyahFontFamily, fontSize = 13.sp,
        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
        color = if (active) MaroonPrimary else Color.White, maxLines = 1
    )
}
