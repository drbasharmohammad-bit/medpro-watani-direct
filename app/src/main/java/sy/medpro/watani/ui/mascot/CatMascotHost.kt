@file:Suppress("LongMethod", "CyclomaticComplexMethod", "MagicNumber", "LongParameterList")

package sy.medpro.watani.ui.mascot

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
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

private const val CAT_ASPECT = 316f / 235f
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
    CatColor.PINK -> R.drawable.mascot_cat_pink
}

/** Fur colour sampled from each artwork, for eyelids that must
 * match her face when they blink or droop. */
internal fun catFurColor(color: CatColor): Color = when (color) {
    CatColor.BROWN -> Color(0xFFA96732)
    CatColor.GRAY -> Color(0xFF7A7F89)
    CatColor.MAROON -> Color(0xFF7A2036)
    CatColor.BLUE -> Color(0xFF3375FE)
    CatColor.PINK -> Color(0xFFF2A7C3)
}

/**
 * Touching ميدو herself with NO ripple / press indication at all
 * (owner order 2026-12-13): she moves, the screen and background
 * never flash or change behind her. Tap = playful reaction,
 * long-press = hug with purr.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun Modifier.meedoTap(
    onTap: () -> Unit,
    onLongPress: (() -> Unit)? = null
): Modifier {
    val interaction = remember { MutableInteractionSource() }
    return this.combinedClickable(
        interactionSource = interaction,
        indication = null,
        onClick = onTap,
        onLongClick = onLongPress,
        onLongClickLabel = if (onLongPress != null) "احتضان ميدو" else null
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
 *
 * Sensors (owner order 2026-12-13): while she is actually visible
 * here she feels the phone — shake («هزيتني حيل»), tilt, flip, dim
 * light, proximity — via [rememberMeedoSensors]; hidden, suppressed,
 * turned off or app-paused means the sensors are unregistered.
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

    LaunchedEffect(enabled, girl, reduceMotion) {
        if (!enabled) {
            presentation = null
            hiddenForSession = false
            return@LaunchedEffect
        }
        CatMascotEvents.pending.collect { queued ->
            if (queued.isEmpty()) return@collect
            CatMascotEvents.drain().forEach { event ->
                val next = brain.onEvent(event, System.currentTimeMillis(), feminine = girl)
                if (next != null && !hiddenForSession) {
                    presentation = next
                    // Error vibration: soft double-pulse, never when
                    // she is hidden or reduced motion is on.
                    if (event == CatEvent.AnsweredWrong && !reduceMotion) {
                        meedoErrorVibration(context)
                    }
                }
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

    // Her senses live only while she is on screen and enabled.
    val sensorPose = rememberMeedoSensors(
        active = enabled && !suppressed && !hiddenForSession && presentation != null,
        feminine = girl
    ) { reaction ->
        if (!hiddenForSession) {
            presentation = reaction.toPresentation()
            if (reaction.kind == MeedoSensorKind.HUG && !reduceMotion) {
                meedoPurrVibration(context)
            }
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
                        pose = sensorPose,
                        modifier = Modifier
                            .width(if (isTablet) CAT_WIDTH_TABLET else CAT_WIDTH_PHONE)
                            .meedoTap(
                                onTap = {
                                    brain.onEvent(
                                        CatEvent.Tapped, System.currentTimeMillis(),
                                        feminine = girl
                                    )?.let { presentation = it }
                                },
                                onLongPress = { MeedoSensorHub.requestHug(girl) }
                            )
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
    CatState.SHAKEN -> "ميدو مهزوزة وتقول هزيتني حيل"
    CatState.SLEEPY -> "ميدو نعسانة من خفوت الضو"
    CatState.FLIPPED -> "ميدو مقلوبة مع قلب الهاتف"
    CatState.NEAR -> "ميدو متفاجئة من القرب منها"
    CatState.HUGGED -> "ميدو محضونة وتخرخر"
    CatState.CHARGING -> "ميدو فرحانة بالشحن"
    CatState.WALKING -> "ميدو تمشي معك"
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
 *
 * [pose] is her sensor body: she tilts and slides downhill with
 * the phone, turns over when it flips, leans in when something is
 * close, and her eyelids droop as the light dims. Reduced motion
 * cancels every transform (no tilt/slide/flip/lean) while the
 * sleepy expression itself — eyelids, not movement — remains.
 */
@Composable
fun CatFigure(
    color: CatColor,
    state: CatState,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
    intensity: Float = 0.5f,
    girlMode: Boolean = false,
    pose: MeedoSensorPose = MeedoSensorPose.NEUTRAL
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
    // Sensor pose, smoothed so she glides instead of jittering.
    val targetRotation = if (reduceMotion) {
        0f
    } else {
        pose.tiltDegrees + if (pose.flipped) 180f else 0f
    }
    val rotation by animateFloatAsState(
        targetValue = targetRotation,
        animationSpec = tween(durationMillis = if (pose.flipped) 450 else 220),
        label = "meedoSensorRotation"
    )
    val slide by animateFloatAsState(
        targetValue = if (reduceMotion) 0f else pose.slideX,
        animationSpec = tween(durationMillis = 220),
        label = "meedoSensorSlide"
    )
    val lean by animateFloatAsState(
        targetValue = if (!reduceMotion && pose.near) 1.07f else 1f,
        animationSpec = tween(durationMillis = 300),
        label = "meedoSensorLean"
    )
    val animatedSleepiness by animateFloatAsState(
        targetValue = pose.sleepiness,
        animationSpec = tween(durationMillis = 900),
        label = "meedoSleepiness"
    )
    val sleepiness = if (reduceMotion) pose.sleepiness else animatedSleepiness
    Box(
        modifier = modifier
            .aspectRatio(CAT_ASPECT)
            .graphicsLayer {
                rotationZ = rotation
                translationX = slide * 14.dp.toPx()
                scaleX = lean
                scaleY = lean
            }
    ) {
        MeedoVectorCat(
            color = color,
            state = state,
            intensity = intensity,
            girlMode = girlMode,
            phase = phase,
            reduceMotion = reduceMotion,
            sleepiness = sleepiness,
            slideX = if (reduceMotion) 0f else pose.slideX,
            walking = !reduceMotion && pose.walking
        )
    }
}

private fun cycleMs(state: CatState): Int = when (state) {
    // Shaken wobbles fast; sleepy breathes slowest of all.
    CatState.SHAKEN -> 480
    CatState.WALKING -> 800
    CatState.CELEBRATE, CatState.GIGGLE, CatState.NEAR, CatState.CHARGING -> 900
    CatState.SMILE, CatState.FLIPPED, CatState.HUGGED -> 1_800
    // Standing idle breathes slowly; comfort slower still.
    CatState.WELCOME, CatState.STREAK, CatState.ENCOURAGE -> 2_800
    CatState.COMFORT_1, CatState.COMFORT_2, CatState.COMFORT_3 -> 2_600
    CatState.SLEEPY -> 3_600
}
