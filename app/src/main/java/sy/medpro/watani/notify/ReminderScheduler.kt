package sy.medpro.watani.notify

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import sy.medpro.watani.ui.theme.ThemeMode
import sy.medpro.watani.ui.theme.themeModeFromStored

/**
 * حساب موعد التذكير التالي (منطق صافٍ — يُختبر وحدويًا).
 */
object ReminderTimeMath {

    private const val HOUR_OF_DAY_MAX = 23
    private const val MINUTE_OF_HOUR_MAX = 59

    /** Next occurrence of hour:minute strictly after [nowMillis]:
     * today when still ahead, otherwise tomorrow. */
    fun nextOccurrenceMillis(nowMillis: Long, hour: Int, minute: Int, zone: ZoneId): Long {
        val today = LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(nowMillis), zone).toLocalDate()
        var candidate = LocalDateTime.of(today, LocalTime.of(hour.coerceIn(0, HOUR_OF_DAY_MAX), minute.coerceIn(0, MINUTE_OF_HOUR_MAX)))
        if (candidate.atZone(zone).toInstant().toEpochMilli() <= nowMillis) {
            candidate = candidate.plusDays(1)
        }
        return candidate.atZone(zone).toInstant().toEpochMilli()
    }

    /** Next local midnight strictly after [nowMillis]. */
    fun nextMidnightMillis(nowMillis: Long, zone: ZoneId): Long {
        val today = LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(nowMillis), zone).toLocalDate()
        return today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
    }

    fun todayString(nowMillis: Long, zone: ZoneId): String =
        LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(nowMillis), zone).toLocalDate().toString()

    fun localDate(nowMillis: Long, zone: ZoneId): LocalDate =
        LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(nowMillis), zone).toLocalDate()
}

/**
 * جدولة تذكير الدراسة بمنبّهات AlarmManager (بناء 1.2.23).
 *
 * منبّه يومي واحد بوقت الطالب يطلق [ReminderReceiver] فينشر ما هو
 * مفعّل ويعيد جدولة نفسه لليوم التالي — فيعمل والتطبيق مغلق ودون
 * إنترنت. نستخدم setAndAllowWhileIdle (يصل ضمن نافذة Doze القصيرة)
 * بدل المنبّهات الدقيقة التي تشترط إذنًا خاصًا بسياسات أندرويد
 * الحديثة. منبّه ثانٍ عند منتصف الليل يحدّث الويدجت (يوم جديد =
 * عدّاد وهدف جديدان). تُستدعى إعادة الجدولة عند: إقلاع الجهاز،
 * تحديث التطبيق، بدء التطبيق، وأي تغيير بالإعدادات.
 *
 * توسيع 1.2.30: صار لكل تنبيه منبّهه المستقل بوقته الخاص —
 * تذكير الدراسة (ACTION_FIRE)، تنبيه مراجعة الأخطاء
 * (ACTION_MISTAKES)، وسؤال اليوم الصباحي (ACTION_QUESTION) —
 * إضافة إلى منبّه تأجيل لمرة واحدة (ACTION_SNOOZE) لزر «تأجيل
 * ١٠ دقائق» بصفحة المنبّه القوي. إعادة الجدولة الكاملة لا تلمس
 * منبّه التأجيل أبدًا (رمز طلب وإجراء مختلفان).
 */
object ReminderScheduler {
    const val ACTION_FIRE = "sy.medpro.watani.action.REMINDER_FIRE"
    const val ACTION_MIDNIGHT = "sy.medpro.watani.action.MIDNIGHT_TICK"
    const val ACTION_MISTAKES = "sy.medpro.watani.action.MISTAKES_FIRE"
    const val ACTION_QUESTION = "sy.medpro.watani.action.QUESTION_FIRE"
    const val ACTION_SNOOZE = "sy.medpro.watani.action.REMINDER_SNOOZE"
    // Girls self-care (1.2.75): daily water + bedtime reminders,
    // each with its own time from SelfCareStore.
    const val ACTION_WATER = "sy.medpro.watani.action.WATER_FIRE"
    const val ACTION_BEDTIME = "sy.medpro.watani.action.BEDTIME_FIRE"
    // رفيق ميد برو: زر «ذكّرني بعد ساعة» (SNOOZE) وموعد إعادة
    // النشر بعد ساعة (REPOST)، وكلاهما يحمل نوع الإشعار extra.
    const val ACTION_RAFIQ_SNOOZE = "sy.medpro.watani.action.RAFIQ_SNOOZE_HOUR"
    const val ACTION_RAFIQ_REPOST = "sy.medpro.watani.action.RAFIQ_REPOST"
    const val EXTRA_RAFIQ_KIND = "sy.medpro.watani.extra.RAFIQ_KIND"

    private const val REQUEST_FIRE = 7001
    private const val REQUEST_MIDNIGHT = 7002
    private const val REQUEST_MISTAKES = 7003
    private const val REQUEST_QUESTION = 7004
    private const val REQUEST_SNOOZE = 7005
    private const val REQUEST_WATER = 7006
    private const val REQUEST_BEDTIME = 7007
    private const val REQUEST_RAFIQ_REPOST_BASE = 7010

    private fun fireIntent(context: Context, action: String, requestCode: Int): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).setAction(action)
        return PendingIntent.getBroadcast(
            context, requestCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /** One daily alarm's own settings (bundled — batch 5.8). */
    private data class DailyAlarm(
        val action: String,
        val requestCode: Int,
        val enabled: Boolean,
        val hour: Int,
        val minute: Int
    )

    private fun scheduleDaily(
        alarmManager: AlarmManager,
        context: Context,
        alarm: DailyAlarm,
        now: Long,
        zone: ZoneId
    ) {
        val pending = fireIntent(context, alarm.action, alarm.requestCode)
        if (alarm.enabled) {
            val trigger = ReminderTimeMath.nextOccurrenceMillis(now, alarm.hour, alarm.minute, zone)
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pending)
        } else {
            alarmManager.cancel(pending)
        }
    }

    /** Girl mode, read from the stored preference (no Compose):
     * the self-care alarms belong to Girl mode only — turning
     * it off must silence them, and a stored reminder must
     * never re-plant while the mode is off. */
    internal fun isGirlMode(context: Context): Boolean {
        val prefs = context.getSharedPreferences("watani_settings", Context.MODE_PRIVATE)
        return themeModeFromStored(
            prefs.getString("theme_mode", null),
            prefs.getBoolean("dark", false)
        ) == ThemeMode.GIRL
    }

    /** Schedules (or cancels) every daily alarm from the current settings. */
    fun rescheduleAll(context: Context) {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val config = sy.medpro.watani.data.ReminderSettings.config(appContext)
        val zone = ZoneId.systemDefault()
        val now = System.currentTimeMillis()

        scheduleDaily(
            alarmManager, appContext,
            DailyAlarm(
                ACTION_FIRE, REQUEST_FIRE,
                enabled = config.studyEnabled,
                hour = config.hour, minute = config.minute
            ),
            now = now, zone = zone
        )
        scheduleDaily(
            alarmManager, appContext,
            DailyAlarm(
                ACTION_MISTAKES, REQUEST_MISTAKES,
                enabled = config.mistakesEnabled,
                hour = config.mistakesHour, minute = config.mistakesMinute
            ),
            now = now, zone = zone
        )
        scheduleDaily(
            alarmManager, appContext,
            DailyAlarm(
                ACTION_QUESTION, REQUEST_QUESTION,
                enabled = config.questionEnabled,
                hour = config.questionHour, minute = config.questionMinute
            ),
            now = now, zone = zone
        )
        // Girls self-care (1.2.75): water reminder at its own
        // time, bedtime reminder at the bedtime itself — both
        // read from SelfCareStore, both re-planted here so they
        // survive reboot / app update like the other alarms.
        // 1.2.77: Girl mode only — outside it the alarms are
        // cancelled (a stored reminder re-plants itself the
        // moment Girl mode comes back on).
        val girlMode = isGirlMode(appContext)
        val selfCare = sy.medpro.watani.ui.girls.SelfCareStore
        scheduleDaily(
            alarmManager, appContext,
            DailyAlarm(
                ACTION_WATER, REQUEST_WATER,
                enabled = girlMode && selfCare.waterReminderEnabled(appContext),
                hour = selfCare.waterReminderHour(appContext),
                minute = selfCare.waterReminderMinute(appContext)
            ),
            now = now, zone = zone
        )
        scheduleDaily(
            alarmManager, appContext,
            DailyAlarm(
                ACTION_BEDTIME, REQUEST_BEDTIME,
                enabled = girlMode && selfCare.bedtimeReminderEnabled(appContext),
                hour = selfCare.bedtimeHour(appContext),
                minute = selfCare.bedtimeMinute(appContext)
            ),
            now = now, zone = zone
        )

        val midnightPending = fireIntent(appContext, ACTION_MIDNIGHT, REQUEST_MIDNIGHT)
        val midnight = ReminderTimeMath.nextMidnightMillis(now, zone)
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, midnight, midnightPending)
    }

    /** منبّه التأجيل لمرة واحدة (زر «تأجيل ١٠ دقائق» بصفحة المنبّه القوي). */
    fun scheduleSnooze(context: Context) {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val trigger = sy.medpro.watani.data.SnoozeMath.triggerMillis(System.currentTimeMillis())
        alarmManager.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP, trigger,
            fireIntent(appContext, ACTION_SNOOZE, REQUEST_SNOOZE)
        )
    }

    /**
     * تأجيل إشعار رفيق ساعة واحدة (زر «ذكّرني بعد ساعة»): منبّه
     * لمرة واحدة يعيد نشر النوع نفسه بعد ساعة، وإعادة النشر
     * تمرّ ببوابة الرفيق فتحترم السقف والصمت والمفتاح عندها.
     * رمز طلب مستقل لكل نوع حتى لا تندمج المنبّهات. إعادة
     * الجدولة اليومية لا تلمسه، وإعادة تشغيل الجهاز تفقده
     * (كمنبّه تأجيل المنبّه القوي تمامًا).
     */
    fun scheduleRafiqSnoozeHour(context: Context, kind: RafiqKind) {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val trigger = RafiqGateMath.snoozeTriggerMillis(System.currentTimeMillis())
        val intent = Intent(appContext, ReminderReceiver::class.java).apply {
            action = ACTION_RAFIQ_REPOST
            putExtra(EXTRA_RAFIQ_KIND, kind.name)
        }
        val pending = PendingIntent.getBroadcast(
            appContext, REQUEST_RAFIQ_REPOST_BASE + kind.ordinal, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pending)
    }
}
