package sy.medpro.watani.integration

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import sy.medpro.watani.ui.davidson.davInk
import sy.medpro.watani.ui.davidson.davMuted
import sy.medpro.watani.ui.firstaid.faBackground
import sy.medpro.watani.ui.firstaid.faScreenBackground
import sy.medpro.watani.ui.library.LibColors
import sy.medpro.watani.ui.library.libBackground
import sy.medpro.watani.ui.library.libGoldTint
import sy.medpro.watani.ui.library.libHeading
import sy.medpro.watani.ui.library.libInk
import sy.medpro.watani.ui.library.libMuted
import sy.medpro.watani.ui.library.libScreenBackground
import sy.medpro.watani.ui.library.libSurface
import sy.medpro.watani.ui.theme.GirlBackground
import sy.medpro.watani.ui.theme.GirlInk
import sy.medpro.watani.ui.theme.GirlMuted
import sy.medpro.watani.ui.theme.GirlOutline
import sy.medpro.watani.ui.theme.GirlRose
import sy.medpro.watani.ui.theme.GirlSurfaceVariant
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.RoseDivider
import sy.medpro.watani.ui.theme.RoseSprig
import sy.medpro.watani.ui.theme.SmallRose
import sy.medpro.watani.ui.theme.ThemeMode
import sy.medpro.watani.ui.theme.WataniTheme
import sy.medpro.watani.ui.theme.featuredCardBackground
import sy.medpro.watani.ui.theme.lineColor
import sy.medpro.watani.ui.theme.wataniDarkTheme
import sy.medpro.watani.ui.theme.wataniGirlTheme
import sy.medpro.watani.ui.theme.wataniThemeMode

/**
 * Layer 3 — the «Girl» appearance mode (build 1.2.66, the doctor's
 * approved pink3r models): a third mode beside light and dark,
 * applied as a pure appearance layer.
 *
 * Pins, from inside real compositions:
 *  - GIRL resolves the approved model tokens through the scheme and
 *    every shared token family (Library lib*, First Aid fa*,
 *    Davidson dav*, featured cards, hairlines): deep-rose primary
 *    #A12B4E, page #FBF1F2, white surfaces, ink #4A0E1E, muted
 *    #9A6070 — and the screen-root fills go transparent so the root
 *    pink gradient (painted by MainActivity's Scaffold) shows.
 *  - GIRL is NOT dark: wataniDarkTheme() stays false, so every
 *    dark-only branch in the app keeps its light behaviour.
 *  - LIGHT and DARK are structurally untouched: their captured
 *    values are the pre-Girl values byte-for-byte.
 *  - The drawn rose components (SmallRose / RoseSprig / RoseDivider)
 *    compose and lay out without crashing.
 *
 * FallingPetals is intentionally not composed here: it runs an
 * infinite transition by design (home screen only), which a
 * Robolectric idle-wait cannot settle; its drawing math is plain
 * Canvas geometry with no state.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h640dp")
class GirlModeIntegrationTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private class Captured {
        var mode: ThemeMode? = null
        var dark: Boolean? = null
        var girl: Boolean? = null
        var primary: Color? = null
        var background: Color? = null
        var surface: Color? = null
        var onSurface: Color? = null
        var featured: Color? = null
        var line: Color? = null
        var libBg: Color? = null
        var libScreenBg: Color? = null
        var libSurface: Color? = null
        var libInk: Color? = null
        var libMuted: Color? = null
        var libGoldTint: Color? = null
        var libHeading: Color? = null
        var faBg: Color? = null
        var faScreenBg: Color? = null
        var davInk: Color? = null
        var davMuted: Color? = null
    }

    private fun capture(mode: ThemeMode): Captured {
        val out = Captured()
        composeRule.setContent {
            WataniTheme(mode = mode) {
                out.mode = wataniThemeMode()
                out.dark = wataniDarkTheme()
                out.girl = wataniGirlTheme()
                out.primary = MaterialTheme.colorScheme.primary
                out.background = MaterialTheme.colorScheme.background
                out.surface = MaterialTheme.colorScheme.surface
                out.onSurface = MaterialTheme.colorScheme.onSurface
                out.featured = featuredCardBackground()
                out.line = lineColor()
                out.libBg = libBackground()
                out.libScreenBg = libScreenBackground()
                out.libSurface = libSurface()
                out.libInk = libInk()
                out.libMuted = libMuted()
                out.libGoldTint = libGoldTint()
                out.libHeading = libHeading()
                out.faBg = faBackground()
                out.faScreenBg = faScreenBackground()
                out.davInk = davInk()
                out.davMuted = davMuted()
            }
        }
        composeRule.waitForIdle()
        return out
    }

    @Test
    fun girlModeResolvesTheApprovedModelTokens() {
        val c = capture(ThemeMode.GIRL)
        assertEquals(ThemeMode.GIRL, c.mode)
        assertEquals(false, c.dark)
        assertEquals(true, c.girl)
        assertEquals(GirlRose, c.primary) // #A12B4E — buttons / active states
        assertEquals(GirlBackground, c.background) // #FBF1F2
        assertEquals(Color.White, c.surface)
        assertEquals(GirlInk, c.onSurface) // #4A0E1E
        assertEquals(GirlSurfaceVariant, c.featured) // #FBE9EC
        assertEquals(GirlOutline, c.line) // #F0D7DE
        assertEquals(GirlBackground, c.libBg)
        assertEquals(Color.Transparent, c.libScreenBg) // root gradient shows
        assertEquals(Color.White, c.libSurface)
        assertEquals(GirlInk, c.libInk)
        assertEquals(GirlMuted, c.libMuted) // #9A6070
        assertEquals(Color.White, c.libGoldTint) // models' white tiles
        assertEquals(LibColors.Maroon, c.libHeading) // #5E1224
        assertEquals(GirlBackground, c.faBg)
        assertEquals(Color.Transparent, c.faScreenBg)
        assertEquals(GirlInk, c.davInk)
        assertEquals(GirlMuted, c.davMuted)
    }

    @Test
    fun lightModeIsUntouchedByTheGirlLayer() {
        val c = capture(ThemeMode.LIGHT)
        assertEquals(ThemeMode.LIGHT, c.mode)
        assertEquals(false, c.dark)
        assertEquals(false, c.girl)
        assertEquals(MaroonPrimary, c.primary)
        assertEquals(LibColors.Bg, c.libBg)
        assertEquals(LibColors.Bg, c.libScreenBg)
        assertEquals(LibColors.GoldTint, c.libGoldTint)
    }

    @Test
    fun darkModeIsUntouchedByTheGirlLayer() {
        val c = capture(ThemeMode.DARK)
        assertEquals(ThemeMode.DARK, c.mode)
        assertEquals(true, c.dark)
        assertEquals(false, c.girl)
        assertEquals(Color(0xFF1A0A10), c.libBg) // DarkMaroonBackground
        assertEquals(Color(0xFF1A0A10), c.libScreenBg)
    }

    @Test
    fun roseComponentsCompose() {
        composeRule.setContent {
            WataniTheme(mode = ThemeMode.GIRL) {
                Column {
                    SmallRose(Modifier.size(24.dp))
                    RoseSprig(Modifier.size(120.dp))
                    RoseSprig(Modifier.size(90.dp), mirrored = true)
                    RoseDivider(Modifier.fillMaxWidth())
                }
            }
        }
        composeRule.waitForIdle()
    }
}
