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
import kotlin.math.sqrt
import kotlinx.coroutines.delay
import sy.medpro.watani.ui.theme.brandInk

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
    val proximity = manager?.getDefaultSensor(Sensor.TYPE_PROXIMITY)
    val accelerometer = manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    val listener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            when (event.sensor.type) {
                Sensor.TYPE_PROXIMITY -> onProximitySample(state, event, proximity)
                Sensor.TYPE_ACCELEROMETER -> onAccelerometerSample(state, event)
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }
    var registration: SensorRegistration? = null
    if (manager != null && (proximity != null || accelerometer != null)) {
        proximity?.let {
            manager.registerListener(listener, it, SensorManager.SENSOR_DELAY_NORMAL)
        }
        accelerometer?.let {
            manager.registerListener(listener, it, SensorManager.SENSOR_DELAY_GAME)
        }
        registration = SensorRegistration(manager, listener)
    }
    return registration
}

private fun onProximitySample(
    state: SensorAlertState,
    event: SensorEvent,
    sensor: Sensor?
) {
    val distance = event.values.firstOrNull()
    val maxRange = sensor?.maximumRange
    if (distance != null && maxRange != null) {
        val now = SystemClock.elapsedRealtime()
        if (!state.proximityLogic.isNear(distance, maxRange)) {
            state.onPhoneMovedAway(now)
            state.proximityLogic.onSample(distance, maxRange, now)
        } else if (!state.eyeOverlayVisible &&
            state.proximityLogic.onSample(distance, maxRange, now)
        ) {
            state.onEyeWarningDue(now)
        }
    }
}

private fun onAccelerometerSample(state: SensorAlertState, event: SensorEvent) {
    if (event.values.size < ACCELEROMETER_AXES) return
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
private const val ACCELEROMETER_AXES = 3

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


