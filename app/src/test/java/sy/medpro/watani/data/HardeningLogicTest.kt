package sy.medpro.watani.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import sy.medpro.watani.security.NetworkPinning

/**
 * Phase-2 hardening (Nov 2026): pure-logic proofs that run on the JVM
 * with no device — the pin set shape, the min-version decision and
 * the gentle-lease decision. (The Android-Keystore paths themselves
 * are device-only; the crypto byte format they use is proven by the
 * standalone JVM harness recorded in the phase-2 report.)
 */
class HardeningLogicTest {

    @Test
    fun pinning_coversBothHosts_withAtLeastTwoPinsEach() {
        // OkHttp 4.10: one Pin entry per hash, keyed by `pattern`
        // (there is no `hostname` property on CertificatePinner.Pin).
        val workerPins = NetworkPinning.pinner.pins.count { it.pattern == NetworkPinning.WORKER_HOST }
        val contentPins = NetworkPinning.pinner.pins.count { it.pattern == NetworkPinning.CONTENT_HOST }
        assertTrue("worker host needs >= 2 pins", workerPins >= 2)
        assertTrue("content host needs >= 2 pins", contentPins >= 2)
        assertTrue(NetworkPinning.PINNING_ENABLED)
    }

    @Test
    fun versionGate_neverBlocksWhenNothingLearned() {
        assertFalse(AppVersionGate.isBlocked(74275, 0))
        assertFalse(AppVersionGate.isBlocked(1, 0))
    }

    @Test
    fun versionGate_blocksOnlyBelowKnownMin() {
        assertTrue(AppVersionGate.isBlocked(74274, 74275))
        assertFalse(AppVersionGate.isBlocked(74275, 74275))
        assertFalse(AppVersionGate.isBlocked(74276, 74275))
        // An unreadable own version (0) fails open, never blocks.
        assertFalse(AppVersionGate.isBlocked(0, 74275))
    }

    @Test
    fun lease_neverVerifiedIsNotExpired() {
        val now = 2_000_000_000_000L
        assertFalse(WorkerActivationApi.isLeaseExpired(0L, now))
    }

    @Test
    fun lease_removed_neverExpiresAtAnyAge() {
        // 1.2.70 B1 (doctor's DECISIONS item 1): the 30-day lease is
        // abolished — this test REPLACES lease_expiresOnlyAfterThirtyDays,
        // which asserted the removed policy. No stamp age expires.
        val now = 2_000_000_000_000L
        assertFalse(WorkerActivationApi.isLeaseExpired(now - 29L * 24 * 3600 * 1000, now))
        assertFalse(WorkerActivationApi.isLeaseExpired(now - 31L * 24 * 3600 * 1000, now))
        assertFalse(WorkerActivationApi.isLeaseExpired(now - 365L * 24 * 3600 * 1000, now))
    }
}
