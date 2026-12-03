package sy.medpro.watani.integration

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import sy.medpro.watani.data.AppVersionGate
import sy.medpro.watani.data.ReleaseNotesStore
import sy.medpro.watani.ui.theme.WataniTheme
import sy.medpro.watani.ui.whatsnew.WhatsNewScreen

/**
 * Layer 3 — «شو الجديد» (build 1.2.70, package A1), driven
 * through the REAL production seams: [ReleaseNotesStore] (the
 * exact store AppVersionGate's config fetch feeds and
 * MainActivity reads at entry) and the REAL [WhatsNewScreen]
 * composable, seeded with GET /v1/config-shaped bodies:
 *
 *  1. Notes seeded for THIS build (buildCode == the real
 *     versionCode of the running build) are pending → the
 *     screen renders them → dismissal marks them seen → they
 *     are never pending again (shown exactly once).
 *  2. Notes seeded for ANOTHER build are never pending, and
 *     malformed notes parse to no notes at all — no screen.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h800dp")
class WhatsNewIntegrationTest {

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
         * runner contention; every assertion is unchanged.
         */
        @JvmStatic
        @org.junit.BeforeClass
        fun raiseIdlingTimeoutsForLoadedRunners() {
            androidx.test.espresso.IdlingPolicies.setMasterPolicyTimeout(
                3, java.util.concurrent.TimeUnit.MINUTES
            )
            androidx.test.espresso.IdlingPolicies.setIdlingResourceTimeout(
                3, java.util.concurrent.TimeUnit.MINUTES
            )
        }
    }

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() {
        IntegrationTestSupport.ensureFirebaseApp(context)
        context.getSharedPreferences("release_notes", Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    private fun configWith(buildCode: Long): JSONObject {
        val notes = JSONArray()
            .put("أضفنا مركز الإعلانات داخل التطبيق")
            .put("تحسينات على سرعة فتح الأقسام")
        return JSONObject().put(
            "releaseNotes",
            JSONObject()
                .put("buildCode", buildCode)
                .put("title", "تحديث جديد")
                .put("notes", notes)
        )
    }

    @Test
    fun currentBuildNotes_showOnce_thenNeverAgain() {
        val current = AppVersionGate.currentVersionCode(context)
        assertTrue("test build must report a versionCode", current > 0L)

        ReleaseNotesStore.updateFromConfig(context, configWith(current))
        val pending = ReleaseNotesStore.pendingToShow(context)
        assertNotNull(pending)
        assertEquals(current.toInt(), pending!!.buildCode)
        assertEquals(2, pending.notes.size)

        // The real screen renders the seeded notes, and its
        // close action is wired exactly as MainActivity wires
        // it: mark seen, then nothing is pending anymore.
        composeRule.setContent {
            WataniTheme {
                WhatsNewScreen(
                    notes = pending,
                    onDismiss = {
                        ReleaseNotesStore.markSeen(context, pending.buildCode)
                    }
                )
            }
        }
        composeRule.onNodeWithText("أضفنا مركز الإعلانات داخل التطبيق")
            .assertIsDisplayed()
        composeRule.onNodeWithText("حسنًا، فهمت").performClick()
        assertEquals(current.toInt(), ReleaseNotesStore.lastSeenBuildCode(context))
        assertNull(ReleaseNotesStore.pendingToShow(context))

        // Stored notes survive (a later config refresh may still
        // carry them) but the seen marker keeps them off-screen.
        assertNotNull(ReleaseNotesStore.current(context))
        assertNull(ReleaseNotesStore.pendingToShow(context))
    }

    @Test
    fun otherBuildNotes_neverShow() {
        val current = AppVersionGate.currentVersionCode(context)
        assertTrue(current > 0L)
        ReleaseNotesStore.updateFromConfig(context, configWith(current + 1))
        // The notes themselves are stored (they belong to the
        // NEXT build)…
        assertNotNull(ReleaseNotesStore.current(context))
        // …but this build must never show them.
        assertNull(ReleaseNotesStore.pendingToShow(context))
    }

    @Test
    fun malformedOrClearedNotes_noScreenEver() {
        // Malformed value (no notes array): parses to nothing.
        val bad = JSONObject().put(
            "releaseNotes",
            JSONObject().put("buildCode", 74344).put("title", "x")
        )
        ReleaseNotesStore.updateFromConfig(context, bad)
        assertNull(ReleaseNotesStore.current(context))
        assertNull(ReleaseNotesStore.pendingToShow(context))

        // A config WITHOUT the field leaves stored notes alone…
        val current = AppVersionGate.currentVersionCode(context)
        ReleaseNotesStore.updateFromConfig(context, configWith(current))
        assertNotNull(ReleaseNotesStore.current(context))
        ReleaseNotesStore.updateFromConfig(context, JSONObject())
        assertNotNull(ReleaseNotesStore.current(context))

        // …while an explicit JSON null (owner cleared) wipes them.
        val cleared = JSONObject().put("releaseNotes", JSONObject.NULL)
        ReleaseNotesStore.updateFromConfig(context, cleared)
        assertNull(ReleaseNotesStore.current(context))
        assertNull(ReleaseNotesStore.pendingToShow(context))
    }
}
