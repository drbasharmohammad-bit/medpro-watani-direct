package sy.medpro.watani.ui.notify

import android.content.Context
import android.content.SharedPreferences
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.delay
import sy.medpro.watani.ui.theme.brandInk

// حماية عين بحسّاس القرب (أمر المالك 2026-12-14): بلا كاميرا وبلا
// أي إذن — حسّاس القرب TYPE_PROXIMITY وحده. أثناء الدراسة/حل
// الأسئلة، إذا بقي الهاتف/التابلت قريباً جداً من الوجه فترة
// مستمرة، يظهر تنبيه لطيف مرة واحدة ثم تهدئة طويلة حتى لا
// يزعج. قابل للإيقاف من الدرج («الأدوات» ← «تنبيه قرب
// الموبايل»). الحساس يُسجَّل فقط عند تفعيل الميزة وظهور شاشة
// دراسة والتطبيق في المقدمة، ويُلغى فوراً غير ذلك — بلا
// استهلاك بطارية خارج الدراسة.
// أجهزة بلا حسّاس قرب: الميزة لا تعمل، والمفتاح يقول ذلك
// بصراحة بدل التظاهر. حسّاس ثنائي (قريب/بعيد فقط): «قريب»
// هي القيمة الأصغر من أقصى مدى الحساس، وتعمل العتبة نفسها.

private const val PROXIMITY_PREFS_NAME = "watani_settings"
private const val PROXIMITY_ENABLED_KEY = "proximity_eye_guard_enabled"

/** أقرب من هذا (سم) يُعدّ قرباً مفرطاً من الوجه. */
internal const val PROXIMITY_NEAR_THRESHOLD_CM = 5f

/** القرب يجب أن يستمر هذه المدة متواصلاً قبل أي تنبيه. */
internal const val PROXIMITY_SUSTAIN_MILLIS = 5_000L

/** بعد التنبيه: صمت طويل مهما بقي الهاتف قريباً. */
internal const val PROXIMITY_COOLDOWN_MILLIS = 15L * 60L * 1000L

/** بطاقة التنبيه تختفي وحدها بعد هذه المدة. */
private const val PROXIMITY_BANNER_MILLIS = 7_000L

/**
 * مصدر الحقيقة الواحد لمفتاح الميزة: نفس ملف إعدادات
 * التطبيق. مفعّلة افتراضياً (تنبيه لطيف نادر)، والإيقاف
 * من الدرج يبقى محفوظاً.
 */
internal object ProximityEyeGuardPrefs {
    fun isEnabled(context: Context): Boolean =
        context.getSharedPreferences(PROXIMITY_PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(PROXIMITY_ENABLED_KEY, true)

    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PROXIMITY_PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(PROXIMITY_ENABLED_KEY, enabled)
            .apply()
    }

    /** هل بالجهاز حسّاس قرب أصلاً؟ بلا حسّاس لا وعود كاذبة. */
    fun hasProximitySensor(context: Context): Boolean {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        return manager?.getDefaultSensor(Sensor.TYPE_PROXIMITY) != null
    }
}

/**
 * منطق العتبة/الاستمرار/التهدئة — نقي وقابل لاختبار الوحدة،
 * بلا أي اعتماد على أندرويد. [onSample] يعيد true مرة واحدة
 * فقط عندما يحين التنبيه.
 *
 * «قريب» = مسافة أصغر من العتبة وأصغر من أقصى مدى الحساس:
 * الحساس الثنائي يبلّغ 0 (أو قيمة صغيرة) عند القرب وأقصى
 * مداه عند البعد، والحساس المستمر يبلّغ المسافة الفعلية —
 * الشرطان معاً يغطيان النوعين. أي عيّنة «بعيد» تصفّر عدّاد
 * الاستمرار، فلا تنبيه على قرب عابر أو يد تمرّ أمام الحساس.
 */
internal class ProximityGuardLogic(
    private val thresholdCm: Float = PROXIMITY_NEAR_THRESHOLD_CM,
    private val sustainMillis: Long = PROXIMITY_SUSTAIN_MILLIS,
    private val cooldownMillis: Long = PROXIMITY_COOLDOWN_MILLIS
) {
    private var nearSinceMillis: Long? = null
    private var cooldownUntilMillis: Long = Long.MIN_VALUE

    fun onSample(distanceCm: Float, maxRangeCm: Float, nowMillis: Long): Boolean {
        if (!isNear(distanceCm, maxRangeCm)) {
            nearSinceMillis = null
            return false
        }
        if (nowMillis < cooldownUntilMillis) {
            // داخل التهدئة: لا عدّ ولا تنبيه، والعدّ يبدأ من
            // الصفر بعد انتهائها إن بقي القرب مستمراً.
            nearSinceMillis = null
            return false
        }
        val since = nearSinceMillis ?: nowMillis.also { nearSinceMillis = it }
        if (nowMillis - since < sustainMillis) return false
        nearSinceMillis = null
        cooldownUntilMillis = nowMillis + cooldownMillis
        return true
    }

    /** إيقاف الميزة/مغادرة شاشة الدراسة: نسيان أي قرب جارٍ. */
    fun reset() {
        nearSinceMillis = null
    }

    private fun isNear(distanceCm: Float, maxRangeCm: Float): Boolean =
        distanceCm >= 0f && distanceCm < thresholdCm && distanceCm < maxRangeCm
}

/** قيمة المفتاح الحية لصف الدرج — نفس شكل راحة العينين. */
@Composable
internal fun rememberProximityGuardEnabled(): Boolean {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(ProximityEyeGuardPrefs.isEnabled(context)) }
    DisposableEffect(context) {
        val prefs = context.getSharedPreferences(PROXIMITY_PREFS_NAME, Context.MODE_PRIVATE)
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == PROXIMITY_ENABLED_KEY) {
                enabled = ProximityEyeGuardPrefs.isEnabled(context)
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose {
            prefs.unregisterOnSharedPreferenceChangeListener(listener)
        }
    }
    return enabled
}

/**
 * مضيف الميزة على مستوى التطبيق: يُستدعى مرة واحدة من
 * MainActivity. [studyActive] = شاشة دراسة/أسئلة ظاهرة
 * والدرج مغلق. التسجيل مشروط بثلاثة: الميزة مفعّلة +
 * دراسة ظاهرة + التطبيق في المقدمة — وغير ذلك لا حسّاس
 * مسجّلاً أصلاً.
 */
@Composable
internal fun ProximityEyeGuardHost(studyActive: Boolean) {
    val context = LocalContext.current
    val enabled = rememberProximityGuardEnabled()
    var bannerVisible by remember { mutableStateOf(false) }
    val logic = remember { ProximityGuardLogic() }
    val resumed = rememberResumed()
    val listening = enabled && studyActive && resumed

    DisposableEffect(listening, context) {
        if (!listening) {
            logic.reset()
            bannerVisible = false
            return@DisposableEffect onDispose { }
        }
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_PROXIMITY)
        if (manager == null || sensor == null) {
            // بلا حسّاس: لا شيء يُسجَّل ولا تنبيه يُوعَد به.
            return@DisposableEffect onDispose { }
        }
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val distance = event.values.firstOrNull() ?: return
                val warn = logic.onSample(
                    distanceCm = distance,
                    maxRangeCm = sensor.maximumRange,
                    nowMillis = SystemClock.elapsedRealtime()
                )
                if (warn) bannerVisible = true
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL)
        onDispose {
            manager.unregisterListener(listener)
            logic.reset()
        }
    }

    if (bannerVisible) {
        LaunchedEffect(bannerVisible) {
            delay(PROXIMITY_BANNER_MILLIS)
            bannerVisible = false
        }
        ProximityWarningBanner(
            onDismiss = { bannerVisible = false },
            onDisable = {
                ProximityEyeGuardPrefs.setEnabled(context, false)
                bannerVisible = false
            }
        )
    }
}

/** هل التطبيق في المقدمة الآن؟ يوقف التسجيل عند الخلفية. */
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
 * بطاقة تنبيه لطيفة أسفل الشاشة — لا تحجب الدراسة ولا
 * توقفها، وتختفي وحدها. فيها إيقاف مباشر للميزة لمن
 * لا يريدها، حتى لا يحتاج البحث في الإعدادات.
 */
@Composable
private fun ProximityWarningBanner(onDismiss: () -> Unit, onDisable: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
                Text(
                    text = "الموبايل قريب عنك، بعّده شوي",
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = brandInk()
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "حافظ على مسافة مريحة بين عيونك والشاشة وأنت تدرس.",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
                )
                Row(modifier = Modifier.fillMaxWidth()) {
                    TextButton(onClick = onDismiss) {
                        Text("تمام", fontSize = 14.sp, color = brandInk())
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    TextButton(onClick = onDisable) {
                        Text(
                            "إيقاف هالتنبيه",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                        )
                    }
                }
            }
        }
    }
}
