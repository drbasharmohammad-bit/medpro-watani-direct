package sy.medpro.watani.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Build 1.2.71 — the doctor's-device concepts fix package
 * (defects proven from the code on 1.2.70):
 *
 *  1c. The concepts bundle is 15,026,967 bytes (≈15M chars of
 *      JSON), but the M1 envelope-cache cap is 8M chars — so the
 *      shared concepts cache could NEVER store the pack, and
 *      every entry into a unit re-read + re-decrypted + re-parsed
 *      15MB from disk. The fix gives the ONE shared concepts
 *      instance a dedicated explicit cap (≥24M chars), documented
 *      inside the M1 budget; the general default does not move.
 *
 *  2. The Library card decision gains a fourth outcome: pack
 *      installed AND current (no update available) AND its
 *      clinical images incomplete → the «استكمال الصور»
 *      (complete-the-images) branch. An available update keeps
 *      dominating (its download completes the images too).
 */
class ConceptsFix1271Test {

    /** The live bundle's exact byte size (published pack,
     * verified live 2 Dec 2026: 15,026,967 bytes / 519 units). */
    private val realBundleWeight = 15_026_967

    @Test
    fun conceptsCache_storesAndRetrievesTheRealBundleWeight() {
        val cache = EnvelopeCache<String>(EnvelopeCache.CONCEPTS_MAX_WEIGHT)
        val bundle = "x".repeat(realBundleWeight)
        cache.put("concepts.json", "hash-1", bundle.length, bundle)
        assertEquals(bundle, cache.get("concepts.json", "hash-1"))
        // A republished pack (new hash) still invalidates.
        assertNull(cache.get("concepts.json", "hash-2"))
    }

    @Test
    fun defaultCache_stillRejectsTheRealBundleWeight_noGeneralRaise() {
        val cache = EnvelopeCache<String>()
        val bundle = "x".repeat(realBundleWeight)
        cache.put("concepts.json", "hash-1", bundle.length, bundle)
        assertNull(
            "the M1 default cap must not silently grow to fit the pack",
            cache.get("concepts.json", "hash-1")
        )
    }

    @Test
    fun conceptsCap_isExplicitAndAtLeast24M() {
        assertTrue(
            "the dedicated concepts cap must be >= 24M chars, was " +
                EnvelopeCache.CONCEPTS_MAX_WEIGHT,
            EnvelopeCache.CONCEPTS_MAX_WEIGHT >= 24_000_000
        )
    }

    @Test
    fun cardKind_installedCurrentImagesIncomplete_completionBranch() {
        assertEquals(
            ConceptsCardKind.COMPLETE_IMAGES,
            conceptsCardKind(
                hasPack = true, serverKnown = true,
                updateAvailable = false, imagesComplete = false
            )
        )
        // Offline (check unknown) with a current pack: same branch —
        // the completion tap itself surfaces any failure, decidedly.
        assertEquals(
            ConceptsCardKind.COMPLETE_IMAGES,
            conceptsCardKind(
                hasPack = true, serverKnown = false,
                updateAvailable = false, imagesComplete = false
            )
        )
    }

    @Test
    fun cardKind_updateAvailableDominatesAndCompleteImagesStayEntry() {
        // An update's download completes the images as part of the
        // bundle rule, so the entry card (with its update button)
        // stays in charge.
        assertEquals(
            ConceptsCardKind.ENTRY,
            conceptsCardKind(
                hasPack = true, serverKnown = true,
                updateAvailable = true, imagesComplete = false
            )
        )
        assertEquals(
            ConceptsCardKind.ENTRY,
            conceptsCardKind(
                hasPack = true, serverKnown = true,
                updateAvailable = false, imagesComplete = true
            )
        )
        // The pre-1.2.71 three outcomes are unchanged.
        assertEquals(
            ConceptsCardKind.DOWNLOAD,
            conceptsCardKind(hasPack = false, serverKnown = true)
        )
        assertEquals(
            ConceptsCardKind.UNVERIFIED,
            conceptsCardKind(hasPack = false, serverKnown = false)
        )
    }
}
