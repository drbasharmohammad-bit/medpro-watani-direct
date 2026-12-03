package sy.medpro.watani.integration

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import sy.medpro.watani.ui.davidson.davInk
import sy.medpro.watani.ui.davidson.davMuted
import sy.medpro.watani.ui.firstaid.faBackground
import sy.medpro.watani.ui.firstaid.faReadingBackground
import sy.medpro.watani.ui.firstaid.faScreenBackground
import sy.medpro.watani.ui.library.LibColors
import sy.medpro.watani.ui.library.libBackground
import sy.medpro.watani.ui.library.libGoldTint
import sy.medpro.watani.ui.library.libHeading
import sy.medpro.watani.ui.library.libInk
import sy.medpro.watani.ui.library.libMuted
import sy.medpro.watani.ui.library.libReadingBackground
import sy.medpro.watani.ui.library.libScreenBackground
import sy.medpro.watani.ui.library.libSurface
import sy.medpro.watani.ui.SlimMainBar
import sy.medpro.watani.ui.theme.CELEBRATION_DURATION_MS
import sy.medpro.watani.ui.theme.CELEBRATION_PETAL_COUNT
import sy.medpro.watani.ui.theme.GirlBackground
import sy.medpro.watani.ui.theme.GirlBarGlass
import sy.medpro.watani.ui.theme.GirlCelebrationPetals
import sy.medpro.watani.ui.theme.GirlGoalMilestones
import sy.medpro.watani.ui.theme.GirlSoftText
import sy.medpro.watani.ui.theme.GirlOutline
import sy.medpro.watani.ui.theme.GirlAccent
import sy.medpro.watani.ui.theme.GirlCardSurface
import sy.medpro.watani.ui.theme.GirlPaper
import sy.medpro.watani.ui.theme.girlGoalMilestoneReached
import sy.medpro.watani.ui.theme.studySurface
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

    companion object {
        /**
         * Wave-5 (run 47087267984): this class had NO idling policy
         * — it ran under Espresso's 60-second default while four
         * sibling classes carried the only copies of the 3-minute
         * policy, and it still failed attempt 1 with AppNotIdle.
         * Source-verified: nothing composed here can animate
         * perpetually (FallingPetals is deliberately NOT composed
         * — see the class doc; GirlCelebrationPetals is composed
         * only with trigger = false and is a single finite pass in
         * RoseArt.kt), so the failure is the idle wait starving
         * under runner load, not a screen mechanism. Install the
         * ONE shared policy (IntegrationTestSupport).
         */
        @JvmStatic
        @org.junit.BeforeClass
        fun raiseIdlingTimeouts() {
            IntegrationTestSupport.raiseIdlingTimeouts()
        }
    }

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
        var study: Color? = null
        var libRead: Color? = null
        var faRead: Color? = null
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
                out.study = studySurface()
                out.libRead = libReadingBackground()
                out.faRead = faReadingBackground()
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
        assertEquals(GirlAccent, c.primary) // #A4133C — the single interactive accent (research spec)
        assertEquals(GirlBackground, c.background) // #FBF1F2
        assertEquals(Color.White, c.surface)
        assertEquals(MaroonPrimary, c.onSurface) // #5E1224 — AAA primary text (research spec)
        assertEquals(GirlSurfaceVariant, c.featured) // #FBE9EC
        assertEquals(GirlOutline, c.line) // #F0D7DE
        assertEquals(GirlBackground, c.libBg)
        assertEquals(Color.Transparent, c.libScreenBg) // root gradient shows
        assertEquals(Color.White, c.libSurface)
        assertEquals(LibColors.Maroon, c.libInk)
        assertEquals(GirlSoftText, c.libMuted) // #7A4453 — spec secondary text
        assertEquals(GirlCardSurface, c.libGoldTint) // #FDF3F5 — spec card colour
        assertEquals(LibColors.Maroon, c.libHeading) // #5E1224
        assertEquals(GirlBackground, c.faBg)
        assertEquals(Color.Transparent, c.faScreenBg)
        assertEquals(MaroonPrimary, c.davInk)
        assertEquals(GirlSoftText, c.davMuted)
        // Research spec: study/reading surfaces are the flat
        // paper pink #FBEBEF in Girl mode.
        assertEquals(GirlPaper, c.study)
        assertEquals(GirlPaper, c.libRead)
        assertEquals(GirlPaper, c.faRead)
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
        assertEquals(c.background, c.study)
        assertEquals(LibColors.Bg, c.libRead)
        assertEquals(c.faBg, c.faRead)
    }

    // 1.2.67 note: the DARK values pinned here are the new neutral
    // charcoal palette (#121212 family) — the Girl layer still does
    // not touch them; the palette itself was rebuilt by the doctor's
    // direct night-mode order in 1.2.67.
    @Test
    fun darkModeIsUntouchedByTheGirlLayer() {
        val c = capture(ThemeMode.DARK)
        assertEquals(ThemeMode.DARK, c.mode)
        assertEquals(true, c.dark)
        assertEquals(false, c.girl)
        assertEquals(Color(0xFF121212), c.libBg) // DarkMaroonBackground
        assertEquals(Color(0xFF121212), c.libScreenBg)
        assertEquals(c.background, c.study)
        assertEquals(c.libBg, c.libRead)
        assertEquals(c.faBg, c.faRead)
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

    // ── 1.2.67 Girl bars/touches package ────────────────────────────
    // The doctor's device verdict on 1.2.66 was that the two bars
    // carried none of the mode's identity. The package: both bars
    // wear one translucent pink glass, the header gains a gold-pink
    // hairline, the selected tab gains a capsule + rose, badges go
    // deep-rose, the ripple and transitions soften, the goal ring
    // gains milestone roses, and bounded one-shot petals celebrate
    // completions on RESULT surfaces only. These pins hold the
    // shared tokens and the structural bounds; the placements
    // themselves live in SlimBars / MainActivity / the goal card /
    // the result surfaces and are appearance-only.

    @Test
    fun girlBarGlass_isOneTranslucentPinkGlassForBothBars() {
        // The exact shared token (gradient top pink, 90% alpha).
        assertEquals(Color(0xE6FBDCE6), GirlBarGlass)
        assertEquals(0.9f, GirlBarGlass.alpha, 0.01f)
        // A pink, not a red and not a neutral: red > blue > green.
        assertTrue(GirlBarGlass.red > GirlBarGlass.blue)
        assertTrue(GirlBarGlass.blue > GirlBarGlass.green)
        // Translucent (glass over content), never an opaque slab.
        assertTrue(GirlBarGlass.alpha < 1f)
    }

    @Test
    fun girlTopBar_composesInGirlMode() {
        composeRule.setContent {
            WataniTheme(mode = ThemeMode.GIRL) {
                SlimMainBar(title = "Med Pro", onMenuClick = {})
            }
        }
        composeRule.onNodeWithText("Med Pro").assertIsDisplayed()
    }

    @Test
    fun girlTopBar_composesInLightMode() {
        composeRule.setContent {
            WataniTheme(mode = ThemeMode.LIGHT) {
                SlimMainBar(title = "Med Pro", onMenuClick = {})
            }
        }
        composeRule.onNodeWithText("Med Pro").assertIsDisplayed()
    }

    @Test
    fun celebrationBounds_areTheResearchLimits() {
        // A short one-shot burst: few petals, seconds not loops.
        assertEquals(10, CELEBRATION_PETAL_COUNT)
        assertTrue(CELEBRATION_PETAL_COUNT <= 12)
        assertEquals(2400, CELEBRATION_DURATION_MS)
        assertTrue(CELEBRATION_DURATION_MS in 1500..3000)
    }

    @Test
    fun celebrationPetals_idleTriggerComposesAndStaysSilent() {
        composeRule.setContent {
            WataniTheme(mode = ThemeMode.GIRL) {
                Column {
                    GirlCelebrationPetals(trigger = false, modifier = Modifier.size(120.dp))
                    androidx.compose.material3.Text("نتيجة الجلسة")
                }
            }
        }
        composeRule.onNodeWithText("نتيجة الجلسة").assertIsDisplayed()
    }

    @Test
    fun girlGoalMilestones_areTheFourQuarters_withHonestReachedLogic() {
        assertEquals(listOf(0.25f, 0.5f, 0.75f, 1f), GirlGoalMilestones)
        assertTrue(girlGoalMilestoneReached(0.25f, 0.25f))
        assertTrue(girlGoalMilestoneReached(0.5f, 0.5f))
        assertTrue(girlGoalMilestoneReached(1f, 1f))
        assertTrue(!girlGoalMilestoneReached(0.24f, 0.25f))
        assertTrue(!girlGoalMilestoneReached(0.99f, 1f))
        assertTrue(!girlGoalMilestoneReached(0f, 0.25f))
    }
}
