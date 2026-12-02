package sy.medpro.watani.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 1.2.70 download-hardening (package D) pure-logic proofs. Each
 * test names the plan item it closes; the red state of every item
 * is recorded in its commit body (the pre-fix code either lacked
 * the seam entirely or decided the opposite).
 */
class DownloadFixesTest {

    // D1 — a downloaded APK whose versionCode does not exceed the
    // installed build's must be refused inside the trust check:
    // the pinned certificate is the same for every release, so it
    // cannot distinguish an old mirror file from a real update.
    @Test
    fun d1_onlyStrictlyNewerArchiveVersionsAreTrusted() {
        assertTrue(AppUpdate.isNewerThanInstalled(74344L, 74343L))
        assertFalse(AppUpdate.isNewerThanInstalled(74343L, 74343L))
        assertFalse(AppUpdate.isNewerThanInstalled(74300L, 74343L))
        assertFalse(AppUpdate.isNewerThanInstalled(0L, 74343L))
    }

    // D2 — Davidson first-download verification: streamed bytes are
    // installed only when they match the content manifest's size +
    // sha256[:16]; without an entry the Content-Length must match;
    // an empty body never installs.
    @Test
    fun d2_davidsonDownloadMustMatchManifestOrContentLength() {
        // Manifest entry present: both size and hash must match.
        assertTrue(DavidsonAccess.downloadMatchesManifest(100L, "abcdef0123456789", 100L, "abcdef0123456789", -1L))
        assertFalse(DavidsonAccess.downloadMatchesManifest(99L, "abcdef0123456789", 100L, "abcdef0123456789", -1L))
        assertFalse(DavidsonAccess.downloadMatchesManifest(100L, "0000000000000000", 100L, "abcdef0123456789", -1L))
        // No entry: Content-Length decides.
        assertTrue(DavidsonAccess.downloadMatchesManifest(50L, "abcdef0123456789", null, null, 50L))
        assertFalse(DavidsonAccess.downloadMatchesManifest(49L, "abcdef0123456789", null, null, 50L))
        // Neither: any non-empty body passes; empty never does.
        assertTrue(DavidsonAccess.downloadMatchesManifest(50L, "abcdef0123456789", null, null, -1L))
        assertFalse(DavidsonAccess.downloadMatchesManifest(0L, "abcdef0123456789", null, null, -1L))
    }

    // D4 — the unified resume policy: a 206 may be appended ONLY
    // when its Content-Range starts exactly at the requested
    // offset; a 200 restarts the write; a 416 discards the partial;
    // and the partial is kept on network failures, deleted only on
    // verification failure.
    @Test
    fun d4_rangeResumeDecisions() {
        assertEquals(
            RangeResumePolicy.AppendDecision.APPEND,
            RangeResumePolicy.decideAppend(206, 500L, 500L)
        )
        assertEquals(
            RangeResumePolicy.AppendDecision.REJECT_AND_RETRY,
            RangeResumePolicy.decideAppend(206, 400L, 500L)
        )
        assertEquals(
            RangeResumePolicy.AppendDecision.REJECT_AND_RETRY,
            RangeResumePolicy.decideAppend(206, null, 500L)
        )
        assertEquals(
            RangeResumePolicy.AppendDecision.WRITE_FRESH,
            RangeResumePolicy.decideAppend(200, null, 500L)
        )
        assertEquals(
            RangeResumePolicy.AppendDecision.DISCARD_AND_RETRY,
            RangeResumePolicy.decideAppend(416, null, 500L)
        )
        assertEquals(
            RangeResumePolicy.AppendDecision.WRITE_FRESH,
            RangeResumePolicy.decideAppend(200, null, 0L)
        )
        assertEquals(500L, RangeResumePolicy.parseContentRangeStart("bytes 500-999/2000"))
        assertEquals(2000L, RangeResumePolicy.parseContentRangeTotal("bytes 500-999/2000"))
        assertTrue(RangeResumePolicy.shouldKeepPartial(RangeResumePolicy.FailureKind.NETWORK))
        assertFalse(RangeResumePolicy.shouldKeepPartial(RangeResumePolicy.FailureKind.VERIFICATION))
    }

    // D5 — the incremental Blake2b (which the streaming section
    // verification feeds in 64 KB chunks) must agree with the
    // one-shot digest on multi-block inputs, including the block
    // boundary sizes where the final-block rule bites; and the
    // streaming SectionVerification file overload must agree with
    // the ByteArray overload it replaces on the install path.
    @Test
    fun d5_streamingHashesMatchOneShot() {
        val sizes = listOf(0, 1, 127, 128, 129, 255, 256, 300, 100_000)
        for (size in sizes) {
            val data = ByteArray(size) { (it * 31 + 7).toByte() }
            val expected = Blake2b.hashHex(data, digestSize = 8)
            val incremental = Blake2b.Digest(digestSize = 8)
            var pos = 0
            while (pos < data.size) {
                val n = minOf(7, data.size - pos)
                incremental.update(data, pos, n)
                pos += n
            }
            assertEquals("size $size", expected, incremental.digestHex())
        }
        val bytes = ByteArray(50_000) { (it * 17 + 3).toByte() }
        val file = java.io.File.createTempFile("d5-stream", ".json")
        try {
            file.writeBytes(bytes)
            assertEquals(
                SectionVerification.manifestHashHex("questions/x.json", bytes),
                SectionVerification.manifestHashHex("questions/x.json", file)
            )
            assertEquals(
                SectionVerification.manifestHashHex("cases.json", bytes),
                SectionVerification.manifestHashHex("cases.json", file)
            )
        } finally {
            file.delete()
        }
    }
}
