package sy.medpro.watani.data

import java.io.File
import java.security.MessageDigest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * D-31.1 — pure-logic proofs for the Davidson booklet Range
 * resume (DavidsonStreamResume.kt), isolated with no network:
 * the contentLength contract the manifest verifier compares
 * against, and the digest re-seed that lets an appended stream
 * fingerprint the complete file. The 200/206/416 append
 * decisions themselves are RangeResumePolicy's, already proven
 * in DownloadFixesTest.
 */
class DavidsonResumeLogicTest {

    @Test
    fun totalLengthOnFresh200IsTheBodyLength() {
        assertEquals(2000L, davidsonTotalLength(false, 0L, 2000L, -1L))
    }

    @Test
    fun totalLengthOn206IsOffsetPlusRemainingBody() {
        // A 206 body is only the tail: 500 kept + 1500 streamed.
        assertEquals(2000L, davidsonTotalLength(true, 500L, 1500L, -1L))
    }

    @Test
    fun totalLengthPrefersTheContentRangeTotal() {
        assertEquals(2000L, davidsonTotalLength(true, 500L, 1500L, 2000L))
        assertEquals(2000L, davidsonTotalLength(false, 0L, -1L, 2000L))
    }

    @Test
    fun totalLengthStaysUnknownWithoutAnyLength() {
        assertEquals(-1L, davidsonTotalLength(false, 0L, -1L, -1L))
        assertEquals(-1L, davidsonTotalLength(true, 500L, -1L, -1L))
    }

    @Test
    fun seededDigestPlusAppendedTailEqualsFullFileDigest() {
        val full = ByteArray(150_000) { (it % 251).toByte() }
        val kept = 60_000
        val tmp = File.createTempFile("davidson-resume", ".tmp")
        try {
            tmp.writeBytes(full.copyOfRange(0, kept))
            val digest = MessageDigest.getInstance("SHA-256")
            assertTrue(seedDigestFromTemp(tmp, digest, 64 * 1024))
            digest.update(full, kept, full.size - kept)
            val resumed = digest.digest().joinToString("") { "%02x".format(it) }
                .substring(0, MANIFEST_HASH_LENGTH)
            val oneShot = MessageDigest.getInstance("SHA-256").digest(full)
                .joinToString("") { "%02x".format(it) }.substring(0, MANIFEST_HASH_LENGTH)
            assertEquals(oneShot, resumed)
        } finally {
            tmp.delete()
        }
    }
}
