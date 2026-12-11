package sy.medpro.watani.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

/**
 * Unit — «الحبر الإلكتروني» (1.2.83): طبقة فوق الثيم المحفوظ لا
 * بديل عنه. التفعيل لا يمسّ الثيم السابق، والإطفاء يرجع إليه
 * كما كان (فاتح/ليلي/بناتي)، والفلتر يهدّئ الألوان باستيل
 * دافئًا دون محوها: الأخضر يبقى أخضر باهتًا والذهبي باهتًا،
 * والبياض يصير ورقيًا دافئًا لا ساطعًا.
 */
class EinkModeTest {

    @Test
    fun toggleKeepsPreviousThemeForEveryMode() {
        for (mode in ThemeMode.values()) {
            val (on, keptOn) = toggleEink(einkEnabled = false, themeMode = mode)
            assertTrue(on)
            assertEquals(mode, keptOn)
            val (off, keptOff) = toggleEink(einkEnabled = true, themeMode = keptOn)
            assertFalse(off)
            assertEquals(mode, keptOff)
        }
    }

    @Test
    fun einkCoversDarkAndGirlVisuallyWithoutTouchingSavedMode() {
        for (mode in ThemeMode.values()) {
            val covered = resolveEinkAppearance(einkEnabled = true, themeMode = mode)
            assertFalse(covered.effectiveDark)
            assertFalse(covered.effectiveGirl)
            assertEquals(mode, covered.themeMode)
        }
    }

    @Test
    fun disablingReturnsExactlyToSavedTheme() {
        assertFalse(resolveEinkAppearance(false, ThemeMode.LIGHT).effectiveDark)
        assertFalse(resolveEinkAppearance(false, ThemeMode.LIGHT).effectiveGirl)
        assertTrue(resolveEinkAppearance(false, ThemeMode.DARK).effectiveDark)
        assertFalse(resolveEinkAppearance(false, ThemeMode.DARK).effectiveGirl)
        assertFalse(resolveEinkAppearance(false, ThemeMode.GIRL).effectiveDark)
        assertTrue(resolveEinkAppearance(false, ThemeMode.GIRL).effectiveGirl)
    }

    @Test
    fun prefKeyIsStable() {
        assertEquals("eink_mode_enabled", EINK_PREF_KEY)
        assertEquals("الحبر الإلكتروني", EINK_TITLE)
    }

    @Test
    fun whiteBecomesWarmPaperNotBrightWhite() {
        val (r, g, b) = applyEinkToRgb(255f, 255f, 255f).toList()
        assertTrue("warm order R>G>B: $r $g $b", r > g && g > b)
        assertTrue("not bright white: $r", r < 255f)
        assertTrue("still light paper: $r $g $b", r > 235f && b > 200f)
    }

    @Test
    fun greenBadgeStaysGreenButMuted() {
        val (r, g, b) = applyEinkToRgb(46f, 125f, 50f).toList()
        assertTrue("green dominant: $r $g $b", g > r && g > b)
        val spreadBefore = 125f - 46f
        val spreadAfter = maxOf(r, g, b) - minOf(r, g, b)
        assertTrue("desaturated: $spreadAfter < $spreadBefore", spreadAfter < spreadBefore / 2f)
    }

    @Test
    fun goldStaysWarmMutedAndBlueIsReduced() {
        val (r, g, b) = applyEinkToRgb(194f, 160f, 89f).toList()
        assertTrue("gold order R>G>B: $r $g $b", r > g && g > b)
        val blue = applyEinkToRgb(25f, 118f, 210f)
        assertTrue("blue channel cut: ${blue[2]}", blue[2] < 150f)
        assertTrue("blue still bluish: ${blue.toList()}", blue[2] > blue[0])
    }

    @Test
    fun softInkOnPaperMeetsPaperContrast() {
        assertTrue(contrast(EinkInk, EinkPaperBackground) >= 7.0)
        assertTrue(contrast(EinkPrimary, EinkPaperBackground) >= 4.5)
        assertTrue(contrast(EinkInkSoft, EinkPaperSurface) >= 4.5)
    }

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
}
