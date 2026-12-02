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

    // D6 — the section resume sidecar round-trips (path + ETag +
    // total) in the AppUpdate PartMeta format, and a malformed
    // sidecar reads as absent (the fetch then restarts cleanly
    // instead of trusting garbage). The append-decision half of D6
    // is pinned by d4_rangeResumeDecisions above — the sections'
    // copy path now consults that same decision before appending.
    @Test
    fun d6_sectionResumeSidecarRoundTrips() {
        val dir = java.io.File(
            System.getProperty("java.io.tmpdir"),
            "d6-sidecar-${System.nanoTime()}"
        )
        dir.mkdirs()
        try {
            val temp = java.io.File(dir, "section.json.tmp")
            temp.writeBytes(byteArrayOf(1, 2, 3))
            val metaFile = SectionResumeMeta.fileFor(temp)
            assertEquals("section.json.tmp.meta", metaFile.name)
            assertEquals(null, SectionResumeMeta.read(metaFile))
            SectionResumeMeta.write(
                metaFile,
                AppUpdate.PartMeta("questions/القلبية.json", "\"etag-1\"", 12345L)
            )
            val read = SectionResumeMeta.read(metaFile)
            assertEquals("questions/القلبية.json", read?.url)
            assertEquals("\"etag-1\"", read?.etag)
            assertEquals(12345L, read?.total)
            metaFile.writeText("garbage without equals signs")
            assertEquals(null, SectionResumeMeta.read(metaFile))
        } finally {
            dir.deleteRecursively()
        }
    }

    // D7 — media figures install only with a known image signature:
    // PNG / JPEG / GIF / WebP headers pass; an HTML error page, a
    // text body, or a too-short file never does.
    @Test
    fun d7_imageHeaderCheck() {
        assertTrue(ImageHeaderCheck.matchesKnownFormat(
            byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0)
        ))
        assertTrue(ImageHeaderCheck.matchesKnownFormat(
            byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())
        ))
        assertTrue(ImageHeaderCheck.matchesKnownFormat(
            "GIF89a......".toByteArray(Charsets.US_ASCII)
        ))
        assertTrue(ImageHeaderCheck.matchesKnownFormat(
            "RIFF....WEBP".toByteArray(Charsets.US_ASCII)
        ))
        assertFalse(ImageHeaderCheck.matchesKnownFormat(
            "<html>404</html>".toByteArray(Charsets.US_ASCII)
        ))
        assertFalse(ImageHeaderCheck.matchesKnownFormat(byteArrayOf(1, 2)))
        assertFalse(ImageHeaderCheck.matchesKnownFormat(ByteArray(0)))
    }

    // D12 (+ D9b's assigned proof) — the one factory's three
    // profiles carry the documented timeout policy: DOWNLOAD has
    // NO whole-call cap (the section path's D9b rule lives here)
    // with the 60 s read stall detector; INTERACTIVE keeps its
    // 45 s cap; BACKGROUND keeps the seasonal 15/20 shape. The
    // factory's clients are the pinned constructions every
    // migrated site now shares.
    @Test
    fun d12_networkFactoryProfiles() {
        val download = sy.medpro.watani.security.NetworkFactory.client(
            sy.medpro.watani.security.NetworkFactory.Profile.DOWNLOAD
        )
        assertEquals(30_000, download.connectTimeoutMillis)
        assertEquals(60_000, download.readTimeoutMillis)
        assertEquals(0, download.callTimeoutMillis)

        val interactive = sy.medpro.watani.security.NetworkFactory.client(
            sy.medpro.watani.security.NetworkFactory.Profile.INTERACTIVE
        )
        assertEquals(30_000, interactive.connectTimeoutMillis)
        assertEquals(60_000, interactive.readTimeoutMillis)
        assertEquals(45_000, interactive.callTimeoutMillis)

        val background = sy.medpro.watani.security.NetworkFactory.client(
            sy.medpro.watani.security.NetworkFactory.Profile.BACKGROUND
        )
        assertEquals(15_000, background.connectTimeoutMillis)
        assertEquals(20_000, background.readTimeoutMillis)

        // One shared Moshi, one shared client per profile.
        assertTrue(
            sy.medpro.watani.security.NetworkFactory.moshi ===
                sy.medpro.watani.security.NetworkFactory.moshi
        )
        assertTrue(download === sy.medpro.watani.security.NetworkFactory.client(
            sy.medpro.watani.security.NetworkFactory.Profile.DOWNLOAD
        ))
    }
}
