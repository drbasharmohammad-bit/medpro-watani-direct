package sy.medpro.watani.notify

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import sy.medpro.watani.MainActivity
import sy.medpro.watani.R
import sy.medpro.watani.ui.notify.StudyAlarmActivity
import sy.medpro.watani.ui.widget.WidgetRouter

/**
 * The permission/channel/posting plumbing of [StudyNotifications]
 * (moved verbatim — batch 5.8): the publish gate, channel setup,
 * the single checked notify() point, the intent builders and the
 * plain + full-screen study-reminder posts. The channel and id
 * constants stay on [StudyNotifications].
 */
internal object StudyNotificationPlumbing {

    /** True when a posted notification can actually reach the student
     * (system-level notifications on + runtime permission on 13+). */
    fun canPost(context: Context): Boolean =
        NotificationManagerCompat.from(context.applicationContext).areNotificationsEnabled()

    /** بوابة النشر الكاملة: إشعارات مفعّلة من النظام + إذن التشغيل
     * الصريح على أندرويد 13+ (فحصان منفصلان بقدْر ما يتطلبه النظام). */
    internal fun canPostNow(context: Context): Boolean {
        val permissionOk = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                context.applicationContext, Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        return canPost(context) && permissionOk
    }

    /**
     * إذن «إشعارات ملء الشاشة» متاح فعليًا؟ قبل أندرويد 14 كان
     * يُمنح بالتصريح في المانيفست؛ من أندرويد 14 صار قرارًا بيد
     * الطالب من إعدادات النظام ويفحصه النظام هنا.
     */
    fun canUseFullScreenIntent(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return true
        val manager = context.applicationContext
            .getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        return manager.canUseFullScreenIntent()
    }

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.applicationContext
            .getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel(StudyNotifications.CHANNEL_REMINDERS, "تذكيرات الدراسة", NotificationManager.IMPORTANCE_DEFAULT)
        )
        manager.createNotificationChannel(
            NotificationChannel(StudyNotifications.CHANNEL_REVIEW, "مراجعة الأخطاء", NotificationManager.IMPORTANCE_DEFAULT)
        )
        manager.createNotificationChannel(
            NotificationChannel(StudyNotifications.CHANNEL_FOCUS, "مؤقت التركيز", NotificationManager.IMPORTANCE_DEFAULT)
        )
        manager.createNotificationChannel(
            NotificationChannel(StudyNotifications.CHANNEL_COUNTDOWN, "بطاقة العدّاد", NotificationManager.IMPORTANCE_LOW)
        )
        manager.createNotificationChannel(
            NotificationChannel(StudyNotifications.CHANNEL_FOCUS_LIVE, "جلسة التركيز الحية", NotificationManager.IMPORTANCE_LOW)
        )
        manager.createNotificationChannel(
            NotificationChannel(StudyNotifications.CHANNEL_ALARM, "منبّه الدراسة", NotificationManager.IMPORTANCE_HIGH)
        )
    }

    /**
     * نقطة النشر الوحيدة لكل إشعارات هذا الكائن: فحص الإذن الصريح
     * بنفس الدالة قبل notify() مباشرة (نمط 1.2.23 الذي كان يجتاز
     * فحص Lint — الفحص داخل دالة منفصلة مثل canPostNow لا يراه
     * كاشف MissingPermission). كل نداءات notify تمر من هنا حصرًا.
     */
    internal fun notifyChecked(context: Context, notificationId: Int, notification: Notification) {
        if (!canPost(context)) return
        // Explicit runtime-permission check before notify() (Android 13+):
        // areNotificationsEnabled() alone does not satisfy the platform's
        // permission contract if the grant state changes between the two.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context.applicationContext, Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) return
        NotificationManagerCompat.from(context.applicationContext).notify(notificationId, notification)
    }

    internal fun openAppIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        return PendingIntent.getActivity(
            context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /** قصديّة نشاط تحمل توجيهًا داخليًا (نفس عقد WidgetRouter الذي
     * تستهلكه MainActivity مرة واحدة بعد الدخول). */
    internal fun routedActivityIntent(context: Context, route: String, requestCode: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(WidgetRouter.EXTRA_ROUTE, route)
        }
        WidgetRouter.stampRoute(intent, context)
        return PendingIntent.getActivity(
            context, requestCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /** The single post point for the plain reminders (see the
     * [notifyChecked] gate above for the permission contract).
     *
     * 1.2.77: returns false instead of a silent return when the
     * system blocks posting — the caller then knows the
     * reminder was dropped and records it; the drop is also
     * written to logcat. */
    internal fun post(
        context: Context,
        channelId: String,
        notificationId: Int,
        title: String,
        body: String,
        snoozeKind: RafiqKind? = null
    ): Boolean {
        if (!canPostNow(context)) {
            Log.w("WataniNotify", "Notification dropped, cannot post now: $title")
            return false
        }
        ensureChannels(context)
        val builder = NotificationCompat.Builder(context.applicationContext, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(openAppIntent(context))
            .setAutoCancel(true)
        // زر «ذكّرني بعد ساعة» (رفيق ميد برو): يؤجل هذا النوع
        // ساعة ثم يعيد نشره عبر البوابة نفسها.
        if (snoozeKind != null) {
            builder.addAction(0, SNOOZE_LABEL, snoozeHourIntent(context, snoozeKind))
        }
        notifyChecked(context, notificationId, builder.build())
        return true
    }

    internal const val SNOOZE_LABEL: String = "ذكّرني بعد ساعة"

    private const val REQ_SNOOZE_BASE = 8110

    /**
     * قصديّة زر التأجيل ساعة: بثّ إلى [ReminderReceiver] يحمل
     * نوع الإشعار. رمز طلب مستقل لكل نوع — هوية PendingIntent
     * لا تشمل الـextras، فبدونه تندمج أزرار الأنواع كلها.
     */
    internal fun snoozeHourIntent(context: Context, kind: RafiqKind): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ReminderScheduler.ACTION_RAFIQ_SNOOZE
            putExtra(ReminderScheduler.EXTRA_RAFIQ_KIND, kind.name)
        }
        return PendingIntent.getBroadcast(
            context, REQ_SNOOZE_BASE + kind.ordinal, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    internal fun studyReminderBody(goal: Int, doneToday: Int, hasBank: Boolean): String = when {
        !hasBank -> "حان وقت جلسة دراستك اليومية. افتح التطبيق وتابع تحضيرك للامتحان الوطني."
        goal <= 0 -> "حان وقت دراستك اليومية — واصل مراجعتك وحافظ على إيقاعك."
        doneToday >= goal -> "أنجزت هدف اليوم كاملًا ($goal سؤالًا). تذكيرك اليومي: حافظ على هذا الإيقاع."
        else -> "هدف اليوم: $goal سؤالًا — أنجزت $doneToday حتى الآن. جلسة قصيرة الآن تُبقي خطتك على المسار."
    }

    /** إشعار عالٍ بملء الشاشة يفتح [StudyAlarmActivity] فوق القفل. */
    internal fun postStudyAlarmFullScreen(context: Context, goal: Int, doneToday: Int, hasBank: Boolean) {
        if (!canPostNow(context)) return
        ensureChannels(context)
        val body = studyReminderBody(goal, doneToday, hasBank)
        val alarmIntent = Intent(context.applicationContext, StudyAlarmActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val fullScreenPending = PendingIntent.getActivity(
            context, StudyNotifications.REQ_ALARM, alarmIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context.applicationContext, StudyNotifications.CHANNEL_ALARM)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("حان وقت الدراسة")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setFullScreenIntent(fullScreenPending, true)
            .setContentIntent(fullScreenPending)
            .addAction(0, SNOOZE_LABEL, snoozeHourIntent(context, RafiqKind.STUDY_REMINDER))
            .setAutoCancel(true)
            .build()
        notifyChecked(context, StudyNotifications.ID_STUDY, notification)
    }
}
