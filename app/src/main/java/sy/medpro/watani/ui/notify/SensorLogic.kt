package sy.medpro.watani.ui.notify

import android.content.Context
import android.content.SharedPreferences
import android.hardware.Sensor
import android.hardware.SensorManager
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlin.math.abs
import kotlin.math.asin

import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.sqrt
import kotlinx.coroutines.delay
import sy.medpro.watani.ui.theme.brandInk

// نظام الحساسات (أمر المالك 2026-12-14) — بلا مايك وبلا كاميرا
// نهائياً، بلا أي إذن، حساسات فقط عند التفعيل وشاشات الدراسة
// والتطبيق بالمقدمة، وتُلغى فوراً غير ذلك (بلا بطارية):
//  1) حماية العين: قرب زائد مستمر (TYPE_PROXIMITY) أو استراحة
//     20-20-20 تسكّر الشاشة كاملة بتنبيه ينظر بعيداً — حتى
//     يبعد الهاتف أو تنتهي الاستراحة القصيرة — مع زر تجاوز
//     واضح حتى لا يُحبس الطالب أبداً.
//  2) وضعية الرقبة: ميلان شديد مستمر للهاتف (حساس الحركة)
//     إشعار صغير فوق الشاشة فقط «عدّل جلستك» مع زر X يغلقه
//     ويهدّئ طويلاً، تهدئة طويلة بين التنبيهات وسقف يومي،
//     وبلا تسكير شاشة أبداً.
//  3) هزّ الهاتف أثناء سؤال يفتح تأكيد إبلاغ عن السؤال
//     (تأكيد قبل أي إرسال، عتبة هزّ واضحة).
//  النظام كله مفتاح واحد بالإعدادات؛ الاهتزاز الخفيف عند
//  الخطأ مفتاحه مستقل (انظر SensorSystemPrefs). كل التنبيهات
//  بلا صوت، بلا تكرار متقارب، ولا مقاطعة أثناء الإجابة:
//  أثناء سؤال مفتوح تُؤجَّل التنبيهات حتى يُجاب عنه.

internal const val SENSOR_PREFS_NAME = "watani_settings"
internal const val SENSOR_SYSTEM_ENABLED_KEY = "sensor_system_enabled"
internal const val WRONG_ANSWER_HAPTIC_KEY = "wrong_answer_haptic_enabled"
private const val POSTURE_DAY_KEY = "posture_alert_epoch_day"
private const val POSTURE_COUNT_KEY = "posture_alert_day_count"

/** أقرب من هذا (سم) قربٌ مفرط من الوجه. */
internal const val PROXIMITY_NEAR_THRESHOLD_CM = 5f

/** القرب يستمر هذه المدة متواصلاً قبل تسكير الشاشة. */
internal const val PROXIMITY_SUSTAIN_MILLIS = 5_000L

/** بعد تنبيه العين: صمت طويل مهما بقي الهاتف قريباً. */
internal const val PROXIMITY_COOLDOWN_MILLIS = 15L * 60L * 1000L

/** أقصى مدة لتسكير شاشة القرب إن لم يبعد الهاتف. */
internal const val PROXIMITY_OVERLAY_MAX_MILLIS = 20_000L

/** ميلان الشاشة عن العمودي فوق هذا = انحناء شديد محتمل. */
internal const val POSTURE_TILT_THRESHOLD_DEGREES = 65f

/** الميلان الشديد يستمر هذه المدة متواصلاً قبل التنبيه. */
internal const val POSTURE_SUSTAIN_MILLIS = 25_000L

/** تهدئة بين تنبيهات الوضعية. */
internal const val POSTURE_COOLDOWN_MILLIS = 30L * 60L * 1000L

/** إغلاق التنبيه بزر X: تهدئة أطول بكثير. */
internal const val POSTURE_DISMISS_COOLDOWN_MILLIS = 2L * 60L * 60L * 1000L

/** سقف تنبيهات الوضعية في اليوم الواحد. */
internal const val POSTURE_DAILY_CAP = 4

internal const val POSTURE_BANNER_MILLIS = 8_000L
internal const val PENDING_ALERT_EXPIRY_MILLIS = 90_000L

/** عتبة الهزّ: تسارع كلي فوق هذا (م/ث²) يُعدّ ذروة هزّة. */
internal const val SHAKE_PEAK_THRESHOLD = 27f

/** ذروات مطلوبة ضمن النافذة حتى يُعدّ هزّاً مقصوداً. */
internal const val SHAKE_PEAKS_REQUIRED = 3
internal const val SHAKE_WINDOW_MILLIS = 1_200L
internal const val SHAKE_MIN_PEAK_GAP_MILLIS = 120L
internal const val SHAKE_REFRACTORY_MILLIS = 3_000L

/**
 * مفاتيح النظام: مفتاح واحد للنظام كله (عين + وضعية + هزّ
 * للإبلاغ + استراحة 20-20-20)، ومفتاح مستقل وحده للاهتزاز
 * الخفيف عند الخطأ. الاثنان مفعّلان افتراضياً وقابلان
 * للإيقاف من الدرج، والإيقاف محفوظ.
 */
internal object SensorSystemPrefs {
    fun isEnabled(context: Context): Boolean =
        prefs(context).getBoolean(SENSOR_SYSTEM_ENABLED_KEY, true)

    fun setEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(SENSOR_SYSTEM_ENABLED_KEY, enabled).apply()
    }

    fun isWrongAnswerHapticEnabled(context: Context): Boolean =
        prefs(context).getBoolean(WRONG_ANSWER_HAPTIC_KEY, true)

    fun setWrongAnswerHapticEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(WRONG_ANSWER_HAPTIC_KEY, enabled).apply()
    }

    /** بلا حسّاس قرب لا وعود كاذبة عن تنبيه القرب وحده. */
    fun hasProximitySensor(context: Context): Boolean {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        return manager?.getDefaultSensor(Sensor.TYPE_PROXIMITY) != null
    }

    fun postureDayCount(context: Context): Pair<Long, Int> =
        prefs(context).getLong(POSTURE_DAY_KEY, -1L) to
            prefs(context).getInt(POSTURE_COUNT_KEY, 0)

    fun savePostureDayCount(context: Context, epochDay: Long, count: Int) {
        prefs(context).edit()
            .putLong(POSTURE_DAY_KEY, epochDay)
            .putInt(POSTURE_COUNT_KEY, count)
            .apply()
    }

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(SENSOR_PREFS_NAME, Context.MODE_PRIVATE)
}

/**
 * منطق قرب العين — نقي لاختبار الوحدة. «قريب» = مسافة أصغر
 * من العتبة وأصغر من أقصى مدى الحساس: يغطي الحساس المستمر
 * والثنائي (قريب=0، بعيد=أقصى مدى) معاً. أي عيّنة بعيدة
 * تصفّر عدّاد الاستمرار فلا تنبيه على يد عابرة.
 */
internal class ProximityGuardLogic(
    private val thresholdCm: Float = PROXIMITY_NEAR_THRESHOLD_CM,
    private val sustainMillis: Long = PROXIMITY_SUSTAIN_MILLIS,
    private val cooldownMillis: Long = PROXIMITY_COOLDOWN_MILLIS
) {
    private var nearSinceMillis: Long? = null
    private var cooldownUntilMillis: Long = Long.MIN_VALUE

    fun isNear(distanceCm: Float, maxRangeCm: Float): Boolean =
        distanceCm >= 0f && distanceCm < thresholdCm && distanceCm < maxRangeCm

    /** true مرة واحدة فقط عندما يحين تسكير الشاشة. */
    fun onSample(distanceCm: Float, maxRangeCm: Float, nowMillis: Long): Boolean {
        var warn = false
        if (!isNear(distanceCm, maxRangeCm) || nowMillis < cooldownUntilMillis) {
            nearSinceMillis = null
        } else {
            val since = nearSinceMillis ?: nowMillis.also { nearSinceMillis = it }
            if (nowMillis - since >= sustainMillis) {
                nearSinceMillis = null
                warn = true
            }
        }
        return warn
    }

    /** انتهى التنبيه (أبعد الهاتف/انتهت الاستراحة/تجاوز). */
    fun beginCooldown(nowMillis: Long) {
        nearSinceMillis = null
        cooldownUntilMillis = nowMillis + cooldownMillis
    }

    fun reset() {
        nearSinceMillis = null
    }
}

/**
 * منطق وضعية الرقبة — نقي لاختبار الوحدة: ميلان شديد مستمر،
 * تهدئة طويلة، إغلاق بـX يهدّئ أطول، وسقف يومي لا يُتجاوز
 * مهما استمر الميلان. العدّاد اليومي يُبذَر من الإعدادات
 * ويُحفظ بعد كل تنبيه حتى يصمد أمام إعادة تشغيل التطبيق.
 */
internal class PostureGuardConfig(
    val tiltThresholdDegrees: Float = POSTURE_TILT_THRESHOLD_DEGREES,
    val sustainMillis: Long = POSTURE_SUSTAIN_MILLIS,
    val cooldownMillis: Long = POSTURE_COOLDOWN_MILLIS,
    val dismissCooldownMillis: Long = POSTURE_DISMISS_COOLDOWN_MILLIS,
    val dailyCap: Int = POSTURE_DAILY_CAP
)

internal class PostureGuardLogic(
    initialEpochDay: Long = -1L,
    initialDayCount: Int = 0,
    private val config: PostureGuardConfig = PostureGuardConfig()
) {
    var epochDay: Long = initialEpochDay
        private set
    var dayCount: Int = initialDayCount
        private set
    private var badSinceMillis: Long? = null
    private var cooldownUntilMillis: Long = Long.MIN_VALUE

    fun onSample(tiltDegrees: Float, nowMillis: Long, todayEpochDay: Long): Boolean {
        if (todayEpochDay != epochDay) {
            epochDay = todayEpochDay
            dayCount = 0
        }
        var warn = false
        val blocked = tiltDegrees <= config.tiltThresholdDegrees ||
            nowMillis < cooldownUntilMillis || dayCount >= config.dailyCap
        if (blocked) {
            badSinceMillis = null
        } else {
            val since = badSinceMillis ?: nowMillis.also { badSinceMillis = it }
            if (nowMillis - since >= config.sustainMillis) {
                badSinceMillis = null
                dayCount++
                cooldownUntilMillis = nowMillis + config.cooldownMillis
                warn = true
            }
        }
        return warn
    }

    /** زر X: إغلاق فوري وتهدئة طويلة، بلا تكرار قريب. */
    fun onDismissed(nowMillis: Long) {
        badSinceMillis = null
        cooldownUntilMillis = maxOf(cooldownUntilMillis, nowMillis + config.dismissCooldownMillis)
    }

    fun reset() {
        badSinceMillis = null
    }
}

/**
 * منطق الهزّ — نقي لاختبار الوحدة: عتبة واضحة وذروات
 * متعددة ضمن نافذة قصيرة، فلا يفتح الإبلاغ من حركة عابرة
 * أو وضع الهاتف على الطاولة، وفترة صمت بعد كل هزّة ناجحة.
 */
internal class ShakeLogic(
    private val peakThreshold: Float = SHAKE_PEAK_THRESHOLD,
    private val peaksRequired: Int = SHAKE_PEAKS_REQUIRED,
    private val windowMillis: Long = SHAKE_WINDOW_MILLIS,
    private val minPeakGapMillis: Long = SHAKE_MIN_PEAK_GAP_MILLIS,
    private val refractoryMillis: Long = SHAKE_REFRACTORY_MILLIS
) {
    private val peakTimes = ArrayDeque<Long>()
    private var refractoryUntilMillis: Long = Long.MIN_VALUE

    fun onSample(accelerationMagnitude: Float, nowMillis: Long): Boolean {
        var triggered = false
        val lastPeak = peakTimes.lastOrNull()
        val isPeak = nowMillis >= refractoryUntilMillis &&
            accelerationMagnitude >= peakThreshold &&
            (lastPeak == null || nowMillis - lastPeak >= minPeakGapMillis)
        if (isPeak) {
            peakTimes.addLast(nowMillis)
            while (peakTimes.isNotEmpty() && nowMillis - peakTimes.first() > windowMillis) {
                peakTimes.removeFirst()
            }
            if (peakTimes.size >= peaksRequired) {
                peakTimes.clear()
                refractoryUntilMillis = nowMillis + refractoryMillis
                triggered = true
            }
        }
        return triggered
    }

    fun reset() {
        peakTimes.clear()
    }
}

/**
 * ميلان الشاشة عن العمودي بالدرجات من متجه الجاذبية:
 * هاتف عمودي = 0، مسطّح وجهه للأعلى = 90 (انحناء شديد
 * محتمل). مقدار غير معقول (حركة عنيفة) يعيد null فلا
 * يُحسب وضعية.
 */
internal fun screenTiltFromVerticalDegrees(gravityZ: Float, magnitude: Float): Float? {
    if (magnitude < MIN_GRAVITY_MAGNITUDE || magnitude > MAX_GRAVITY_MAGNITUDE) return null
    val ratio = (abs(gravityZ) / magnitude).coerceIn(0f, 1f)
    return Math.toDegrees(asin(ratio.toDouble())).toFloat()
}

private const val MIN_GRAVITY_MAGNITUDE = 7f
private const val MAX_GRAVITY_MAGNITUDE = 13f

/**
 * إشارات شاشة الأسئلة لنظام الحساسات: هل سؤال مفتوح الآن
 * (تأجيل التنبيهات حتى الإجابة)، متى أُجيب آخر مرة، وطلبات
 * الهزّ للإبلاغ التي تلتقطها شاشة الأسئلة نفسها.
 */
internal object SensorQuizSignal {
    var quizVisible by mutableStateOf(false)
    var lastAnswerAtMillis by mutableLongStateOf(0L)
    var shakeReportRequests by mutableIntStateOf(0)

    fun noteAnswer() {
        lastAnswerAtMillis = SystemClock.elapsedRealtime()
    }

    fun requestShakeReport() {
        shakeReportRequests++
    }
}

/**
 * هل الشاشة الظاهرة شاشة دراسة؟ تفاصيل (أسئلة/حالات/دروس)
 * أو تبويب دراسة أو شاشة من مجموعة «الدراسة» بالدرج —
 * والدرج مغلق. الرئيسية والصدارة والحساب: لا تسجيل.
 */
internal fun isSensorStudyActive(
    drawerOpen: Boolean,
    isDetailScreen: Boolean,
    isStudyTab: Boolean,
    drawerScreen: String?,
    studyDrawerTitles: List<String>
): Boolean = !drawerOpen && (
    isDetailScreen ||
        (drawerScreen == null && isStudyTab) ||
        drawerScreen in studyDrawerTitles
    )

/** هل التطبيق في المقدمة؟ يوقف التسجيل عند الخلفية. */
@Composable
internal fun rememberResumed(): Boolean {
    val lifecycleOwner = LocalLifecycleOwner.current
    var resumed by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            resumed = event == Lifecycle.Event.ON_RESUME ||
                (resumed && event != Lifecycle.Event.ON_PAUSE)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    return resumed
}
