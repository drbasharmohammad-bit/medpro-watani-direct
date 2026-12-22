package sy.medpro.watani.ui.quiz

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.SuccessGreen
import sy.medpro.watani.ui.theme.systemReduceMotion

/**
 * 1.2.99 (أوامر المالك): ردّ فعل الإجابة —
 *  - خطأ: اهتزاز خفيف دائماً، بلا مفتاح باللوحة الجانبية.
 *    السبب الجذري لعدم عمله قبلاً: الاعتماد على لمس Compose
 *    (HapticFeedbackType.LongPress) وحده، وهو يخضع لإعداد
 *    «اللمس» بالنظام ويصمت عند إطفائه، وبلا إذن VIBRATE.
 *    الآن اهتزاز مباشر عبر Vibrator مع إذن VIBRATE العادي.
 *  - صواب: حركة احتفالية خفيفة (قصاصات ونجوم ذهبية تنفجر
 *    حول الخيار الصحيح) لا تحجب اللمس ولا تؤخّر الانتقال،
 *    وتحترم تقليل الحركة بالنظام.
 *  - وضع «اختبر نفسك» (الحل مخفي): لا اهتزاز ولا احتفال،
 *    حتى لا يتسرّب الحل باللمس أو بالحركة.
 */

internal const val WRONG_ANSWER_VIBRATION_MS = 70L
internal const val CELEBRATION_DURATION_MS = 1400
internal const val CELEBRATION_PARTICLE_COUNT = 28

private const val PARTICLE_SPREAD_X = 0.46f
private const val PARTICLE_SPREAD_Y = 0.85f
private const val PARTICLE_RISE = 0.35f
private const val PARTICLE_GRAVITY = 0.55f
private const val PARTICLE_MIN_RADIUS = 4f
private const val PARTICLE_RADIUS_RANGE = 6f
private const val GOLDEN_RATIO_STEP = 0.6180339f
private const val FULL_CIRCLE_RADIANS = (2.0 * PI).toFloat()
private const val FADE_START = 0.62f
private const val CENTER_FRACTION = 0.5f
private const val REACH_MIN_FRACTION = 0.35f
private const val REACH_RANGE_FRACTION = 0.65f
private const val STAR_EVERY = 3
private const val STAR_RADIUS_SCALE = 2f
private const val STAR_INNER_FRACTION = 0.32f

/** هل نهتز لهذه النقرة؟ نقية لاختبار الوحدة. */
internal fun shouldVibrateWrongAnswer(
    selectedIndex: Int,
    correctIndices: List<Int>,
    alreadyAnswered: Boolean,
    solutionHidden: Boolean
): Boolean =
    !alreadyAnswered && !solutionHidden &&
        correctIndices.isNotEmpty() && selectedIndex !in correctIndices

/** هل نحتفل بهذا الخيار؟ نقية لاختبار الوحدة. */
internal fun shouldCelebrateCorrectAnswer(
    selectedIndex: Int?,
    correctIndices: List<Int>,
    isAnswered: Boolean,
    solutionHidden: Boolean
): Boolean =
    isAnswered && !solutionHidden && selectedIndex != null &&
        selectedIndex in correctIndices

/**
 * اهتزاز خفيف واحد عبر Vibrator مباشرة. إذن VIBRATE عادي
 * بالمانيفست (بلا طلب وقت التشغيل)، ولا يخضع لإعداد لمس
 * النظام. أي فشل (جهاز بلا محرّك اهتزاز) يصمت بهدوء.
 */
internal fun vibrateWrongAnswer(context: Context) {
    runCatching {
        val vibrator = wrongAnswerVibrator(context) ?: return
        if (!vibrator.hasVibrator()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(
                VibrationEffect.createOneShot(
                    WRONG_ANSWER_VIBRATION_MS,
                    VibrationEffect.DEFAULT_AMPLITUDE
                )
            )
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(WRONG_ANSWER_VIBRATION_MS)
        }
    }
}

private fun wrongAnswerVibrator(context: Context): Vibrator? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val manager =
            context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
        manager?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

/** جسيم احتفالي واحد — موضعه النسبي عند تقدّم [progress]. */
internal data class CelebrationParticle(
    val xFraction: Float,
    val yFraction: Float,
    val radius: Float,
    val alpha: Float,
    val star: Boolean,
    val colorIndex: Int
)

/**
 * جسيمات الانفجار عند تقدّم الحركة (0..1): تنطلق من وسط
 * الخيار الصحيح، تنتشر وتصعد ثم تسقط وتخبو. نقية وحتمية
 * (بلا عشوائية) لاختبار الوحدة ولثبات الشكل بين الإطارات.
 */
internal fun celebrationParticles(progress: Float): List<CelebrationParticle> {
    val p = progress.coerceIn(0f, 1f)
    val fade = if (p <= FADE_START) 1f else (1f - p) / (1f - FADE_START)
    return (0 until CELEBRATION_PARTICLE_COUNT).map { index ->
        val seed = (index * GOLDEN_RATIO_STEP) % 1f
        val angle = seed * FULL_CIRCLE_RADIANS
        val reach = PARTICLE_SPREAD_X * (REACH_MIN_FRACTION + seed * REACH_RANGE_FRACTION)
        CelebrationParticle(
            xFraction = CENTER_FRACTION + cos(angle) * reach * p,
            yFraction = CENTER_FRACTION +
                sin(angle) * PARTICLE_SPREAD_Y * reach * p -
                PARTICLE_RISE * p + PARTICLE_GRAVITY * p * p,
            radius = PARTICLE_MIN_RADIUS + seed * PARTICLE_RADIUS_RANGE,
            alpha = fade.coerceIn(0f, 1f),
            star = index % STAR_EVERY == 0,
            colorIndex = index % STAR_EVERY
        )
    }
}

private fun celebrationColor(colorIndex: Int): Color = when (colorIndex) {
    0 -> GoldAccent
    1 -> SuccessGreen
    else -> MaroonPrimary
}

/**
 * انفجار النجوم الذهبية حول الخيار الصحيح: Canvas فقط، فلا
 * يحجب لمساً ولا يؤخّر انتقالاً. يشتغل مرة واحدة لكل سؤال
 * ([celebrationKey]) ويصمت تماماً مع تقليل حركة النظام.
 */
@Composable
internal fun CorrectAnswerCelebration(
    trigger: Boolean,
    celebrationKey: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var celebrated by rememberSaveable(celebrationKey) { mutableStateOf(false) }
    val progress = remember(celebrationKey) { Animatable(0f) }
    var running by remember(celebrationKey) { mutableStateOf(false) }
    LaunchedEffect(trigger) {
        // نقرأ تقليل الحركة لحظة الإجابة لا عند أول تركيب،
        // حتى يعكس إعداد النظام الحالي فعلاً.
        if (trigger && !systemReduceMotion(context) && !celebrated) {
            celebrated = true
            running = true
            progress.snapTo(0f)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = CELEBRATION_DURATION_MS,
                    easing = LinearEasing
                )
            )
            running = false
        }
    }
    if (!running) return
    val particles = celebrationParticles(progress.value)
    Canvas(
        modifier = modifier.semantics {
            contentDescription = "احتفال الإجابة الصحيحة"
        }
    ) {
        particles.forEach { particle ->
            val center = Offset(
                x = particle.xFraction * size.width,
                y = particle.yFraction * size.height
            )
            val color = celebrationColor(particle.colorIndex)
            if (particle.star) {
                drawPath(
                    path = starPath(center, particle.radius * STAR_RADIUS_SCALE),
                    color = color,
                    alpha = particle.alpha
                )
            } else {
                drawCircle(
                    color = color,
                    radius = particle.radius,
                    center = center,
                    alpha = particle.alpha
                )
            }
        }
    }
}

/** نجمة رباعية (لمعة) حول [center] بنصف قطر [radius]. */
private fun starPath(center: Offset, radius: Float): Path {
    val inner = radius * STAR_INNER_FRACTION
    return Path().apply {
        moveTo(center.x, center.y - radius)
        lineTo(center.x + inner, center.y - inner)
        lineTo(center.x + radius, center.y)
        lineTo(center.x + inner, center.y + inner)
        lineTo(center.x, center.y + radius)
        lineTo(center.x - inner, center.y + inner)
        lineTo(center.x - radius, center.y)
        lineTo(center.x - inner, center.y - inner)
        close()
    }
}
