package sy.medpro.watani.integration

import android.content.Context
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.activity.ComponentActivity
import java.io.File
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
        composeRule.onAllNodesWithText("100٪", substring = true)
            .fetchSemanticsNodes().let { assertTrue(it.isNotEmpty()) }

        leaveQuiz()
        returnToQuiz()

        // The restore is asynchronous (disk read off the main
        // thread): wait for the header to show the saved answer.
        IntegrationTestSupport.pumpUntil(composeRule, WAIT_MS) { progressShows(1, 4) }
        IntegrationTestSupport.pumpUntil(composeRule, WAIT_MS) {
            composeRule.onAllNodesWithText("100٪", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun resetClearsTheScreenAndTheStore() {
        composeHarness(sourcePath = "questions/القلبية-reset.json")
        answerQuestion(correctOptionText = "خيار 1-2")
        assertProgress(answered = 1, total = 4)

        tapClickableWithDescription("إعادة تعيين")
        // Frozen clock: pump so the confirm dialog composes before
        // its own button is fetched (under the old auto-advancing
        // clock the fetch's internal idle wait did this implicitly).
        IntegrationTestSupport.pumpSettle(composeRule)
        tapClickableWithText("إعادة التعيين")
        IntegrationTestSupport.pumpUntil(composeRule, WAIT_MS) { progressShows(0, 4) }

        // The store is wiped too: leaving and returning must NOT
        // resurrect the answer.
        leaveQuiz()
        returnToQuiz()
        IntegrationTestSupport.pumpSettle(composeRule)
        assertProgress(answered = 0, total = 4)
    }

    @Test
    fun shuffleKeepsEveryAnswerBoundToItsQuestion() {
        composeHarness(sourcePath = "questions/القلبية-shuffle.json")
        // Answer question 3 (its correct option is index 2).
        // Wave-5 cure #2 (run 47103375266, all 3 attempts): the old
        // performScrollToNode here died with OutOfMemoryError —
        // its search loop (ActionsKt.findMatchInHierarchy, per the
        // run's XML stack) walks the whole semantics hierarchy on
        // every iteration, and under this class's FROZEN clock the
        // scroll it drives never progresses, so the target never
        // enters composition, the loop never exits, and every walk
        // appends Robolectric ShadowTrace sections until the heap
        // is gone. FullDawraOfflineIntegrationTest — the repo's
        // proven pattern against this same QuizScreen under the
        // same frozen clock — never searches: it jumps the lazy
        // list straight to the item index (header card = item 0,
        // Q1 = 1, Q2 = 2, Q3 = 3) and pumps. Applied literally here.
        composeRule.onNode(hasScrollAction())
            .performScrollToIndex(Q3_ITEM_INDEX)
        IntegrationTestSupport.pumpSettle(composeRule)
        tapClickableWithText("خيار 3-3")
        // The progress header is a LazyColumn item: scrolled off
        // while answering question 3, it is not composed and can
        // never be asserted on — scroll back BEFORE asserting
        // (this ordering bug, not the app, failed this test in
        // run 46869535783: its own dump showed the header absent
        // and question 3 correctly answered).
        composeRule.onNode(hasScrollAction())
            .performScrollToIndex(HEADER_ITEM_INDEX)
        IntegrationTestSupport.pumpSettle(composeRule)
        assertProgress(answered = 1, total = 4)
        tapClickableWithDescription("خلط الأسئلة")
        IntegrationTestSupport.pumpSettle(composeRule)

        assertProgress(answered = 1, total = 4)
        // The binding proof, twice over — through the app's own
        // state, not semantics archaeology (two runs hunted a
        // Selected property the option row's merged semantics do
        // not expose as one node):
        //
        // (1) The screen's DERIVED score, recomputed from the
        //     answer map after the reorder, still credits the
        //     answer as correct. A position-bound answer would
        //     have landed on whichever question took slot 3 —
        //     correct index 1, 0 or 3 — and scored 0 instead.
        IntegrationTestSupport.pumpUntil(composeRule, WAIT_MS) {
            composeRule.onAllNodesWithText("100٪", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        // (2) The durable store itself: this quiz's entry maps
        //     question TST-QP-3 — by its own id — to option
        //     index 2, exactly one answer in the entry.
        val quizKey = sy.medpro.watani.data.QuizProgressKeys.quizKey(
            "questions/القلبية-shuffle.json", SUBJECT, TITLE
        )
        IntegrationTestSupport.pumpUntil(composeRule, WAIT_MS) {
            sy.medpro.watani.data.QuizProgressStore.load(context, quizKey)
                ?.answers == mapOf("id:TST-QP-3" to 2)
        }
    }

    @Test
    // Short viewport (the class-level h1280dp fits this 4-question
    // list entirely, so it cannot scroll and no position is ever
    // recorded): at h400dp Q3 can become the first visible item,
    // which is what the tracker saves and the restore returns to.
    @Config(qualifiers = "w800dp-h400dp")
    fun scrollPositionSurvivesLeavingAndReturning() {
        // 1.2.75 universal resume: scroll to Q3 (item 3 — the
        // header card is item 0) and let the debounced scroll
        // tracker save it; leaving and returning must land back
        // on that same question, not at the top.
        composeHarness(sourcePath = "questions/القلبية-position.json")
        composeRule.onNode(hasScrollAction())
            .performScrollToIndex(Q3_ITEM_INDEX)
        IntegrationTestSupport.pumpSettle(composeRule)
        val quizKey = sy.medpro.watani.data.QuizProgressKeys.quizKey(
            "questions/القلبية-position.json", SUBJECT, TITLE
        )
        IntegrationTestSupport.pumpUntil(composeRule, WAIT_MS) {
            sy.medpro.watani.data.QuizProgressStore.load(context, quizKey)
                ?.lastQuestionKey == "id:TST-QP-3"
        }

        leaveQuiz()
        returnToQuiz()

        // The restore is asynchronous (disk read off the main
        // thread) and scrolls the list back to Q3: its stem is
        // composed and visible again.
        IntegrationTestSupport.pumpUntil(composeRule, WAIT_MS) {
            composeRule.onAllNodesWithText(STEM3, substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        // The restore must not clobber the position it read.
        IntegrationTestSupport.pumpUntil(composeRule, WAIT_MS) {
            sy.medpro.watani.data.QuizProgressStore.load(context, quizKey)
                ?.lastQuestionKey == "id:TST-QP-3"
        }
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
        // Wave-5 root fix for this class's attempt-1 AppNotIdle /
        // ComposeTimeout failures (run 47087267984): QuizScreen
        // runs a PERPETUAL per-question timer loop —
        // QuizScreen.kt's LaunchedEffect(selectedAnswers.size) {
        // while (true) { delay(1000); activeQuestionTimerSeconds++ } }
        // — so with the default auto-advancing test clock,
        // waitForIdle/waitUntil chase a fresh tick forever and the
        // wait starves past Espresso's policy timeout on a loaded
        // runner. FullDawraOfflineIntegrationTest proved the cure
        // against this very loop («The per-question timer loop
        // never idles on its own»): freeze the clock BEFORE
        // setContent and pump virtual time manually
        // (pumpSettle / pumpUntil in IntegrationTestSupport).
        // Every assertion below is unchanged.
        composeRule.mainClock.autoAdvance = false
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
        IntegrationTestSupport.pumpSettle(composeRule)
    }

    private fun leaveQuiz() {
        composeRule.runOnUiThread { inQuiz.value = false }
        IntegrationTestSupport.pumpSettle(composeRule)
    }

    private fun returnToQuiz() {
        composeRule.runOnUiThread { inQuiz.value = true }
        IntegrationTestSupport.pumpSettle(composeRule)
    }

    private fun answerQuestion(correctOptionText: String) {
        tapClickableWithText(correctOptionText)
        IntegrationTestSupport.pumpSettle(composeRule)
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


    /** 1.2.100: shuffle/reset are top-bar icons now — tap by
     * their content description, same deepest-clickable rule. */
    private fun tapClickableWithDescription(description: String) {
        val collection = composeRule.onAllNodes(
            hasClickAction() and hasAnyDescendant(hasContentDescription(description)),
            useUnmergedTree = true
        )
        val count = collection.fetchSemanticsNodes().size
        assertTrue("no clickable node described: $description", count > 0)
        collection[count - 1].performSemanticsAction(SemanticsActions.OnClick)
    }

    private fun progressShows(answered: Int, total: Int): Boolean =
        composeRule.onAllNodesWithText("$answered/$total", substring = true)
            .fetchSemanticsNodes().isNotEmpty()

    private fun assertProgress(answered: Int, total: Int) {
        try {
            IntegrationTestSupport.pumpUntil(composeRule, WAIT_MS) { progressShows(answered, total) }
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

    private fun nodeText(node: SemanticsNode): String =
        if (SemanticsProperties.Text in node.config) {
            node.config[SemanticsProperties.Text].joinToString("") { it.text }
        } else {
            ""
        }

    // NOT private: JUnit only accepts a PUBLIC static @BeforeClass,
    // and @JvmStatic inside a private companion generates a private
    // static, which JUnit rejects at class validation (the exact
    // trap Paywall1271IntegrationTest's companion documents).
    companion object {
        /**
         * Wave-5 (run 47087267984): this class had NO idling policy
         * at all — it ran under Espresso's 60-second default while
         * four sibling classes carried the only copies of the
         * 3-minute policy. Install the ONE shared policy (see
         * IntegrationTestSupport.raiseIdlingTimeouts).
         */
        @JvmStatic
        @org.junit.BeforeClass
        fun raiseIdlingTimeouts() {
            IntegrationTestSupport.raiseIdlingTimeouts()
        }

        /** Lazy-list item indices in QuizScreen's LazyColumn:
         * the header card is item 0, then one item per question
         * (Q3 = item 3) — the same layout FullDawraOffline proved
         * with its Q3_ITEM_INDEX = 3. */
        const val HEADER_ITEM_INDEX = 0
        const val Q3_ITEM_INDEX = 2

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
