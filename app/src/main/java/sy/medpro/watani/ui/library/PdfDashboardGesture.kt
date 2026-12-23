@file:Suppress("MagicNumber") // transform geometry literals

package sy.medpro.watani.ui.library

import kotlin.math.hypot

/**
 * نموذج التفاعل الواحد لوضع التعديل (1.2.90) على طريقة
 * GoodNotes/Kilonotes: طبقة تحويل واحدة تملك التكبير والتحريك،
 * وطبقة حبر واحدة فوقها بإحداثيات صفحة — مستهلك لمس واحد فقط
 * يقرر: إصبع واحد = أداة، إصبعان = تحريك وتكبير، ولمسة الإصبع
 * الثاني تلغي الضربة الجارية فلا خطوط شاردة. الحبر مربوط
 * بالصفحة لا الشاشة، فالتكبير والتحريك لا يزيحانه أبداً.
 */
internal data class DashTransform(
    val scale: Float = 1f,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f
)

internal enum class DashGestureMode { IDLE, DRAWING, TRANSFORMING, WAIT_ALL_UP }

internal object DashGestureMath {
    const val MIN_SCALE = 1f
    const val MAX_SCALE = 4f

    /** Base page rect (left, top, width, height) in canvas px:
     * the page fills the width (small side margin only) so the
     * book content is large; the wide writing margin is reached
     * by panning / zooming out, never by shrinking the page. */
    fun basePageRect(
        canvasW: Float,
        canvasH: Float,
        aspect: Float,
        marginFrac: Float = 0f
    ): FloatArray {
        val safeAspect = if (aspect > 0f) aspect else 1.414f
        // 1.2.96 (owner photo: small page in a void, fullscreen
        // landscape): fit-page contain at 100% of the limiting
        // dimension, centred — the real-reader model (PDFium
        // viewers: fit page / fit width, min zoom = fit). No
        // 86% cap, no top offset, no shrink for bars: bars are
        // thin overlays, the page owns the screen.
        val margin = marginFrac.coerceIn(0f, 0.2f)
        val availW = canvasW * (1f - 2f * margin)
        val availH = canvasH * (1f - 2f * margin)
        var pageW = availW
        var pageH = pageW * safeAspect
        if (pageH > availH) {
            pageH = availH
            pageW = pageH / safeAspect
        }
        return floatArrayOf(
            (canvasW - pageW) / 2f, (canvasH - pageH) / 2f, pageW, pageH
        )
    }

    /** Vertical flipping is the only page-turn direction
     * (1.2.101): a dominant vertical drag at fit zoom flips —
     * up = next, down = previous. The pager owns the gesture;
     * this pure decision documents/tests the contract. */
    fun verticalFlipTurn(dx: Float, dy: Float, scale: Float): Int = when {
        scale > 1.05f -> 0
        kotlin.math.abs(dy) < 120f -> 0
        kotlin.math.abs(dy) < kotlin.math.abs(dx) * 1.6f -> 0
        dy < 0f -> 1
        else -> -1
    }

    /** Page rect after the single shared transform. */
    fun transformedRect(base: FloatArray, t: DashTransform): FloatArray = floatArrayOf(
        base[0] * t.scale + t.offsetX,
        base[1] * t.scale + t.offsetY,
        base[2] * t.scale,
        base[3] * t.scale
    )

    /** Screen px -> page-normalised ink coordinates. */
    fun screenToPage(
        x: Float,
        y: Float,
        base: FloatArray,
        t: DashTransform
    ): Pair<Float, Float> {
        val rect = transformedRect(base, t)
        return Pair((x - rect[0]) / rect[2], (y - rect[1]) / rect[3])
    }

    /** Page-normalised -> screen px (inverse of [screenToPage]). */
    fun pageToScreen(
        px: Float,
        py: Float,
        base: FloatArray,
        t: DashTransform
    ): Pair<Float, Float> {
        val rect = transformedRect(base, t)
        return Pair(rect[0] + px * rect[2], rect[1] + py * rect[3])
    }

    /**
     * Two-finger pinch+pan anchored at the fingers' centroid:
     * the page point under the centroid stays under it while the
     * scale follows the finger distance — zoom and pan in one
     * motion, exactly the notes-app model.
     */
    @Suppress("LongParameterList") // centroid+distance pairs are the gesture
    fun pinch(
        t: DashTransform,
        prevCentroidX: Float,
        prevCentroidY: Float,
        prevDistance: Float,
        centroidX: Float,
        centroidY: Float,
        distance: Float
    ): DashTransform {
        if (prevDistance <= 0f || distance <= 0f) return t
        val newScale = (t.scale * distance / prevDistance)
            .coerceIn(MIN_SCALE, MAX_SCALE)
        val ratio = newScale / t.scale
        return DashTransform(
            scale = newScale,
            offsetX = centroidX - (prevCentroidX - t.offsetX) * ratio,
            offsetY = centroidY - (prevCentroidY - t.offsetY) * ratio
        )
    }

    /**
     * Keeps at least [KEEP_VISIBLE_PX] of the page on screen:
     * pinch/pan can never throw the page into the void (the
     * «قساوة/أخطاء تقريب» complaint), in reading and edit alike.
     */
    fun clampTransform(
        t: DashTransform,
        canvasW: Float,
        canvasH: Float,
        aspect: Float,
        marginFrac: Float = 0f
    ): DashTransform {
        val base = basePageRect(canvasW, canvasH, aspect, marginFrac)
        val rect = transformedRect(base, t)
        val keep = KEEP_VISIBLE_PX
        val dx = when {
            rect[0] + rect[2] < keep -> keep - (rect[0] + rect[2])
            rect[0] > canvasW - keep -> (canvasW - keep) - rect[0]
            else -> 0f
        }
        val dy = when {
            rect[1] + rect[3] < keep -> keep - (rect[1] + rect[3])
            rect[1] > canvasH - keep -> (canvasH - keep) - rect[1]
            else -> 0f
        }
        return t.copy(offsetX = t.offsetX + dx, offsetY = t.offsetY + dy)
    }

    const val KEEP_VISIBLE_PX = 80f

    fun centroidAndDistance(
        x0: Float,
        y0: Float,
        x1: Float,
        y1: Float
    ): FloatArray = floatArrayOf(
        (x0 + x1) / 2f,
        (y0 + y1) / 2f,
        hypot(x1 - x0, y1 - y0)
    )

    /** The one arbiter: how many fingers are down decides the mode.
     * A second finger during a stroke cancels that stroke. */
    fun modeFor(pointerCount: Int, current: DashGestureMode): DashGestureMode =
        when {
            pointerCount >= 2 -> DashGestureMode.TRANSFORMING
            pointerCount == 1 && current == DashGestureMode.IDLE ->
                DashGestureMode.DRAWING
            pointerCount == 1 -> DashGestureMode.WAIT_ALL_UP
            else -> DashGestureMode.IDLE
        }

    fun cancelsStrokeOnSecondFinger(current: DashGestureMode): Boolean =
        current == DashGestureMode.DRAWING
}
