package sy.medpro.watani.data

import android.content.Context

/**
 * The three reminder-time writers of [ReminderSettings] (moved
 * verbatim — batch 5.8): the shared study time, the question-of-
 * the-day time and the independent mistakes time. Keys and bounds
 * stay on [ReminderSettings].
 */
object ReminderSettingsTimes {

    fun setTime(context: Context, hour: Int, minute: Int) {
        ReminderSettings.prefs(context).edit()
            .putInt(ReminderSettings.KEY_HOUR, hour.coerceIn(0, ReminderSettings.HOUR_OF_DAY_MAX))
            .putInt(ReminderSettings.KEY_MINUTE, minute.coerceIn(0, ReminderSettings.MINUTE_OF_HOUR_MAX))
            .apply()
    }

    fun setQuestionTime(context: Context, hour: Int, minute: Int) {
        ReminderSettings.prefs(context).edit()
            .putInt(ReminderSettings.KEY_QUESTION_HOUR, hour.coerceIn(0, ReminderSettings.HOUR_OF_DAY_MAX))
            .putInt(ReminderSettings.KEY_QUESTION_MINUTE, minute.coerceIn(0, ReminderSettings.MINUTE_OF_HOUR_MAX))
            .apply()
    }

    fun setMistakesTime(context: Context, hour: Int, minute: Int) {
        ReminderSettings.prefs(context).edit()
            .putInt(ReminderSettings.KEY_MISTAKES_HOUR, hour.coerceIn(0, ReminderSettings.HOUR_OF_DAY_MAX))
            .putInt(ReminderSettings.KEY_MISTAKES_MINUTE, minute.coerceIn(0, ReminderSettings.MINUTE_OF_HOUR_MAX))
            .apply()
    }

    /** بداية الأوقات الصامتة الليلية لبوابة الرفيق (ساعة كاملة). */
    fun setQuietStartHour(context: Context, hour: Int) {
        ReminderSettings.prefs(context).edit()
            .putInt(ReminderSettings.KEY_QUIET_START_HOUR, hour.coerceIn(0, ReminderSettings.HOUR_OF_DAY_MAX))
            .apply()
    }

    /** نهاية الأوقات الصامتة الليلية لبوابة الرفيق (ساعة كاملة). */
    fun setQuietEndHour(context: Context, hour: Int) {
        ReminderSettings.prefs(context).edit()
            .putInt(ReminderSettings.KEY_QUIET_END_HOUR, hour.coerceIn(0, ReminderSettings.HOUR_OF_DAY_MAX))
            .apply()
    }
}
