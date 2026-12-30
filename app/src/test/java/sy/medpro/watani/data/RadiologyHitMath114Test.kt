package sy.medpro.watani.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RadiologyHitMath114Test {
    @Test fun centerHit() {
        val v = RadiologyHitMath.judge(0.5, 0.5, 0.5, 0.5, 0.1, 1.0, 360.0)
        assertTrue(v.hit)
    }

    @Test fun edgeHitAndOutsideClose() {
        assertTrue(RadiologyHitMath.judge(0.6, 0.5, 0.5, 0.5, 0.1, 1.0, 360.0).hit)
        val v = RadiologyHitMath.judge(0.65, 0.5, 0.5, 0.5, 0.1, 1.0, 360.0)
        assertEquals(RadiologyProximity.VERY_CLOSE, v.proximity)
    }

    @Test fun wideImageAspectCorrection() {
        // صورة عريضة 2:1: فرق y نسبي 0.2 يساوي 0.1 من العرض.
        assertTrue(RadiologyHitMath.judge(0.5, 0.7, 0.5, 0.5, 0.1, 2.0, 360.0).hit)
        assertFalse(RadiologyHitMath.judge(0.5, 0.75, 0.5, 0.5, 0.1, 2.0, 360.0).hit)
    }

    @Test fun tallImageAspectCorrection() {
        // صورة طويلة 1:2: فرق y نسبي 0.05 يساوي 0.1 من العرض.
        assertTrue(RadiologyHitMath.judge(0.5, 0.55, 0.5, 0.5, 0.1, 0.5, 360.0).hit)
        assertFalse(RadiologyHitMath.judge(0.5, 0.57, 0.5, 0.5, 0.1, 0.5, 360.0).hit)
    }

    @Test fun minimumRadius20Dp() {
        // دائرة محفوظة صغيرة جداً على عرض 200dp: الحد 20dp = 0.1.
        assertTrue(RadiologyHitMath.judge(0.59, 0.5, 0.5, 0.5, 0.01, 1.0, 200.0).hit)
        assertFalse(RadiologyHitMath.judge(0.62, 0.5, 0.5, 0.5, 0.01, 1.0, 200.0).hit)
    }

    @Test fun proximityBands() {
        assertEquals(
            RadiologyProximity.CLOSE,
            RadiologyHitMath.judge(0.72, 0.5, 0.5, 0.5, 0.1, 1.0, 360.0).proximity
        )
        assertEquals(
            RadiologyProximity.FAR,
            RadiologyHitMath.judge(0.9, 0.5, 0.5, 0.5, 0.1, 1.0, 360.0).proximity
        )
        assertEquals(
            RadiologyProximity.UNPINNED,
            RadiologyHitMath.judge(0.5, 0.5, null, null, null, 1.0, 360.0).proximity
        )
    }

    @Test fun lockAfterHitOrTwoAttempts() {
        assertFalse(RadiologyHitMath.tapLocked(0, null))
        assertFalse(RadiologyHitMath.tapLocked(1, false))
        assertTrue(RadiologyHitMath.tapLocked(1, true))
        assertTrue(RadiologyHitMath.tapLocked(2, false))
    }

    @Test fun panClamp() {
        assertEquals(0f, RadiologyHitMath.clampPan(50f, 300f, 1f), 0.001f)
        assertEquals(150f, RadiologyHitMath.clampPan(500f, 300f, 2f), 0.001f)
        assertEquals(-150f, RadiologyHitMath.clampPan(-500f, 300f, 2f), 0.001f)
        assertEquals(40f, RadiologyHitMath.clampPan(40f, 300f, 2f), 0.001f)
    }
}
