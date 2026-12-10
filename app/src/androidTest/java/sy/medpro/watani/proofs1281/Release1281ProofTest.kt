package sy.medpro.watani.proofs1281

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.io.FileOutputStream
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import sy.medpro.watani.data.CaseItemDto
import sy.medpro.watani.data.CaseTestDto
import sy.medpro.watani.data.ClinicalCaseDto
import sy.medpro.watani.data.QuestionDto
import sy.medpro.watani.ui.cases.CasePlayerScreen
import sy.medpro.watani.ui.notify.EyeProtectionBreakOverlay
import sy.medpro.watani.ui.notify.EyeProtectionPrefs
import sy.medpro.watani.ui.notify.EyeProtectionState
import sy.medpro.watani.ui.notify.NotificationSettingsScreen
import sy.medpro.watani.ui.quiz.QuizScreenTopBar
import sy.medpro.watani.ui.quiz.rememberQuizSessionState
import sy.medpro.watani.ui.theme.WataniTheme

/**
 * Build 1.2.81 visual proofs on the real app (emulator), one per
 * changed screen, each judged by eye from its screenshot:
 *
 *  - 1) Settings «الإشعارات والتذكير»: the third section
 *    «راحة العينين» with the «راحة العينين (20-20-20)» toggle —
 *    the toggle is switched ON in the test (the shared
 *    `eye_protection_enabled` key) and the shot shows it enabled.
 *  - 2) Any quiz top bar: the production [QuizScreenTopBar] with
 *    a real session — the highlight and reference icons are
 *    there, the 1.2.77 «حماية العينين» eye button is gone.
 *  - 3) German legacy case report: the REAL player flow —
 *    [CasePlayerScreen] with a legacy (non-v2) German case,
 *    history/exam/test items revealed by tapping, the correct
 *    diagnosis answered — and the end-of-case report card shows
 *    «Leistungsbericht zum Fall» with real percentages
 *    (75% (3/4), 50% (1/2), 100% (4/4), 80% overall), not the
 *    raw `xe0@…` object codes 1.2.81 fixed.
 *  - 4) The 20-second break overlay itself, rendered through the
 *    production [EyeProtectionBreakOverlay] with a real
 *    [EyeProtectionState] whose break was made visible through
 *    its own `showBreak()` API. The 20-minute timer is NOT
 *    waited for here: the overlay cannot appear on demand (it
 *    fires 20 minutes after enabling), and there is no test-only
 *    short delay in the harness. The timer cycle itself is
 *    covered by the EyeProtectionTest unit tests; this shot
 *    proves the overlay UI the timer eventually shows.
 *
 * Screenshots land in the app's external files dir (both the
 * test package's and the target package's, so either pull path
 * works) and are pulled by scripts/run-1281-emulator-test.sh
 * as the visual proof artifact.
 */
@RunWith(AndroidJUnit4::class)
class Release1281ProofTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun shoot(name: String) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        composeRule.waitForIdle()
        Thread.sleep(600)
        val bitmap = instrumentation.uiAutomation.takeScreenshot()
        // Write to every place a screenshot can survive the run:
        // the target + test external files dirs (the runner pulls
        // the target one via run-as), and the literal
        // additionalTestOutputDir path the runner passes
        // (-P...additionalTestOutputDir=...): Gradle's connected
        // task pulls that dir into app/build/outputs/
        // androidTest-results BEFORE it uninstalls the app — the
        // only path that survives the uninstall. Run 2 proved
        // the run-as pull alone is not enough («run-as: unknown
        // package» — the app was already gone at pull time) and
        // the test package's getExternalFilesDir() returns null
        // on this harness, so the literal path is written too.
        val dirs = listOfNotNull(
            instrumentation.targetContext.getExternalFilesDir(null),
            instrumentation.context.getExternalFilesDir(null)
        ).toMutableList()
        runCatching {
            File(ADDITIONAL_TEST_OUTPUT_DIR).mkdirs()
            dirs.add(File(ADDITIONAL_TEST_OUTPUT_DIR))
        }
        for (dir in dirs) {
            val target = File(dir, name)
            runCatching {
                FileOutputStream(target).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
            }
            android.util.Log.i(
                "ProofShoot",
                "wrote ${target.absolutePath} exists=${target.exists()} len=${target.length()}"
            )
        }
        bitmap.recycle()
    }

    @Test
    fun settings_eyeSectionWithToggle() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        // Idempotent across the runner's retry attempts (the
        // app's prefs survive reinstalls): start from the toggle
        // OFF, so the click below always flips OFF -> ON.
        EyeProtectionPrefs.setEnabled(instrumentation.targetContext, false)
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                NotificationSettingsScreen(onBack = {})
            }
        }
        // The eye section is third, below the fold: scroll to it.
        composeRule.onNodeWithText("راحة العينين (20-20-20)").performScrollTo()
        composeRule.onNodeWithText("راحة العينين").assertIsDisplayed()
        composeRule.onNodeWithText("راحة العينين (20-20-20)").assertIsDisplayed()
        // The Switch sits in the same Row as the card's «معطّل»
        // label: bringing the LAST «معطّل» label on screen (the
        // eye card's — it renders last) guarantees the eye Switch
        // itself is visible before the click lands. Run 2 failed
        // here: the click went to the Switch while it was still
        // below the fold, so the tap was dropped silently, no
        // pref was ever written, and the wait below timed out.
        val disabledLabels = composeRule.onAllNodesWithText("معطّل")
        val disabledCount = disabledLabels.fetchSemanticsNodes().size
        assertTrue("expected at least one disabled toggle", disabledCount > 0)
        disabledLabels[disabledCount - 1].performScrollTo()

        // The eye switch is the last toggleable in the screen
        // (the eye section renders last in the column; every
        // toggle on this screen is a Switch): turn it on through
        // the production toggle and prove it flips.
        val switches = composeRule.onAllNodes(isToggleable())
        val switchCount = switches.fetchSemanticsNodes().size
        val eyeSwitch = switches[switchCount - 1]
        eyeSwitch.assertIsDisplayed()
        eyeSwitch.performClick()
        // The shared pref is the feature's source of truth (the
        // exact key the app-wide reminder reads): wait for the
        // click to land there, instead of counting «مفعّل»
        // labels across the whole screen.
        composeRule.waitUntil(timeoutMillis = 10_000) {
            EyeProtectionPrefs.isEnabled(instrumentation.targetContext)
        }
        composeRule.onNodeWithText("راحة العينين (20-20-20)").performScrollTo()
        composeRule.onAllNodesWithText("مفعّل").assertCountEquals(1)
        shoot("1281_1_settings_eye.png")
    }

    @Test
    fun quizTopBar_hasNoEyeButton() {
        val question = QuestionDto(
            id = "proof-q1",
            text = "سؤال إثبات؟",
            options = listOf("أ", "ب"),
            optionLabels = null,
            correct = null,
            correctIndices = null,
            explanation = null,
            years = null,
            source = null,
            session = null,
            topics = null,
            free = null
        )
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                val session = rememberQuizSessionState(
                    questions = listOf(question),
                    sourcePath = "test",
                    subjectName = "اختبار",
                    title = "اختبار"
                )
                QuizScreenTopBar(
                    session = session,
                    title = "اختبار",
                    questionCount = 1,
                    onBack = {}
                )
            }
        }
        // The two surviving actions are still there …
        composeRule.onNodeWithContentDescription("تظليل الدلالات السريرية")
            .assertIsDisplayed()
        composeRule.onNodeWithContentDescription("القيم المخبرية والخطوط العلاجية")
            .assertIsDisplayed()
        // … and the 1.2.77 eye button (content description
        // «حماية العينين») is gone, with no eye-rest text left.
        composeRule.onNodeWithContentDescription("حماية العينين").assertDoesNotExist()
        composeRule.onNodeWithText("راحة العينين", substring = true).assertDoesNotExist()
        shoot("1281_2_quiz_topbar.png")
    }

    @Test
    fun germanLegacyReport_showsPercentagesNotObjectCodes() {
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                CasePlayerScreen(
                    caseItem = legacyGermanCase(),
                    onBack = {},
                    german = true
                )
            }
        }
        // Reveal 3 of 4 history keys, 1 of 2 exam keys, all 4
        // test keys — the same 75/50/100 split the Robolectric
        // CaseLegacyReportTest pins (overall 8 of 10 = 80%).
        // The player is a LazyColumn: items below the fold are
        // not composed until scrolled to, so each tap goes
        // through performScrollToNode (the ThemeCoverage pattern).
        for (n in 1..3) {
            reveal("Anamnesefrage $n")
        }
        reveal("Untersuchung 1")
        for (n in 1..4) {
            reveal("Test $n")
        }
        // Answer the diagnosis: for a legacy case this reveals
        // the report at once (no early-diagnosis dialog — that
        // gate is v2-only).
        reveal("Myokardinfarkt")
        composeRule.onNode(hasScrollAction())
            .performScrollToNode(hasText("Leistungsbericht zum Fall"))
        composeRule.onNodeWithText("Leistungsbericht zum Fall").assertIsDisplayed()
        composeRule.onNodeWithText("• Anamnese: 75% (3/4)").assertExists()
        composeRule.onNodeWithText("• Körperliche Untersuchung: 50% (1/2)").assertExists()
        composeRule.onNodeWithText("• Tests: 100% (4/4)").assertExists()
        composeRule.onNodeWithText("• Gesamteffizienz der Kernelemente: 80%").assertExists()
        assertNoObjectCodeLeaks()
        shoot("1281_3_german_report.png")
    }

    /** Scrolls the player's LazyColumn until the card titled
     * [text] is composed, then taps it (reveal / answer). */
    private fun reveal(text: String) {
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText(text))
        composeRule.onNodeWithText(text).performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun eyeBreakOverlay_renders() {
        // Direct render of the production overlay with a real
        // state whose break is visible — see the class KDoc: the
        // 20-minute wait itself is unit-tested, not waited here.
        val state = EyeProtectionState(enabled = true)
        state.showBreak()
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                EyeProtectionBreakOverlay(state)
            }
        }
        composeRule.onNodeWithText("راحة للعينين").assertIsDisplayed()
        composeRule.onNodeWithText("20").assertIsDisplayed()
        composeRule.onNodeWithText("متابعة الدراسة الآن").assertIsDisplayed()
        shoot("1281_4_eye_break_overlay.png")
    }

    /**
     * The bug's signature: the stats object's `ClassName@hash`
     * (which always contains `@`) and the property name left as
     * literal text after it. Neither may appear anywhere.
     */
    private fun assertNoObjectCodeLeaks() {
        composeRule.onAllNodesWithText("@", substring = true).assertCountEquals(0)
        composeRule.onAllNodesWithText("historyPct", substring = true).assertCountEquals(0)
        composeRule.onAllNodesWithText("examsPct", substring = true).assertCountEquals(0)
        composeRule.onAllNodesWithText("testsPct", substring = true).assertCountEquals(0)
        composeRule.onAllNodesWithText("overallPct", substring = true).assertCountEquals(0)
        composeRule.onAllNodesWithText("revealed", substring = true).assertCountEquals(0)
        composeRule.onAllNodesWithText("total", substring = true).assertCountEquals(0)
    }

    private fun legacyGermanCase(): ClinicalCaseDto = ClinicalCaseDto(
        id = "proof-1281-legacy-de",
        title = "Thoraxschmerz bei einem 54-Jährigen",
        specialty = "Innere Medizin",
        source = null,
        sourceNote = null,
        difficulty = null,
        presentation = "Ein 54-jähriger Mann mit drückendem Thoraxschmerz seit einer Stunde.",
        history = List(HISTORY_TOTAL) { idx ->
            CaseItemDto(
                id = "h$idx",
                isKey = true,
                text = "Anamnesefrage ${idx + 1}",
                answer = "Antwort ${idx + 1}",
                finding = null,
                tier = null
            )
        },
        examinations = List(EXAMS_TOTAL) { idx ->
            CaseItemDto(
                id = "e$idx",
                isKey = true,
                text = "Untersuchung ${idx + 1}",
                answer = null,
                finding = "Befund ${idx + 1}",
                tier = null
            )
        },
        tests = List(TESTS_TOTAL) { idx ->
            CaseTestDto(
                id = "t$idx",
                isKey = true,
                text = "Test ${idx + 1}",
                result = "Ergebnis ${idx + 1}",
                tier = null
            )
        },
        diagnosisOptions = listOf("Myokardinfarkt", "Lungenembolie", "Pneumonie"),
        correctDiagnosis = "Myokardinfarkt",
        explanation = "Der drückende Schmerz mit Ausstrahlung spricht für einen Infarkt.",
        learningPoints = listOf("Das EKG ist der erste Schritt."),
        xpReward = 10,
        schemaV2 = null,
        openingVignette = null,
        historyBank = null,
        criticalFacts = null,
        legacyPresentation = null
    )

    private companion object {
        const val HISTORY_TOTAL = 4
        const val EXAMS_TOTAL = 2
        const val TESTS_TOTAL = 4
        // The runner's additionalTestOutputDir (see
        // scripts/run-1281-emulator-test.sh): the literal device
        // path Gradle pulls into androidTest-results.
        const val ADDITIONAL_TEST_OUTPUT_DIR =
            "/storage/emulated/0/Android/data/sy.medpro.watani.test/files"
    }
}
