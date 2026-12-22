package sy.medpro.watani.integration

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import sy.medpro.watani.data.QuestionDto
import sy.medpro.watani.ui.quiz.QuizScreen
import sy.medpro.watani.ui.theme.WataniTheme

/**
 * Layer 3 — build 1.2.71, companion fix proven by the Morhaf
 * investigation: an opened explanation used to COLLAPSE when its
 * card scrolled off-screen and back, because the open state lived
 * in a plain `remember` inside a keyless lazy item — disposal
 * destroyed it. The state must survive the scroll round-trip
 * inside the same session.
 *
 * The viewport is deliberately small and the stems deliberately
 * long, so question 1's card genuinely leaves the composition
 * when the list scrolls to the last question.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h600dp")
class QuizExplanationScrollIntegrationTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val context: Context =
        androidx.test.core.app.ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() {
        IntegrationTestSupport.ensureFirebaseApp(context)
        IntegrationTestSupport.clearLocalState(context)
    }

    @Test
    fun openedExplanationSurvivesScrollingAwayAndBack() {
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                QuizScreen(
                    title = "اختبار التمرير",
                    questions = QUESTIONS,
                    onBack = {},
                    sourcePath = "questions/الصدرية.json",
                    subjectName = "الصدرية"
                )
            }
        }
        composeRule.waitForIdle()

        // Answer question 1, then open its explanation.
        tapClickableWithText("إجابة 1-1")
        composeRule.waitUntil(timeoutMillis = WAIT_MS) {
            composeRule.onAllNodesWithText("إظهار الشرح")
                .fetchSemanticsNodes().isNotEmpty()
        }
        tapClickableWithText("إظهار الشرح")
        composeRule.waitUntil(timeoutMillis = WAIT_MS) {
            composeRule.onAllNodesWithText(EXPLANATION1, substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }

        // Scroll to the last question (lazy index: questions =
        // 0..7 since 1.2.100, no header item), then back to Q1.
        composeRule.onNode(hasScrollAction()).performScrollToIndex(LAST_INDEX)
        composeRule.waitForIdle()
        composeRule.onNode(hasScrollAction()).performScrollToIndex(0)
        composeRule.waitForIdle()

        // The explanation must STILL be open — no second tap.
        composeRule.onAllNodesWithText(EXPLANATION1, substring = true)
            .fetchSemanticsNodes()
            .also { nodes ->
                org.junit.Assert.assertTrue(
                    "explanation must still be open after the scroll round-trip",
                    nodes.isNotEmpty()
                )
            }
    }

    private fun tapClickableWithText(text: String) {
        composeRule.onNode(
            hasClickAction() and hasAnyDescendant(hasText(text)),
            useUnmergedTree = true
        ).performSemanticsAction(SemanticsActions.OnClick)
    }

    private companion object {
        const val WAIT_MS = 15_000L
        const val LAST_INDEX = 7
        const val EXPLANATION1 = "شرح التمرير المثبت رقم 1"

        val QUESTIONS: List<QuestionDto> = (1..8).map { n ->
            QuestionDto(
                id = "TST-SC-$n",
                text = "سؤال التمرير رقم $n — " +
                    "نص طويل للسؤال يُراد به أن تكون البطاقة أطول من الشاشة ".repeat(6),
                options = listOf("إجابة $n-1", "إجابة $n-2", "إجابة $n-3", "إجابة $n-4"),
                optionLabels = null,
                correct = 0,
                correctIndices = null,
                explanation = "شرح التمرير المثبت رقم $n",
                years = null,
                source = null,
                session = null,
                topics = null,
                free = null
            )
        }
    }
}
