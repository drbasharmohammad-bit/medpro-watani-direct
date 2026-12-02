package sy.medpro.watani.proofs1271

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.io.FileOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import sy.medpro.watani.data.LauncherIconSwitcher
import sy.medpro.watani.data.ReleaseNotes
import sy.medpro.watani.data.SeasonalAppearance
import sy.medpro.watani.data.SeasonalEntry
import sy.medpro.watani.data.SeasonalPack
import sy.medpro.watani.data.SeasonalPackStore
import sy.medpro.watani.ui.theme.WataniTheme
import sy.medpro.watani.ui.welcome.BrandIntroScreen
import sy.medpro.watani.ui.whatsnew.WhatsNewScreen

/**
 * Build 1.2.71 — item D visual proofs on the real app (emulator),
 * one per item, each judged by eye from its screenshot:
 *
 *  - C/D-1 the seasonal entry's frame sequence: an early frame, a
 *    mid-animation frame and a settled frame of the REAL
 *    Liberation entry playing in the production BrandIntroScreen.
 *    The early frame is the item-C evidence at composition level:
 *    cream entry from the first frames, no maroon brand content
 *    underneath (asserted in semantics too).
 *  - D-2 the seasonal launcher icon: a stored pack whose active
 *    entry opted in (`iconSeasonal: true`) is applied through the
 *    production switcher; the PackageManager states are asserted
 *    and the LAUNCHER itself is screenshotted in both states.
 *  - Heroes (1.2.71): an entry naming iconVariant "winter"
 *    enables exactly the winter hero alias through the same
 *    production switcher (launcher screenshotted), and
 *    withdrawing the variant restores the official default icon.
 *  - D-4 «شو الجديد» with panel-shaped content rendered by the
 *    production screen.
 *
 * (D-3 Girl touches are proven by GirlPaletteProofTest in the
 * emulator-girl job; D-5 by AnnouncementCenterProofTest, which
 * the same CI job runs.)
 */
@RunWith(AndroidJUnit4::class)
class Release1271ProofTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun shoot(name: String) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        composeRule.waitForIdle()
        Thread.sleep(300)
        val bitmap = instrumentation.uiAutomation.takeScreenshot()
        val dir = instrumentation.targetContext.getExternalFilesDir(null)
            ?: instrumentation.context.getExternalFilesDir(null)
        val target = File(dir, name)
        FileOutputStream(target).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        bitmap.recycle()
    }

    private fun seedEntry(
        iconSeasonal: Boolean,
        durationMs: Long,
        iconVariant: String? = null
    ): SeasonalEntry {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val bytes = instrumentation.context.assets
            .open("seasonal/entry-main.json").readBytes()
        val now = System.currentTimeMillis()
        val entry = SeasonalEntry(
            animationUrl = "https://watani-content.pages.dev/seasonal/" +
                "liberation-2026/animations/entry-main.json",
            imageUrl = "",
            greetingText = "استعدناها.. ونبنيها معاً",
            startMs = now - 3_600_000L,
            endMs = now + 86_400_000L,
            durationMs = durationMs,
            iconSeasonal = iconSeasonal,
            iconVariant = iconVariant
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

    @Test
    fun seasonalEntry_frameSequence() {
        seedEntry(iconSeasonal = false, durationMs = LONG_STAY_MS)
        composeRule.runOnUiThread { composeRule.activity.enableEdgeToEdge() }
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                BrandIntroScreen(onDone = {})
            }
        }
        // Item C at composition level: no default brand wordmark
        // exists while the entry is in force.
        composeRule.onAllNodesWithText("Med Pro").assertCountEquals(0)
        Thread.sleep(150)
        shoot("entry_frame_early.png")
        Thread.sleep(900)
        shoot("entry_frame_mid.png")
        Thread.sleep(1_800)
        shoot("entry_frame_settled.png")
    }

    @Test
    fun whatsNew_panelContentRenders() {
        val notes = ReleaseNotes(
            buildCode = 74345,
            title = "شو الجديد",
            notes = listOf(
                "إجاباتك في البنوك تُحفظ الآن: اخرج وارجع متى شئت وتكمل من حيث وقفت.",
                "زر إعادة تعيين وزر خلط الأسئلة داخل كل اختبار.",
                "محاكاة الامتحان صارت أسرع وتسحب من كل المواد فعليًا."
            )
        )
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                WhatsNewScreen(notes = notes, onDismiss = {})
            }
        }
        composeRule.onNodeWithText("جديد هذا الإصدار").assertExists()
        composeRule.onNodeWithText("إجاباتك في البنوك تُحفظ الآن", substring = true)
            .assertExists()
        shoot("whats_new.png")
    }

    @Test
    fun launcherIcon_seasonalAppliesAndRestores() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val pm = context.packageManager
        val pkg = context.packageName
        val seasonalName = ComponentName(pkg, LauncherIconSwitcher.ALIAS_SEASONAL)
        val defaultName = ComponentName(pkg, LauncherIconSwitcher.ALIAS_DEFAULT)

        // Opt-in entry in force → the production switcher enables
        // the seasonal alias and disables the default one.
        seedEntry(iconSeasonal = true, durationMs = LONG_STAY_MS)
        LauncherIconSwitcher.applyFromStoredPack(context)
        assertEquals(
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            pm.getComponentEnabledSetting(seasonalName)
        )
        assertEquals(
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            pm.getComponentEnabledSetting(defaultName)
        )
        shootAppInfo("launcher_seasonal.png")

        // The same pack without the opt-in → the fixed official
        // icon is restored, byte-untouched as always.
        seedEntry(iconSeasonal = false, durationMs = LONG_STAY_MS)
        LauncherIconSwitcher.applyFromStoredPack(context)
        assertEquals(
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            pm.getComponentEnabledSetting(seasonalName)
        )
        assertEquals(
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            pm.getComponentEnabledSetting(defaultName)
        )
        shootAppInfo("launcher_default.png")
    }

    @Test
    fun launcherIcon_heroWinterAppliesAndRestores() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val pm = context.packageManager
        val pkg = context.packageName
        val winterName = ComponentName(pkg, sy.medpro.watani.data.HeroIcons.aliasFor("winter"))
        val girlName = ComponentName(pkg, sy.medpro.watani.data.HeroIcons.aliasFor("girl"))
        val seasonalName = ComponentName(pkg, LauncherIconSwitcher.ALIAS_SEASONAL)
        val defaultName = ComponentName(pkg, LauncherIconSwitcher.ALIAS_DEFAULT)

        // The in-force entry names the winter hero → exactly that
        // alias is enabled; default, seasonal and every other hero
        // are disabled.
        seedEntry(iconSeasonal = false, durationMs = LONG_STAY_MS, iconVariant = "winter")
        LauncherIconSwitcher.applyFromStoredPack(context)
        assertEquals(
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            pm.getComponentEnabledSetting(winterName)
        )
        assertEquals(
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            pm.getComponentEnabledSetting(defaultName)
        )
        assertEquals(
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            pm.getComponentEnabledSetting(seasonalName)
        )
        assertEquals(
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            pm.getComponentEnabledSetting(girlName)
        )
        shootAppInfo("launcher_hero_winter.png")

        // The variant is withdrawn → the fixed official icon is
        // restored, the winter alias disabled.
        seedEntry(iconSeasonal = false, durationMs = LONG_STAY_MS, iconVariant = null)
        LauncherIconSwitcher.applyFromStoredPack(context)
        assertEquals(
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            pm.getComponentEnabledSetting(defaultName)
        )
        assertEquals(
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            pm.getComponentEnabledSetting(winterName)
        )
        shootAppInfo("launcher_hero_default.png")
    }

    /**
     * Item C, the frame-by-frame cold-start proof (the doctor's
     * device complaint): the app process is killed and relaunched
     * through the SAME intent the launcher uses, with the real
     * Liberation entry in force, and the screen is photographed
     * every ~0.4s across the splash → entry transition. Every app
     * frame must be the cream entry — never the maroon launch
     * background, never the default brand screen. (The shell
     * screenrecord attempt at this lost its surface and produced
     * black frames; the in-test UiAutomation screenshots are the
     * composited screen itself, the same mechanism as the entry
     * frames above.)
     */
    @Test
    fun coldStart_entryOwnsTheFirstFrames() {
        seedEntry(iconSeasonal = false, durationMs = LONG_STAY_MS)
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val pkg = context.packageName
        runCatching {
            instrumentation.uiAutomation
                .executeShellCommand("am force-stop $pkg").close()
        }
        Thread.sleep(600)
        val intent = context.packageManager.getLaunchIntentForPackage(pkg)
            ?.addFlags(
                android.content.Intent.FLAG_ACTIVITY_NEW_TASK or
                    android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK
            )
        assertTrue("the launcher intent must resolve", intent != null)
        context.startActivity(intent)
        for (i in 0..7) {
            Thread.sleep(400)
            shoot("coldstart_frame_$i.png")
        }
        runCatching {
            instrumentation.uiAutomation
                .executeShellCommand("am force-stop $pkg").close()
        }
    }

    /** Screenshots the system's App-info screen for this package:
     * its header shows the CURRENTLY RESOLVED launcher icon (the
     * one the enabled alias points at) — deterministic, unlike
     * the Pixel launcher's rotating suggestion slot, which is
     * what the home-screen shots kept catching. */
    private fun shootAppInfo(name: String) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        runCatching {
            instrumentation.uiAutomation.executeShellCommand(
                "am start -a android.settings.APPLICATION_DETAILS_SETTINGS " +
                    "-d package:sy.medpro.watani"
            ).close()
        }
        Thread.sleep(3_000)
        shoot(name)
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_HOME)
        Thread.sleep(800)
    }

    private companion object {
        const val LONG_STAY_MS = 600_000L
    }
}
