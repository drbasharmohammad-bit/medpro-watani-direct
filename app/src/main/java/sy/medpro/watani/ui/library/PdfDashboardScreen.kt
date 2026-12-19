@file:Suppress("MagicNumber", "LongParameterList", "LongMethod", "CyclomaticComplexMethod") // layout/geometry literals of the dashboard

package sy.medpro.watani.ui.library

import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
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
import java.io.File

/**
 * وضع تعديل الداشبورد (1.2.89) كما بالنموذج المعتمد: الصفحة
 * بالوسط بيضاء، وحولها هامش واسع منقّط للكتابة جنبها لا فوقها،
 * وشريط أدوات عنابي تحت. وضع القراءة يبقى القارئ النظيف الحالي؛
 * زر «قراءة / تعديل» يبدّل بينهما. الحبر حساس للضغط (ضغط القلم
 * من حدث اللمس نفسه)، والحفظ تلقائي بعد كل ضربة بمفتاح بصمة
 * الملف والصفحة.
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
    var strokes by mutableStateOf<List<DashStroke>>(emptyList())
    var live by mutableStateOf<DashStroke?>(null)
    var tool by mutableStateOf(DashTool.PEN)
    var color by mutableStateOf(DashInkColors.first())
    var widthFrac by mutableStateOf(DashWidths[1])
    var fingerprint by mutableStateOf<String?>(null)
    var undoStack by mutableStateOf<List<List<DashStroke>>>(emptyList())
    var redoStack by mutableStateOf<List<List<DashStroke>>>(emptyList())
    var spaceLineY by mutableStateOf<Float?>(null)
}

@Composable
internal fun PdfDashboardEditSurface(
    pdfFile: File,
    title: String,
    page: Int,
    totalPages: Int,
    pageBitmap: Bitmap?,
    pageAspect: Float,
    notesFor: (Int) -> List<String>,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state = remember(pdfFile.absolutePath, page) { DashEditState() }

    LaunchedEffect(pdfFile.absolutePath, page) {
        val fp = withContext(Dispatchers.IO) {
            runCatching { PdfDashboardStore.fingerprint(pdfFile) }.getOrNull()
        }
        state.fingerprint = fp
        if (fp != null) {
            state.strokes = withContext(Dispatchers.IO) {
                PdfDashboardStore.load(context, fp, page)
            }
        }
    }

    fun autosave() {
        val fp = state.fingerprint ?: return
        val snapshot = state.strokes
        scope.launch(Dispatchers.IO) {
            PdfDashboardStore.save(context, fp, page, snapshot)
        }
    }

    fun commit(next: List<DashStroke>) {
        state.undoStack = state.undoStack + listOf(state.strokes)
        state.redoStack = emptyList()
        state.strokes = next
        autosave()
    }

    Column(
        Modifier.fillMaxSize().background(DashPaper)
            .semantics { contentDescription = "داشبورد تعديل الصفحة $PDF_DASHBOARD_MARKER" }
    ) {
        DashTopBar(title, page, totalPages, onClose)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            DashCanvas(
                state = state,
                pageBitmap = pageBitmap,
                pageAspect = pageAspect,
                onCommit = ::commit,
                onLiveErase = { next -> state.strokes = next },
                onEraseDone = {
                    state.undoStack = state.undoStack + listOf(state.strokes)
                    autosave()
                }
            )
        }
        DashToolbar(
            state = state,
            onUndo = {
                val prev = state.undoStack.lastOrNull() ?: return@DashToolbar
                state.redoStack = state.redoStack + listOf(state.strokes)
                state.undoStack = state.undoStack.dropLast(1)
                state.strokes = prev
                autosave()
            },
            onRedo = {
                val next = state.redoStack.lastOrNull() ?: return@DashToolbar
                state.undoStack = state.undoStack + listOf(state.strokes)
                state.redoStack = state.redoStack.dropLast(1)
                state.strokes = next
                autosave()
            },
            onExport = {
                val fp = state.fingerprint
                if (fp == null) {
                    Toast.makeText(context, "جهّز الملف أولاً ثم صدّر", Toast.LENGTH_SHORT).show()
                } else {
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
private fun DashTopBar(title: String, page: Int, totalPages: Int, onClose: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                color = MaroonPrimary, maxLines = 1
            )
            Text(
                "صفحة ${page + 1} من $totalPages — اكتب حول الصفحة",
                fontSize = 12.sp, color = MaroonPrimary.copy(alpha = 0.65f)
            )
        }
        Row(
            Modifier.clip(RoundedCornerShape(50))
                .border(1.dp, GoldAccent, RoundedCornerShape(50))
                .background(Color.White)
        ) {
            Text(
                "قراءة",
                Modifier.clickable { onClose() }
                    .padding(horizontal = 18.dp, vertical = 8.dp),
                fontSize = 14.sp, color = MaroonPrimary
            )
            Text(
                "تعديل",
                Modifier.clip(RoundedCornerShape(50)).background(MaroonPrimary)
                    .padding(horizontal = 18.dp, vertical = 8.dp),
                fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White
            )
        }
    }
}

/** Page rect inside the canvas: centred, expanded margin around. */
private fun dashPageRect(canvasW: Float, canvasH: Float, aspect: Float): FloatArray {
    val marginX = PdfDashboardExport.MARGIN_X_FRAC
    val marginY = PdfDashboardExport.MARGIN_Y_FRAC
    var pageW = canvasW / (1f + 2f * marginX)
    var pageH = pageW * aspect
    val maxH = canvasH / (1f + 2f * marginY)
    if (pageH > maxH) {
        pageH = maxH
        pageW = pageH / aspect
    }
    return floatArrayOf((canvasW - pageW) / 2f, (canvasH - pageH) / 2f, pageW, pageH)
}

@Composable
private fun DashCanvas(
    state: DashEditState,
    pageBitmap: Bitmap?,
    pageAspect: Float,
    onCommit: (List<DashStroke>) -> Unit,
    onLiveErase: (List<DashStroke>) -> Unit,
    onEraseDone: () -> Unit
) {
    val aspect = if (pageAspect > 0f) pageAspect else 1.414f
    Canvas(
        Modifier.fillMaxSize()
            .semantics { contentDescription = "هامش الكتابة حول الصفحة" }
            .pointerInput(state.tool, state.color, state.widthFrac) {
                awaitPointerEventScope {
                    while (true) {
                        val down = awaitPointerEvent().changes
                            .firstOrNull { it.pressed } ?: continue
                        val rect = dashPageRect(size.width.toFloat(), size.height.toFloat(), aspect)
                        fun norm(offset: Offset, pressure: Float) = DashPoint(
                            (offset.x - rect[0]) / rect[2],
                            (offset.y - rect[1]) / rect[3],
                            pressure.coerceIn(0f, 1f).takeIf { it > 0f } ?: 0.5f
                        )
                        val start = norm(down.position, down.pressure)
                        val points = mutableListOf(start)
                        var last = start
                        var erased = false
                        if (state.tool == DashTool.ERASER) {
                            onLiveErase(
                                DashInkMath.eraseAt(
                                    state.strokes, start.x, start.y,
                                    ERASER_RADIUS_FRAC, aspect
                                )
                            )
                            erased = true
                        }
                        var up = false
                        while (!up) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull() ?: break
                            val point = norm(change.position, change.pressure)
                            last = point
                            if (!change.pressed) {
                                up = true
                            } else {
                                when (state.tool) {
                                    DashTool.PEN -> {
                                        points.add(point)
                                        state.live = DashStroke(
                                            0L, DashTool.PEN, state.color.toArgb(),
                                            state.widthFrac, points.toList()
                                        )
                                    }
                                    DashTool.ERASER -> onLiveErase(
                                        DashInkMath.eraseAt(
                                            state.strokes, point.x, point.y,
                                            ERASER_RADIUS_FRAC, aspect
                                        )
                                    )
                                    DashTool.SPACE -> state.spaceLineY = start.y
                                    else -> state.live = DashStroke(
                                        0L, state.tool, liveColor(state),
                                        liveWidth(state), listOf(start, point)
                                    )
                                }
                                change.consume()
                            }
                        }
                        state.live = null
                        state.spaceLineY = null
                        when (state.tool) {
                            DashTool.PEN -> if (points.isNotEmpty()) {
                                onCommit(
                                    state.strokes + DashStroke(
                                        System.nanoTime(), DashTool.PEN,
                                        state.color.toArgb(), state.widthFrac,
                                        points.toList()
                                    )
                                )
                            }
                            DashTool.ERASER -> if (erased) onEraseDone()
                            DashTool.SPACE -> {
                                val gap = (last.y - start.y).coerceAtLeast(SPACE_MIN_GAP)
                                onCommit(DashInkMath.insertSpace(state.strokes, start.y, gap))
                            }
                            else -> onCommit(
                                state.strokes + DashStroke(
                                    System.nanoTime(), state.tool, liveColor(state),
                                    liveWidth(state), listOf(start, last)
                                )
                            )
                        }
                    }
                }
            }
    ) {
        // Dotted expanded margin (mockup paper).
        var dx = DOT_STEP_PX / 2f
        while (dx < size.width) {
            var dy = DOT_STEP_PX / 2f
            while (dy < size.height) {
                drawCircle(DashDot, DOT_RADIUS_PX, Offset(dx, dy))
                dy += DOT_STEP_PX
            }
            dx += DOT_STEP_PX
        }
        val rect = dashPageRect(size.width, size.height, aspect)
        // Page shadow + white page.
        drawRoundRect(
            Color(0x22000000),
            Offset(rect[0] + 6f, rect[1] + 8f), Size(rect[2], rect[3]),
            androidx.compose.ui.geometry.CornerRadius(10f, 10f)
        )
        drawRoundRect(
            Color.White, Offset(rect[0], rect[1]), Size(rect[2], rect[3]),
            androidx.compose.ui.geometry.CornerRadius(10f, 10f)
        )
        if (pageBitmap != null && !pageBitmap.isRecycled) {
            drawImage(
                pageBitmap.asImageBitmap(),
                dstOffset = IntOffset(rect[0].toInt(), rect[1].toInt()),
                dstSize = IntSize(rect[2].toInt(), rect[3].toInt())
            )
        }
        drawRect(
            GoldAccent.copy(alpha = 0.55f),
            Offset(rect[0], rect[1]), Size(rect[2], rect[3]),
            style = Stroke(width = 1.6f)
        )
        val all = state.strokes + listOfNotNull(state.live)
        for (stroke in all) drawDashStroke(stroke, rect)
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

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawDashStroke(
    stroke: DashStroke,
    rect: FloatArray
) {
    fun px(p: DashPoint) = Offset(rect[0] + p.x * rect[2], rect[1] + p.y * rect[3])
    when (stroke.tool) {
        DashTool.HIDE -> {
            val r = DashInkMath.hideRect(stroke)
            drawRoundRect(
                Color(stroke.colorArgb),
                Offset(rect[0] + r[0] * rect[2], rect[1] + r[1] * rect[3]),
                Size((r[2] - r[0]) * rect[2], (r[3] - r[1]) * rect[3]),
                androidx.compose.ui.geometry.CornerRadius(8f, 8f)
            )
            // Gold edge so the hidden answer reads as a deliberate bar.
            drawRoundRect(
                GoldAccent,
                Offset(rect[0] + r[0] * rect[2], rect[1] + r[1] * rect[3]),
                Size((r[2] - r[0]) * rect[2], (r[3] - r[1]) * rect[3]),
                androidx.compose.ui.geometry.CornerRadius(8f, 8f),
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
                cap = androidx.compose.ui.graphics.StrokeCap.Round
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
                    cap = androidx.compose.ui.graphics.StrokeCap.Round
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DashToolbar(
    state: DashEditState,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onExport: () -> Unit
) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        FlowRow(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp))
                .background(MaroonPrimary)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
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
            DashToolButton("تراجع", false, onUndo)
            DashToolButton("إعادة", false, onRedo)
            DashToolButton("تصدير PDF", false, onExport)
        }
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (color in DashInkColors) {
                    Box(
                        Modifier.size(30.dp).clip(CircleShape).background(color)
                            .border(
                                if (state.color == color) 3.dp else 1.dp,
                                if (state.color == color) GoldAccent else Color.White,
                                CircleShape
                            )
                            .clickable { state.color = color; state.tool = DashTool.PEN }
                            .semantics { contentDescription = "لون الحبر" }
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("سماكة", fontSize = 12.sp, color = MaroonPrimary)
                for ((index, width) in DashWidths.withIndex()) {
                    Box(
                        Modifier.size((14 + index * 7).dp).clip(CircleShape)
                            .background(
                                if (state.widthFrac == width) GoldAccent else MaroonPrimary
                            )
                            .clickable { state.widthFrac = width }
                            .semantics { contentDescription = "سماكة القلم" }
                    )
                }
            }
        }
        Text(
            "الحفظ تلقائي بعد كل ضربة — ارجع للقراءة وافتح الملف من جديد وتلقى كتاباتك بمكانها",
            fontSize = 11.sp, color = MaroonPrimary.copy(alpha = 0.6f)
        )
    }
}

@Composable
private fun DashToolButton(label: String, active: Boolean, onClick: () -> Unit) {
    Text(
        label,
        Modifier.clip(RoundedCornerShape(50))
            .background(if (active) GoldAccent else Color.Transparent)
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        fontSize = 14.sp,
        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
        color = if (active) MaroonPrimary else Color.White
    )
}
