package sy.medpro.watani.data

/**
 * أرقام حقيقية فقط (أمر المالك 2026-12-23): لا نسبة وهمية ولا
 * مؤقت وهمي بأي شاشة.
 *
 * قاعدة التحميل: الكسر أثناء النقل/التحقق/التثبيت لا يبلغ 1
 * أبداً — سقفه [DOWNLOAD_IN_PROGRESS_CAP] (99٪). الـ100٪ لا
 * تظهر إلا بعد اكتمال التحميل فعلياً (تحقق + تثبيت)، وعندها
 * يرسل مسار التحميل 1f صراحة. قبل هذا الإصلاح كان العداد يبلغ
 * 100٪ عند آخر بايت ثم يفشل التحقق فلا يثبت شيء — وهي شكوى
 * المالك بعينها.
 *
 * قاعدة المؤقت: الثواني تُحسب من ساعة رتيبة (elapsedRealtime)
 * لا بعدّ نبضات delay، فلا انحراف متراكم ولا عدّ لزمن الخلفية.
 */

/** سقف كسر التحميل قبل الاكتمال المؤكد: 99٪ لا 100٪. */
const val DOWNLOAD_IN_PROGRESS_CAP: Float = 0.99f

private const val PERCENT_WHOLE: Int = 100
private const val MILLIS_PER_SECOND: Long = 1000L

/**
 * كسر تحميل حقيقي من بايتات منقولة فعلاً على الحجم الكلي
 * الحقيقي، محصوراً بسقف ما قبل الاكتمال. حجم كلي مجهول
 * (<= 0) يعيد 0 — لا مقام وهمي (كان قسم الأسئلة يستخدم
 * مقاماً 1 عند جهل الحجم فيقفز العداد إلى 100٪ فوراً).
 */
fun downloadFraction(doneBytes: Long, totalBytes: Long): Float {
    if (totalBytes <= 0L) return 0f
    val done = doneBytes.coerceIn(0L, totalBytes)
    return (done.toFloat() / totalBytes.toFloat())
        .coerceIn(0f, DOWNLOAD_IN_PROGRESS_CAP)
}

/**
 * نسبة مئوية صحيحة للعرض: أرضية الكسر الحقيقي، ولا 100 إلا
 * لكسر 1f الذي لا يُرسل إلا بعد الاكتمال المؤكد.
 */
fun downloadPercent(fraction: Float): Int {
    if (fraction >= 1f) return PERCENT_WHOLE
    return (fraction.coerceIn(0f, DOWNLOAD_IN_PROGRESS_CAP) * PERCENT_WHOLE).toInt()
        .coerceIn(0, PERCENT_WHOLE - 1)
}

/**
 * كسر تحميل ملفين معاً (المادة وتوأم سنواتها) موزوناً
 * بالبايتات الحقيقية لكل ملف، لا نصفاً ونصفاً بصرف النظر عن
 * الحجم. كسرا الملفين مدخلان محصوران أصلاً بسقف ما قبل
 * الاكتمال، والنتيجة محصورة به أيضاً حتى يكتمل التثبيتان.
 * حجم مجهول لأحدهما: يُوزن بالمعروف وحده إن وُجد، وإلا
 * متوسط الكسرين — مع بقاء السقف.
 */
fun pairDownloadFraction(
    firstFraction: Float,
    firstBytes: Long?,
    secondFraction: Float,
    secondBytes: Long?
): Float {
    val first = firstFraction.coerceIn(0f, DOWNLOAD_IN_PROGRESS_CAP)
    val second = secondFraction.coerceIn(0f, DOWNLOAD_IN_PROGRESS_CAP)
    val firstWeight = (firstBytes ?: 0L).coerceAtLeast(0L)
    val secondWeight = (secondBytes ?: 0L).coerceAtLeast(0L)
    val totalWeight = firstWeight + secondWeight
    val weighted = if (totalWeight > 0L) {
        (first * firstWeight + second * secondWeight) / totalWeight.toFloat()
    } else {
        (first + second) / 2f
    }
    return weighted.coerceIn(0f, DOWNLOAD_IN_PROGRESS_CAP)
}

/**
 * ساعة سؤال حقيقية: زمن منقضٍ متراكم من مقاطع تشغيل على ساعة
 * رتيبة. الإيقاف (خروج التطبيق للخلفية) يجمّد التراكم،
 * والاستئناف يكمل من حيث وقف — زمن الخلفية لا يُحتسب زمن حل.
 * كل الدوال تأخذ «الآن» من المستدعي (SystemClock.elapsedRealtime)
 * فتُختبر وحدوياً بلا جهاز.
 */
class QuestionTimerClock {
    private var accumulatedMs: Long = 0L
    private var segmentStartMs: Long? = null

    val isRunning: Boolean get() = segmentStartMs != null

    /** بدء من الصفر (سؤال جديد) — جارٍ أو متوقف بحسب [running]. */
    fun reset(nowMs: Long, running: Boolean) {
        accumulatedMs = 0L
        segmentStartMs = if (running) nowMs else null
    }

    /** استئناف العدّ إن كان متوقفاً. */
    fun resume(nowMs: Long) {
        if (segmentStartMs == null) segmentStartMs = nowMs
    }

    /** تجميد العدّ وضمّ المقطع الجاري إلى المتراكم. */
    fun pause(nowMs: Long) {
        val start = segmentStartMs ?: return
        accumulatedMs += (nowMs - start).coerceAtLeast(0L)
        segmentStartMs = null
    }

    /** الزمن المنقضي الكلي بالميلي ثانية حتى [nowMs]. */
    fun elapsedMs(nowMs: Long): Long {
        val start = segmentStartMs ?: return accumulatedMs
        return accumulatedMs + (nowMs - start).coerceAtLeast(0L)
    }

    /**
     * ثوانٍ كاملة منقضية فعلاً (أرضية): إجابة قبل إتمام ثانية
     * تسجل 0 لا 1 وهمية.
     */
    fun elapsedSeconds(nowMs: Long): Int =
        (elapsedMs(nowMs) / MILLIS_PER_SECOND).toInt().coerceAtLeast(0)
}

/**
 * ثوانٍ متبقية حتى موعد نهائي على ساعة رتيبة، بسقف رياضي:
 * تبقى الثواني المعروضة كاملة حتى تنقضي فعلاً، وتصل صفراً
 * عند الموعد تماماً — بلا انحراف عدّ النبضات.
 */
fun remainingSecondsUntil(deadlineMs: Long, nowMs: Long): Int {
    val leftMs = deadlineMs - nowMs
    if (leftMs <= 0L) return 0
    return ((leftMs + MILLIS_PER_SECOND - 1L) / MILLIS_PER_SECOND).toInt()
}
