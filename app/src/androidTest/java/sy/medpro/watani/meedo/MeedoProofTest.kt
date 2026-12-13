package sy.medpro.watani.meedo

import android.Manifest
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import sy.medpro.watani.data.OfflineStudyVault
import sy.medpro.watani.data.QuestionDto
import sy.medpro.watani.ui.home.HomeDashboardScreen
import sy.medpro.watani.ui.mascot.CatColor
import sy.medpro.watani.ui.mascot.CatMascotHost
import sy.medpro.watani.ui.mascot.CatMascotPrefs
import sy.medpro.watani.ui.mascot.CatMascotSettingsScreen
import sy.medpro.watani.ui.quiz.QuizScreen
import sy.medpro.watani.ui.theme.ThemeMode
import sy.medpro.watani.ui.theme.WataniTheme
import sy.medpro.watani.ui.theme.girlBackgroundBrush
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * «ميدو» visual proof (owner orders 2026-12-13): home streak,
 * support message in her bubble, daily-progress section, correct
 * smile, wrong comfort, settings (on by default, colours, opt-out)
 * and female-doctors mode with the pink bow. Renders the REAL
 * screens on the emulator with neutral seed state only.
 * Screenshots are pulled by scripts/run-meedo-emulator-test.sh.
 */
@RunWith(AndroidJUnit4::class)
class MeedoProofTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun shoot(name: String) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        composeRule.waitForIdle()
        runCatching {
            val automation = instrumentation.uiAutomation
            for (window in automation.windows) {
                val root = window.root ?: continue
                val anrNodes = root.findAccessibilityNodeInfosByText("isn't responding")
                if (anrNodes.isNullOrEmpty()) continue
                val waitNode = root.findAccessibilityNodeInfosByText("Wait")
                    ?.firstOrNull()
                waitNode?.performAction(
                    android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK
                )
                Thread.sleep(900)
            }
        }
        Thread.sleep(700)
        val bitmap = instrumentation.uiAutomation.takeScreenshot()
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

    private fun seedStreak(days: Int) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        InstrumentationRegistry.getInstrumentation().uiAutomation.grantRuntimePermission(
            "sy.medpro.watani", Manifest.permission.POST_NOTIFICATIONS
        )
        OfflineStudyVault.setExamDate(
            context, System.currentTimeMillis() + 21L * 86_400_000L
        )
        val format = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val activity = (0 until days).associate { offset ->
            format.format(Date(System.currentTimeMillis() - offset * 86_400_000L)) to 25
        }
        OfflineStudyVault.adoptRemoteSubjectStats(
            context, subjectAnswered = null, subjectCorrect = null,
            dailyActivity = activity
        )
        CatMascotPrefs.ensureLoaded(context)
        CatMascotPrefs.setEnabled(context, true)
        CatMascotPrefs.setColor(context, CatColor.BROWN)
        CatMascotPrefs.setReduceMotionOverride(context, false)
    }

    @Test
    fun homeStreak_supportBubble_dailyProgress() {
        seedStreak(days = 5)
        composeRule.setContent {
            WataniTheme(mode = ThemeMode.LIGHT) {
                HomeDashboardScreen(manifestVersion = null)
            }
        }
        composeRule.onNodeWithText("سلسلة دراستك", substring = true).assertIsDisplayed()
        composeRule.onAllNodesWithText("خمسة أيام", substring = true).onFirst().assertIsDisplayed()
        Thread.sleep(900)
        shoot("meedo_1_home_streak.png")

        composeRule.onNode(hasScrollAction())
            .performScrollToNode(hasText("أنا ميدو ناطرتك", substring = true))
        composeRule.waitForIdle()
        Thread.sleep(600)
        shoot("meedo_2_daily_progress.png")

        composeRule.onNode(hasScrollAction())
            .performScrollToNode(hasText("ميدو تقول لك", substring = true))
        composeRule.waitForIdle()
        Thread.sleep(600)
        shoot("meedo_3_support_bubble.png")
    }

    private fun proofQuestion(id: String) = QuestionDto(
        id = id,
        text = "مريض عمره 58 سنة يراجع بألم صدري ضاغط منذ 30 دقيقة ينتشر إلى الذراع اليسرى مع تعرّق غزير. تخطيط القلب يظهر ارتفاع قطعة ST في الاتجاهات II وIII وaVF. ما التشخيص الأرجح؟",
        options = listOf(
            "احتشاء عضلة قلبية سفلي (STEMI)",
            "ذبحة صدرية غير مستقرة",
            "التهاب التامور الحاد",
            "نوبة هلع"
        ),
        optionLabels = null,
        correct = 0,
        correctIndices = listOf(0),
        explanation = "الألم الضاغط المنتشر مع التعرّق وارتفاع ST في الاتجاهات السفلية هو الصورة الكلاسيكية لاحتشاء العضلة القلبية السفلي.",
        years = null,
        source = null,
        session = null,
        topics = null,
        free = null
    )

    @Composable
    private fun QuizWithMeedo(questionId: String) {
        Box(modifier = Modifier.fillMaxSize()) {
            QuizScreen(
                title = "أسئلة القلبية",
                questions = listOf(proofQuestion(questionId)),
                onBack = {}
            )
            CatMascotHost()
        }
    }

    @Test
    fun quizCorrect_meedoSmiles() {
        seedStreak(days = 3)
        composeRule.setContent {
            WataniTheme(mode = ThemeMode.LIGHT) { QuizWithMeedo("PROOF-MEEDO-CORRECT") }
        }
        // Her welcome bubble proves the event collector is live
        // before the answer tap.
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("ميدو", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("احتشاء عضلة قلبية سفلي", substring = true)
            .assertIsDisplayed()
            .performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("صح!", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        shoot("meedo_4_correct.png")
    }

    @Test
    fun quizWrong_meedoComforts() {
        seedStreak(days = 3)
        composeRule.setContent {
            WataniTheme(mode = ThemeMode.LIGHT) { QuizWithMeedo("PROOF-MEEDO-WRONG") }
        }
        // Her welcome bubble proves the event collector is live
        // before the answer tap.
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("ميدو", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("نوبة هلع", substring = true)
            .assertIsDisplayed()
            .performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("أوه!", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        shoot("meedo_5_wrong.png")
    }

    @Test
    fun settings_onByDefault_coloursAndOptOut() {
        seedStreak(days = 1)
        composeRule.setContent {
            WataniTheme(mode = ThemeMode.LIGHT) {
                CatMascotSettingsScreen(onBack = {})
            }
        }
        composeRule.onNodeWithText("تشغيل ميدو", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("مفعّلة افتراضياً", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("لون ميدو", substring = true).assertIsDisplayed()
        Thread.sleep(700)
        shoot("meedo_6_settings_colors.png")
    }

    @Test
    fun girlMode_feminineAndBow() {
        seedStreak(days = 2)
        composeRule.setContent {
            WataniTheme(mode = ThemeMode.GIRL) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(girlBackgroundBrush())
                ) {
                    HomeDashboardScreen(manifestVersion = null)
                }
            }
        }
        composeRule.onNodeWithText("سلسلة دراستك", substring = true).assertIsDisplayed()
        composeRule.onAllNodesWithText("يومان", substring = true).onFirst().assertIsDisplayed()
        Thread.sleep(900)
        shoot("meedo_7_girl.png")
    }
}
