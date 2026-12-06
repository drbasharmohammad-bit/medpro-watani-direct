package sy.medpro.watani.ui.girls

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate

/**
 * Local store for the Girls self-care corner (1.2.75).
 *
 * ALL local, on the device: one SharedPreferences file, no network,
 * no Firebase, nothing leaves the phone. Follows the [ToolUsageStore]
 * shape (a `changes` flow the screens collect, so every write
 * recomposes the readers).
 *
 * Reminder settings (water + bedtime) are STORED here, and the
 * actual daily alarms live in the app's reminder system
 * ([sy.medpro.watani.notify.ReminderScheduler] /
 * [sy.medpro.watani.notify.ReminderReceiver]) — every setter here
 * re-plants them, and the toggles are permission-gated on the
 * self-care screen so a reminder is never promised that the
 * system permission blocks.
 */
// 1.2.75: the store IS the self-care persistence API (mood,
// water, sleep, journal, reminders) - its functions belong
// together on one SharedPreferences file; splitting it would
// scatter one prefs file across several stores.
@Suppress("TooManyFunctions")
object SelfCareStore {
    private const val PREFS_NAME = "girls_self_care"
    private const val KEY_WATER_DATE = "water_date"
    private const val KEY_WATER_GLASSES = "water_glasses"
    private const val KEY_WATER_REMINDER = "water_reminder_enabled"
    private const val KEY_WATER_REMINDER_HOUR = "water_reminder_hour"
    private const val KEY_WATER_REMINDER_MINUTE = "water_reminder_minute"
    private const val KEY_BEDTIME_HOUR = "bedtime_hour"
    private const val KEY_BEDTIME_MINUTE = "bedtime_minute"
    private const val KEY_BEDTIME_REMINDER = "bedtime_reminder_enabled"
    private const val KEY_SLEEP_LOG = "sleep_log"
    private const val KEY_MOOD_PREFIX = "mood_"
    /** Missed-reminder flags are `missed_reminder_<kind>_<date>`. */
    private const val KEY_MISSED_REMINDER_PREFIX = "missed_reminder_"

    /** Missed-reminder kinds (1.2.77). */
    const val MISSED_KIND_WATER = "water"
    const val MISSED_KIND_BEDTIME = "bedtime"

    const val WATER_GLASSES_GOAL = 8
    const val WATER_ML_PER_GLASS = 250
    const val MOOD_HISTORY_DAYS = 7
    const val SLEEP_LOG_MAX_ENTRIES = 14
    const val DEFAULT_BEDTIME_HOUR = 23
    /** Mood scale bounds (1 = worst, 5 = best). */
    private const val MOOD_MIN: Int = 1
    private const val MOOD_MAX: Int = 5
    /** Clock bounds for the reminder/bedtime setters. */
    private const val HOURS_PER_DAY: Int = 24
    private const val MINUTES_PER_HOUR: Int = 60
    /** One sleep-log line is date|bedtime|wake|hours (4 fields). */
    private const val SLEEP_ENTRY_FIELD_COUNT: Int = 4
    const val DEFAULT_WATER_REMINDER_HOUR = 10

    private val _changes = MutableStateFlow(0L)
    val changes: StateFlow<Long> = _changes.asStateFlow()

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun bump() {
        _changes.value = _changes.value + 1
    }

    private fun dateKey(date: LocalDate): String = date.toString()

    // ---- Mood check-in (1..5, 1 = worst, 5 = best) ----

    fun moodFor(context: Context, date: LocalDate): Int? {
        val v = prefs(context).getInt(KEY_MOOD_PREFIX + dateKey(date), 0)
        return v.takeIf { it in MOOD_MIN..MOOD_MAX }
    }

    fun setMood(context: Context, date: LocalDate, mood: Int) {
        prefs(context).edit().putInt(KEY_MOOD_PREFIX + dateKey(date), mood.coerceIn(MOOD_MIN, MOOD_MAX)).apply()
        bump()
    }

    /** Last [MOOD_HISTORY_DAYS] days, newest last: (date, mood or null). */
    fun moodHistory(context: Context, today: LocalDate): List<Pair<LocalDate, Int?>> =
        (MOOD_HISTORY_DAYS - 1 downTo 0).map { back ->
            val date = today.minusDays(back.toLong())
            date to moodFor(context, date)
        }

    // ---- Water (250 ml per tap, 8-glass goal) ----

    fun glassesToday(context: Context, today: LocalDate): Int {
        val p = prefs(context)
        return if (p.getString(KEY_WATER_DATE, null) == dateKey(today)) {
            p.getInt(KEY_WATER_GLASSES, 0)
        } else {
            0
        }
    }

    fun addGlass(context: Context, today: LocalDate) {
        val p = prefs(context)
        val current = glassesToday(context, today)
        if (current >= WATER_GLASSES_GOAL) return
        p.edit()
            .putString(KEY_WATER_DATE, dateKey(today))
            .putInt(KEY_WATER_GLASSES, current + 1)
            .apply()
        bump()
    }

    fun removeGlass(context: Context, today: LocalDate) {
        val p = prefs(context)
        val current = glassesToday(context, today)
        if (current <= 0) return
        p.edit()
            .putString(KEY_WATER_DATE, dateKey(today))
            .putInt(KEY_WATER_GLASSES, current - 1)
            .apply()
        bump()
    }

    fun waterReminderEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_WATER_REMINDER, false)

    fun setWaterReminderEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_WATER_REMINDER, enabled).apply()
        bump()
        sy.medpro.watani.notify.ReminderScheduler.rescheduleAll(context)
    }

    fun waterReminderHour(context: Context): Int =
        prefs(context).getInt(KEY_WATER_REMINDER_HOUR, DEFAULT_WATER_REMINDER_HOUR)

    fun waterReminderMinute(context: Context): Int =
        prefs(context).getInt(KEY_WATER_REMINDER_MINUTE, 0)

    fun setWaterReminderTime(context: Context, hour: Int, minute: Int) {
        prefs(context).edit()
            .putInt(KEY_WATER_REMINDER_HOUR, hour.coerceIn(0, HOURS_PER_DAY - 1))
            .putInt(KEY_WATER_REMINDER_MINUTE, minute.coerceIn(0, MINUTES_PER_HOUR - 1))
            .apply()
        bump()
        sy.medpro.watani.notify.ReminderScheduler.rescheduleAll(context)
    }

    // ---- Sleep (bedtime + log) ----

    fun bedtimeHour(context: Context): Int =
        prefs(context).getInt(KEY_BEDTIME_HOUR, DEFAULT_BEDTIME_HOUR)

    fun bedtimeMinute(context: Context): Int =
        prefs(context).getInt(KEY_BEDTIME_MINUTE, 0)

    fun setBedtime(context: Context, hour: Int, minute: Int) {
        prefs(context).edit()
            .putInt(KEY_BEDTIME_HOUR, hour.coerceIn(0, HOURS_PER_DAY - 1))
            .putInt(KEY_BEDTIME_MINUTE, minute.coerceIn(0, MINUTES_PER_HOUR - 1))
            .apply()
        bump()
        // The bedtime IS the reminder time — changing it
        // re-plants the bedtime alarm.
        sy.medpro.watani.notify.ReminderScheduler.rescheduleAll(context)
    }

    fun bedtimeReminderEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_BEDTIME_REMINDER, false)

    fun setBedtimeReminderEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_BEDTIME_REMINDER, enabled).apply()
        bump()
        sy.medpro.watani.notify.ReminderScheduler.rescheduleAll(context)
    }

    data class SleepEntry(val date: LocalDate, val bedtime: String, val wakeTime: String, val hours: Float)

    fun sleepLog(context: Context): List<SleepEntry> {
        val raw = prefs(context).getString(KEY_SLEEP_LOG, null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return raw.lines().mapNotNull { line ->
            val parts = line.split("|")
            if (parts.size != SLEEP_ENTRY_FIELD_COUNT) return@mapNotNull null
            runCatching {
                SleepEntry(
                    date = LocalDate.parse(parts[0]),
                    bedtime = parts[1],
                    wakeTime = parts[2],
                    hours = parts[3].toFloat()
                )
            }.getOrNull()
        }.sortedByDescending { it.date }
    }

    /** Logs one night; keeps only the newest [SLEEP_LOG_MAX_ENTRIES]. */
    fun logSleep(context: Context, entry: SleepEntry) {
        val kept = (listOf(entry) + sleepLog(context))
            .distinctBy { it.date }
            .sortedByDescending { it.date }
            .take(SLEEP_LOG_MAX_ENTRIES)
        val raw = kept.sortedBy { it.date }
            .joinToString("\n") { "${it.date}|${it.bedtime}|${it.wakeTime}|${it.hours}" }
        prefs(context).edit().putString(KEY_SLEEP_LOG, raw).apply()
        bump()
    }

    // ---- Missed reminders (1.2.77) ----

    /** Records that a self-care reminder of [kind] fired but
     * could not be posted (the system notification permission
     * or channel blocked it) — `missed_reminder_<kind>_<date>`.
     * An in-app «missed reminder» banner reads this flag, so a
     * refused permission is visible even if the student never
     * opens the self-care screen. */
    fun recordMissedReminder(context: Context, kind: String, date: LocalDate) {
        prefs(context).edit()
            .putBoolean(KEY_MISSED_REMINDER_PREFIX + kind + "_" + dateKey(date), true)
            .apply()
        bump()
    }

    /** True when a reminder of [kind] was missed on [date]. */
    fun hasMissedReminder(context: Context, kind: String, date: LocalDate): Boolean =
        prefs(context).getBoolean(KEY_MISSED_REMINDER_PREFIX + kind + "_" + dateKey(date), false)
}
