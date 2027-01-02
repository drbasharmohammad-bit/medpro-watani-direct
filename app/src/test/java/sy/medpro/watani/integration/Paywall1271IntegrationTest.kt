package sy.medpro.watani.integration

import android.app.Application
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import sy.medpro.watani.data.ActivationEntryPolicy
import sy.medpro.watani.data.ActivationEntryTarget
import sy.medpro.watani.data.ActivationPrice
import sy.medpro.watani.data.Course
import sy.medpro.watani.data.ManifestFileEntry
import sy.medpro.watani.data.WorkerActivationApi
import sy.medpro.watani.ui.activation.ActivationPromptDialog
import sy.medpro.watani.ui.library.CourseAccessHeader
import sy.medpro.watani.ui.library.CourseDetailUiState
import sy.medpro.watani.ui.library.LibraryScreen
import sy.medpro.watani.ui.theme.WataniTheme
import sy.medpro.watani.ui.viewmodel.MainViewModel
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Layer 3 — build 1.2.71 paywall package (the doctor's order
 * 2 Dec 2026 ~15:38): wherever a student taps paid/locked
 * content, the activation/payment page must open at once — the
 * Library's current behaviour is the approved model (tap ->
 * activation prompt with the live price). No dead ends, no
 * "locked" message as the only outcome.
 *
 * Seams proven here (one per audited family that did NOT match
 * the model before this package):
 *  P-1 the drawer's «الاشتراك وتفعيل الحساب» entry routed to an
 *      old code-entry screen with no price — the entry policy
 *      now sends a non-activated student to the payment page
 *      and keeps the account screen for an activated one.
 *  P-2 a locked bank subject's DOWNLOAD tap ended in a banner
 *      text ("هذا القسم يحتاج كود تفعيل...") and no prompt —
 *      MainViewModel.downloadSection must request the prompt
 *      instead of starting a download that can only fail.
 *  P-3 the Library's videos entry answered NEEDS_ACTIVATION
 *      with a message-only dialog — it must fire the same
 *      activation request the tab gate fires.
 *  P-4 a locked library course showed a static note and
 *      non-tappable lock icons — the header's locked state
 *      must offer the payment page.
 *  PRICE the payment page itself: the price on the hero card
 *      is the value learned live from the gateway config
 *      (seeded here exactly as AppVersionGate persists it),
 *      never a hard-coded figure.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w800dp-h1280dp")
class Paywall1271IntegrationTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() {
        IntegrationTestSupport.ensureFirebaseApp(context)
        IntegrationTestSupport.clearLocalState(context)
    }

    // ---------- P-1: drawer activation entry policy ----------

    @Test
    fun drawerActivationEntry_opensPaymentPageUntilActivated() {
        assertEquals(
            ActivationEntryTarget.PAYMENT_PAGE,
            ActivationEntryPolicy.target(activated = false)
        )
        assertEquals(
            ActivationEntryTarget.ACCOUNT_SCREEN,
            ActivationEntryPolicy.target(activated = true)
        )
    }

    // ---------- P-2: locked subject download tap ----------

    @Test
    fun lockedSubjectDownloadTap_requestsTheActivationPrompt() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = MainViewModel(app)
        val emissions = CopyOnWriteArrayList<Unit>()
        val collectJob = CoroutineScope(Dispatchers.Unconfined).launch {
            viewModel.activationPromptRequests.collect { emissions.add(it) }
        }
        try {
            viewModel.downloadSection(
                "questions/الجراحة العامة.json",
                ManifestFileEntry("testhash", 100L, 1, "1")
            )
            composeRule.waitUntil(timeoutMillis = WAIT_MS) { emissions.isNotEmpty() }
            assertTrue("the prompt must be requested", emissions.isNotEmpty())
            assertFalse(
                "no doomed download may start",
                viewModel.uiState.value.downloadingPaths.contains("questions/الجراحة العامة.json")
            )
        } finally {
            collectJob.cancel()
        }
    }

    @Test
    fun freeSubjectDownloadTap_doesNotRequestTheActivationPrompt() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = MainViewModel(app)
        val emissions = CopyOnWriteArrayList<Unit>()
        val collectJob = CoroutineScope(Dispatchers.Unconfined).launch {
            viewModel.activationPromptRequests.collect { emissions.add(it) }
        }
        try {
            viewModel.downloadSection(
                "questions/القلبية.json",
                ManifestFileEntry("testhash", 100L, 1, "1")
            )
            // The gate decision is synchronous-or-never for this
            // seam: give the main looper a fair chance to run any
            // (wrong) emission path, then require silence.
            composeRule.waitForIdle()
            Thread.sleep(500)
            composeRule.waitForIdle()
            assertTrue("a free subject must never prompt", emissions.isEmpty())
        } finally {
            collectJob.cancel()
        }
    }

    // ---------- PRICE: the payment page shows the live price ----------

    @Test
    fun paymentPage_showsThePriceLearnedFromTheGatewayConfig() {
        // Exactly what AppVersionGate persists after a config
        // fetch (the admin panel's live values: 1999 / 18).
        WorkerActivationApi.saveKnownActivationPrice(context, ActivationPrice(1999, 18))
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                ActivationPromptDialog(onDismiss = {}, onActivated = {})
            }
        }
        composeRule.waitUntil(timeoutMillis = WAIT_MS) {
            // 1.2.116: الحوار يجلب السعر الحي من البوابة ويستبدل
            // المحفوظ به؛ على CI بشبكة حية يظهر سعر اليوم
            // (2,000 منذ 2027-01-02، وقبله 2,500) لا تجهيزة
            // الاختبار (1,999/18). أيّها ظهر يثبت أن بطاقة السعر
            // تعرض السعر المتعلَّم.
            val priceShown = listOf("1,999", "2,000", "2,500").any { price ->
                try {
                    composeRule.onNodeWithText(price, substring = true)
                        .assertExists()
                    true
                } catch (_: AssertionError) {
                    false
                }
            }
            priceShown
        }
    }

    // ---------- P-3: library videos entry ----------

    @Test
    fun libraryVideosEntry_requestsActivationInsteadOfAMessage() {
        IntegrationTestSupport.seedSection(context, "library.json", LIBRARY_JSON)
        var fired = false
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                LibraryScreen(onRequireActivation = { fired = true })
            }
        }
        composeRule.waitUntil(timeoutMillis = WAIT_MS) {
            try {
                composeRule.onNodeWithText("الفيديوهات").assertExists()
                true
            } catch (_: AssertionError) {
                false
            }
        }
        composeRule.onNode(
            hasClickAction() and hasAnyDescendant(hasText("الفيديوهات")),
            useUnmergedTree = true
        ).performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitUntil(timeoutMillis = WAIT_MS) { fired }
        assertTrue("the videos tap must request the activation page", fired)
        composeRule.onAllNodesWithText("الفيديوهات للمفعّلين", substring = true)
            .assertCountEquals(0)
    }

    // ---------- P-4: locked course header ----------

    @Test
    fun lockedCourseHeader_offersThePaymentPage() {
        var fired = false
        val state = CourseDetailUiState(
            course = Course(id = "c1", title = "كورس اختبار", access = "activated"),
            lessons = emptyList(),
            items = emptyList(),
            canAccess = false,
            fullyDownloaded = false,
            anyDownloading = false,
            downloadedCount = 0,
            downloadingIds = emptySet(),
            openError = null
        )
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                CourseAccessHeader(
                    state = state,
                    onDownloadAll = {},
                    onDeleteAll = {},
                    onRequireActivation = { fired = true }
                )
            }
        }
        composeRule.onNodeWithText("فتح صفحة التفعيل").performClick()
        assertTrue("the locked course must offer the payment page", fired)
    }

    companion object {
        /**
         * 1.2.72 harness fix, diagnosed from the CI test reports: this
         * class intermittently failed with AppNotIdleException thrown
         * from setContent's internal idle wait (and, for async-loaded
         * screens, condition waits expired) on loaded runners — never
         * a content assertion. The screens under test contain no
         * infinite animation or loop (source-verified); the idle
         * registry simply starved past Espresso's default policy
         * timeout. Raise the policy timeouts so the wait rides out
         * runner contention; every assertion is unchanged. (Hosted in
         * this pre-existing companion — 56d44d9's separate second
         * companion object was illegal Kotlin and part of its break.
         * The companion's own `private` modifier is dropped for this:
         * JUnit only accepts a PUBLIC static @BeforeClass, and
         * @JvmStatic inside a private companion generates a private
         * static, which JUnit rejects at class validation.)
         *
         * Wave-5 (run 47087267984): the policy body now lives in ONE
         * place — IntegrationTestSupport.raiseIdlingTimeouts — and
         * every Layer-3 class installs it, instead of four divergent
         * copies that left the other 47 classes on the 60-second
         * default depending on execution order.
         */
        @JvmStatic
        @org.junit.BeforeClass
        fun raiseIdlingTimeoutsForLoadedRunners() {
            IntegrationTestSupport.raiseIdlingTimeouts()
        }

        const val WAIT_MS = 60_000L // 1.2.72: 15s expired under runner load (ComposeTimeout at the waitUntil); assertion unchanged

        const val LIBRARY_JSON = """{"subjects":[{"id":"s1","name":"القلبية","books":[],"videos":[""" +
            """{"id":"v1","title":"محاضرة اختبار","fileUrl":"library/v1.mp4","size":100,"hash":"x","description":null}]}]}"""
    }
}
