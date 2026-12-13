@file:Suppress("MagicNumber", "LongMethod", "CyclomaticComplexMethod", "LongParameterList", "MatchingDeclarationName")

package sy.medpro.watani.ui.mascot

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import kotlin.math.abs
import kotlin.math.sin

/** Fur palette per colour choice, incl. the owner's pink. */
internal data class MeedoPalette(val fur: Color, val dark: Color, val light: Color)

internal fun meedoPalette(color: CatColor): MeedoPalette = when (color) {
    CatColor.BROWN -> MeedoPalette(Color(0xFFB5722F), Color(0xFF8A5220), Color(0xFFF3D9B8))
    CatColor.GRAY -> MeedoPalette(Color(0xFF8A8F99), Color(0xFF5F646E), Color(0xFFE3E6EB))
    CatColor.MAROON -> MeedoPalette(Color(0xFF8E2A40), Color(0xFF641C2D), Color(0xFFF0CBD3))
    CatColor.BLUE -> MeedoPalette(Color(0xFF4A86E8), Color(0xFF2F5FB3), Color(0xFFCFE2FB))
    CatColor.PINK -> MeedoPalette(Color(0xFFF2A7C3), Color(0xFFD96C9B), Color(0xFFFDE3EE))
}

/**
 * ميدو as a fully articulated vector cat (owner order 2026-12-13:
 * «حركات حقيقية بمستوى Rive… ما عم تعمل شي خالص» — no more a
 * static picture shaking). Every part moves on its own joint with
 * secondary motion: ears twitch and flatten, head bobs/tilts/droops
 * independently of a breathing body, front paws wave and clap, the
 * tail waves segment by segment with lag, whiskers sway, pupils
 * wander, she blinks, talks, hops with squash-and-stretch and
 * cries a clear white tear. OWNER VERDICT 2026-12-13: this original
 * brown-cat face is the approved ميدو — do NOT redesign her shape.
 * Sensor reactions are light whole-cat motion + small overlays only
 * (wobble, bob, lamp glow, heart, Zzz), never new limbs or features.
 * Pure Compose Canvas: no Rive runtime,
 * no new dependency, colours incl. pink switch instantly.
 * [phase] is one continuous cycle; reduced motion freezes her
 * mid-expression.
 */
@Composable
internal fun MeedoVectorCat(
    color: CatColor,
    state: CatState,
    intensity: Float,
    girlMode: Boolean,
    phase: Float,
    reduceMotion: Boolean,
    sleepiness: Float = 0f,
    slideX: Float = 0f,
    walking: Boolean = false
) {
    val palette = meedoPalette(color)
    // Sensor states reuse her original expressions; the reaction is
    // carried by light whole-cat motion and overlays, not a new shape.
    val faceState = when (state) {
        CatState.SHAKEN, CatState.NEAR -> CatState.COMFORT_1
        CatState.SLEEPY -> CatState.ENCOURAGE
        CatState.HUGGED, CatState.CHARGING, CatState.WALKING,
        CatState.FLIPPED -> CatState.SMILE
        else -> state
    }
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
                scale(scaleX = hugScale, scaleY = hugScale,
                    pivot = Offset(w * 0.5f, h * 0.55f)) {
                    drawMeedo(palette, faceState, intensity, girlMode, phase, reduceMotion)
                }
            }
        }
        drawSensorOverlay(state, sleepiness, phase, reduceMotion)
    }
}

/** Small overlays beside her original face: lamp, heart, bolt, Zzz. */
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
        // Warm lamp glow at her side + rising Zzz.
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
            drawLine(ink, Offset(zx - r, zy - r), Offset(zx + r, zy - r),
                strokeWidth = r * 0.55f, cap = StrokeCap.Round)
            drawLine(ink, Offset(zx + r, zy - r), Offset(zx - r, zy + r),
                strokeWidth = r * 0.55f, cap = StrokeCap.Round)
            drawLine(ink, Offset(zx - r, zy + r), Offset(zx + r, zy + r),
                strokeWidth = r * 0.55f, cap = StrokeCap.Round)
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

private fun DrawScope.drawMeedo(
    palette: MeedoPalette,
    state: CatState,
    intensity: Float,
    girlMode: Boolean,
    phase: Float,
    reduceMotion: Boolean
) {
    val w = size.width
    val h = size.height
    val ink = Color(0xFF3A2415)
    val happy = state == CatState.SMILE || state == CatState.CELEBRATE ||
        state == CatState.GIGGLE || state == CatState.WELCOME ||
        state == CatState.STREAK || state == CatState.ENCOURAGE
    val celebrating = state == CatState.CELEBRATE || state == CatState.GIGGLE
    val sad = state == CatState.COMFORT_2 || state == CatState.COMFORT_3
    val surprised = state == CatState.COMFORT_1

    fun s(v: Float): Float = if (reduceMotion) 0f else sin(v)
    val breath = s(phase)                       // slow breathing
    val sway = s(phase)                         // body sway
    val hop = if (celebrating && !reduceMotion) abs(sin(phase)) else 0f
    val squash = when {
        reduceMotion -> 0f
        celebrating -> 0.10f * sin(phase * 2)
        else -> 0.02f * breath
    }
    val bodyY = h * (0.012f * breath - 0.10f * hop * (0.5f + intensity))
    val headTilt = when {
        reduceMotion -> 0f
        sad -> 7f + 2f * s(phase)
        celebrating -> 6f * s(phase)
        else -> 3.2f * sway
    }
    val headBob = h * when {
        reduceMotion -> 0f
        celebrating -> -0.02f * hop
        sad -> 0.018f + 0.006f * s(phase)
        else -> 0.010f * breath
    }
    val earTwitch = if (reduceMotion) 0f else {
        val t = (phase / (2 * Math.PI).toFloat()) % 1f
        if (t in 0.30f..0.42f) sin((t - 0.30f) / 0.12f * Math.PI.toFloat()) else 0f
    }
    val earDroop = if (sad) 26f else if (surprised) -8f else 0f
    val pawWave = when {
        reduceMotion -> 0f
        celebrating -> s(phase * 2)
        state == CatState.SMILE || state == CatState.WELCOME -> s(phase * 2)
        else -> 0.35f * s(phase)
    }
    val talk = if (reduceMotion) 0.4f else 0.5f + 0.5f * sin(phase * 3)
    val blink = if (reduceMotion) 0f else {
        val t = (phase / (2 * Math.PI).toFloat()) % 1f
        if (t in 0.80f..0.87f) sin((t - 0.80f) / 0.07f * Math.PI.toFloat()) else 0f
    }

    translate(top = bodyY) {
        // ---- Tail: three lagging segments waving behind her.
        val tailBase = Offset(w * 0.70f, h * 0.88f)
        val wag1 = s(phase * 2)
        val wag2 = s(phase * 2 - 0.7f)
        val wag3 = s(phase * 2 - 1.4f)
        val tailMid = Offset(w * (0.90f + 0.02f * wag1), h * 0.84f)
        val tailUp = Offset(w * (0.96f + 0.035f * wag2), h * 0.66f)
        val tailTip = Offset(
            w * (0.90f + 0.05f * wag3),
            h * (0.50f + 0.04f * wag3 + if (sad) 0.10f else 0f)
        )
        val tailPath = Path().apply {
            moveTo(tailBase.x, tailBase.y)
            cubicTo(tailMid.x, tailMid.y, tailUp.x, tailUp.y, tailTip.x, tailTip.y)
        }
        drawPath(tailPath, palette.fur, style = Stroke(w * 0.085f, cap = StrokeCap.Round))
        drawPath(
            tailPath, palette.dark.copy(alpha = 0.35f),
            style = Stroke(w * 0.030f, cap = StrokeCap.Round)
        )
        drawCircle(Color.White.copy(alpha = 0.9f), w * 0.038f, tailTip)

        // ---- Body: breathing oval with a light belly.
        val bodyCx = w * (0.50f + 0.008f * sway)
        val bodyCy = h * 0.82f
        val bodyRx = w * 0.235f * (1f - squash * 0.5f)
        val bodyRy = h * 0.205f * (1f + squash * 0.5f + 0.02f * breath)
        drawOval(
            palette.fur,
            topLeft = Offset(bodyCx - bodyRx, bodyCy - bodyRy),
            size = Size(bodyRx * 2, bodyRy * 2)
        )
        drawOval(
            palette.light,
            topLeft = Offset(bodyCx - bodyRx * 0.55f, bodyCy - bodyRy * 0.45f),
            size = Size(bodyRx * 1.1f, bodyRy * 1.25f)
        )
        // Body stripes.
        listOf(-0.55f, 0.55f).forEach { side ->
            drawArc(
                palette.dark.copy(alpha = 0.45f), startAngle = -40f, sweepAngle = 80f,
                useCenter = false,
                topLeft = Offset(bodyCx + side * bodyRx - w * 0.05f, bodyCy - bodyRy * 0.7f),
                size = Size(w * 0.10f, bodyRy * 1.1f),
                style = Stroke(w * 0.018f, cap = StrokeCap.Round)
            )
        }

        // ---- Front paws: wave/clap when happy, rest when idle,
        // one reaches out in comfort.
        val pawLift = when {
            celebrating -> 0.16f + 0.05f * pawWave
            state == CatState.SMILE || state == CatState.WELCOME -> 0.13f + 0.04f * pawWave
            sad || surprised -> 0.05f
            else -> 0.015f * (1f + pawWave)
        }
        listOf(-1f, 1f).forEach { side ->
            val raised = celebrating || side > 0f
            val lift = if (raised) pawLift else pawLift * 0.25f
            val pawCx = bodyCx + side * w * (0.17f + if (raised) 0.05f * abs(pawWave) else 0f)
            val pawCy = h * (0.97f - lift)
            // Arm from shoulder to paw.
            drawLine(
                palette.fur,
                Offset(bodyCx + side * bodyRx * 0.75f, bodyCy + bodyRy * 0.25f),
                Offset(pawCx, pawCy),
                strokeWidth = w * 0.085f, cap = StrokeCap.Round
            )
            drawOval(
                palette.light,
                topLeft = Offset(pawCx - w * 0.055f, pawCy - h * 0.045f),
                size = Size(w * 0.11f, h * 0.09f)
            )
            // Toe beans.
            drawCircle(
                Color(0xFFF4A7B9), w * 0.020f,
                Offset(pawCx, pawCy + h * 0.008f)
            )
        }

        // ---- Head group: tilts and bobs on its own joint.
        val headCx = w * 0.50f
        val headCy = h * 0.40f + headBob
        val headRx = w * 0.305f * (1f - squash * 0.4f)
        val headRy = h * 0.315f * (1f + squash * 0.4f)
        rotate(degrees = headTilt, pivot = Offset(headCx, headCy + headRy * 0.7f)) {
            // Ears, each rotating on its base (twitch / droop).
            listOf(-1f, 1f).forEach { side ->
                val earBase = Offset(headCx + side * headRx * 0.68f, headCy - headRy * 0.72f)
                val twitch = if (side > 0f) earTwitch * 14f else earTwitch * 5f
                rotate(
                    degrees = side * (earDroop + twitch),
                    pivot = earBase
                ) {
                    val tip = Offset(
                        headCx + side * headRx * 0.92f,
                        headCy - headRy * 1.28f
                    )
                    val outer = Offset(headCx + side * headRx * 1.02f, headCy - headRy * 0.45f)
                    val ear = Path().apply {
                        moveTo(earBase.x - side * w * 0.02f, earBase.y)
                        quadraticBezierTo(tip.x, tip.y, outer.x, outer.y)
                        quadraticBezierTo(
                            headCx + side * headRx * 0.55f, headCy - headRy * 0.55f,
                            earBase.x - side * w * 0.02f, earBase.y
                        )
                        close()
                    }
                    drawPath(ear, palette.fur)
                    val inner = Path().apply {
                        moveTo(earBase.x + side * w * 0.015f, earBase.y - h * 0.01f)
                        quadraticBezierTo(
                            tip.x - side * w * 0.03f, tip.y + h * 0.07f,
                            outer.x - side * w * 0.045f, outer.y + h * 0.02f
                        )
                        quadraticBezierTo(
                            headCx + side * headRx * 0.62f, headCy - headRy * 0.58f,
                            earBase.x + side * w * 0.015f, earBase.y - h * 0.01f
                        )
                        close()
                    }
                    drawPath(inner, Color(0xFFF7C8D8))
                }
            }

            // Face disc + forehead stripes.
            drawOval(
                palette.fur,
                topLeft = Offset(headCx - headRx, headCy - headRy),
                size = Size(headRx * 2, headRy * 2)
            )
            listOf(-0.28f, 0f, 0.28f).forEach { off ->
                drawLine(
                    palette.dark.copy(alpha = 0.5f),
                    Offset(headCx + off * headRx, headCy - headRy * 0.98f),
                    Offset(headCx + off * headRx * 0.9f, headCy - headRy * 0.78f),
                    strokeWidth = w * 0.016f, cap = StrokeCap.Round
                )
            }
            // Muzzle.
            drawOval(
                palette.light.copy(alpha = 0.85f),
                topLeft = Offset(headCx - headRx * 0.42f, headCy + headRy * 0.28f),
                size = Size(headRx * 0.84f, headRy * 0.62f)
            )

            // Blush.
            val blushAlpha = when {
                girlMode && happy -> 0.55f
                happy -> 0.35f + 0.3f * intensity
                girlMode -> 0.35f
                else -> 0.18f
            }
            listOf(-1f, 1f).forEach { side ->
                drawOval(
                    Color(0xFFF4A7B9).copy(alpha = blushAlpha),
                    topLeft = Offset(
                        headCx + side * headRx * 0.68f - w * 0.045f,
                        headCy + headRy * 0.30f
                    ),
                    size = Size(w * 0.09f, h * 0.07f)
                )
            }

            // Eyes: white, iris, pupil, highlights; pupils wander.
            val lookX = if (reduceMotion) 0f else 0.014f * sin(phase * 0.5f)
            val lookY = if (reduceMotion) 0f else 0.010f * sin(phase)
            listOf(-1f, 1f).forEach { side ->
                val eyeCx = headCx + side * headRx * 0.42f
                val eyeCy = headCy - headRy * 0.08f
                val eyeW = w * 0.135f
                val eyeH = h * 0.20f
                drawOval(
                    Color.White,
                    topLeft = Offset(eyeCx - eyeW / 2, eyeCy - eyeH / 2),
                    size = Size(eyeW, eyeH)
                )
                val irisCx = eyeCx + w * lookX
                val irisCy = eyeCy + h * lookY
                drawOval(
                    Color(0xFF2A1A3E),
                    topLeft = Offset(irisCx - eyeW * 0.31f, irisCy - eyeH * 0.39f),
                    size = Size(eyeW * 0.62f, eyeH * 0.78f)
                )
                drawCircle(
                    Color.White, w * 0.016f,
                    Offset(irisCx - eyeW * 0.12f, irisCy - eyeH * 0.18f)
                )
                drawCircle(
                    Color.White.copy(alpha = 0.75f), w * 0.008f,
                    Offset(irisCx + eyeW * 0.14f, irisCy + eyeH * 0.14f)
                )
                // Lid: blink / joy squeeze / sad droop.
                val lidDrop = when {
                    sad -> 0.36f + 0.06f * s(phase)
                    happy && intensity > 0.75f -> 0.22f + 0.08f * abs(s(phase))
                    else -> blink * 0.94f
                }.coerceIn(0f, 0.96f)
                if (lidDrop > 0.02f) {
                    drawArc(
                        palette.fur, startAngle = 180f, sweepAngle = 180f,
                        useCenter = true,
                        topLeft = Offset(
                            eyeCx - eyeW * 0.55f,
                            eyeCy - eyeH / 2 - eyeH * (1f - lidDrop) / 2
                        ),
                        size = Size(eyeW * 1.1f, eyeH * (0.35f + lidDrop))
                    )
                }
                // Brow.
                val browLift = when {
                    surprised -> -0.05f
                    happy -> -0.03f - 0.02f * intensity
                    sad -> 0.02f
                    else -> 0f
                }
                val browSlant = if (sad) 0.05f else 0f
                val browY = headCy - headRy * (0.52f - browLift)
                val browPath = Path().apply {
                    moveTo(eyeCx - side * w * 0.035f, browY - h * browSlant)
                    quadraticBezierTo(
                        eyeCx, browY - h * 0.025f,
                        eyeCx + side * w * 0.035f, browY + h * browSlant * 0.4f
                    )
                }
                drawPath(
                    browPath, ink.copy(alpha = 0.75f),
                    style = Stroke(w * 0.010f, cap = StrokeCap.Round)
                )
            }

            // Nose + mouth (talks, smiles, laughs, droops).
            val noseCy = headCy + headRy * 0.34f
            val nose = Path().apply {
                moveTo(headCx - w * 0.020f, noseCy)
                quadraticBezierTo(headCx, noseCy + h * 0.028f, headCx + w * 0.020f, noseCy)
                quadraticBezierTo(headCx, noseCy - h * 0.012f, headCx - w * 0.020f, noseCy)
                close()
            }
            drawPath(nose, Color(0xFFE87A9C))
            val mouthY = noseCy + h * 0.045f
            when {
                surprised -> {
                    val r = w * (0.016f + 0.009f * talk)
                    drawOval(
                        ink.copy(alpha = 0.85f),
                        topLeft = Offset(headCx - r, mouthY - r * 1.2f),
                        size = Size(r * 2, r * 2.4f)
                    )
                }
                sad -> {
                    val depth = h * (0.025f + 0.04f * intensity)
                    val half = w * 0.038f
                    val path = Path().apply {
                        moveTo(headCx - half, mouthY + depth)
                        quadraticBezierTo(headCx, mouthY - depth, headCx + half, mouthY + depth)
                    }
                    drawPath(
                        path, ink.copy(alpha = 0.85f),
                        style = Stroke(w * 0.011f, cap = StrokeCap.Round)
                    )
                }
                intensity > 0.62f && happy -> {
                    val half = w * (0.035f + 0.035f * intensity)
                    val open = h * (0.05f + 0.06f * intensity) * (0.55f + 0.45f * talk)
                    val path = Path().apply {
                        moveTo(headCx - half, mouthY)
                        quadraticBezierTo(headCx, mouthY + open * 2, headCx + half, mouthY)
                        quadraticBezierTo(headCx, mouthY + open * 0.35f, headCx - half, mouthY)
                        close()
                    }
                    drawPath(path, Color(0xFF7A2E2E).copy(alpha = 0.92f))
                    drawOval(
                        Color(0xFFF4A7B9).copy(alpha = 0.9f),
                        topLeft = Offset(headCx - half * 0.45f, mouthY + open * 0.95f),
                        size = Size(half * 0.9f, open * 0.55f)
                    )
                }
                else -> {
                    val half = w * (0.030f + 0.035f * intensity)
                    val depth = h * (0.03f + 0.06f * intensity) * (0.8f + 0.2f * talk)
                    val path = Path().apply {
                        moveTo(headCx - half, mouthY)
                        quadraticBezierTo(headCx, mouthY + depth * 2, headCx + half, mouthY)
                    }
                    drawPath(
                        path, ink.copy(alpha = 0.85f),
                        style = Stroke(w * 0.011f, cap = StrokeCap.Round)
                    )
                }
            }

            // Whiskers swaying with her head.
            listOf(-1f, 1f).forEach { side ->
                listOf(0f, 1f).forEach { row ->
                    val y0 = headCy + headRy * (0.34f + row * 0.16f)
                    val swayY = h * 0.012f * s(phase + row)
                    val path = Path().apply {
                        moveTo(headCx + side * headRx * 0.62f, y0)
                        quadraticBezierTo(
                            headCx + side * headRx * 1.05f, y0 - h * 0.01f + swayY,
                            headCx + side * headRx * 1.38f, y0 + h * (0.01f + row * 0.03f) + swayY
                        )
                    }
                    drawPath(
                        path, Color.White.copy(alpha = 0.9f),
                        style = Stroke(w * 0.008f, cap = StrokeCap.Round)
                    )
                }
            }

            // Clear WHITE tear when she cries.
            if (sad) {
                val deep = state == CatState.COMFORT_3
                val slide = if (reduceMotion || !deep) {
                    0.35f
                } else {
                    (phase / (2 * Math.PI).toFloat()) % 1f
                }
                val cx = headCx - headRx * 0.52f
                val top = headCy + headRy * (0.18f + 0.30f * slide)
                val tw = w * if (deep) 0.042f else 0.030f
                val th = h * if (deep) 0.15f else 0.11f
                val path = Path().apply {
                    moveTo(cx, top)
                    quadraticBezierTo(cx + tw, top + th * 0.55f, cx + tw * 0.72f, top + th * 0.8f)
                    quadraticBezierTo(cx, top + th, cx - tw * 0.72f, top + th * 0.8f)
                    quadraticBezierTo(cx - tw, top + th * 0.55f, cx, top)
                    close()
                }
                drawPath(path, Color.White.copy(alpha = 0.97f))
                drawPath(
                    path, Color(0xFFBFE0F2),
                    style = Stroke(w * 0.006f, cap = StrokeCap.Round)
                )
                drawCircle(Color(0xFFBFE0F2), w * 0.009f, Offset(cx - tw * 0.3f, top + th * 0.68f))
            }

            // Girl-mode bow on her ear.
            if (girlMode) {
                val bowCx = headCx + headRx * 0.72f
                val bowCy = headCy - headRy * 0.92f
                val bowW = w * 0.070f
                val bowH = h * 0.055f
                listOf(-1f, 1f).forEach { side ->
                    val wing = Path().apply {
                        moveTo(bowCx, bowCy)
                        quadraticBezierTo(bowCx + side * bowW, bowCy - bowH, bowCx + side * bowW, bowCy)
                        quadraticBezierTo(bowCx + side * bowW, bowCy + bowH, bowCx, bowCy)
                        close()
                    }
                    drawPath(wing, Color(0xFFF28BB4))
                }
                drawCircle(Color(0xFFD96C9B), w * 0.018f, Offset(bowCx, bowCy))
            }
        }

        // Sparkles for joy.
        if (happy && intensity > 0.35f) {
            val points = listOf(
                Offset(w * 0.10f, h * 0.16f), Offset(w * 0.90f, h * 0.12f),
                Offset(w * 0.84f, h * 0.38f), Offset(w * 0.14f, h * 0.42f),
                Offset(w * 0.50f, h * 0.04f)
            )
            val count = (2 + intensity * 3).toInt().coerceIn(2, points.size)
            val twinkle = if (reduceMotion) 1f else 0.7f + 0.3f * sin(phase * 2)
            points.take(count).forEach { center ->
                val r = w * 0.030f * twinkle
                drawLine(
                    Color(0xFFD9A441),
                    Offset(center.x - r, center.y), Offset(center.x + r, center.y),
                    strokeWidth = r * 0.45f, cap = StrokeCap.Round
                )
                drawLine(
                    Color(0xFFD9A441),
                    Offset(center.x, center.y - r), Offset(center.x, center.y + r),
                    strokeWidth = r * 0.45f, cap = StrokeCap.Round
                )
            }
        }
    }
}
