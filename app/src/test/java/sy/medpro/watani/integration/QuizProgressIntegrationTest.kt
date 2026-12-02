package sy.medpro.watani.integration

import android.content.Context
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.activity.ComponentActivity
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
 * Layer 3 — build 1.2.71, Dr. Morhaf's recommendation end to end
 * against the REAL [QuizScreen]:
 *
 *  - answer → leave the quiz (the production navigation shape: the
 *    quiz branch leaves the composition, exactly like
 *    MainActivity's `when(screenState)` swap) → return: the answers
 *    are still there and the score is recomputed from them;
 *  - «إعادة تعيين» wipes this quiz's saved progress (screen AND
 *    store — a later return still starts at zero);
 *  - «خلط الأسئلة» reorders the questions while every answer stays
 *    bound to ITS question (keyed by the question's own id, never
 *    by its presented index).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w800dp-h1280dp")
class QuizProgressIntegrationTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val context: Context =
        androidx.test.core.app.ApplicationProvider.getApplicationContext()

    private lateinit var inQuiz: MutableState<Boolean>

    @Before
    fun setUp() {
        IntegrationTestSupport.ensureFirebaseApp(context)
        IntegrationTestSupport.clearLocalState(context)
        // The progress store is per-account prefs; wipe any file of
        // its family so each test starts from a clean store.
        val prefsDir = File(context.dataDir, "shared_prefs")
        prefsDir.listFiles()?.forEach { file ->
            if (file.name.startsWith("watani_quiz_progress")) file.delete()
        }
        context.getSharedPreferences("watani_quiz_progress", Context.MODE_PRIVATE)
            .edit().clear().commit()
        inQuiz = mutableStateOf(true)
    }

    @Test
    fun answersSurviveLeavingAndReturning_andScoreIsRecomputed() {
        composeHarness(sourcePath = "questions/القلبية-answers.json")
        answerQuestion(correctOptionText = "خيار 1-2")
        assertProgress(answered = 1, total = 4)
        composeRule.onAllNodesWithText("100% (1 صحيحة)", substring = true)
            .fetchSemanticsNodes().let { assertTrue(it.isNotEmpty()) }

        leaveQuiz()
        returnToQuiz()

        // The restore is asynchronous (disk read off the main
        // thread): wait for the header to show the saved answer.
        composeRule.waitUntil(timeoutMillis = WAIT_MS) { progressShows(1, 4) }
        composeRule.waitUntil(timeoutMillis = WAIT_MS) {
            composeRule.onAllNodesWithText("100% (1 صحيحة)", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun resetClearsTheScreenAndTheStore() {
        composeHarness(sourcePath = "questions/القلبية-reset.json")
        answerQuestion(correctOptionText = "خيار 1-2")
        assertProgress(answered = 1, total = 4)

        tapClickableWithText("إعادة تعيين")
        tapClickableWithText("إعادة التعيين")
        composeRule.waitUntil(timeoutMillis = WAIT_MS) { progressShows(0, 4) }

        // The store is wiped too: leaving and returning must NOT
        // resurrect the answer.
        leaveQuiz()
        returnToQuiz()
        composeRule.waitForIdle()
        assertProgress(answered = 0, total = 4)
    }

    @Test
    fun shuffleKeepsEveryAnswerBoundToItsQuestion() {
        composeHarness(sourcePath = "questions/القلبية-shuffle.json")
        // Answer question 3 (its correct option is index 2).
        composeRule.onNode(hasScrollAction())
            .performScrollToNode(hasText(STEM3))
        tapClickableWithText("خيار 3-3")
        // The progress header is a LazyColumn item: scrolled off
        // while answering question 3, it is not composed and can
        // never be asserted on — scroll back BEFORE asserting
        // (this ordering bug, not the app, failed this test in
        // run 46869535783: its own dump showed the header absent
        // and question 3 correctly answered).
        composeRule.onNode(hasScrollAction())
            .performScrollToNode(hasText("المُنجز", substring = true))
        assertProgress(answered = 1, total = 4)
        tapClickableWithText("خلط الأسئلة")
        composeRule.waitForIdle()

        assertProgress(answered = 1, total = 4)
        // Bring question 3's card into the composed window before
        // walking the tree: after the shuffle it can sit below the
        // fold, and an uncomposed card contributes no radio to
        // the walk (run 46872550076: the walk found 0 selected
        // radios for exactly this reason).
        composeRule.onNode(hasScrollAction())
            .performScrollToNode(hasText(STEM3))
        composeRule.waitForIdle()
        // Exactly one selected radio in the whole tree, and it sits
        // inside question 3's card (after its stem, before the next
        // question's stem).
        val ordered = semanticsWalk()
        val selectedRadios = ordered.filter { isSelectedRadio(it) }
        assertEquals("exactly one answered option", 1, selectedRadios.size)
        val stem3Index = ordered.indexOfFirst { nodeText(it) == STEM3 }
        assertTrue("question 3 stem must be composed", stem3Index >= 0)
        val radioIndex = ordered.indexOf(selectedRadios.single())
        val nextStemIndex = ordered.withIndex()
            .firstOrNull { (i, n) -> i > stem3Index && ALL_STEMS.any { it == nodeText(n) } }
            ?.index ?: ordered.size
        assertTrue("the selected radio must follow question 3's stem", radioIndex > stem3Index)
        assertTrue("the selected radio must stay inside question 3's card", radioIndex < nextStemIndex)
    }

    // -----------------------------------------------------------------

    private fun composeHarness(sourcePath: String) {
        // A DISTINCT quiz identity per test: the progress store's
        // in-memory cache can outlive the @Before prefs wipe
        // inside one Robolectric sandbox, and a shared quiz key
        // let one test's saved answers restore into the next
        // (run 46869535783: two tests opened to a header already
        // showing 2/4 — a previous test's save plus their own tap).
        val questions = QUESTIONS
        val showQuiz = inQuiz
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                if (showQuiz.value) {
                    QuizScreen(
                        title = TITLE,
                        questions = questions,
                        onBack = {},
                        sourcePath = sourcePath,
                        subjectName = SUBJECT
                    )
                } else {
                    androidx.compose.material3.Text("شاشة أخرى")
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun leaveQuiz() {
        composeRule.runOnUiThread { inQuiz.value = false }
        composeRule.waitForIdle()
    }

    private fun returnToQuiz() {
        composeRule.runOnUiThread { inQuiz.value = true }
        composeRule.waitForIdle()
    }

    private fun answerQuestion(correctOptionText: String) {
        tapClickableWithText(correctOptionText)
        composeRule.waitForIdle()
    }

    private fun tapClickableWithText(text: String) {
        // The DEEPEST matching node wins: fetch order is pre-order
        // (ancestors first), and an ancestor container can carry a
        // click action of its own — the first match is not
        // necessarily the control that owns the text (the option
        // Surface, the chip). Taking the last match targets the
        // innermost clickable that contains the text.
        val collection = composeRule.onAllNodes(
            hasClickAction() and hasAnyDescendant(hasText(text)),
            useUnmergedTree = true
        )
        val count = collection.fetchSemanticsNodes().size
        assertTrue("no clickable node contains: $text", count > 0)
        collection[count - 1].performSemanticsAction(SemanticsActions.OnClick)
    }

    private fun progressShows(answered: Int, total: Int): Boolean =
        composeRule.onAllNodesWithText("نجز: $answered / $total", substring = true)
            .fetchSemanticsNodes().isNotEmpty()

    private fun assertProgress(answered: Int, total: Int) {
        try {
            composeRule.waitUntil(timeoutMillis = WAIT_MS) { progressShows(answered, total) }
        } catch (e: androidx.compose.ui.test.ComposeTimeoutException) {
            // Self-diagnosing: the failure message carries the
            // semantics tree's texts AND the progress store's raw
            // persisted book, so a CI failure separates «the store
            // holds it» from «the screen shows it» in one read.
            val book = context
                .getSharedPreferences("watani_quiz_progress", Context.MODE_PRIVATE)
                .all
            throw AssertionError(
                "progress $answered/$total never showed; store book: $book; tree:\n" +
                    dumpTree(),
                e
            )
        }
    }

    private fun dumpTree(): String {
        val sb = StringBuilder()
        fun walk(node: SemanticsNode, depth: Int) {
            val text = nodeText(node)
            val click = if (SemanticsActions.OnClick in node.config) " [click]" else ""
            if (text.isNotEmpty() || click.isNotEmpty()) {
                sb.append("  ".repeat(depth)).append(text).append(click).append('\n')
            }
            node.children.forEach { walk(it, depth + 1) }
        }
        walk(composeRule.onRoot(useUnmergedTree = true).fetchSemanticsNode(), 0)
        return sb.toString()
    }

    private fun semanticsWalk(): List<SemanticsNode> {
        val ordered = mutableListOf<SemanticsNode>()
        fun walk(node: SemanticsNode) {
            ordered += node
            node.children.forEach(::walk)
        }
        walk(composeRule.onRoot(useUnmergedTree = true).fetchSemanticsNode())
        return ordered
    }

    private fun nodeText(node: SemanticsNode): String =
        if (SemanticsProperties.Text in node.config) {
            node.config[SemanticsProperties.Text].joinToString("") { it.text }
        } else {
            ""
        }

    private fun isSelectedRadio(node: SemanticsNode): Boolean {
        // The Selected state is what binds an answer to its
        // option; requiring a specific Role on the SAME node was
        // wrong — the option row's selectable semantics and the
        // RadioButton's own semantics merge across nodes, and
        // run 46876596434's walk found the answered card composed
        // with no node carrying both properties at once. Any
        // node reporting Selected=true inside the card is the
        // answered option's mark.
        return if (SemanticsProperties.Selected in node.config) {
            node.config[SemanticsProperties.Selected]
        } else {
            false
        }
    }

    private companion object {
        const val WAIT_MS = 15_000L
        const val TITLE = "موضوع التقدم التجريبي"
        const val SUBJECT = "القلبية"
        const val STEM3 = "نص سؤال التقدم رقم 3"

        val ALL_STEMS = listOf(
            "نص سؤال التقدم رقم 1",
            "نص سؤال التقدم رقم 2",
            STEM3,
            "نص سؤال التقدم رقم 4"
        )

        /** Correct indices vary per question: Q1→1, Q2→0, Q3→2, Q4→3. */
        val QUESTIONS: List<QuestionDto> = listOf(
            fixtureQuestion(1, correct = 1),
            fixtureQuestion(2, correct = 0),
            fixtureQuestion(3, correct = 2),
            fixtureQuestion(4, correct = 3)
        )

        fun fixtureQuestion(n: Int, correct: Int): QuestionDto = QuestionDto(
            id = "TST-QP-$n",
            text = "نص سؤال التقدم رقم $n",
            options = listOf("خيار $n-1", "خيار $n-2", "خيار $n-3", "خيار $n-4"),
            optionLabels = null,
            correct = correct,
            correctIndices = null,
            explanation = "شرح سؤال التقدم رقم $n",
            years = null,
            source = null,
            session = null,
            topics = null,
            free = null
        )
    }
}
