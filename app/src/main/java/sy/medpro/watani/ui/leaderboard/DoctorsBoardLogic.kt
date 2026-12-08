package sy.medpro.watani.ui.leaderboard

import org.json.JSONObject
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
private const val PERCENT_TOTAL = 100
private const val ARABIC_DUAL_FEW_MIN = 3
private const val ARABIC_FEW_MAX = 10
private const val ARABIC_MANY_MIN = 11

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
    val isPreviousWeek: Boolean
)

/**
 * تحليل دفاعي لجسم GET /v1/board/weekly: كل حقل عبر
 * optInt/optString بقيم افتراضية؛ null إن لم يكن الجسم صالحًا
 * أو ok != true.
 */
fun parseDoctorsBoard(body: String?): DoctorsBoardData? {
    if (body.isNullOrBlank()) return null
    val root = runCatching { JSONObject(body) }.getOrNull() ?: return null
    if (!root.optBoolean("ok", false)) return null
    val femalePoints = root.optJSONObject("female")?.optInt("points", 0) ?: 0
    val malePoints = root.optJSONObject("male")?.optInt("points", 0) ?: 0
    val rawStatus = root.optString("status", "in_progress")
    val leaderRaw = root.optString("leader", "").ifBlank { null }
    val gapRaw = root.optInt("gap", -1)
    val gap = if (gapRaw >= 0) gapRaw else kotlin.math.abs(femalePoints - malePoints)
    val leader = when {
        femalePoints == malePoints -> null
        leaderRaw == GENDER_FEMALE || leaderRaw == GENDER_MALE -> leaderRaw
        femalePoints > malePoints -> GENDER_FEMALE
        else -> GENDER_MALE
    }
    val shares = computeShares(femalePoints, malePoints, root.optInt("femaleShare", -1))
    return DoctorsBoardData(
        femalePoints = femalePoints,
        malePoints = malePoints,
        femaleShare = shares.first,
        maleShare = shares.second,
        gap = gap,
        leader = leader,
        status = boardStatusOf(rawStatus, femalePoints, malePoints),
        endsInSeconds = root.optLong("endsInSeconds", 0L),
        isPreviousWeek = root.optBoolean("isPreviousWeek", false)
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
fun computeShares(femalePoints: Int, malePoints: Int, serverFemaleShare: Int): Pair<Int, Int> {
    if (serverFemaleShare in 0..PERCENT_TOTAL) {
        return serverFemaleShare to (PERCENT_TOTAL - serverFemaleShare)
    }
    val total = femalePoints + malePoints
    if (total <= 0) return PERCENT_TOTAL / 2 to PERCENT_TOTAL / 2
    val femaleShare = (femalePoints * PERCENT_TOTAL + total / 2) / total
    return femaleShare to (PERCENT_TOTAL - femaleShare)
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
    if (data.status != DoctorsBoardStatus.IN_PROGRESS) return null
    if (data.gap <= 0 || data.leader == null) return null
    val side = if (data.leader == GENDER_FEMALE) "الطبيبات" else "الأطباء"
    return "الفارق الحالي: ${formatBoardPoints(data.gap)} نقطة لصالح $side"
}

/** عنوان النتيجة النهائية: «فازت الطبيبات هذا الأسبوع» / «فاز الأطباء هذا الأسبوع». */
fun boardResultTitle(data: DoctorsBoardData): String? {
    if (data.status != DoctorsBoardStatus.FINAL) return null
    return if (data.leader == GENDER_FEMALE) "فازت الطبيبات هذا الأسبوع" else "فاز الأطباء هذا الأسبوع"
}

/** سطر النتيجة النهائية تحت العنوان. */
fun boardResultSubtitle(data: DoctorsBoardData): String? {
    if (data.status != DoctorsBoardStatus.FINAL) return null
    return "بفارق ${formatBoardPoints(data.gap)} نقطة — الجولة القادمة تبدأ الأحد"
}

/** هل الفريق الفلاني هو الفائز (للتاج)؟ */
fun isBoardWinner(data: DoctorsBoardData, gender: String): Boolean {
    return data.status == DoctorsBoardStatus.FINAL && data.leader == gender
}
