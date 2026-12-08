package sy.medpro.watani.coverage

import android.app.UiAutomation
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import sy.medpro.watani.data.ClinicalCaseDto
import sy.medpro.watani.data.ConceptUnitDto
import sy.medpro.watani.data.DavidsonStore
import sy.medpro.watani.ui.anki.UserCardsHome
import sy.medpro.watani.ui.cases.CasesScreen
import sy.medpro.watani.ui.concepts.ConceptsSubjectsScreen
import sy.medpro.watani.ui.davidson.DavChapterModel
import sy.medpro.watani.ui.davidson.DavStrings
import sy.medpro.watani.ui.davidson.DavidsonChapterScreen
import sy.medpro.watani.ui.davidson.DavidsonTrackScreen
import sy.medpro.watani.ui.drawer.GenderPromptCard
import sy.medpro.watani.ui.drawer.ProfileAccountDetailsCard
import sy.medpro.watani.ui.drawer.ProfileEditCallbacks
import sy.medpro.watani.ui.drawer.ProfileHeroSection
import sy.medpro.watani.ui.drawer.ProfileLeaderboardCard
import sy.medpro.watani.ui.firstaid.FirstAidSectionScreen
import sy.medpro.watani.ui.leaderboard.GENDER_FEMALE
import sy.medpro.watani.ui.library.LibraryScreen
import sy.medpro.watani.ui.theme.ThemeMode
import sy.medpro.watani.ui.theme.WataniTheme
import sy.medpro.watani.ui.theme.girlBackgroundBrush
import sy.medpro.watani.ui.tools.ToolsScreen
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

/**
 * Build 1.2.68 theme-coverage proof (owner order 1 Dec 2026: «ليش الوضع الليلي
 * مو على كل التطبيق — وافحص كمان وضع البنات»). The 1.2.67 dark proof covered
 * Home/Bank/Quiz only; the Davidson course screen shipped with fixed light
 * surfaces in dark mode. This suite renders EVERY audited section in DARK and
 * in GIRL and screenshots each one so a human/agent inspects them one by one
 * before delivery. Sections: Davidson track + chapter (the reported defect),
 * Tools, Cases, Concepts subjects, FSRS cards home, First Aid section,
 * Library. Davidson data is seeded into the store cache with matching SHA-256
 * manifest fingerprints so the screens render real content with no network.
 */
@OptIn(ExperimentalTestApi::class)
class ThemeCoverageProofTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    /**
     * The production root the screens float over: MainActivity's
     * Scaffold paints the Girl gradient brush in Girl mode (and the
     * scheme background otherwise) — screens whose own root fill is
     * transparent (screenBackdrop / libScreenBackground /
     * faScreenBackground) are composed over exactly that here, or
     * the shots would show the bare activity window instead.
     */
    @Composable
    private fun ProofRoot(mode: ThemeMode, content: @Composable () -> Unit) {
        val backdrop = if (mode == ThemeMode.GIRL) {
            Modifier.background(girlBackgroundBrush())
        } else {
            Modifier.background(MaterialTheme.colorScheme.background)
        }
        Box(modifier = Modifier.fillMaxSize().then(backdrop)) { content() }
    }

    private fun shoot(name: String) {
        composeRule.waitForIdle()
        Thread.sleep(SETTLE_MS)
        dismissSystemDialogs()
        val automation: UiAutomation = InstrumentationRegistry.getInstrumentation().uiAutomation
        val bitmap = automation.takeScreenshot() ?: error("takeScreenshot returned null")
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dir = context.getExternalFilesDir(null) ?: context.filesDir
        FileOutputStream(File(dir, "$name.png")).use { out -> bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out) }
        bitmap.recycle()
    }

    private fun dismissSystemDialogs() {
        val automation: UiAutomation = InstrumentationRegistry.getInstrumentation().uiAutomation
        repeat(3) {
            val root = automation.rootInActiveWindow ?: return
            val node = root.findAccessibilityNodeInfosByText("Wait").firstOrNull()
                ?: root.findAccessibilityNodeInfosByText("Close app").firstOrNull()
            if (node == null) return
            if (node.text?.toString() == "Wait") {
                node.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)
                Thread.sleep(600)
            } else {
                return
            }
        }
    }

    private fun sha256(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    /** Seeds a minimal real Davidson AR index + two units into the store cache. */
    private fun seedDavidson() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = DavidsonStore(context)
        val root = store.rootDir()
        val index = """
            {"lang":"ar","title":"كورس دافيدسون","sections":[{"id":"s1","title":"مبادئ الطب","chapters":[{"track":"ar","chapter":1,"chapterTitle":"الممارسة الطبية الجيدة","bookPages":"1-16","units":[{"id":"ch1-u01","chapter":1,"chapterTitle":"الممارسة الطبية الجيدة","title":"الممارسة الطبية الجيدة","bookPages":"1-16","blocks":3,"exit_test_questions":2,"cards":2,"terms":3},{"id":"ch1-u02","chapter":1,"chapterTitle":"الممارسة الطبية الجيدة","title":"المعالجات وحُسن الوصف الدوائي","bookPages":"17-40","blocks":3,"exit_test_questions":2,"cards":1,"terms":2}]}]}]}
        """.trimIndent()
        val unit1 = """
            {"id":"ch1-u01","lang":"ar","chapter":1,"chapterTitle":"الممارسة الطبية الجيدة","bookPages":"1-16","blocks":[{"type":"heading","title":"الممارسة الطبية الجيدة"},{"type":"paragraph","text":"الطب الجيد يبدأ من الاستماع للمريض وأخذ قصة مرضية كاملة قبل أي فحص أو استقصاء."},{"type":"box","boxKind":"key","title":"نقطة مفتاحية","text":"التواصل الجيد مع المريض نصف العلاج."}],"exit_test":[],"cards":[],"terms":[],"checks":[]}
        """.trimIndent()
        val unit2 = """
            {"id":"ch1-u02","lang":"ar","chapter":1,"chapterTitle":"الممارسة الطبية الجيدة","bookPages":"17-40","blocks":[{"type":"heading","title":"المعالجات وحُسن الوصف الدوائي"},{"type":"paragraph","text":"الوصف الدوائي الرشيد يوازن بين الفعالية والسلامة والتكلفة."}],"exit_test":[],"cards":[],"terms":[],"checks":[]}
        """.trimIndent()
        val layer = """{"chapter":1,"title":"مشاكل سريرية","items":[]}"""
        val files = linkedMapOf(
            "index_ar.json" to index,
            "ar/units/ch1-u01.json" to unit1,
            "ar/units/ch1-u02.json" to unit2,
            "ar/problems.json" to layer,
            "ar/emergency.json" to layer,
            "ar/skills.json" to layer
        )
        files.forEach { (path, text) ->
            val file = File(root, path)
            file.parentFile?.mkdirs()
            file.writeText(text)
        }
        val manifest = files.entries.joinToString(",", "{", "}") { (path, text) -> "\"$path\":\"${sha256(text)}\"" }
        File(root, "manifest_ar.json").writeText(manifest)
    }

    private fun fakeCases(): List<ClinicalCaseDto> = listOf(
        ClinicalCaseDto(
            id = "cov-1", title = "ألم صدري حاد عند رجل خمسيني", specialty = "القلبية",
            source = null, sourceNote = null, difficulty = "متوسط",
            presentation = "رجل عمره 54 سنة يشكو ألمًا صدريًا ضاغطًا منذ ساعة.",
            history = null, examinations = null, tests = null,
            diagnosisOptions = listOf("احتشاء عضلة قلبية", "ذبحة صدرية", "التهاب تامور"),
            correctDiagnosis = "احتشاء عضلة قلبية",
            explanation = "الألم الضاغط الممتد مع التعرق يرجح الاحتشاء.",
            learningPoints = listOf("التخطيط أول خطوة"), xpReward = 10,
            schemaV2 = null, openingVignette = null, historyBank = null,
            criticalFacts = null, legacyPresentation = null
        ),
        ClinicalCaseDto(
            id = "cov-2", title = "حمى وسعال عند طفلة", specialty = "الأطفال",
            source = null, sourceNote = null, difficulty = "سهل",
            presentation = "طفلة عمرها 6 سنوات بحمى وسعال منذ 3 أيام.",
            history = null, examinations = null, tests = null,
            diagnosisOptions = listOf("ذات رئة", "ربو", "زكام"),
            correctDiagnosis = "ذات رئة",
            explanation = "الحمى مع الخراخر الموضعة ترجح ذات الرئة.",
            learningPoints = null, xpReward = 5,
            schemaV2 = null, openingVignette = null, historyBank = null,
            criticalFacts = null, legacyPresentation = null
        )
    )

    private fun fakeUnits(): List<ConceptUnitDto> = listOf(
        ConceptUnitDto(
            id = "cov-u1", subject = "القلبية", topic = "احتشاء العضلة القلبية",
            weight = 5, watani = 12, damascus = 8,
            explanation = null, traps = null, selfTest = null,
            diffTable = null, crossLinks = null, mnemonic = null
        ),
        ConceptUnitDto(
            id = "cov-u2", subject = "القلبية", topic = "قصور القلب",
            weight = 4, watani = 9, damascus = 6,
            explanation = null, traps = null, selfTest = null,
            diffTable = null, crossLinks = null, mnemonic = null
        ),
        ConceptUnitDto(
            id = "cov-u3", subject = "التوليد", topic = "ما قبل الإرجاج",
            weight = 5, watani = 7, damascus = 5,
            explanation = null, traps = null, selfTest = null,
            diffTable = null, crossLinks = null, mnemonic = null
        )
    )

    // ---------------- Davidson (the reported defect) ----------------

    @Test
    fun davidsonTrack_dark() = davidsonTrack(ThemeMode.DARK, "dark_dav_track")

    @Test
    fun davidsonTrack_girl() = davidsonTrack(ThemeMode.GIRL, "girl_dav_track")

    private fun davidsonTrack(mode: ThemeMode, shotName: String) {
        seedDavidson()
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = DavidsonStore(context)
        composeRule.setContent {
            WataniTheme(mode = mode) {
                ProofRoot(mode) { DavidsonTrackScreen(store = store, lang = "ar", onBack = {}, onNavigate = {}, onOpenPdf = { _, _ -> }) }
            }
        }
        composeRule.waitUntilAtLeastOneExists(hasText("الممارسة الطبية الجيدة", substring = true), 15_000)
        shoot(shotName)
    }

    @Test
    fun davidsonChapter_dark() = davidsonChapter(ThemeMode.DARK, "dark_dav_chapter")

    @Test
    fun davidsonChapter_girl() = davidsonChapter(ThemeMode.GIRL, "girl_dav_chapter")

    private fun davidsonChapter(mode: ThemeMode, shotName: String) {
        seedDavidson()
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = DavidsonStore(context)
        val model = DavChapterModel(store, "ar", DavStrings("ar"), {}, { _, _ -> })
        composeRule.setContent {
            WataniTheme(mode = mode) {
                ProofRoot(mode) { DavidsonChapterScreen(model = model, chapter = 1, onBack = {}) }
            }
        }
        // The header carries the chapter title once loading completes;
        // the unit rows sit below the hero in a LazyColumn, so scroll
        // the list until the second unit's row is composed, then shoot.
        composeRule.waitUntilAtLeastOneExists(hasText("الممارسة الطبية الجيدة", substring = true), 15_000)
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("المعالجات", substring = true))
        composeRule.waitUntilAtLeastOneExists(hasText("المعالجات", substring = true), 10_000)
        shoot(shotName)
    }

    // ---------------- Tools ----------------

    @Test
    fun tools_dark() = tools(ThemeMode.DARK, "dark_tools")

    @Test
    fun tools_girl() = tools(ThemeMode.GIRL, "girl_tools")

    private fun tools(mode: ThemeMode, shotName: String) {
        composeRule.setContent {
            WataniTheme(mode = mode) {
                ProofRoot(mode) { ToolsScreen(onToolClick = {}) }
            }
        }
        shoot(shotName)
    }

    // ---------------- Cases ----------------

    @Test
    fun cases_dark() = cases(ThemeMode.DARK, "dark_cases")

    @Test
    fun cases_girl() = cases(ThemeMode.GIRL, "girl_cases")

    private fun cases(mode: ThemeMode, shotName: String) {
        composeRule.setContent {
            WataniTheme(mode = mode) {
                ProofRoot(mode) { CasesScreen(cases = fakeCases(), onCaseClick = {}) }
            }
        }
        composeRule.waitUntilAtLeastOneExists(hasText("ألم صدري حاد", substring = true), 10_000)
        shoot(shotName)
    }

    // ---------------- Concepts ----------------

    @Test
    fun concepts_dark() = concepts(ThemeMode.DARK, "dark_concepts")

    @Test
    fun concepts_girl() = concepts(ThemeMode.GIRL, "girl_concepts")

    private fun concepts(mode: ThemeMode, shotName: String) {
        composeRule.setContent {
            WataniTheme(mode = mode) {
                ProofRoot(mode) { ConceptsSubjectsScreen(units = fakeUnits(), onSubjectClick = {}, onBack = {}) }
            }
        }
        composeRule.waitUntilAtLeastOneExists(hasText("القلبية", substring = true), 10_000)
        shoot(shotName)
    }

    // ---------------- FSRS cards home ----------------

    @Test
    fun userCards_dark() = userCards(ThemeMode.DARK, "dark_cards")

    @Test
    fun userCards_girl() = userCards(ThemeMode.GIRL, "girl_cards")

    private fun userCards(mode: ThemeMode, shotName: String) {
        composeRule.setContent {
            WataniTheme(mode = mode) {
                ProofRoot(mode) { UserCardsHome() }
            }
        }
        shoot(shotName)
    }

    // ---------------- First Aid ----------------

    @Test
    fun firstAid_dark() = firstAid(ThemeMode.DARK, "dark_firstaid")

    @Test
    fun firstAid_girl() = firstAid(ThemeMode.GIRL, "girl_firstaid")

    private fun firstAid(mode: ThemeMode, shotName: String) {
        composeRule.setContent {
            WataniTheme(mode = mode) {
                ProofRoot(mode) { FirstAidSectionScreen() }
            }
        }
        // Repository-driven: give the section time to settle into its shell,
        // loading or loaded state — both are themed surfaces under audit.
        Thread.sleep(FA_SETTLE_MS)
        shoot(shotName)
    }

    // ---------------- Library ----------------

    @Test
    fun library_dark() = library(ThemeMode.DARK, "dark_library")

    @Test
    fun library_girl() = library(ThemeMode.GIRL, "girl_library")

    private fun library(mode: ThemeMode, shotName: String) {
        composeRule.setContent {
            WataniTheme(mode = mode) {
                ProofRoot(mode) { LibraryScreen() }
            }
        }
        Thread.sleep(FA_SETTLE_MS)
        shoot(shotName)
    }

    // ---------------- Profile redesign (1.2.78) ----------------
    // The redesigned signed-in profile (reminder card + hero +
    // stats + accuracy, «حسابي» card, fields + gender pills +
    // save) rendered under the real WataniTheme in LIGHT, DARK and
    // GIRL with sample data (invented names/numbers, never real
    // student data). Two shots per mode: the top (reminder card +
    // hero + stats) and the fields (scrolled to the save button:
    // fields + gender pills + save).

    @Test
    fun profile_light_top() = profile(ThemeMode.LIGHT, "light_profile_top", top = true)

    @Test
    fun profile_light_fields() = profile(ThemeMode.LIGHT, "light_profile_fields", top = false)

    @Test
    fun profile_dark_top() = profile(ThemeMode.DARK, "dark_profile_top", top = true)

    @Test
    fun profile_dark_fields() = profile(ThemeMode.DARK, "dark_profile_fields", top = false)

    @Test
    fun profile_girl_top() = profile(ThemeMode.GIRL, "girl_profile_top", top = true)

    @Test
    fun profile_girl_fields() = profile(ThemeMode.GIRL, "girl_profile_fields", top = false)

    private fun profile(mode: ThemeMode, shotName: String, top: Boolean) {
        composeRule.setContent {
            WataniTheme(mode = mode) {
                ProofRoot(mode) { ProfileProofContent() }
            }
        }
        composeRule.waitUntilAtLeastOneExists(hasText("د. ليلى حسن", substring = true), 10_000)
        if (!top) {
            composeRule.onNode(hasScrollAction())
                .performScrollToNode(hasText("حفظ الاسم والجامعة والجنس"))
            composeRule.waitUntilAtLeastOneExists(hasText("حفظ الاسم والجامعة والجنس"), 10_000)
        }
        shoot(shotName)
    }

    @Composable
    private fun ProfileProofContent() {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            GenderPromptCard(
                selectedGender = "",
                isSavingProfile = false,
                profileSaveMessage = null,
                onGenderChange = {},
                onSave = {},
                onDismiss = {}
            )
            Spacer(modifier = Modifier.height(16.dp))
            ProfileHeroSection(
                userName = "د. ليلى حسن",
                email = "laila.h@example.com",
                university = "جامعة دمشق",
                totalAnswered = 620,
                totalCorrect = 498
            )
            Spacer(modifier = Modifier.height(16.dp))
            ProfileAccountDetailsCard(totalAnswered = 620, totalCorrect = 498)
            Spacer(modifier = Modifier.height(16.dp))
            ProfileLeaderboardCard(
                displayName = "د. ليلى حسن",
                university = "جامعة دمشق",
                gender = GENDER_FEMALE,
                isSavingProfile = false,
                profileSaveMessage = null,
                callbacks = ProfileEditCallbacks(
                    onDisplayNameChange = {},
                    onUniversityChange = {},
                    onGenderChange = {},
                    onSave = {}
                )
            )
            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    private companion object {
        const val SETTLE_MS = 700L
        const val FA_SETTLE_MS = 3_500L
    }
}
