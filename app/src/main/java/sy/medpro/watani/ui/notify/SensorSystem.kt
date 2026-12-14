package sy.medpro.watani.ui.notify

import android.content.Context
import android.content.SharedPreferences
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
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

private const val SENSOR_PREFS_NAME = "watani_settings"
private const val SENSOR_SYSTEM_ENABLED_KEY = "sensor_system_enabled"
private const val WRONG_ANSWER_HAPTIC_KEY = "wrong_answer_haptic_enabled"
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

private const val POSTURE_BANNER_MILLIS = 8_000L
private const val PENDING_ALERT_EXPIRY_MILLIS = 90_000L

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
        if (!isNear(distanceCm, maxRangeCm) || nowMillis < cooldownUntilMillis) {
            nearSinceMillis = null
            return false
        }
        val since = nearSinceMillis ?: nowMillis.also { nearSinceMillis = it }
        if (nowMillis - since < sustainMillis) return false
        nearSinceMillis = null
        return true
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
internal class PostureGuardLogic(
    initialEpochDay: Long = -1L,
    initialDayCount: Int = 0,
    private val tiltThresholdDegrees: Float = POSTURE_TILT_THRESHOLD_DEGREES,
    private val sustainMillis: Long = POSTURE_SUSTAIN_MILLIS,
    private val cooldownMillis: Long = POSTURE_COOLDOWN_MILLIS,
    private val dismissCooldownMillis: Long = POSTURE_DISMISS_COOLDOWN_MILLIS,
    private val dailyCap: Int = POSTURE_DAILY_CAP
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
        val blocked = tiltDegrees <= tiltThresholdDegrees ||
            nowMillis < cooldownUntilMillis || dayCount >= dailyCap
        if (blocked) {
            badSinceMillis = null
            return false
        }
        val since = badSinceMillis ?: nowMillis.also { badSinceMillis = it }
        if (nowMillis - since < sustainMillis) return false
        badSinceMillis = null
        dayCount++
        cooldownUntilMillis = nowMillis + cooldownMillis
        return true
    }

    /** زر X: إغلاق فوري وتهدئة طويلة، بلا تكرار قريب. */
    fun onDismissed(nowMillis: Long) {
        badSinceMillis = null
        cooldownUntilMillis = maxOf(cooldownUntilMillis, nowMillis + dismissCooldownMillis)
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
        if (nowMillis < refractoryUntilMillis) return false
        if (accelerationMagnitude < peakThreshold) return false
        val lastPeak = peakTimes.lastOrNull()
        if (lastPeak != null && nowMillis - lastPeak < minPeakGapMillis) return false
        peakTimes.addLast(nowMillis)
        while (peakTimes.isNotEmpty() && nowMillis - peakTimes.first() > windowMillis) {
            peakTimes.removeFirst()
        }
        if (peakTimes.size < peaksRequired) return false
        peakTimes.clear()
        refractoryUntilMillis = nowMillis + refractoryMillis
        return true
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

/** قيمة مفتاح النظام الحية لصف الدرج. */
@Composable
internal fun rememberSensorSystemEnabled(): Boolean =
    rememberPrefBoolean(SENSOR_SYSTEM_ENABLED_KEY) { SensorSystemPrefs.isEnabled(it) }

/** قيمة مفتاح اهتزاز الخطأ الحية لصف الدرج. */
@Composable
internal fun rememberWrongAnswerHapticEnabled(): Boolean =
    rememberPrefBoolean(WRONG_ANSWER_HAPTIC_KEY) {
        SensorSystemPrefs.isWrongAnswerHapticEnabled(it)
    }

@Composable
private fun rememberPrefBoolean(key: String, read: (Context) -> Boolean): Boolean {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(read(context)) }
    DisposableEffect(context) {
        val prefs = context.getSharedPreferences(SENSOR_PREFS_NAME, Context.MODE_PRIVATE)
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, changedKey ->
            if (changedKey == key) enabled = read(context)
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return enabled
}

/**
 * مضيف النظام على مستوى التطبيق، يُستدعى مرة من MainActivity.
 * [studyActive] = شاشة دراسة/أسئلة ظاهرة والدرج مغلق.
 * التسجيل مشروط: النظام مفعّل + دراسة ظاهرة + مقدمة.
 */
@Composable
internal fun SensorSystemHost(studyActive: Boolean) {
    val context = LocalContext.current
    val enabled = rememberSensorSystemEnabled()
    val resumed = rememberResumed()
    val listening = enabled && studyActive && resumed
    val state = remember { SensorAlertState(context) }

    DisposableEffect(listening, context) {
        if (!listening) {
            state.hideAll()
            return@DisposableEffect onDispose { }
        }
        val registration = registerSensorListeners(context, state)
        onDispose {
            registration?.unregister()
            state.resetLogics()
        }
    }

    SensorAlertEffects(state)
    if (state.eyeOverlayVisible) {
        EyeProximityOverlay(onSkip = { state.dismissEyeOverlay() })
    }
    if (state.postureBannerVisible && !state.eyeOverlayVisible) {
        PostureBanner(onDismiss = { state.dismissPostureBanner() })
    }
}

/** حالة تنبيهات النظام ومنطقها — واحدة لكل جلسة تطبيق. */
internal class SensorAlertState(private val context: Context) {
    val proximityLogic = ProximityGuardLogic()
    val postureLogic: PostureGuardLogic
    val shakeLogic = ShakeLogic()

    var eyeOverlayVisible by mutableStateOf(false)
    var postureBannerVisible by mutableStateOf(false)
    var pendingEyeSinceMillis by mutableLongStateOf(0L)
    var pendingPostureSinceMillis by mutableLongStateOf(0L)

    // مرشّح تمرير منخفض لتقدير الجاذبية من مقياس التسارع.
    var gravityX = 0f
    var gravityY = 0f
    var gravityZ = 0f
    var gravitySeeded = false

    init {
        val (day, count) = SensorSystemPrefs.postureDayCount(context)
        postureLogic = PostureGuardLogic(initialEpochDay = day, initialDayCount = count)
    }

    fun onEyeWarningDue(nowMillis: Long) {
        // لا مقاطعة أثناء الإجابة: أثناء سؤال مفتوح يُؤجَّل
        // التسكير حتى يُجاب عنه (أو تنتهي مهلة التأجيل).
        if (SensorQuizSignal.quizVisible) {
            pendingEyeSinceMillis = nowMillis
        } else {
            eyeOverlayVisible = true
        }
    }

    fun onPostureWarningDue(nowMillis: Long) {
        SensorSystemPrefs.savePostureDayCount(
            context, postureLogic.epochDay, postureLogic.dayCount
        )
        if (SensorQuizSignal.quizVisible) {
            pendingPostureSinceMillis = nowMillis
        } else {
            postureBannerVisible = true
        }
    }

    fun onPhoneMovedAway(nowMillis: Long) {
        if (eyeOverlayVisible) {
            eyeOverlayVisible = false
            proximityLogic.beginCooldown(nowMillis)
        }
        pendingEyeSinceMillis = 0L
    }

    fun dismissEyeOverlay() {
        eyeOverlayVisible = false
        pendingEyeSinceMillis = 0L
        proximityLogic.beginCooldown(SystemClock.elapsedRealtime())
    }

    fun dismissPostureBanner() {
        postureBannerVisible = false
        pendingPostureSinceMillis = 0L
        postureLogic.onDismissed(SystemClock.elapsedRealtime())
    }

    fun hideAll() {
        eyeOverlayVisible = false
        postureBannerVisible = false
        pendingEyeSinceMillis = 0L
        pendingPostureSinceMillis = 0L
        resetLogics()
    }

    fun resetLogics() {
        proximityLogic.reset()
        postureLogic.reset()
        shakeLogic.reset()
        gravitySeeded = false
    }
}

/** مؤقتات التنبيهات وتحرير المؤجَّل منها بعد الإجابة. */
@Composable
private fun SensorAlertEffects(state: SensorAlertState) {
    val lastAnswerAt = SensorQuizSignal.lastAnswerAtMillis
    LaunchedEffect(lastAnswerAt) {
        if (state.pendingEyeSinceMillis in 1..lastAnswerAt) {
            state.pendingEyeSinceMillis = 0L
            state.eyeOverlayVisible = true
        }
        if (state.pendingPostureSinceMillis in 1..lastAnswerAt) {
            state.pendingPostureSinceMillis = 0L
            state.postureBannerVisible = true
        }
    }
    LaunchedEffect(state.pendingEyeSinceMillis) {
        if (state.pendingEyeSinceMillis > 0L) {
            delay(PENDING_ALERT_EXPIRY_MILLIS)
            state.pendingEyeSinceMillis = 0L
            state.proximityLogic.beginCooldown(SystemClock.elapsedRealtime())
        }
    }
    LaunchedEffect(state.pendingPostureSinceMillis) {
        if (state.pendingPostureSinceMillis > 0L) {
            delay(PENDING_ALERT_EXPIRY_MILLIS)
            state.pendingPostureSinceMillis = 0L
        }
    }
    LaunchedEffect(state.eyeOverlayVisible) {
        if (state.eyeOverlayVisible) {
            delay(PROXIMITY_OVERLAY_MAX_MILLIS)
            state.dismissEyeOverlay()
        }
    }
    LaunchedEffect(state.postureBannerVisible) {
        if (state.postureBannerVisible) {
            delay(POSTURE_BANNER_MILLIS)
            state.postureBannerVisible = false
        }
    }
}

private class SensorRegistration(
    private val manager: SensorManager,
    private val listener: SensorEventListener
) {
    fun unregister() {
        manager.unregisterListener(listener)
    }
}

/**
 * تسجيل الحساسين المتاحين فقط: القرب (إن وُجد) ومقياس
 * التسارع (وضعية + هزّ). جهاز بلا حسّاس قرب يعمل فيه
 * الباقي بصراحة، وبلا مقياس تسارع يعمل القرب وحده.
 */
private fun registerSensorListeners(
    context: Context,
    state: SensorAlertState
): SensorRegistration? {
    val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        ?: return null
    val proximity = manager.getDefaultSensor(Sensor.TYPE_PROXIMITY)
    val accelerometer = manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    if (proximity == null && accelerometer == null) return null
    val listener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            when (event.sensor.type) {
                Sensor.TYPE_PROXIMITY -> onProximitySample(state, event, proximity)
                Sensor.TYPE_ACCELEROMETER -> onAccelerometerSample(state, event)
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }
    proximity?.let {
        manager.registerListener(listener, it, SensorManager.SENSOR_DELAY_NORMAL)
    }
    accelerometer?.let {
        manager.registerListener(listener, it, SensorManager.SENSOR_DELAY_GAME)
    }
    return SensorRegistration(manager, listener)
}

private fun onProximitySample(
    state: SensorAlertState,
    event: SensorEvent,
    sensor: Sensor?
) {
    val distance = event.values.firstOrNull() ?: return
    val maxRange = sensor?.maximumRange ?: return
    val now = SystemClock.elapsedRealtime()
    if (!state.proximityLogic.isNear(distance, maxRange)) {
        state.onPhoneMovedAway(now)
        state.proximityLogic.onSample(distance, maxRange, now)
        return
    }
    if (state.eyeOverlayVisible) return
    if (state.proximityLogic.onSample(distance, maxRange, now)) {
        state.onEyeWarningDue(now)
    }
}

private fun onAccelerometerSample(state: SensorAlertState, event: SensorEvent) {
    if (event.values.size < 3) return
    val (x, y, z) = Triple(event.values[0], event.values[1], event.values[2])
    val now = SystemClock.elapsedRealtime()
    // الهزّ للإبلاغ: أثناء سؤال فقط، وبطلب الطالب نفسه.
    if (SensorQuizSignal.quizVisible) {
        val magnitude = sqrt(x * x + y * y + z * z)
        if (state.shakeLogic.onSample(magnitude, now)) {
            SensorQuizSignal.requestShakeReport()
        }
    }
    // الوضعية: جاذبية مرشّحة بتمرير منخفض من نفس الحساس.
    if (!state.gravitySeeded) {
        state.gravityX = x
        state.gravityY = y
        state.gravityZ = z
        state.gravitySeeded = true
    } else {
        state.gravityX = GRAVITY_FILTER_ALPHA * state.gravityX + (1f - GRAVITY_FILTER_ALPHA) * x
        state.gravityY = GRAVITY_FILTER_ALPHA * state.gravityY + (1f - GRAVITY_FILTER_ALPHA) * y
        state.gravityZ = GRAVITY_FILTER_ALPHA * state.gravityZ + (1f - GRAVITY_FILTER_ALPHA) * z
    }
    val gravityMagnitude = sqrt(
        state.gravityX * state.gravityX +
            state.gravityY * state.gravityY +
            state.gravityZ * state.gravityZ
    )
    val tilt = screenTiltFromVerticalDegrees(state.gravityZ, gravityMagnitude) ?: return
    val today = LocalDate.now().toEpochDay()
    if (state.postureLogic.onSample(tilt, now, today)) {
        state.onPostureWarningDue(now)
    }
}

private const val GRAVITY_FILTER_ALPHA = 0.85f

/** هل التطبيق في المقدمة؟ يوقف التسجيل عند الخلفية. */
@Composable
private fun rememberResumed(): Boolean {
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

/**
 * تسكير شاشة حماية العين عند القرب الزائد: يبقى حتى يبعد
 * الهاتف أو تنتهي الاستراحة القصيرة، وزر التجاوز واضح
 * دائماً حتى لا يُحبس الطالب.
 */
@Composable
private fun EyeProximityOverlay(onSkip: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(24.dp)
        ) {
            Text(
                text = "الموبايل قريب عنك، بعّده شوي",
                fontWeight = FontWeight.Bold,
                fontSize = 24.sp,
                textAlign = TextAlign.Center,
                color = brandInk()
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "انظر إلى مكان بعيد لحظة وخلّي مسافة مريحة " +
                    "بين عيونك والشاشة. بتختفي هالشاشة لحالها " +
                    "لما تبعّد الموبايل.",
                fontSize = 16.sp,
                lineHeight = 35.sp,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(20.dp))
            TextButton(onClick = onSkip) {
                Text("تجاوز ومتابعة الدراسة", fontSize = 15.sp, color = brandInk())
            }
        }
    }
}

/**
 * إشعار وضعية الرقبة: صغير فوق الشاشة فقط، بلا تسكير أبداً،
 * مع زر X يغلقه ويهدّئ طويلاً. يختفي وحده بعد ثوانٍ.
 */
@Composable
private fun PostureBanner(onDismiss: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "عدّل جلستك",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = brandInk()
                    )
                    Text(
                        text = "ارفع الموبايل شوي وخلّي رقبتك مستقيمة.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "إغلاق تنبيه الوضعية",
                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                    )
                }
            }
        }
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
