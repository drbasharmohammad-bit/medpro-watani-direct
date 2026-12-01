package sy.medpro.watani.integration

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import sy.medpro.watani.data.DavidsonAccess
import sy.medpro.watani.data.SectionKey
import sy.medpro.watani.data.SectionSwitchStore
import sy.medpro.watani.data.SectionSwitches
import sy.medpro.watani.data.SwitchState
import sy.medpro.watani.ui.library.DavidsonEntryCard
import sy.medpro.watani.ui.theme.WataniTheme

/**
 * Layer 3 — the Davidson course's ONLY entry since 1.2.66: the
 * card inside the Library (the doctor's order — the bottom-bar
 * tab is removed for every account). Proven here:
 *
 * 1. The visibility chain the Library composes — the REAL
 *    SectionSwitchStore state (never-stored ⇒ the DAVIDSON
 *    default, HIDDEN) fed with the signed-in email into the REAL
 *    DavidsonAccess.isVisible: no session and any student email
 *    are invisible, the owner's email is visible, and the
 *    requestTab gate (entryDecision) lets the owner in while
 *    refusing everyone else. (The decision matrix itself is
 *    pinned exhaustively by DavidsonAccessTest, layer 2.)
 * 2. The entry card itself, composed: its title renders and a
 *    tap fires the open callback MainActivity wires to
 *    requestTab(AppTab.DAVIDSON).
 *
 * Scope note: LibraryScreen's own composition needs the library
 * repository/view-model stack, and the signed-in email read is a
 * one-line FirebaseAuth call of the same shape MainActivity used
 * for the bar until 1.2.65; the state machine the card lands on
 * is proven by NavigationStateIntegrationTest. The on-device
 * visual check of the Library list stays a device item in the
 * release record.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h640dp")
class DavidsonLibraryEntryIntegrationTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() {
        IntegrationTestSupport.ensureFirebaseApp(context)
        IntegrationTestSupport.clearLocalState(context)
        SectionSwitchStore.clear(context)
    }

    @Test
    fun visibilityChainKeepsTheEntryOwnerOnlyWhileHidden() {
        val state = SectionSwitchStore.state(context, SectionKey.DAVIDSON)
        assertEquals(SwitchState.HIDDEN, state)

        // No session (the offline test app) and any student email:
        // the entry does not exist.
        assertFalse(DavidsonAccess.isVisible(state, null))
        assertFalse(DavidsonAccess.isVisible(state, "student@example.com"))
        // The owner: the entry exists, and the entry gate lets
        // him in even unactivated (HIDDEN is owner-absolute).
        assertTrue(DavidsonAccess.isVisible(state, DavidsonAccess.OWNER_EMAIL))
        assertEquals(
            SectionSwitches.EntryDecision.ALLOW,
            DavidsonAccess.entryDecision(state, false, DavidsonAccess.OWNER_EMAIL)
        )
        assertEquals(
            SectionSwitches.EntryDecision.LOCKED,
            DavidsonAccess.entryDecision(state, true, "student@example.com")
        )
    }

    @Test
    fun entryCardRendersAndFiresOpen() {
        var opened = false
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                DavidsonEntryCard(onClick = { opened = true })
            }
        }
        composeRule.onNodeWithText("كورس دافيدسون").assertIsDisplayed()
        composeRule.onNodeWithText("كورس دافيدسون").performTouchInput { click() }
        assertTrue(opened)
    }
}
