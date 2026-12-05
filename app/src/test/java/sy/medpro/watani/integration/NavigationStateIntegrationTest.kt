package sy.medpro.watani.integration

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import sy.medpro.watani.ui.viewmodel.AppTab
import sy.medpro.watani.ui.viewmodel.MainViewModel
import sy.medpro.watani.ui.viewmodel.ScreenState

/**
 * Layer 3 — navigation state machine: the REAL MainViewModel the
 * drawer and the bottom bar both drive. Tab switches land on the
 * tab's home and clear the back stack; back pops to where the
 * student was. Since 1.2.49 «دورة كاملة» is hard-locked: its list
 * entry point refuses with the lock message and never pushes its
 * state (proven in depth by FullDawraLockIntegrationTest). The
 * AppTab enum is the section-state universe (ten states since
 * 1.2.56); the bottom bar renders a fixed seven of them. Since
 * 1.2.66 DAVIDSON is NOT one of the bar's seven — its only entry
 * is the Library card (DavidsonLibraryEntryIntegrationTest) —
 * but it stays a first-class section state the Library entry
 * lands on through the same setTab path.
 *
 * Scope note: the drawer composable and the bottom bar composable
 * live inside MainActivity's content, behind a persisted Firebase
 * session; a session cannot be fabricated offline (FirebaseAuth
 * has no test seam and sessions are server-issued), so the
 * widgets themselves are not composed in this suite — the state
 * machine they render from is what is proven here. Recorded as a
 * known gap in docs/RELEASE_CHECKLIST.md.
 */
@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [34])
class NavigationStateIntegrationTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() {
        IntegrationTestSupport.ensureFirebaseApp(context)
        IntegrationTestSupport.clearLocalState(context)
    }

    private fun viewModel(): MainViewModel =
        MainViewModel(context.applicationContext as Application)

    @Test
    fun initialStateIsHomeTabAtHomeScreen() {
        val state = viewModel().uiState.value
        assertEquals(AppTab.HOME, state.currentTab)
        assertEquals(ScreenState.Home, state.screenState)
    }

    @Test
    fun tabSetIsTheTenSectionStates() {
        assertEquals(EXPECTED_TAB_COUNT, AppTab.entries.size)
        assertEquals("First Aid - Med Pro", AppTab.FIRSTAID.title)
        assertTrue(AppTab.entries.contains(AppTab.FIRSTAID))
        assertTrue(AppTab.entries.contains(AppTab.CASES))
        assertTrue(AppTab.entries.contains(AppTab.BANK))
        assertTrue(AppTab.entries.contains(AppTab.DAVIDSON))
        assertTrue(AppTab.entries.contains(AppTab.WADIH))
    }

    @Test
    fun davidsonIsAReachableSectionStateFromTheLibraryEntry() {
        // 1.2.66: the Library's Davidson card enters the section
        // through MainActivity.requestTab → setTab(DAVIDSON) —
        // the state machine must land on the section home with a
        // cleared back stack, exactly like a tab switch, and a
        // later bar-tab switch must leave it cleanly.
        val vm = viewModel()
        vm.setTab(AppTab.LIBRARY)
        vm.setTab(AppTab.DAVIDSON)
        var state = vm.uiState.value
        assertEquals(AppTab.DAVIDSON, state.currentTab)
        assertEquals(ScreenState.Home, state.screenState)

        vm.setTab(AppTab.HOME)
        state = vm.uiState.value
        assertEquals(AppTab.HOME, state.currentTab)
        assertEquals(ScreenState.Home, state.screenState)
    }

    @Test
    fun tabSwitchResetsToTabHomeAndFullDawraStaysLocked() {
        val vm = viewModel()
        vm.setTab(AppTab.CASES)
        var state = vm.uiState.value
        assertEquals(AppTab.CASES, state.currentTab)
        assertEquals(ScreenState.Home, state.screenState)

        // 1.2.49 hard lock: the list entry point refuses — the
        // state stays on the tab home and only the lock message is
        // surfaced. (Before the lock this pushed FullDawraList.)
        vm.openFullDawraList()
        state = vm.uiState.value
        assertEquals(ScreenState.Home, state.screenState)
        assertEquals(
            sy.medpro.watani.data.FullDawraLock.LOCK_MESSAGE,
            state.gateMessage
        )

        vm.goBack()
        state = vm.uiState.value
        assertEquals(ScreenState.Home, state.screenState)
        assertEquals(AppTab.CASES, state.currentTab)
    }

    private companion object {
        // 1.2.56: + DAVIDSON (hidden for everyone but the owner
        // while its switch is HIDDEN — see DavidsonAccessTest).
        // 1.2.66: DAVIDSON leaves the bottom bar (the bar renders
        // a fixed seven tabs); the enum keeps it as the section
        // state the Library card enters, so the count stays 10.
        // 1.2.73-private: + WADIH (same Library-only pattern as
        // DAVIDSON), so the count becomes 11.
        const val EXPECTED_TAB_COUNT = 11
    }
}
