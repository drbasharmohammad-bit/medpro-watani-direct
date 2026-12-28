@file:Suppress("MagicNumber") // particle geometry is the design itself

package sy.medpro.watani.ui.quiz
import sy.medpro.watani.data.tr

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import sy.medpro.watani.ui.theme.systemReduceMotion
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import kotlin.math.cos
import kotlin.math.sin
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.MaroonPrimary

/**
 * 1.2.100 (owner's order): answer feedback lives in the shared
 * question card itself, so every question screen behaves alike.
 *
 * Wrong answer: a light double-pulse vibration, always, with no
 * switch anywhere. The old path used Compose haptic feedback
 * (LongPress) behind a drawer toggle — system touch-haptics being
 * off (or the toggle being off) silently swallowed it, which is
 * why the owner felt nothing. This calls the device vibrator
 * directly (VIBRATE is a normal permission, no runtime prompt).
 *
 * Correct answer: a short maroon/gold confetti-and-sparkle burst
 * over the card. It never intercepts touches (Canvas only, no
 * pointer input), never blocks the next question, and the caller
 * skips it entirely under system reduce-motion.
 */
internal fun vibrateWrongAnswer(context: Context) {
    try {
        val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE)
                as? VibratorManager
            manager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        if (vibrator == null || !vibrator.hasVibrator()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(
                VibrationEffect.createWaveform(
                    longArrayOf(0, WRONG_PULSE_MS, WRONG_GAP_MS, WRONG_PULSE_MS),
                    intArrayOf(0, WRONG_AMPLITUDE, 0, WRONG_AMPLITUDE_SOFT),
                    -1
                )
            )
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(WRONG_PULSE_MS)
        }
    } catch (_: Exception) {
        // A device without a working vibrator must never crash a quiz.
    }
}

private const val WRONG_PULSE_MS = 45L
private const val WRONG_GAP_MS = 70L
private const val WRONG_AMPLITUDE = 170
private const val WRONG_AMPLITUDE_SOFT = 120

private const val CELEBRATION_MS = 1400
private const val PARTICLE_COUNT = 64
private const val GOLDEN_ANGLE = 2.399963f
private const val FADE_START = 0.62f

private class CelebrationParticle(
    val angle: Float,
    val speed: Float,
    val size: Float,
    val color: Color,
    val shape: Int,
    val spin: Float
)

private fun celebrationParticles(): List<CelebrationParticle> {
    val colors = listOf(
        GoldAccent,
        MaroonPrimary,
        Color(0xFFD8B26A),
        Color(0xFF7A2233),
        Color(0xFF2E7D5B)
    )
    return List(PARTICLE_COUNT) { index ->
        // Deterministic pseudo-spread (golden angle): the same
        // burst every time, no allocation or randomness per frame.
        val t = (index * 37 % PARTICLE_COUNT).toFloat() / PARTICLE_COUNT
        CelebrationParticle(
            angle = index * GOLDEN_ANGLE,
            speed = 0.35f + 0.65f * t,
            size = 7f + 9f * ((index * 13 % 10) / 10f),
            color = colors[index % colors.size],
            shape = index % 3,
            spin = (index % 7 - 3) * 90f
        )
    }
}

/**
 * The correct-answer burst. [trigger] increments per correct tap;
 * 0 renders nothing. Pure Canvas overlay: touches pass through.
 */
@Composable
internal fun CorrectAnswerCelebration(trigger: Int, modifier: Modifier = Modifier) {
    if (trigger <= 0) return
    val progress = remember { Animatable(0f) }
    LaunchedEffect(trigger) {
        progress.snapTo(0f)
        progress.animateTo(1f, tween(CELEBRATION_MS, easing = FastOutSlowInEasing))
    }
    val particles = remember { celebrationParticles() }
    val p = progress.value.coerceIn(0f, 1f)
    Canvas(
        modifier = modifier.semantics {
            contentDescription = tr("احتفال الإجابة الصحيحة")
        }
    ) {
        val center = Offset(size.width / 2f, size.height * 0.38f)
        val alpha = if (p < FADE_START) 1f else (1f - (p - FADE_START) / (1f - FADE_START)).coerceIn(0f, 1f)
        // Expanding gold glow ring.
        val ringRadius = size.minDimension * (0.08f + 0.34f * p)
        drawCircle(
            color = GoldAccent.copy(alpha = 0.35f * alpha),
            radius = ringRadius,
            center = center,
            style = Stroke(width = 3f + 5f * (1f - p))
        )
        drawCelebrationParticles(particles, center, size.minDimension, p, alpha)
    }
}

private fun DrawScope.drawCelebrationParticles(
    particles: List<CelebrationParticle>,
    center: Offset,
    minDimension: Float,
    p: Float,
    alpha: Float
) {
    val reach = minDimension * 0.78f
    particles.forEach { particle ->
        val distance = reach * particle.speed * p
        val gravity = minDimension * 0.22f * p * p
        val pos = Offset(
            center.x + cos(particle.angle) * distance,
            center.y + sin(particle.angle) * distance * 0.72f + gravity
        )
        val s = particle.size * (1f - 0.35f * p)
        val color = particle.color.copy(alpha = alpha)
        when (particle.shape) {
            0 -> drawCircle(color = color, radius = s * 0.55f, center = pos)
            1 -> rotate(degrees = particle.spin * p, pivot = pos) {
                drawRect(
                    color = color,
                    topLeft = Offset(pos.x - s, pos.y - s * 0.38f),
                    size = Size(s * 2f, s * 0.76f)
                )
            }
            else -> {
                val star = Path().apply {
                    moveTo(pos.x, pos.y - s)
                    lineTo(pos.x + s * 0.3f, pos.y - s * 0.3f)
                    lineTo(pos.x + s, pos.y)
                    lineTo(pos.x + s * 0.3f, pos.y + s * 0.3f)
                    lineTo(pos.x, pos.y + s)
                    lineTo(pos.x - s * 0.3f, pos.y + s * 0.3f)
                    lineTo(pos.x - s, pos.y)
                    lineTo(pos.x - s * 0.3f, pos.y - s * 0.3f)
                    close()
                }
                drawPath(star, color)
            }
        }
    }
}


internal data class AnswerFeedbackArgs(
    val questionId: String?,
    val questionNumber: Int,
    val isAnswered: Boolean,
    val solutionHidden: Boolean,
    val correctIndices: List<Int>,
    val onOptionSelected: (Int) -> Unit
)

/**
 * 1.2.100 answer feedback: wrong vibrates lightly (always, no
 * switch), correct bursts maroon/gold confetti. «اختبر نفسك» and
 * exam sittings reveal nothing, so neither fires while the
 * solution is hidden. Returns (celebration trigger, tap handler).
 */
@Composable
internal fun rememberAnswerFeedback(
    args: AnswerFeedbackArgs
): Pair<Int, (Int) -> Unit> {
    val context = LocalContext.current
    var celebrationTrigger by remember(args.questionId, args.questionNumber) {
        androidx.compose.runtime.mutableIntStateOf(0)
    }
    val reduceMotion = remember { systemReduceMotion(context) }
    val handler: (Int) -> Unit = { optionIndex ->
        if (!args.isAnswered && !args.solutionHidden && args.correctIndices.isNotEmpty()) {
            if (optionIndex in args.correctIndices) {
                if (!reduceMotion) celebrationTrigger++
            } else {
                vibrateWrongAnswer(context)
            }
        }
        args.onOptionSelected(optionIndex)
    }
    return celebrationTrigger to handler
}

