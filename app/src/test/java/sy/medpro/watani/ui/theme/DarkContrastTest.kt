package sy.medpro.watani.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

/**
 * 1.2.62 night-mode repair — the student complaint «الوضع الليلي» traced
 * to brand/semantic INK colors reused as text on the dark maroon
 * surfaces: MaroonPrimary measured 1.36:1 on DarkMaroonSurface (WCAG AA
 * needs 4.5:1 for normal text), SuccessGreen 3.5:1, ErrorRed 3.2:1.
 * These tests pin the dark ink family to AA on every dark surface of
 * the scheme so the defect can never silently return.
 *
 * 1.2.67 night-palette rebuild — the surfaces themselves are now the
 * NEUTRAL CHARCOAL family (Material dark guidance: #121212 base,
 * lightness-stepped surfaces, brand colour as a limited lifted
 * accent). The token names (DarkMaroon*) are unchanged, so this whole
 * matrix re-verifies against the new values automatically; the two
 * tests below additionally pin (a) the countdown pairs behind the
 * doctor's «الوضع الليلي سيء» screenshot at explicit high contrast
 * and (b) the lifted dark primary at the WCAG UI floor.
 */
class DarkContrastTest {

    private fun luminance(c: Color): Double {
        fun channel(v: Float): Double {
            val s = v.toDouble()
            return if (s <= 0.04045) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(c.red) + 0.7152 * channel(c.green) + 0.0722 * channel(c.blue)
    }

    private fun contrast(a: Color, b: Color): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    private val darkSurfaces = listOf(
        DarkMaroonBackground, DarkMaroonSurface, DarkMaroonSurfaceVariant,
        MaroonDark, DarkFeaturedContainer
    )

    @Test
    fun brandInkDark_meetsAA_onEveryDarkSurface() {
        darkSurfaces.forEach { surface ->
            assertTrue(
                "BrandInkDark on $surface = ${contrast(BrandInkDark, surface)}",
                contrast(BrandInkDark, surface) >= 4.5
            )
        }
    }

    @Test
    fun semanticDarkInks_meetAA_onEveryDarkSurface() {
        listOf(SuccessInkDark, ErrorInkDark, WarningInkDark).forEach { ink ->
            darkSurfaces.forEach { surface ->
                assertTrue(
                    "$ink on $surface = ${contrast(ink, surface)}",
                    contrast(ink, surface) >= 4.5
                )
            }
        }
    }

    @Test
    fun schemeText_meetsAA_onDarkSurfaces() {
        // The dark ColorScheme's own on-colors, pinned as a regression net.
        assertTrue(contrast(TextOnDark, DarkMaroonBackground) >= 7.0)
        assertTrue(contrast(TextOnDark, DarkMaroonSurface) >= 7.0)
        assertTrue(contrast(Color(0xFFD8C7B8), DarkMaroonSurfaceVariant) >= 4.5)
    }

    @Test
    fun defectDocumentation_rawMaroonAsTextFailsAAonDarkSurface() {
        // The 1.2.62 defect itself: raw MaroonPrimary as text on the dark
        // surface is ~1.4:1. If a future palette change makes this pass,
        // brandInk() can be revisited — until then the sweep stands.
        assertTrue(contrast(MaroonPrimary, DarkMaroonSurface) < 2.0)
        assertTrue(contrast(SuccessGreen, DarkMaroonSurface) < 4.5)
        assertTrue(contrast(ErrorRed, DarkMaroonSurface) < 4.5)
    }

    @Test
    fun countdownPairs_meetExplicitHighContrast() {
        // The doctor's 1.2.67 screenshot defect, pinned shut: the
        // countdown digits are TextOnDark on DarkFeaturedContainer
        // (libGoldTint() in dark) and the card title is TextOnDark on
        // DarkMaroonSurface. The old maroon-on-maroon digits measured
        // 1.07:1; both pairs are now pinned at AAA level (>= 7:1).
        assertTrue(contrast(TextOnDark, DarkFeaturedContainer) >= 7.0)
        assertTrue(contrast(TextOnDark, DarkMaroonSurface) >= 7.0)
        assertTrue(contrast(TextOnDark, DarkMaroonBackground) >= 7.0)
    }

    @Test
    fun darkPrimaryLift_meetsUiContrastOnDarkSurfaces() {
        // Material dark guidance made numeric: the lifted burgundy
        // passes the WCAG UI-component floor (3:1) as a foreground on
        // every dark surface, and white button text on it passes AA.
        listOf(
            DarkMaroonBackground, DarkMaroonSurface,
            DarkMaroonSurfaceVariant, DarkFeaturedContainer
        ).forEach { surface ->
            assertTrue(
                "DarkPrimaryLift on $surface = ${contrast(DarkPrimaryLift, surface)}",
                contrast(DarkPrimaryLift, surface) >= 3.0
            )
        }
        assertTrue(contrast(Color.White, DarkPrimaryLift) >= 4.5)
    }

    @Test
    fun lightInks_stillMeetAA_onLightSurfaces() {
        // The light halves of the *Ink() helpers are the long-standing
        // values; pin them against the light surfaces they render on.
        assertTrue(contrast(MaroonPrimary, RoseSurface) >= 7.0)
        assertTrue(contrast(MaroonPrimary, RoseBackground) >= 7.0)
        assertTrue(contrast(SuccessGreen, RoseSurface) >= 4.5)
        assertTrue(contrast(ErrorRed, RoseSurface) >= 4.5)
    }
}
