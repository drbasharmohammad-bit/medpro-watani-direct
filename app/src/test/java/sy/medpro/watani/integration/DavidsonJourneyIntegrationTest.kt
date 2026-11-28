package sy.medpro.watani.integration

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import sy.medpro.watani.data.DavidsonAccess
import sy.medpro.watani.data.DavidsonStore
import sy.medpro.watani.data.SectionKey
import sy.medpro.watani.data.SectionSwitchStore
import sy.medpro.watani.data.SwitchState
import sy.medpro.watani.ui.davidson.DavidsonSectionScreen
import sy.medpro.watani.ui.theme.WataniTheme

/**
 * Layer 3 — the Davidson journey (build 1.2.57, redesigned):
 * the section switch defaults to HIDDEN in the real store; the
 * REAL section screen, fed by a unit seeded into the real
 * Davidson offline store (fingerprint-verified cache), opens
 * the English track, lands on the track home (hero with the
 * chapter title), enters the unit through the patient's-
 * journey row, shows its block in the deep player, opens the
 * exit test from the player's bottom bar, answers it
 * correctly, and the pass is recorded under the davidson_en
 * progress key.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w800dp-h1600dp")
class DavidsonJourneyIntegrationTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() {
        IntegrationTestSupport.ensureFirebaseApp(context)
        IntegrationTestSupport.clearLocalState(context)
        val store = DavidsonStore(context)
        store.rootDir().deleteRecursively()
        context.getSharedPreferences(DavidsonStore.PREFS_NAME, Context.MODE_PRIVATE)
            .edit().clear().commit()
        store.putCached(
            "en", DavidsonAccess.indexCachePath("en"),
            """{"lang":"en","title":"Davidson","units":[{"id":"ch27-u1","chapter":27,""" +
                """"chapterTitle":"Stroke","bookPages":"1187-1210"}]}"""
        )
        store.putCached(
            "en", DavidsonAccess.unitCachePath("en", "ch27-u1"),
            """{"id":"ch27-u1","lang":"en","chapter":27,"chapterTitle":"Stroke",""" +
                """"bookPages":"1187-1210",""" +
                """"blocks":[{"type":"paragraph","boxKind":null,"title":null,""" +
                """"text":"Stroke is a clinical syndrome.","rows":null,""" +
                """"source":{"chapter":27,"pages":"1187","chunks":["c1"]}}],""" +
                """"exit_test":[{"stem":"First imaging?","options":["CT head","X-ray"],""" +
                """"key":0,"source_pages":"1191"}],""" +
                """"case":null,"cards":[],"terms":[]}"""
        )
    }

    @Test
    fun davidsonSwitchDefaultsToHiddenInTheRealStore() {
        assertEquals(
            SwitchState.HIDDEN,
            SectionSwitchStore.state(context, SectionKey.DAVIDSON)
        )
    }

    @Test
    fun openUnitAndPassExitTestJourney() {
        composeRule.setContent {
            WataniTheme(darkTheme = false) { DavidsonSectionScreen() }
        }
        composeRule.waitUntil(timeoutMillis = WAIT_MS) {
            composeRule.onAllNodesWithText("Davidson — English").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Davidson — English").performClick()
        // Track home: the hero carries the chapter title.
        composeRule.waitUntil(timeoutMillis = WAIT_MS) {
            composeRule.onAllNodesWithText("Stroke").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Stroke").assertIsDisplayed()
        // The patient's-journey row for the full unit opens the
        // deep unit player.
        composeRule.onNodeWithText("The full chapter unit").performClick()
        composeRule.waitUntil(timeoutMillis = WAIT_MS) {
            composeRule.onAllNodesWithText("Stroke is a clinical syndrome.")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Stroke is a clinical syndrome.").assertIsDisplayed()
        // The player's bottom bar opens the exit test.
        composeRule.onNodeWithText("Exit test").performClick()
        composeRule.waitUntil(timeoutMillis = WAIT_MS) {
            composeRule.onAllNodesWithText("○ CT head").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("○ CT head").performClick()
        composeRule.onNodeWithText("Grade exit test").performClick()
        composeRule.waitUntil(timeoutMillis = WAIT_MS) {
            composeRule.onAllNodesWithText("1/1 (100%) — Passed ✓").fetchSemanticsNodes().isNotEmpty()
        }
        // The pass is recorded under the per-track progress key.
        assertTrue(DavidsonStore(context).doneUnits("en").contains("ch27-u1"))
        assertEquals("davidson_en", DavidsonStore(context).progressKey("en"))
        assertEquals("davidson_ar", DavidsonStore(context).progressKey("ar"))
    }

    private companion object {
        const val WAIT_MS = 15_000L
    }
}
