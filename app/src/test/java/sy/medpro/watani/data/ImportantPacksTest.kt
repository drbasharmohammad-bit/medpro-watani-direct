package sy.medpro.watani.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import sy.medpro.watani.ui.simulator.ExamPoolBuilder
import sy.medpro.watani.ui.simulator.ExamScope
import sy.medpro.watani.ui.simulator.ExamSource

/**
 * «دمشق هامة» + «بورد هامة» (1.2.104): the bundled packs load
 * through the production reader with their real counts, every
 * question is usable and block-2 scoped, subject aliases resolve
 * to the pack subjects, and no student-facing text names a
 * deeper source.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ImportantPacksTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun damascusPackCarries1825UsableBlock2Questions() {
        val questions = ImportantPacks.damascus(context)
        assertEquals(ImportantPacks.DAMASCUS_COUNT, questions.size)
        assertEquals(1825, questions.size)
        assertEquals(questions.size, questions.map { it.id }.toSet().size)
        assertTrue(questions.all { it.id?.startsWith("DAM-") == true })
        assertTrue(
            questions.all {
                ExamPoolBuilder.scopeMatches(ExamScope.BLOCK_2, it.subject ?: "")
            }
        )
        val subjects = importantSubjects(questions)
        assertEquals(14, subjects.size)
        assertEquals(1825, subjects.sumOf { it.second })
    }

    @Test
    fun boardPackCarries350UsableBlock2Questions() {
        val questions = ImportantPacks.board(context)
        assertEquals(ImportantPacks.BOARD_COUNT, questions.size)
        assertEquals(350, questions.size)
        assertEquals(questions.size, questions.map { it.id }.toSet().size)
        assertTrue(
            questions.all {
                ExamPoolBuilder.scopeMatches(ExamScope.BLOCK_2, it.subject ?: "")
            }
        )
        assertEquals(350, importantSubjects(questions).sumOf { it.second })
    }

    @Test
    fun noDeeperSourceNamedInStudentText() {
        val all = ImportantPacks.damascus(context) + ImportantPacks.board(context)
        assertTrue(
            all.none {
                val text = ((it.stem ?: "") + (it.explanation ?: "")).lowercase()
                "medboss" in text || "ميدبوس" in text
            }
        )
    }

    @Test
    fun subjectAliasesAndTopicGroupingResolve() {
        val questions = ImportantPacks.damascus(context)
        assertEquals("التوليد", importantPackSubject("طب التوليد"))
        assertEquals("الأذنية", importantPackSubject("أذن أنف حنجرة"))
        assertEquals("العينية", importantPackSubject("أمراض العين وجراحتها"))
        val topics = importantTopicsFor(questions, "طب التوليد")
        assertTrue(topics.isNotEmpty())
        assertEquals(120, topics.sumOf { it.second })
        val oneTopic = importantQuestionsFor(questions, "التوليد", topics.first().first)
        assertEquals(topics.first().second, oneTopic.size)
        assertTrue(oneTopic.all { it.subject == "التوليد" && it.topic == topics.first().first })
        assertEquals(
            120,
            importantQuestionsFor(questions, "طب التوليد", null).size
        )
        assertTrue(importantTopicsFor(questions, "القلبية").isEmpty())
    }

    @Test
    fun packQuestionConvertsToGradableQuizQuestion() {
        val dto = ImportantPacks.damascus(context).first().toImportantQuestionDto()
        assertEquals(
            listOf(dto.correct),
            getCorrectIndices(dto, dto.options).map { it as Any }
        )
        assertTrue((dto.whyCorrect ?: "").isNotBlank())
    }

    @Test
    fun simulatorSourcesAreExactlyTheFourOrdered() {
        assertEquals(
            listOf(
                ExamSource.NATIONAL,
                ExamSource.BOARD,
                ExamSource.DAMASCUS,
                ExamSource.SUPPORTING
            ),
            ExamSource.entries
        )
    }
}
