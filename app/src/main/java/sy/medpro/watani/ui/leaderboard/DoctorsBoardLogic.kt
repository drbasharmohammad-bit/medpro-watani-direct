@file:Suppress("TooManyFunctions")

package sy.medpro.watani.ui.leaderboard

import java.util.Locale

// 1.2.78 — لوحة «الطبيبات ضد الأطباء»: المنطق الخالص للّوحة
// (بلا Compose وبلا Android) حتى تُختبَر وحدويًا بلا محاكي.
// الأرقام هنا بأرقام غربية مع فواصل (12,480) كما في النماذج
// المعتمدة — لا تمرّ عبر CountdownDigits (الأرقام المشرقية).

/** قيم حقل الجنس كما يرسلها/يستقبلها الخادم. */
const val GENDER_FEMALE = "female"
const val GENDER_MALE = "male"

private const val SECONDS_PER_HOUR = 3600L
private const val SECONDS_PER_DAY = 86400L
internal const val PERCENT_TOTAL = 100
private const val ARABIC_DUAL_FEW_MIN = 3
private const val ARABIC_FEW_MAX = 10

/** حالة الجولة كما يرسلها الخادم. */
enum class DoctorsBoardStatus {
    IN_PROGRESS,
    FINAL,
    TIE
}

/** بيانات الجولة الأسبوعية بعد تحليل استجابة الخادم. */
data class DoctorsBoardData(
    val femalePoints: Int,
    val malePoints: Int,
    val femaleShare: Int,
    val maleShare: Int,
    val gap: Int,
    /** "female" أو "male" أو null عند التعادل. */
    val leader: String?,
    val status: DoctorsBoardStatus,
    val endsInSeconds: Long,
    val isPreviousWeek: Boolean,
    /** نتيجة الأسبوع الماضي النهائية، منفصلة عن الجولة الجارية (null من خادم قديم). */
    val previousWeek: DoctorsBoardPreviousWeek? = null
)

/** نتيجة الأسبوع المنتهي كما يرسلها الخادم في previousWeek. */
data class DoctorsBoardPreviousWeek(
    val femalePoints: Int,
    val malePoints: Int,
    val gap: Int,
    /** "female" أو "male" أو null عند التعادل. */
    val leader: String?,
    val status: DoctorsBoardStatus
)

/**
 * تحليل دفاعي لجسم GET /v1/board/weekly: كل حقل يُقرأ
 * بأمان مع قيم افتراضية؛ null إن لم يكن الجسم صالحًا
 * أو ok != true.
 *
 * بلا org.json هنا عمدًا: JSONObject صنف Android ويرمي
 * «Stub!» في اختبارات JVM الوحدوية (فشلت 4 اختبارات
 * parseDoctorsBoard في بناء 47962625384). التحليل عبر
 * Moshi المشترك (plainMoshi — محولات مدمجة فقط، بلا
 * انعكاس) فيبقى هذا الملف منطقًا خالصًا يُختبَر بلا محاكي.
 */
fun parseDoctorsBoard(body: String?): DoctorsBoardData? {
    val root = body?.takeIf { it.isNotBlank() }
        ?.let { runCatching { boardJsonAdapter.fromJson(it) }.getOrNull() }
        ?.takeIf { it["ok"].asBool(false) }
        ?: return null
    val femalePoints = root.nestedPoints("female")
    val malePoints = root.nestedPoints("male")
    val rawStatus = root["status"]?.toString() ?: "in_progress"
    val leaderRaw = root["leader"]?.toString()?.ifBlank { null }
    val gapRaw = root["gap"].asInt(-1)
    val gap = if (gapRaw >= 0) gapRaw else kotlin.math.abs(femalePoints - malePoints)
    val leader = when {
        femalePoints == malePoints -> null
        leaderRaw == GENDER_FEMALE || leaderRaw == GENDER_MALE -> leaderRaw
        femalePoints > malePoints -> GENDER_FEMALE
        else -> GENDER_MALE
    }
    val shares = computeShares(femalePoints, malePoints, root["femaleShare"].asInt(-1))
    return DoctorsBoardData(
        femalePoints = femalePoints,
        malePoints = malePoints,
        femaleShare = shares.first,
        maleShare = shares.second,
        gap = gap,
        leader = leader,
        status = boardStatusOf(rawStatus, femalePoints, malePoints),
        endsInSeconds = root["endsInSeconds"].asLong(0L),
        isPreviousWeek = root["isPreviousWeek"].asBool(false),
        previousWeek = parsePreviousWeek(root)
    )
}

/**
 * حالة الجولة من نص الخادم: "final" و"tie" حرفيًا، وكل شيء
 * آخر جولة جارية. النتيجة النهائية بنقطتين متساويتين تعادل
 * دفاعيًا حتى لو أرسل الخادم "final".
 */
fun boardStatusOf(rawStatus: String, femalePoints: Int, malePoints: Int): DoctorsBoardStatus {
    return when (rawStatus) {
        "tie" -> DoctorsBoardStatus.TIE
        "final" -> if (femalePoints == malePoints) DoctorsBoardStatus.TIE else DoctorsBoardStatus.FINAL
        else -> DoctorsBoardStatus.IN_PROGRESS
    }
}

/**
 * النسبتان المئويتان: نسبة الخادم إن أرسلها (0..100)، وإلا
 * تُحسبان من النقاط؛ بلا نقاط إطلاقًا 50/50.
 */
fun computeShares(femalePoints: Int, malePoints: Int, serverFemaleShare: Int): Pair<Int, Int> =
    when {
        serverFemaleShare in 0..PERCENT_TOTAL ->
            serverFemaleShare to (PERCENT_TOTAL - serverFemaleShare)
        femalePoints + malePoints <= 0 -> PERCENT_TOTAL / 2 to PERCENT_TOTAL / 2
        else -> {
            val total = femalePoints + malePoints
            val femaleShare = (femalePoints * PERCENT_TOTAL + total / 2) / total
            femaleShare to (PERCENT_TOTAL - femaleShare)
        }
    }

/** تنسيق النقاط بأرقام غربية مع فواصل الآلاف: 12480 ← "12,480". */
fun formatBoardPoints(points: Int): String = String.format(Locale.US, "%,d", points)

/** صيغة عربية سليمة للعدد مع الاسم: يوم/يومان/أيام/يومًا. */
private fun arabicCount(count: Long, one: String, two: String, few: String, many: String): String {
    return when (count) {
        1L -> one
        2L -> two
        in ARABIC_DUAL_FEW_MIN.toLong()..ARABIC_FEW_MAX.toLong() -> "$count $few"
        else -> "$count $many"
    }
}

/**
 * نص العد التنازلي من endsInSeconds (أيام + ساعات؛ «X ساعة»
 * فقط عند أقل من يوم؛ «تنتهي الجولة قريبًا» عند الصفر).
 */
fun formatBoardCountdown(endsInSeconds: Long): String {
    if (endsInSeconds <= 0L) return "تنتهي الجولة قريبًا"
    val days = endsInSeconds / SECONDS_PER_DAY
    val hours = (endsInSeconds % SECONDS_PER_DAY) / SECONDS_PER_HOUR
    val daysPart = if (days > 0) arabicCount(days, "يوم واحد", "يومان", "أيام", "يومًا") else null
    val hoursPart = if (hours > 0) arabicCount(hours, "ساعة واحدة", "ساعتان", "ساعات", "ساعة") else null
    return when {
        daysPart != null && hoursPart != null -> "تنتهي الجولة خلال $daysPart و $hoursPart"
        daysPart != null -> "تنتهي الجولة خلال $daysPart"
        hoursPart != null -> "تنتهي الجولة خلال $hoursPart"
        else -> "تنتهي الجولة قريبًا"
    }
}

/**
 * سطر الفارق أثناء الجولة فقط؛ null عند التعادل منتصف الأسبوع
 * (لا سطر فارق حينها).
 */
fun boardGapLine(data: DoctorsBoardData): String? {
    return if (data.status != DoctorsBoardStatus.IN_PROGRESS || data.gap <= 0 || data.leader == null) {
        null
    } else {
    val side = if (data.leader == GENDER_FEMALE) "الطبيبات" else "الأطباء"
    "الفارق الحالي: ${formatBoardPoints(data.gap)} نقطة لصالح $side"
    }
}

/**
 * عنوان النتيجة النهائية. عبارة الفوز بعد انتهاء الأسبوع فقط:
 * خادم قديم كان يرسل نتيجة الأسبوع الماضي طوال الأحد بصفة final،
 * فتُسمّى «الأسبوع الماضي» لا «هذا الأسبوع» (عيب 2026-12-13).
 */
fun boardResultTitle(data: DoctorsBoardData): String? {
    if (data.status != DoctorsBoardStatus.FINAL) return null
    val whenText = if (data.isPreviousWeek) "الأسبوع الماضي" else "هذا الأسبوع"
    return if (data.leader == GENDER_FEMALE) "فازت الطبيبات $whenText" else "فاز الأطباء $whenText"
}

/** سطر النتيجة النهائية تحت العنوان؛ لا «تبدأ الأحد» وقد بدأت فعلًا. */
fun boardResultSubtitle(data: DoctorsBoardData): String? {
    if (data.status != DoctorsBoardStatus.FINAL) return null
    val tail = if (data.isPreviousWeek) "بدأت الجولة الجديدة" else "الجولة القادمة تبدأ الأحد"
    return "بفارق ${formatBoardPoints(data.gap)} نقطة — $tail"
}

/**
 * سطر نتيجة الأسبوع الماضي تحت الجولة الجارية؛ null إن غابت
 * النتيجة أو كانت صفرًا بصفر (لا أسبوع ماضيًا فعليًا بعد).
 */
@Suppress("ReturnCount")
fun boardPreviousWeekLine(data: DoctorsBoardData): String? {
    val prev = data.previousWeek ?: return null
    if (prev.femalePoints <= 0 && prev.malePoints <= 0) return null
    return when {
        prev.status == DoctorsBoardStatus.TIE || prev.leader == null ->
            "نتيجة الأسبوع الماضي: تعادل"
        prev.leader == GENDER_FEMALE ->
            "نتيجة الأسبوع الماضي: فازت الطبيبات بفارق ${formatBoardPoints(prev.gap)} نقطة"
        else ->
            "نتيجة الأسبوع الماضي: فاز الأطباء بفارق ${formatBoardPoints(prev.gap)} نقطة"
    }
}

/** هل الفريق الفلاني هو الفائز (للتاج)؟ */
fun isBoardWinner(data: DoctorsBoardData, gender: String): Boolean {
    return data.status == DoctorsBoardStatus.FINAL && data.leader == gender
}
