package sy.medpro.watani.seasonal

import android.content.Context
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.core.view.WindowCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import sy.medpro.watani.data.SeasonalAppearance
import sy.medpro.watani.data.SeasonalEntry
import sy.medpro.watani.data.SeasonalPack
import sy.medpro.watani.data.SeasonalPackStore
import sy.medpro.watani.ui.theme.SeasonalCream
import sy.medpro.watani.ui.theme.ThemeMode
import sy.medpro.watani.ui.theme.WataniTheme
import sy.medpro.watani.ui.welcome.BrandIntroScreen
import java.io.File
import java.io.FileOutputStream

/**
 * Seasonal entry visual proof (Liberation Day fix round, 2 Dec
 * 2026): the v1 animations rendered broken on the doctor's real
 * device (maroon default intro showing through a transparent
 * canvas, cream solid stranded on the bottom-right quadrant)
 * while improvised PIL previews looked fine. From this round on,
 * seasonal artwork is only ever judged inside the real app: this
 * test seeds a local test pack through the production store
 * (SharedPreferences + the entry's own cache directory), composes
 * the production [BrandIntroScreen], lets the real lottie-compose
 * player run the animation to its settled final frame, and
 * screenshots it on the emulator.
 *
 * One shot also re-renders the BROKEN v1 file the doctor
 * photographed, as the diagnosis control: same screen, same
 * player, old file.
 *
 * Screenshots are pulled by scripts/run-seasonal-emulator-test.sh.
 */
@RunWith(AndroidJUnit4::class)
class SeasonalEntryProofTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun shoot(name: String) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        composeRule.waitForIdle()
        // Sweep a system ANR dialog off the display first (same
        // backstop as the dark/girl proofs).
        runCatching {
            val automation = instrumentation.uiAutomation
            for (window in automation.windows) {
                val root = window.root ?: continue
                val anrNodes = root.findAccessibilityNodeInfosByText("isn't responding")
                if (anrNodes.isNullOrEmpty()) continue
                val waitNode = root.findAccessibilityNodeInfosByText("Wait")
                    ?.firstOrNull()
                waitNode?.performAction(
                    android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK
                )
                Thread.sleep(900)
            }
        }
        Thread.sleep(600)
        val bitmap = instrumentation.uiAutomation.takeScreenshot()
        val dir = instrumentation.context.getExternalFilesDir(null)
            ?: instrumentation.targetContext.getExternalFilesDir(null)
        val target = File(dir, name)
        FileOutputStream(target).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        bitmap.recycle()
        android.util.Log.i(
            "ProofShoot",
            "wrote ${target.absolutePath} exists=${target.exists()} len=${target.length()}"
        )
    }

    /**
     * Seeds one test entry (window covering now) through the
     * production persistence shape — prefs name/key mirror
     * SeasonalPackStore's own constants — places the animation
     * bytes in the entry's cache directory, asserts the
     * production decision resolves Active, then composes the
     * real entry screen and lets the animation settle.
     */
    private fun seedEntry(assetName: String, greeting: String): SeasonalEntry {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val bytes = instrumentation.context.assets
            .open("seasonal/$assetName").readBytes()
        val now = System.currentTimeMillis()
        val entry = SeasonalEntry(
            animationUrl = "https://watani-content.pages.dev/seasonal/" +
                "liberation-2026/animations/$assetName",
            imageUrl = "",
            greetingText = greeting,
            startMs = now - 3_600_000L,
            endMs = now + 86_400_000L
        )
        val pack = SeasonalPack(enabled = true, entries = listOf(entry))
        context.getSharedPreferences("seasonal_pack", Context.MODE_PRIVATE)
            .edit()
            .putString("pack_json", pack.toJson().toString())
            .commit()
        val dir = File(File(context.filesDir, "seasonal"), entry.cacheKey())
        dir.mkdirs()
        File(dir, "anim.json").writeBytes(bytes)
        val appearance = SeasonalPackStore.appearance(context)
        assertTrue(
            "seeded pack must resolve Active, was $appearance",
            appearance is SeasonalAppearance.Active
        )
        return entry
    }

    /**
     * Composes the entry screen under the production window
     * contract: MainActivity calls enableEdgeToEdge(), so on a
     * real phone the entry window IS the full display and the
     * composition fills it edge to edge. The bare test activity
     * would inset the window behind the system bars and shrink
     * the composition sideways — a harness artifact, not what
     * the doctor's phone shows.
     */
    private fun composeEntry() {
        composeRule.runOnUiThread { composeRule.activity.enableEdgeToEdge() }
        composeRule.setContent { BrandIntroScreen(onDone = {}) }
        composeRule.waitForIdle()
    }

    private fun playEntry(assetName: String, greeting: String, settleMs: Long) {
        seedEntry(assetName, greeting)
        composeEntry()
        Thread.sleep(settleMs)
        composeRule.waitForIdle()
    }

    @Test
    fun v1Broken_diagnosisControl() {
        // The file the doctor photographed: 2.8s long; 4.5s of
        // settle leaves it parked on its final frame.
        playEntry("entry-main-v1-broken.json", "تشخيص — النسخة المكسورة", 4_500L)
        shoot("seasonal_0_v1_broken.png")
    }

    @Test
    fun mainDay_v2_settledFrame() {
        seedEntry("entry-main.json", "اليوم الوطني السوري — عيد التحرير")
        composeEntry()
        // Mid-flight check (logo in, slogan arriving) — sequence
        // sanity only; the deliverable is the settled frame.
        Thread.sleep(2_600L)
        shoot("seasonal_main_mid.png")
        // 4.5s animation + load margin: parked on the final,
        // fully-held frame.
        Thread.sleep(4_600L)
        composeRule.waitForIdle()
        shoot("seasonal_main.png")
    }

    @Test
    fun day5Wafa_v2_settledFrame() {
        playEntry("entry-day5-wafa.json", "يوم الوفاء", 7_200L)
        shoot("seasonal_day5.png")
    }

    @Test
    fun day6Dhikra_v2_settledFrame() {
        playEntry("entry-day6-dhikra.json", "يوم الذكرى", 7_200L)
        shoot("seasonal_day6.png")
    }

    @Test
    fun day7Nasr_v2_settledFrame() {
        playEntry("entry-day7-nasr.json", "يوم النصر", 7_200L)
        shoot("seasonal_day7.png")
    }

    @Test
    fun mainDay_v2_productionThemeRecomposition_barStaysCream() {
        // 1.2.70 S-BAR proof (the doctor's real-device bug the
        // 1.2.69 round missed): the cases above compose
        // BrandIntroScreen ALONE, but production wraps it in
        // WataniTheme from MainActivity — and the theme's
        // SideEffect re-applied the maroon status bar after
        // EVERY recomposition, stomping the intro's one-shot
        // cream DisposableEffect on a real device. This case
        // composes the FULL production wrapper, lets the entry
        // settle, then FORCES the theme to recompose twice
        // (mode flips LIGHT -> DARK -> LIGHT re-run its
        // SideEffect each time) while the entry is in force:
        // the bar must STILL be the pack cream with dark icons
        // at the shot — asserted on the window itself and
        // photographed for the eye check.
        seedEntry("entry-main.json", "اليوم الوطني السوري — عيد التحرير")
        composeRule.runOnUiThread { composeRule.activity.enableEdgeToEdge() }
        val mode = mutableStateOf(ThemeMode.LIGHT)
        composeRule.setContent {
            WataniTheme(mode = mode.value) {
                BrandIntroScreen(onDone = {})
            }
        }
        composeRule.waitForIdle()
        Thread.sleep(3_000L)
        composeRule.runOnUiThread { mode.value = ThemeMode.DARK }
        composeRule.waitForIdle()
        Thread.sleep(500L)
        composeRule.runOnUiThread { mode.value = ThemeMode.LIGHT }
        composeRule.waitForIdle()
        Thread.sleep(500L)
        var barArgb = 0
        var lightStatusBars = false
        composeRule.runOnUiThread {
            @Suppress("DEPRECATION")
            barArgb = composeRule.activity.window.statusBarColor
            lightStatusBars = WindowCompat.getInsetsController(
                composeRule.activity.window, composeRule.activity.window.decorView
            ).isAppearanceLightStatusBars
        }
        assertEquals(
            "status bar must stay the pack cream after theme recompositions",
            SeasonalCream.toArgb(), barArgb
        )
        assertTrue(
            "status bar icons must stay dark on the cream",
            lightStatusBars
        )
        shoot("seasonal_theme_recompose.png")
    }

    @Test
    fun mainDay_v2_tallAspect_creamImmersion() {
        // 1.2.69 immersion proof (the doctor's real-device
        // finding): his taller phone kept a maroon strip at the
        // top — the app-coloured status bar over a letterboxed
        // animation. The emulator's default 1080x2400 matches
        // the animation canvas ratio (9:20) exactly, so it can
        // never show that failure: resize the display TALLER
        // (1080x2640, 9:22) than the canvas, then the settled
        // entry must be cream edge to edge — cream status bar
        // with its icons included — with zero maroon visible.
        // The display size is reset in finally, whatever happens.
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.uiAutomation
            .executeShellCommand("wm size 1080x2640").close()
        try {
            Thread.sleep(1_500L)
            playEntry("entry-main.json", "اليوم الوطني السوري — عيد التحرير", 7_200L)
            shoot("seasonal_main_tall.png")
        } finally {
            instrumentation.uiAutomation
                .executeShellCommand("wm size reset").close()
            Thread.sleep(1_000L)
        }
    }
}
