package sy.medpro.watani.proofs12113

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.io.FileOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import sy.medpro.watani.data.DailyChallengeSource
import sy.medpro.watani.data.QuestionDto
import sy.medpro.watani.data.SectionCacheCrypto
import sy.medpro.watani.ui.drawer.DailyChallengeScreen
import sy.medpro.watani.ui.quiz.QuestionCard
import sy.medpro.watani.ui.theme.WataniTheme

/**
 * 1.2.113 proof: (1) «إظهار حل هذا السؤال فقط» inside
 * «اختبر نفسك» reveals exactly one question, the next stays
 * hidden; (2) a downloaded أطفال 1 bank opens in the daily
 * challenge (student report: notification arrived, screen said
 * no banks downloaded); (3) Thmanyah interface screenshot.
 */
@RunWith(AndroidJUnit4::class)
class Release12113ProofTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun shoot(name: String) {
        composeRule.waitForIdle()
        Thread.sleep(700)
        val bitmap = InstrumentationRegistry.getInstrumentation()
            .uiAutomation.takeScreenshot()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val dir = instrumentation.context.getExternalFilesDir(null)
            ?: instrumentation.targetContext.getExternalFilesDir(null)
        FileOutputStream(File(dir, name)).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        println("12113 shot $name ${bitmap.width}x${bitmap.height}")
    }

    private fun question(id: String, text: String) = QuestionDto(
        id = id, text = text,
        options = listOf("خيار أول", "خيار ثانٍ صحيح", "خيار ثالث"),
        optionLabels = null, correct = 1, correctIndices = null,
        explanation = "شرح $id", years = null, source = null,
        session = null, topics = null, free = null
    )

    @Test
    fun revealOneQuestionOnlyInSelfTest() {
        var revealed by mutableStateOf<Set<Int>>(emptySet())
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                Column(
                    Modifier.fillMaxSize()
                        .verticalScroll(rememberScrollState())
                ) {
                    Text("أورام الغدد اللعابية — اختبر نفسك")
                    listOf(0, 1).forEach { i ->
                        QuestionCard(
                            questionNumber = i + 1,
                            question = question("q$i", "سؤال الإثبات رقم ${i + 1}؟"),
                            options = listOf("خيار أول", "خيار ثانٍ صحيح", "خيار ثالث"),
                            selectedOption = 0,
                            correctIndices = listOf(1),
                            isAnswered = true,
                            solutionHidden = i !in revealed,
                            solutionRevealed = i in revealed,
                            onRevealSolution = { revealed = revealed + i },
                            onOptionSelected = {}
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        assertEquals(
            2,
            composeRule.onAllNodesWithText("إظهار حل هذا السؤال فقط")
                .fetchSemanticsNodes().size
        )
        shoot("12113_1_selftest_hidden.png")
        composeRule.onAllNodesWithText("إظهار حل هذا السؤال فقط")[0]
            .performScrollTo().performClick()
        composeRule.waitForIdle()
        // First revealed (its explanation button appears), second
        // still hidden with its own reveal button.
        composeRule.onNodeWithText("إظهار الشرح").assertIsDisplayed()
        assertEquals(
            1,
            composeRule.onAllNodesWithText("إظهار حل هذا السؤال فقط")
                .fetchSemanticsNodes().size
        )
        shoot("12113_2_one_revealed.png")
    }

    @Test
    fun downloadedPaedsBankOpensDailyChallenge() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dir = File(context.filesDir, "sections_cache").apply { mkdirs() }
        // Clean slate, then plant the downloaded أطفال 1 bank
        // exactly as the download system stores it.
        dir.listFiles()?.forEach { it.delete() }
        val envelope = """
            {"subject_name":"الأطفال 1","sessions":[{"title":"دورة","questions":[
            {"id":"paed1-1","text":"سؤال أطفال 1 للإثبات: ما العلامة الأهم؟",
             "options":["أ","ب","ج"],"correct":1,"explanation":"شرح"}]}]}
        """.trimIndent()
        val file = File(dir, "questions_الأطفال 1.json.json")
        assertTrue(SectionCacheCrypto.writeText(file, envelope))
        // Notification path and screen path read the same pool.
        val pick = DailyChallengeSource.pickToday(context)
        assertTrue("notification pick must find أطفال 1", pick != null)
        assertEquals("الأطفال 1", pick!!.first)
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                DailyChallengeScreen(onBack = {})
            }
        }
        composeRule.waitUntil(timeoutMillis = 20_000) {
            composeRule.onAllNodesWithText(
                "سؤال أطفال 1 للإثبات: ما العلامة الأهم؟"
            ).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("سؤال أطفال 1 للإثبات: ما العلامة الأهم؟")
            .assertIsDisplayed()
        shoot("12113_3_daily_paeds1.png")
    }
}
