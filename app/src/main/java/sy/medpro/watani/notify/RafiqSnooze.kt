package sy.medpro.watani.notify

import android.app.PendingIntent
import android.content.Context
import android.content.Intent

/** زر «ذكّرني بعد ساعة» لرفيق ميد برو. */
internal object RafiqSnooze {
    internal const val LABEL: String = "ذكّرني بعد ساعة"

    private const val REQ_SNOOZE_BASE = 8110

    /**
     * قصديّة زر التأجيل ساعة: بثّ إلى [ReminderReceiver] يحمل
     * نوع الإشعار. رمز طلب مستقل لكل نوع — هوية PendingIntent
     * لا تشمل الـextras، فبدونه تندمج أزرار الأنواع كلها.
     */
    internal fun hourIntent(context: Context, kind: RafiqKind): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ReminderScheduler.ACTION_RAFIQ_SNOOZE
            putExtra(ReminderScheduler.EXTRA_RAFIQ_KIND, kind.name)
        }
        return PendingIntent.getBroadcast(
            context, REQ_SNOOZE_BASE + kind.ordinal, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
