package sy.medpro.watani.data

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 1.2.70 package M (memory/hangs) + S (startup) — tests built with
 * each fix on the seam the fix itself creates. Red state is recorded
 * in each commit body; CI is the judge (no local runs per build
 * discipline).
 */
class Unified1270MTest {

    // M1 — red before the fix: DEFAULT_MAX_WEIGHT was 64M and no
    // total existed (6 instances × 64M = ~384M chars worst case).
    @Test
    fun m1_totalEnvelopeBudgetAcrossAllInstancesIsBounded() {
        assertTrue(EnvelopeCache.DEFAULT_MAX_WEIGHT <= 12_000_000)
        assertTrue(
            "total envelope budget must stay <= 48M chars, was ${EnvelopeCache.TOTAL_MAX_WEIGHT}",
            EnvelopeCache.TOTAL_MAX_WEIGHT <= 48_000_000
        )
    }
}
