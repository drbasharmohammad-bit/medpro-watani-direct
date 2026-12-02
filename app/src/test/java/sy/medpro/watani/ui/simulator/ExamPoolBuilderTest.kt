package sy.medpro.watani.ui.simulator

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Build 1.2.71 — unit proof for the exam simulator's pool builder.
 *
 * The specialty scopes are asserted against the REAL subject names
 * of the published banks (national bank file list, verified from
 * the content tree): the pre-1.2.71 substring filter matched NO
 * internal-medicine subject at all for the «الباطنة والجراحة» chip
 * (no subject name contains «باطنة») and silently dropped
 * «التوليد» from the «الأطفال والنسائية» chip (its name does not
 * contain «نسائية»).
 */
class ExamPoolBuilderTest {

    private fun q(
        id: String?,
        specialty: String,
        stem: String = "نص سؤال صالح",
        options: List<String> = listOf("أ", "ب", "ج", "د"),
        correctIndex: Int = 0
    ) = ExamPoolQuestion(
        id = id,
        specialty = specialty,
        stem = stem,
        options = options,
        correctIndex = correctIndex,
        explanation = ""
    )

    @Test
    fun internalMedicineSubjectsMatchTheInternalAndSurgeryScope() {
        val internal = listOf(
            "القلبية", "الصدرية", "الهضمية والكبد", "الكلية والشوارد",
            "الغدية والسكري", "الدموية", "الخمجية", "العصبية", "الرثوية"
        )
        internal.forEach { name ->
            assertTrue(
                "$name must be in the internal scope",
                ExamPoolBuilder.scopeMatches(ExamScope.INTERNAL_AND_SURGERY, name)
            )
        }
        // University-bank variants of the same subjects.
        assertTrue(ExamPoolBuilder.scopeMatches(ExamScope.INTERNAL_AND_SURGERY, "قلبية"))
        assertTrue(ExamPoolBuilder.scopeMatches(ExamScope.INTERNAL_AND_SURGERY, "باطنة قلبية"))
        assertTrue(ExamPoolBuilder.scopeMatches(ExamScope.INTERNAL_AND_SURGERY, "كلية"))
        assertTrue(ExamPoolBuilder.scopeMatches(ExamScope.INTERNAL_AND_SURGERY, "أمراض الكلية الباطنة"))
    }

    @Test
    fun surgerySubjectsMatchTheInternalAndSurgeryScope() {
        val surgery = listOf(
            "الجراحة العامة", "الجراحة العصبية", "الجراحة العظمية",
            "الجراحة البولية", "الجراحة التجميلية", "جراحة القلب",
            "جراحة الصدر", "جراحة الأوعية", "جراحة الأورام", "جراحة الأطفال"
        )
        surgery.forEach { name ->
            assertTrue(
                "$name must be in the surgery scope",
                ExamPoolBuilder.scopeMatches(ExamScope.INTERNAL_AND_SURGERY, name)
            )
        }
    }

    @Test
    fun otherSubjectsStayOutOfTheInternalAndSurgeryScope() {
        val others = listOf(
            "الجلدية", "العينية", "الأذنية", "الطب النفسي",
            "التوليد", "النسائية", "الأطفال 1", "الأطفال 2"
        )
        others.forEach { name ->
            assertFalse(
                "$name must NOT be in the internal/surgery scope",
                ExamPoolBuilder.scopeMatches(ExamScope.INTERNAL_AND_SURGERY, name)
            )
        }
    }

    @Test
    fun pedsAndObgynScopeCoversObstetricsAndGynecology() {
        val inside = listOf(
            "الأطفال 1", "الأطفال 2", "أطفال", "جراحة الأطفال",
            "التوليد", "توليد", "طب التوليد", "النسائية"
        )
        inside.forEach { name ->
            assertTrue(
                "$name must be in the peds/obgyn scope",
                ExamPoolBuilder.scopeMatches(ExamScope.PEDS_AND_OBGYN, name)
            )
        }
        assertFalse(ExamPoolBuilder.scopeMatches(ExamScope.PEDS_AND_OBGYN, "القلبية"))
        assertFalse(ExamPoolBuilder.scopeMatches(ExamScope.PEDS_AND_OBGYN, "الجراحة العامة"))
    }

    @Test
    fun allScopeMatchesEverything() {
        assertTrue(ExamPoolBuilder.scopeMatches(ExamScope.ALL, "القلبية"))
        assertTrue(ExamPoolBuilder.scopeMatches(ExamScope.ALL, "أي مادة"))
    }

    @Test
    fun poolDropsUnusableQuestions() {
        val pool = ExamPoolBuilder.buildPool(
            listOf(
                q("ok", "القلبية"),
                q("blank-stem", "القلبية", stem = "   "),
                q("no-options", "القلبية", options = emptyList()),
                q("bad-key", "القلبية", correctIndex = 7),
                q("other-scope", "الجلدية")
            ),
            ExamScope.INTERNAL_AND_SURGERY
        )
        assertEquals(listOf("ok"), pool.map { it.id })
    }

    @Test
    fun poolDedupesArabicEnglishTwinsAndRepeatedStems() {
        val pool = ExamPoolBuilder.buildPool(
            listOf(
                q("NAT-1", "القلبية", stem = "سؤال القلب الأول"),
                // The English-bank twin of the same question: same id.
                q("NAT-1", "القلبية", stem = "The first cardiology question"),
                // Same stem carried by another bank file, no id.
                q(null, "القلبية", stem = "سؤال مكرر بالنص"),
                q(null, "القلبية", stem = "سؤال مكرر بالنص"),
                q("NAT-2", "القلبية", stem = "سؤال القلب الثاني")
            ),
            ExamScope.ALL
        )
        assertEquals(3, pool.size)
        assertEquals(setOf("NAT-1", null, "NAT-2"), pool.map { it.id }.toSet())
    }

    @Test
    fun takeExamCapsAtTheExamSizeAndStaysInsideThePool() {
        val pool = (1..40).map { q("NAT-$it", "القلبية", stem = "سؤال رقم $it") }
        val exam = ExamPoolBuilder.takeExam(pool, Random(42))
        assertEquals(ExamPoolBuilder.EXAM_SIZE, exam.size)
        assertTrue(pool.containsAll(exam))
        assertEquals(exam.size, exam.distinctBy { it.id }.size)
        // A small pool is taken whole.
        val small = ExamPoolBuilder.takeExam(pool.take(4), Random(1))
        assertEquals(4, small.size)
    }

    @Test
    fun fallbackExamKeepsTheCorrectAnswerTextAtTheRemappedIndex() {
        val exam = ExamPoolBuilder.fallbackExam(Random(7))
        val authored = ExamPoolBuilder.sampleQuestions()
        assertEquals(authored.size, exam.size)
        exam.forEachIndexed { i, shuffled ->
            val original = authored[i]
            assertEquals(
                "options must be a permutation",
                original.options.sorted(), shuffled.options.sorted()
            )
            assertEquals(
                "the correct TEXT must sit at the new correctIndex",
                original.options[original.correctIndex],
                shuffled.options[shuffled.correctIndex]
            )
        }
    }
}
