@file:Suppress("LongMethod", "CyclomaticComplexMethod", "MagicNumber")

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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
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
import kotlin.math.abs
import kotlin.math.sin

private const val CAT_ASPECT = 316f / 167f
private const val TABLET_MIN_WIDTH_DP = 840
private val CAT_WIDTH_PHONE = 104.dp
private val CAT_WIDTH_TABLET = 132.dp
private val BUBBLE_MAX_PHONE = 220.dp
private val BUBBLE_MAX_TABLET = 300.dp

internal fun catDrawable(color: CatColor): Int = when (color) {
    CatColor.BROWN -> R.drawable.mascot_cat_brown
    CatColor.GRAY -> R.drawable.mascot_cat_gray
    CatColor.MAROON -> R.drawable.mascot_cat_maroon
    CatColor.BLUE -> R.drawable.mascot_cat_blue
}

/**
 * Root overlay host — place ONCE in the root Box in MainActivity,
 * after the chrome/content host and before the eye-protection
 * host. Pass [suppressed] while the drawer is open.
 *
 * Guarantees: OFF by default and nothing is composed while off
 * (toggling off in Settings hides it immediately); short
 * bottom-start appearance above the bottom bar that hides itself
 * and never covers the question or options — only the cat and its
 * bubble take touches, the rest of the screen stays fully usable;
 * tap the cat for a giggle, tap x to hide for this app session;
 * reduced motion (system setting or the in-app switch) means a
 * static cat with fade only. Colours come from MaterialTheme, so
 * light / dark / female-doctors themes all apply; the cat grows
 * on tablets (>= 840dp wide).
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

    val brain = remember { CatMascotBrain() }
    var presentation by remember { mutableStateOf<CatPresentation?>(null) }
    var lastShown by remember { mutableStateOf<CatPresentation?>(null) }
    var hiddenForSession by remember { mutableStateOf(false) }

    LaunchedEffect(enabled) {
        if (!enabled) {
            presentation = null
            hiddenForSession = false
            return@LaunchedEffect
        }
        CatMascotEvents.events.collect { event ->
            val next = brain.onEvent(event, System.currentTimeMillis())
            if (next != null && !hiddenForSession) presentation = next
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
                        reduceMotion = reduceMotion,
                        modifier = Modifier
                            .width(if (isTablet) CAT_WIDTH_TABLET else CAT_WIDTH_PHONE)
                            .clickable {
                                brain.onEvent(CatEvent.Tapped, System.currentTimeMillis())
                                    ?.let { presentation = it }
                            }
                            .semantics { contentDescription = catStateDescription(shown.state) }
                    )
                    Surface(
                        shape = RoundedCornerShape(
                            topStart = 18.dp, topEnd = 18.dp, bottomEnd = 18.dp, bottomStart = 4.dp
                        ),
                        color = MaterialTheme.colorScheme.surface,
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .widthIn(max = if (isTablet) BUBBLE_MAX_TABLET else BUBBLE_MAX_PHONE)
                            .padding(bottom = 14.dp)
                            .semantics { liveRegion = LiveRegionMode.Polite }
                    ) {
                        Row(
                            verticalAlignment = Alignment.Top,
                            modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp)
                        ) {
                            Text(
                                text = shown.message,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Text(
                                text = "×",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .clickable {
                                        presentation = null
                                        hiddenForSession = true
                                    }
                                    .padding(horizontal = 6.dp)
                                    .semantics { contentDescription = "إخفاء القطة المشجعة لهذه الجلسة" }
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun catStateDescription(state: CatState): String = when (state) {
    CatState.WELCOME, CatState.ENCOURAGE -> "القطة المشجعة تشجعك"
    CatState.SMILE, CatState.CELEBRATE -> "القطة المشجعة فرحانة بإجابتك"
    CatState.COMFORT_1, CatState.COMFORT_2, CatState.COMFORT_3 -> "القطة المشجعة تواسيك وتشجعك على الرجوع"
    CatState.GIGGLE -> "القطة المشجعة تضحك"
}

/**
 * The cat itself: the licensed artwork as a transparent image,
 * animated in Compose (bounce / squash / tilt per state) — the
 * original file is a single jump scene on a pink background, so
 * this keeps the exact cat without a heavy runtime or a coloured
 * rectangle over the question. A faint dark copy behind it keeps
 * the white whiskers readable on light themes.
 */
@Composable
fun CatFigure(color: CatColor, state: CatState, reduceMotion: Boolean, modifier: Modifier = Modifier) {
    val bounceDp: Float
    val tiltDeg: Float
    val squash: Float
    if (reduceMotion) {
        bounceDp = 0f
        tiltDeg = 0f
        squash = 0f
    } else {
        val transition = rememberInfiniteTransition(label = "cat")
        val phase by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2 * Math.PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = cycleMs(state)),
                repeatMode = RepeatMode.Restart
            ),
            label = "catPhase"
        )
        val hop = abs(sin(phase))
        when (state) {
            CatState.CELEBRATE, CatState.GIGGLE -> {
                bounceDp = -14f * hop
                tiltDeg = 5f * sin(phase)
                squash = 0.06f * sin(phase * 2)
            }
            CatState.SMILE, CatState.WELCOME -> {
                bounceDp = -9f * hop
                tiltDeg = 3f * sin(phase)
                squash = 0.04f * sin(phase * 2)
            }
            CatState.COMFORT_1, CatState.COMFORT_2, CatState.COMFORT_3 -> {
                bounceDp = 2f * sin(phase)
                tiltDeg = 4f + 2f * sin(phase)
                squash = -0.03f
            }
            CatState.ENCOURAGE -> {
                bounceDp = -6f * hop
                tiltDeg = 2.5f * sin(phase)
                squash = 0.03f * sin(phase * 2)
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
        Image(
            painter = painterResource(catDrawable(color)),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            colorFilter = ColorFilter.tint(Color.Black.copy(alpha = 0.16f)),
            modifier = Modifier.fillMaxSize().offset(x = 1.dp, y = 2.dp)
        )
        Image(
            painter = painterResource(catDrawable(color)),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
        )
        CatStateOverlay(state = state, reduceMotion = reduceMotion)
    }
}

private fun cycleMs(state: CatState): Int = when (state) {
    CatState.CELEBRATE, CatState.GIGGLE -> 620
    CatState.SMILE, CatState.WELCOME -> 760
    CatState.ENCOURAGE -> 900
    CatState.COMFORT_1, CatState.COMFORT_2, CatState.COMFORT_3 -> 1_600
}

/** Small drawn accents: sparkles for joy, one tear for comfort. */
@Composable
private fun CatStateOverlay(state: CatState, reduceMotion: Boolean) {
    val gold = Color(0xFFD9A441)
    val tearBlue = Color(0xFF5B8DEF)
    Canvas(modifier = Modifier.fillMaxSize()) {
        when (state) {
            CatState.SMILE, CatState.CELEBRATE, CatState.GIGGLE -> {
                val points = listOf(
                    Offset(size.width * 0.08f, size.height * 0.12f),
                    Offset(size.width * 0.92f, size.height * 0.08f),
                    Offset(size.width * 0.82f, size.height * 0.34f)
                )
                points.forEach { center ->
                    val r = size.width * 0.035f
                    drawLine(gold, Offset(center.x - r, center.y), Offset(center.x + r, center.y), strokeWidth = r * 0.45f)
                    drawLine(gold, Offset(center.x, center.y - r), Offset(center.x, center.y + r), strokeWidth = r * 0.45f)
                }
            }
            CatState.COMFORT_2, CatState.COMFORT_3 -> {
                val cx = size.width * 0.30f
                val top = size.height * (if (reduceMotion) 0.52f else 0.56f)
                val w = size.width * 0.045f
                val h = size.height * 0.20f
                val path = Path().apply {
                    moveTo(cx, top)
                    quadraticBezierTo(cx + w, top + h * 0.55f, cx + w * 0.72f, top + h * 0.8f)
                    quadraticBezierTo(cx, top + h, cx - w * 0.72f, top + h * 0.8f)
                    quadraticBezierTo(cx - w, top + h * 0.55f, cx, top)
                    close()
                }
                drawPath(path, tearBlue.copy(alpha = 0.85f))
            }
            else -> Unit
        }
    }
}
