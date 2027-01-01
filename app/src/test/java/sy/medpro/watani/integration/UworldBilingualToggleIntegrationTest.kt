package sy.medpro.watani.integration

import android.content.Context
import android.util.Base64
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.getBoundsInRoot
import androidx.test.core.app.ApplicationProvider
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.io.File
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import sy.medpro.watani.data.QuestionDto
import sy.medpro.watani.data.UworldEnrichDto
import sy.medpro.watani.data.UworldEnglishDto
import sy.medpro.watani.ui.quiz.QUESTION_FIGURE_DESCRIPTION
import sy.medpro.watani.ui.quiz.QuizScreen
import sy.medpro.watani.ui.quiz.withUworldEnglish
import sy.medpro.watani.ui.theme.WataniTheme

/**
 * Layer 3 — the bilingual end-to-end proof of build 1.2.65 (the
 * doctor's condition): the SAME restored stem-image question
 * (UW-2025-CARD-001) is played in the REAL [QuizScreen] through the
 * exact wiring MainActivity/MainViewModel use — the language chips
 * flip the state, the rendered list is re-derived from the pristine
 * Arabic question through the production mapper — and the question
 * is read in Arabic, switched to English mid-session, answered in
 * English (its stem figure already drawn before the answer in both
 * languages), and switched back to the exact Arabic.
 *
 * The English fixture is the question's real published uworlden
 * record (stem opening, full options, explanation opening verbatim).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w800dp-h1280dp")
class UworldBilingualToggleIntegrationTest {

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

    // One student journey end to end; splitting it would
    // break the same-session language switch it proves.
    @Suppress("LongMethod")
    @Test
    fun oneQuestionReadsInArabicThenEnglishInTheSameSession() {
        val arabic = arabicQuestion()
        val english = englishRecord()
        val record = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()
            .adapter(UworldEnrichDto::class.java).fromJson(REAL_RECORD_JSON)!!
        var langAr by mutableStateOf(true)
        var questions by mutableStateOf(listOf(arabic))
        // Wave-5 root fix (run 47087267984): QuizScreen's perpetual
        // per-question timer loop (QuizScreen.kt: while (true) {
        // delay(1000); activeQuestionTimerSeconds++ }) never lets
        // an auto-advancing test clock idle — the same mechanism
        // FullDawraOfflineIntegrationTest documented and froze
        // against. Freeze the clock BEFORE setContent and pump it
        // manually (pumpSettle / pumpUntil); assertions unchanged.
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                // Exactly what DetailHost composes for a UWorld quiz
                // with a loaded English sidecar: the language bar is
                // fixed chrome inside QuizScreen, under the stats.
                QuizScreen(
                    title = "القلبية",
                    questions = questions,
                    onBack = {},
                    sourcePath = "uworld/القلبية.json",
                    subjectName = "القلبية",
                    ltr = !langAr,
                    enrichment = mapOf(arabic.id!! to record),
                    uworldLangAr = langAr,
                    onUworldLangChange = { ar ->
                        langAr = ar
                        questions = if (ar) {
                            listOf(arabic)
                        } else {
                            listOf(arabic.withUworldEnglish(english))
                        }
                    }
                )
            }
        }

        // Arabic first: the Arabic stem, the toggle chips, and the
        // stem figure already drawn before any answer.
        IntegrationTestSupport.pumpUntil(composeRule, WAIT_MS) {
            composeRule.onAllNodesWithText(AR_STEM_OPENING, substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("English").assertExists()
        // Placement (owner, 2027-01-01): the labelled language bar
        // sits BELOW the stats strip (its average cell) and ABOVE
        // the first question — fixed chrome, never an overlay.
        composeRule.onNodeWithText("لغة السؤال").assertExists()
        val statsBottom = composeRule.onNodeWithText("متوسط السؤال")
            .getBoundsInRoot().bottom
        val barTop = composeRule.onNodeWithText("لغة السؤال")
            .getBoundsInRoot().top
        val questionTop = composeRule
            .onNodeWithText(AR_STEM_OPENING, substring = true)
            .getBoundsInRoot().top
        org.junit.Assert.assertTrue(
            "language bar below stats: bar=$barTop stats=$statsBottom",
            barTop >= statsBottom
        )
        org.junit.Assert.assertTrue(
            "language bar above question: bar=$barTop q=$questionTop",
            barTop < questionTop
        )
        IntegrationTestSupport.pumpUntil(composeRule, WAIT_MS) {
            composeRule.onAllNodesWithContentDescription(
                QUESTION_FIGURE_DESCRIPTION, useUnmergedTree = true
            ).fetchSemanticsNodes().size == 2
        }

        switchToEnglishAndAssert()

        answerInEnglishAndReveal()

        // Switch back: the exact Arabic question again. The chip
        // is a clickable Box whose merged semantics node carries
        // the OnClick action, so the semantics action invokes the
        // production handler exactly as a tap does (the pattern
        // FullDawraOffline / QuizProgress use under a frozen
        // clock, where coordinate performClick cannot run).
        composeRule.onNodeWithText("العربية")
            .performSemanticsAction(SemanticsActions.OnClick)
        IntegrationTestSupport.pumpUntil(composeRule, WAIT_MS) {
            composeRule.onAllNodesWithText(AR_STEM_OPENING, substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
    }

    /**
     * D-02 (Wave 1): a PARTIAL English sidecar record (here: the
     * explanation is missing) must never produce a hybrid question —
     * flipping the toggle with such a record leaves the session
     * showing the exact Arabic question.
     */
    @Test
    fun partialEnglishRecordKeepsTheSessionArabic() {
        val arabic = arabicQuestion()
        val partial = englishRecord().copy(explanationEn = null)
        var langAr by mutableStateOf(true)
        var questions by mutableStateOf(listOf(arabic))
        // Frozen clock, as in the sibling test above (QuizScreen
        // timer loop — see the Wave-5 note there).
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                QuizScreen(
                    title = "القلبية",
                    questions = questions,
                    onBack = {},
                    sourcePath = "uworld/القلبية.json",
                    subjectName = "القلبية",
                    ltr = !langAr,
                    uworldLangAr = langAr,
                    onUworldLangChange = { ar ->
                        langAr = ar
                        questions = if (ar) {
                            listOf(arabic)
                        } else {
                            listOf(arabic.withUworldEnglish(partial))
                        }
                    }
                )
            }
        }
        IntegrationTestSupport.pumpUntil(composeRule, WAIT_MS) {
            composeRule.onAllNodesWithText(AR_STEM_OPENING, substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("English")
            .performSemanticsAction(SemanticsActions.OnClick)
        IntegrationTestSupport.pumpSettle(composeRule)
        // Still the exact Arabic question: no English stem, no
        // English options anywhere in the tree. The option check
        // uses an EXACT text match on purpose: the Arabic option
        // «أتروبين (Atropine)» legitimately CONTAINS the Latin
        // name as a substring (diagnosed from run 47018368460,
        // where the substring assertion found that Arabic node).
        composeRule.onAllNodesWithText(AR_STEM_OPENING, substring = true)
            .assertCountEquals(1)
        composeRule.onAllNodesWithText(EN_STEM_OPENING, substring = true)
            .assertCountEquals(0)
        composeRule.onAllNodesWithText("Atropine")
            .assertCountEquals(0)
    }

    /** The real published Arabic question (stem excerpt and options
     * verbatim from uworld/القلبية.json). */
    private fun arabicQuestion(): QuestionDto = QuestionDto(
        id = "UW-2025-CARD-001",
        text = "رجل عمره 78 سنة أُحضر إلى قسم الطوارئ بعد نوبة إغماء قصيرة. " +
            "منذ أمس، وهو متعب ودوار. المريض ليس لديه ألم صدر أو خفقان. " +
            "يُظهر تخطيط القلب بطء قلب جيبيًا. ما التدبير الأولي الأنسب؟",
        options = listOf(
            "أدينوزين (Adenosine)",
            "أميودارون (Amiodarone)",
            "أتروبين (Atropine)",
            "غلوكاغون (Glucagon)",
            "نورإبينفرين (Norepinephrine)"
        ),
        optionLabels = listOf("أ", "ب", "ج", "د", "هـ"),
        correct = "ج",
        correctIndices = null,
        explanation = "يُظهر تخطيط القلب لدى هذا المريض بطء قلب جيبيًا بمعدل قلب " +
            "حوالي 30/دقيقة، مما يفسر أعراضه الأخيرة من التعب والدوار والإغماء.",
        years = listOf(2025),
        source = "UWorld 2025",
        session = null,
        topics = null,
        free = false
    )

    /** The question's real published uworlden record (stem opening,
     * full options and explanation opening verbatim from
     * uworlden/القلبية.json). */
    private fun englishRecord(): UworldEnglishDto = UworldEnglishDto(
        stemEn = "A 78-year-old man is brought to the emergency department after a " +
            "brief episode of syncope. Since yesterday, he has been fatigued and " +
            "lightheaded. The patient has no chest pain or palpitations.",
        optionsEn = listOf("Adenosine", "Amiodarone", "Atropine", "Glucagon", "Norepinephrine"),
        explanationEn = "This patient's ECG shows sinus bradycardia with a heart rate " +
            "of approximately 30/min, which explains his recent symptoms of fatigue, " +
            "lightheadedness, and syncope."
    )


    /** Answers the (correct) option in English and reveals:
     * the original English explanation is what shows. */

    /** Switches the session to English and proves the English
     * stem/options replaced the Arabic ones, figures intact. */
    private fun switchToEnglishAndAssert() {
        // Switch to English in the same session.
        composeRule.onNodeWithText("English")
            .performSemanticsAction(SemanticsActions.OnClick)
        IntegrationTestSupport.pumpUntil(composeRule, WAIT_MS) {
            composeRule.onAllNodesWithText(EN_STEM_OPENING, substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onAllNodesWithText(AR_STEM_OPENING, substring = true)
            .assertCountEquals(0)
        composeRule.onNodeWithText("Atropine", substring = true).assertExists()
        // The stem figure is drawn in the English view too, before
        // answering — the student never answers blind in either
        // language.
        composeRule.onAllNodesWithContentDescription(
            QUESTION_FIGURE_DESCRIPTION, useUnmergedTree = true
        ).assertCountEquals(2)
    }

    private fun answerInEnglishAndReveal() {
        // Answer in English and reveal: the original English
        // explanation is what shows.
        composeRule.onNode(
            hasClickAction() and hasAnyDescendant(hasText("Atropine", substring = true)),
            useUnmergedTree = true
        ).performSemanticsAction(SemanticsActions.OnClick)
        IntegrationTestSupport.pumpUntil(composeRule, WAIT_MS) {
            composeRule.onAllNodesWithText("إظهار الشرح")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNode(
            hasClickAction() and hasAnyDescendant(hasText("إظهار الشرح")),
            useUnmergedTree = true
        ).performSemanticsAction(SemanticsActions.OnClick)
        IntegrationTestSupport.pumpUntil(composeRule, WAIT_MS) {
            composeRule.onAllNodesWithText(EN_EXPLANATION_OPENING, substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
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

        const val WAIT_MS = 15_000L
        const val AR_STEM_OPENING = "رجل عمره 78 سنة أُحضر إلى قسم الطوارئ"
        const val EN_STEM_OPENING = "A 78-year-old man is brought to the emergency department"
        const val EN_EXPLANATION_OPENING = "This patient's ECG shows sinus bradycardia"
        val FIGURE_FILES = listOf(
            "20551.webp", "20837.webp", "19810.webp", "19534.webp", "19778.webp"
        )
        const val TINY_PNG_B64 =
            "iVBORw0KGgoAAAANSUhEUgAAABgAAAAYCAIAAABvFaqvAAAAIklEQVR4nGOME1JhoAZg" +
                "ooopowaNGjRq0KhBowaNGkQRAACfRgDEvQHL5QAAAABJRU5ErkJggg=="
        const val REAL_RECORD_JSON = """{"stats": {"people_taken": 5071, "correct_taken": 3195, "percent_correct": 63.0, "choice_percents": [6, 4""" +
            """, 63, 11, 17], "difficulty": "medium"}, "images": [{"file": "20551.webp", "position": "stem", "w": 1200, """ +
            """"h": 189}, {"file": "20837.webp", "position": "explanation", "w": 700, "h": 515}, {"file": "19810.webp", """ +
            """"position": "explanation", "w": 1200, "h": 480}, {"file": "19534.webp", "position": "explanation", "w": 1""" +
            """200, "h": 1063}, {"file": "19778.webp", "position": "attached", "w": 700, "h": 515}]}"""
    }
}
