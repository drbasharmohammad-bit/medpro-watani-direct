package sy.medpro.watani.crawl

import android.app.Application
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
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.io.FileOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import sy.medpro.watani.GateSession
import sy.medpro.watani.LocalGateSession
import sy.medpro.watani.TabGateEffects
import sy.medpro.watani.applyTabGate
import sy.medpro.watani.data.SectionKey
import sy.medpro.watani.data.SwitchState
import sy.medpro.watani.openRestrictedDrawer
import sy.medpro.watani.openToolOrDrawer
import sy.medpro.watani.ui.home.BankSection
import sy.medpro.watani.ui.host.BackNavActions
import sy.medpro.watani.ui.host.BackNavHost
import sy.medpro.watani.ui.host.BottomBarHost
import sy.medpro.watani.ui.host.BottomBarState
import sy.medpro.watani.ui.host.DrawerGateEffects
import sy.medpro.watani.ui.host.DrawerScreensActions
import sy.medpro.watani.ui.host.DrawerScreensHost
import sy.medpro.watani.ui.host.DrawerScreensState
import sy.medpro.watani.ui.host.TabContentHost
import sy.medpro.watani.ui.host.TabHostActions
import sy.medpro.watani.ui.host.TabHostCallbacks
import sy.medpro.watani.ui.host.TabHostState
import sy.medpro.watani.ui.theme.ThemeMode
import sy.medpro.watani.ui.theme.WataniTheme
import sy.medpro.watani.ui.tools.TOOL_GROUPS
import sy.medpro.watani.ui.viewmodel.AppTab
import sy.medpro.watani.ui.viewmodel.MainViewModel
import sy.medpro.watani.ui.viewmodel.ScreenState
import sy.medpro.watani.ui.viewmodel.UiState

/**
 * Owner order 2026-12-21: «المقفل نص التطبيق، أعطه كوداً من
 * عندك وخليه يدخل ويزبط». The crawl photographed locked
 * tabs in their locked state; this proof seeds our own
 * activated test session (androidTest only — no owner
 * account, no real student code, nothing in the sold APK)
 * and taps through the real bottom bar, the real tab/drawer/
 * tool gates and the real BackNavHost, screenshotting the
 * locked destinations OPEN. A negative matrix proves the
 * same gates still refuse a non-activated / device-blocked /
 * hidden-section session, so the seam cannot silently
 * become a bypass.
 *
 * Honest limit: entry and navigation are proven open; the
 * fetch layer still refuses restricted content without a
 * real token, so an opened screen may show its empty/error
 * state instead of downloaded content.
 */
@RunWith(AndroidJUnit4::class)
class LockedCrawlProofTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    /** Our own activated test student: signed in, activated,
     * device allowed, every section in its activated state
     * (Davidson/Wadih ACTIVATED, not HIDDEN, so this is the
     * student path, never the owner path). */
    private fun activatedSession() = GateSession(
        email = "qa-test@medpro.invalid",
        isActivated = true,
        deviceAllowed = true,
        deviceMessage = null,
        sectionStates = SectionKey.entries.associateWith { SwitchState.ACTIVATED }
    )

    private fun shot(name: String, manifest: StringBuilder) {
        composeRule.waitForIdle()
        Thread.sleep(SETTLE_MS)
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val bitmap = instrumentation.uiAutomation.takeScreenshot()
        val colours = HashSet<Int>()
        val stepX = (bitmap.width / 40).coerceAtLeast(1)
        val stepY = (bitmap.height / 40).coerceAtLeast(1)
        var x = 0
        while (x < bitmap.width) {
            var y = 0
            while (y < bitmap.height) {
                colours.add(bitmap.getPixel(x, y)); y += stepY
            }
            x += stepX
        }
        val dir = instrumentation.targetContext.getExternalFilesDir(null)
        val target = File(dir, "locked_$name.png")
        FileOutputStream(target).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        val ok = colours.size >= 5 && target.length() > 10_000L
        manifest.append("{\"name\":\"$name\",\"file\":\"locked_$name.png\",\"colours\":${colours.size},\"bytes\":${target.length()},\"ok\":$ok}\n")
        assertTrue("blank locked shot $name colours=${colours.size} bytes=${target.length()}", ok)
    }

    @Test
    fun activatedSessionOpensLockedByTapAndBack() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val app = instrumentation.targetContext.applicationContext as Application
        val context = instrumentation.targetContext
        val viewModel = MainViewModel(app)
        val session = activatedSession()
        val manifest = StringBuilder()

        var currentTab by mutableStateOf(AppTab.HOME)
        var drawerScreen by mutableStateOf<String?>(null)
        var gateMessage by mutableStateOf<String?>(null)
        var bankSection by mutableStateOf(BankSection.WATANI)
        var activationPrompt by mutableStateOf(false)

        val tabEffects = TabGateEffects(
            onGateMessage = { gateMessage = it },
            onPendingTab = {},
            onShowActivationPrompt = { activationPrompt = true },
            onBankSection = { bankSection = it },
            onSetTab = { currentTab = it }
        )
        fun requestTab(tab: AppTab): Boolean =
            applyTabGate(context, tab, tabEffects, session)
        val drawerEffects = DrawerGateEffects(
            onGateMessage = { gateMessage = it },
            onPendingDrawer = {},
            onShowActivationPrompt = { activationPrompt = true },
            onDrawerScreen = { drawerScreen = it }
        )

        @Composable
        fun Root() {
            CompositionLocalProvider(LocalGateSession provides session) {
                WataniTheme(mode = ThemeMode.LIGHT) {
                    BackNavHost(
                        drawerOpen = false,
                        drawerScreen = drawerScreen,
                        screenState = ScreenState.Home,
                        currentTab = currentTab,
                        actions = BackNavActions(
                            onCloseDrawer = {},
                            onCloseDrawerScreen = { drawerScreen = null },
                            onGoBack = {},
                            onGoBackSection = {
                                if (currentTab != AppTab.HOME) {
                                    currentTab = AppTab.HOME
                                    true
                                } else {
                                    false
                                }
                            },
                            onFinish = {}
                        )
                    )
                    Column(Modifier.fillMaxSize()) {
                        Box(Modifier.weight(1f)) {
                            val activeDrawer = drawerScreen
                            if (activeDrawer != null) {
                                DrawerScreensHost(
                                    title = activeDrawer,
                                    viewModel = viewModel,
                                    state = DrawerScreensState(false, null),
                                    actions = DrawerScreensActions(
                                        onDrawerScreenChange = { drawerScreen = it },
                                        onMistakesAutoReviewChange = {},
                                        onTipsSubjectChange = {},
                                        onShowActivationPrompt = { activationPrompt = true }
                                    )
                                )
                            } else {
                                TabContentHost(
                                    tab = currentTab,
                                    viewModel = viewModel,
                                    state = TabHostState(
                                        uiState = UiState(currentTab = currentTab),
                                        downloadedSections = emptyList(),
                                        casesList = emptyList(),
                                        bankSection = bankSection,
                                        girlMode = false
                                    ),
                                    actions = TabHostActions(
                                        requestTab = { requestTab(it) },
                                        openToolOrDrawer = {
                                            openToolOrDrawer(context, it, drawerEffects, session)
                                        },
                                        onOpenActivationForTab = { activationPrompt = true },
                                        onRequireActivation = { activationPrompt = true },
                                        onOpenDrawerScreen = { drawerScreen = it },
                                        onReaderFullscreenChange = {}
                                    ),
                                    callbacks = TabHostCallbacks(
                                        onOpenSubject = { _, _, _ -> },
                                        onBankSectionChange = {}
                                    )
                                )
                            }
                        }
                        BottomBarHost(
                            state = BottomBarState(false, currentTab, 0, 0, false),
                            onSelectTab = { if (requestTab(it)) drawerScreen = null }
                        )
                    }
                }
            }
        }
        composeRule.setContent { Root() }
        composeRule.waitForIdle()
        shot("home", manifest)

        // Real tap on the locked Library bottom tab.
        composeRule.onAllNodesWithText("المكتبة").onFirst().performClick()
        composeRule.waitForIdle()
        assertEquals(AppTab.LIBRARY, currentTab)
        assertFalse("activation prompt on activated library", activationPrompt)
        shot("library_open", manifest)

        // Real back: locked tab -> Home.
        Espresso.pressBack()
        composeRule.waitForIdle()
        assertEquals(AppTab.HOME, currentTab)

        // Every tab through the real gate, incl. the fully
        // locked UWORLD and the owner-aware Davidson/Wadih in
        // their student ACTIVATED state.
        AppTab.entries.forEach { tab ->
            var allowed = false
            composeRule.runOnUiThread { allowed = requestTab(tab) }
            composeRule.waitForIdle()
            assertTrue("gate refused activated tab $tab msg=$gateMessage", allowed)
            assertEquals(tab, currentTab)
            shot("tab_${tab.name.lowercase()}", manifest)
        }
        assertFalse("activation prompt during activated crawl", activationPrompt)
        assertEquals(null, gateMessage)

        // Tools by real tap, then a real tool tile, then back.
        composeRule.runOnUiThread { requestTab(AppTab.TOOLS) }
        composeRule.waitForIdle()
        val toolTitle = TOOL_GROUPS.first().tools.first().target
        composeRule.onAllNodesWithText(toolTitle, substring = true).onFirst().performClick()
        composeRule.waitForIdle()
        assertEquals(toolTitle, drawerScreen)
        shot("tool_open", manifest)
        Espresso.pressBack()
        composeRule.waitForIdle()
        assertEquals(null, drawerScreen)
        assertEquals(AppTab.TOOLS, currentTab)

        // Restricted drawer entry opens for the activated session.
        composeRule.runOnUiThread {
            openRestrictedDrawer(context, toolTitle, drawerEffects, session)
        }
        composeRule.waitForIdle()
        assertEquals(toolTitle, drawerScreen)
        shot("drawer_restricted_open", manifest)
        Espresso.pressBack()
        composeRule.waitForIdle()
        assertEquals(null, drawerScreen)

        val dir = instrumentation.targetContext.getExternalFilesDir(null)
        File(dir, "locked-manifest.jsonl").writeText(manifest.toString())
    }

    @Test
    fun gatesStillRefuseWithoutActivation() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        fun session(activated: Boolean, device: Boolean, hidden: Boolean) = GateSession(
            email = "qa-test@medpro.invalid",
            isActivated = activated,
            deviceAllowed = device,
            deviceMessage = if (device) null else "blocked",
            sectionStates = SectionKey.entries.associateWith {
                if (hidden && (it == SectionKey.DAVIDSON || it == SectionKey.WADIH)) {
                    SwitchState.HIDDEN
                } else {
                    SwitchState.ACTIVATED
                }
            }
        )
        var prompt = false
        var message: String? = null
        var opened: AppTab? = null
        val effects = TabGateEffects(
            onGateMessage = { message = it },
            onPendingTab = {},
            onShowActivationPrompt = { prompt = true },
            onBankSection = {},
            onSetTab = { opened = it }
        )
        // Non-activated: library + uworld refuse with prompt.
        assertFalse(applyTabGate(context, AppTab.LIBRARY, effects, session(false, true, false)))
        assertTrue(prompt); assertEquals(null, opened)
        prompt = false
        assertFalse(applyTabGate(context, AppTab.UWORLD, effects, session(false, true, false)))
        assertTrue(prompt)
        // Device-blocked activated: refuses with message.
        assertFalse(applyTabGate(context, AppTab.LIBRARY, effects, session(true, false, false)))
        assertEquals("blocked", message)
        // Hidden Davidson/Wadih for a non-owner student: silent.
        message = null; prompt = false
        assertFalse(applyTabGate(context, AppTab.DAVIDSON, effects, session(true, true, true)))
        assertEquals(null, message); assertFalse(prompt)
        assertFalse(applyTabGate(context, AppTab.WADIH, effects, session(true, true, true)))
        // Restricted drawer refuses non-activated.
        var drawerOpened: String? = null
        var drawerPrompt = false
        openRestrictedDrawer(
            context, "x",
            DrawerGateEffects({ message = it }, {}, { drawerPrompt = true }, { drawerOpened = it }),
            session(false, true, false)
        )
        assertTrue(drawerPrompt); assertEquals(null, drawerOpened)
    }

    private companion object {
        const val SETTLE_MS = 900L
    }
}
