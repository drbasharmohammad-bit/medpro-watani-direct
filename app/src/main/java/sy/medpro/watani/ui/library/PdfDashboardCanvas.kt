@file:Suppress("MagicNumber", "LongParameterList", "LongMethod", "CyclomaticComplexMethod", "ComplexCondition") // dashboard canvas geometry

package sy.medpro.watani.ui.library

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.MaroonPrimary

internal val DashDot = Color(0xFFD8C9A8)
internal const val HIGHLIGHT_WIDTH_FRAC = 0.028f
internal const val UNDERLINE_WIDTH_FRAC = 0.0035f
internal const val ERASER_RADIUS_FRAC = 0.03f
internal const val SPACE_MIN_GAP = 0.03f
internal const val DOT_STEP_PX = 34f
internal const val DOT_RADIUS_PX = 2.2f

@Composable
internal fun DashCanvas(
    state: DashEditState,
    strokes: List<DashStroke>,
    pageBitmap: Bitmap?,
    pageAspect: Float,
    onCommit: (List<DashStroke>) -> Unit,
    onLiveStrokes: (List<DashStroke>) -> Unit,
    onEraseDone: (List<DashStroke>) -> Unit,
    reading: Boolean = false,
    textHighlightRects: List<sy.medpro.watani.data.WordBox> = emptyList(),
    onTextSelect: (DashPoint, DashPoint) -> Unit = { _, _ -> },
    onTapPage: (DashPoint) -> Unit = {},
    onSwipeTurn: (Int) -> Unit = {}
) {
    val aspect = if (pageAspect > 0f) pageAspect else 1.414f
    val currentStrokes by rememberUpdatedState(strokes)
    val currentCommit by rememberUpdatedState(onCommit)
    val currentLive by rememberUpdatedState(onLiveStrokes)
    val currentEraseDone by rememberUpdatedState(onEraseDone)
    val currentTextSelect by rememberUpdatedState(onTextSelect)
    val currentTapPage by rememberUpdatedState(onTapPage)
    val currentReading by rememberUpdatedState(reading)
    val currentSwipeTurn by rememberUpdatedState(onSwipeTurn)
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
                var handLast: Offset? = null
                var handStart: Offset? = null
                var selectStart: DashPoint? = null
                var selectLast: DashPoint? = null
                var lassoSelected = emptySet<Long>()
                var lassoMoveBefore: List<DashStroke>? = null
                var lassoLast: DashPoint? = null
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
                            val fixed = if (
                                state.tool == DashTool.PEN &&
                                state.penType == DashPenType.BALL
                            ) {
                                0.5f // ball pen: constant width
                            } else {
                                pressure.coerceIn(0f, 1f)
                                    .takeIf { it > 0f } ?: 0.5f
                            }
                            return DashPoint(px, py, fixed)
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
                                    state.transform = DashGestureMath.clampTransform(
                                        DashGestureMath.pinch(
                                            state.transform,
                                            prev[0], prev[1], prev[2],
                                            cd[0], cd[1], cd[2]
                                        ),
                                        size.width.toFloat(),
                                        size.height.toFloat(), aspect
                                    )
                                }
                                prevCentroid = cd
                                pressed.forEach { it.consume() }
                            }
                            pressed.size == 1 -> {
                                prevCentroid = null
                                val change = pressed[0]
                                if (state.tool == DashTool.TEXT_SELECT) {
                                    // Direct text selection in
                                    // reading: drag (or tap) over
                                    // words; release hands the
                                    // page-normalised rect to the
                                    // reader's highlight/FSRS path.
                                    val p = norm(change.position, 0.5f)
                                    if (mode == DashGestureMode.IDLE) {
                                        mode = DashGestureMode.DRAWING
                                        selectStart = p
                                    }
                                    selectLast = p
                                    selectStart?.let { s0 ->
                                        state.lassoRect = floatArrayOf(
                                            minOf(s0.x, p.x), minOf(s0.y, p.y),
                                            maxOf(s0.x, p.x), maxOf(s0.y, p.y)
                                        )
                                    }
                                    change.consume()
                                } else if (state.tool == DashTool.LASSO) {
                                    // Lasso (GoodNotes-style): drag a
                                    // rectangle to select ink, then
                                    // drag inside it to move it.
                                    val p = norm(change.position, 0.5f)
                                    val rectNow = state.lassoRect
                                    if (mode == DashGestureMode.IDLE) {
                                        mode = DashGestureMode.DRAWING
                                        start = p
                                        if (rectNow != null &&
                                            lassoSelected.isNotEmpty() &&
                                            p.x in rectNow[0]..rectNow[2] &&
                                            p.y in rectNow[1]..rectNow[3]
                                        ) {
                                            lassoMoveBefore = currentStrokes
                                            lassoLast = p
                                        } else {
                                            lassoSelected = emptySet()
                                            state.lassoRect = floatArrayOf(
                                                p.x, p.y, p.x, p.y
                                            )
                                        }
                                    } else if (mode == DashGestureMode.DRAWING) {
                                        val mv = lassoLast
                                        if (mv != null) {
                                            val ddx = p.x - mv.x
                                            val ddy = p.y - mv.y
                                            lassoLast = p
                                            currentLive(
                                                currentStrokes.map { st ->
                                                    if (st.id in lassoSelected) {
                                                        st.copy(
                                                            points = st.points.map { q ->
                                                                q.copy(
                                                                    x = q.x + ddx,
                                                                    y = q.y + ddy
                                                                )
                                                            }
                                                        )
                                                    } else {
                                                        st
                                                    }
                                                }
                                            )
                                            state.lassoRect?.let { r ->
                                                state.lassoRect = floatArrayOf(
                                                    r[0] + ddx, r[1] + ddy,
                                                    r[2] + ddx, r[3] + ddy
                                                )
                                            }
                                        } else {
                                            start?.let { st0 ->
                                                state.lassoRect = floatArrayOf(
                                                    minOf(st0.x, p.x),
                                                    minOf(st0.y, p.y),
                                                    maxOf(st0.x, p.x),
                                                    maxOf(st0.y, p.y)
                                                )
                                            }
                                        }
                                    }
                                    change.consume()
                                } else if (state.tool == DashTool.HAND) {
                                    // Hand tool (1.2.93): one
                                    // finger pans the page.
                                    if (handLast == null) handStart = change.position
                                    handLast?.let { prev ->
                                        state.transform =
                                            DashGestureMath.clampTransform(
                                                state.transform.copy(
                                                    offsetX = state.transform.offsetX +
                                                        (change.position.x - prev.x),
                                                    offsetY = state.transform.offsetY +
                                                        (change.position.y - prev.y)
                                                ),
                                                size.width.toFloat(),
                                                size.height.toFloat(), aspect
                                            )
                                    }
                                    handLast = change.position
                                    change.consume()
                                } else {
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
                                            // No list copy per move
                                            // event (long strokes were
                                            // O(n^2)); the live stroke
                                            // shares the growing list
                                            // and a tick invalidates
                                            // the draw phase only.
                                            if (state.live == null) {
                                                state.live = DashStroke(
                                                    0L, DashTool.PEN,
                                                    penColor(state),
                                                    penWidth(state), points
                                                )
                                            }
                                            state.liveTick++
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
                            }
                            else -> {
                                prevCentroid = null
                                if (state.tool == DashTool.TEXT_SELECT &&
                                    mode == DashGestureMode.DRAWING
                                ) {
                                    val s0 = selectStart
                                    val l0 = selectLast
                                    state.lassoRect = null
                                    selectStart = null
                                    selectLast = null
                                    mode = DashGestureMode.IDLE
                                    if (s0 != null && l0 != null) {
                                        currentTextSelect(s0, l0)
                                    }
                                } else if (state.tool == DashTool.HAND &&
                                    handStart != null && handLast != null &&
                                    DashGestureMath.swipeTurn(
                                        handLast!!.x - handStart!!.x,
                                        handLast!!.y - handStart!!.y,
                                        state.transform.scale
                                    ) != 0
                                ) {
                                    // Swipe turns the page at fit
                                    // zoom (reading, editing-hand and
                                    // fullscreen alike) — fullscreen
                                    // must never trap the reader.
                                    val dir = DashGestureMath.swipeTurn(
                                        handLast!!.x - handStart!!.x,
                                        handLast!!.y - handStart!!.y,
                                        state.transform.scale
                                    )
                                    state.transform = DashTransform()
                                    currentSwipeTurn(dir)
                                } else if (currentReading &&
                                    state.tool == DashTool.HAND &&
                                    handStart != null && handLast != null &&
                                    (handLast!! - handStart!!).getDistance() < 14f
                                ) {
                                    // A tap on a word in reading
                                    // highlights it directly.
                                    currentTapPage(norm(handLast!!, 0.5f))
                                }
                                handLast = null
                                handStart = null
                                if (state.tool == DashTool.LASSO &&
                                    mode == DashGestureMode.DRAWING
                                ) {
                                    val before = lassoMoveBefore
                                    if (before != null) {
                                        currentEraseDone(before)
                                        lassoMoveBefore = null
                                        lassoLast = null
                                        lassoSelected = emptySet()
                                        state.lassoRect = null
                                    } else {
                                        val r = state.lassoRect
                                        lassoSelected = if (r == null) {
                                            emptySet()
                                        } else {
                                            currentStrokes.filter { st ->
                                                st.points.any { q ->
                                                    q.x in r[0]..r[2] &&
                                                        q.y in r[1]..r[3]
                                                }
                                            }.map { it.id }.toSet()
                                        }
                                        if (lassoSelected.isEmpty()) {
                                            state.lassoRect = null
                                        }
                                    }
                                    mode = DashGestureMode.IDLE
                                } else if (mode == DashGestureMode.DRAWING) {
                                    val s = start
                                    val l = last
                                    state.live = null
                                    state.spaceLineY = null
                                    when (state.tool) {
                                        DashTool.PEN -> if (points.isNotEmpty()) {
                                            currentCommit(
                                                currentStrokes + DashStroke(
                                                    System.nanoTime(), DashTool.PEN,
                                                    penColor(state),
                                                    penWidth(state), points.toList()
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
                                        else -> if (
                                            s != null && l != null &&
                                            kotlin.math.hypot(
                                                (l.x - s.x).toDouble(),
                                                (l.y - s.y).toDouble()
                                            ) > 0.004
                                        ) {
                                            // A bare tap is not a hide
                                            // bar / highlight (reader
                                            // audit: invisible saved
                                            // strokes).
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
        // Fully dotted dashboard (1.2.93): the grid covers the
        // WHOLE canvas in page space, aligned to the page, so
        // every margin around the page is dotted paper.
        // Paper template in ONE draw call (smoothness fix: the
        // old loop issued ~2,200 drawCircle calls per frame and
        // pan/pinch visibly stuttered and flickered).
        val step = DOT_STEP_PX * state.transform.scale
        if (step > 4f && state.paperStyle != DashPaperStyle.BLANK) {
            var startX = rect[0] % step
            if (startX > 0f) startX -= step
            var startY = rect[1] % step
            if (startY > 0f) startY -= step
            when (state.paperStyle) {
                DashPaperStyle.DOTTED -> {
                    val pts = ArrayList<Offset>(2400)
                    var dx = startX
                    while (dx < size.width) {
                        var dy = startY
                        while (dy < size.height) {
                            pts.add(Offset(dx, dy))
                            dy += step
                        }
                        dx += step
                    }
                    drawPoints(
                        pts,
                        androidx.compose.ui.graphics.PointMode.Points,
                        DashDot,
                        strokeWidth = DOT_RADIUS_PX * 2f *
                            state.transform.scale,
                        cap = StrokeCap.Round
                    )
                }
                DashPaperStyle.GRID, DashPaperStyle.LINED -> {
                    var dy = startY
                    while (dy < size.height) {
                        drawLine(
                            DashDot, Offset(0f, dy),
                            Offset(size.width, dy), strokeWidth = 1f
                        )
                        dy += step
                    }
                    if (state.paperStyle == DashPaperStyle.GRID) {
                        var dx = startX
                        while (dx < size.width) {
                            drawLine(
                                DashDot, Offset(dx, 0f),
                                Offset(dx, size.height),
                                strokeWidth = 1f
                            )
                            dx += step
                        }
                    }
                }
                DashPaperStyle.BLANK -> Unit
            }
        }
        // Lasso selection rectangle (page coords -> screen).
        state.lassoRect?.let { r ->
            drawRoundRect(
                GoldAccent.copy(alpha = 0.12f),
                Offset(rect[0] + r[0] * rect[2], rect[1] + r[1] * rect[3]),
                Size((r[2] - r[0]) * rect[2], (r[3] - r[1]) * rect[3]),
                CornerRadius(6f, 6f)
            )
            if (r[2] - r[0] >= 0.005f && r[3] - r[1] >= 0.003f) drawRoundRect(
                GoldAccent,
                Offset(rect[0] + r[0] * rect[2], rect[1] + r[1] * rect[3]),
                Size((r[2] - r[0]) * rect[2], (r[3] - r[1]) * rect[3]),
                CornerRadius(6f, 6f),
                style = Stroke(width = 2f)
            )
        }
        // Read the live tick so a growing stroke redraws.
        @Suppress("UNUSED_EXPRESSION") state.liveTick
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
        // Saved yellow text highlights, in page space.
        for (w in textHighlightRects) {
            drawRect(
                Color(0xFFFFEB3B),
                Offset(rect[0] + w.x0 * rect[2], rect[1] + w.y0 * rect[3]),
                Size((w.x1 - w.x0) * rect[2], (w.y1 - w.y0) * rect[3]),
                alpha = 0.45f
            )
        }
        for (stroke in strokes + listOfNotNull(state.live)) {
            // Hide-answer bars are an EDIT/self-test layer: they
            // never cover the page in reading (the red half-screen).
            if (reading && stroke.tool == DashTool.HIDE) continue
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
            if (r[2] - r[0] >= 0.005f && r[3] - r[1] >= 0.003f) drawRoundRect(
                Color(stroke.colorArgb).copy(alpha = 0.94f),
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
            val a = stroke.points.firstOrNull()
            val b = stroke.points.lastOrNull()
            if (a != null && b != null) drawLine(
                Color(stroke.colorArgb).copy(
                    alpha = if (stroke.tool == DashTool.HIGHLIGHT) 0.30f else 1f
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

private fun penColor(state: DashEditState): Int = when (state.penType) {
    DashPenType.PENCIL -> Color(0xFF4B5563).copy(alpha = 0.75f).toArgb()
    else -> state.color.toArgb()
}

private fun penWidth(state: DashEditState): Float = when (state.penType) {
    DashPenType.BALL -> state.widthFrac * 0.8f
    DashPenType.PENCIL -> state.widthFrac * 0.55f
    DashPenType.BRUSH -> state.widthFrac * 2.4f
    DashPenType.FOUNTAIN -> state.widthFrac
}

