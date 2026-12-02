package sy.medpro.watani.integration

import android.content.Context
import android.graphics.drawable.ColorDrawable
import androidx.compose.ui.graphics.toArgb
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import sy.medpro.watani.MainActivity
import sy.medpro.watani.data.SeasonalAppearance
import sy.medpro.watani.data.SeasonalEntry
import sy.medpro.watani.data.SeasonalPack
import sy.medpro.watani.data.SeasonalPackStore
import sy.medpro.watani.ui.theme.SeasonalCream

/**
 * Layer 3 — build 1.2.71 item C, the window half of the root fix.
 *
 * Before MainActivity composes anything, the window itself shows
 * the launch theme's background — maroon (#2D1015 with the logo
 * tile). With a seasonal entry in force, MainActivity must
 * repaint the WINDOW background to the pack cream in onCreate,
 * before setContent: the pre-composition frames then belong to
 * the entry, and no maroon frame precedes it. With no entry in
 * force the launch background stays exactly as shipped.
 *
 * The activity is launched inside the test body (after seeding)
 * so the seed is in place before onCreate reads it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w800dp-h1280dp")
class SeasonalWindowBackgroundIntegrationTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() {
        IntegrationTestSupport.ensureFirebaseApp(context)
        IntegrationTestSupport.clearLocalState(context)
    }

    @Test
    fun activeEntry_windowBackgroundIsCreamBeforeFirstFrame() {
        seedActiveEntry()
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val background = windowBackground(activity)
                assertTrue(
                    "with an entry in force the window background must be the " +
                        "pack cream from onCreate, was $background",
                    background is ColorDrawable
                )
                assertEquals(
                    SeasonalCream.toArgb(),
                    (background as ColorDrawable).color
                )
            }
        }
    }

    @Test
    fun noEntry_windowBackgroundStaysTheLaunchArtwork() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                assertTrue(
                    "with no entry the launch background must be untouched",
                    windowBackground(activity) !is ColorDrawable
                )
            }
        }
    }

    /**
     * The platform exposes no public getter for the window
     * background (it is write-only: setBackgroundDrawable).
     * Robolectric's ShadowWindow tracks it, so the test reads it
     * through the shadow — reflectively, so a Robolectric version
     * without the accessor fails the assertion (null) instead of
     * breaking compilation.
     */
    private fun windowBackground(activity: android.app.Activity): android.graphics.drawable.Drawable? =
        try {
            val shadow = org.robolectric.Shadows.shadowOf(activity.window)
            val getter = shadow.javaClass.getMethod("getBackgroundDrawable")
            getter.invoke(shadow) as? android.graphics.drawable.Drawable
        } catch (_: Exception) {
            null
        }

    private fun seedActiveEntry() {
        val now = System.currentTimeMillis()
        val entry = SeasonalEntry(
            animationUrl = "https://example.invalid/seasonal/anim.json",
            imageUrl = "",
            greetingText = "تحية الموسم التجريبية",
            startMs = now - 3_600_000L,
            endMs = now + 86_400_000L,
            durationMs = 600_000L
        )
        val pack = SeasonalPack(enabled = true, entries = listOf(entry))
        context.getSharedPreferences("seasonal_pack", Context.MODE_PRIVATE)
            .edit()
            .putString("pack_json", pack.toJson().toString())
            .commit()
        val dir = File(File(context.filesDir, "seasonal"), entry.cacheKey())
        dir.mkdirs()
        File(dir, "anim.json").writeText(MINIMAL_LOTTIE)
        assertTrue(
            SeasonalPackStore.appearance(context) is SeasonalAppearance.Active
        )
    }

    private companion object {
        const val MINIMAL_LOTTIE =
            """{"v":"5.7.4","fr":30,"ip":0,"op":90,"w":540,"h":1200,"layers":[]}"""
    }
}
