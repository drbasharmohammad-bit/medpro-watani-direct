package sy.medpro.watani.ui.mascot

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Sobo «ميدو» real Rive runtime mapping (owner order 2026-12-13). */
class MeedoSoboFigureTest {

    @Test
    fun everyStatePlaysAnOriginalRiveAnimation() {
        CatState.entries.forEach { state ->
            val animations = meedoRiveAnimations(state, null, MeedoEffect.NONE)
            assertTrue("$state", animations.isNotEmpty())
            animations.forEach {
                assertTrue("$state -> $it", it in MEEDO_RIVE_ANIMATIONS)
            }
            // Her own Blink rides along for a living face.
            assertTrue("$state blink", "Blink" in animations)
        }
        MeedoEffect.entries.forEach { effect ->
            meedoRiveAnimations(CatState.WELCOME, null, effect).forEach {
                assertTrue("$effect -> $it", it in MEEDO_RIVE_ANIMATIONS)
            }
        }
    }

    @Test
    fun welcomeWavesAndCorrectNodsAndComfortListens() {
        assertEquals("Hello", meedoRiveClipName(CatState.WELCOME))
        assertEquals("Yes", meedoRiveClipName(CatState.CELEBRATE))
        assertEquals("Listen", meedoRiveClipName(CatState.COMFORT_1))
        assertEquals("Idle", meedoRiveClipName(CatState.SLEEPY))
        assertEquals("Talk", meedoRiveClipName(CatState.WALKING))
        assertEquals("Hello", meedoRiveClipName(MeedoClipKind.HELLO))
    }

    @Test
    fun effectsMixHerAuthorsOwnTimelines() {
        assertTrue(
            "Sparkles" in meedoRiveAnimations(
                CatState.CELEBRATE, null, MeedoEffect.SPARKLE
            )
        )
        assertTrue(
            "Shine" in meedoRiveAnimations(
                CatState.CHARGING, null, MeedoEffect.BOLT
            )
        )
        assertTrue(
            "Bump" in meedoRiveAnimations(
                CatState.SHAKEN, null, MeedoEffect.WOBBLE
            )
        )
    }

    @Test
    fun naturalGreenIsUntintedAndOtherColoursTint() {
        assertNull(meedoColorFilter(CatColor.BROWN))
        assertEquals("طبيعي", CatColor.BROWN.label)
        CatColor.entries.filter { it != CatColor.BROWN }.forEach {
            assertNotNull("$it", meedoColorFilter(it))
        }
    }
}
