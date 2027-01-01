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

    /** استعادة زمن محفوظ (جلسة/سؤال جزئي) ثم إكمال العدّ منه. */
    fun restore(savedMs: Long, nowMs: Long, running: Boolean) {
        accumulatedMs = savedMs.coerceAtLeast(0L)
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

/** بطاقة سؤال ظاهرة: موضعها وحجمها بالبكسل داخل نافذة العرض. */
data class VisibleQuestionSpan(
    val questionIndex: Int,
    val offsetPx: Int,
    val sizePx: Int
) {
    val centerPx: Int get() = offsetPx + sizePx / 2
}

/**
 * حسابات مؤقت الجلسة (1.2.114، شكوى المالك بصورة: الوقت 16ث
 * والسرعة 11ث والمنجز 2/14): «وقت الجلسة» عدّاد تصاعدي ثابت
 * لا يرجع أبداً، و«متوسط السؤال» من أزمنة الأسئلة المجابة فقط —
 * المؤقت الجاري للسؤال الحالي وزمن قراءة الشرح لا يدخلان البسط،
 * فلا يصعد المتوسط ثم يهبط مع كل إجابة كما كان.
 */
object QuizTimingMath {

    private const val SECONDS_PER_MINUTE = 60
    private const val MINUTES_PER_HOUR = 60

    /**
     * متوسط زمن السؤال المجاب (تقريب لأقرب ثانية)، أو null حين
     * لا أزمنة محفوظة لمجاب بعد — العرض عندها شرطة لا صفر وهمي.
     * [answeredTimes] أزمنة المجاب وحده؛ الجاري لا يُمرَّر أصلاً.
     */
    fun averageSeconds(answeredTimes: Collection<Int>): Int? {
        val times = answeredTimes.filter { it >= 0 }
        if (times.isEmpty()) return null
        return (times.sum() + times.size / 2) / times.size
    }

    /**
     * 1.2.117 (شكوى المالك: زمن كل سؤال لا يعمل والمتوسط خطأ):
     * السؤال الفعّال هو غير المجاب الأكثر ظهوراً على الشاشة،
     * لا أول عنصر ظاهر في القائمة. كان التفعيل بأول عنصر فقط:
     * الطالب يمرّر حتى يظهر سؤاله كاملاً تحت سؤال مجاب ما زال
     * طرفه ظاهراً أعلى القائمة، فيبقى «الفعّال» فارغاً ويُسجَّل
     * زمن إجابته صفراً، فينهار المتوسط. هنا: أكبر مساحة ظاهرة
     * فعلياً من البطاقة داخل نافذة العرض، وعند التساوي الأقرب
     * لمركز الشاشة. كل الظاهر مجاب = لا فعّال (قراءة شرح).
     * [currentActive] يُبقى ما دام ظاهراً ولم يتفوق عليه غيره
     * بأكثر من ربع الشاشة، فلا يتنقّل المؤقت مع كل اهتزاز تمرير
     * ولا تضيع كسور الثانية عند كل تبديل.
     */
    @Suppress("ReturnCount") // فروع حالة المؤقت: لا ظاهر/شرح/ثبات/أفضل
    fun pickActiveQuestion(
        visible: List<VisibleQuestionSpan>,
        viewportHeightPx: Int,
        answered: Set<Int>,
        currentActive: Int?,
        lastAnswered: Int? = null
    ): Int? {
        if (viewportHeightPx <= 0) return currentActive
        val scored = visible
            .filter { it.questionIndex !in answered }
            .map { span ->
                val top = maxOf(span.offsetPx, 0)
                val bottom = minOf(span.offsetPx + span.sizePx, viewportHeightPx)
                span to (bottom - top).coerceAtLeast(0)
            }
            .filter { it.second > 0 }
        if (scored.isEmpty()) return null
        // ما دام شرح آخر مجاب هو الأكثر ظهوراً فالطالب يقرأه:
        // لا فعّال، فلا يُنسب زمن الشرح للسؤال التالي. عند
        // التمرير حتى يتفوق التالي ظهوراً يبدأ مؤقته.
        val lastAnsweredVisible = visible
            .firstOrNull { it.questionIndex == lastAnswered }
            ?.let { span ->
                (minOf(span.offsetPx + span.sizePx, viewportHeightPx) -
                    maxOf(span.offsetPx, 0)).coerceAtLeast(0)
            } ?: 0
        if (lastAnsweredVisible > scored.maxOf { it.second }) return null
        val best = scored.maxWithOrNull(
            compareBy<Pair<VisibleQuestionSpan, Int>> { it.second }
                .thenBy { -kotlin.math.abs(it.first.centerPx - viewportHeightPx / 2) }
                .thenBy { -it.first.offsetPx }
        ) ?: return null
        val current = scored.firstOrNull { it.first.questionIndex == currentActive }
        if (current != null &&
            best.second - current.second <= viewportHeightPx / HYSTERESIS_DIVISOR
        ) {
            return currentActive
        }
        return best.first.questionIndex
    }

    private const val HYSTERESIS_DIVISOR = 4

    /**
     * زمن إجابة سؤال لحظة لمسه: جاريه إن كان الفعّال، وإلا
     * جزئيه المحفوظ. إن لمس الطالب سؤالاً ظاهراً غير الفعّال
     * بلا جزئي والمؤقت يجري على غيره، فالزمن الجاري كان زمن
     * حلّه هو فعلياً (الطالب يحلّ ما يلمسه) فيُنسب إليه بدل
     * تسجيل صفر كاذب كان يفسد زمن السؤال والمتوسط معاً.
     */
    fun answerSeconds(
        index: Int,
        activeIndex: Int?,
        activeRunningSeconds: Int,
        partialSeconds: Int
    ): Int = when {
        index == activeIndex -> activeRunningSeconds.coerceAtLeast(0)
        partialSeconds > 0 -> partialSeconds
        // النسب فقط والمؤقت يجري على سؤال آخر؛ لا فعّال يعني
        // الساعة واقفة على زمن سابق لا يُعاد حسابه.
        activeIndex != null -> activeRunningSeconds.coerceAtLeast(0)
        else -> 0
    }

    /** وقت الجلسة كما يُعرض: دقائق:ثوانٍ، وساعات عند بلوغها. */
    fun formatSession(totalSeconds: Int): String {
        val safe = totalSeconds.coerceAtLeast(0)
        val seconds = safe % SECONDS_PER_MINUTE
        val minutes = (safe / SECONDS_PER_MINUTE) % MINUTES_PER_HOUR
        val hours = safe / (SECONDS_PER_MINUTE * MINUTES_PER_HOUR)
        return if (hours > 0) {
            "%d:%02d:%02d".format(java.util.Locale.ROOT, hours, minutes, seconds)
        } else {
            "%d:%02d".format(java.util.Locale.ROOT, minutes, seconds)
        }
    }
}
