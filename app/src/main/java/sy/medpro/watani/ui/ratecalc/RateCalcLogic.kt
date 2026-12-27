package sy.medpro.watani.ui.ratecalc

import java.util.Locale
import kotlin.math.ceil

/**
 * حاسبة المعدل والمفاضلة (1.2.99) — منطق نقي بلا واجهة.
 *
 * المعادلات كما في حساب المعدل المعتمد الذي فحصناه:
 * - التحضيرية: خمس مواد بنظري من 100 وعملي من 30 تُجمع
 *   ceil(0.7×النظري + العملي)، وخمس مواد من 100 كما هي،
 *   والمجموع على 10.
 * - الثانية والثالثة والرابعة: مجموع 14 مادة على 14.
 * - الخامسة: مجموع 16 مادة على 16.
 * - معدل الخمس سنين: متوسط معدلات التحضيرية حتى الخامسة.
 * - معدل التفاضل: نصف معدل الخمس سنين + نصف علامة الوطني.
 * - المعدل الجامعي على المصدقة: (معدل الخمس × 5 + الوطني) ÷ 6.
 * - علامة الوطني المطلوبة لمعدل تفاضل مرغوب:
 *   2 × المرغوب − معدل الخمس سنين.
 */

/** مادة بسنة دراسية؛ [hasPractical] للتحضيرية فقط. */
data class RateSubject(val name: String, val hasPractical: Boolean = false)

/** سنة دراسية بموادها. */
data class RateYear(val title: String, val subjects: List<RateSubject>)

object RateCalcLogic {

    val YEARS: List<RateYear> = listOf(
        RateYear(
            "السنة التحضيرية",
            listOf(
                RateSubject("الفيزيولوجيا", hasPractical = true),
                RateSubject("الكيمياء", hasPractical = true),
                RateSubject("البيولوجيا", hasPractical = true),
                RateSubject("التشريح", hasPractical = true),
                RateSubject("الفيزياء", hasPractical = true),
                RateSubject("الإنكليزية (1)"),
                RateSubject("الإنكليزية (2)"),
                RateSubject("التاريخ"),
                RateSubject("الوراثة"),
                RateSubject("الإحصاء")
            )
        ),
        RateYear(
            "السنة الثانية",
            listOf(
                "التشريح (1)", "التشريح (2)", "الفيزيولوجيا (1)",
                "النسج (1)", "النسج (2)", "الجنين",
                "الحيوية الجزيئية", "الحيوية السريرية (1)",
                "الإنكليزية (3)", "الإنكليزية (4)", "الثقافة",
                "العربية", "علم النفس", "مهارات التواصل"
            ).map { RateSubject(it) }
        ),
        RateYear(
            "السنة الثالثة",
            listOf(
                "التشريح (3)", "الفيزيولوجيا (2)", "الحيوية السريرية (2)",
                "التمع", "الجراثيم", "الطفيليات", "المناعة",
                "الأدوية العام", "الصحة", "الإحصاء", "أخلاقيات الطب",
                "طب المسند", "المهارات السريرية", "المهارات الجراحية"
            ).map { RateSubject(it) }
        ),
        RateYear(
            "السنة الرابعة",
            listOf(
                "الأمراض القلبية", "الأمراض الصدرية", "الأمراض الهضمية",
                "الأمراض الغدية", "الأمراض الخمجية", "الأمراض الجلدية",
                "الأذنية", "الأشعة (1)", "التخدير والطوارئ", "الأورام",
                "التوليد", "الجراحة (1)", "الجراحة (2)", "التمخ"
            ).map { RateSubject(it) }
        ),
        RateYear(
            "السنة الخامسة",
            listOf(
                "الأطفال (1)", "الأطفال (2)", "النسائية",
                "الجراحة (3)", "الجراحة (4)", "العينية", "العصبية",
                "النفسية", "الكلية", "الدموية", "الرثوية", "الشرعي",
                "الوقائي", "الأشعة (2)", "المداواة السريرية", "مشروع التخرج"
            ).map { RateSubject(it) }
        )
    )

    /**
     * معدل سنة واحدة من علامات موادها بالترتيب نفسه.
     * للتحضيرية كل مادة عملية تأخذ زوجًا (نظري، عملي) في
     * [practicals] بنفس فهرس المادة؛ الباقي يتجاهلها.
     * يعيد null عند نقص أو خروج أي علامة عن حدها.
     */
    fun yearAverage(
        yearIndex: Int,
        marks: List<Double?>,
        practicals: List<Double?> = emptyList()
    ): Double? {
        val year = YEARS.getOrNull(yearIndex)
        val valid = year != null && marks.size == year.subjects.size
        val scores = if (valid) {
            year.subjects.mapIndexed { i, subject ->
                subjectScore(subject, marks[i], practicals.getOrNull(i))
            }
        } else {
            emptyList()
        }
        return if (valid && scores.all { it != null }) {
            scores.filterNotNull().sum() / year.subjects.size
        } else {
            null
        }
    }

    private fun subjectScore(
        subject: RateSubject,
        mark: Double?,
        practical: Double?
    ): Double? {
        val theoryValid = mark != null && mark in MIN_MARK..MAX_MARK
        val practicalValid = !subject.hasPractical ||
            (practical != null && practical in MIN_MARK..MAX_PRACTICAL)
        return if (theoryValid && practicalValid) {
            if (subject.hasPractical) {
                ceil(THEORY_WEIGHT * mark + practical!!)
            } else {
                mark
            }
        } else {
            null
        }
    }

    /** معدل الخمس سنين من معدلاتها الخمسة. */
    fun fiveYearsAverage(yearAverages: List<Double?>): Double? {
        val values = yearAverages.filterNotNull()
        val valid = yearAverages.size == YEARS_COUNT &&
            values.size == YEARS_COUNT &&
            values.all { it in MIN_MARK..MAX_MARK }
        return if (valid) values.sum() / YEARS_COUNT else null
    }

    /** معدل التفاضل على الدراسات والصحة. */
    fun differentialAverage(fiveYears: Double, national: Double): Double =
        HALF * fiveYears + HALF * national

    /** المعدل الجامعي المكتوب على مصدقة التخرج (ست سنين). */
    fun universityAverage(fiveYears: Double, national: Double): Double =
        (fiveYears * YEARS_COUNT + national) / TOTAL_YEARS

    /** علامة الوطني اللازمة لمعدل تفاضل مرغوب. */
    fun requiredNationalMark(fiveYears: Double, desiredDifferential: Double): Double =
        DOUBLE * desiredDifferential - fiveYears

    /** تحويل إدخال الطالب لرقم: يقبل الفاصلة العربية والنقطة والأرقام العربية. */
    fun parseMark(text: String): Double? {
        val cleaned = text.trim()
            .map { c ->
                when (c) {
                    in '٠'..'٩' -> '0' + (c - '٠')
                    in '۰'..'۹' -> '0' + (c - '۰')
                    '٫', ',' -> '.'
                    else -> c
                }
            }
            .joinToString("")
            .replace(" ", "")
        return cleaned.takeIf { it.isNotEmpty() }?.toDoubleOrNull()
    }

    private const val MIN_MARK = 0.0
    private const val MAX_MARK = 100.0
    private const val MAX_PRACTICAL = 30.0
    private const val THEORY_WEIGHT = 0.7
    private const val YEARS_COUNT = 5
    private const val TOTAL_YEARS = 6.0
    private const val HALF = 0.5
    private const val DOUBLE = 2.0
}

/** سجل حد أدنى سابق لمفاضلة اختصاص. */
data class SpecialtyLimit(
    val type: String,
    val year: String,
    val admission: String,
    val province: String,
    val branch: String,
    val minMark: Double
)

enum class SpecialtySort { HIGHEST_LIMIT, LOWEST_LIMIT, BRANCH_NAME }

/** معايير بحث الاختصاصات؛ null يعني «الكل». */
data class SpecialtyFilter(
    val mark: Double? = null,
    val onlyAvailable: Boolean = true,
    val type: String? = null,
    val year: String? = null,
    val province: String? = null,
    val admission: String? = null,
    val branchQuery: String = "",
    val sort: SpecialtySort = SpecialtySort.HIGHEST_LIMIT
)

object SpecialtySearch {

    /** قراءة ملف الحدود المدمج (TSV) — يعمل بلا اتصال. */
    fun parseTsv(text: String): List<SpecialtyLimit> =
        text.lineSequence()
            .filter { it.isNotBlank() && !it.startsWith("#") }
            .mapNotNull { line ->
                val parts = line.split('\t')
                if (parts.size != TSV_COLUMNS) return@mapNotNull null
                val mark = parts[MARK_COLUMN].toDoubleOrNull() ?: return@mapNotNull null
                SpecialtyLimit(
                    parts[TYPE_COLUMN], parts[YEAR_COLUMN], parts[ADMISSION_COLUMN],
                    parts[PROVINCE_COLUMN], parts[BRANCH_COLUMN], mark
                )
            }
            .toList()

    /** تطبيع عربي للبحث: همزات وتاء مربوطة وألف مقصورة وتشكيل. */
    internal fun normalizeArabic(text: String): String =
        text.lowercase()
            .replace(Regex("[ً-ٰٟ]"), "")
            .replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا')
            .replace('ة', 'ه').replace('ى', 'ي').replace('ؤ', 'و')
            .replace('ئ', 'ي')
            .replace(Regex("\\s+"), " ")
            .trim()

    fun filter(all: List<SpecialtyLimit>, filter: SpecialtyFilter): List<SpecialtyLimit> {
        val query = normalizeArabic(filter.branchQuery)
        val matched = all.filter { item -> matches(item, filter, query) }
        return when (filter.sort) {
            SpecialtySort.HIGHEST_LIMIT -> matched.sortedByDescending { it.minMark }
            SpecialtySort.LOWEST_LIMIT -> matched.sortedBy { it.minMark }
            SpecialtySort.BRANCH_NAME -> matched.sortedWith(
                compareBy<SpecialtyLimit> { it.branch }.thenByDescending { it.minMark }
            )
        }
    }

    private fun matches(
        item: SpecialtyLimit,
        filter: SpecialtyFilter,
        query: String
    ): Boolean {
        val facetsMatch = listOf(
            filter.type to item.type,
            filter.year to item.year,
            filter.province to item.province,
            filter.admission to item.admission
        ).all { (wanted, actual) -> wanted == null || wanted == actual }
        val branch = normalizeArabic(item.branch)
        val queryMatches = query.isEmpty() ||
            query.split(' ').all { token -> token.isEmpty() || branch.contains(token) }
        val available = !filter.onlyAvailable ||
            filter.mark == null ||
            item.minMark <= filter.mark
        return facetsMatch && queryMatches && available
    }

    private const val TSV_COLUMNS = 6
    private const val TYPE_COLUMN = 0
    private const val YEAR_COLUMN = 1
    private const val ADMISSION_COLUMN = 2
    private const val PROVINCE_COLUMN = 3
    private const val BRANCH_COLUMN = 4
    private const val MARK_COLUMN = 5
}

/** تنسيق معدل بثلاث خانات عشرية كما يظهر للطالب. */
internal fun fmtRate(value: Double): String = String.format(Locale.US, "%.3f", value)

/**
 * 1.2.102 — حاسبة التخرج والمفاضلة الموحدة (دمشق): عملي
 * السادسة من 30، كتلتا كانون مع الانحراف المعياري، تحسين
 * أيار، ومقارنة الانسحاب. السادسة = العملي + 70% الوطني،
 * التخرج = وزن الخمس + وزن السادسة (85/15 أو سداسي)،
 * والتفاضلي = 60% التخرج + 40% أعلى وطني.
 */
data class GraduationInput(
    val five: Double?,
    val practical30: Double?,
    val janBlock1: Double?,
    val janBlock2: Double?,
    val janSd1: Double?,
    val janSd2: Double?,
    val mayBlock1: Double?,
    val mayBlock2: Double?,
    val sixthWeight15: Boolean
)

data class GraduationResult(
    val natJan: Double,
    val natMay: Double?,
    val janPassed: Boolean,
    val sixthJan: Double,
    val gradJan: Double,
    val diffJan: Double,
    val sixthMay: Double?,
    val gradMayFirst: Double?,
    val diffMayFirst: Double?,
    val diffImprove: Double,
    val gainImprove: Double,
    val gradGapWithdraw: Double?,
    val diffGapWithdraw: Double?,
    val perPointGrad: Double,
    val perPointDiff: Double
)

object GraduationCalc {

    fun compute(input: GraduationInput): GraduationResult? {
        if (!isValid(input)) return null
        val five = input.five!!
        val practical = input.practical30!!
        val natJan = nationalAverage(
            input.janBlock1!!, input.janSd1, input.janBlock2!!, input.janSd2
        )
        val natMay = if (input.mayBlock1 != null && input.mayBlock2 != null) {
            (input.mayBlock1 + input.mayBlock2) / HALF_DIVISOR
        } else {
            null
        }
        val wSixth = if (input.sixthWeight15) SIXTH_WEIGHT_15 else 1.0 / TOTAL_YEARS
        val jan = scenario(five, practical, natJan, wSixth)
        val may = natMay?.let { scenario(five, practical, it, wSixth) }
        val janPassed = natJan >= PASS_MARK
        val diffImprove = improveDifferential(jan, may, natJan, natMay, janPassed)
        return GraduationResult(
            natJan = natJan,
            natMay = natMay,
            janPassed = janPassed,
            sixthJan = jan.sixth,
            gradJan = jan.grad,
            diffJan = jan.diff,
            sixthMay = may?.sixth,
            gradMayFirst = may?.grad,
            diffMayFirst = may?.diff,
            diffImprove = diffImprove,
            gainImprove = diffImprove - jan.diff,
            gradGapWithdraw = may?.let { it.grad - if (janPassed) jan.grad else it.grad },
            diffGapWithdraw = may?.let { it.diff - diffImprove },
            perPointGrad = wSixth * NATIONAL_IN_SIXTH,
            perPointDiff = DIFF_NATIONAL_WEIGHT + DIFF_GRAD_WEIGHT * wSixth * NATIONAL_IN_SIXTH
        )
    }

    private data class Scenario(val sixth: Double, val grad: Double, val diff: Double)

    private fun scenario(
        five: Double,
        practical: Double,
        national: Double,
        wSixth: Double
    ): Scenario {
        val sixth = practical + NATIONAL_IN_SIXTH * national
        val grad = (1.0 - wSixth) * five + wSixth * sixth
        return Scenario(sixth, grad, DIFF_GRAD_WEIGHT * grad + DIFF_NATIONAL_WEIGHT * national)
    }

    private fun improveDifferential(
        jan: Scenario,
        may: Scenario?,
        natJan: Double,
        natMay: Double?,
        janPassed: Boolean
    ): Double = when {
        natMay == null || may == null -> jan.diff
        janPassed -> DIFF_GRAD_WEIGHT * jan.grad +
            DIFF_NATIONAL_WEIGHT * maxOf(natJan, natMay)
        else -> may.diff
    }

    private fun nationalAverage(
        block1: Double,
        sd1: Double?,
        block2: Double,
        sd2: Double?
    ): Double =
        ((block1 + (sd1 ?: 0.0)).coerceIn(0.0, MAX_MARK) +
            (block2 + (sd2 ?: 0.0)).coerceIn(0.0, MAX_MARK)) / HALF_DIVISOR

    private fun inRange(value: Double?, max: Double): Boolean =
        value != null && value in 0.0..max

    private fun optionalInRange(value: Double?, max: Double): Boolean =
        value == null || value in 0.0..max

    private fun sdInRange(value: Double?): Boolean =
        value == null || value in MIN_SD..MAX_SD

    private fun isValid(input: GraduationInput): Boolean =
        inRange(input.five, MAX_MARK) &&
            inRange(input.practical30, MAX_PRACTICAL) &&
            inRange(input.janBlock1, MAX_MARK) &&
            inRange(input.janBlock2, MAX_MARK) &&
            sdInRange(input.janSd1) && sdInRange(input.janSd2) &&
            optionalInRange(input.mayBlock1, MAX_MARK) &&
            optionalInRange(input.mayBlock2, MAX_MARK)

    private const val MAX_MARK = 100.0
    private const val MAX_PRACTICAL = 30.0
    private const val MIN_SD = -20.0
    private const val MAX_SD = 25.0
    private const val PASS_MARK = 60.0
    private const val HALF_DIVISOR = 2.0
    private const val TOTAL_YEARS = 6.0
    private const val SIXTH_WEIGHT_15 = 0.15
    private const val NATIONAL_IN_SIXTH = 0.70
    private const val DIFF_GRAD_WEIGHT = 0.60
    private const val DIFF_NATIONAL_WEIGHT = 0.40
}
