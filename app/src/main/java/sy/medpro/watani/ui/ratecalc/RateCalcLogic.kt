package sy.medpro.watani.ui.ratecalc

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

    const val MAX_MARK = 100.0
    const val MAX_PRACTICAL = 30.0
    private const val THEORY_WEIGHT = 0.7
    private const val HALF = 0.5
    private const val FIVE_YEARS = 5.0
    private const val SIX_YEARS = 6.0
    const val TSV_COLUMNS = 6
    const val TSV_MARK_INDEX = 5

    /** علامة ضمن حدها الأعلى؟ */
    fun inRange(value: Double?, max: Double = MAX_MARK): Boolean =
        value != null && value >= 0.0 && value <= max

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
    fun yearAverage(yearIndex: Int, marks: List<Double?>, practicals: List<Double?> = emptyList()): Double? {
        val year = YEARS.getOrNull(yearIndex)
        var total = 0.0
        var valid = year != null && marks.size == year.subjects.size
        if (valid && year != null) {
            year.subjects.forEachIndexed { i, subject ->
                val mark = marks[i]
                val practical = practicals.getOrNull(i)
                when {
                    !inRange(mark) -> valid = false
                    subject.hasPractical && !inRange(practical, MAX_PRACTICAL) -> valid = false
                    subject.hasPractical ->
                        total += ceil(THEORY_WEIGHT * (mark ?: 0.0) + (practical ?: 0.0))
                    else -> total += mark ?: 0.0
                }
            }
        }
        return if (valid && year != null) total / year.subjects.size else null
    }

    /** معدل الخمس سنين من معدلاتها الخمسة. */
    fun fiveYearsAverage(yearAverages: List<Double?>): Double? {
        val valid = yearAverages.size == FIVE_YEARS.toInt() &&
            yearAverages.all { inRange(it) }
        return if (valid) yearAverages.sumOf { it ?: 0.0 } / FIVE_YEARS else null
    }

    /** معدل التفاضل على الدراسات والصحة. */
    fun differentialAverage(fiveYears: Double, national: Double): Double =
        HALF * fiveYears + HALF * national

    /** المعدل الجامعي المكتوب على مصدقة التخرج (ست سنين). */
    fun universityAverage(fiveYears: Double, national: Double): Double =
        (fiveYears * FIVE_YEARS + national) / SIX_YEARS

    /** علامة الوطني اللازمة لمعدل تفاضل مرغوب. */
    fun requiredNationalMark(fiveYears: Double, desiredDifferential: Double): Double =
        desiredDifferential / HALF - fiveYears

    /** تحويل إدخال الطالب لرقم: يقبل الفاصلة العربية والنقطة. */
    fun parseMark(text: String): Double? {
        val cleaned = text.trim()
            .replace('٫', '.')
            .replace(',', '.')
            .replace(" ", "")
        if (cleaned.isEmpty()) return null
        return cleaned.toDoubleOrNull()
    }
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

    private const val COL_TYPE = 0
    private const val COL_YEAR = 1
    private const val COL_ADMISSION = 2
    private const val COL_PROVINCE = 3
    private const val COL_BRANCH = 4

    /** قراءة ملف الحدود المدمج (TSV) — يعمل بلا اتصال. */
    fun parseTsv(text: String): List<SpecialtyLimit> =
        text.lineSequence()
            .filter { it.isNotBlank() && !it.startsWith("#") }
            .mapNotNull { line ->
                val parts = line.split('\t')
                if (parts.size != RateCalcLogic.TSV_COLUMNS) return@mapNotNull null
                val mark = parts[RateCalcLogic.TSV_MARK_INDEX].toDoubleOrNull() ?: return@mapNotNull null
                SpecialtyLimit(
                    parts[COL_TYPE], parts[COL_YEAR], parts[COL_ADMISSION],
                    parts[COL_PROVINCE], parts[COL_BRANCH], mark
                )
            }
            .toList()

    private fun matches(item: SpecialtyLimit, filter: SpecialtyFilter, query: String): Boolean {
        val mark = filter.mark
        return (filter.type == null || item.type == filter.type) &&
            (filter.year == null || item.year == filter.year) &&
            (filter.province == null || item.province == filter.province) &&
            (filter.admission == null || item.admission == filter.admission) &&
            (query.isEmpty() || item.branch.contains(query)) &&
            (!filter.onlyAvailable || mark == null || item.minMark <= mark)
    }

    fun filter(all: List<SpecialtyLimit>, filter: SpecialtyFilter): List<SpecialtyLimit> {
        val matched = all.filter { matches(it, filter, filter.branchQuery.trim()) }
        return when (filter.sort) {
            SpecialtySort.HIGHEST_LIMIT -> matched.sortedByDescending { it.minMark }
            SpecialtySort.LOWEST_LIMIT -> matched.sortedBy { it.minMark }
            SpecialtySort.BRANCH_NAME -> matched.sortedWith(
                compareBy<SpecialtyLimit> { it.branch }.thenByDescending { it.minMark }
            )
        }
    }
}
