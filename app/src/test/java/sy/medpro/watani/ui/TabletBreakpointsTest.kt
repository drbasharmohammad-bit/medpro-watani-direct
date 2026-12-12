package sy.medpro.watani.ui

import android.content.res.Configuration
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tablet pass 1.2.75 — the pure width rules in WidthBreakpoints:
 * column counts, drawer width and the top-bar rule all key on the
 * available WIDTH only, never on orientation. A portrait tablet
 * (≥600 dp wide) gets the tablet layout; a landscape phone
 * (<840 dp wide) keeps its top bar and phone layout.
 */
class TabletBreakpointsTest {

    @Test
    fun gridColumnsFollowWidthOnly() {
        // tabletCardsRoomy: columns follow card room, not the
        // tablet flag — 2 until genuinely expanded, 3 from
        // 840 dp, 4 only on very wide windows.
        assertEquals(2, gridColumnsForWidth(360.dp))
        assertEquals(2, gridColumnsForWidth(599.dp))
        assertEquals(2, gridColumnsForWidth(600.dp))
        assertEquals(2, gridColumnsForWidth(800.dp))
        assertEquals(2, gridColumnsForWidth(839.dp))
        assertEquals(3, gridColumnsForWidth(840.dp))
        assertEquals(3, gridColumnsForWidth(1239.dp))
        assertEquals(4, gridColumnsForWidth(1240.dp))
        assertEquals(4, gridColumnsForWidth(1280.dp))
    }

    @Test
    fun drawerWidensOnTabletsOnly() {
        assertEquals(300.dp, drawerWidthForWidth(360.dp))
        assertEquals(300.dp, drawerWidthForWidth(599.dp))
        assertEquals(360.dp, drawerWidthForWidth(600.dp))
        assertEquals(360.dp, drawerWidthForWidth(1280.dp))
    }

    @Test
    fun topBarHiddenOnlyOnExpandedWidth() {
        assertFalse(hideTopBarForWidth(360.dp))
        // Landscape phone (~700 dp wide): keeps its top bar.
        assertFalse(hideTopBarForWidth(700.dp))
        // Portrait tablet (800 dp wide): keeps its top bar too.
        assertFalse(hideTopBarForWidth(800.dp))
        assertTrue(hideTopBarForWidth(840.dp))
        assertTrue(hideTopBarForWidth(1280.dp))
    }

    @Test
    fun breakpointConstantsAreUnchanged() {
        assertEquals(600.dp, WidthBreakpoints.MEDIUM)
        assertEquals(840.dp, WidthBreakpoints.EXPANDED)
        assertEquals(1120.dp, WidthBreakpoints.CONTENT_MAX)
        assertEquals(880.dp, WidthBreakpoints.READING_MAX)
    }

    // 1.2.75 small-tablet fix: a tablet gets the full tablet layout
    // (NavigationRail, two-pane, 3-column grids, wide drawer) even
    // when its portrait width is under 840 dp; a phone never does.

    @Test
    fun smallTabletGetsFullTabletLayoutInPortrait() {
        // Owner's small tablet in portrait: 580 dp wide, smallest
        // width 580 dp, Android reports a LARGE screen.
        assertTrue(isExpandedForDevice(580.dp, 580, Configuration.SCREENLAYOUT_SIZE_LARGE))
        assertTrue(isMediumForDevice(580.dp, 580, Configuration.SCREENLAYOUT_SIZE_LARGE))
        assertEquals(2, gridColumnsForDevice(580.dp, 580, Configuration.SCREENLAYOUT_SIZE_LARGE))
        assertEquals(
            360.dp,
            drawerWidthForDevice(580.dp, 580, Configuration.SCREENLAYOUT_SIZE_LARGE)
        )
    }

    @Test
    fun sevenInchTabletAt600dpGetsTabletLayout() {
        assertTrue(isExpandedForDevice(600.dp, 600, Configuration.SCREENLAYOUT_SIZE_LARGE))
        assertTrue(isMediumForDevice(600.dp, 600, Configuration.SCREENLAYOUT_SIZE_LARGE))
        assertEquals(2, gridColumnsForDevice(600.dp, 600, Configuration.SCREENLAYOUT_SIZE_LARGE))
    }

    @Test
    fun largePhoneKeepsPhoneLayout() {
        // Landscape phone (~700 dp wide): medium by width only —
        // never the expanded tablet layout.
        assertTrue(isMediumForDevice(700.dp, 450, Configuration.SCREENLAYOUT_SIZE_NORMAL))
        assertFalse(isExpandedForDevice(700.dp, 450, Configuration.SCREENLAYOUT_SIZE_NORMAL))
        assertEquals(2, gridColumnsForDevice(700.dp, 450, Configuration.SCREENLAYOUT_SIZE_NORMAL))
        // Drawer is 360 dp here too: medium by WIDTH (700 dp), exactly
        // as before — the tablet rule changes nothing for phones.
        assertEquals(
            360.dp,
            drawerWidthForDevice(700.dp, 450, Configuration.SCREENLAYOUT_SIZE_NORMAL)
        )
        // Portrait phone.
        assertFalse(isMediumForDevice(360.dp, 360, Configuration.SCREENLAYOUT_SIZE_NORMAL))
        assertFalse(isExpandedForDevice(360.dp, 360, Configuration.SCREENLAYOUT_SIZE_NORMAL))
        assertEquals(2, gridColumnsForDevice(360.dp, 360, Configuration.SCREENLAYOUT_SIZE_NORMAL))
        assertEquals(
            300.dp,
            drawerWidthForDevice(360.dp, 360, Configuration.SCREENLAYOUT_SIZE_NORMAL)
        )
    }

    @Test
    fun antiCheat_sizeLargeAloneDoesNotMakeATablet() {
        // SIZE_LARGE below the 560 dp floor: phone layout.
        assertFalse(isExpandedForDevice(450.dp, 450, Configuration.SCREENLAYOUT_SIZE_LARGE))
        assertFalse(isMediumForDevice(450.dp, 450, Configuration.SCREENLAYOUT_SIZE_LARGE))
        assertEquals(2, gridColumnsForDevice(450.dp, 450, Configuration.SCREENLAYOUT_SIZE_LARGE))
        // Just under 600 dp without a large size class: phone layout.
        assertFalse(isExpandedForDevice(580.dp, 580, Configuration.SCREENLAYOUT_SIZE_NORMAL))
        assertFalse(isMediumForDevice(580.dp, 580, Configuration.SCREENLAYOUT_SIZE_NORMAL))
        assertEquals(2, gridColumnsForDevice(580.dp, 580, Configuration.SCREENLAYOUT_SIZE_NORMAL))
    }

    @Test
    fun largeTabletAndWideWindowsUnchanged() {
        // Portrait large tablet (800 dp): expanded layout, but
        // 2 roomy card columns (tabletCardsRoomy) — 3 crushed
        // titles mid-word after the rail took its 80 dp.
        assertTrue(isExpandedForDevice(800.dp, 800, Configuration.SCREENLAYOUT_SIZE_XLARGE))
        assertEquals(2, gridColumnsForDevice(800.dp, 800, Configuration.SCREENLAYOUT_SIZE_XLARGE))
        assertTrue(isExpandedForDevice(1280.dp, 1280, Configuration.SCREENLAYOUT_SIZE_XLARGE))
        assertEquals(4, gridColumnsForDevice(1280.dp, 1280, Configuration.SCREENLAYOUT_SIZE_XLARGE))
        // Wide landscape phone still gets the expanded width rule.
        assertTrue(isExpandedForDevice(900.dp, 411, Configuration.SCREENLAYOUT_SIZE_NORMAL))
    }
}
