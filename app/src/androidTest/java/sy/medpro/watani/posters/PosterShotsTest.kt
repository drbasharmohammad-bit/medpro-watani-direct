package sy.medpro.watani.posters

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.FirebaseAuth
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import sy.medpro.watani.GateSession
import sy.medpro.watani.LocalGateSession
import sy.medpro.watani.data.SectionCacheCrypto
import sy.medpro.watani.data.SectionKey
import sy.medpro.watani.data.SwitchState
import sy.medpro.watani.ui.home.BankSection
import sy.medpro.watani.ui.host.DrawerScreensActions
import sy.medpro.watani.ui.host.DrawerScreensHost
import sy.medpro.watani.ui.host.DrawerScreensState
import sy.medpro.watani.ui.host.TabContentHost
import sy.medpro.watani.ui.host.TabHostActions
import sy.medpro.watani.ui.host.TabHostCallbacks
import sy.medpro.watani.ui.host.TabHostState
import sy.medpro.watani.ui.logbook.LogbookRepository
import sy.medpro.watani.ui.theme.ThemeMode
import sy.medpro.watani.ui.theme.WataniTheme
import sy.medpro.watani.ui.viewmodel.AppTab
import sy.medpro.watani.ui.viewmodel.MainViewModel
import sy.medpro.watani.ui.viewmodel.UiState

/**
 * Poster screenshots (owner order 2026-12-21): real in-tool
 * screens for the defective tool posters. Content is the real
 * published content, downloaded by CI into androidTest assets
 * (never committed) and seeded into the app's own caches —
 * tools1283/ for the four server tools + audio cases,
 * sections_cache (encrypted, via SectionCacheCrypto) for the
 * section packs — exactly as a student's downloaded copy sits.
 * The activated session is the same androidTest-only seam as
 * LockedCrawlProofTest (qa-test@medpro.invalid). Logbook /
 * med-search use a throwaway anonymous Firebase identity.
 * Nothing here ships in the sold APK.
 */
@RunWith(AndroidJUnit4::class)
class PosterShotsTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val context: Context get() = instrumentation.targetContext

    // ------------------------------------------------ seeding

    @Before
    fun seed() {
        val marker = File(context.filesDir, "poster_seed_v1.done")
        if (marker.exists()) return
        val assets = instrumentation.context.assets
        // tools1283/: index.json + case files + images
        copyAssetTree(assets, "poster/tools", File(context.filesDir, "tools1283"))
        // sections_cache packs (encrypted like a real download)
        val sectionsDir = File(context.filesDir, "sections_cache")
        for (pack in PACKS) {
            val text = assets.open("poster/packs/$pack").bufferedReader().readText()
            SectionCacheCrypto.writeText(File(sectionsDir, "$pack.json"), text)
        }
        // Planner: a far-future exam date (student + admin keys)
        // so no "باقي 1 يوماً" can appear in the poster.
        val far = System.currentTimeMillis() + 150L * 24 * 3600 * 1000
        context.getSharedPreferences("watani_offline_study_vault", Context.MODE_PRIVATE)
            .edit()
            .putInt("total_answered", 0)
            .putInt("exam_days_remaining", 150)
            .putLong("exam_date_millis", far)
            .putLong("admin_exam_date_millis", far)
            .putInt("daily_study_hours", 8)
            .commit()
        marker.writeText("ok")
    }

    private fun copyAssetTree(assets: android.content.res.AssetManager, path: String, dest: File) {
        val children = assets.list(path).orEmpty()
        if (children.isEmpty()) {
            dest.parentFile?.mkdirs()
            assets.open(path).use { input ->
                FileOutputStream(dest).use { input.copyTo(it) }
            }
            return
        }
        dest.mkdirs()
        for (child in children) copyAssetTree(assets, "$path/$child", File(dest, child))
    }

    // ------------------------------------------------ helpers

    private fun session() = GateSession(
        email = "qa-test@medpro.invalid",
        isActivated = true,
        deviceAllowed = true,
        deviceMessage = null,
        sectionStates = SectionKey.entries.associateWith { SwitchState.ACTIVATED }
    )

    private fun openDrawer(title: String) {
        val app = context.applicationContext as Application
        val viewModel = MainViewModel(app)
        var drawer by mutableStateOf<String?>(title)
        composeRule.setContent {
            CompositionLocalProvider(LocalGateSession provides session()) {
                WataniTheme(mode = ThemeMode.LIGHT) {
                    DrawerScreensHost(
                        title = drawer ?: title,
                        viewModel = viewModel,
                        state = DrawerScreensState(false, null),
                        actions = DrawerScreensActions(
                            onDrawerScreenChange = { drawer = it },
                            onMistakesAutoReviewChange = {},
                            onTipsSubjectChange = {},
                            onShowActivationPrompt = {}
                        )
                    )
                }
            }
        }
    }

    private fun openTab(tab: AppTab) {
        val app = context.applicationContext as Application
        val viewModel = MainViewModel(app)
        composeRule.setContent {
            CompositionLocalProvider(LocalGateSession provides session()) {
                WataniTheme(mode = ThemeMode.LIGHT) {
                    Column(Modifier.fillMaxSize()) {
                        Box(Modifier.weight(1f)) {
                            TabContentHost(
                                tab = tab,
                                viewModel = viewModel,
                                state = TabHostState(
                                    uiState = UiState(currentTab = tab),
                                    downloadedSections = emptyList(),
                                    casesList = emptyList(),
                                    bankSection = BankSection.WATANI,
                                    girlMode = false
                                ),
                                actions = TabHostActions(
                                    requestTab = { true },
                                    openToolOrDrawer = {},
                                    onOpenActivationForTab = {},
                                    onRequireActivation = {},
                                    onOpenDrawerScreen = {},
                                    onReaderFullscreenChange = {}
                                ),
                                callbacks = TabHostCallbacks(
                                    onOpenSubject = { _, _, _ -> },
                                    onBankSectionChange = {}
                                )
                            )
                        }
                    }
                }
            }
        }
    }

    private fun texts(): List<String> = try {
        composeRule.onAllNodesWithText("", substring = true)
            .fetchSemanticsNodes()
            .mapNotNull { node ->
                try {
                    node.config[androidx.compose.ui.semantics.SemanticsProperties.Text]
                        .joinToString("") { it.text }
                } catch (_: Exception) {
                    null
                }
            }
            .filter { it.isNotBlank() }
    } catch (_: Exception) {
        emptyList()
    }

    private fun waitText(sub: String, timeoutMs: Long = 25_000): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val found = try {
                composeRule.onAllNodesWithText(sub, substring = true)
                    .fetchSemanticsNodes().isNotEmpty()
            } catch (_: Exception) {
                false
            }
            if (found) return true
            Thread.sleep(400)
        }
        log("WAIT-MISS: $sub | visible=${texts().take(12)}")
        return false
    }

    private fun clickText(sub: String, index: Int = 0): Boolean {
        return try {
            val nodes = composeRule.onAllNodesWithText(sub, substring = true)
            if (nodes.fetchSemanticsNodes().size <= index) {
                log("CLICK-MISS: $sub[$index] | visible=${texts().take(12)}")
                false
            } else {
                nodes[index].performClick()
                composeRule.waitForIdle()
                Thread.sleep(700)
                true
            }
        } catch (e: Exception) {
            log("CLICK-FAIL: $sub ${e.message}")
            false
        }
    }

    private fun swipe() {
        try {
            composeRule.onRoot().performTouchInput {
                swipeUp(startY = height * 0.82f, endY = height * 0.42f)
            }
            composeRule.waitForIdle()
            Thread.sleep(600)
        } catch (_: Exception) {
        }
    }

    private fun scrollTo(sub: String): Boolean {
        return try {
            composeRule.onAllNodes(hasScrollAction()).onFirst()
                .performScrollToNode(hasText(sub, substring = true))
            composeRule.waitForIdle()
            Thread.sleep(600)
            true
        } catch (e: Exception) {
            log("SCROLL-MISS: $sub ${e.message}")
            false
        }
    }

    private fun log(line: String) {
        android.util.Log.i("PosterShots", line)
        val dir = context.getExternalFilesDir(null)
        File(dir, "poster-manifest.txt").appendText(line + "\n")
    }

    private fun shot(name: String) {
        composeRule.waitForIdle()
        Thread.sleep(900)
        val bitmap = instrumentation.uiAutomation.takeScreenshot()
        val dir = context.getExternalFilesDir(null)
        val target = File(dir, "poster_$name.png")
        FileOutputStream(target).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        log("SHOT $name bytes=${target.length()} texts=${texts().take(14)}")
    }

    private fun signInAnonymous(): String? {
        val auth = FirebaseAuth.getInstance()
        auth.currentUser?.let { return it.uid }
        // Anonymous auth is disabled; use a throwaway email test
        // account (created here, deleted by deleteTestUser()).
        val email = "qa-poster@medpro.invalid"
        val password = "PosterQa-2026-test"
        return try {
            val result = try {
                Tasks.await(auth.signInWithEmailAndPassword(email, password), 30, TimeUnit.SECONDS)
            } catch (_: Exception) {
                Tasks.await(auth.createUserWithEmailAndPassword(email, password), 30, TimeUnit.SECONDS)
            }
            result.user?.uid
        } catch (e: Exception) {
            log("TESTUSER-FAIL ${e.message}")
            null
        }
    }

    private fun deleteTestUser() {
        try {
            val user = FirebaseAuth.getInstance().currentUser ?: return
            Tasks.await(user.delete(), 30, TimeUnit.SECONDS)
            log("TESTUSER-DELETED")
        } catch (e: Exception) {
            log("TESTUSER-DELETE-FAIL ${e.message}")
            FirebaseAuth.getInstance().signOut()
        }
    }

    // ------------------------------------------------ the four server tools

    private fun serverTool(slug: String, title: String, caseTitle: String, startButton: String) {
        openDrawer(title)
        waitText("ملف رقم")
        Thread.sleep(2500) // let the (doomed) sync settle, then scroll its banner away
        swipe()
        shot("$slug-1")
        if (!clickText("ملف رقم")) {
            swipe()
            clickText("ملف رقم")
        }
        waitText(startButton, 10_000)
        shot("$slug-2")
        clickText(startButton)
        Thread.sleep(1200)
        shot("$slug-3")
    }

    @Test
    fun forensic() = serverTool("forensic", "المحقّق الشرعيّ", "السقوط القاتل", "ابدأ التحقيق")

    @Test
    fun outbreak() = serverTool("outbreak", "محقّق الأوبئة", "أنفاس تختنق", "افتح الملف")

    @Test
    fun poison() = serverTool("poison", "كاشف السموم", "تسمم الأسبرين", "استقبل المريض")

    @Test
    fun radiology() {
        openDrawer("اعثر على الآفة")
        waitText("درس رقم", 30_000)
        Thread.sleep(2500)
        scrollTo("ملف رقم 08")
        shot("radiology-1")
        var opened = clickText("ملف رقم 08")
        if (!opened) opened = clickText("ملف رقم")
        waitText("افتح الصورة", 10_000)
        shot("radiology-2")
        clickText("افتح الصورة")
        Thread.sleep(1500)
        shot("radiology-3")
    }

    @Test
    fun audioCases() {
        openDrawer("حالات سريرية صوتية")
        waitText("Sudden Breathlessness", 30_000)
        Thread.sleep(2000)
        swipe()
        shot("audio-1")
        if (!clickText("Elevated Blood Pressure")) clickText("Sudden Breathlessness")
        Thread.sleep(3000)
        shot("audio-2")
        swipe()
        shot("audio-3")
    }

    // ------------------------------------------------ pack tools

    @Test
    fun ddx() {
        openDrawer("مدرّب التشخيص التفريقي")
        waitText("ألم صدري", 30_000)
        swipe()
        shot("ddx-1")
        clickText("ألم صدري حاد")
        Thread.sleep(1500)
        shot("ddx-2")
        clickText("فتح المرحلة التالية")
        Thread.sleep(1200)
        shot("ddx-3")
    }

    @Test
    fun dosing() {
        openDrawer("مدرب الجرعات")
        waitText("بدء جلسة كاملة", 30_000)
        shot("dosing-1")
        clickText("بدء جلسة كاملة")
        Thread.sleep(1200)
        shot("dosing-2")
        // answer the first option to reveal the sourced explanation
        if (!clickText("غلوكونات الكالسيوم 10%")) clickText("ملغ")
        Thread.sleep(1200)
        shot("dosing-3")
    }

    @Test
    fun heart() {
        openDrawer("القلب والإصغاء")
        waitText("مكتبة الأنماط", 30_000)
        shot("heart-1")
        clickText("مكتبة الأنماط")
        Thread.sleep(1500)
        shot("heart-2")
        // back to course home, then the auscultation trainer
        androidx.test.espresso.Espresso.pressBack()
        composeRule.waitForIdle(); Thread.sleep(800)
        swipe(); swipe()
        if (clickText("الإصغاء القلبي")) {
            Thread.sleep(2000)
            shot("heart-3")
        }
    }

    @Test
    fun studyGuide() {
        openDrawer("دليل الدراسة")
        waitText("استراتيجيات الدراسة", 30_000)
        shot("guide-1")
        clickText("استراتيجيات الدراسة الفعالة")
        Thread.sleep(1200)
        shot("guide-2")
    }

    // ------------------------------------------------ local tools

    @Test
    fun calculators() {
        openDrawer("الحاسبات الطبية")
        waitText("QTc", 15_000)
        shot("calc-1")
        clickText("المصحح QTc")
        Thread.sleep(1200)
        shot("calc-2")
        swipe()
        shot("calc-3")
    }

    @Test
    fun labs() {
        openDrawer("المختبرات وغازات الدم")
        Thread.sleep(2000)
        shot("labs-1")
        clickText("مختبر القيم المخبرية")
        Thread.sleep(1500)
        shot("labs-2")
    }

    @Test
    fun algorithms() {
        openDrawer("خوارزميات التدبير")
        waitText("القلبية", 15_000)
        shot("algo-1")
        clickText("القلبية")
        Thread.sleep(1200)
        shot("algo-2")
        clickText("ألم الصدر الحاد والمتلازمة الإكليلية")
        Thread.sleep(1500)
        shot("algo-3")
        swipe()
        shot("algo-4")
    }

    @Test
    fun firstLine() {
        openDrawer("الخطوط العلاجية الأولى")
        Thread.sleep(2000)
        shot("firstline-1")
        scrollTo("التهاب السحايا الجرثومي")
        shot("firstline-2")
    }

    @Test
    fun syndromes() {
        openDrawer("موسوعة المتلازمات")
        Thread.sleep(2000)
        shot("syndrome-1")
        swipe()
        shot("syndrome-2")
    }

    @Test
    fun planner() {
        val farDate = java.time.LocalDate.now().plusDays(150).toString()
        sy.medpro.watani.data.OfflineStudyVault.applyAdminExamDate(context, farDate)
        sy.medpro.watani.data.OfflineStudyVault.setExamDate(
            context,
            System.currentTimeMillis() + 150L * 24 * 3600 * 1000
        )
        openDrawer("مخطط جدول الدراسة")
        waitText("الأيام المتبقية", 15_000)
        Thread.sleep(600)
        shot("planner-1")
        swipe()
        shot("planner-2")
        swipe()
        shot("planner-3")
    }

    @Test
    fun focus() {
        openDrawer("مؤقت التركيز")
        waitText("جلسة تركيز", 15_000)
        shot("focus-1")
        scrollTo("بدء جلسة التركيز")
        clickText("بدء جلسة التركيز")
        Thread.sleep(3000)
        shot("focus-2")
        swipe()
        shot("focus-3")
    }

    // ------------------------------------------------ account tools

    @Test
    fun logbook() {
        val uid = signInAnonymous()
        if (uid != null) {
            // two sample personal entries (demo user data)
            val e1 = LogbookRepository.createEntry(context, uid, "القلبية")
            LogbookRepository.saveEntry(
                context, uid,
                e1.copy(
                    ward = "العناية القلبية",
                    chiefComplaint = "ألم صدري ضاغط منذ ساعة",
                    keyFindings = "تعرّق وغثيان، ضغط 150/90",
                    investigations = "تخطيط قلب: ارتفاع ST بالاتجاهات السفلية",
                    diagnosis = "احتشاء عضلة قلبية سفلي",
                    management = "أسبرين وهيبارين وإحالة فورية للقسطرة",
                    lessons = "الوقت عضلة: كل دقيقة تأخير تخسر نسيجاً قلبياً"
                )
            )
            val e2 = LogbookRepository.createEntry(context, uid, "الصدرية")
            LogbookRepository.saveEntry(
                context, uid,
                e2.copy(
                    ward = "قسم الإسعاف",
                    chiefComplaint = "ضيق نفس مفاجئ بعد رحلة طويلة",
                    keyFindings = "تسرّع قلب ونقص أكسجة، تورّم ساق واحدة",
                    investigations = "D-dimer مرتفع وتصوير مقطعي للأوعية الرئوية",
                    diagnosis = "صمّة رئوية",
                    management = "هيبارين وريدي ومراقبة لصيقة",
                    lessons = "ثلاثية ضيق النفس وتسرّع القلب وتورّم الساق تستدعي التفكير بالصمّة"
                )
            )
        }
        openDrawer("سجلّ حالاتي")
        Thread.sleep(6000)
        shot("logbook-1")
        clickText("ألم صدري ضاغط")
        Thread.sleep(1200)
        shot("logbook-2")
        swipe()
        shot("logbook-3")
        deleteTestUser()
    }

    @Test
    fun medSearch() {
        signInAnonymous()
        openDrawer("بحث طبي عالمي")
        waitText("ابحث بالإنجليزية", 15_000)
        shot("search-1")
        try {
            val field = composeRule.onAllNodes(hasSetTextAction()).onFirst()
            field.performTextInput("metformin")
            composeRule.waitForIdle()
            field.performImeAction()
            composeRule.waitForIdle()
        } catch (e: Exception) {
            log("SEARCH-TYPE-FAIL ${e.message}")
        }
        // results or an honest failure — wait for either to settle
        val deadline = System.currentTimeMillis() + 45_000
        while (System.currentTimeMillis() < deadline) {
            val t = texts().joinToString(" ")
            if (t.contains("metformin", ignoreCase = true) &&
                !t.contains("جارٍ البحث")
            ) break
            Thread.sleep(1000)
        }
        Thread.sleep(1500)
        androidx.test.espresso.Espresso.closeSoftKeyboard()
        Thread.sleep(800)
        shot("search-2")
        swipe()
        shot("search-3")
        deleteTestUser()
    }

    // ------------------------------------------------ library: ادرس + BnB

    @Test
    fun studyWithMedpro() {
        openTab(AppTab.LIBRARY)
        waitText("ادرس مع ميد برو", 40_000)
        Thread.sleep(1500)
        clickText("ادرس مع ميد برو")
        Thread.sleep(2500)
        shot("study-1")
        // into cardiology units
        if (!clickText("القلبية")) { swipe(); clickText("القلبية") }
        Thread.sleep(2000)
        shot("study-2")
        swipe()
        shot("study-3")
        clickText("فيزيولوجيا القلب والدورة الدموية")
        Thread.sleep(2000)
        shot("study-4")
        // open a unit card (clickable nodes after the header)
        log("STUDY-UNITS ${texts().take(16)}")
        try {
            val clickables = composeRule.onAllNodes(hasClickAction())
            val count = clickables.fetchSemanticsNodes().size
            log("STUDY-CLICKABLES $count")
            if (count > 2) clickables[2].performClick()
            composeRule.waitForIdle()
        } catch (e: Exception) {
            log("STUDY-UNIT-FAIL ${e.message}")
        }
        Thread.sleep(2000)
        shot("study-5")
        swipe(); swipe()
        shot("study-6")
        swipe(); swipe()
        shot("study-7")
    }

    @Test
    fun bnbVideos() {
        openTab(AppTab.LIBRARY)
        Thread.sleep(4000)
        shot("bnb-1")
        if (clickText("الفيديوهات")) {
            Thread.sleep(2500)
            shot("bnb-2")
            swipe()
            shot("bnb-3")
        }
    }

    private companion object {
        val PACKS = listOf(
            "ddx.json", "dosing_drills.json", "ecg.json",
            "auscultation.json", "guide.json", "concepts.json"
        )
    }
}
