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

    /** تحويل إدخال الطالب لرقم: يقبل الفاصلة العربية والنقطة. */
    fun parseMark(text: String): Double? {
        val cleaned = text.trim()
            .replace('٫', '.')
            .replace(',', '.')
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

    fun filter(all: List<SpecialtyLimit>, filter: SpecialtyFilter): List<SpecialtyLimit> {
        val query = filter.branchQuery.trim()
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
        val queryMatches = query.isEmpty() || item.branch.contains(query)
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

    fun compute(
        five: Double?,
        practical30: Double?,
        janBlock1: Double?,
        janBlock2: Double?,
        janSd1: Double?,
        janSd2: Double?,
        mayBlock1: Double?,
        mayBlock2: Double?,
        sixthWeight15: Boolean
    ): GraduationResult? {
        val required = listOf(five, practical30, janBlock1, janBlock2)
        val valid = required.all { it != null } &&
            five!! in 0.0..100.0 && practical30!! in 0.0..30.0 &&
            janBlock1!! in 0.0..100.0 && janBlock2!! in 0.0..100.0 &&
            (janSd1 == null || janSd1 in -20.0..25.0) &&
            (janSd2 == null || janSd2 in -20.0..25.0) &&
            (mayBlock1 == null || mayBlock1 in 0.0..100.0) &&
            (mayBlock2 == null || mayBlock2 in 0.0..100.0)
        if (!valid) return null
        val natJan = ((janBlock1 + (janSd1 ?: 0.0)).coerceIn(0.0, 100.0) +
            (janBlock2 + (janSd2 ?: 0.0)).coerceIn(0.0, 100.0)) / 2.0
        val natMay = if (mayBlock1 != null && mayBlock2 != null) {
            (mayBlock1 + mayBlock2) / 2.0
        } else {
            null
        }
        val wSixth = if (sixthWeight15) 0.15 else 1.0 / 6.0
        val wFive = 1.0 - wSixth
        val sixthJan = practical30 + 0.70 * natJan
        val gradJan = wFive * five + wSixth * sixthJan
        val diffJan = 0.60 * gradJan + 0.40 * natJan
        val janPassed = natJan >= 60.0
        val sixthMay = natMay?.let { practical30 + 0.70 * it }
        val gradMay = sixthMay?.let { wFive * five + wSixth * it }
        val diffMayFirst = if (gradMay != null && natMay != null) {
            0.60 * gradMay + 0.40 * natMay
        } else {
            null
        }
        val diffImprove = when {
            natMay == null -> diffJan
            janPassed -> 0.60 * gradJan + 0.40 * maxOf(natJan, natMay)
            else -> diffMayFirst ?: diffJan
        }
        return GraduationResult(
            natJan = natJan,
            natMay = natMay,
            janPassed = janPassed,
            sixthJan = sixthJan,
            gradJan = gradJan,
            diffJan = diffJan,
            sixthMay = sixthMay,
            gradMayFirst = gradMay,
            diffMayFirst = diffMayFirst,
            diffImprove = diffImprove,
            gainImprove = diffImprove - diffJan,
            gradGapWithdraw = gradMay?.let { it - if (janPassed) gradJan else it },
            diffGapWithdraw = diffMayFirst?.let { it - diffImprove },
            perPointGrad = wSixth * 0.70,
            perPointDiff = 0.40 + 0.60 * wSixth * 0.70
        )
    }
}
