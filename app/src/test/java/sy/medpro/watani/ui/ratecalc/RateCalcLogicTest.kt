package sy.medpro.watani.ui.ratecalc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** معادلات حاسبة المعدل والمفاضلة (1.2.99) وبحث الحدود. */
class RateCalcLogicTest {

    @Test
    fun subjectCountsPerYear() {
        assertEquals(listOf(10, 14, 14, 14, 16), RateCalcLogic.YEARS.map { it.subjects.size })
        assertEquals(5, RateCalcLogic.YEARS[0].subjects.count { it.hasPractical })
    }

    @Test
    fun preparatoryCombinesTheoryAndPracticalWithCeil() {
        // خمس مواد عملية: ceil(0.7×80 + 25) = ceil(81) = 81 لكل واحدة
        // وخمس مواد من 90: المجموع (5×81 + 5×90) ÷ 10 = 85.5
        val marks = List(10) { if (it < 5) 80.0 else 90.0 }
        val practicals = List(10) { if (it < 5) 25.0 else null }
        assertEquals(85.5, RateCalcLogic.yearAverage(0, marks, practicals)!!, 1e-9)
        // التقريب لأعلى: ceil(0.7×81 + 20) = ceil(76.7) = 77
        val marks2 = List(10) { if (it < 5) 81.0 else 0.0 }
        val practicals2 = List(10) { if (it < 5) 20.0 else null }
        assertEquals(38.5, RateCalcLogic.yearAverage(0, marks2, practicals2)!!, 1e-9)
    }

    @Test
    fun plainYearsAreSimpleAverages() {
        assertEquals(70.0, RateCalcLogic.yearAverage(1, List(14) { 70.0 })!!, 1e-9)
        assertEquals(80.0, RateCalcLogic.yearAverage(4, List(16) { 80.0 })!!, 1e-9)
        val mixed = (1..14).map { it * 5.0 }
        assertEquals(mixed.sum() / 14.0, RateCalcLogic.yearAverage(2, mixed)!!, 1e-9)
    }

    @Test
    fun incompleteOrOutOfRangeMarksGiveNull() {
        assertNull(RateCalcLogic.yearAverage(1, List(14) { null }))
        assertNull(RateCalcLogic.yearAverage(1, List(13) { 70.0 }))
        assertNull(RateCalcLogic.yearAverage(1, List(14) { 101.0 }))
        assertNull(RateCalcLogic.yearAverage(0, List(10) { 80.0 }, List(10) { 31.0 }))
        assertNull(RateCalcLogic.fiveYearsAverage(listOf(80.0, 80.0, null, 80.0, 80.0)))
    }

    @Test
    fun fiveDifferentialUniversityAndRequired() {
        assertEquals(82.0, RateCalcLogic.fiveYearsAverage(listOf(80.0, 82.0, 84.0, 81.0, 83.0))!!, 1e-9)
        // التفاضل: نصف الخمس + نصف الوطني
        assertEquals(86.0, RateCalcLogic.differentialAverage(82.0, 90.0), 1e-9)
        // المصدقة: (82×5 + 90) ÷ 6
        assertEquals(500.0 / 6.0, RateCalcLogic.universityAverage(82.0, 90.0), 1e-9)
        // المطلوب: ضعف المرغوب − الخمس، وهو عكس معادلة التفاضل
        assertEquals(90.0, RateCalcLogic.requiredNationalMark(82.0, 86.0), 1e-9)
        assertTrue(RateCalcLogic.requiredNationalMark(70.0, 90.0) > 100.0)
    }

    @Test
    fun parseMarkAcceptsArabicDecimalComma() {
        assertEquals(85.5, RateCalcLogic.parseMark("85٫5")!!, 1e-9)
        assertEquals(85.5, RateCalcLogic.parseMark(" 85,5 ")!!, 1e-9)
        assertNull(RateCalcLogic.parseMark(""))
        assertNull(RateCalcLogic.parseMark("abc"))
    }

    @Test
    fun specialtyParseAndFilter() {
        val tsv = """
            # تعليق
            صحة	2024	عام	دمشق	الأمراض الباطنة القلبية	84.996
            صحة	2024	عام	حلب	الأمراض الباطنة القلبية	80.0
            دراسات عليا	2023	موازي	دمشق	الأمراض الباطنة القلبية	88.0
            صحة	2022	عام	دمشق	التخدير والإنعاش	70.5
        """.trimIndent()
        val all = SpecialtySearch.parseTsv(tsv)
        assertEquals(4, all.size)
        // بمعدل 85 تفتح ثلاثة حدود، الأعلى أولًا
        val available = SpecialtySearch.filter(all, SpecialtyFilter(mark = 85.0))
        assertEquals(listOf(84.996, 80.0, 70.5), available.map { it.minMark })
        // فلاتر مجتمعة
        val filtered = SpecialtySearch.filter(
            all,
            SpecialtyFilter(
                mark = 95.0, type = "صحة", year = "2024",
                province = "دمشق", admission = "عام", branchQuery = "قلبية"
            )
        )
        assertEquals(1, filtered.size)
        // بلا قيد التوفر تظهر كلها، والأدنى أولًا عند الطلب
        val allSorted = SpecialtySearch.filter(
            all,
            SpecialtyFilter(mark = 60.0, onlyAvailable = false, sort = SpecialtySort.LOWEST_LIMIT)
        )
        assertEquals(listOf(70.5, 80.0, 84.996, 88.0), allSorted.map { it.minMark })
    }

    @Test
    fun specialtySearchToleratesArabicVariants() {
        val all = listOf(
            SpecialtyLimit("صحة", "2024", "عام", "دمشق", "الأمراض الباطنة القلبية", 84.996),
            SpecialtyLimit("صحة", "2024", "عام", "طرطوس", "التخدير والإنعاش والعناية المشددة", 72.768),
            SpecialtyLimit("صحة", "2024", "عام", "طرطوس", "التخدير والإنعاش والعناية المشددة", 66.488)
        )
        // ة/ه وهمزة وكلمتان: كلها تجد القلبية
        for (query in listOf("قلبية", "القلبيه", "امراض قلبية", "الأمراض القلبية")) {
            val found = SpecialtySearch.filter(
                all, SpecialtyFilter(mark = 86.850, branchQuery = query)
            )
            assertEquals(query, 1, found.size)
        }
        // صفّان بنفس المفتاح القديم وحدّين مختلفين يبقيان معًا
        val dup = SpecialtySearch.filter(
            all, SpecialtyFilter(mark = 86.850, branchQuery = "تخدير")
        )
        assertEquals(2, dup.size)
        // أرقام عربية بالبحث عن المعدل
        assertEquals(86.850, RateCalcLogic.parseMark("٨٦٫٨٥٠")!!, 1e-9)
    }

    @Test
    fun graduationDefaultScenarioMatchesReference() {
        // خمس 84.8، عملي 25، كانون 80/90، أيار 90/90، وزن 85/15
        val r = GraduationCalc.compute(GraduationInput(84.8, 25.0, 80.0, 90.0, null, null, 90.0, 90.0, true))!!
        assertEquals(85.0, r.natJan, 1e-9)
        assertEquals(84.5, r.sixthJan, 1e-9)
        assertEquals(84.755, r.gradJan, 1e-9)
        assertEquals(84.853, r.diffJan, 1e-9)
        assertEquals(86.853, r.diffImprove, 1e-9)
        assertEquals(85.28, r.gradMayFirst!!, 1e-9)
        assertEquals(87.168, r.diffMayFirst!!, 1e-9)
        assertTrue(r.janPassed)
    }

    @Test
    fun graduationSdAndSixthWeightAndFail() {
        // انحراف +2 بالأولى: (82+90)/2 = 86
        val sd = GraduationCalc.compute(GraduationInput(84.8, 25.0, 80.0, 90.0, 2.0, null, null, null, true))!!
        assertEquals(86.0, sd.natJan, 1e-9)
        assertEquals(sd.diffJan, sd.diffImprove, 1e-9)
        // المتوسط السداسي أثقل من 15%
        val sixth = GraduationCalc.compute(GraduationInput(84.8, 25.0, 80.0, 90.0, null, null, 90.0, 90.0, false))!!
        assertTrue(sixth.perPointGrad > 0.105)
        // رسوب كانون: التحسين هو التخرج الأول بأيار
        val fail = GraduationCalc.compute(GraduationInput(80.0, 20.0, 50.0, 55.0, null, null, 90.0, 90.0, true))!!
        assertTrue(!fail.janPassed)
        assertEquals(fail.diffMayFirst!!, fail.diffImprove, 1e-9)
        // خارج الحدود
        assertNull(GraduationCalc.compute(GraduationInput(80.0, 31.0, 80.0, 90.0, null, null, null, null, true)))
        assertNull(GraduationCalc.compute(GraduationInput(null, 20.0, 80.0, 90.0, null, null, null, null, true)))
    }
}
