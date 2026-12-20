package sy.medpro.watani.proofs1292

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.io.FileOutputStream
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import sy.medpro.watani.data.SectionCacheCrypto
import sy.medpro.watani.ui.simulator.ExamSimulatorScreen
import sy.medpro.watani.ui.theme.WataniTheme

/**
 * 1.2.92 interactive proof (owner screenshot: the exam setup had
 * no visible start button):
 * 1. the setup shows the sticky start button, pressing it really
 *    starts a session (first question + running timer);
 * 2. the «أسئلة داعمة» source is selectable, its pack (seeded in
 *    the section cache exactly as a download would land it) is
 *    read, and pressing start serves a supporting question.
 */
@RunWith(AndroidJUnit4::class)
class Release1292ProofTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun seedSupportingPack() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dir = File(context.filesDir, "sections_cache")
        dir.mkdirs()
        val questions = listOf(
            Triple("PAR-PROOF-1", "القلبية", "سؤال داعم تجريبي أول عن قصور القلب"),
            Triple("PAR-PROOF-2", "الأطفال 1", "سؤال داعم تجريبي ثانٍ عن الرضع"),
            Triple("PAR-PROOF-3", "الجلدية", "سؤال داعم تجريبي ثالث عن الجلد")
        ).joinToString(",") { (id, subject, stem) ->
            """{"id":"$id","subject":"$subject","topic":"إثبات","stem":"$stem",""" +
                """"options":["خيار أ","خيار ب","خيار ج","خيار د","خيار هـ"],""" +
                """"correct":0,"explanation":"شرح السؤال الداعم التجريبي"}"""
        }
        val pack = """{"version":1,"count":3,"questions":[$questions]}"""
        // getSectionFile("parallel_questions.json") shape:
        // sections_cache/parallel_questions.json.json, encrypted.
        SectionCacheCrypto.writeText(File(dir, "parallel_questions.json.json"), pack)
    }

    private fun shoot(name: String) {
        composeRule.waitForIdle()
        Thread.sleep(800)
        val bitmap = InstrumentationRegistry.getInstrumentation()
            .uiAutomation.takeScreenshot()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val dir = instrumentation.context.getExternalFilesDir(null)
            ?: instrumentation.targetContext.getExternalFilesDir(null)
        FileOutputStream(File(dir, name)).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
    }

    @Test
    fun setupStartButtonVisibleAndSessionReallyStarts() {
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                ExamSimulatorScreen(onBack = {})
            }
        }
        composeRule.onNodeWithText("بدء الامتحان التجريبي الآن").assertIsDisplayed()
        composeRule.onNodeWithText("أسئلة داعمة").assertIsDisplayed()
        shoot("1292_1_setup_start_visible.png")
        composeRule.onNodeWithText("بدء الامتحان التجريبي الآن").performClick()
        composeRule.waitUntil(timeoutMillis = 15_000) {
            composeRule.onAllNodes(
                androidx.compose.ui.test.hasText("الزمن المتبقي", substring = true)
            ).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("الزمن المتبقي", substring = true).assertIsDisplayed()
        shoot("1292_2_session_started.png")
    }

    @Test
    fun supportingSourceServesSupportingQuestion() {
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                ExamSimulatorScreen(onBack = {})
            }
        }
        composeRule.onNodeWithText("أسئلة داعمة").performClick()
        composeRule.waitUntil(timeoutMillis = 15_000) {
            composeRule.onAllNodes(
                androidx.compose.ui.test.hasText("جاهزة على جهازك", substring = true)
            ).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("بدء الامتحان التجريبي الآن").assertIsDisplayed()
        shoot("1292_3_supporting_source.png")
        composeRule.onNodeWithText("بدء الامتحان التجريبي الآن").performClick()
        composeRule.waitUntil(timeoutMillis = 15_000) {
            composeRule.onAllNodes(
                androidx.compose.ui.test.hasText("سؤال داعم تجريبي أول", substring = true)
            ).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("سؤال داعم تجريبي أول", substring = true)
            .assertIsDisplayed()
        composeRule.onNodeWithText("الزمن المتبقي", substring = true).assertIsDisplayed()
        shoot("1292_4_supporting_session.png")
    }
}
