package sy.medpro.watani.notify

import android.content.Context

/** Local content-update notification: posted once per manifest
 * version + group + changed set. The in-app «حمّل الجديد»
 * button remains the action; this only alerts. */
object ContentUpdateNotifications {
    private const val PREFS = "watani_content_update_notified"
    private const val KEY = "last_key"
    private const val ID = 7106

    fun notifyOnce(
        context: Context,
        manifestVersion: String?,
        groupLabel: String,
        changedCount: Int,
        changedKey: String
    ) {
        if (changedCount <= 0) return
        val key = "${manifestVersion.orEmpty()}|$groupLabel|$changedKey"
        val prefs = context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getString(KEY, null) == key) return
        val posted = StudyNotificationPlumbing.post(
            context,
            NotificationPost(
                StudyNotifications.CHANNEL_REMINDERS, ID, "وصل تحديث جديد",
                "في $groupLabel $changedCount ملفاً محدّثاً جاهزاً. افتح التطبيق واضغط «حمّل الجديد» فوق القسم."
            )
        )
        if (posted) prefs.edit().putString(KEY, key).apply()
    }
}
