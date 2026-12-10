package sy.medpro.watani.ui.cases

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import sy.medpro.watani.data.CaseItemDto
import sy.medpro.watani.data.CaseTestDto
import sy.medpro.watani.data.ClinicalCaseDto
import sy.medpro.watani.integration.IntegrationTestSupport

/**
 * 1.2.81: the legacy (German) end-of-case report card rendered the
 * stats object instead of its numbers — `$stats.historyPct` without
 * braces prints the whole stats object (obfuscated class name +
 * hash) and leaves `.historyPct` as literal text, e.g.
 * `xe0@135962a.historyPct%`. These tests pin the fixed rendering:
 * real percentages with revealed/total counts, in both languages,
 * and no trace of the object code or a property name.
 *
 * The fixture reveals 3 of 4 history keys (75%), 1 of 2 exam keys
 * (50%) and 4 of 4 test keys (100%), so the overall efficiency is
 * 8 of 10 (80%).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CaseLegacyReportTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() {
        IntegrationTestSupport.ensureFirebaseApp(context)
        IntegrationTestSupport.clearLocalState(context)
    }

    private fun keyHistoryItem(id: String) = CaseItemDto(
        id = id,
        isKey = true,
        text = "عنصر القصة $id",
        answer = null,
        finding = null,
        tier = null
    )

    private fun keyExamItem(id: String) = CaseItemDto(
        id = id,
        isKey = true,
        text = "عنصر الفحص $id",
        answer = null,
        finding = null,
        tier = null
    )

    private fun keyTestItem(id: String) = CaseTestDto(
        id = id,
        isKey = true,
        text = "استقصاء $id",
        result = null,
        tier = null
    )

    private fun legacyGermanCase(): ClinicalCaseDto = ClinicalCaseDto(
        id = "legacy-de-report-test",
        title = "حالة ألمانية اختبارية",
        specialty = "الباطنية",
        source = null,
        sourceNote = null,
        difficulty = null,
        presentation = "قصة حالة اختبارية",
        history = List(HISTORY_TOTAL) { keyHistoryItem("h$it") },
        examinations = List(EXAMS_TOTAL) { keyExamItem("e$it") },
        tests = List(TESTS_TOTAL) { keyTestItem("t$it") },
        diagnosisOptions = null,
        correctDiagnosis = null,
        explanation = null,
        learningPoints = null,
        xpReward = null,
        schemaV2 = null,
        openingVignette = null,
        historyBank = null,
        criticalFacts = null,
        legacyPresentation = null
    )

    /** A finished legacy run: 3/4 history, 1/2 exams, 4/4 tests. */
    private fun finishedState(de: Boolean): Pair<CasePlayerState, CaseReportStats> {
        val state = CasePlayerState(context, legacyGermanCase(), de)
        state.revealedHistory = (0 until HISTORY_REVEALED).toSet()
        state.revealedExams = (0 until EXAMS_REVEALED).toSet()
        state.revealedTests = (0 until TESTS_REVEALED).toSet()
        return state to CaseReportStats(state)
    }

    @Test
    fun germanLegacyReportRendersPercentagesNotObjectCodes() {
        val (state, stats) = finishedState(de = true)
        composeRule.setContent { CaseLegacyKeyLines(state, stats) }

        composeRule.onNodeWithText("• Anamnese: 75% (3/4)").assertExists()
        composeRule.onNodeWithText("• Körperliche Untersuchung: 50% (1/2)").assertExists()
        composeRule.onNodeWithText("• Tests: 100% (4/4)").assertExists()
        composeRule.onNodeWithText("• Gesamteffizienz der Kernelemente: 80%").assertExists()
        assertNoObjectCodeLeaks()
    }

    @Test
    fun arabicLegacyReportRendersPercentagesNotObjectCodes() {
        val (state, stats) = finishedState(de = false)
        composeRule.setContent { CaseLegacyKeyLines(state, stats) }

        composeRule.onNodeWithText("• القصة السريرية: 75% (3/4)").assertExists()
        composeRule.onNodeWithText("• الفحص العضوي: 50% (1/2)").assertExists()
        composeRule.onNodeWithText("• الاستقصاءات: 100% (4/4)").assertExists()
        composeRule.onNodeWithText("• الكفاءة الإجمالية لكشف النقاط المفتاحية: 80%").assertExists()
        assertNoObjectCodeLeaks()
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

    private companion object {
        const val HISTORY_TOTAL = 4
        const val HISTORY_REVEALED = 3
        const val EXAMS_TOTAL = 2
        const val EXAMS_REVEALED = 1
        const val TESTS_TOTAL = 4
        const val TESTS_REVEALED = 4
    }
}
