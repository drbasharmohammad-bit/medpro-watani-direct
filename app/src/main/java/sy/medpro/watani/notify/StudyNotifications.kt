package sy.medpro.watani.notify

import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import sy.medpro.watani.R
import sy.medpro.watani.data.CountdownCardMath
import sy.medpro.watani.data.DailyGoalEngine
import sy.medpro.watani.data.ExamDateText
import sy.medpro.watani.data.FullScreenAlarmMath
import sy.medpro.watani.data.ReminderSettings
import sy.medpro.watani.ui.widget.WidgetRouter

/**
 * قنوات ونشر إشعارات الدراسة المحلية (بناء 1.2.23).
 *
 * إشعارات نظام حقيقية مجدولة محليًا (تذكير الدراسة، مستحقّات بنك
 * الأخطاء، اكتمال جلسة التركيز) — منفصلة عن دفع FCM الخارجي
 * (WataniMessagingService) وعن أي قائمة داخل التطبيق. لا يُنشر أي
 * إشعار هنا ما لم تكن إشعارات التطبيق مفعّلة من النظام (إذن
 * POST_NOTIFICATIONS على أندرويد 13+).
 *
 * توسيع 1.2.30 (ميزات شاشة القفل): بطاقة عدّاد دائمة صامتة،
 * إشعار سؤال اليوم بربط عميق لشاشة التحدي، زر «ابدأ المراجعة»
 * بتنبيه الأخطاء بربط عميق لجلسة المراجعة، ومنبّه دراسة بملء
 * الشاشة يتراجع للإشعار العادي عند غياب إذنه.
 */
// 1.2.75: the 12 functions ARE the notifications API (channels,
// reminders, review, focus timer, countdown, alarm) - one
// object for the whole notification surface; splitting it would
// scatter one channel family across several objects.
@Suppress("TooManyFunctions")
object StudyNotifications {
    const val CHANNEL_REMINDERS = "watani_reminders"
    const val CHANNEL_REVIEW = "watani_review"
    const val CHANNEL_FOCUS = "watani_focus"
    const val CHANNEL_COUNTDOWN = "watani_countdown"
    const val CHANNEL_FOCUS_LIVE = "watani_focus_live"
    const val CHANNEL_ALARM = "watani_alarm"

    internal const val ID_STUDY = 4101
    private const val ID_MISTAKES = 4102
    private const val ID_FOCUS = 4103
    private const val ID_BREAK = 4104
    const val ID_FOCUS_LIVE = 4105
    private const val ID_COUNTDOWN = 4106
    private const val ID_QUESTION = 4107
    private const val ID_WATER = 4108
    private const val ID_BEDTIME = 4109

    private const val REQ_CHALLENGE = 8101
    private const val REQ_MISTAKES_REVIEW = 8102
    internal const val REQ_ALARM = 8103

    fun postStudyReminder(context: Context, goal: Int, doneToday: Int, hasBank: Boolean) {
        // بوابة الرفيق: سقف 3 باليوم + صمت ليلي + مفتاح النوع.
        // فحص إذن النظام أولًا حتى لا يستهلك إشعار محجوب حصّة.
        if (!StudyNotificationPlumbing.canPostNow(context)) return
        if (!RafiqGate.tryAcquire(context, RafiqKind.STUDY_REMINDER)) return
        StudyNotificationPlumbing.post(
            context,
            NotificationPost(
                CHANNEL_REMINDERS, ID_STUDY, "تذكير الدراسة اليومي",
                StudyNotificationPlumbing.studyReminderBody(goal, doneToday, hasBank),
                snoozeKind = RafiqKind.STUDY_REMINDER
            )
        )
    }

    /**
     * نشر تذكير الدراسة بالسطح الذي اختاره الطالب: صفحة منبّه
     * بملء الشاشة إن فعّل المنبّه القوي وكان إذنه متاحًا، وإلا
     * الإشعار العادي نفسه (قرار [FullScreenAlarmMath] الصافي).
     */
    fun postStudyReminderSmart(context: Context, goal: Int, doneToday: Int, hasBank: Boolean) {
        val config = ReminderSettings.config(context)
        if (FullScreenAlarmMath.useFullScreen(
                strongEnabled = config.strongAlarmEnabled,
                studyEnabled = config.studyEnabled,
                canUseFullScreenIntent = StudyNotificationPlumbing.canUseFullScreenIntent(context)
            )
        ) {
            // سطح ملء الشاشة يمرّ بالبوابة نفسها قبل نشره.
            if (!StudyNotificationPlumbing.canPostNow(context)) return
            if (!RafiqGate.tryAcquire(context, RafiqKind.STUDY_REMINDER)) return
            StudyNotificationPlumbing.postStudyAlarmFullScreen(context, goal, doneToday, hasBank)
        } else {
            postStudyReminder(context, goal, doneToday, hasBank)
        }
    }

    /**
     * تنبيه الأخطاء المستحقة (1.2.30): بوقته المستقل الآن، وبزر
     * «ابدأ المراجعة» — الزر والنقر على الإشعار معًا يفتحان
     * «أخطائي» ويبدآن جلسة المراجعة مباشرة عبر التوجيه.
     */
    fun postMistakesDue(context: Context, dueCount: Int) {
        if (dueCount <= 0 || !StudyNotificationPlumbing.canPostNow(context)) return
        if (!RafiqGate.tryAcquire(context, RafiqKind.MISTAKES_REVIEW)) return
        StudyNotificationPlumbing.ensureChannels(context)
        val body = "لديك $dueCount سؤالًا من بنك أخطائك حان وقت مراجعته. راجعه الآن قبل أن يتراكم."
        val reviewIntent = StudyNotificationPlumbing.routedActivityIntent(context, WidgetRouter.ROUTE_MISTAKES_REVIEW, REQ_MISTAKES_REVIEW)
        val notification = NotificationCompat.Builder(context.applicationContext, CHANNEL_REVIEW)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("مراجعة أخطاء مستحقة")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(reviewIntent)
            .addAction(0, "ابدأ المراجعة", reviewIntent)
            .addAction(
                0, RafiqSnooze.LABEL,
                RafiqSnooze.hourIntent(context, RafiqKind.MISTAKES_REVIEW)
            )
            .setAutoCancel(true)
            .build()
        StudyNotificationPlumbing.notifyChecked(context, ID_MISTAKES, notification)
    }

    /** سؤال اليوم صباحًا (1.2.30): نص السؤال ومادته، والنقر يفتح شاشة التحدي اليومي نفسها. */
    fun postDailyQuestion(context: Context, subject: String, questionText: String) {
        if (!StudyNotificationPlumbing.canPostNow(context)) return
        if (!RafiqGate.tryAcquire(context, RafiqKind.DAILY_QUESTION)) return
        StudyNotificationPlumbing.ensureChannels(context)
        val notification = NotificationCompat.Builder(context.applicationContext, CHANNEL_REMINDERS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("سؤال اليوم — $subject")
            .setContentText(questionText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(questionText))
            .setContentIntent(StudyNotificationPlumbing.routedActivityIntent(context, WidgetRouter.ROUTE_CHALLENGE, REQ_CHALLENGE))
            .addAction(
                0, RafiqSnooze.LABEL,
                RafiqSnooze.hourIntent(context, RafiqKind.DAILY_QUESTION)
            )
            .setAutoCancel(true)
            .build()
        StudyNotificationPlumbing.notifyChecked(context, ID_QUESTION, notification)
    }

    /** Girls self-care (1.2.75): daily water reminder at the
     * student's chosen time — a gentle nudge to drink.
     *
     * 1.2.77: returns whether the notification actually went
     * out, so the receiver can record a missed reminder when
     * the system drops it. */
    fun postWaterReminder(context: Context): Boolean {
        return StudyNotificationPlumbing.post(
            context,
            NotificationPost(
                CHANNEL_REMINDERS, ID_WATER, "تذكير شرب الماء",
                "حان وقت كوب ماء — جسمك وعقلك بيحتاجوه للتركيز. اشربي كوباً الآن."
            )
        )
    }

    /** Girls self-care (1.2.75): bedtime reminder at the
     * bedtime the student set — sleep is part of studying.
     *
     * 1.2.77: returns whether the notification actually went
     * out, like [postWaterReminder]. */
    fun postBedtimeReminder(context: Context): Boolean {
        return StudyNotificationPlumbing.post(
            context,
            NotificationPost(
                CHANNEL_REMINDERS, ID_BEDTIME, "موعد النوم",
                "حان موعد نومك — نوم كافي الليلة يعني تركيز أفضل بكرا. تصبحين على خير."
            )
        )
    }

    /**
     * بطاقة العدّاد الدائمة (1.2.30): إشعار مستمر صامت بقناة
     * منخفضة — عدّاد الامتحان وشريط تقدم هدف اليوم من لقطة
     * [DailyGoalEngine] نفسها التي تغذي الويدجت، فلا يختلفان أبدًا.
     */
    fun postCountdownCard(context: Context) {
        if (!StudyNotificationPlumbing.canPostNow(context)) return
        // البطاقة صامتة مستمرة: البوابة تفرض مفتاحها وحده، بلا
        // سقف يومي وبلا صمت ليلي (قرار موثّق في RafiqGate).
        if (!RafiqGate.tryAcquire(context, RafiqKind.COUNTDOWN_CARD)) return
        StudyNotificationPlumbing.ensureChannels(context)
        val snapshot = DailyGoalEngine.snapshot(context)
        val target = snapshot.examTargetMillis ?: DailyGoalEngine.defaultExamTargetMillis()
        val title = CountdownCardMath.titleFor(snapshot.daysLeft)
        val body = CountdownCardMath.bodyFor(
            goal = snapshot.goal,
            doneToday = snapshot.doneToday,
            hasBank = snapshot.hasBank,
            examDateText = ExamDateText.formatMillis(target)
        )
        val builder = NotificationCompat.Builder(context.applicationContext, CHANNEL_COUNTDOWN)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(StudyNotificationPlumbing.openAppIntent(context))
            .setOngoing(true)
            .setAutoCancel(false)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
        if (snapshot.goal > 0) {
            builder.setProgress(snapshot.goal, snapshot.doneToday.coerceIn(0, snapshot.goal), false)
        }
        StudyNotificationPlumbing.notifyChecked(context, ID_COUNTDOWN, builder.build())
    }

    fun cancelCountdownCard(context: Context) {
        NotificationManagerCompat.from(context.applicationContext).cancel(ID_COUNTDOWN)
    }

    /** تحديث البطاقة من الإعدادات الحالية: تُنشر إن كانت مفعّلة وتُلغى إن عُطّلت. */
    fun refreshCountdownCard(context: Context) {
        if (ReminderSettings.config(context).countdownCardEnabled) {
            postCountdownCard(context)
        } else {
            cancelCountdownCard(context)
        }
    }

    /** إزالة إشعار تذكير الدراسة (تستدعيه صفحة المنبّه بملء الشاشة عند أي زر فيها). */
    fun dismissStudyReminder(context: Context) {
        NotificationManagerCompat.from(context.applicationContext).cancel(ID_STUDY)
    }

    fun postFocusDone(context: Context, subject: String?) {
        // انتهاء التركيز نتيجة فعل الطالب: مفتاحه وحده يوقفه،
        // لا الصمت الليلي ولا السقف (قرار موثّق في RafiqGate).
        if (!StudyNotificationPlumbing.canPostNow(context)) return
        if (!RafiqGate.tryAcquire(context, RafiqKind.FOCUS_DONE)) return
        val subjectPart = subject?.takeIf { it.isNotBlank() }?.let { " في $it" } ?: ""
        StudyNotificationPlumbing.post(
            context,
            NotificationPost(
                CHANNEL_FOCUS, ID_FOCUS, "اكتملت جلسة التركيز",
                "أحسنت — أنهيت جلسة تركيز كاملة$subjectPart. خذ استراحتك، ثم تابع حين تكون جاهزًا."
            )
        )
    }

    fun postBreakDone(context: Context) {
        if (!StudyNotificationPlumbing.canPostNow(context)) return
        if (!RafiqGate.tryAcquire(context, RafiqKind.FOCUS_DONE)) return
        StudyNotificationPlumbing.post(
            context,
            NotificationPost(
                CHANNEL_FOCUS, ID_BREAK, "انتهت الاستراحة",
                "استراحتك انتهت. إن أردت، ابدأ جلسة تركيز جديدة من مؤقت التركيز."
            )
        )
    }

    /** معرّف إشعار النوع — زر التأجيل يلغي الإشعار الحالي به. */
    internal fun notificationIdFor(kind: RafiqKind): Int = when (kind) {
        RafiqKind.DAILY_QUESTION -> ID_QUESTION
        RafiqKind.MISTAKES_REVIEW -> ID_MISTAKES
        RafiqKind.STUDY_REMINDER -> ID_STUDY
        RafiqKind.COUNTDOWN_CARD -> ID_COUNTDOWN
        RafiqKind.FOCUS_DONE -> ID_FOCUS
    }

    /** إلغاء إشعار نوع بعينه (ضغطة «ذكّرني بعد ساعة»). */
    fun cancelKind(context: Context, kind: RafiqKind) {
        NotificationManagerCompat.from(context.applicationContext)
            .cancel(notificationIdFor(kind))
    }
}
