package sy.medpro.watani.integration

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import sy.medpro.watani.ui.simulator.ExamSimulatorScreen
import sy.medpro.watani.ui.theme.WataniTheme

/**
 * Layer 3 — build 1.2.71, exam simulator diagnosis items B-2 and
 * B-3 proven against the REAL [ExamSimulatorScreen] and the REAL
 * on-disk section cache shape:
 *
 * The seeded device holds cardiology in Arabic AND its English
 * twin (the same three question ids — the way the bilingual
 * banks really download) plus surgery. Choosing the
 * «الباطنة والجراحة» scope must produce an exam of SIX questions
 * (3 cardiology + 3 surgery, twins deduplicated) — never the
 * surgery-only exam the old substring scope silently produced
 * (no subject name contains «باطنة»), and never nine (the twin
 * counted twice).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w800dp-h1280dp")
class ExamSimulatorIntegrationTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val context: Context =
        androidx.test.core.app.ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() {
        IntegrationTestSupport.ensureFirebaseApp(context)
        IntegrationTestSupport.clearLocalState(context)
        IntegrationTestSupport.seedSection(context, "questions/القلبية", envelope("القلبية", "C"))
        IntegrationTestSupport.seedSection(context, "questions_en/القلبية", envelope("القلبية", "C"))
        IntegrationTestSupport.seedSection(context, "questions/الجراحة العامة", envelope("الجراحة العامة", "S"))
    }

    @Test
    fun internalAndSurgeryScope_drawsBothSpecialties_deduplicated() {
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                ExamSimulatorScreen(onBack = {})
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("الباطنة والجراحة").performClick()
        composeRule.onNodeWithText("بدء الامتحان التجريبي الآن").performClick()

        // The pool is built off the main thread now; the exam
        // starts when it is ready. Six questions, not three, not
        // nine.
        composeRule.waitUntil(timeoutMillis = WAIT_MS) {
            composeRule.onAllNodesWithText("سؤال 1 من 6", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }

        var sawCardiology = false
        var sawSurgery = false
        repeat(EXAM_QUESTIONS) { step ->
            if (composeRule.onAllNodesWithText("القلبية").fetchSemanticsNodes().isNotEmpty()) {
                sawCardiology = true
            }
            if (composeRule.onAllNodesWithText("الجراحة العامة").fetchSemanticsNodes().isNotEmpty()) {
                sawSurgery = true
            }
            if (step < EXAM_QUESTIONS - 1) {
                composeRule.onNodeWithText("السؤال التالي").performClick()
                composeRule.waitForIdle()
            }
        }
        assertTrue("the exam must include cardiology questions", sawCardiology)
        assertTrue("the exam must include surgery questions", sawSurgery)
    }

    private companion object {
        const val WAIT_MS = 20_000L
        const val EXAM_QUESTIONS = 6

        fun envelope(subject: String, prefix: String): String {
            val questions = (1..3).joinToString(",") { n ->
                """{"id":"SIM-$prefix$n","text":"سؤال محاكاة $prefix رقم $n",""" +
                    """"options":["أ","ب","ج","د"],"correct":0,""" +
                    """"explanation":"شرح محاكاة $prefix رقم $n"}"""
            }
            return """{"version":1,"subject_name":"$subject",""" +
                """"topics":[{"name":"موضوع المحاكاة","questions":[$questions]}]}"""
        }
    }
}
