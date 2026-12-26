package sy.medpro.watani.notify

import android.content.Context
import java.time.Instant
import java.time.ZoneId
import sy.medpro.watani.data.ReminderConfig
import sy.medpro.watani.data.ReminderSettings

/**
 * بوابة «رفيق ميد برو» الموحدة للإشعارات: كل إشعار رفيق يمرّ من
 * هنا قبل نشره، فتُفرض ثلاثة حدود بمكان واحد بدل بعثرتها على
 * كل منفذ نشر:
 *
 * 1) سقف يومي: 3 إشعارات رفيق منبّهة باليوم كحد أقصى (عدّاد
 *    بتاريخ اليوم في SharedPreferences، يتصفّر بتغيّر التاريخ).
 * 2) أوقات صامتة ليلية: افتراضيًا 23:00–07:00 (يعبر منتصف
 *    الليل)، يضبطها الطالب من إعدادات الإشعارات.
 * 3) مفتاح إيقاف لكل نوع من إعدادات الإشعارات نفسها (المفاتيح
 *    الموجودة أصلًا: سؤال اليوم، مراجعة الأخطاء، تذكير
 *    المذاكرة، بطاقة العدّاد — ومفتاح انتهاء التركيز الجديد).
 *
 * قراران موثّقان عمدًا:
 * - بطاقة العدّاد الدائمة صامتة مستمرة (لا تنبيه ولا صوت)،
 *   فلا تُحسب بالسقف اليومي ولا تحجبها الأوقات الصامتة؛ لها
 *   مفتاحها وحده.
 * - انتهاء التركيز (والاستراحة) نتيجة فعل الطالب نفسه الذي
 *   بدأ الجلسة، فلا تحجبه الأوقات الصامتة ولا يُحسب بالسقف —
 *   حجبُه يعني ضياع إشارة انتهاء جلسة بدأها بنفسه. مفتاحه
 *   وحده يوقفه.
 *
 * إشعارات العناية الذاتية (الماء/النوم) ليست من أنواع الرفيق
 * هنا: لها مفاتيحها وأوقاتها الخاصة وتبقى كما هي.
 */

/** أنواع إشعارات الرفيق الخاضعة للبوابة. */
enum class RafiqKind {
    DAILY_QUESTION,
    MISTAKES_REVIEW,
    STUDY_REMINDER,
    COUNTDOWN_CARD,
    FOCUS_DONE
}

/** قرار البوابة الصافي — سبب الحجب صريح لأجل الاختبار والتوثيق. */
enum class RafiqDecision {
    ALLOW,
    BLOCK_DISABLED,
    BLOCK_QUIET,
    BLOCK_CAP
}

/**
 * منطق البوابة الصافي (بلا أندرويد — يُختبر وحدويًا): السقف،
 * الصمت الليلي العابر لمنتصف الليل، والتأجيل ساعة.
 */
object RafiqGateMath {

    /** سقف إشعارات الرفيق المنبّهة باليوم الواحد. */
    const val DAILY_CAP: Int = 3

    const val DEFAULT_QUIET_START_HOUR: Int = 23
    const val DEFAULT_QUIET_END_HOUR: Int = 7

    const val MINUTES_PER_HOUR: Int = 60
    const val MINUTES_PER_DAY: Int = 24 * MINUTES_PER_HOUR

    /** تأجيل «ذكّرني بعد ساعة»: ساعة كاملة بالملي ثانية. */
    const val SNOOZE_HOUR_MS: Long = 60L * 60L * 1000L

    /** الأنواع المنبّهة التي تُحسب بالسقف وتحجبها الأوقات الصامتة. */
    fun countsTowardCap(kind: RafiqKind): Boolean = when (kind) {
        RafiqKind.DAILY_QUESTION,
        RafiqKind.MISTAKES_REVIEW,
        RafiqKind.STUDY_REMINDER -> true
        RafiqKind.COUNTDOWN_CARD,
        RafiqKind.FOCUS_DONE -> false
    }

    /**
     * هل [minuteOfDay] داخل النافذة الصامتة [startMinute, endMinute)؟
     * النافذة تعبر منتصف الليل حين تكون البداية بعد النهاية
     * (23:00–07:00). بداية تساوي النهاية تعني «لا صمت» — هكذا
     * يعطّل الطالب النافذة إن أراد.
     */
    fun isQuietMinute(minuteOfDay: Int, startMinute: Int, endMinute: Int): Boolean {
        val minute = minuteOfDay.mod(MINUTES_PER_DAY)
        val start = startMinute.mod(MINUTES_PER_DAY)
        val end = endMinute.mod(MINUTES_PER_DAY)
        return when {
            start == end -> false
            start < end -> minute in start until end
            else -> minute >= start || minute < end
        }
    }

    /**
     * قرار النشر: المفتاح المطفأ يحجب كل نوع؛ البطاقة الدائمة
     * وانتهاء التركيز معفيّان من الصمت والسقف (قرار موثّق
     * بأعلى الملف)؛ الباقي يحجبه الصمت أولًا ثم السقف.
     */
    fun decide(
        kind: RafiqKind,
        enabled: Boolean,
        quietNow: Boolean,
        postedToday: Int
    ): RafiqDecision = when {
        !enabled -> RafiqDecision.BLOCK_DISABLED
        !countsTowardCap(kind) -> RafiqDecision.ALLOW
        quietNow -> RafiqDecision.BLOCK_QUIET
        postedToday >= DAILY_CAP -> RafiqDecision.BLOCK_CAP
        else -> RafiqDecision.ALLOW
    }

    /** موعد إعادة نشر المؤجَّل: بعد ساعة من لحظة الضغط. */
    fun snoozeTriggerMillis(nowMillis: Long): Long = nowMillis + SNOOZE_HOUR_MS
}

/**
 * البوابة العاملة: تقرأ مفاتيح الأنواع والأوقات الصامتة من
 * [ReminderSettings]، وتدير عدّاد اليوم. [tryAcquire] هي نقطة
 * العبور الوحيدة: عند السماح لنوع منبّه يُحسب الإشعار بالسقف
 * فورًا، فلا يتجاوز نشران متزامنان السقف. لذلك يستدعيها منفذ
 * النشر بعد التأكد أن الإشعارات مفعّلة من النظام أصلًا، حتى
 * لا يستهلك إشعار محجوب من النظام حصّة من السقف.
 */
object RafiqGate {

    private const val PREFS_NAME = "watani_rafiq_gate"
    private const val KEY_POSTED_DATE = "posted_date"
    private const val KEY_POSTED_COUNT = "posted_count"

    private val lock = Any()

    /** مفتاح النوع من إعدادات الإشعارات (الموجود يُربط ولا يُكرَّر). */
    fun isEnabled(config: ReminderConfig, kind: RafiqKind): Boolean = when (kind) {
        RafiqKind.DAILY_QUESTION -> config.questionEnabled
        RafiqKind.MISTAKES_REVIEW -> config.mistakesEnabled
        RafiqKind.STUDY_REMINDER -> config.studyEnabled
        RafiqKind.COUNTDOWN_CARD -> config.countdownCardEnabled
        RafiqKind.FOCUS_DONE -> config.focusDoneEnabled
    }

    /**
     * محاولة عبور البوابة لنشر إشعار من [kind] الآن. عند السماح
     * لنوع منبّه يُزاد عدّاد اليوم؛ عند الحجب لا يتغيّر شيء.
     */
    fun tryAcquire(
        context: Context,
        kind: RafiqKind,
        nowMillis: Long = System.currentTimeMillis(),
        zone: ZoneId = ZoneId.systemDefault()
    ): Boolean = synchronized(lock) {
        val config = ReminderSettings.config(context)
        val local = Instant.ofEpochMilli(nowMillis).atZone(zone)
        val minuteOfDay = local.hour * RafiqGateMath.MINUTES_PER_HOUR + local.minute
        val quietNow = RafiqGateMath.isQuietMinute(
            minuteOfDay,
            config.quietStartHour * RafiqGateMath.MINUTES_PER_HOUR,
            config.quietEndHour * RafiqGateMath.MINUTES_PER_HOUR
        )
        val today = local.toLocalDate().toString()
        val postedToday = postedTodayLocked(context, today)
        val decision = RafiqGateMath.decide(
            kind = kind,
            enabled = isEnabled(config, kind),
            quietNow = quietNow,
            postedToday = postedToday
        )
        if (decision == RafiqDecision.ALLOW && RafiqGateMath.countsTowardCap(kind)) {
            recordPostLocked(context, today, postedToday + 1)
        }
        decision == RafiqDecision.ALLOW
    }

    /** عدّاد اليوم المحفوظ؛ تاريخ مختلف يعني يومًا جديدًا وعدّادًا صفريًا. */
    private fun postedTodayLocked(context: Context, today: String): Int {
        val prefs = prefs(context)
        return if (prefs.getString(KEY_POSTED_DATE, null) == today) {
            prefs.getInt(KEY_POSTED_COUNT, 0).coerceAtLeast(0)
        } else {
            0
        }
    }

    private fun recordPostLocked(context: Context, today: String, count: Int) {
        prefs(context).edit()
            .putString(KEY_POSTED_DATE, today)
            .putInt(KEY_POSTED_COUNT, count)
            .apply()
    }

    private fun prefs(context: Context) = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
