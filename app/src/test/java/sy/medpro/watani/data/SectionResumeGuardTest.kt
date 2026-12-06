package sy.medpro.watani.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests for the 1.2.75 hardened resume guard
 * ([isSectionResumeSafe]): a temp file may be resumed ONLY when
 * its sidecar carries a non-blank ETag AND its stored total
 * matches the manifest entry's size. This is the pure core of
 * Fix 1 in the download deep dive — the failure it kills is a
 * poisoned temp (pre-fix partial, empty-etag sidecar) being
 * blind-resumed, splicing a new tail onto an old head and
 * failing verification at ~99%.
 */
class SectionResumeGuardTest {

    private fun meta(etag: String, total: Long) =
        AppUpdate.PartMeta("questions/الأذنية.json", etag, total)

    @Test
    fun nullMeta_neverResumable() {
        assertFalse(isSectionResumeSafe(null, 5_300_803L))
    }

    @Test
    fun blankEtag_neverResumable_evenWithMatchingTotal() {
        assertFalse(isSectionResumeSafe(meta("", 5_300_803L), 5_300_803L))
        assertFalse(isSectionResumeSafe(meta("   ", 5_300_803L), 5_300_803L))
    }

    @Test
    fun etagAndMatchingTotal_resumable() {
        assertTrue(isSectionResumeSafe(meta("\"abc123\"", 5_300_803L), 5_300_803L))
    }

    @Test
    fun etagButTotalMismatch_notResumable() {
        // The file was republished at a different size — the temp
        // belongs to the old file and must be discarded.
        assertFalse(isSectionResumeSafe(meta("\"abc123\"", 5_300_801L), 5_300_803L))
        assertFalse(isSectionResumeSafe(meta("\"abc123\"", 11_577_571L), 5_300_803L))
    }

    @Test
    fun etagWithUnknownTotal_resumable() {
        // A total of 0 or less means the sidecar never learned
        // one; the ETag alone still validates the resume.
        assertTrue(isSectionResumeSafe(meta("\"abc123\"", 0L), 5_300_803L))
        assertTrue(isSectionResumeSafe(meta("\"abc123\"", -1L), 5_300_803L))
    }

    @Test
    fun etagWithUnknownEntrySize_resumable() {
        // A manifest entry without a size cannot contradict the
        // sidecar, so it passes.
        assertTrue(isSectionResumeSafe(meta("\"abc123\"", 5_300_803L), null))
    }
}
