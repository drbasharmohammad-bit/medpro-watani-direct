package sy.medpro.watani.ui.simulator

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Build 1.2.78 — unit proof for the exam simulator's pool
 * builder, rewritten for the REAL national exam format.
 *
 * The format (verified from the national bank itself and the
 * National Authority's official announcement — see the
 * [ExamPoolBuilder] file header): two blocks of 120 questions,
 * 2 hours per block, 60% pass in each block; block 1 =
 * internal + medical pediatrics + dermatology, block 2 =
 * OB/GYN + surgery + ophthalmology + ENT. The bank's complete
 * تشرين 2021 session (240 unique questions) splits exactly
 * 120 / 120 by this rule.
 *
 * The 1.2.71 guarantees still asserted here: explicit scopes
 * (no substring matching on subject names), dedup by id with
 * stem-hash fallback, the F-08 hygiene rule, and the
 * option-shuffled fallback.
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
    fun block1ScopeCoversInternalPedsAndDermatology() {
        val inside = listOf(
            "القلبية", "الصدرية", "الهضمية والكبد", "الكلية والشوارد",
            "الغدية والسكري", "الدموية", "الخمجية", "العصبية", "الرثوية",
            "الطب النفسي", "الأطفال 1", "الأطفال 2", "الجلدية"
        )
        inside.forEach { name ->
            assertTrue(
                "$name must be in block 1",
                ExamPoolBuilder.scopeMatches(ExamScope.BLOCK_1, name)
            )
        }
        // University-bank variants of the same subjects.
        assertTrue(ExamPoolBuilder.scopeMatches(ExamScope.BLOCK_1, "قلبية"))
        assertTrue(ExamPoolBuilder.scopeMatches(ExamScope.BLOCK_1, "باطنة قلبية"))
        assertTrue(ExamPoolBuilder.scopeMatches(ExamScope.BLOCK_1, "كلية"))
        assertTrue(ExamPoolBuilder.scopeMatches(ExamScope.BLOCK_1, "أمراض الكلية الباطنة"))
    }

    @Test
    fun block1ScopeExcludesBlock2Subjects() {
        val outside = listOf(
            "التوليد", "النسائية", "الجراحة العامة", "الجراحة العصبية",
            "جراحة القلب", "جراحة الأطفال", "العينية", "الأذنية"
        )
        outside.forEach { name ->
            assertFalse(
                "$name must NOT be in block 1",
                ExamPoolBuilder.scopeMatches(ExamScope.BLOCK_1, name)
            )
        }
    }

    @Test
    fun block2ScopeCoversObgynSurgeryOphthalmologyAndEnt() {
        val inside = listOf(
            "التوليد", "توليد", "طب التوليد", "النسائية",
            "الجراحة العامة", "الجراحة العصبية", "الجراحة العظمية",
            "الجراحة البولية", "الجراحة التجميلية", "جراحة القلب",
            "جراحة الصدر", "جراحة الأوعية", "جراحة الأورام", "جراحة الأطفال",
            "العينية", "الأذنية"
        )
        inside.forEach { name ->
            assertTrue(
                "$name must be in block 2",
                ExamPoolBuilder.scopeMatches(ExamScope.BLOCK_2, name)
            )
        }
    }

    @Test
    fun block2ScopeExcludesBlock1Subjects() {
        val outside = listOf(
            "القلبية", "الصدرية", "الهضمية والكبد", "الدموية",
            "الأطفال 1", "الأطفال 2", "الجلدية", "الطب النفسي"
        )
        outside.forEach { name ->
            assertFalse(
                "$name must NOT be in block 2",
                ExamPoolBuilder.scopeMatches(ExamScope.BLOCK_2, name)
            )
        }
    }

    @Test
    fun fullExamScopeMatchesEverything() {
        assertTrue(ExamPoolBuilder.scopeMatches(ExamScope.FULL_EXAM, "القلبية"))
        assertTrue(ExamPoolBuilder.scopeMatches(ExamScope.FULL_EXAM, "الجراحة العامة"))
        assertTrue(ExamPoolBuilder.scopeMatches(ExamScope.FULL_EXAM, "أي مادة"))
    }

    @Test
    fun everyNationalSubjectMapsToExactlyOneBlock() {
        // The 27 national-bank subjects, in the bank's own names.
        val block1Subjects = listOf(
            "الأطفال 1", "الأطفال 2", "الجلدية",
            "الخمجية", "الدموية", "الرثوية", "الصدرية", "الطب النفسي",
            "العصبية", "الغدية والسكري", "القلبية", "الكلية والشوارد",
            "الهضمية والكبد"
        )
        val block2Subjects = listOf(
            "الأذنية", "التوليد", "الجراحة البولية", "الجراحة التجميلية",
            "الجراحة العامة", "الجراحة العصبية", "الجراحة العظمية",
            "العينية", "النسائية", "جراحة الأطفال", "جراحة الأورام",
            "جراحة الأوعية", "جراحة الصدر", "جراحة القلب"
        )
        assertEquals(27, block1Subjects.size + block2Subjects.size)
        block1Subjects.forEach { name ->
            assertEquals("$name must be block 1", 1, ExamPoolBuilder.blockOfSubject(name))
        }
        block2Subjects.forEach { name ->
            assertEquals("$name must be block 2", 2, ExamPoolBuilder.blockOfSubject(name))
        }
        // Pediatric surgery is surgery (block 2), not pediatrics.
        assertEquals(2, ExamPoolBuilder.blockOfSubject("جراحة الأطفال"))
        // A non-exam subject maps to neither block.
        assertEquals(null, ExamPoolBuilder.blockOfSubject("غير مرسوم"))
    }

    @Test
    fun poolDropsUnusableQuestions() {
        val pool = ExamPoolBuilder.buildPool(
            listOf(
                q("ok", "القلبية"),
                q("blank-stem", "القلبية", stem = "   "),
                q("no-options", "القلبية", options = emptyList()),
                q("bad-key", "القلبية", correctIndex = 7),
                q("other-scope", "الجراحة العامة")
            ),
            ExamScope.BLOCK_1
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
            ExamScope.FULL_EXAM
        )
        assertEquals(3, pool.size)
        assertEquals(setOf("NAT-1", null, "NAT-2"), pool.map { it.id }.toSet())
    }

    @Test
    fun takeExamCapsAtTheRequestedSizeAndStaysInsideThePool() {
        val pool = (1..300).map { q("NAT-$it", "القلبية", stem = "سؤال رقم $it") }
        val block = ExamPoolBuilder.takeExam(pool, ExamPoolBuilder.BLOCK_QUESTIONS, Random(42))
        assertEquals(ExamPoolBuilder.BLOCK_QUESTIONS, block.size)
        assertTrue(pool.containsAll(block))
        assertEquals(block.size, block.distinctBy { it.id }.size)
        val full = ExamPoolBuilder.takeExam(pool, ExamPoolBuilder.FULL_EXAM_QUESTIONS, Random(42))
        assertEquals(ExamPoolBuilder.FULL_EXAM_QUESTIONS, full.size)
        // A small pool is taken whole (the caller reports the shortfall).
        val small = ExamPoolBuilder.takeExam(pool.take(4), ExamPoolBuilder.BLOCK_QUESTIONS, Random(1))
        assertEquals(4, small.size)
    }

    @Test
    fun realSessionCompositionSplitsExactly120And120() {
        // The complete تشرين 2021 session's per-subject counts,
        // measured from the bank's own session file.
        val block1Counts = mapOf(
            "الصدرية" to 10, "القلبية" to 14, "الهضمية والكبد" to 12,
            "الكلية والشوارد" to 7, "الغدية والسكري" to 7, "الدموية" to 5,
            "الخمجية" to 3, "الرثوية" to 6, "العصبية" to 4, "الطب النفسي" to 4,
            "الأطفال 1" to 10, "الأطفال 2" to 26, "الجلدية" to 12
        )
        val block2Counts = mapOf(
            "النسائية" to 23, "التوليد" to 25, "الجراحة العامة" to 17,
            "الجراحة البولية" to 6, "الجراحة العظمية" to 6,
            "الجراحة العصبية" to 2, "جراحة الأورام" to 2, "جراحة القلب" to 3,
            "جراحة الأوعية" to 2, "الجراحة التجميلية" to 3,
            "جراحة الأطفال" to 3, "جراحة الصدر" to 4,
            "العينية" to 12, "الأذنية" to 12
        )
        val questions = mutableListOf<ExamPoolQuestion>()
        var n = 0
        (block1Counts + block2Counts).forEach { (subject, count) ->
            repeat(count) {
                n++
                questions += q("NAT-2021-$n", subject, stem = "سؤال $subject رقم $n")
            }
        }
        assertEquals(240, questions.size)
        val split = ExamPoolBuilder.splitSessionByBlock(questions)
        assertEquals(ExamPoolBuilder.BLOCK_QUESTIONS, split.block1.size)
        assertEquals(ExamPoolBuilder.BLOCK_QUESTIONS, split.block2.size)
        assertEquals(0, split.unassigned.size)
    }

    @Test
    fun sessionExamKeepsFileOrderAndFiltersByBlock() {
        val questions = listOf(
            q("A", "القلبية", stem = "سؤال قلب"),
            q("B", "الجراحة العامة", stem = "سؤال جراحة"),
            q("C", "الأطفال 1", stem = "سؤال أطفال"),
            q("D", "العينية", stem = "سؤال عينية"),
            q("A", "القلبية", stem = "سؤال قلب مكرر")
        )
        val all = ExamPoolBuilder.sessionExam(questions, null)
        assertEquals(listOf("A", "B", "C", "D"), all.map { it.id })
        val block1 = ExamPoolBuilder.sessionExam(questions, 1)
        assertEquals(listOf("A", "C"), block1.map { it.id })
        val block2 = ExamPoolBuilder.sessionExam(questions, 2)
        assertEquals(listOf("B", "D"), block2.map { it.id })
    }

    @Test
    fun dashedSupportingSubjectNamesNormalizeIntoTheirBlocks() {
        // 1.2.92: the supporting pack's source files dash the
        // subject names; no subject may fall out of its block.
        assertEquals("الهضمية والكبد", ExamPoolBuilder.normalizeSubjectName("الهضمية-والكبد"))
        assertEquals("الأطفال 1", ExamPoolBuilder.normalizeSubjectName("الأطفال-1"))
        assertTrue(ExamPoolBuilder.scopeMatches(ExamScope.BLOCK_1, "الهضمية-والكبد"))
        assertTrue(ExamPoolBuilder.scopeMatches(ExamScope.BLOCK_1, "الأطفال-1"))
        assertTrue(ExamPoolBuilder.scopeMatches(ExamScope.BLOCK_1, "الأطفال-2"))
        assertTrue(ExamPoolBuilder.scopeMatches(ExamScope.BLOCK_1, "الكلية-والشوارد"))
        assertTrue(ExamPoolBuilder.scopeMatches(ExamScope.BLOCK_1, "الغدية-والسكري"))
        assertTrue(ExamPoolBuilder.scopeMatches(ExamScope.BLOCK_1, "الطب-النفسي"))
        assertTrue(ExamPoolBuilder.scopeMatches(ExamScope.BLOCK_2, "الجراحة-العامة"))
        assertTrue(ExamPoolBuilder.scopeMatches(ExamScope.BLOCK_2, "جراحة-الأطفال"))
        assertEquals(1, ExamPoolBuilder.blockOfSubject("الهضمية-والكبد"))
        assertEquals(2, ExamPoolBuilder.blockOfSubject("جراحة-القلب"))
    }

    @Test
    fun supportingPoolSplitsByTheRealBlocksAndMixedDedupes() {
        val supporting = listOf(
            q("PAR-1", "القلبية"), q("PAR-2", "الأطفال-1"),
            q("PAR-3", "التوليد"), q("PAR-4", "الجراحة-العامة"),
            q("PAR-5", "العينية"), q("PAR-6", "الجلدية")
        )
        assertEquals(
            listOf("PAR-1", "PAR-2", "PAR-6"),
            ExamPoolBuilder.buildPool(supporting, ExamScope.BLOCK_1).map { it.id }
        )
        assertEquals(
            listOf("PAR-3", "PAR-4", "PAR-5"),
            ExamPoolBuilder.buildPool(supporting, ExamScope.BLOCK_2).map { it.id }
        )
        // Mixed: national + supporting merged, an id served once.
        val mixed = supporting + q("NAT-1", "القلبية") + q("PAR-1", "القلبية")
        assertEquals(
            listOf("PAR-1", "PAR-2", "PAR-6", "NAT-1"),
            ExamPoolBuilder.buildPool(mixed, ExamScope.BLOCK_1).map { it.id }
        )
    }

    @Test
    fun passRuleIsSixtyPercentPerBlock() {
        assertTrue(ExamPoolBuilder.isPass(72, 120))
        assertFalse(ExamPoolBuilder.isPass(71, 120))
        assertTrue(ExamPoolBuilder.isPass(60, 100))
        assertFalse(ExamPoolBuilder.isPass(59, 100))
        assertFalse(ExamPoolBuilder.isPass(0, 0))
        assertEquals(60, ExamPoolBuilder.blockPercent(72, 120))
        assertEquals(0, ExamPoolBuilder.blockPercent(0, 0))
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
