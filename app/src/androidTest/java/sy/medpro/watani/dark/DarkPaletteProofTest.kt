package sy.medpro.watani.dark

import android.Manifest
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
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
import sy.medpro.watani.data.DownloadedSectionEntity
import sy.medpro.watani.data.ManifestFileEntry
import sy.medpro.watani.data.OfflineStudyVault
import sy.medpro.watani.data.QuestionDto
import sy.medpro.watani.ui.home.BankSection
import sy.medpro.watani.ui.home.HomeDashboardScreen
import sy.medpro.watani.ui.home.HomeScreen
import sy.medpro.watani.ui.quiz.QuizScreen
import sy.medpro.watani.ui.theme.ThemeMode
import sy.medpro.watani.ui.theme.WataniTheme
import sy.medpro.watani.ui.viewmodel.AppTab
import java.io.File
import java.io.FileOutputStream

/**
 * Dark-palette visual proof (build 1.2.67).
 *
 * The doctor's device report on the old night mode: Home «سيء» —
 * the whole screen drowned in saturated maroon and the exam
 * countdown digits were nearly unreadable (measured afterwards:
 * maroon #5E1224 on the dark featured surface = 1.07:1). His order:
 * «ابحث و زبط الوضع الليلي بشكل جيد» — research it and fix it
 * properly, no mockups round.
 *
 * The 1.2.67 palette follows Material Design's dark-theme guidance:
 * neutral charcoal surfaces (#121212 base, lightness-stepped cards),
 * ivory text (16.2:1 on the background), burgundy kept ONLY as a
 * limited accent — lifted to DarkPrimaryLift so it still passes
 * WCAG on dark surfaces — and the countdown pair pinned at 12.88:1
 * by DarkContrastTest.
 *
 * This test renders the three screens the doctor named by his
 * screenshot — Home (with a seeded exam date so the countdown
 * DIGITS render), the Watani bank list, and a quiz question
 * (answered, so the verdict colours show) — all under the real
 * WataniTheme(mode = DARK) on a real (emulated) Android runtime.
 * Screenshots land in the app's external files dir and are pulled
 * by scripts/run-dark-emulator-test.sh as the visual proof
 * artifact attached to RELEASE_1_2_67.md.
 */
@RunWith(AndroidJUnit4::class)
class DarkPaletteProofTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun shoot(name: String) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        composeRule.waitForIdle()
        // Sweep a system ANR dialog off the display first: on the
        // CI emulator the Pixel Launcher can hang under load and
        // its "isn't responding" dialog (with its dimming scrim)
        // lands ON TOP of the app in the screenshot — it ruined
        // two otherwise-good proof shots in run 46714194349. The
        // sweep clicks the dialog's own «Wait» button through the
        // accessibility tree and is fully guarded: a screenshot
        // nicety must never fail a proof test.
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
        // Same provisioning discipline as BidiProofTest: the system
        // provisions this directory on request; raw paths under
        // Android/data do not exist until provisioned this way.
        val dir = instrumentation.context.getExternalFilesDir(null)
            ?: instrumentation.targetContext.getExternalFilesDir(null)
        val target = File(dir, name)
        FileOutputStream(target).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        // AGP pulls whatever the test writes into its
        // additionalTestOutputDir back to the host BEFORE it
        // uninstalls the app (the run-as pull after the task loses
        // that race — the same silent 42-byte error text the bidi
        // artifact carries). That directory IS the test app's own
        // external files dir — resolved through the context API,
        // never the raw argument path (raw Android/data paths are
        // not writable under scoped storage and an ENOENT here
        // must never fail a proof test: the copy is evidence, the
        // assertions are the proof — so it is fully guarded).
        runCatching {
            val extraDir = instrumentation.context.getExternalFilesDir(null)
            if (extraDir != null) {
                FileOutputStream(File(extraDir, name)).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
            }
        }
        bitmap.recycle()
        android.util.Log.i(
            "ProofShoot",
            "wrote ${target.absolutePath} exists=${target.exists()} len=${target.length()}"
        )
    }

    @Test
    fun homeDark_countdownDigitsReadable() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        // The home screen refreshes its lock-screen countdown card;
        // grant the notification permission so that path runs exactly
        // as it does on a real device.
        instrumentation.uiAutomation.grantRuntimePermission(
            "sy.medpro.watani", Manifest.permission.POST_NOTIFICATIONS
        )
        val context = instrumentation.targetContext
        // Seed a student exam date ~3 weeks out so the countdown
        // card renders its digit units (the doctor's defect site).
        OfflineStudyVault.setExamDate(
            context, System.currentTimeMillis() + 21L * 86_400_000L
        )
        composeRule.setContent {
            WataniTheme(mode = ThemeMode.DARK) {
                HomeDashboardScreen(manifestVersion = null)
            }
        }
        composeRule.onNode(hasText("العد التنازلي للامتحان الوطني", substring = true))
            .assertIsDisplayed()
        composeRule.onNode(hasText("ثانية", substring = true)).assertIsDisplayed()
        shoot("dark_1_home.png")
    }

    @Test
    fun bankDark_subjectListReadable() {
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
            WataniTheme(mode = ThemeMode.DARK) {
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
        composeRule.onNode(hasText("القلبية", substring = true)).assertIsDisplayed()
        // Every subject card carries its own «تحميل» button — the
        // first one stands for all four (a plain onNode throws on
        // the 4 matches).
        composeRule.onAllNodesWithText("تحميل", substring = true)
            .onFirst().assertIsDisplayed()
        shoot("dark_2_bank.png")
    }

    @Test
    fun quizDark_answeredQuestionReadable() {
        val question = QuestionDto(
            id = "PROOF-DARK-1",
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
        composeRule.setContent {
            WataniTheme(mode = ThemeMode.DARK) {
                QuizScreen(
                    title = "القلبية — إثبات الوضع الليلي",
                    questions = listOf(question),
                    onBack = {}
                )
            }
        }
        composeRule.onNode(hasText("احتشاء عضلة قلبية سفلي", substring = true))
            .assertIsDisplayed()
            .performClick()
        composeRule.waitForIdle()
        // The answered state (verdict borders + explanation entry)
        // is the dark surface under proof — shoot it at the top.
        shoot("dark_3_quiz.png")
        // The explanation sits behind the «إظهار الشرح» button
        // (the student's own flow since 1.2.3): scroll to it, open
        // it, then the explanation text must scroll into view in
        // dark mode (throws if it never appears).
        composeRule.onNode(hasScrollAction())
            .performScrollToNode(hasText("إظهار الشرح"))
        composeRule.onNodeWithText("إظهار الشرح").performClick()
        composeRule.waitForIdle()
        composeRule.onNode(hasScrollAction())
            .performScrollToNode(hasText("إعادة التروية الفورية", substring = true))
        composeRule.onNode(hasText("إعادة التروية الفورية", substring = true))
            .assertIsDisplayed()
    }
}
