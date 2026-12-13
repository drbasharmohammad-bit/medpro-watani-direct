@file:Suppress("LongMethod", "CyclomaticComplexMethod", "MagicNumber", "LongParameterList")

package sy.medpro.watani.ui.mascot

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import sy.medpro.watani.R
import sy.medpro.watani.ui.theme.systemReduceMotion
import sy.medpro.watani.ui.theme.wataniGirlTheme
import kotlin.math.abs
import kotlin.math.sin

private const val CAT_ASPECT = 316f / 167f
private const val TABLET_MIN_WIDTH_DP = 840
private val CAT_WIDTH_PHONE = 104.dp
private val CAT_WIDTH_TABLET = 132.dp
private val BUBBLE_MAX_PHONE = 230.dp
private val BUBBLE_MAX_TABLET = 310.dp

internal fun catDrawable(color: CatColor): Int = when (color) {
    CatColor.BROWN -> R.drawable.mascot_cat_brown
    CatColor.GRAY -> R.drawable.mascot_cat_gray
    CatColor.MAROON -> R.drawable.mascot_cat_maroon
    CatColor.BLUE -> R.drawable.mascot_cat_blue
}

/** Fur colour sampled from each artwork, for eyelids that must
 * match her face when they blink or droop. */
internal fun catFurColor(color: CatColor): Color = when (color) {
    CatColor.BROWN -> Color(0xFFA96732)
    CatColor.GRAY -> Color(0xFF7A7F89)
    CatColor.MAROON -> Color(0xFF7A2036)
    CatColor.BLUE -> Color(0xFF3375FE)
}

/**
 * Tap on ميدو herself with NO ripple / press indication at all
 * (owner order 2026-12-13): she moves, the screen and background
 * never flash or change behind her.
 */
@Composable
internal fun Modifier.meedoTap(onTap: () -> Unit): Modifier {
    val interaction = remember { MutableInteractionSource() }
    return this.clickable(
        interactionSource = interaction,
        indication = null,
        onClick = onTap
    )
}

/**
 * Root overlay host for «ميدو» — place ONCE in the root Box in
 * MainActivity. ON by default (owner order); the student turns her
 * off in Settings and then nothing is composed at all. Short
 * bottom-start appearance above the bottom bar that hides itself
 * and never covers the question or options — only ميدو and her
 * bubble take touches. Taps count 1-2-3-4, each with its own
 * reaction; × hides her for this app session; reduced motion
 * (system or in-app) keeps the expression but stops the movement.
 * In female-doctors mode she speaks in the feminine and wears a
 * soft pink bow. She grows on tablets (>= 840dp wide).
 */
@Suppress("LongMethod")
@Composable
fun CatMascotHost(suppressed: Boolean = false, bottomPadding: Dp = 92.dp) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { CatMascotPrefs.ensureLoaded(context) }
    val enabled by CatMascotPrefs.enabled.collectAsState()
    val color by CatMascotPrefs.color.collectAsState()
    val reduceOverride by CatMascotPrefs.reduceMotionOverride.collectAsState()
    val reduceMotion = reduceOverride || systemReduceMotion(context)
    val girl = wataniGirlTheme()

    val brain = remember { CatMascotBrain() }
    var presentation by remember { mutableStateOf<CatPresentation?>(null) }
    var lastShown by remember { mutableStateOf<CatPresentation?>(null) }
    var hiddenForSession by remember { mutableStateOf(false) }

    LaunchedEffect(enabled, girl) {
        if (!enabled) {
            presentation = null
            hiddenForSession = false
            return@LaunchedEffect
        }
        CatMascotEvents.pending.collect { queued ->
            if (queued.isEmpty()) return@collect
            CatMascotEvents.drain().forEach { event ->
                val next = brain.onEvent(event, System.currentTimeMillis(), feminine = girl)
                if (next != null && !hiddenForSession) presentation = next
            }
        }
    }
    LaunchedEffect(presentation?.id) {
        val current = presentation
        if (current != null) {
            lastShown = current
            delay(current.durationMs)
            if (presentation?.id == current.id) presentation = null
        }
    }

    // Off means off: compose nothing, no exit animation to wait for.
    if (!enabled) return

    val isTablet = LocalConfiguration.current.screenWidthDp >= TABLET_MIN_WIDTH_DP
    val shown = presentation ?: lastShown
    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = !suppressed && !hiddenForSession && presentation != null,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 12.dp, end = 12.dp, bottom = bottomPadding),
            enter = if (reduceMotion) fadeIn() else fadeIn() + scaleIn(
                initialScale = 0.7f,
                transformOrigin = TransformOrigin(0.15f, 1f)
            ),
            exit = if (reduceMotion) fadeOut() else fadeOut() + scaleOut(
                targetScale = 0.8f,
                transformOrigin = TransformOrigin(0.15f, 1f)
            )
        ) {
            if (shown != null) {
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CatFigure(
                        color = color,
                        state = shown.state,
                        intensity = shown.intensity,
                        girlMode = girl,
                        reduceMotion = reduceMotion,
                        modifier = Modifier
                            .width(if (isTablet) CAT_WIDTH_TABLET else CAT_WIDTH_PHONE)
                            .meedoTap {
                                brain.onEvent(
                                    CatEvent.Tapped, System.currentTimeMillis(), feminine = girl
                                )?.let { presentation = it }
                            }
                            .semantics { contentDescription = catStateDescription(shown.state) }
                    )
                    MeedoSpeechBubble(
                        message = shown.message,
                        maxWidth = if (isTablet) BUBBLE_MAX_TABLET else BUBBLE_MAX_PHONE,
                        onDismiss = {
                            presentation = null
                            hiddenForSession = true
                        }
                    )
                }
            }
        }
    }
}

/** ميدو's speech bubble: her name on top, her sentence below. */
@Composable
fun MeedoSpeechBubble(
    message: String,
    maxWidth: Dp = BUBBLE_MAX_PHONE,
    onDismiss: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(
            topStart = 18.dp, topEnd = 18.dp, bottomEnd = 18.dp, bottomStart = 4.dp
        ),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 6.dp,
        modifier = modifier
            .widthIn(max = maxWidth)
            .padding(bottom = 14.dp)
            .semantics { liveRegion = LiveRegionMode.Polite }
    ) {
        Row(
            verticalAlignment = Alignment.Top,
            modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 10.dp)
        ) {
            Column(modifier = Modifier.weight(1f, fill = false)) {
                Text(
                    text = "ميدو",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
            }
            if (onDismiss != null) {
                Text(
                    text = "×",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .clickable { onDismiss() }
                        .padding(horizontal = 6.dp)
                        .semantics { contentDescription = "إخفاء ميدو لهذه الجلسة" }
                )
            }
        }
    }
}

private fun catStateDescription(state: CatState): String = when (state) {
    CatState.WELCOME, CatState.ENCOURAGE, CatState.STREAK -> "ميدو تشجعك"
    CatState.SMILE, CatState.CELEBRATE -> "ميدو فرحانة بإجابتك"
    CatState.COMFORT_1, CatState.COMFORT_2, CatState.COMFORT_3 -> "ميدو تواسيك وتشجعك على الرجوع"
    CatState.GIGGLE -> "ميدو تضحك"
}

/**
 * ميدو herself: the licensed artwork as a transparent image with a
 * LIVING face drawn over it in Compose Canvas — brows that rise in
 * surprise and slant in sadness, eyelids that blink and droop, a
 * mouth that smiles wider the longer the streak, opens in an «o»
 * of surprise, turns down in comfort, blush, tear and sparkles.
 * No new artwork files and no runtime: the whole face is vector
 * drawing, so the APK grows by code only. [intensity] 0..1 scales
 * smile depth, bounce and sparkles. Reduced motion freezes the
 * movement but keeps the expression. Female-doctors mode adds a
 * soft pink bow on her ear and a stronger blush — no realistic
 * faces, just a gentle touch.
 */
@Composable
fun CatFigure(
    color: CatColor,
    state: CatState,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
    intensity: Float = 0.5f,
    girlMode: Boolean = false
) {
    val phase: Float
    if (reduceMotion) {
        phase = 0.9f
    } else {
        val transition = rememberInfiniteTransition(label = "meedo")
        val animated by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2 * Math.PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = cycleMs(state)),
                repeatMode = RepeatMode.Restart
            ),
            label = "meedoPhase"
        )
        phase = animated
    }
    val hop = abs(sin(phase))
    val bounceDp: Float
    val tiltDeg: Float
    val squash: Float
    if (reduceMotion) {
        bounceDp = 0f
        tiltDeg = 0f
        squash = 0f
    } else {
        // Idle life (owner order 2026-12-13): while she stands she
        // breathes, sways a little and her tail wags — light and
        // continuous, never a constant hop. Only celebration hops.
        when (state) {
            CatState.CELEBRATE, CatState.GIGGLE -> {
                bounceDp = -(4f + 8f * intensity) * hop
                tiltDeg = (2f + 3f * intensity) * sin(phase)
                squash = 0.05f * sin(phase * 2)
            }
            CatState.SMILE -> {
                bounceDp = -2.5f * hop + 1f * sin(phase)
                tiltDeg = 1.6f * sin(phase)
                squash = 0.02f * sin(phase)
            }
            CatState.COMFORT_1, CatState.COMFORT_2, CatState.COMFORT_3 -> {
                bounceDp = 1.2f * sin(phase)
                tiltDeg = 3f + 1.2f * sin(phase)
                squash = -0.015f + 0.012f * sin(phase)
            }
            CatState.STREAK, CatState.WELCOME, CatState.ENCOURAGE -> {
                // Standing idle: breathing + gentle sway only.
                bounceDp = 1.4f * sin(phase)
                tiltDeg = 1.3f * sin(phase)
                squash = 0.018f * sin(phase)
            }
        }
    }

    Box(
        modifier = modifier
            .aspectRatio(CAT_ASPECT)
            .graphicsLayer {
                translationY = bounceDp * density
                rotationZ = tiltDeg
                scaleX = 1f - squash
                scaleY = 1f + squash
                transformOrigin = TransformOrigin(0.5f, 1f)
            }
    ) {
        // Her tail, drawn behind her and wagging while she stands
        // (owner order). No shadow copy behind her, ever.
        MeedoTail(color = color, phase = phase, reduceMotion = reduceMotion)
        Image(
            painter = painterResource(catDrawable(color)),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
        )
        MeedoFace(
            color = color,
            state = state,
            intensity = intensity,
            girlMode = girlMode,
            phase = phase,
            reduceMotion = reduceMotion
        )
    }
}

private fun cycleMs(state: CatState): Int = when (state) {
    CatState.CELEBRATE, CatState.GIGGLE -> 700
    CatState.SMILE -> 1_600
    // Standing idle breathes slowly; comfort slower still.
    CatState.WELCOME, CatState.STREAK, CatState.ENCOURAGE -> 3_200
    CatState.COMFORT_1, CatState.COMFORT_2, CatState.COMFORT_3 -> 2_600
}

/** ميدو's wagging tail: a fur-coloured curve behind her body whose
 * tip swings side to side; still under reduced motion. */
@Composable
private fun MeedoTail(color: CatColor, phase: Float, reduceMotion: Boolean) {
    val fur = catFurColor(color)
    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val wag = if (reduceMotion) 0.25f else sin(phase * 2)
        val base = Offset(w * 0.80f, h * 0.92f)
        val mid = Offset(w * (0.97f + 0.015f * wag), h * 0.78f)
        val tip = Offset(w * (0.93f + 0.045f * wag), h * (0.52f + 0.05f * wag))
        val path = Path().apply {
            moveTo(base.x, base.y)
            quadraticBezierTo(mid.x, mid.y, tip.x, tip.y)
        }
        drawPath(
            path, fur,
            style = Stroke(width = w * 0.075f, cap = StrokeCap.Round)
        )
        drawCircle(color = Color.White.copy(alpha = 0.85f), radius = w * 0.032f, center = tip)
    }
}

/**
 * The animated face, in fractions of the artwork (316×167: eyes at
 * x≈0.365/0.635, y≈0.42; nose at 0.50,0.55). Every feature moves
 * with [phase] unless reduced motion freezes it mid-expression.
 */
@Composable
private fun MeedoFace(
    color: CatColor,
    state: CatState,
    intensity: Float,
    girlMode: Boolean,
    phase: Float,
    reduceMotion: Boolean
) {
    val fur = catFurColor(color)
    val ink = Color(0xFF3A2415)
    val gold = Color(0xFFD9A441)
    val tearEdge = Color(0xFFBFE0F2)
    val blushPink = Color(0xFFF4A7B9)
    val bowPink = Color(0xFFF28BB4)

    val happy = state == CatState.SMILE || state == CatState.CELEBRATE ||
        state == CatState.GIGGLE || state == CatState.WELCOME ||
        state == CatState.STREAK || state == CatState.ENCOURAGE
    val surprised = state == CatState.COMFORT_1
    val sad = state == CatState.COMFORT_2 || state == CatState.COMFORT_3

    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val talk = if (reduceMotion) 0.4f else 0.5f + 0.5f * sin(phase * 3)
        val blink = if (reduceMotion) 0f else blinkAmount(phase)

        // --- Blush: gentle always, stronger when happy / girl mode.
        val blushAlpha = when {
            girlMode && happy -> 0.55f
            happy -> 0.35f + 0.3f * intensity
            girlMode -> 0.35f
            else -> 0.15f
        }
        listOf(0.235f, 0.765f).forEach { cx ->
            drawOval(
                color = blushPink.copy(alpha = blushAlpha),
                topLeft = Offset(w * (cx - 0.055f), h * 0.60f),
                size = Size(w * 0.11f, h * 0.13f)
            )
        }

        // --- Eyes, drawn true over the artwork (owner order
        // 2026-12-13 «عيون مضبوطة»): white, iris, pupil and a
        // highlight, centred on the artwork's eye sockets, pupils
        // drifting a little while she stands. Fur lids then slide
        // over them to blink, squeeze in joy, or droop in sadness.
        val lookX = if (reduceMotion) 0f else 0.012f * sin(phase)
        val lookY = if (reduceMotion) 0f else 0.010f * sin(phase * 2)
        listOf(0.365f, 0.635f).forEach { cx ->
            val eyeW = w * 0.175f
            val eyeH = h * 0.42f
            val top = h * 0.42f - eyeH / 2
            drawOval(
                color = Color.White,
                topLeft = Offset(w * cx - eyeW / 2, top),
                size = Size(eyeW, eyeH)
            )
            val irisW = eyeW * 0.62f
            val irisH = eyeH * 0.78f
            val irisCx = w * (cx + lookX)
            val irisCy = h * (0.43f + lookY)
            drawOval(
                color = Color(0xFF2A1A3E),
                topLeft = Offset(irisCx - irisW / 2, irisCy - irisH / 2),
                size = Size(irisW, irisH)
            )
            drawCircle(
                color = Color.White,
                radius = w * 0.020f,
                center = Offset(irisCx - irisW * 0.18f, irisCy - irisH * 0.22f)
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.75f),
                radius = w * 0.010f,
                center = Offset(irisCx + irisW * 0.20f, irisCy + irisH * 0.18f)
            )
        }
        val lidDrop = when {
            sad -> 0.34f + 0.06f * sin(phase)
            happy && intensity > 0.75f -> 0.20f + 0.08f * abs(sin(phase))
            else -> blink * 0.92f
        }.coerceIn(0f, 0.95f)
        if (lidDrop > 0.02f) {
            listOf(0.365f, 0.635f).forEach { cx ->
                val eyeW = w * 0.185f
                val eyeH = h * 0.44f
                val top = h * 0.42f - eyeH / 2
                drawArc(
                    color = fur,
                    startAngle = 180f,
                    sweepAngle = 180f,
                    useCenter = true,
                    topLeft = Offset(w * cx - eyeW / 2, top - eyeH * (1f - lidDrop) / 2),
                    size = Size(eyeW, eyeH * (0.35f + lidDrop))
                )
            }
        }

        // --- Brows: raised in surprise/joy, slanted inner-up in sadness.
        val browLift = when {
            surprised -> -0.035f
            happy -> -0.02f - 0.02f * intensity
            sad -> 0.015f
            else -> 0f
        }
        val browSlant = when {
            sad -> 0.045f
            surprised -> -0.01f
            else -> 0f
        }
        listOf(0.365f to -1f, 0.635f to 1f).forEach { (cx, side) ->
            val y = h * (0.175f + browLift)
            val half = w * 0.045f
            val innerY = y - h * browSlant
            val outerY = y + h * browSlant * 0.4f
            val path = Path().apply {
                moveTo(w * cx - side * half, innerY)
                quadraticBezierTo(w * cx, y - h * 0.03f, w * cx + side * half, outerY)
            }
            drawPath(
                path, ink.copy(alpha = 0.75f),
                style = Stroke(width = w * 0.012f, cap = StrokeCap.Round)
            )
        }

        // --- Mouth: the heart of the expression.
        val mouthCx = w * 0.5f
        val mouthY = h * 0.635f
        when {
            surprised -> {
                // Small «o» of surprise, pulsing as she speaks.
                val r = w * (0.016f + 0.008f * talk)
                drawOval(
                    color = ink.copy(alpha = 0.85f),
                    topLeft = Offset(mouthCx - r, mouthY - r * 1.25f),
                    size = Size(r * 2, r * 2.5f)
                )
            }
            sad -> {
                // Downturned arc; deeper the longer the wrong streak.
                val depth = h * (0.03f + 0.05f * intensity)
                val half = w * 0.045f
                val path = Path().apply {
                    moveTo(mouthCx - half, mouthY + depth)
                    quadraticBezierTo(mouthCx, mouthY - depth, mouthCx + half, mouthY + depth)
                }
                drawPath(
                    path, ink.copy(alpha = 0.85f),
                    style = Stroke(width = w * 0.013f, cap = StrokeCap.Round)
                )
            }
            else -> {
                // Smile: wider and deeper with intensity; at high
                // excitement it opens into a laughing mouth that
                // moves as she talks.
                val half = w * (0.035f + 0.045f * intensity)
                val depth = h * (0.04f + 0.09f * intensity)
                if (intensity > 0.62f) {
                    val open = depth * (0.55f + 0.45f * talk)
                    val path = Path().apply {
                        moveTo(mouthCx - half, mouthY)
                        quadraticBezierTo(mouthCx, mouthY + open * 2, mouthCx + half, mouthY)
                        quadraticBezierTo(mouthCx, mouthY + open * 0.35f, mouthCx - half, mouthY)
                        close()
                    }
                    drawPath(path, Color(0xFF7A2E2E).copy(alpha = 0.92f))
                    // Tongue hint at the bottom of the laugh.
                    drawOval(
                        color = blushPink.copy(alpha = 0.9f),
                        topLeft = Offset(mouthCx - half * 0.45f, mouthY + open * 0.95f),
                        size = Size(half * 0.9f, open * 0.55f)
                    )
                } else {
                    val path = Path().apply {
                        moveTo(mouthCx - half, mouthY)
                        quadraticBezierTo(mouthCx, mouthY + depth * 2, mouthCx + half, mouthY)
                    }
                    drawPath(
                        path, ink.copy(alpha = 0.85f),
                        style = Stroke(width = w * 0.013f, cap = StrokeCap.Round)
                    )
                }
            }
        }

        // --- Sparkles for joy, more of them as excitement grows.
        if (happy && intensity > 0.35f) {
            val allPoints = listOf(
                Offset(w * 0.08f, h * 0.12f),
                Offset(w * 0.92f, h * 0.08f),
                Offset(w * 0.82f, h * 0.34f),
                Offset(w * 0.16f, h * 0.38f),
                Offset(w * 0.5f, h * 0.05f)
            )
            val count = (2 + intensity * 3).toInt().coerceIn(2, allPoints.size)
            val twinkle = if (reduceMotion) 1f else 0.7f + 0.3f * sin(phase * 2)
            allPoints.take(count).forEach { center ->
                val r = w * 0.035f * twinkle
                drawLine(
                    gold, Offset(center.x - r, center.y), Offset(center.x + r, center.y),
                    strokeWidth = r * 0.45f, cap = StrokeCap.Round
                )
                drawLine(
                    gold, Offset(center.x, center.y - r), Offset(center.x, center.y + r),
                    strokeWidth = r * 0.45f, cap = StrokeCap.Round
                )
            }
        }

        // --- A clear WHITE tear when she cries (owner order
        // 2026-12-13): white fill, pale-blue edge and a highlight
        // so it reads on every fur colour; small at comfort 2,
        // larger and sliding at comfort 3.
        if (state == CatState.COMFORT_2 || state == CatState.COMFORT_3) {
            val deep = state == CatState.COMFORT_3
            val slide = if (reduceMotion || !deep) {
                0.35f
            } else {
                (phase / (2 * Math.PI).toFloat()) % 1f
            }
            val cx = w * 0.295f
            val top = h * (0.52f + 0.14f * slide)
            val tw = w * if (deep) 0.052f else 0.038f
            val th = h * if (deep) 0.24f else 0.17f
            val path = Path().apply {
                moveTo(cx, top)
                quadraticBezierTo(cx + tw, top + th * 0.55f, cx + tw * 0.72f, top + th * 0.8f)
                quadraticBezierTo(cx, top + th, cx - tw * 0.72f, top + th * 0.8f)
                quadraticBezierTo(cx - tw, top + th * 0.55f, cx, top)
                close()
            }
            drawPath(path, Color.White.copy(alpha = 0.97f))
            drawPath(
                path, tearEdge,
                style = Stroke(width = w * 0.008f, cap = StrokeCap.Round)
            )
            drawCircle(
                color = tearEdge,
                radius = w * 0.011f,
                center = Offset(cx - tw * 0.30f, top + th * 0.68f)
            )
        }

        // --- Female-doctors touch: a soft pink bow on her ear.
        if (girlMode) {
            val bowCx = w * 0.715f
            val bowCy = h * 0.085f
            val bowW = w * 0.085f
            val bowH = h * 0.11f
            val leftWing = Path().apply {
                moveTo(bowCx, bowCy)
                quadraticBezierTo(bowCx - bowW, bowCy - bowH, bowCx - bowW, bowCy)
                quadraticBezierTo(bowCx - bowW, bowCy + bowH, bowCx, bowCy)
                close()
            }
            val rightWing = Path().apply {
                moveTo(bowCx, bowCy)
                quadraticBezierTo(bowCx + bowW, bowCy - bowH, bowCx + bowW, bowCy)
                quadraticBezierTo(bowCx + bowW, bowCy + bowH, bowCx, bowCy)
                close()
            }
            drawPath(leftWing, bowPink)
            drawPath(rightWing, bowPink)
            drawCircle(
                color = Color(0xFFD96C9B),
                radius = w * 0.022f,
                center = Offset(bowCx, bowCy)
            )
        }
    }
}

/** A short blink once per cycle: 0 open → 1 closed → 0. */
private fun blinkAmount(phase: Float): Float {
    val t = (phase / (2 * Math.PI).toFloat()) % 1f
    return when {
        t in 0.80f..0.87f -> sin((t - 0.80f) / 0.07f * Math.PI.toFloat())
        else -> 0f
    }
}
