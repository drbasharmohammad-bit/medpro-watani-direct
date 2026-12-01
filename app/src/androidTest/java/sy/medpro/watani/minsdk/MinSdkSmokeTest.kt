package sy.medpro.watani.minsdk

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import sy.medpro.watani.MainActivity
import sy.medpro.watani.data.ClinicalCaseDto
import sy.medpro.watani.data.ConceptUnitDto
import sy.medpro.watani.ui.cases.CasesScreen
import sy.medpro.watani.ui.concepts.ConceptsSubjectsScreen
import sy.medpro.watani.ui.theme.ThemeMode
import sy.medpro.watani.ui.theme.WataniTheme
import sy.medpro.watani.ui.tools.ToolsScreen

/**
 * minSdk smoke proof (build 1.2.68, owner's standing condition: the app
 * must run on ALL Android versions his students use — minSdk is 24,
 * Android 7.0). This suite runs ONLY in the emulator-minsdk CI job on
 * an API 24 emulator: it launches the real MainActivity to RESUMED and
 * composes real screens under the DARK and GIRL themes, executing the
 * app's class-loading, Compose runtime and theme layer on the oldest
 * supported platform. No screenshots here on purpose: the screenshot
 * API the other proof suites use (UiAutomation.takeScreenshot) does
 * not exist on API 24 — assertions replace pictures at this level.
 */
class MinSdkSmokeTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun appLaunchesToResumed() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            Thread.sleep(STARTUP_SETTLE_MS)
            assertEquals(Lifecycle.State.RESUMED, scenario.state)
        }
    }

    @Test
    fun tools_dark_composes() {
        composeRule.setContent {
            WataniTheme(mode = ThemeMode.DARK) {
                ToolsScreen(onToolClick = {})
            }
        }
        composeRule.onRoot().assertIsDisplayed()
    }

    @Test
    fun cases_dark_composes() {
        val cases = listOf(
            ClinicalCaseDto(
                id = "ms-1", title = "ألم صدري حاد عند رجل خمسيني", specialty = "القلبية",
                source = null, sourceNote = null, difficulty = "متوسط",
                presentation = "رجل عمره 54 سنة يشكو ألمًا صدريًا ضاغطًا منذ ساعة.",
                history = null, examinations = null, tests = null,
                diagnosisOptions = listOf("احتشاء عضلة قلبية", "ذبحة صدرية"),
                correctDiagnosis = "احتشاء عضلة قلبية",
                explanation = "الألم الضاغط الممتد مع التعرق يرجح الاحتشاء.",
                learningPoints = null, xpReward = 10,
                schemaV2 = null, openingVignette = null, historyBank = null,
                criticalFacts = null, legacyPresentation = null
            )
        )
        composeRule.setContent {
            WataniTheme(mode = ThemeMode.DARK) {
                CasesScreen(cases = cases, onCaseClick = {})
            }
        }
        composeRule.onNode(hasText("ألم صدري حاد", substring = true)).assertIsDisplayed()
    }

    @Test
    fun concepts_girl_composes() {
        val units = listOf(
            ConceptUnitDto(
                id = "ms-u1", subject = "القلبية", topic = "احتشاء العضلة القلبية",
                weight = 5, watani = 12, damascus = 8,
                explanation = null, traps = null, selfTest = null,
                diffTable = null, crossLinks = null, mnemonic = null
            )
        )
        composeRule.setContent {
            WataniTheme(mode = ThemeMode.GIRL) {
                ConceptsSubjectsScreen(units = units, onSubjectClick = {}, onBack = {})
            }
        }
        composeRule.onNode(hasText("القلبية", substring = true)).assertIsDisplayed()
    }

    private companion object {
        const val STARTUP_SETTLE_MS = 4_000L
    }
}
