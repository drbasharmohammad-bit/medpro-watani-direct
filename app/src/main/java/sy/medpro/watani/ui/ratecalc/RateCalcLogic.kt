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
        val year = YEARS.getOrNull(yearIndex) ?: return null
        if (marks.size != year.subjects.size) return null
        var total = 0.0
        year.subjects.forEachIndexed { i, subject ->
            val mark = marks[i] ?: return null
            if (mark < 0.0 || mark > 100.0) return null
            total += if (subject.hasPractical) {
                val practical = practicals.getOrNull(i) ?: return null
                if (practical < 0.0 || practical > 30.0) return null
                ceil(0.7 * mark + practical)
            } else {
                mark
            }
        }
        return total / year.subjects.size
    }

    /** معدل الخمس سنين من معدلاتها الخمسة. */
    fun fiveYearsAverage(yearAverages: List<Double?>): Double? {
        if (yearAverages.size != 5) return null
        var total = 0.0
        for (avg in yearAverages) {
            val value = avg ?: return null
            if (value < 0.0 || value > 100.0) return null
            total += value
        }
        return total / 5.0
    }

    /** معدل التفاضل على الدراسات والصحة. */
    fun differentialAverage(fiveYears: Double, national: Double): Double =
        0.5 * fiveYears + 0.5 * national

    /** المعدل الجامعي المكتوب على مصدقة التخرج (ست سنين). */
    fun universityAverage(fiveYears: Double, national: Double): Double =
        (fiveYears * 5.0 + national) / 6.0

    /** علامة الوطني اللازمة لمعدل تفاضل مرغوب. */
    fun requiredNationalMark(fiveYears: Double, desiredDifferential: Double): Double =
        2.0 * desiredDifferential - fiveYears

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

    /** قراءة ملف الحدود المدمج (TSV) — يعمل بلا اتصال. */
    fun parseTsv(text: String): List<SpecialtyLimit> =
        text.lineSequence()
            .filter { it.isNotBlank() && !it.startsWith("#") }
            .mapNotNull { line ->
                val parts = line.split('\t')
                if (parts.size != 6) return@mapNotNull null
                val mark = parts[5].toDoubleOrNull() ?: return@mapNotNull null
                SpecialtyLimit(parts[0], parts[1], parts[2], parts[3], parts[4], mark)
            }
            .toList()

    fun filter(all: List<SpecialtyLimit>, filter: SpecialtyFilter): List<SpecialtyLimit> {
        val query = filter.branchQuery.trim()
        val matched = all.filter { item ->
            (filter.type == null || item.type == filter.type) &&
                (filter.year == null || item.year == filter.year) &&
                (filter.province == null || item.province == filter.province) &&
                (filter.admission == null || item.admission == filter.admission) &&
                (query.isEmpty() || item.branch.contains(query)) &&
                (!filter.onlyAvailable || filter.mark == null || item.minMark <= filter.mark)
        }
        return when (filter.sort) {
            SpecialtySort.HIGHEST_LIMIT -> matched.sortedByDescending { it.minMark }
            SpecialtySort.LOWEST_LIMIT -> matched.sortedBy { it.minMark }
            SpecialtySort.BRANCH_NAME -> matched.sortedWith(
                compareBy<SpecialtyLimit> { it.branch }.thenByDescending { it.minMark }
            )
        }
    }
}
