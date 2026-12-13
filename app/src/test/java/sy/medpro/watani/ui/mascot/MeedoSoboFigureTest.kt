package sy.medpro.watani.ui.mascot

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import sy.medpro.watani.R

/** Sobo «ميدو» sprite mapping (owner choice 2026-12-13). */
class MeedoSoboFigureTest {

    @Test
    fun everyStateHasAClipWithRealFrames() {
        CatState.entries.forEach { state ->
            val clip = meedoClipFor(state)
            assertTrue("$state frames", clip.frames in 24..36)
            assertTrue("$state fps", clip.fps in 8..12)
        }
    }

    @Test
    fun welcomeWavesAndCorrectNodsAndComfortListens() {
        assertEquals(R.drawable.meedo_sobo_hello, meedoClipFor(CatState.WELCOME).res)
        assertEquals(R.drawable.meedo_sobo_yes, meedoClipFor(CatState.CELEBRATE).res)
        assertEquals(R.drawable.meedo_sobo_listen, meedoClipFor(CatState.COMFORT_1).res)
        assertEquals(R.drawable.meedo_sobo_idle, meedoClipFor(CatState.SLEEPY).res)
        assertEquals(R.drawable.meedo_sobo_talk, meedoClipFor(CatState.WALKING).res)
    }

    @Test
    fun naturalGreenIsUntintedAndOtherColoursTint() {
        // Stored BROWN now means her natural sprout green.
        assertNull(meedoColorFilter(CatColor.BROWN))
        assertEquals("طبيعي", CatColor.BROWN.label)
        CatColor.entries.filter { it != CatColor.BROWN }.forEach {
            assertNotNull("$it", meedoColorFilter(it))
        }
    }
}
