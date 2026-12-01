package sy.medpro.watani.girl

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
import androidx.compose.ui.test.onAllNodes
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import sy.medpro.watani.data.DownloadedSectionEntity
import sy.medpro.watani.data.ManifestFileEntry
import sy.medpro.watani.data.OfflineStudyVault
import sy.medpro.watani.data.QuestionDto
import sy.medpro.watani.ui.home.BankSection
import sy.medpro.watani.ui.home.HomeDashboardScreen
import sy.medpro.watani.ui.home.HomeScreen
import sy.medpro.watani.ui.library.LibraryScreen
import sy.medpro.watani.ui.quiz.QuizScreen
import sy.medpro.watani.ui.theme.ThemeMode
import sy.medpro.watani.ui.theme.WataniTheme
import sy.medpro.watani.ui.theme.girlBackgroundBrush
import sy.medpro.watani.ui.tools.ToolsScreen
import sy.medpro.watani.ui.viewmodel.AppTab
import java.io.File
import java.io.FileOutputStream

/**
 * Girl-mode visual proof for the channel announcement material
 * (doctor's order 1 Dec 2026: «بدي شو اعلامي عند مود البنات بالتطبيق
 * لقطات حقيقة ننزلها على قناة التيلغرام — شوفني قبل ما تنشر»).
 *
 * Renders the REAL app screens under the real WataniTheme(mode =
 * GIRL) on the emulator — the same proof harness as the 1.2.67 dark
 * palette shots — with neutral seed state only (generic greeting,
 * sample manifest entries): no account name, no personal data.
 * The Girl gradient is painted at the app root in production, so
 * the browsing screens are wrapped in the same root brush here.
 * Screenshots are pulled by scripts/run-girl-emulator-test.sh.
 */
@RunWith(AndroidJUnit4::class)
class GirlPaletteProofTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun shoot(name: String) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        composeRule.waitForIdle()
        // Sweep a system ANR dialog off the display first (same
        // backstop as the dark proof: a launcher «isn't responding»
        // dialog must never land on a proof shot).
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
        Thread.sleep(600)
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

    /** The production app root in Girl mode: the approved gradient
     *  brush behind every browsing screen. */
    @Composable
    private fun GirlRoot(content: @Composable () -> Unit) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(girlBackgroundBrush())
        ) { content() }
    }

    @Test
    fun homeGirl_rosesPetalsAndCountdown() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.uiAutomation.grantRuntimePermission(
            "sy.medpro.watani", Manifest.permission.POST_NOTIFICATIONS
        )
        val context = instrumentation.targetContext
        // Same neutral seed as the dark proof: an exam date ~3 weeks
        // out so the countdown digits render.
        OfflineStudyVault.setExamDate(
            context, System.currentTimeMillis() + 21L * 86_400_000L
        )
        composeRule.setContent {
            WataniTheme(mode = ThemeMode.GIRL) {
                GirlRoot { HomeDashboardScreen(manifestVersion = null) }
            }
        }
        composeRule.onNodeWithText("العد التنازلي للامتحان الوطني", substring = true)
            .assertIsDisplayed()
        // Let the falling petals get mid-flight before the shot.
        Thread.sleep(2200)
        shoot("girl_1_home.png")
    }

    @Test
    fun bankGirl_subjectList() {
        fun entry(count: Int) = ManifestFileEntry(
            hash = "proof", size = 1024L, count = count, version = "1"
        )
        val files = mapOf(
            "questions/القلبية.json" to entry(1250),
            "questions/التوليد.json" to entry(980),
            "questions/الهضمية.json" to entry(860),
            "questions/العصبية.json" to entry(745)
        )
        val downloaded = listOf(
            DownloadedSectionEntity(
                sectionPath = "questions/القلبية.json", version = "1",
                hash = "proof", count = 1250, downloadedAt = 0L
            )
        )
        composeRule.setContent {
            WataniTheme(mode = ThemeMode.GIRL) {
                GirlRoot {
                    HomeScreen(
                        currentTab = AppTab.BANK,
                        manifestVersion = null,
                        files = files,
                        isLoadingManifest = false,
                        manifestError = null,
                        downloadedSections = downloaded,
                        downloadingPaths = emptySet(),
                        downloadError = null,
                        casesList = emptyList(),
                        onTabSelected = {},
                        onRefreshManifest = {},
                        onDownloadSection = { _, _ -> },
                        onOpenSubject = { _, _, _ -> },
                        onOpenUniversity = { _, _ -> },
                        onCaseClick = {},
                        bankSection = BankSection.WATANI,
                        onBankSectionChange = {}
                    )
                }
            }
        }
        composeRule.onNodeWithText("القلبية", substring = true).assertIsDisplayed()
        composeRule.onAllNodesWithText("تحميل", substring = true)
            .onFirst().assertIsDisplayed()
        shoot("girl_2_bank.png")
    }

    private fun proofQuestion() = QuestionDto(
        id = "PROOF-GIRL-1",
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
        explanation = "الألم الضاغط المنتشر مع التعرّق وارتفاع ST في الاتجاهات السفلية (II, III, aVF) هو الصورة الكلاسيكية لاحتشاء العضلة القلبية السفلي بقطعة ST مرتفعة، وهو حالة إسعافية تستدعي إعادة التروية الفورية.",
        years = null,
        source = null,
        session = null,
        topics = null,
        free = null
    )

    @Test
    fun quizGirl_answeredQuestionAndExplanation() {
        composeRule.setContent {
            WataniTheme(mode = ThemeMode.GIRL) {
                QuizScreen(
                    title = "أسئلة القلبية",
                    questions = listOf(proofQuestion()),
                    onBack = {}
                )
            }
        }
        composeRule.onNodeWithText("احتشاء عضلة قلبية سفلي", substring = true)
            .assertIsDisplayed()
            .performClick()
        composeRule.waitForIdle()
        shoot("girl_3_quiz.png")
        // Open the explanation (the student's own flow) for the
        // second shot: the explanation on the flat paper-pink
        // study surface.
        composeRule.onAllNodes(hasScrollAction()).onFirst()
            .performScrollToNode(hasText("إظهار الشرح"))
        composeRule.onNodeWithText("إظهار الشرح").performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodes(hasScrollAction()).onFirst()
            .performScrollToNode(hasText("إعادة التروية الفورية", substring = true))
        composeRule.onNodeWithText("إعادة التروية الفورية", substring = true)
            .assertIsDisplayed()
        shoot("girl_4_quiz_explanation.png")
    }

    @Test
    fun libraryGirl_entries() {
        composeRule.setContent {
            WataniTheme(mode = ThemeMode.GIRL) {
                GirlRoot { LibraryScreen() }
            }
        }
        // Repository-driven screen: give it time to settle into its
        // loaded state (same settle as the theme-coverage proof).
        Thread.sleep(6000)
        composeRule.waitForIdle()
        shoot("girl_5_library.png")
    }

    @Test
    fun toolsGirl_grid() {
        composeRule.setContent {
            WataniTheme(mode = ThemeMode.GIRL) {
                GirlRoot { ToolsScreen(onToolClick = {}) }
            }
        }
        composeRule.waitForIdle()
        shoot("girl_6_tools.png")
    }
}
