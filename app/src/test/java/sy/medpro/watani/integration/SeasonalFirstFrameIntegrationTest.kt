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

    @org.junit.After
    fun tearDown() {
        // This class seeds ACTIVE seasonal entries with stays up
        // to 600s. Left behind, a seed leaks into every later
        // MainActivity composition sharing the sandbox: the entry
        // owns the screen for its whole stay and waitForIdle
        // spins until it elapses (run 46872550076 — four classes
        // burned their 60s idle timeouts inside one exact 600s
        // window). clearLocalState now wipes the pack too; this
        // teardown is the second lock on the same door.
        IntegrationTestSupport.clearLocalState(context)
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
        // Not-early half: a 60s stay is still in force after the
        // composition settles — the default clock's bounded
        // auto-advance cannot burn through it (the same pattern
        // the 600s tap-skip case above relies on). The exact stay
        // arithmetic is pinned at the pure seam by
        // BrandIntroTimingIntegrationTest (stayFor returns the
        // configured duration verbatim).
        //
        // NEVER drive this composition's clock by hand here:
        // advanceTimeBy through the Lottie entry recomposes
        // thousands of software-rendered frames and hung the CI
        // unit step in three consecutive runs (46854868907,
        // 46859175140, 46863003242 — isolated by the bisect run
        // 46866894738, which completed the suite in normal time
        // with this class disabled). Only setContent / waitForIdle
        // / waitUntil / taps are used in this class.
        seedActiveEntry(durationMs = MID_STAY_MS)
        var done = false
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                BrandIntroScreen(onDone = { done = true })
            }
        }
        composeRule.waitForIdle()
        assertFalse("the entry must not finish before its configured duration", done)
    }

    @Test
    fun activeEntry_shortConfiguredDurationFinishesByItself() {
        // Self-finish half: with a 2.5s stay the entry completes
        // on its own under the normal test clock (bounded
        // auto-advance plus real-time polling) — no tap, and no
        // manual clock driving (see the warning above).
        seedActiveEntry(durationMs = SHORT_STAY_MS)
        var done = false
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                BrandIntroScreen(onDone = { done = true })
            }
        }
        composeRule.waitUntil(timeoutMillis = WAIT_MS) { done }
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
