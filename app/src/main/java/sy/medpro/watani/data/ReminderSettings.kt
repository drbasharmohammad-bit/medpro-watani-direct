package sy.medpro.watani.data

import android.content.Context

/**
 * إعدادات التذكير اليومي (بناء 1.2.23) — مخزن جهازي بسيط.
 *
 * التذكير معطّل افتراضيًا: لا يُفعَّل إلا بيد الطالب من شاشة
 * «الإشعارات والتذكير»، وعندها فقط يُطلب إذن الإشعارات. الوقت واحد
 * للتنبيهين (تذكير الدراسة وتنبيه مراجعة الأخطاء) ولكلٍّ منهما مفتاح
 * تشغيل مستقل.
 *
 * توسيع 1.2.30 (ميزات شاشة القفل): مفاتيح وأوقات مستقلة لبطاقة
 * العدّاد الدائمة، وسؤال اليوم الصباحي، وشريط التركيز، والمنبّه
 * القوي بملء الشاشة — وكلها معطّلة افتراضيًا أيضًا. تنبيه مراجعة
 * الأخطاء صار بوقته الخاص؛ عند غياب مفتاح وقته (ترقية من بناء
 * أقدم) يُقرأ الوقت المشترك القديم نفسه، فلا يتغيّر سلوك أي
 * مستخدم حالي حتى يغيّره بنفسه.
 */
data class ReminderConfig(
    val studyEnabled: Boolean = false,
    val mistakesEnabled: Boolean = false,
    val hour: Int = 19,
    val minute: Int = 0,
    /** بطاقة العدّاد الدائمة على شاشة القفل (1.2.30). */
    val countdownCardEnabled: Boolean = false,
    /** سؤال اليوم صباحًا على شاشة القفل (1.2.30) ووقته المستقل. */
    val questionEnabled: Boolean = false,
    val questionHour: Int = 8,
    val questionMinute: Int = 0,
    /** وقت تنبيه مراجعة الأخطاء المستقل (1.2.30). */
    val mistakesHour: Int = 19,
    val mistakesMinute: Int = 0,
    /** شريط جلسة التركيز الحي على شاشة القفل (1.2.30). */
    val focusBarEnabled: Boolean = false,
    /** منبّه الدراسة القوي بملء الشاشة (1.2.30). */
    val strongAlarmEnabled: Boolean = false,
    /**
     * إشعار انتهاء جلسة التركيز/الاستراحة (رفيق ميد برو).
     * مفعّل افتراضيًا لأنه السلوك القائم قبل البوابة — إشعار
     * نتيجة جلسة بدأها الطالب بنفسه، ومفتاحه هنا يوقفه.
     */
    val focusDoneEnabled: Boolean = true,
    /**
     * الأوقات الصامتة الليلية لبوابة الرفيق: من هذه الساعة إلى
     * ساعة النهاية (تعبر منتصف الليل). الافتراضي 23:00–07:00؛
     * بداية تساوي النهاية تعني تعطيل الصمت.
     */
    val quietStartHour: Int = 23,
    val quietEndHour: Int = 7
)

object ReminderSettings {

    private const val DEFAULT_REMINDER_HOUR = 19
    private const val DEFAULT_QUESTION_HOUR = 8
    internal const val HOUR_OF_DAY_MAX = 23
    internal const val MINUTE_OF_HOUR_MAX = 59
    private const val PREFS_NAME = "watani_reminder_settings"
    private const val KEY_STUDY_ENABLED = "study_enabled"
    private const val KEY_MISTAKES_ENABLED = "mistakes_enabled"
    internal const val KEY_HOUR = "hour"
    internal const val KEY_MINUTE = "minute"
    private const val KEY_COUNTDOWN_ENABLED = "countdown_card_enabled"
    private const val KEY_QUESTION_ENABLED = "question_enabled"
    internal const val KEY_QUESTION_HOUR = "question_hour"
    internal const val KEY_QUESTION_MINUTE = "question_minute"
    internal const val KEY_MISTAKES_HOUR = "mistakes_hour"
    internal const val KEY_MISTAKES_MINUTE = "mistakes_minute"
    private const val KEY_FOCUS_BAR_ENABLED = "focus_bar_enabled"
    private const val KEY_STRONG_ALARM_ENABLED = "strong_alarm_enabled"
    private const val KEY_FOCUS_DONE_ENABLED = "focus_done_enabled"
    internal const val KEY_QUIET_START_HOUR = "quiet_start_hour"
    internal const val KEY_QUIET_END_HOUR = "quiet_end_hour"
    private const val DEFAULT_QUIET_START_HOUR = 23
    private const val DEFAULT_QUIET_END_HOUR = 7

    internal fun prefs(context: Context) = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun config(context: Context): ReminderConfig {
        val prefs = prefs(context)
        val hour = prefs.getInt(KEY_HOUR, DEFAULT_REMINDER_HOUR).coerceIn(0, HOUR_OF_DAY_MAX)
        val minute = prefs.getInt(KEY_MINUTE, 0).coerceIn(0, MINUTE_OF_HOUR_MAX)
        return ReminderConfig(
            studyEnabled = prefs.getBoolean(KEY_STUDY_ENABLED, false),
            mistakesEnabled = prefs.getBoolean(KEY_MISTAKES_ENABLED, false),
            hour = hour,
            minute = minute,
            countdownCardEnabled = prefs.getBoolean(KEY_COUNTDOWN_ENABLED, false),
            questionEnabled = prefs.getBoolean(KEY_QUESTION_ENABLED, false),
            questionHour = prefs.getInt(KEY_QUESTION_HOUR, DEFAULT_QUESTION_HOUR).coerceIn(0, HOUR_OF_DAY_MAX),
            questionMinute = prefs.getInt(KEY_QUESTION_MINUTE, 0).coerceIn(0, MINUTE_OF_HOUR_MAX),
            // وقت الأخطاء المستقل يُورث الوقت المشترك عند غيابه —
            // سلوك ما قبل 1.2.30 يبقى كما هو تمامًا بعد الترقية.
            mistakesHour = if (prefs.contains(KEY_MISTAKES_HOUR))
                prefs.getInt(KEY_MISTAKES_HOUR, hour).coerceIn(0, HOUR_OF_DAY_MAX) else hour,
            mistakesMinute = if (prefs.contains(KEY_MISTAKES_MINUTE))
                prefs.getInt(KEY_MISTAKES_MINUTE, minute).coerceIn(0, MINUTE_OF_HOUR_MAX) else minute,
            focusBarEnabled = prefs.getBoolean(KEY_FOCUS_BAR_ENABLED, false),
            strongAlarmEnabled = prefs.getBoolean(KEY_STRONG_ALARM_ENABLED, false),
            focusDoneEnabled = prefs.getBoolean(KEY_FOCUS_DONE_ENABLED, true),
            quietStartHour = prefs.getInt(KEY_QUIET_START_HOUR, DEFAULT_QUIET_START_HOUR)
                .coerceIn(0, HOUR_OF_DAY_MAX),
            quietEndHour = prefs.getInt(KEY_QUIET_END_HOUR, DEFAULT_QUIET_END_HOUR)
                .coerceIn(0, HOUR_OF_DAY_MAX)
        )
    }

    fun setStudyEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_STUDY_ENABLED, enabled).apply()
    }

    fun setMistakesEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_MISTAKES_ENABLED, enabled).apply()
    }



    fun setCountdownCardEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_COUNTDOWN_ENABLED, enabled).apply()
    }

    fun setQuestionEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_QUESTION_ENABLED, enabled).apply()
    }





    fun setFocusBarEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_FOCUS_BAR_ENABLED, enabled).apply()
    }

    fun setStrongAlarmEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_STRONG_ALARM_ENABLED, enabled).apply()
    }

    fun setFocusDoneEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_FOCUS_DONE_ENABLED, enabled).apply()
    }
}
