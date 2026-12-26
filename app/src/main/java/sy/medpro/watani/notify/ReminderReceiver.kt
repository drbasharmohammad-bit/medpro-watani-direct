package sy.medpro.watani.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import sy.medpro.watani.data.DailyChallengeSource
import sy.medpro.watani.data.DailyGoalEngine
import sy.medpro.watani.data.MistakesBank
import sy.medpro.watani.data.ReminderSettings
import sy.medpro.watani.ui.widget.Widgets

/**
 * مستقبِل منبّهات الدراسة (بناء 1.2.23).
 *
 * عند منبّه الوقت اليومي: ينشر تذكير الدراسة إن كان مفعّلًا
 * (بأرقام الهدف اليومي الحالية)، وينشر تنبيه مراجعة الأخطاء إن
 * كان مفعّلًا ويوجد مستحقّات فعلًا في «أخطائي»، ثم يعيد
 * جدولة الغد. عند منبّه منتصف الليل: يحدّث الويدجت لليوم الجديد
 * ويعيد الجدولة. كل العمل محلي وقصير — لا شبكة هنا أبدًا.
 *
 * توسيع 1.2.30: لكل تنبيه منبّهه ووقته المستقل الآن — تذكير
 * الدراسة (يُنشر بسطح المنبّه القوي بملء الشاشة إن اختاره الطالب
 * وكان إذنه متاحًا)، تنبيه الأخطاء بوقته، وسؤال اليوم الصباحي
 * بوقته. منبّه التأجيل يعيد نشر تذكير الدراسة مرة واحدة. ومنتصف
 * الليل صار يحدّث بطاقة العدّاد الدائمة أيضًا مع الويدجت.
 */
class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val appContext = context.applicationContext
        when (intent?.action) {
            ReminderScheduler.ACTION_FIRE -> {
                val config = ReminderSettings.config(appContext)
                if (config.studyEnabled) {
                    postStudyReminderNow(appContext)
                }
                ReminderScheduler.rescheduleAll(appContext)
            }
            ReminderScheduler.ACTION_MISTAKES -> {
                val config = ReminderSettings.config(appContext)
                if (config.mistakesEnabled) {
                    val due = MistakesBank.stats(appContext).dueToday
                    if (due > 0) StudyNotifications.postMistakesDue(appContext, due)
                }
                ReminderScheduler.rescheduleAll(appContext)
            }
            ReminderScheduler.ACTION_QUESTION -> handleQuestionAlarm(appContext)
            ReminderScheduler.ACTION_WATER -> handleWaterAlarm(appContext)
            ReminderScheduler.ACTION_BEDTIME -> handleBedtimeAlarm(appContext)
            ReminderScheduler.ACTION_SNOOZE -> {
                // تأجيل المنبّه القوي: إعادة نشر تذكير الدراسة مرة
                // واحدة بنفس سطحه المختار، بلا مساس بالجدولة اليومية.
                val config = ReminderSettings.config(appContext)
                if (config.studyEnabled) {
                    postStudyReminderNow(appContext)
                }
            }
            ReminderScheduler.ACTION_MIDNIGHT -> handleMidnightAlarm(appContext)
            ReminderScheduler.ACTION_RAFIQ_SNOOZE -> handleRafiqSnooze(appContext, intent)
            ReminderScheduler.ACTION_RAFIQ_REPOST -> handleRafiqRepost(appContext, intent)
        }
    }

    /** نوع الرفيق المحمول بالبثّ، أو null عند قيمة مجهولة. */
    private fun rafiqKindOf(intent: Intent?): RafiqKind? =
        intent?.getStringExtra(ReminderScheduler.EXTRA_RAFIQ_KIND)
            ?.let { name -> RafiqKind.entries.firstOrNull { it.name == name } }

    /**
     * زر «ذكّرني بعد ساعة»: يلغي الإشعار الحالي فورًا ويزرع
     * منبّه إعادة نشر بعد ساعة للنوع نفسه.
     */
    private fun handleRafiqSnooze(appContext: Context, intent: Intent?) {
        val kind = rafiqKindOf(intent) ?: return
        StudyNotifications.cancelKind(appContext, kind)
        ReminderScheduler.scheduleRafiqSnoozeHour(appContext, kind)
    }

    /**
     * إعادة نشر المؤجَّل بعد ساعة بأرقام لحظتها الحالية. كل
     * مسار ينتهي بمنفذ نشر يمرّ ببوابة الرفيق، فالسقف والصمت
     * الليلي ومفتاح النوع تُحترم عند إعادة النشر لا عند التأجيل.
     */
    private fun handleRafiqRepost(appContext: Context, intent: Intent?) {
        val config = ReminderSettings.config(appContext)
        when (rafiqKindOf(intent)) {
            RafiqKind.STUDY_REMINDER -> {
                if (config.studyEnabled) postStudyReminderNow(appContext)
            }
            RafiqKind.MISTAKES_REVIEW -> {
                if (config.mistakesEnabled) {
                    val due = MistakesBank.stats(appContext).dueToday
                    if (due > 0) StudyNotifications.postMistakesDue(appContext, due)
                }
            }
            RafiqKind.DAILY_QUESTION -> handleQuestionAlarm(appContext)
            else -> Unit
        }
    }

    // Girls self-care (1.2.75): daily water reminder at the
    // student's chosen time.
    // 1.2.77: Girl mode only — an alarm planted before the mode
    // was turned off must not post (rescheduleAll cancels it,
    // this is the guard for the window before that runs).
    private fun handleWaterAlarm(appContext: Context) {
        val selfCare = sy.medpro.watani.ui.girls.SelfCareStore
        if (ReminderScheduler.isGirlMode(appContext) && selfCare.waterReminderEnabled(appContext)) {
            // 1.2.77: a dropped post is recorded, not silent —
            // the flag surfaces as an in-app «missed reminder»
            // banner later.
            if (!StudyNotifications.postWaterReminder(appContext)) {
                selfCare.recordMissedReminder(
                    appContext,
                    selfCare.MISSED_KIND_WATER,
                    LocalDate.now()
                )
            }
        }
        ReminderScheduler.rescheduleAll(appContext)
    }

    // Girls self-care (1.2.75): bedtime reminder at the bedtime
    // the student set.
    // 1.2.77: Girl mode only, same guard as water.
    private fun handleBedtimeAlarm(appContext: Context) {
        val selfCare = sy.medpro.watani.ui.girls.SelfCareStore
        if (ReminderScheduler.isGirlMode(appContext) && selfCare.bedtimeReminderEnabled(appContext)) {
            // 1.2.77: a dropped post is recorded, not silent —
            // same missed-reminder flag as water.
            if (!StudyNotifications.postBedtimeReminder(appContext)) {
                selfCare.recordMissedReminder(
                    appContext,
                    selfCare.MISSED_KIND_BEDTIME,
                    LocalDate.now()
                )
            }
        }
        ReminderScheduler.rescheduleAll(appContext)
    }

    private fun handleQuestionAlarm(appContext: Context) {
        // 1.2.31 crash hardening: pickToday sweeps, decrypts
        // and parses the downloaded banks (DailyChallengeSource
        // .loadPool) — seconds of IO on a big install. Running
        // it synchronously here put that whole sweep on the
        // broadcast MAIN thread (ANR / broadcast timeout, and
        // the process could be killed mid-post). The work now
        // runs async on IO under goAsync; rescheduling is in
        // the finally so tomorrow's alarm is planted even if
        // today's pick fails.
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val config = ReminderSettings.config(appContext)
                if (config.questionEnabled) {
                    val pick = DailyChallengeSource.pickToday(appContext)
                    if (pick != null) {
                        val (subject, question) = pick
                        val text = question.text?.takeIf { it.isNotBlank() }
                        if (text != null) {
                            StudyNotifications.postDailyQuestion(appContext, subject, text)
                        }
                    }
                }
            } catch (_: Exception) {
                // A failed pick loses today's question only —
                // never the process, never tomorrow's alarm.
            } finally {
                try {
                    ReminderScheduler.rescheduleAll(appContext)
                } catch (_: Exception) {
                }
                pending.finish()
            }
        }
    }


    private fun handleMidnightAlarm(appContext: Context) {
        // 1.2.31: widget rendering decodes/draws the photo
        // backgrounds per placed instance — real work that
        // does not belong on the broadcast main thread
        // either. Same goAsync + IO treatment.
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                Widgets.updateAll(appContext)
                StudyNotifications.refreshCountdownCard(appContext)
            } catch (_: Exception) {
            } finally {
                try {
                    ReminderScheduler.rescheduleAll(appContext)
                } catch (_: Exception) {
                }
                pending.finish()
            }
        }
    }


    private fun postStudyReminderNow(appContext: Context) {
        val snapshot = DailyGoalEngine.snapshot(appContext)
        StudyNotifications.postStudyReminderSmart(
            appContext,
            goal = snapshot.goal,
            doneToday = snapshot.doneToday,
            hasBank = snapshot.hasBank
        )
    }
}

/**
 * إعادة الجدولة بعد إقلاع الجهاز أو تحديث التطبيق — المنبّهات لا
 * تصمد وحدها عبر إعادة التشغيل، فهذا المستقبِل يعيد زرعها من
 * الإعدادات المحفوظة، ويحدّث الويدجت أيضًا.
 */
class BootRescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        when (intent?.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED -> {
                // 1.2.31: the widget render is the heavy part here
                // too (boot broadcasts have the tightest budget) —
                // async on IO under goAsync, like the midnight path.
                val appContext = context.applicationContext
                val pending = goAsync()
                CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                    try {
                        ReminderScheduler.rescheduleAll(appContext)
                        Widgets.updateAll(appContext)
                        StudyNotifications.refreshCountdownCard(appContext)
                    } catch (_: Exception) {
                    } finally {
                        pending.finish()
                    }
                }
            }
        }
    }
}
