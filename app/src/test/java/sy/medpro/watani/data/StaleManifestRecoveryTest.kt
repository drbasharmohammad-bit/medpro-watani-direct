package sy.medpro.watani.data

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Stale-manifest recovery (1.2.73-private, the approach fix — the
 * Dec 2026 ophthalmology incident: the section refused to load
 * because the manifest entry the UI seeded from said 211,690 bytes
 * while the published file was 1,112,276).
 *
 * The repository flow (WataniRepository.stageSectionDownload) now
 * treats a manifest size/hash mismatch as a signal to RE-CHECK,
 * not to fail: a fresh-manifest re-check, then the parse check as
 * the arbiter. The repository itself needs Android + network, so
 * this suite pins the pure decision logic it relies on, in
 * [SectionVerification]:
 * - a genuinely corrupt file is still rejected (mismatch AND the
 *   parse throws),
 * - a well-formed file whose manifest entry is stale is accepted
 *   (mismatch, but the parse returns a real count),
 * - the registry values come from the FILE (computed hash/count),
 *   never from the stale entry.
 */
class StaleManifestRecoveryTest {

    private val moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()

    @Test
    fun corruptFileIsStillRejected() {
        // Wrong size + unparseable content: the F-01 mismatch fires
        // AND the parse throws — both halves of the old rejection
        // still hold, so the repository still rejects the file.
        val bytes = GARBAGE_JSON.toByteArray(Charsets.UTF_8)
        assertNotNull(
            SectionVerification.manifestMismatch(PATH, bytes, WRONG_SIZE, WRONG_HASH)
        )
        assertThrows(Exception::class.java) {
            SectionVerification.verifySectionCount(PATH, String(bytes, Charsets.UTF_8), moshi)
        }
    }

    @Test
    fun truncatedButParseableFileIsStillRejected() {
        // Valid JSON whose own declared count (5) disagrees with
        // its parsed count (1) — a partial download that happens
        // to parse: the parse check throws, so the file is rejected
        // exactly as before, even though the manifest entry is
        // also stale.
        val bytes = COUNT_MISMATCH_JSON.toByteArray(Charsets.UTF_8)
        assertNotNull(
            SectionVerification.manifestMismatch(PATH, bytes, STALE_SIZE, STALE_HASH)
        )
        assertThrows(IllegalStateException::class.java) {
            SectionVerification.verifySectionCount(PATH, String(bytes, Charsets.UTF_8), moshi)
        }
    }

    @Test
    fun zeroQuestionFileIsStillRejected() {
        // An envelope that parses but holds zero questions is a
        // failure, never a silent zero — the parse check throws.
        val bytes = EMPTY_SUBJECT_JSON.toByteArray(Charsets.UTF_8)
        assertNotNull(
            SectionVerification.manifestMismatch(PATH, bytes, STALE_SIZE, STALE_HASH)
        )
        assertThrows(IllegalStateException::class.java) {
            SectionVerification.verifySectionCount(PATH, String(bytes, Charsets.UTF_8), moshi)
        }
    }

    @Test
    fun wellFormedFileMatchingNeitherManifestIsRejected() {
        // The file is well-formed but matches NEITHER the seeded
        // nor a fresh manifest entry: it is a stale cached copy,
        // and accepting it (registering its own hash) made updates
        // "succeed" with old content. It must be rejected.
        val bytes = validSubjectJson.toByteArray(Charsets.UTF_8)
        assertNotNull(
            "stale entry must still mismatch",
            SectionVerification.manifestMismatch(PATH, bytes, STALE_SIZE, STALE_HASH)
        )
        assertNotNull(
            "fresh entry still disagreeing must also mismatch",
            SectionVerification.manifestMismatch(PATH, bytes, WRONG_SIZE, WRONG_HASH)
        )
        assertEquals(2, SectionVerification.verifySectionCount(PATH, validSubjectJson, moshi))
        assertTrue(!SectionVerification.manifestAcceptsStagedFile(true, true))
        assertTrue(!SectionVerification.manifestAcceptsStagedFile(true, null))
        assertTrue(SectionVerification.manifestAcceptsStagedFile(true, false))
        assertTrue(SectionVerification.manifestAcceptsStagedFile(false, null))
    }

    @Test
    fun freshManifestRecheckConfirmsTheFile() {
        // The recovery's step (a): the seeded entry is stale, but
        // the FRESH entry (correct size + the file's own computed
        // hash) agrees with the downloaded file — the stale entry
        // was the whole problem.
        val bytes = validSubjectJson.toByteArray(Charsets.UTF_8)
        assertNotNull(
            SectionVerification.manifestMismatch(PATH, bytes, STALE_SIZE, STALE_HASH)
        )
        assertNull(
            SectionVerification.manifestMismatch(
                PATH,
                bytes,
                bytes.size.toLong(),
                SectionVerification.manifestHashHex(PATH, bytes)
            )
        )
    }

    @Test
    fun registryValuesComeFromTheFileNotTheStaleEntry() {
        // 1.2.73-private (d): the install records the hash/count
        // COMPUTED from the file, never the stale entry's declared
        // values — otherwise the section would look stale forever.
        // The stale entry declares count 1 and the old hash; the
        // file computes count 2 and a different hash.
        val bytes = validSubjectJson.toByteArray(Charsets.UTF_8)
        val computedHash = SectionVerification.manifestHashHex(PATH, bytes)
        val actualCount = SectionVerification.verifySectionCount(PATH, validSubjectJson, moshi)
        assertNotEquals(STALE_HASH, computedHash)
        assertEquals(2, actualCount)
        assertNotEquals(STALE_DECLARED_COUNT, actualCount)
    }

    @Test
    fun stagedFileOnDiskFollowsTheSameRecovery() {
        // The repository verifies the STAGED FILE (not a ByteArray):
        // the File overloads of the same checks behave identically.
        val file = java.io.File.createTempFile("stale-manifest-", ".json")
        try {
            file.writeText(validSubjectJson, Charsets.UTF_8)
            assertNotNull(
                SectionVerification.manifestMismatch(PATH, file, STALE_SIZE, STALE_HASH)
            )
            assertNull(
                SectionVerification.manifestMismatch(
                    PATH,
                    file,
                    file.length(),
                    SectionVerification.manifestHashHex(PATH, file)
                )
            )
            assertEquals(
                2,
                SectionVerification.verifySectionCount(
                    PATH, file.readText(Charsets.UTF_8), moshi
                )
            )
        } finally {
            file.delete()
        }
    }

    @Test
    fun productionBuildHasNoTestContentHost() {
        // The production flavor's TEST_CONTENT_HOST is blank, so
        // the test-host branch in the section fetch can never fire
        // there: production builds are completely unaffected.
        assertTrue(AppEndpoints.TEST_CONTENT_ORIGIN.isBlank())
    }

    companion object {
        /** A university subject file, the family the Dec 2026
         * incident hit (dawrat_jami3at/ = SUBJECT). */
        private const val PATH = "dawrat_jami3at/aleppo/أذنية.json"

        /** The incident's real stale values: the old manifest's
         * ophthalmology entry — 211,690 bytes, SHA-256 fingerprint
         * (the family hash for non-questions paths). */
        private const val STALE_SIZE = 211690L
        private const val STALE_HASH = "ca33408f8e4d967a"

        /** A stale entry's declared count, deliberately different
         * from the file's real count (2). */
        private const val STALE_DECLARED_COUNT = 1

        /** An entry that disagrees with the file on both size and
         * hash — the "fresh manifest still stale" case. */
        private const val WRONG_SIZE = 999999L
        private const val WRONG_HASH = "0000000000000000"

        private const val GARBAGE_JSON = "this is not json at all"

        private const val QUESTION_JSON_1 =
            """{"id":"1","text":"t","options":["a","b"],"correct":0}"""
        private const val QUESTION_JSON_2 =
            """{"id":"2","text":"t2","options":["a","b"],"correct":1}"""

        /** A subject envelope whose own declared count (5)
         * disagrees with its parsed count (1). */
        private const val COUNT_MISMATCH_JSON =
            """{"version":"1","count":5,"topics":[{"id":"t","name":"x","questions":[""" +
                QUESTION_JSON_1 + """]}],"sessions":[]}"""

        /** An envelope that parses but holds zero questions. */
        private const val EMPTY_SUBJECT_JSON =
            """{"version":"1","count":0,"topics":[],"sessions":[]}"""
    }

    /** A well-formed subject envelope: 2 questions, declared
     * count agreeing with the parsed count. */
    private val validSubjectJson =
        """{"version":"1","count":2,"topics":[{"id":"t","name":"x","questions":[""" +
            QUESTION_JSON_1 + "," + QUESTION_JSON_2 + """]}],"sessions":[]}"""
}
