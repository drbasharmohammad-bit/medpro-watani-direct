package sy.medpro.watani.integration

import android.content.Context
import android.util.Base64
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import sy.medpro.watani.data.QuestionDto
import sy.medpro.watani.data.UworldEnrichDto
import sy.medpro.watani.ui.quiz.EXPLANATION_FIGURE_DESCRIPTION
import sy.medpro.watani.ui.quiz.QUESTION_FIGURE_DESCRIPTION
import sy.medpro.watani.ui.quiz.QuestionCard
import sy.medpro.watani.ui.theme.WataniTheme

/**
 * Layer 3 — the 1.2.65 end-to-end proof the doctor required before
 * delivery: a REAL stem-image question restored to the bank on
 * 1 Dec 2026 (UW-2025-CARD-001, cardiology — a 78-year-old with
 * syncope whose ECG strip is the figure the stem is solved from),
 * carrying its REAL published enrichment record, is played in the
 * REAL [QuestionCard]:
 *
 *  - BEFORE any answer, the question area already draws the stem
 *    figure (20551.webp) and the attached figure (19778.webp),
 *    above the options — the student never answers blind.
 *  - The three explanation figures and the responder statistics
 *    stay hidden until the answer is revealed, then appear.
 *
 * The figure cache is seeded with decodable bytes under the record's
 * real file names, so the production loader path (local cache ->
 * decode -> Image) is what runs; no network is touched.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w800dp-h1280dp")
class QuestionFiguresPreAnswerIntegrationTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() {
        IntegrationTestSupport.ensureFirebaseApp(context)
        IntegrationTestSupport.clearLocalState(context)
        val dir = File(context.filesDir, "uwenrich_media").apply { mkdirs() }
        val png = Base64.decode(TINY_PNG_B64, Base64.DEFAULT)
        FIGURE_FILES.forEach { File(dir, it).writeBytes(png) }
    }

    @Test
    fun stemFigureIsDrawnWithTheQuestionBeforeAnswering() {
        val record = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()
            .adapter(UworldEnrichDto::class.java).fromJson(REAL_RECORD_JSON)!!
        val question = proofQuestion()
        composeRule.setContent {
            var selected by remember { mutableStateOf<Int?>(null) }
            var answered by remember { mutableStateOf(false) }
            WataniTheme(darkTheme = false) {
                QuestionCard(
                    questionNumber = 1,
                    question = question,
                    options = question.options.orEmpty(),
                    selectedOption = selected,
                    correctIndices = listOf(CORRECT_INDEX),
                    isAnswered = answered,
                    subjectLabel = "القلبية",
                    enrichment = record,
                    onOptionSelected = { idx ->
                        selected = idx
                        answered = true
                    }
                )
            }
        }

        // Before answering: the stem + attached figures are drawn.
        composeRule.waitUntil(timeoutMillis = WAIT_MS) {
            composeRule.onAllNodesWithContentDescription(
                QUESTION_FIGURE_DESCRIPTION, useUnmergedTree = true
            ).fetchSemanticsNodes().size == 2
        }
        assertFigureSitsAboveTheOptions()
        // …and nothing of the explanation shows yet: no explanation
        // figures, no statistics block.
        composeRule.onAllNodesWithContentDescription(
            EXPLANATION_FIGURE_DESCRIPTION, useUnmergedTree = true
        ).assertCountEquals(0)
        composeRule.onNodeWithText("إحصائيات المجاوبين").assertDoesNotExist()

        // Answer the question (the correct option), then reveal.
        composeRule.onNode(
            hasClickAction() and hasAnyDescendant(hasText("أتروبين", substring = true)),
            useUnmergedTree = true
        ).performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitUntil(timeoutMillis = WAIT_MS) {
            composeRule.onAllNodesWithText("إظهار الشرح")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNode(
            hasClickAction() and hasAnyDescendant(hasText("إظهار الشرح")),
            useUnmergedTree = true
        ).performSemanticsAction(SemanticsActions.OnClick)

        // After the reveal: the three explanation figures and the
        // statistics appear; the question figures stay where they were.
        composeRule.waitUntil(timeoutMillis = WAIT_MS) {
            composeRule.onAllNodesWithContentDescription(
                EXPLANATION_FIGURE_DESCRIPTION, useUnmergedTree = true
            ).fetchSemanticsNodes().size == 3
        }
        composeRule.onNodeWithText("إحصائيات المجاوبين").assertExists()
        composeRule.onNodeWithText("أجاب عن هذا السؤال 5071 طالبًا", substring = true)
            .assertExists()
        composeRule.onAllNodesWithContentDescription(
            QUESTION_FIGURE_DESCRIPTION, useUnmergedTree = true
        ).assertCountEquals(2)
    }

    /** The real published question (Arabic stem and options verbatim
     * from uworld/القلبية.json; the explanation is its opening, which
     * itself names the ECG finding the stem figure shows). */
    private fun proofQuestion(): QuestionDto = QuestionDto(
        id = "UW-2025-CARD-001",
        text = "رجل عمره 78 سنة أُحضر إلى قسم الطوارئ بعد نوبة إغماء قصيرة. " +
            "منذ أمس، وهو متعب ودوار. المريض ليس لديه ألم صدر أو خفقان. " +
            "لديه تاريخ مرضي لارتفاع ضغط الدم ومرض شريان تاجي مستقر وداء " +
            "سكري من النمط الثاني وفرط الدهون. ضغط الدم 82/44 ملم زئبق. " +
            "يُظهر تخطيط القلب بطء قلب جيبيًا. ما التدبير الأولي الأنسب؟",
        options = OPTIONS,
        optionLabels = listOf("أ", "ب", "ج", "د", "هـ"),
        correct = CORRECT_INDEX,
        correctIndices = null,
        explanation = "يُظهر تخطيط القلب لدى هذا المريض بطء قلب جيبيًا بمعدل قلب " +
            "حوالي 30/دقيقة، مما يفسر أعراضه الأخيرة من التعب والدوار " +
            "والإغماء. يجب أن يشمل التدبير الأولي لبطء القلب العرضي الأتروبين.",
        years = listOf(2025),
        source = "UWorld 2025",
        session = null,
        topics = null,
        free = false
    )


    /** Composition-order proof: depth-first semantics order
     * (= layout order in the card column) — the first question
     * figure precedes the first option. */
    private fun assertFigureSitsAboveTheOptions() {
        // …above the options: in the semantics tree's composition
        // order (depth-first = layout order inside the card's
        // column), the first figure precedes the first option.
        val ordered = mutableListOf<androidx.compose.ui.semantics.SemanticsNode>()
        fun walk(node: androidx.compose.ui.semantics.SemanticsNode) {
            ordered += node
            node.children.forEach(::walk)
        }
        walk(composeRule.onRoot(useUnmergedTree = true).fetchSemanticsNode())
        fun descriptions(node: androidx.compose.ui.semantics.SemanticsNode): List<String> =
            if (androidx.compose.ui.semantics.SemanticsProperties.ContentDescription in node.config) {
                node.config[androidx.compose.ui.semantics.SemanticsProperties.ContentDescription]
            } else {
                emptyList()
            }
        fun nodeText(node: androidx.compose.ui.semantics.SemanticsNode): String =
            if (androidx.compose.ui.semantics.SemanticsProperties.Text in node.config) {
                node.config[androidx.compose.ui.semantics.SemanticsProperties.Text]
                    .joinToString("") { it.text }
            } else {
                ""
            }
        val firstFigure = ordered.indexOfFirst {
            QUESTION_FIGURE_DESCRIPTION in descriptions(it)
        }
        val firstOption = ordered.indexOfFirst { nodeText(it).contains(OPTIONS[0]) }
        assertTrue("figure node must exist", firstFigure >= 0)
        assertTrue("option node must exist", firstOption >= 0)
        assertTrue("figure must sit above the options", firstFigure < firstOption)
    }

    // NOT private: JUnit only accepts a PUBLIC static @BeforeClass,
    // and @JvmStatic inside a private companion generates a private
    // static, which JUnit rejects at class validation (the exact
    // trap Paywall1271IntegrationTest's companion documents).
    companion object {
        /**
         * Wave-5 (run 47087267984): this class had NO idling policy
         * — Espresso's 60-second default — and failed attempt 1
         * (AppNotIdle / ComposeTimeout at its waitUntil calls).
         * Mechanism, source-verified: it composes QuestionCard —
         * NOT QuizScreen, so the QuizScreen timer loop is not in
         * this tree — and its waitUntil conditions wait for the
         * stem figure, which UworldFigureImage
         * (QuestionFigures.kt) renders only after an async bitmap
         * decode completes on a real dispatcher: a virtual-clock
         * waitUntil racing real IO under runner load. Install the
         * ONE shared policy (IntegrationTestSupport) so the idle
         * side of that race rides out contention; the conditions
         * and assertions are unchanged.
         */
        @JvmStatic
        @org.junit.BeforeClass
        fun raiseIdlingTimeouts() {
            IntegrationTestSupport.raiseIdlingTimeouts()
        }

        const val WAIT_MS = 15_000L
        const val CORRECT_INDEX = 2
        val OPTIONS = listOf(
            "أدينوزين (Adenosine)",
            "أميودارون (Amiodarone)",
            "أتروبين (Atropine)",
            "غلوكاغون (Glucagon)",
            "نورإبينفرين (Norepinephrine)"
        )
        val FIGURE_FILES = listOf(
            "20551.webp", "20837.webp", "19810.webp", "19534.webp", "19778.webp"
        )
        /** A 24x24 PNG; the production loader decodes by content, so
         * the seeded bytes stand in for each figure's WebP. */
        const val TINY_PNG_B64 =
            "iVBORw0KGgoAAAANSUhEUgAAABgAAAAYCAIAAABvFaqvAAAAIklEQVR4nGOME1JhoAZg" +
                "ooopowaNGjRq0KhBowaNGkQRAACfRgDEvQHL5QAAAABJRU5ErkJggg=="
        /** UW-2025-CARD-001's enrichment record, byte for byte as
         * published in uwenrich/القلبية.json after the restoration. */
        const val REAL_RECORD_JSON = """{"stats": {"people_taken": 5071, "correct_taken": 3195, "percent_correct": 63.0, "choice_percents": [6, 4""" +
            """, 63, 11, 17], "difficulty": "medium"}, "images": [{"file": "20551.webp", "position": "stem", "w": 1200, """ +
            """"h": 189}, {"file": "20837.webp", "position": "explanation", "w": 700, "h": 515}, {"file": "19810.webp", """ +
            """"position": "explanation", "w": 1200, "h": 480}, {"file": "19534.webp", "position": "explanation", "w": 1""" +
            """200, "h": 1063}, {"file": "19778.webp", "position": "attached", "w": 700, "h": 515}]}"""
    }
}
