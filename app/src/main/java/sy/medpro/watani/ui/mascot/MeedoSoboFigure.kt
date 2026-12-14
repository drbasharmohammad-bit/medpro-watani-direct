@file:Suppress("MagicNumber", "LongParameterList", "MatchingDeclarationName", "LongMethod", "CyclomaticComplexMethod")

package sy.medpro.watani.ui.mascot

import android.view.ViewGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.viewinterop.AndroidView
import app.rive.runtime.kotlin.RiveAnimationView
import app.rive.runtime.kotlin.core.Alignment
import app.rive.runtime.kotlin.core.Fit
import app.rive.runtime.kotlin.core.Loop
import app.rive.runtime.kotlin.core.Rive
import sy.medpro.watani.R
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * «ميدو» the sprout — owner choice 2026-12-13: the licensed "Sobo"
 * character by Patgrivet (CC BY, Rive Marketplace 28761-54484),
 * played by the REAL Rive runtime from her original .riv file
 * (res/raw/meedo_sobo.riv, 2,744,286 bytes, artboard
 * SOBO-Motion-V02). Owner order 2026-12-13: no sprite sheets and
 * no drawn overlays — her own timeline animations (Hello, Yes,
 * Talk, Listen, Idle, Blink, Sparkles, Shine, Bump, MouthOpen…)
 * are mixed live by the runtime at display refresh rate, so she
 * jumps, waves, talks and sleeps exactly as her author rigged
 * her. The file's state machines carry no inputs, so reactions
 * and sensors drive her by choosing which original animations
 * play together; whole-body staging (spin, bounce, tilt from the
 * phone's own motion) stays in the host's sensor pose. Colour
 * choices are hue tints over her natural green (the stored BROWN
 * value means «طبيعي»). Attribution lives only in the credits
 * block, never in student UI. Blow/microphone was cancelled by
 * the owner and never returns.
 */

internal const val MEEDO_ARTBOARD = "SOBO-Motion-V02"

/** Every original timeline on her artboard. */
internal val MEEDO_RIVE_ANIMATIONS = listOf(
    "Idle", "Listen", "Blink", "Hello", "Sparkles", "Yes",
    "MouthOpen", "MouthClosed", "NoBump", "Bump", "Shine", "Talk"
)

internal fun meedoRiveClipName(kind: MeedoClipKind): String = when (kind) {
    MeedoClipKind.HELLO -> "Hello"
    MeedoClipKind.YES -> "Yes"
    MeedoClipKind.TALK -> "Talk"
    MeedoClipKind.LISTEN -> "Listen"
    MeedoClipKind.IDLE -> "Idle"
}

internal fun meedoRiveClipName(state: CatState): String = when (state) {
    CatState.WELCOME, CatState.ENCOURAGE, CatState.GIGGLE -> "Hello"
    CatState.SMILE, CatState.CELEBRATE, CatState.STREAK,
    CatState.CHARGING, CatState.HUGGED, CatState.FLIPPED -> "Yes"
    CatState.WALKING, CatState.NEAR -> "Talk"
    CatState.COMFORT_1, CatState.COMFORT_2, CatState.COMFORT_3,
    CatState.SHAKEN -> "Listen"
    CatState.SLEEPY -> "Idle"
}

/**
 * The original animations mixed for one scene: her main clip,
 * her own Blink for a living face, and the author's own extra
 * timelines for the effect (Sparkles, Shine, Bump, MouthOpen) —
 * never anything drawn over her.
 */
internal fun meedoRiveAnimations(
    state: CatState,
    clipKind: MeedoClipKind?,
    effect: MeedoEffect
): List<String> {
    val main = clipKind?.let { meedoRiveClipName(it) }
        ?: meedoRiveClipName(state)
    val extras = mutableListOf("Blink")
    when (effect) {
        MeedoEffect.SPARKLE, MeedoEffect.HEART,
        MeedoEffect.CLAP_LEAVES, MeedoEffect.LEAF_DANCE ->
            extras += "Sparkles"
        MeedoEffect.BOLT, MeedoEffect.LAMP -> extras += "Shine"
        MeedoEffect.WOBBLE, MeedoEffect.DIZZY,
        MeedoEffect.STAR_EYES, MeedoEffect.SWAY_FALL,
        MeedoEffect.ONE_LEG, MeedoEffect.JUMP,
        MeedoEffect.SPIN -> extras += "Bump"
        MeedoEffect.NOD_BIG -> extras += "MouthOpen"
        else -> Unit
    }
    if (state == CatState.CELEBRATE || state == CatState.GIGGLE) {
        extras += "Sparkles"
    }
    if (state == CatState.CHARGING) extras += "Shine"
    if (state == CatState.SHAKEN) extras += "Bump"
    return (listOf(main) + extras).distinct()
}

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
    walking: Boolean = false,
    clipKind: MeedoClipKind? = null,
    effect: MeedoEffect = MeedoEffect.NONE
) {
    val animations = remember(state, clipKind, effect) {
        meedoRiveAnimations(state, clipKind, effect)
    }
    val filter = remember(color, girlMode) {
        meedoColorFilter(color)
            ?: if (girlMode) {
                ColorFilter.colorMatrix(hueMatrix(28f))
            } else {
                null
            }
    }
    var elapsedMs by remember { mutableLongStateOf(0L) }
    LaunchedEffect(reduceMotion) {
        if (reduceMotion) return@LaunchedEffect
        var start = -1L
        while (true) {
            withFrameMillis { now ->
                if (start < 0L) start = now
                elapsedMs = now - start
            }
        }
    }
    val move = if (reduceMotion) 0f else 1f
    val phase = (elapsedMs % 2800L) / 2800f * (2 * Math.PI).toFloat()
    val actP = ((elapsedMs % 2400L) / 2400f) * move
    val rotation = when (effect) {
        MeedoEffect.SPIN -> ((elapsedMs % 1_800L) / 1_800f * 360f) * move
        MeedoEffect.DIZZY, MeedoEffect.STAR_EYES ->
            9f * sin(phase * 2.2f) * move
        MeedoEffect.ONE_LEG -> 7f * sin(phase * 1.6f) * move
        MeedoEffect.SWAY_FALL -> 34f * actP * actP
        MeedoEffect.BOW -> 14f * abs(sin(phase)) * move
        MeedoEffect.WOBBLE -> 5f * intensity * sin(phase * 3) * move
        else -> slideX * 6f * move + if (state == CatState.SLEEPY) {
            4f * sleepiness
        } else {
            0f
        }
    }
    val bounceY = when {
        effect == MeedoEffect.JUMP ->
            -0.045f * intensity * abs(sin(phase * 2)) * move
        walking || state == CatState.WALKING ->
            -0.020f * abs(sin(phase * 2)) * move
        state == CatState.CELEBRATE ->
            -0.016f * intensity * abs(sin(phase * 2)) * move
        else -> 0f
    }
    val squash = when (effect) {
        MeedoEffect.SIT_DOWN -> 1f - 0.10f * minOf(actP * 3f, 1f)
        MeedoEffect.GET_UP -> 0.90f + 0.10f * minOf(actP * 3f, 1f)
        else -> 1f
    }
    AndroidView(
        modifier = Modifier.graphicsLayer {
            rotationZ = rotation
            translationY = bounceY * size.height
            scaleX = squash
            scaleY = squash
            colorFilter = filter
        },
        factory = { context ->
            Rive.init(context)
            RiveAnimationView(context).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                setRiveResource(
                    resId = R.raw.meedo_sobo,
                    artboardName = MEEDO_ARTBOARD,
                    animationName = animations.first(),
                    autoplay = !reduceMotion,
                    fit = Fit.CONTAIN,
                    alignment = Alignment.CENTER,
                    loop = Loop.LOOP
                )
                tag = animations.joinToString(",")
                if (!reduceMotion) play(animations)
            }
        },
        update = { view ->
            val key = animations.joinToString(",")
            if (view.tag != key) {
                view.tag = key
                view.stop(MEEDO_RIVE_ANIMATIONS)
                if (!reduceMotion) view.play(animations)
            } else if (reduceMotion) {
                view.pause(MEEDO_RIVE_ANIMATIONS)
            }
        }
    )
}
