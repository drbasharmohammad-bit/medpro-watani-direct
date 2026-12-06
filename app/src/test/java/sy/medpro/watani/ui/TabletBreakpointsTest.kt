package sy.medpro.watani.ui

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
        assertEquals(2, gridColumnsForWidth(360.dp))
        assertEquals(2, gridColumnsForWidth(599.dp))
        assertEquals(3, gridColumnsForWidth(600.dp))
        assertEquals(3, gridColumnsForWidth(839.dp))
        assertEquals(4, gridColumnsForWidth(840.dp))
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
}
