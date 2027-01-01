package sy.medpro.watani.integration

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import sy.medpro.watani.data.QuestionDto
import sy.medpro.watani.data.QuizProgress
import sy.medpro.watani.data.QuizProgressKeys
import sy.medpro.watani.data.QuizProgressStore
import sy.medpro.watani.ui.quiz.QuizScreen
import sy.medpro.watani.ui.theme.WataniTheme

/**
 * 1.2.117 — مؤقت السؤال والمتوسط على الشاشة الحقيقية: جلسة
 * محفوظة فيها سؤالان مجابان بزمنين معلومين (10ث و20ث) ووقت
 * جلسة 45ث. عند الفتح: زمن كل سؤال ظاهر على بطاقته، المتوسط
 * 15ث (30÷2، لا على مجموع الأسئلة)، ووقت الجلسة مستعاد.
 * إعادة التقدم تصفّر الكل: المتوسط شرطة والجلسة 0:00.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w800dp-h2400dp")
class Timer117IntegrationTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() {
        IntegrationTestSupport.ensureFirebaseApp(context)
        IntegrationTestSupport.clearLocalState(context)
        val prefsDir = File(context.dataDir, "shared_prefs")
        prefsDir.listFiles()?.forEach { file ->
            if (file.name.startsWith("watani_quiz_progress")) file.delete()
        }
        context.getSharedPreferences("watani_quiz_progress", Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    @Test
    fun restoredTimesAverageAndSessionShowThenResetClears() {
        val quizKey = QuizProgressKeys.quizKey(SOURCE, SUBJECT, TITLE)
        QuizProgressStore.save(
            context,
            quizKey,
            QuizProgress(
                answers = mapOf("id:TST-TM-1" to 1, "id:TST-TM-2" to 0),
                questionTimes = mapOf("id:TST-TM-1" to 10, "id:TST-TM-2" to 20),
                sessionSeconds = 45
            ),
            presentQuestionKeys = QUESTIONS.map { "id:${it.id}" }.toSet()
        )
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                QuizScreen(
                    title = TITLE,
                    questions = QUESTIONS,
                    onBack = {},
                    sourcePath = SOURCE,
                    subjectName = SUBJECT
                )
            }
        }
        IntegrationTestSupport.pumpSettle(composeRule)
        // المتوسط 15ث وزمنا السؤالين على بطاقتيهما.
        IntegrationTestSupport.pumpUntil(composeRule, WAIT_MS) {
            texts().contains("15ث") &&
                texts().any { it.contains("زمن الحل: 10ث") } &&
                texts().any { it.contains("زمن الحل: 20ث") }
        }
        // وقت الجلسة مستعاد من 45ث (قد يتقدم ثانية أثناء العرض).
        assertTrue(
            "session time not restored: ${texts()}",
            texts().any { it == "0:45" || it == "0:46" || it == "0:47" }
        )
        // إعادة التقدم تصفّر الأزمنة والمتوسط ووقت الجلسة.
        tapClickableWithDescription("إعادة تعيين")
        IntegrationTestSupport.pumpSettle(composeRule)
        tapClickableWithText("إعادة التعيين")
        IntegrationTestSupport.pumpUntil(composeRule, WAIT_MS) {
            texts().contains("—") && texts().contains("0:00")
        }
    }

    private fun texts(): List<String> =
        composeRule.onAllNodesWithText("", substring = true)
            .fetchSemanticsNodes()
            .flatMap { node ->
                if (SemanticsProperties.Text in node.config) {
                    node.config[SemanticsProperties.Text].map { it.text }
                } else {
                    emptyList()
                }
            }

    private fun tapClickableWithText(text: String) {
        val collection = composeRule.onAllNodes(
            hasClickAction() and hasAnyDescendant(hasText(text)),
            useUnmergedTree = true
        )
        val count = collection.fetchSemanticsNodes().size
        assertTrue("no clickable node contains: $text", count > 0)
        collection[count - 1].performSemanticsAction(SemanticsActions.OnClick)
    }

    private fun tapClickableWithDescription(description: String) {
        val collection = composeRule.onAllNodes(
            hasClickAction() and hasAnyDescendant(hasContentDescription(description)),
            useUnmergedTree = true
        )
        val count = collection.fetchSemanticsNodes().size
        assertTrue("no clickable node described: $description", count > 0)
        collection[count - 1].performSemanticsAction(SemanticsActions.OnClick)
    }

    companion object {
        @JvmStatic
        @org.junit.BeforeClass
        fun raiseIdlingTimeouts() {
            IntegrationTestSupport.raiseIdlingTimeouts()
        }

        const val WAIT_MS = 15_000L
        const val SOURCE = "questions/القلبية-timer117.json"
        const val TITLE = "موضوع المؤقت التجريبي"
        const val SUBJECT = "القلبية"

        val QUESTIONS: List<QuestionDto> = listOf(
            fixtureQuestion(1, correct = 1),
            fixtureQuestion(2, correct = 0),
            fixtureQuestion(3, correct = 2),
            fixtureQuestion(4, correct = 3)
        )

        fun fixtureQuestion(n: Int, correct: Int): QuestionDto = QuestionDto(
            id = "TST-TM-$n",
            text = "نص سؤال المؤقت رقم $n",
            options = listOf("خيار $n-1", "خيار $n-2", "خيار $n-3", "خيار $n-4"),
            optionLabels = null,
            correct = correct,
            correctIndices = null,
            explanation = "شرح سؤال المؤقت رقم $n",
            years = null,
            source = null,
            session = null,
            topics = null,
            free = null
        )
    }
}
