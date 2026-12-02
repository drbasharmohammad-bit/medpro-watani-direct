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
    // Amended 1.2.71 (doctor's-device concepts fix): the total is
    // now five default instances plus the ONE dedicated concepts
    // cap (24M — the 15,026,967-byte bundle could never fit the
    // 8M default, so the concepts cache was permanently dead).
    // The budget therefore reads 5 × 8M + 24M = 64M, and this
    // test pins the composition, not just the sum: a seventh
    // instance, a raised default, or a second dedicated cap all
    // fail here instead of silently re-opening the OOM path.
    @Test
    fun m1_totalEnvelopeBudgetAcrossAllInstancesIsBounded() {
        assertTrue(EnvelopeCache.DEFAULT_MAX_WEIGHT <= 12_000_000)
        assertTrue(
            "the dedicated concepts cap must stay >= 24M chars, was " +
                EnvelopeCache.CONCEPTS_MAX_WEIGHT,
            EnvelopeCache.CONCEPTS_MAX_WEIGHT >= 24_000_000
        )
        assertTrue(
            "total envelope budget must stay <= 64M chars, was ${EnvelopeCache.TOTAL_MAX_WEIGHT}",
            EnvelopeCache.TOTAL_MAX_WEIGHT <= 64_000_000
        )
        org.junit.Assert.assertEquals(
            EnvelopeCache.DEFAULT_MAX_WEIGHT *
                (EnvelopeCache.KNOWN_INSTANCE_COUNT - 1) +
                EnvelopeCache.CONCEPTS_MAX_WEIGHT,
            EnvelopeCache.TOTAL_MAX_WEIGHT
        )
    }

    // M2 — the miniature seed parse: version line + one path per
    // line; entries are name-only. Red before the fix: parseManifestSeed
    // and the seed file did not exist (the seed WAS the full manifest,
    // decrypted+parsed on the main thread).
    @Test
    fun m2_manifestSeedParsesVersionAndNamesOnly() {
        val seed = WataniRepository.parseManifestSeed(
            "2026.1\nsubjects/cardio.json\nyears/cardio.json\n"
        )
        org.junit.Assert.assertNotNull(seed)
        org.junit.Assert.assertEquals("2026.1", seed!!.version)
        org.junit.Assert.assertEquals(
            setOf("subjects/cardio.json", "years/cardio.json"), seed.files!!.keys
        )
        org.junit.Assert.assertTrue(seed.files!!.values.all { it.hash == null && it.count == null })
        org.junit.Assert.assertNull(WataniRepository.parseManifestSeed(""))
    }

    // M4b — the streaming-read threshold is the audited 4MB and the
    // streaming path is what readText takes above it. Red before:
    // the constant (and path) did not exist — every read held the
    // whole file in memory three times over.
    @Test
    fun m4b_streamThresholdIsFourMegabytes() {
        org.junit.Assert.assertEquals(
            4L * 1024 * 1024, SectionCacheCrypto.STREAM_READ_THRESHOLD_BYTES
        )
    }

    // S5 — the scheduled onAppStart gate: one run at a time, runs
    // spaced by the minimum interval. Red before: no gate existed;
    // MainActivity fired onAppStart twice per cold start.
    @Test
    fun s5_onAppStartGateCollapsesDuplicates() {
        org.junit.Assert.assertTrue(TipsRepository.onAppStartGateOpen(100_000L, 0L, false))
        org.junit.Assert.assertFalse(TipsRepository.onAppStartGateOpen(100_000L, 0L, true))
        org.junit.Assert.assertFalse(TipsRepository.onAppStartGateOpen(110_000L, 100_000L, false))
        org.junit.Assert.assertTrue(TipsRepository.onAppStartGateOpen(131_000L, 100_000L, false))
    }
}
