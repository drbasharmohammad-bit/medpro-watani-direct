package sy.medpro.watani.integration

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import sy.medpro.watani.data.FirstAidBookletDto
import sy.medpro.watani.data.FirstAidSystemDto
import sy.medpro.watani.data.FreeNationalStore
import sy.medpro.watani.data.FreeNationalWindow
import sy.medpro.watani.data.MaintenanceStore
import sy.medpro.watani.data.PaymentModeStore
import sy.medpro.watani.data.RestrictedInventory
import sy.medpro.watani.data.WataniApi
import sy.medpro.watani.data.WataniRepository
import sy.medpro.watani.data.WorkerActivationApi
import sy.medpro.watani.ui.firstaid.BookletRow
import sy.medpro.watani.ui.firstaid.FirstAidBookletOpener
import sy.medpro.watani.ui.firstaid.bookletDisplayTitle
import sy.medpro.watani.ui.library.PdfViewerArgs
import sy.medpro.watani.ui.library.PdfViewerScreen
import sy.medpro.watani.ui.theme.WataniTheme
import java.io.File
import java.security.MessageDigest

/**
 * Layer 3 — build 1.2.47 end-to-end contracts, driven against the
 * REAL repository, inventory, opener and reader with the on-disk
 * state seeded exactly as a working install holds it (the
 * IntegrationTestSupport pattern; the gateway is never contacted —
 * offline, every production gate must fail closed or resolve
 * locally, which is precisely what is asserted):
 *
 *  1. The free-subjects policy (the doctor's order): the quiz-gate
 *     rule the view model consults opens the three free subjects
 *     and keeps everything else — UWorld and the library included —
 *     activation-locked.
 *  2. The fetch switch fails closed with no credential at all:
 *     no activation token and no signed-in user means NO request
 *     for any restricted path (free subjects included — they are
 *     for registered students), while genuinely free content keeps
 *     its direct Pages request.
 *  3. The revocation wipe (M4) no longer confiscates free content:
 *     a free subject's downloaded file, registry entry and
 *     explanation shards survive a wipe that still removes every
 *     locked download (the doctor's «no confiscation» clause).
 *  4. A First Aid booklet opens under its Arabic display title —
 *     never its raw file name — in the catalog row and through the
 *     real opener (the doctor's screenshot defect).
 *  5. A book file that cannot be opened lands on the reader's
 *     explicit error state — never a silent black screen.
 *  6. Build 1.2.79 — the payment mode: while the stored mode is
 *     'free', every restricted path opens at the gate; the fetch
 *     still fails closed with no credential at all (signed out
 *     means no request), and flipping back to 'paid' re-locks
 *     everything.
 *  7. Build 1.2.79 — the free-national window: only the national
 *     bank (questions/, questions_en/, national explanation
 *     shards + the layer index) opens, university banks / UWorld
 *     / books / library stay locked, and an ended window closes
 *     again by itself.
 *  8. Build 1.2.79 — the stores learn only valid config values:
 *     a bogus paymentMode or a missing field leaves the stored
 *     value untouched; maintenance learns true/false exactly.
 *
 * The Library tab carve-out's signed-in positive path (a
 * signed-in student entering the Library during the window)
 * cannot run under Robolectric — there is no Firebase user in
 * the harness — so it is an owner device check on the 1.2.79
 * test build, not a test here.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w800dp-h1600dp")
class FreeBankGateIntegrationTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() {
        IntegrationTestSupport.ensureFirebaseApp(context)
        IntegrationTestSupport.clearLocalState(context)
        PaymentModeStore.clear(context)
        FreeNationalStore.clear(context)
        MaintenanceStore.clear(context)
        context.getSharedPreferences("watani_downloaded_sections", Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    @Test
    fun quizGateRuleOpensFreeSubjectsAndKeepsTheRestLocked() {
        // The exact function MainViewModel's quiz gates consult.
        assertFalse(WorkerActivationApi.requiresActivation(context, "questions/القلبية.json"))
        assertFalse(WorkerActivationApi.requiresActivation(context, "questions/التوليد.json"))
        // 1.2.89: dawrat questions are activation-only in full —
        // the free subjects inside the university banks included.
        assertTrue(WorkerActivationApi.requiresActivation(context, "dawrat_jami3at/damascus/كلية.json"))
        assertTrue(WorkerActivationApi.requiresActivation(context, "dawrat_jami3at/damascus_years/قلبية.json"))
        assertTrue(WorkerActivationApi.requiresActivation(context, "dawrat_jami3at/aleppo/باطنة قلبية.json"))
        assertTrue(WorkerActivationApi.requiresActivation(context, "questions/الجراحة العامة.json"))
        assertTrue(WorkerActivationApi.requiresActivation(context, "questions/الغدية والسكري.json"))
        assertTrue(WorkerActivationApi.requiresActivation(context, "uworld/2025.json"))
        assertTrue(WorkerActivationApi.requiresActivation(context, "library.json"))
        assertTrue(WorkerActivationApi.requiresActivation(context, "dawrat_sessions/شباط 2019.json"))
    }

    @Test
    fun freePaymentModeOpensEveryRestrictedPathAtTheGate() {
        PaymentModeStore.updateFromConfig(context, JSONObject().put("paymentMode", "free"))
        assertTrue(PaymentModeStore.isFree(context))
        for (path in listOf(
            "questions/الجراحة العامة.json",
            "questions_en/الغدية والسكري.json",
            "explanations/الغدية والسكري.json",
            "uworld/2025.json",
            "library.json",
            "books/كتاب القلب.pdf"
        )) {
            assertFalse("free mode opens: $path", WorkerActivationApi.requiresActivation(context, path))
        }
        // 1.2.89: free payment mode never opens dawrat questions.
        for (path in listOf(
            "dawrat/القلبية.json",
            "dawrat_jami3at/damascus/قلبية.json",
            "dawrat_jami3at/damascus_years/الجراحة العامة.json",
            "dawrat_sessions/شباط 2019.json",
            "dawrat_sessions.json"
        )) {
            assertTrue("free mode keeps dawrat locked: $path", WorkerActivationApi.requiresActivation(context, path))
        }
        // The fetch still fails closed with no credential at all:
        // signed out means no request, even in free mode.
        assertNull(WorkerActivationApi.contentRequest(context, "questions/الجراحة العامة.json"))
        // Flipping back to 'paid' re-locks everything.
        PaymentModeStore.updateFromConfig(context, JSONObject().put("paymentMode", "paid"))
        assertFalse(PaymentModeStore.isFree(context))
        assertTrue(WorkerActivationApi.requiresActivation(context, "questions/الجراحة العامة.json"))
        assertTrue(WorkerActivationApi.requiresActivation(context, "uworld/2025.json"))
    }

    @Test
    fun freeNationalWindowOpensOnlyTheNationalBank() {
        FreeNationalStore.updateFromConfig(
            context,
            JSONObject().put("freeNationalUntil", System.currentTimeMillis() + ONE_HOUR_MS)
        )
        assertTrue(FreeNationalStore.isActive(context))
        for (path in listOf(
            "questions/الجراحة العامة.json",
            "questions_en/الغدية والسكري.json",
            "explanations/الجراحة العامة.json",
            "explanations/index.json"
        )) {
            assertFalse("window opens: $path", WorkerActivationApi.requiresActivation(context, path))
        }
        for (path in listOf(
            "dawrat_jami3at/damascus/الجراحة العامة.json",
            // NOTE: a damascus_years twin of a free subject (e.g. القلبية)
            // is already open by the 1.2.47 free-subjects rule (pinned by
            // quizGateRuleOpensFreeSubjectsAndKeepsTheRestLocked), so the
            // window-isolation check below uses a NON-free subject.
            "dawrat_jami3at/damascus_years/الجراحة العامة.json",
            "uworld/2025.json",
            "library.json",
            "books/كتاب القلب.pdf",
            "dawrat_sessions/شباط 2019.json"
        )) {
            assertTrue("window keeps locked: $path", WorkerActivationApi.requiresActivation(context, path))
        }
        // The fetch still fails closed with no credential at all.
        assertNull(WorkerActivationApi.contentRequest(context, "questions/الجراحة العامة.json"))
        // An ended window closes again by itself — no release.
        FreeNationalStore.updateFromConfig(
            context,
            JSONObject().put("freeNationalUntil", System.currentTimeMillis() - EXPIRED_BY_MS)
        )
        assertFalse(FreeNationalStore.isActive(context))
        assertTrue(WorkerActivationApi.requiresActivation(context, "questions/الجراحة العامة.json"))
        assertFalse(
            "the free-bank subject stays free after the window",
            WorkerActivationApi.requiresActivation(context, "questions/القلبية.json")
        )
    }

    @Test
    fun storesLearnOnlyValidConfigValues() {
        // A bogus paymentMode is refused; the stored value stays paid.
        PaymentModeStore.updateFromConfig(context, JSONObject().put("paymentMode", "bogus"))
        assertFalse(PaymentModeStore.isFree(context))
        assertEquals("paid", PaymentModeStore.current(context))
        // A config without the field leaves the stored value untouched.
        PaymentModeStore.updateFromConfig(context, JSONObject().put("paymentMode", "free"))
        PaymentModeStore.updateFromConfig(context, JSONObject())
        assertTrue(PaymentModeStore.isFree(context))
        PaymentModeStore.clear(context)
        // Maintenance learns true/false exactly; a missing field
        // leaves the stored value untouched.
        MaintenanceStore.updateFromConfig(context, JSONObject().put("maintenance", true))
        assertTrue(MaintenanceStore.isActive(context))
        MaintenanceStore.updateFromConfig(context, JSONObject())
        assertTrue(MaintenanceStore.isActive(context))
        MaintenanceStore.updateFromConfig(context, JSONObject().put("maintenance", false))
        assertFalse(MaintenanceStore.isActive(context))
        // The national window learns only non-negative values.
        FreeNationalStore.updateFromConfig(context, JSONObject().put("freeNationalUntil", -5L))
        assertEquals(0L, FreeNationalStore.currentUntilMs(context))
        FreeNationalStore.updateFromConfig(context, JSONObject())
        assertEquals(0L, FreeNationalStore.currentUntilMs(context))
        assertFalse(FreeNationalStore.isActive(context))
        // The pure window predicate agrees with the store.
        assertTrue(FreeNationalWindow.isActive(System.currentTimeMillis() + ONE_MINUTE_MS))
        assertFalse(FreeNationalWindow.isActive(0L))
    }

    @Test
    fun contentRequestFailsClosedWithNoCredential() {
        // Signed out + never activated (the support harness's state):
        // every restricted path — free subjects included — yields no
        // request at all rather than a direct public fetch.
        assertNull(WorkerActivationApi.contentRequest(context, "questions/القلبية.json"))
        assertNull(WorkerActivationApi.contentRequest(context, "questions/الغدية والسكري.json"))
        assertNull(WorkerActivationApi.contentRequest(context, "uworld/2025.json"))
        assertNull(WorkerActivationApi.contentRequest(context, "library.json"))
        assertNull(WorkerActivationApi.contentRequest(context, "explanations/القلبية.json"))
        // Genuinely free content keeps its direct Pages request.
        // (cases.json was the example here until 1.2.83 §1 made
        // the section indexes restricted, like on the gateway.)
        val free = WorkerActivationApi.contentRequest(context, "manifest.json")
        assertNotNull(free)
        assertTrue(free!!.url.toString().startsWith(WataniApi.BASE_URL))
    }

    private fun shardHash(shardName: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(shardName.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
            .take(16)

    @Test
    fun revocationWipeKeepsFreeDownloadsAndDropsLockedOnes() {
        val freeSection = "questions/القلبية.json"
        val freeYears = "dawrat_jami3at/damascus_years/التوليد.json"
        val lockedSection = "questions/الغدية والسكري.json"
        val lockedUworld = "uworld/2025.json"
        for (path in listOf(freeSection, freeYears, lockedSection, lockedUworld, "library.json")) {
            IntegrationTestSupport.seedSection(context, path, "{}")
        }
        val registry = context.getSharedPreferences("watani_downloaded_sections", Context.MODE_PRIVATE)
        for (path in listOf(freeSection, freeYears, lockedSection, lockedUworld)) {
            registry.edit().putString(path, "test|hash|1|1000").commit()
        }
        val layersDir = File(context.filesDir, "explanation_layers").apply { mkdirs() }
        val freeShard = File(layersDir, "${shardHash("القلبية.json")}.json").apply { writeText("{}") }
        val freeShardFp = File(layersDir, "${shardHash("القلبية.json")}.fp").apply { writeText("fp") }
        val layerIndex = File(layersDir, "index.json").apply { writeText("{}") }
        val lockedShard = File(layersDir, "${shardHash("الغدية والسكري.json")}.json").apply { writeText("{}") }

        RestrictedInventory.wipeRestrictedDownloads(context)

        fun sectionFile(path: String) =
            File(File(context.filesDir, "sections_cache"), path.replace('/', '_') + ".json")
        assertTrue("free section survives", sectionFile(freeSection).exists())
        // 1.2.89: a downloaded dawrat file is restricted content
        // now — the revocation wipe drops it and its registry entry.
        assertFalse("dawrat years twin wiped", sectionFile(freeYears).exists())
        assertFalse("locked section wiped", sectionFile(lockedSection).exists())
        assertFalse("uworld wiped", sectionFile(lockedUworld).exists())
        assertFalse("library wiped", sectionFile("library.json").exists())
        assertTrue("free registry entry survives", registry.contains(freeSection))
        assertFalse("dawrat years registry entry wiped", registry.contains(freeYears))
        assertFalse("locked registry entry wiped", registry.contains(lockedSection))
        assertFalse("uworld registry entry wiped", registry.contains(lockedUworld))
        assertTrue("free explanation shard survives", freeShard.exists())
        assertTrue("free shard fingerprint survives", freeShardFp.exists())
        assertTrue("layer index survives", layerIndex.exists())
        assertFalse("locked explanation shard wiped", lockedShard.exists())
    }

    private val biochemSystem = FirstAidSystemDto(
        code = "BIOC", sectionAr = "الكيمياء الحيوية", sectionEn = "Biochemistry",
        units = emptyList()
    )
    private val biochemBooklet = FirstAidBookletDto(
        file = "booklets1/FirstAid-Biochemistry-Booklet-Mobile.pdf", size = null
    )

    @Test
    fun bookletOpenerHandsTheReaderTheArabicDisplayTitle() {
        val repo = WataniRepository(context)
        val local = repo.getFirstAidBookletFile("firstaid/${biochemBooklet.file}")
        local.writeText("%PDF- fake but present", Charsets.UTF_8)

        var openedFile: File? = null
        var openedTitle: String? = null
        val opener = FirstAidBookletOpener(repo) { file, title ->
            openedFile = file
            openedTitle = title
        }
        opener.systems = listOf(biochemSystem)
        runBlocking { opener.open(biochemBooklet) }

        assertEquals(local, openedFile)
        assertEquals("كتيّب الكيمياء الحيوية", openedTitle)
    }

    @Test
    fun bookletRowShowsTheDisplayTitleNotTheFileName() {
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                BookletRow(
                    step = 1,
                    booklet = biochemBooklet,
                    title = bookletDisplayTitle(biochemBooklet, listOf(biochemSystem))
                ) {}
            }
        }
        composeRule.onNodeWithText("كتيّب الكيمياء الحيوية").assertExists()
        composeRule.onAllNodesWithText("FirstAid-Biochemistry", substring = true)
            .assertCountEquals(0)
    }

    @Test
    fun readerLandsOnAnExplicitErrorStateForAnUnreadableBook() {
        val corrupt = File(context.cacheDir, "freebank-corrupt-book.pdf")
        corrupt.writeText("this is not a pdf at all", Charsets.UTF_8)
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                PdfViewerScreen(
                    PdfViewerArgs(
                    pdfFile = corrupt,
                    title = "كتيّب اختبار",
                    onBack = {}
                    )
                )
            }
        }
        // The open (or the first page render, depending on the
        // renderer's behaviour under test) must resolve to one of
        // the reader's explicit error states — never a silent
        // black screen and never an endless spinner.
        composeRule.waitUntil(timeoutMillis = WAIT_MS) {
            val openError = try {
                composeRule.onNodeWithText("تعذر فتح الملف", substring = true).assertExists()
                true
            } catch (_: AssertionError) {
                false
            }
            val pageError = try {
                composeRule.onNodeWithText("تعذّرت قراءة هذه الصفحة", substring = true).assertExists()
                true
            } catch (_: AssertionError) {
                false
            }
            openError || pageError
        }
    }

    private companion object {
        const val WAIT_MS = 10_000L
        /** Window durations for the 1.2.79 gate-matrix tests. */
        const val ONE_HOUR_MS = 3_600_000L
        const val ONE_MINUTE_MS = 60_000L
        const val EXPIRED_BY_MS = 1_000L
    }
}
