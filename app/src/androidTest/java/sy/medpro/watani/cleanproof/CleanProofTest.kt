package sy.medpro.watani.cleanproof

import android.Manifest
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import sy.medpro.watani.data.OfflineStudyVault
import sy.medpro.watani.data.QuestionDto
import sy.medpro.watani.ui.focus.FocusScreen
import sy.medpro.watani.ui.home.HomeDashboardScreen
import sy.medpro.watani.ui.host.DrawerHost
import sy.medpro.watani.ui.quiz.QuizScreen
import sy.medpro.watani.ui.theme.ThemeMode
import sy.medpro.watani.ui.theme.WataniTheme

/**
 * Clean-build visual proof (owner order 2026-12-14): the home
 * page, the drawer Tools group and a quiz question render with
 * no character anywhere, while the kept update fixes stay —
 * home without the readiness / due-review cards, compact goals,
 * and the saved focus-session history. Renders the REAL screens
 * on the emulator with neutral seed state only. Screenshots are
 * pulled by scripts/run-clean-emulator-test.sh.
 */
@RunWith(AndroidJUnit4::class)
class CleanProofTest {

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

    private fun seedStudyDays(days: Int) {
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
    }

    @Test
    fun home_noCharacter_noReadinessCard() {
        seedStudyDays(days = 5)
        composeRule.setContent {
            WataniTheme(mode = ThemeMode.LIGHT) {
                HomeDashboardScreen(manifestVersion = null)
            }
        }
        composeRule.waitForIdle()
        // No streak/character card, no readiness card on home
        // (owner orders 2026-12-13 and 2026-12-14).
        assertTrue(
            composeRule.onAllNodesWithText("سلسلة دراستك", substring = true)
                .fetchSemanticsNodes().isEmpty()
        )
        assertTrue(
            composeRule.onAllNodesWithText("جاهزيتك للامتحان الوطني", substring = true)
                .fetchSemanticsNodes().isEmpty()
        )
        Thread.sleep(900)
        shoot("clean_1_home.png")

        composeRule.onNode(hasScrollAction())
            .performScrollToNode(hasText("أهدافي اليوم", substring = true))
        composeRule.waitForIdle()
        Thread.sleep(600)
        shoot("clean_1b_home_goals.png")
        assertTrue(
            composeRule.onAllNodesWithText("مراجعة مستحقة", substring = true)
                .fetchSemanticsNodes().isEmpty()
        )
    }

    @Test
    fun settings_toolsGroup_threeSwitches() {
        seedStudyDays(days = 1)
        composeRule.setContent {
            WataniTheme(mode = ThemeMode.LIGHT) {
                Box {
                    DrawerHost(
                        drawerOpen = true,
                        themeMode = ThemeMode.LIGHT,
                        girlMode = false,
                        onCloseDrawer = {},
                        onDrawerAction = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNode(hasScrollAction())
            .performScrollToNode(hasText("الأدوات"))
        composeRule.waitUntilAtLeastOneExists(hasText("الأدوات"), 10_000)
        composeRule.onNodeWithText("الأدوات").performClick()
        // Since 1.2.87 the four standalone rows sit above the
        // groups, so the switch rows (eye, vibration, night
        // mode, Girl) start below the fold: scrolling only to
        // the eye row leaves «الوضع الليلي» two rows further
        // down, off-screen. Scroll to «Girl», the last switch
        // row, so all three switches are composed and displayed
        // together.
        composeRule.onNode(hasScrollAction())
            .performScrollToNode(hasText("Girl"))
        composeRule.waitUntilAtLeastOneExists(hasText("حماية العين والوضعية"), 10_000)
        composeRule.onNodeWithText("حماية العين والوضعية").assertIsDisplayed()
        composeRule.onNodeWithText("الوضع الليلي").assertIsDisplayed()
        // 1.2.99: مفتاح اهتزاز الخطأ حُذف نهائياً — الاهتزاز دائم.
        composeRule.onNodeWithText("اهتزاز عند الخطأ").assertDoesNotExist()
        // Eye rest, night mode, Girl — exactly three switches in
        // the expanded Tools group, nothing else.
        val switchCount = composeRule.onAllNodes(isToggleable())
            .fetchSemanticsNodes().size
        assertTrue("expected the three Tools switches", switchCount == 3)
        shoot("clean_2_settings.png")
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

    @Test
    fun quizQuestion_noCharacter() {
        seedStudyDays(days = 3)
        composeRule.setContent {
            WataniTheme(mode = ThemeMode.LIGHT) {
                QuizScreen(
                    title = "أسئلة القلبية",
                    questions = listOf(proofQuestion("PROOF-CLEAN-QUESTION")),
                    onBack = {}
                )
            }
        }
        composeRule.onNodeWithText("احتشاء عضلة قلبية سفلي", substring = true)
            .assertIsDisplayed()
        Thread.sleep(700)
        shoot("clean_3_question.png")
        composeRule.onNodeWithText("احتشاء عضلة قلبية سفلي", substring = true)
            .performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            // «صح!» was the deleted character's bubble; the clean
            // correct-answer proof is now the progress row accuracy.
            composeRule.onAllNodesWithText("الدقة: 100%", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        shoot("clean_4_question_answered.png")
    }

    @Test
    fun focusHistory_savedSubjectSectionMinutes() {
        seedStudyDays(days = 2)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        // Seed one honestly-saved session through the real codec +
        // the engine's own prefs file, then restore via init.
        val record = sy.medpro.watani.data.FocusSessionRecord(
            endedAtMs = System.currentTimeMillis(),
            subject = "القلبية",
            section = "قصور القلب",
            minutes = 25,
            plannedMinutes = 25,
            completed = true
        )
        context.getSharedPreferences("watani_focus_timer", android.content.Context.MODE_PRIVATE)
            .edit()
            .putString(
                "session_history_json",
                sy.medpro.watani.data.FocusHistoryCodec.encode(listOf(record))
            )
            .apply()
        sy.medpro.watani.data.FocusTimerEngine.init(context)
        composeRule.setContent {
            WataniTheme(mode = ThemeMode.LIGHT) { FocusScreen() }
        }
        composeRule.onNode(hasScrollAction())
            .performScrollToNode(hasText("القلبية — قصور القلب", substring = true))
        composeRule.waitForIdle()
        composeRule.onNodeWithText("القلبية — قصور القلب", substring = true)
            .assertIsDisplayed()
        composeRule.onNode(hasScrollAction())
            .performScrollToNode(hasText("25 دقيقة — جلسة مكتملة", substring = true))
        composeRule.waitForIdle()
        composeRule.onNodeWithText("25 دقيقة — جلسة مكتملة", substring = true)
            .assertIsDisplayed()
        Thread.sleep(600)
        shoot("clean_5_focus_history.png")
    }
}
