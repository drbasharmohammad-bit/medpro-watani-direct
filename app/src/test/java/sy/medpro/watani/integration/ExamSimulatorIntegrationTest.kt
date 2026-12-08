package sy.medpro.watani.integration

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertFalse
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
 * Layer 3 — build 1.2.78, exam simulator real-format proof
 * against the REAL [ExamSimulatorScreen] and the REAL on-disk
 * section cache shape (rewritten from the 1.2.71 version,
 * which tested the old «الباطنة والجراحة» chip that did not
 * match the real blocks):
 *
 * The seeded device holds cardiology in Arabic AND its English
 * twin (the same three question ids — the way the bilingual
 * banks really download) plus surgery. Cardiology is block 1,
 * surgery is block 2, so:
 *  - «الكتلة الأولى» serves the 3 cardiology questions only
 *    (twins deduplicated), never surgery;
 *  - «الكتلة الثانية» serves the 3 surgery questions only,
 *    never cardiology;
 *  - «دورة كاملة» serves all 6 (3 + 3), both blocks present.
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
    fun block1_servesCardiologyOnly_deduplicated() {
        startExam("الكتلة الأولى", 3)

        var sawCardiology = false
        var sawSurgery = false
        repeat(3) { step ->
            if (composeRule.onAllNodesWithText("القلبية").fetchSemanticsNodes().isNotEmpty()) {
                sawCardiology = true
            }
            if (composeRule.onAllNodesWithText("الجراحة العامة").fetchSemanticsNodes().isNotEmpty()) {
                sawSurgery = true
            }
            if (step < 2) {
                composeRule.onNodeWithText("السؤال التالي").performClick()
                composeRule.waitForIdle()
            }
        }
        assertTrue("block 1 must include cardiology questions", sawCardiology)
        assertFalse("block 1 must NOT include surgery questions", sawSurgery)
    }

    @Test
    fun block2_servesSurgeryOnly() {
        startExam("الكتلة الثانية", 3)

        var sawCardiology = false
        var sawSurgery = false
        repeat(3) { step ->
            if (composeRule.onAllNodesWithText("القلبية").fetchSemanticsNodes().isNotEmpty()) {
                sawCardiology = true
            }
            if (composeRule.onAllNodesWithText("الجراحة العامة").fetchSemanticsNodes().isNotEmpty()) {
                sawSurgery = true
            }
            if (step < 2) {
                composeRule.onNodeWithText("السؤال التالي").performClick()
                composeRule.waitForIdle()
            }
        }
        assertFalse("block 2 must NOT include cardiology questions", sawCardiology)
        assertTrue("block 2 must include surgery questions", sawSurgery)
    }

    @Test
    fun fullExam_servesBothBlocks() {
        startExam("دورة كاملة", 6)

        var sawCardiology = false
        var sawSurgery = false
        repeat(6) { step ->
            if (composeRule.onAllNodesWithText("القلبية").fetchSemanticsNodes().isNotEmpty()) {
                sawCardiology = true
            }
            if (composeRule.onAllNodesWithText("الجراحة العامة").fetchSemanticsNodes().isNotEmpty()) {
                sawSurgery = true
            }
            if (step < 5) {
                composeRule.onNodeWithText("السؤال التالي").performClick()
                composeRule.waitForIdle()
            }
        }
        assertTrue("the full exam must include cardiology questions", sawCardiology)
        assertTrue("the full exam must include surgery questions", sawSurgery)
    }

    private fun startExam(kindLabel: String, expectedQuestions: Int) {
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                ExamSimulatorScreen(onBack = {})
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText(kindLabel).performClick()
        composeRule.onNodeWithText("بدء الامتحان التجريبي الآن").performClick()

        // The pool is built off the main thread now; the exam
        // starts when it is ready.
        composeRule.waitUntil(timeoutMillis = WAIT_MS) {
            composeRule.onAllNodesWithText("سؤال 1 من $expectedQuestions", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
    }

    private companion object {
        const val WAIT_MS = 20_000L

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
