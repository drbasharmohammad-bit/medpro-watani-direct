package sy.medpro.watani.integration

import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import sy.medpro.watani.data.HlsFailKind
import sy.medpro.watani.data.HlsTextFetch
import sy.medpro.watani.data.HlsTreeDownloader

/**
 * Layer 3 — build 1.2.72, D3: an HLS item whose library entry
 * carries NO size (vid_567, ارتفاع ضغط الدم — قلبية, is the one
 * such item in the live library) got NO progress at all: the
 * segment phase reported byte ratios only when a total size
 * was promised, so this download sat at 0% until it finished —
 * the same «looks hung» class as the doctor's concepts defect.
 *
 * The fix reports SEGMENT-COUNT progress when the size is
 * absent: after every stored segment, the (segments done /
 * segments known) ratio under the same 0.9 cap the byte mode
 * uses, never moving backwards within an attempt. Byte mode
 * (size present) is untouched — it is pinned by
 * HlsDownloadResumeIntegrationTest.
 */
class HlsCountProgress1272IntegrationTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val masterUrl = "https://example.test/lib/vidnosize/master.m3u8"

    // A media playlist directly under the master URL (no
    // variants): four segments.
    private val masterText = """
        #EXTM3U
        #EXTINF:4.0,
        seg0.ts
        #EXTINF:4.0,
        seg1.ts
        #EXTINF:4.0,
        seg2.ts
        #EXTINF:4.0,
        seg3.ts
    """.trimIndent()

    private fun segBytes(seed: Int, size: Int): ByteArray =
        ByteArray(size) { i -> ((seed * 31 + i) % 251).toByte() }

    private val segments: Map<String, ByteArray> = mapOf(
        "https://example.test/lib/vidnosize/seg0.ts" to segBytes(1, 1_000),
        "https://example.test/lib/vidnosize/seg1.ts" to segBytes(2, 2_000),
        "https://example.test/lib/vidnosize/seg2.ts" to segBytes(3, 3_000),
        "https://example.test/lib/vidnosize/seg3.ts" to segBytes(4, 4_000)
    )

    private class FakeTransport(
        private val masterText: String,
        private val segments: Map<String, ByteArray>,
        private val failSegmentCalls: Map<String, Int> = emptyMap()
    ) {
        val segmentCalls = mutableMapOf<String, Int>()

        fun fetchText(url: String): HlsTextFetch =
            if (url.endsWith("master.m3u8")) HlsTextFetch.Ok(masterText)
            else HlsTextFetch.Fail(HlsFailKind.RETRYABLE)

        fun fetchSegment(url: String, partFile: File): HlsFailKind? {
            val n = (segmentCalls[url] ?: 0) + 1
            segmentCalls[url] = n
            return if (n <= (failSegmentCalls[url] ?: 0)) {
                partFile.writeBytes(segments.getValue(url).copyOf(10))
                HlsFailKind.RETRYABLE
            } else {
                partFile.writeBytes(segments.getValue(url))
                null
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
            sleepMs = {},
            delayMs = {}
        )
    }

    @Test
    fun noSize_progressCountsSegments_monotonicToTheCap() = runTest {
        val fake = FakeTransport(masterText, segments)
        val tmpDir = File(tmp.root, "tree")
        val progress = mutableListOf<Float>()

        val result = fake.downloader().download(
            tmpDir = tmpDir,
            masterUrl = masterUrl,
            expectedTotal = 0L
        ) { progress += it }

        assertTrue(result is HlsTreeDownloader.Result.Done)
        assertTrue(
            "count progress must be reported during the segment phase, was: $progress",
            progress.size >= 2
        )
        assertTrue(
            "progress never exceeds the cap",
            progress.all { it in 0f..HlsTreeDownloader.PROGRESS_CAP }
        )
        assertTrue(
            "progress is monotonic within the attempt, was: $progress",
            progress == progress.sorted()
        )
        // 2 of 4 segments settled → the half-way ratio (0.5)
        // fired at some point (per-segment reports are
        // serialized, exactly like byte mode's ratio).
        assertTrue(
            "the half-way count report (2/4) must appear, was: $progress",
            progress.any { kotlin.math.abs(it - 0.5f) < 0.001f }
        )
        assertEquals(
            "the last report reaches the cap when every segment is in",
            HlsTreeDownloader.PROGRESS_CAP,
            progress.last(),
            0.001f
        )
    }

    @Test
    fun noSize_retryableSegmentFailure_stillEndsAtTheCap() = runTest {
        val fake = FakeTransport(
            masterText,
            segments,
            failSegmentCalls = mapOf("https://example.test/lib/vidnosize/seg2.ts" to 1)
        )
        val tmpDir = File(tmp.root, "tree2")
        val progress = mutableListOf<Float>()

        val result = fake.downloader().download(
            tmpDir = tmpDir,
            masterUrl = masterUrl,
            expectedTotal = 0L
        ) { progress += it }

        assertTrue(result is HlsTreeDownloader.Result.Done)
        assertTrue(progress.isNotEmpty())
        assertEquals(progress.sorted(), progress)
        assertEquals(HlsTreeDownloader.PROGRESS_CAP, progress.last(), 0.001f)
    }
}
