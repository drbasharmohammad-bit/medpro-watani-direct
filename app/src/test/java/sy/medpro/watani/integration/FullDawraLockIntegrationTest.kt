package sy.medpro.watani.integration

import android.app.Application
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import sy.medpro.watani.data.FullDawraLock
import sy.medpro.watani.ui.home.FullDawraEntryCard
import sy.medpro.watani.ui.theme.WataniTheme
import sy.medpro.watani.ui.viewmodel.MainViewModel
import sy.medpro.watani.ui.viewmodel.ScreenState

/**
 * Owner order 2026-12-19 (1.2.91): «دورة كاملة» by years is OPEN.
 * The 1.2.49 hard lock is flipped off; list and detail navigate
 * with no lock message, and the entry card carries no lock badge.
 * Activation/free-window gating still applies downstream exactly
 * as for the national bank (FreeNationalWindow includes
 * dawrat_sessions inside the window).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h640dp")
class FullDawraLockIntegrationTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() {
        IntegrationTestSupport.ensureFirebaseApp(context)
        IntegrationTestSupport.clearLocalState(context)
        IntegrationTestSupport.seedSection(
            context,
            IntegrationTestSupport.DAWRA_PATH,
            IntegrationTestSupport.dawraSessionJson()
        )
    }

    private fun viewModel(): MainViewModel =
        MainViewModel(context.applicationContext as Application)

    @Test
    fun lockIsOpenByOwnerOrder() {
        assertFalse(FullDawraLock.isLocked)
    }

    @Test
    fun listAndDetailNavigateWithoutLockMessage() {
        val vm = viewModel()
        vm.openFullDawraList()
        assertEquals(ScreenState.FullDawraList, vm.uiState.value.screenState)
        assertEquals(null, vm.uiState.value.gateMessage)

        vm.openFullDawraDetail(DAWRA_NAME)
        assertEquals(ScreenState.FullDawraDetail(DAWRA_NAME), vm.uiState.value.screenState)
        assertEquals(null, vm.uiState.value.gateMessage)
    }

    @Test
    fun entryCardShowsNoLockBadge() {
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                FullDawraEntryCard(onClick = {})
            }
        }
        composeRule.onNodeWithText("دورة كاملة").assertIsDisplayed()
        composeRule.onNodeWithText(FullDawraLock.LOCK_BADGE).assertDoesNotExist()
    }

    private companion object {
        const val DAWRA_NAME = "دورة اختبار التكامل"
    }
}
