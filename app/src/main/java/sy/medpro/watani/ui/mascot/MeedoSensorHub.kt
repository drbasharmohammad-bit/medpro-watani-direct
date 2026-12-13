@file:Suppress("MagicNumber", "ReturnCount")

package sy.medpro.watani.ui.mascot

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.content.ContextCompat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Android plumbing for «ميدو»'s senses (owner order 2026-12-13).
 *
 * Battery and privacy contract:
 * - Sensors are registered ONLY while at least one visible, enabled
 *   ميدو is on screen (reference counted: the home card and the quiz
 *   overlay share ONE registration, never two), and unregistered
 *   the moment the last one hides, is turned off, or the app pauses.
 * - Low rates: accelerometer every 50 ms (the slowest that still
 *   catches a shake's swings), light and proximity every 200 ms.
 * - No permission at all: accelerometer, light and proximity need
 *   none on Android, and nothing is recorded or sent anywhere —
 *   samples feed [MeedoSensorBrain] on the main thread and die.
 * - A device without a given sensor simply never triggers that
 *   reaction; everything else keeps working.
 *
 * Light and proximity are on-change sensors: a steady dark room may
 * deliver ONE event, so the hub schedules one re-check after the
 * brain's sustain window instead of polling.
 */
object MeedoSensorHub : SensorEventListener {

    private val brain = MeedoSensorBrain()
    private val handler = Handler(Looper.getMainLooper())

    private val _pose = MutableStateFlow(MeedoSensorPose.NEUTRAL)
    val pose: StateFlow<MeedoSensorPose> = _pose.asStateFlow()

    private var sensorManager: SensorManager? = null
    private var appContext: Context? = null
    private var batteryReceiver: BroadcastReceiver? = null
    private var feminine = false
    private val callbacks = mutableSetOf<(MeedoSensorReaction) -> Unit>()

    private var lastLux: Float? = null
    private var lastProximity: Pair<Float, Float>? = null

    private val lightRecheck = Runnable {
        val lux = lastLux ?: return@Runnable
        dispatch(brain.onLight(lux, SystemClock.elapsedRealtime(), feminine))
    }
    private val proximityRecheck = Runnable {
        val (distance, maxRange) = lastProximity ?: return@Runnable
        dispatch(
            brain.onProximity(distance, maxRange, SystemClock.elapsedRealtime(), feminine)
        )
    }

    /**
     * One visible ميدو subscribes. Returns an idempotent release
     * function; the last release unregisters every sensor.
     */
    @Synchronized
    fun acquire(
        context: Context,
        feminineMode: Boolean,
        onReaction: (MeedoSensorReaction) -> Unit
    ): () -> Unit {
        feminine = feminineMode
        val firstSubscriber = callbacks.isEmpty()
        callbacks.add(onReaction)
        if (firstSubscriber) register(context.applicationContext)
        var released = false
        return {
            synchronized(this) {
                if (!released) {
                    released = true
                    callbacks.remove(onReaction)
                    if (callbacks.isEmpty()) unregister()
                }
            }
        }
    }

    @Synchronized
    fun updateFeminine(feminineMode: Boolean) {
        feminine = feminineMode
    }

    /** Long-press hug: dispatched like a sensor event. */
    fun requestHug(feminineMode: Boolean) {
        feminine = feminineMode
        dispatch(brain.onHug(SystemClock.elapsedRealtime(), feminine))
    }

    /** Test/visibility hook: true only while sensors are registered. */
    @Synchronized
    fun isRegistered(): Boolean = sensorManager != null

    private fun register(context: Context) {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
            ?: return
        sensorManager = manager
        brain.resetTransient()
        _pose.value = MeedoSensorPose.NEUTRAL
        lastLux = null
        lastProximity = null
        manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let { sensor ->
            manager.registerListener(this, sensor, ACCEL_PERIOD_US, 0, handler)
        }
        manager.getDefaultSensor(Sensor.TYPE_LIGHT)?.let { sensor ->
            manager.registerListener(this, sensor, SLOW_PERIOD_US, 0, handler)
        }
        manager.getDefaultSensor(Sensor.TYPE_PROXIMITY)?.let { sensor ->
            manager.registerListener(this, sensor, SLOW_PERIOD_US, 0, handler)
        }
        // Charging: sticky battery intent, receiver alive only while
        // she is visible, like every other sense. No permission.
        appContext = context
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(receiverContext: Context, intent: Intent) {
                handleBattery(intent)
            }
        }
        batteryReceiver = receiver
        val sticky = ContextCompat.registerReceiver(
            context, receiver,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        // Seed silently: already plugged in when she appears = no line.
        sticky?.let { handleBattery(it) }
    }

    private fun handleBattery(intent: Intent) {
        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        val percent = if (level >= 0 && scale > 0) level * 100 / scale else -1
        dispatch(
            brain.onCharging(plugged, percent, SystemClock.elapsedRealtime(), feminine)
        )
    }

    private fun unregister() {
        handler.removeCallbacks(lightRecheck)
        handler.removeCallbacks(proximityRecheck)
        sensorManager?.unregisterListener(this)
        sensorManager = null
        batteryReceiver?.let { receiver ->
            runCatching { appContext?.unregisterReceiver(receiver) }
        }
        batteryReceiver = null
        appContext = null
        brain.resetTransient()
        _pose.value = MeedoSensorPose.NEUTRAL
        lastLux = null
        lastProximity = null
    }

    override fun onSensorChanged(event: SensorEvent) {
        // Sensor timestamps are monotonic nanoseconds, the same
        // clock family as elapsedRealtime — never wall time, so a
        // clock change cannot break cooldowns.
        val nowMs = event.timestamp / 1_000_000L
        val reaction = when (event.sensor.type) {
            Sensor.TYPE_ACCELEROMETER -> brain.onAccelerometer(
                event.values[0], event.values[1], event.values[2], nowMs, feminine
            )
            Sensor.TYPE_LIGHT -> {
                val lux = event.values[0]
                lastLux = lux
                handler.removeCallbacks(lightRecheck)
                if (lux < MeedoSensorBrain.DARK_LUX) {
                    handler.postDelayed(lightRecheck, MeedoSensorBrain.DARK_SUSTAIN_MS + 150L)
                }
                brain.onLight(lux, nowMs, feminine)
            }
            Sensor.TYPE_PROXIMITY -> {
                val distance = event.values[0]
                val maxRange = event.sensor.maximumRange
                lastProximity = distance to maxRange
                handler.removeCallbacks(proximityRecheck)
                handler.postDelayed(
                    proximityRecheck, MeedoSensorBrain.NEAR_SUSTAIN_MS + 150L
                )
                brain.onProximity(distance, maxRange, nowMs, feminine)
            }
            else -> null
        }
        dispatch(reaction)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        // ميدو does not care about calibration accuracy.
    }

    private fun dispatch(reaction: MeedoSensorReaction?) {
        _pose.value = brain.pose
        if (reaction != null) {
            // Copy: a callback may hide ميدو and release mid-dispatch.
            callbacks.toList().forEach { it(reaction) }
        }
    }

    // 50 ms accelerometer (shake swings), 200 ms light/proximity.
    private const val ACCEL_PERIOD_US = 50_000
    private const val SLOW_PERIOD_US = 200_000
}

private fun meedoVibrator(context: Context): Vibrator? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        context.getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

/**
 * Error vibration (owner's ten): one short, soft double-pulse on a
 * wrong answer. VIBRATE is a normal install-time permission — no
 * prompt ever. Callers skip it when ميدو is off/hidden or reduced
 * motion is on.
 */
fun meedoErrorVibration(context: Context) {
    val vibrator = meedoVibrator(context) ?: return
    if (!vibrator.hasVibrator()) return
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        vibrator.vibrate(
            VibrationEffect.createWaveform(
                longArrayOf(0, 55, 70, 55),
                intArrayOf(0, 150, 0, 100),
                -1
            )
        )
    } else {
        @Suppress("DEPRECATION")
        vibrator.vibrate(longArrayOf(0, 55, 70, 55), -1)
    }
}

/** Hug-pulse vibration for the long-press hug: gentle repeated pulses. */
fun meedoPurrVibration(context: Context) {
    val vibrator = meedoVibrator(context) ?: return
    if (!vibrator.hasVibrator()) return
    val timings = LongArray(13) { index -> if (index == 0) 0L else 55L }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val amplitudes = IntArray(13) { index -> if (index % 2 == 1) 80 else 0 }
        vibrator.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
    } else {
        @Suppress("DEPRECATION")
        vibrator.vibrate(timings, -1)
    }
}

/**
 * Compose binding: subscribes to [MeedoSensorHub] only while
 * [active] (ميدو visible AND enabled AND not suppressed/hidden)
 * and the lifecycle is resumed; pausing the app or hiding her
 * releases the sensors immediately. Returns her live sensor pose,
 * neutral whenever inactive.
 */
@Composable
fun rememberMeedoSensors(
    active: Boolean,
    feminine: Boolean,
    onReaction: (MeedoSensorReaction) -> Unit
): MeedoSensorPose {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val callback by rememberUpdatedState(onReaction)
    val pose by MeedoSensorHub.pose.collectAsState()

    DisposableEffect(active, feminine, lifecycleOwner) {
        if (!active) {
            return@DisposableEffect onDispose { }
        }
        MeedoSensorHub.updateFeminine(feminine)
        var release: (() -> Unit)? = null
        fun acquire() {
            if (release == null) {
                release = MeedoSensorHub.acquire(context, feminine) { reaction ->
                    callback(reaction)
                }
            }
        }
        fun releaseSensors() {
            release?.invoke()
            release = null
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> acquire()
                Lifecycle.Event.ON_PAUSE -> releaseSensors()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            acquire()
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            releaseSensors()
        }
    }
    return if (active) pose else MeedoSensorPose.NEUTRAL
}
