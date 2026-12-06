package sy.medpro.watani.ui.girls

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate

/**
 * Journal half of the self-care store (1.2.75): stretching, eye rest
 * and gratitude. Split out of [SelfCareStore] so neither object
 * passes the detekt function-count gate; both objects read and write
 * the SAME SharedPreferences file ("girls_self_care"), so the data
 * stays in one place on the device. All local, nothing leaves the
 * phone.
 */
object SelfCareJournalStore {
    private const val PREFS_NAME = "girls_self_care"
    private const val KEY_STRETCH_DONE_PREFIX = "stretch_done_"
    private const val KEY_EYE_REST_PREFIX = "eye_rest_"
    private const val KEY_GRATITUDE_PREFIX = "gratitude_"

    const val GRATITUDE_MAX_CHARS = 200
    const val GRATITUDE_HISTORY_DAYS = 7

    private val _changes = MutableStateFlow(0L)
    val changes: StateFlow<Long> = _changes.asStateFlow()

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun bump() {
        _changes.value = _changes.value + 1
    }

    private fun dateKey(date: LocalDate): String = date.toString()

    // ---- Stretching (moves done today) ----

    fun stretchDoneToday(context: Context, today: LocalDate): Set<String> =
        prefs(context).getStringSet(KEY_STRETCH_DONE_PREFIX + dateKey(today), emptySet()).orEmpty()

    fun toggleStretchMove(context: Context, today: LocalDate, moveId: String) {
        val done = stretchDoneToday(context, today).toMutableSet()
        if (!done.add(moveId)) done.remove(moveId)
        prefs(context).edit()
            .putStringSet(KEY_STRETCH_DONE_PREFIX + dateKey(today), done)
            .apply()
        bump()
    }

    // ---- Eye rest (20-20-20 sessions today) ----

    fun eyeRestCountToday(context: Context, today: LocalDate): Int =
        prefs(context).getInt(KEY_EYE_REST_PREFIX + dateKey(today), 0)

    fun recordEyeRest(context: Context, today: LocalDate) {
        val p = prefs(context)
        val key = KEY_EYE_REST_PREFIX + dateKey(today)
        p.edit().putInt(key, p.getInt(key, 0) + 1).apply()
        bump()
    }

    // ---- Gratitude ("شي حلو اليوم") ----

    fun gratitudeFor(context: Context, date: LocalDate): String =
        prefs(context).getString(KEY_GRATITUDE_PREFIX + dateKey(date), null).orEmpty()

    fun setGratitude(context: Context, date: LocalDate, text: String) {
        val trimmed = text.trim().take(GRATITUDE_MAX_CHARS)
        prefs(context).edit().putString(KEY_GRATITUDE_PREFIX + dateKey(date), trimmed).apply()
        bump()
    }

    /** Recent gratitude entries, newest first: (date, text). */
    fun gratitudeEntries(context: Context): List<Pair<LocalDate, String>> {
        val p = prefs(context)
        return p.all.entries
            .filter { (key, _) -> key.startsWith(KEY_GRATITUDE_PREFIX) }
            .mapNotNull { (key, value) ->
                val text = (value as? String).orEmpty()
                if (text.isBlank()) return@mapNotNull null
                runCatching {
                    LocalDate.parse(key.removePrefix(KEY_GRATITUDE_PREFIX)) to text
                }.getOrNull()
            }
            .sortedByDescending { (date, _) -> date }
            .take(GRATITUDE_HISTORY_DAYS)
    }
}
