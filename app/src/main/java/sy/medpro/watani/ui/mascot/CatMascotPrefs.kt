package sy.medpro.watani.ui.mascot

import android.content.Context
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Persisted «ميدو» settings with live StateFlows, so the root host,
 * the drawer switch and the settings screen all observe the same
 * truth without threading state through navigation. Toggling off
 * hides her immediately (the host stops composing her).
 *
 * Owner order (2026-12-13, corrected): ميدو is ON by default when
 * the update reaches students — the student who does not like her
 * turns her off in Settings. The stored key only exists after the
 * student touches the switch, so an explicit opt-out is kept
 * forever while everyone else gets her from the first launch.
 */
object CatMascotPrefs {
    /** ميدو greets every student from the update; opt-out lives in Settings. */
    const val MEEDO_ENABLED_BY_DEFAULT: Boolean = true

    private const val FILE = "cat_mascot_prefs"
    private const val KEY_ENABLED = "cat_enabled"
    private const val KEY_COLOR = "cat_color"
    private const val KEY_REDUCE_MOTION = "cat_reduce_motion"

    private val _enabled = MutableStateFlow(MEEDO_ENABLED_BY_DEFAULT)
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    private val _color = MutableStateFlow(CatColor.BROWN)
    val color: StateFlow<CatColor> = _color.asStateFlow()

    private val _reduceMotionOverride = MutableStateFlow(false)
    val reduceMotionOverride: StateFlow<Boolean> = _reduceMotionOverride.asStateFlow()

    private var loaded = false

    /** Load persisted values once; safe to call from every entry point. */
    fun ensureLoaded(context: Context) {
        if (loaded) return
        loaded = true
        val prefs = prefs(context)
        _enabled.value = prefs.getBoolean(KEY_ENABLED, MEEDO_ENABLED_BY_DEFAULT)
        _color.value = CatColor.fromName(prefs.getString(KEY_COLOR, null))
        _reduceMotionOverride.value = prefs.getBoolean(KEY_REDUCE_MOTION, false)
    }

    fun setEnabled(context: Context, value: Boolean) {
        ensureLoaded(context)
        _enabled.value = value
        prefs(context).edit().putBoolean(KEY_ENABLED, value).apply()
    }

    fun setColor(context: Context, value: CatColor) {
        ensureLoaded(context)
        _color.value = value
        prefs(context).edit().putString(KEY_COLOR, value.name).apply()
    }

    fun setReduceMotionOverride(context: Context, value: Boolean) {
        ensureLoaded(context)
        _reduceMotionOverride.value = value
        prefs(context).edit().putBoolean(KEY_REDUCE_MOTION, value).apply()
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
}

/**
 * Event bus: the quiz screen reports session start and each new
 * answer; the single root host collects. tryEmit never blocks the
 * answer tap.
 */
object CatMascotEvents {
    private val _events = MutableSharedFlow<CatEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<CatEvent> = _events.asSharedFlow()

    fun sessionStarted() {
        _events.tryEmit(CatEvent.SessionStarted)
    }

    /** Call once per NEW answer, at the single grading point. */
    fun answered(correct: Boolean) {
        _events.tryEmit(if (correct) CatEvent.AnsweredCorrect else CatEvent.AnsweredWrong)
    }
}
