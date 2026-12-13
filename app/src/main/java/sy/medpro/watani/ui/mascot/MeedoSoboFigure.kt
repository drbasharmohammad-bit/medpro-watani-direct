@file:Suppress("MagicNumber", "LongParameterList", "MatchingDeclarationName")

package sy.medpro.watani.ui.mascot

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import sy.medpro.watani.R
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * «ميدو» the sprout — owner choice 2026-12-13: the licensed "Sobo"
 * character by Patgrivet (CC BY, Rive Marketplace 28761-54484)
 * replaces the brown cat. Her own timeline animations (Idle, Hello,
 * Yes, Talk, Listen on artboard SOBO-Motion-V02; the state machine
 * has no inputs) were rendered frame-by-frame from the original
 * .riv (2,744,286 bytes) into five sprite sheets totalling about
 * 1.26 MB, so the app ships her real movements with NO Rive runtime
 * and no new dependency. Attribution lives only in the credits
 * block, never in student UI.
 *
 * Colour choices are hue tints over her natural green (the stored
 * BROWN value now means «طبيعي», so an old saved choice never
 * breaks). Female-doctors mode adds a soft pink bow by her leaves
 * and rosier cheeks — a gentle touch, no realistic faces. Sensor
 * reactions stay light whole-body motion plus small overlays
 * (wobble, bob, lamp glow, heart, bolt, Zzz), exactly as before;
 * blow/microphone was cancelled by the owner and never returns.
 */

internal data class MeedoClip(val res: Int, val frames: Int, val fps: Int)

internal fun meedoClipFor(state: CatState): MeedoClip = when (state) {
    // Waving hello: welcome, encouragement, giggling taps.
    CatState.WELCOME, CatState.ENCOURAGE, CatState.GIGGLE ->
        MeedoClip(R.drawable.meedo_sobo_hello, frames = 36, fps = 12)
    // Nodding yes: correct answers, celebration, streak, charging,
    // hug, flipped (she nods upside down with the phone).
    CatState.SMILE, CatState.CELEBRATE, CatState.STREAK,
    CatState.CHARGING, CatState.HUGGED, CatState.FLIPPED ->
        MeedoClip(R.drawable.meedo_sobo_yes, frames = 36, fps = 12)
    // Talking with her stick: walking along, surprised nearness.
    CatState.WALKING, CatState.NEAR ->
        MeedoClip(R.drawable.meedo_sobo_talk, frames = 36, fps = 12)
    // Attentive head-tilt listening: comfort after mistakes, shaken.
    CatState.COMFORT_1, CatState.COMFORT_2, CatState.COMFORT_3,
    CatState.SHAKEN ->
        MeedoClip(R.drawable.meedo_sobo_listen, frames = 24, fps = 8)
    // Sleepy breathing idle.
    CatState.SLEEPY ->
        MeedoClip(R.drawable.meedo_sobo_idle, frames = 24, fps = 8)
}

private const val SHEET_COLS = 6
private const val FRAME_W = 240
private const val FRAME_H = 234

/** Hue-rotation matrix (degrees) for her colour choices. */
private fun hueMatrix(degrees: Float): ColorMatrix {
    val rad = Math.toRadians(degrees.toDouble())
    val c = cos(rad).toFloat()
    val s = sin(rad).toFloat()
    return ColorMatrix(
        floatArrayOf(
            0.213f + c * 0.787f - s * 0.213f,
            0.715f - c * 0.715f - s * 0.715f,
            0.072f - c * 0.072f + s * 0.928f, 0f, 0f,
            0.213f - c * 0.213f + s * 0.143f,
            0.715f + c * 0.285f + s * 0.140f,
            0.072f - c * 0.072f - s * 0.283f, 0f, 0f,
            0.213f - c * 0.213f - s * 0.787f,
            0.715f - c * 0.715f + s * 0.715f,
            0.072f + c * 0.928f + s * 0.072f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
    )
}

internal fun meedoColorFilter(color: CatColor): ColorFilter? = when (color) {
    // Natural sprout green, exactly as her author drew her.
    CatColor.BROWN -> null
    CatColor.GRAY -> ColorFilter.colorMatrix(
        ColorMatrix().apply { setToSaturation(0.12f) }
    )
    CatColor.MAROON -> ColorFilter.colorMatrix(hueMatrix(-118f))
    CatColor.BLUE -> ColorFilter.colorMatrix(hueMatrix(104f))
    CatColor.PINK -> ColorFilter.colorMatrix(hueMatrix(218f))
}

@Composable
internal fun MeedoSoboFigure(
    color: CatColor,
    state: CatState,
    intensity: Float,
    girlMode: Boolean,
    reduceMotion: Boolean,
    sleepiness: Float = 0f,
    slideX: Float = 0f,
    walking: Boolean = false
) {
    val clip = meedoClipFor(state)
    val sheet: ImageBitmap = ImageBitmap.imageResource(clip.res)
    var elapsedMs by remember(clip.res) { mutableLongStateOf(0L) }
    LaunchedEffect(clip.res, reduceMotion) {
        if (reduceMotion) {
            elapsedMs = 900L
            return@LaunchedEffect
        }
        var start = -1L
        while (true) {
            withFrameMillis { now ->
                if (start < 0L) start = now
                elapsedMs = now - start
            }
        }
    }
    val frame = if (reduceMotion) {
        clip.frames / 3
    } else {
        ((elapsedMs * clip.fps / 1000L) % clip.frames).toInt()
    }
    val phase = (elapsedMs % 2800L) / 2800f * (2 * Math.PI).toFloat()
    val filter = remember(color) { meedoColorFilter(color) }

    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val move = if (reduceMotion) 0f else 1f
        val wobbleX = when (state) {
            CatState.SHAKEN -> w * 0.030f * intensity * sin(phase * 3) * move
            else -> 0f
        }
        val bobY = when {
            walking || state == CatState.WALKING ->
                -h * 0.020f * abs(sin(phase * 2)) * move
            state == CatState.HUGGED -> h * 0.008f * sin(phase) * move
            state == CatState.CELEBRATE ->
                -h * 0.016f * intensity * abs(sin(phase * 2)) * move
            else -> 0f
        }
        val tilt = when (state) {
            CatState.SHAKEN -> 5f * intensity * sin(phase * 3) * move
            CatState.SLEEPY -> 4f * sleepiness
            else -> slideX * 6f * move
        }
        val hugScale = if (state == CatState.HUGGED) {
            1f + 0.03f * sin(phase) * move
        } else {
            1f
        }
        translate(left = wobbleX, top = bobY) {
            rotate(degrees = tilt, pivot = Offset(w * 0.5f, h * 0.55f)) {
                scale(
                    scaleX = hugScale, scaleY = hugScale,
                    pivot = Offset(w * 0.5f, h * 0.55f)
                ) {
                    drawImage(
                        image = sheet,
                        srcOffset = IntOffset(
                            (frame % SHEET_COLS) * FRAME_W,
                            (frame / SHEET_COLS) * FRAME_H
                        ),
                        srcSize = IntSize(FRAME_W, FRAME_H),
                        dstOffset = IntOffset.Zero,
                        dstSize = IntSize(size.width.toInt(), size.height.toInt()),
                        colorFilter = filter
                    )
                    if (girlMode) drawGirlTouch()
                    if (state == CatState.CELEBRATE || state == CatState.GIGGLE) {
                        drawSparkles(intensity, phase, reduceMotion)
                    }
                    if (state == CatState.COMFORT_2 || state == CatState.COMFORT_3) {
                        drawTear(phase, reduceMotion)
                    }
                }
            }
        }
        drawSensorOverlay(state, sleepiness, phase, reduceMotion)
    }
}

/** Female-doctors touch: pink bow by her leaves + rosier cheeks. */
private fun DrawScope.drawGirlTouch() {
    val w = size.width
    val h = size.height
    // Rosier cheeks over her own blush.
    val cheek = Color(0xFFF28BB4).copy(alpha = 0.16f)
    drawOval(cheek, Offset(w * 0.300f, h * 0.520f), Size(w * 0.10f, h * 0.055f))
    drawOval(cheek, Offset(w * 0.560f, h * 0.520f), Size(w * 0.10f, h * 0.055f))
    // Bow at the base of her right leaves.
    val cx = w * 0.635f
    val cy = h * 0.240f
    val r = w * 0.042f
    val pink = Color(0xFFF28BB4)
    val deep = Color(0xFFD96C9B)
    val left = Path().apply {
        moveTo(cx, cy)
        cubicTo(cx - r * 1.5f, cy - r * 1.1f, cx - r * 1.7f, cy + r * 0.9f, cx, cy + r * 0.35f)
        close()
    }
    val right = Path().apply {
        moveTo(cx, cy)
        cubicTo(cx + r * 1.5f, cy - r * 1.1f, cx + r * 1.7f, cy + r * 0.9f, cx, cy + r * 0.35f)
        close()
    }
    drawPath(left, pink)
    drawPath(right, pink)
    drawCircle(deep, r * 0.42f, Offset(cx, cy + r * 0.12f))
}

/** Celebration sparkles around her leaves, scaled by intensity. */
private fun DrawScope.drawSparkles(intensity: Float, phase: Float, reduceMotion: Boolean) {
    val w = size.width
    val h = size.height
    val spots = listOf(
        0.14f to 0.20f, 0.86f to 0.16f, 0.08f to 0.52f,
        0.93f to 0.48f, 0.24f to 0.06f, 0.76f to 0.05f
    )
    spots.forEachIndexed { i, (fx, fy) ->
        val tw = if (reduceMotion) 1f else 0.55f + 0.45f * abs(sin(phase * 2 + i * 1.3f))
        val r = w * (0.018f + 0.020f * intensity) * tw
        val c = Offset(w * fx, h * fy)
        val ink = if (i % 2 == 0) Color(0xFFF2B53A) else Color(0xFFF28BB4)
        drawLine(ink, Offset(c.x - r, c.y), Offset(c.x + r, c.y), r * 0.5f, StrokeCap.Round)
        drawLine(ink, Offset(c.x, c.y - r), Offset(c.x, c.y + r), r * 0.5f, StrokeCap.Round)
    }
}

/** One clear tear under her left eye on deeper comfort. */
private fun DrawScope.drawTear(phase: Float, reduceMotion: Boolean) {
    val w = size.width
    val h = size.height
    val drop = if (reduceMotion) 0f else h * 0.012f * (0.5f + 0.5f * sin(phase))
    val cx = w * 0.345f
    val cy = h * 0.545f + drop
    val r = w * 0.026f
    val tear = Path().apply {
        moveTo(cx, cy - r * 1.5f)
        cubicTo(cx + r, cy - r * 0.2f, cx + r * 0.8f, cy + r, cx, cy + r)
        cubicTo(cx - r * 0.8f, cy + r, cx - r, cy - r * 0.2f, cx, cy - r * 1.5f)
        close()
    }
    drawPath(tear, Color(0xFFBFE3F5).copy(alpha = 0.92f))
    drawCircle(Color.White.copy(alpha = 0.85f), r * 0.28f, Offset(cx - r * 0.3f, cy + r * 0.25f))
}

/** Small overlays beside her: lamp + Zzz, heart, bolt. */
private fun DrawScope.drawSensorOverlay(
    state: CatState,
    sleepiness: Float,
    phase: Float,
    reduceMotion: Boolean
) {
    val w = size.width
    val h = size.height
    val twinkle = if (reduceMotion) 1f else 0.75f + 0.25f * sin(phase * 2)
    if (sleepiness > 0.45f || state == CatState.SLEEPY) {
        val lamp = Offset(w * 0.10f, h * 0.82f)
        drawCircle(Color(0xFFFFD98A).copy(alpha = 0.35f * twinkle), w * 0.13f, lamp)
        drawCircle(Color(0xFFFFC95E).copy(alpha = 0.85f), w * 0.045f, lamp)
        drawCircle(Color(0xFFFFF3D6), w * 0.022f, lamp)
        listOf(0f, 1f, 2f).forEach { i ->
            val zx = w * (0.80f + i * 0.055f)
            val zy = h * (0.30f - i * 0.085f) +
                if (reduceMotion) 0f else h * 0.008f * sin(phase + i)
            val r = w * (0.016f + i * 0.007f)
            val ink = Color(0xFF7A6AA8).copy(alpha = 0.9f)
            drawLine(ink, Offset(zx - r, zy - r), Offset(zx + r, zy - r), r * 0.55f, StrokeCap.Round)
            drawLine(ink, Offset(zx + r, zy - r), Offset(zx - r, zy + r), r * 0.55f, StrokeCap.Round)
            drawLine(ink, Offset(zx - r, zy + r), Offset(zx + r, zy + r), r * 0.55f, StrokeCap.Round)
        }
    }
    if (state == CatState.HUGGED) {
        val cx = w * 0.86f
        val cy = h * 0.24f + if (reduceMotion) 0f else h * 0.010f * sin(phase)
        val r = w * 0.035f * twinkle
        val heart = Path().apply {
            moveTo(cx, cy + r * 1.1f)
            cubicTo(cx - r * 1.6f, cy - r * 0.2f, cx - r * 0.7f, cy - r * 1.3f, cx, cy - r * 0.45f)
            cubicTo(cx + r * 0.7f, cy - r * 1.3f, cx + r * 1.6f, cy - r * 0.2f, cx, cy + r * 1.1f)
            close()
        }
        drawPath(heart, Color(0xFFF28BB4))
    }
    if (state == CatState.CHARGING) {
        val bx = w * 0.88f
        val by = h * 0.16f
        val bolt = Path().apply {
            moveTo(bx + w * 0.020f, by)
            lineTo(bx - w * 0.030f, by + h * 0.085f)
            lineTo(bx + w * 0.002f, by + h * 0.085f)
            lineTo(bx - w * 0.020f, by + h * 0.165f)
            lineTo(bx + w * 0.038f, by + h * 0.065f)
            lineTo(bx + w * 0.006f, by + h * 0.065f)
            close()
        }
        drawPath(bolt, Color(0xFFF2B53A).copy(alpha = twinkle))
    }
}
