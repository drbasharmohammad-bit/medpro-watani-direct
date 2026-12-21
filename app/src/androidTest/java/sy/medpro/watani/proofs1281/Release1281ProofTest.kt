package sy.medpro.watani.proofs1281

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.waitUntilAtLeastOneExists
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
import sy.medpro.watani.ui.host.DrawerHost
import sy.medpro.watani.ui.notify.EyeProtectionBreakOverlay
import sy.medpro.watani.ui.notify.EyeProtectionPrefs
import sy.medpro.watani.ui.notify.EyeProtectionState
import sy.medpro.watani.ui.quiz.QuizScreenTopBar
import sy.medpro.watani.ui.quiz.rememberQuizSessionState
import sy.medpro.watani.ui.theme.ThemeMode
import sy.medpro.watani.ui.theme.WataniTheme

/**
 * Build 1.2.81 visual proofs on the real app (emulator), one per
 * changed screen, each judged by eye from its screenshot:
 *
 *  - 1) The drawer «الأدوات» group: the «راحة العينين» row
 *    above «الوضع الليلي» with its Switch — the switch is
 *    turned ON in the test (the shared `eye_protection_enabled`
 *    key) and the shot shows the Tools group with it enabled.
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
 * Screenshots land in the target app's external files dir (the
 * test package's getExternalFilesDir() returns null on this
 * harness) and are pulled by scripts/run-1281-emulator-test.sh
 * while the app is still installed (manual `am instrument` —
 * `connectedAndroidTest` uninstalls first and deletes them;
 * run 4 proved it).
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
        // The dark-proof discipline (DarkPaletteProofTest): the system
        // provisions this directory on request (the test package's own
        // external files dir, falling back to the target app's — on
        // this harness the test package's getExternalFilesDir() returns
        // null, so the shots land in the target app's dir, exactly
        // where scripts/run-1281-emulator-test.sh pulls them from
        // while the app is still installed). Raw paths under
        // Android/data are NOT writable under scoped storage — run 4
        // proved the literal .test/files path ENOENT (exists=false).
        // Do NOT fan out to more dirs: only this one is ever read.
        val dir = instrumentation.context.getExternalFilesDir(null)
            ?: instrumentation.targetContext.getExternalFilesDir(null)
        val target = File(dir, name)
        FileOutputStream(target).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        bitmap.recycle()
        android.util.Log.i(
            "ProofShoot",
            "wrote ${target.absolutePath} exists=${target.exists()} len=${target.length()}"
        )
    }

    @Test
    fun settings_eyeSectionWithToggle() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        // Idempotent across the runner's retry attempts (the
        // app's prefs survive reinstalls): start from the toggle
        // OFF, so the click below always flips OFF -> ON.
        EyeProtectionPrefs.setEnabled(instrumentation.targetContext, false)
        // The eye switch's production home (1.2.81, owner order):
        // a direct row in the drawer's «الأدوات» group, above
        // «الوضع الليلي» — NOT the «الإشعارات والتذكير» screen.
        // The test's onDrawerAction mirrors the production
        // drawerTitleAction branch for this title: one toggle of
        // the shared pref, drawer stays open.
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                Box {
                    DrawerHost(
                        drawerOpen = true,
                        themeMode = ThemeMode.LIGHT,
                        girlMode = false,
                        onCloseDrawer = {},
                        onDrawerAction = { title ->
                            if (title == "حماية العين والوضعية") {
                                EyeProtectionPrefs.setEnabled(
                                    instrumentation.targetContext,
                                    !EyeProtectionPrefs.isEnabled(instrumentation.targetContext)
                                )
                            }
                        }
                    )
                }
            }
        }
        // The drawer list is a LazyColumn: the «الأدوات» header
        // sits below the fold (the expanded «الدراسة» group has
        // 20 rows above it), so it is not composed until scrolled
        // to — the ThemeCoverage pattern: let the drawer finish
        // composing, scroll the list until the node exists, then
        // wait for it. A wait BEFORE the scroll can never
        // succeed: an off-screen LazyColumn item does not exist
        // yet (that was the 1.2.83 run-3 timeout — my earlier
        // waitUntil waited 10 s for a node scrolling creates).
        composeRule.waitForIdle()
        composeRule.onNode(hasScrollAction())
            .performScrollToNode(hasText("الأدوات"))
        composeRule.waitUntilAtLeastOneExists(hasText("الأدوات"), 10_000)
        composeRule.onNodeWithText("الأدوات").performClick()
        // Expanding «الأدوات» collapses «الدراسة». Since 1.2.87
        // the four standalone rows sit above the groups, so the
        // switch rows (eye, night mode, Girl — the vibration
        // switch was removed in 1.2.100) start
        // below the fold: scrolling only to the eye row leaves
        // «الوضع الليلي» two rows further down, off-screen.
        // Scroll to «Girl», the last switch row, so all three
        // switches are composed and displayed together.
        composeRule.onNode(hasScrollAction())
            .performScrollToNode(hasText("Girl"))
        composeRule.waitUntilAtLeastOneExists(hasText("حماية العين والوضعية"), 10_000)
        composeRule.onNodeWithText("حماية العين والوضعية").assertIsDisplayed()
        composeRule.onNodeWithText("الوضع الليلي").assertIsDisplayed()
        // The eye switch is the first toggleable in the expanded
        // Tools group (eye row, then night mode, then Girl —
        // three switches since 1.2.100).
        val switches = composeRule.onAllNodes(isToggleable())
        val switchCount = switches.fetchSemanticsNodes().size
        assertTrue("expected the three Tools switches", switchCount == 3)
        val eyeSwitch = switches[0]
        eyeSwitch.assertIsDisplayed()
        eyeSwitch.performClick()
        // The shared pref is the feature's source of truth (the
        // exact key the app-wide reminder reads): wait for the
        // click to land there.
        composeRule.waitUntil(timeoutMillis = 10_000) {
            EyeProtectionPrefs.isEnabled(instrumentation.targetContext)
        }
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
                    sectionsEmpty = true,
                    onBack = {}
                )
            }
        }
        // 1.2.100: lab values + shuffle + reset icons are there;
        // the keyword-highlight action is gone for good.
        composeRule.onNodeWithContentDescription("القيم المخبرية")
            .assertIsDisplayed()
        composeRule.onNodeWithContentDescription("خلط الأسئلة")
            .assertIsDisplayed()
        composeRule.onNodeWithContentDescription("إعادة تعيين")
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
    }
}
