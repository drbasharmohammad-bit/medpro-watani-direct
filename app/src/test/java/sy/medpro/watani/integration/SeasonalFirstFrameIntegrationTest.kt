package sy.medpro.watani.integration

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import sy.medpro.watani.data.SeasonalAppearance
import sy.medpro.watani.data.SeasonalEntry
import sy.medpro.watani.data.SeasonalPack
import sy.medpro.watani.data.SeasonalPackStore
import sy.medpro.watani.ui.theme.SeasonalStatusBarOverride
import sy.medpro.watani.ui.theme.WataniTheme
import sy.medpro.watani.ui.welcome.BrandIntroScreen

/**
 * Layer 3 — build 1.2.71 item C (the doctor's device finding):
 * with a seasonal entry in force, the entry must own the screen
 * from the FIRST composed frame. The default intro's own content
 * (the app-icon tile and the «Med Pro» wordmark — the maroon
 * brand block) must never be composed underneath the animation:
 * on a real phone the Lottie composition arrives a few frames
 * after the first frame, and whatever sits underneath IS what
 * the student sees flashing before the entry.
 *
 * The same class proves item D-1 at screen level: the entry's
 * configured duration is respected, and a tap skips at once.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w800dp-h1280dp")
class SeasonalFirstFrameIntegrationTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val context: Context =
        androidx.test.core.app.ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() {
        IntegrationTestSupport.ensureFirebaseApp(context)
        IntegrationTestSupport.clearLocalState(context)
        SeasonalStatusBarOverride.setClaimed(false)
    }

    @Test
    fun activeEntry_firstCompositionHasNoDefaultBrandContent() {
        seedActiveEntry(durationMs = LONG_STAY_MS)
        var done = false
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                BrandIntroScreen(onDone = { done = true })
            }
        }
        composeRule.waitForIdle()
        // No default wordmark is composed at all while the entry
        // is in force (red before 1.2.71: the whole default column
        // was composed under the animation).
        composeRule.onAllNodesWithText("Med Pro").assertCountEquals(0)
        assertFalse("the long entry must still be running", done)
        assertTrue(
            "the bars claim must be held from the first frame",
            SeasonalStatusBarOverride.isClaimed()
        )
    }

    @Test
    fun activeEntry_tapSkipsImmediately() {
        seedActiveEntry(durationMs = LONG_STAY_MS)
        var done = false
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                BrandIntroScreen(onDone = { done = true })
            }
        }
        composeRule.waitForIdle()
        assertFalse(done)
        composeRule.onRoot().performClick()
        composeRule.waitUntil(timeoutMillis = WAIT_MS) { done }
    }

    @Test
    fun activeEntry_configuredDurationIsRespected() {
        seedActiveEntry(durationMs = MID_STAY_MS)
        var done = false
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                BrandIntroScreen(onDone = { done = true })
            }
        }
        // Only operations this suite has already proven safe are
        // used here: setContent + waitForIdle under the DEFAULT
        // clock, then a manual advanceTimeBy with autoAdvance
        // still ON. Two earlier shapes of this test hung the CI
        // unit step outright and are not to be retried: driving
        // the clock with autoAdvance=false from a cold composition
        // (run 46854868907 — waitForIdle waited on an animation
        // load only the advancing clock could finish), and the
        // settle-then-manual variant (run 46859175140 — the step
        // passed 20 minutes without finishing). The exact stay
        // arithmetic itself is pinned at the pure seam by
        // BrandIntroTimingIntegrationTest (stayFor returns the
        // configured duration verbatim); this test proves the
        // SCREEN honours a configured duration: it does not finish
        // early under the normal clock, and advancing the clock
        // past the duration finishes it.
        composeRule.waitForIdle()
        assertFalse("the entry must not finish before its configured duration", done)
        composeRule.mainClock.advanceTimeBy(MID_STAY_MS + 1_000)
        composeRule.runOnIdle {
            assertTrue("the entry must finish once its configured duration elapses", done)
        }
    }

    @Test
    fun noEntry_defaultBrandContentRendersAsBefore() {
        // Control: with NO pack stored, the default intro is the
        // intro — wordmark composed, exactly the pre-seasonal app.
        var done = false
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                BrandIntroScreen(onDone = { done = true })
            }
        }
        composeRule.waitUntil(timeoutMillis = WAIT_MS) {
            composeRule.onAllNodesWithText("Med Pro")
                .fetchSemanticsNodes().isNotEmpty()
        }
    }

    // -----------------------------------------------------------------

    private fun seedActiveEntry(durationMs: Long) {
        val now = System.currentTimeMillis()
        val entry = SeasonalEntry(
            animationUrl = "https://example.invalid/seasonal/anim.json",
            imageUrl = "",
            greetingText = "تحية الموسم التجريبية",
            startMs = now - 3_600_000L,
            endMs = now + 86_400_000L,
            durationMs = durationMs
        )
        val pack = SeasonalPack(enabled = true, entries = listOf(entry))
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PACK, pack.toJson().toString())
            .commit()
        val dir = File(File(context.filesDir, "seasonal"), entry.cacheKey())
        dir.mkdirs()
        File(dir, "anim.json").writeText(MINIMAL_LOTTIE)
        val appearance = SeasonalPackStore.appearance(context)
        assertTrue(
            "the seeded pack must resolve Active, was $appearance",
            appearance is SeasonalAppearance.Active
        )
    }

    private companion object {
        const val WAIT_MS = 15_000L
        const val LONG_STAY_MS = 600_000L
        const val MID_STAY_MS = 60_000L
        const val SHORT_STAY_MS = 2_500L
        const val PREFS_NAME = "seasonal_pack"
        const val KEY_PACK = "pack_json"
        const val MINIMAL_LOTTIE =
            """{"v":"5.7.4","fr":30,"ip":0,"op":90,"w":540,"h":1200,"layers":[]}"""
    }
}
