package sy.medpro.watani.integration

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import sy.medpro.watani.data.HlsFailKind
import sy.medpro.watani.data.HlsTextFetch
import sy.medpro.watani.data.HlsTreeDownloader
import sy.medpro.watani.data.SectionDownloadRetryPolicy
import java.io.File
import java.nio.file.Files

/**
 * Layer 3 — the 1.2.68 library-video resume fix, driven through
 * the REAL production seam ([HlsTreeDownloader], the exact class
 * WataniRepository.downloadHlsItem now runs) with a scripted fake
 * transport that reproduces the documented failure (diagnosis
 * library-video-diagnosis-2026-12-02): the pre-1.2.68 HLS
 * download was all-or-nothing — a fresh temp dir per attempt,
 * both variants fetched together, ONE dropped segment wiped the
 * whole 15–80 MB tree — so library videos effectively never
 * finished on flaky Syrian connections.
 *
 * What is proven here:
 *
 *  1. A download interrupted in TWO separate attempts still
 *     completes: attempt 1 dies on a segment that exhausts its
 *     per-segment retries, attempt 2 dies on a variant playlist
 *     that does the same, attempt 3 lands the rest — and the
 *     segments stored by the earlier attempts are NEVER fetched
 *     again (per-URL fetch counters), while the final integrity
 *     total equals the promised size exactly.
 *  2. Per-segment backoff follows the shared
 *     [SectionDownloadRetryPolicy] table, and so does the
 *     backoff between whole attempts.
 *  3. A terminal decision (needs an activation code) is
 *     attempted exactly once and wipes the temp tree.
 *  4. A stale progress record (another item version) is never
 *     resumed from — the tree restarts clean.
 */
class HlsDownloadResumeIntegrationTest {

    private val masterUrl = "https://example.test/lib/vid1/master.m3u8"
    private val v720Url = "https://example.test/lib/vid1/v720.m3u8"
    private val v360Url = "https://example.test/lib/vid1/v360.m3u8"

    private val masterText = """
        #EXTM3U
        #EXT-X-STREAM-INF:BANDWIDTH=2000000
        v720.m3u8
        #EXT-X-STREAM-INF:BANDWIDTH=800000
        v360.m3u8
    """.trimIndent()

    private val v720Text = """
        #EXTM3U
        #EXTINF:4.0,
        seg720a.ts
        #EXTINF:4.0,
        seg720b.ts
        #EXTINF:4.0,
        seg720c.ts
    """.trimIndent()

    private val v360Text = """
        #EXTM3U
        #EXTINF:4.0,
        seg360a.ts
        #EXTINF:4.0,
        seg360b.ts
    """.trimIndent()

    /** Deterministic segment bytes, distinct length per segment. */
    private fun segBytes(seed: Int, size: Int): ByteArray =
        ByteArray(size) { i -> ((seed * 31 + i) % 251).toByte() }

    private val segments: Map<String, ByteArray> = mapOf(
        "https://example.test/lib/vid1/seg720a.ts" to segBytes(1, 1_000),
        "https://example.test/lib/vid1/seg720b.ts" to segBytes(2, 2_000),
        "https://example.test/lib/vid1/seg720c.ts" to segBytes(3, 3_000),
        "https://example.test/lib/vid1/seg360a.ts" to segBytes(4, 400),
        "https://example.test/lib/vid1/seg360b.ts" to segBytes(5, 500)
    )

    private val playlists: Map<String, String> = mapOf(
        masterUrl to masterText,
        v720Url to v720Text,
        v360Url to v360Text
    )

    private val expectedTotal: Long =
        masterText.toByteArray().size.toLong() +
            v720Text.toByteArray().size.toLong() +
            v360Text.toByteArray().size.toLong() +
            segments.values.sumOf { it.size.toLong() }

    /**
     * Scripted fake transport + crypto. Failure plan by per-URL
     * call count: [failTextCalls] / [failSegmentCalls] map a URL
     * to how many of its first calls fail RETRYABLE. The fake
     * encryptor appends the same 28 overhead bytes the real
     * ContentEncryption adds (12-byte IV + 16-byte tag), so the
     * on-disk length contract the resume check verifies is the
     * production one.
     */
    private class FakeHlsTransport(
        private val playlists: Map<String, String>,
        private val segments: Map<String, ByteArray>,
        private val failTextCalls: Map<String, Int> = emptyMap(),
        private val failSegmentCalls: Map<String, Int> = emptyMap(),
        private val segmentTerminal: HlsFailKind? = null
    ) {
        val textCalls = mutableMapOf<String, Int>()
        val segmentCalls = mutableMapOf<String, Int>()
        val sleeps = mutableListOf<Long>()
        val attemptDelays = mutableListOf<Long>()

        fun fetchText(url: String): HlsTextFetch {
            val n = (textCalls[url] ?: 0) + 1
            textCalls[url] = n
            val text = playlists[url]
            return when {
                n <= (failTextCalls[url] ?: 0) -> HlsTextFetch.Fail(HlsFailKind.RETRYABLE)
                text == null -> HlsTextFetch.Fail(HlsFailKind.RETRYABLE)
                else -> HlsTextFetch.Ok(text)
            }
        }

        fun fetchSegment(url: String, partFile: File): HlsFailKind? {
            val n = (segmentCalls[url] ?: 0) + 1
            segmentCalls[url] = n
            return when {
                segmentTerminal != null -> segmentTerminal
                n <= (failSegmentCalls[url] ?: 0) -> {
                    // A mid-body drop: partial bytes land, then failure.
                    partFile.writeBytes(segments.getValue(url).copyOf(10))
                    HlsFailKind.RETRYABLE
                }
                else -> {
                    partFile.writeBytes(segments.getValue(url))
                    null
                }
            }
        }

        fun encryptFile(plain: File, target: File): Boolean {
            target.writeBytes(plain.readBytes() + ByteArray(28) { 7 })
            return true
        }

        fun encryptBytes(bytes: ByteArray, target: File): Boolean {
            target.writeBytes(bytes + ByteArray(28) { 7 })
            return true
        }

        fun downloader(): HlsTreeDownloader = HlsTreeDownloader(
            fetchText = ::fetchText,
            fetchSegment = ::fetchSegment,
            encryptFile = ::encryptFile,
            encryptBytes = ::encryptBytes,
            sleepMs = { sleeps += it },
            delayMs = { attemptDelays += it }
        )
    }

    @Test
    fun twoInterruptions_resumeAcrossAttempts_andCompleteByteExact() = runTest {
        val dir = Files.createTempDirectory("hls-resume").toFile()
        val tmpDir = File(dir, "vid1.dltmp")
        // Interruption 1 (attempt 1): seg720b fails all of its
        // per-segment tries (1 + SEGMENT_MAX_RETRIES = 3 calls).
        // Interruption 2 (attempt 2): the v360 playlist fails all
        // of its tries the same way. seg720c additionally drops
        // twice inside attempt 1 and lands on its third try —
        // per-segment retry recovering WITHOUT failing the attempt
        // is part of the contract.
        val fake = FakeHlsTransport(
            playlists = playlists,
            segments = segments,
            failTextCalls = mapOf(v360Url to 3),
            failSegmentCalls = mapOf(
                "https://example.test/lib/vid1/seg720b.ts" to 3,
                "https://example.test/lib/vid1/seg720c.ts" to 2
            )
        )

        val result = fake.downloader().download(tmpDir, masterUrl, expectedTotal) {}

        if (result !is HlsTreeDownloader.Result.Done) {
            fail("the interrupted download must complete, was: $result")
        }
        val done = result as HlsTreeDownloader.Result.Done
        // Integrity: the recorded plaintext total is exact, and
        // every file's recorded size is its true plaintext size.
        assertEquals(expectedTotal, done.meta.values.sum())
        assertEquals(
            segments.values.sumOf { it.size.toLong() },
            done.meta.filterKeys { it.endsWith(".ts") }.values.sum()
        )
        // Resume proof: segments stored by earlier attempts were
        // fetched exactly ONCE across all three attempts.
        assertEquals(1, fake.segmentCalls["https://example.test/lib/vid1/seg720a.ts"])
        assertEquals(1, fake.segmentCalls["https://example.test/lib/vid1/seg360a.ts"])
        assertEquals(1, fake.segmentCalls["https://example.test/lib/vid1/seg360b.ts"])
        // The twice-dropped segment: 2 drops + 1 success, once.
        assertEquals(3, fake.segmentCalls["https://example.test/lib/vid1/seg720c.ts"])
        // seg720b: 3 failed calls in attempt 1 + 1 success in 2.
        assertEquals(4, fake.segmentCalls["https://example.test/lib/vid1/seg720b.ts"])
        // Playlists are re-read per attempt (enumeration), the
        // v360 one additionally burned its 3 failing tries in
        // attempt 2 before succeeding in attempt 3.
        assertEquals(3, fake.textCalls[masterUrl])
        assertEquals(3, fake.textCalls[v720Url])
        assertEquals(4, fake.textCalls[v360Url])
        // Backoff: per-fetch sleeps follow the policy table
        // (2s, 5s per exhausted/recovering fetch, in call order:
        // seg720b 2s+5s and seg720c 2s+5s in attempt 1 — parallel
        // order between them is not asserted, only the multiset —
        // then the v360 playlist's 2s+5s in attempt 2).
        assertEquals(
            listOf(2_000L, 2_000L, 5_000L, 5_000L, 2_000L, 5_000L).sorted(),
            fake.sleeps.sorted()
        )
        // Whole-attempt backoff: 2s after attempt 1, 5s after 2.
        assertEquals(
            listOf(
                SectionDownloadRetryPolicy.backoffMs(1),
                SectionDownloadRetryPolicy.backoffMs(2)
            ),
            fake.attemptDelays
        )
        // On-disk tree: every file present at plaintext + 28, no
        // transient .part files left behind.
        val onDisk = tmpDir.listFiles()?.map { it.name }?.toSet() ?: emptySet()
        assertTrue(onDisk.containsAll(done.meta.keys))
        for ((name, plainSize) in done.meta) {
            assertEquals(plainSize + 28L, File(tmpDir, name).length())
        }
        assertFalse(onDisk.any { it.endsWith(".part") })
    }

    @Test
    fun terminalDecision_attemptedOnce_andWipesTempTree() = runTest {
        val dir = Files.createTempDirectory("hls-terminal").toFile()
        val tmpDir = File(dir, "vid1.dltmp")
        val fake = FakeHlsTransport(
            playlists = playlists,
            segments = segments,
            segmentTerminal = HlsFailKind.NEEDS_CODE
        )

        val result = fake.downloader().download(tmpDir, masterUrl, expectedTotal) {}

        if (result !is HlsTreeDownloader.Result.Failed) {
            fail("a terminal decision must fail the download, was: $result")
        }
        val failed = result as HlsTreeDownloader.Result.Failed
        assertTrue(failed.terminal)
        // One call per segment of the first variant (the batch
        // settles in parallel), zero retries, no attempt backoff.
        assertEquals(3, fake.segmentCalls.values.sum())
        assertTrue(fake.sleeps.isEmpty())
        assertTrue(fake.attemptDelays.isEmpty())
        // The unusable temp tree is gone.
        assertFalse(tmpDir.exists())
    }

    @Test
    fun staleProgressRecord_isNeverResumedFrom() = runTest {
        val dir = Files.createTempDirectory("hls-stale").toFile()
        val tmpDir = File(dir, "vid1.dltmp")
        tmpDir.mkdirs()
        // A progress record bound to a DIFFERENT promised total
        // (another version of the item), plus a junk file that a
        // naive resume might trust.
        File(tmpDir, "hls_progress.tsv").writeText(
            "#v1\t999999\t$masterUrl\nseg720a.ts\t1000\n"
        )
        File(tmpDir, "seg720a.ts").writeBytes(ByteArray(1_028) { 3 })
        val fake = FakeHlsTransport(playlists = playlists, segments = segments)

        val result = fake.downloader().download(tmpDir, masterUrl, expectedTotal) {}

        assertTrue(result is HlsTreeDownloader.Result.Done)
        // seg720a was fetched fresh — the stale record was ignored.
        assertEquals(1, fake.segmentCalls["https://example.test/lib/vid1/seg720a.ts"])
        assertEquals(
            expectedTotal,
            (result as HlsTreeDownloader.Result.Done).meta.values.sum()
        )
    }
}
