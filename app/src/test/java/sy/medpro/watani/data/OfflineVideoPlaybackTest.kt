package sy.medpro.watani.data

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import sy.medpro.watani.ui.library.SubtitleSource
import sy.medpro.watani.ui.library.resolveSubtitleSource
import java.io.File
import java.net.URI
import java.nio.file.Files

/**
 * Offline video playback (Dec 2026): a downloaded HLS video must play
 * fully offline — video + audio + subtitles — with no network call.
 *
 * Root cause pinned here: the playback session's rewritten master
 * playlist referenced its variant playlists by BARE file name
 * (`stemi_360p.m3u8`), but the session variant temps on disk are
 * named with a prefix (`restricted_tmp_hls_<itemId>_stemi_360p.m3u8`),
 * so ExoPlayer resolved the bare name against the master temp to a
 * cache file that does not exist and the variant-playlist load failed
 * with file-not-found. The fix serves the variants through the
 * `watani-enc:///` scheme straight from the encrypted tree
 * ([HlsPlaylistRewrite.rewriteMasterForSession] + the `.m3u8`
 * branch in [EncryptedHlsDataSource]), so no temp file name has to
 * match anything.
 *
 * Pure JVM tests (no Android APIs): the rewrite transforms, the
 * URI-resolution mechanics, the subtitle choice, and the
 * downloader's integrity gates that decide whether a tree may ever
 * count as downloaded. The [EncryptedHlsDataSource] `.m3u8` branch
 * itself needs a Context/Keystore and is covered here only through
 * the pure transform it applies ([HlsPlaylistRewrite.rewriteVariant]).
 */
class OfflineVideoPlaybackTest {

    private val master = """
        #EXTM3U
        #EXT-X-VERSION:3
        #EXT-X-STREAM-INF:BANDWIDTH=800000,RESOLUTION=640x360
        stemi_360p.m3u8
        #EXT-X-STREAM-INF:BANDWIDTH=2500000,RESOLUTION=1280x720
        stemi_720p.m3u8
    """.trimIndent()

    private val variant = """
        #EXTM3U
        #EXT-X-VERSION:3
        #EXT-X-TARGETDURATION:10
        #EXT-X-MEDIA-SEQUENCE:0
        #EXTINF:10.000,
        seg_000.ts
        #EXTINF:9.967,
        https://watani-content.pages.dev/v1/library/cardiology/stemi/seg_001.ts
        #EXT-X-ENDLIST
    """.trimIndent()

    companion object {
        private const val singleMasterUrl = "https://example.test/lib/vid9/master.m3u8"
        private val singleMasterText = """
            #EXTM3U
            #EXT-X-VERSION:3
            #EXT-X-TARGETDURATION:10
            #EXT-X-MEDIA-SEQUENCE:0
            #EXTINF:10.000,
            seg_000.ts
            #EXT-X-ENDLIST
        """.trimIndent()
        private val segBytes = ByteArray(500) { i -> (i % 251).toByte() }
        private val singleExpectedTotal: Long =
            singleMasterText.toByteArray().size.toLong() + segBytes.size.toLong()
        private const val segUrl = "https://example.test/lib/vid9/seg_000.ts"
    }

    // ------------------------------------------------------------------
    // (a) A downloaded video plays offline from the local tree.
    // ------------------------------------------------------------------

    /** The bug, reproduced as pure URI mechanics: the old master
     * rewrite's bare variant name resolves against the session
     * master temp to a cache file that is NOT the variant temp. */
    @Test
    fun oldMasterRewrite_bareName_resolvesToMissingCacheFile() {
        val out = HlsPlaylistRewrite.rewriteMaster(master)
        assertTrue(out.lines().any { it.trim() == "stemi_360p.m3u8" })
        // The session master temp as the player receives it.
        val masterTempUri =
            URI("file:///cache/restricted_tmp_hls_stemi_master.m3u8")
        // ExoPlayer resolves the bare variant reference against it.
        // (Assert on the path, not the full URI string: Android and
        // JDK URI render the file: scheme's slashes differently.)
        val resolved = masterTempUri.resolve("stemi_360p.m3u8")
        assertTrue(
            "resolved path should end with the bare variant name",
            resolved.path.endsWith("/stemi_360p.m3u8")
        )
        // ...but the real variant temp carries the session prefix.
        val realVariantTempName = "restricted_tmp_hls_stemi_stemi_360p.m3u8"
        assertNotEquals(
            "the resolved file must be the variant temp",
            realVariantTempName,
            resolved.path.substringAfterLast('/')
        )
    }

    /** The fix: the session master references its variants through
     * watani-enc, so the player never resolves a temp file name. */
    @Test
    fun sessionMasterRewrite_variantsBecomeWataniEncUris() {
        val out = HlsPlaylistRewrite.rewriteMasterForSession(master, "stemi")
        assertTrue(out.contains("watani-enc:///stemi/stemi_360p.m3u8"))
        assertTrue(out.contains("watani-enc:///stemi/stemi_720p.m3u8"))
        // No bare variant reference survives.
        assertFalse(out.lines().any { it.trim() == "stemi_360p.m3u8" })
        assertFalse(out.lines().any { it.trim() == "stemi_720p.m3u8" })
        // Structure lines survive verbatim.
        assertTrue(out.contains("#EXT-X-STREAM-INF:BANDWIDTH=800000,RESOLUTION=640x360"))
        assertTrue(out.startsWith("#EXTM3U"))
    }

    @Test
    fun sessionMasterRewrite_absoluteVariantUrlAlsoBecomesWataniEnc() {
        val absMaster = master.replace(
            "stemi_360p.m3u8",
            "https://watani-content.pages.dev/v1/library/cardiology/stemi/stemi_360p.m3u8"
        )
        val out = HlsPlaylistRewrite.rewriteMasterForSession(absMaster, "stemi")
        assertFalse("no origin URL may survive the session rewrite", out.contains("pages.dev"))
        assertTrue(out.contains("watani-enc:///stemi/stemi_360p.m3u8"))
    }

    /** A variant playlist served from the encrypted tree carries no
     * network reference: relative segments and absolute segment URLs
     * alike become watani-enc URIs (the transform the
     * EncryptedHlsDataSource `.m3u8` branch applies after decrypt). */
    @Test
    fun treeServedVariant_noNetworkReferenceSurvives() {
        val out = HlsPlaylistRewrite.rewriteVariant(variant, "stemi")
        assertTrue(out.contains("watani-enc:///stemi/seg_000.ts"))
        assertTrue(out.contains("watani-enc:///stemi/seg_001.ts"))
        assertFalse(out.contains("pages.dev"))
        assertFalse(out.lines().any { it.trim() == "seg_000.ts" })
        assertTrue(out.contains("#EXT-X-ENDLIST"))
    }

    // ------------------------------------------------------------------
    // (b) The local subtitle is used offline.
    // ------------------------------------------------------------------

    @Test
    fun subtitle_localSideCarWinsOverRemoteUrl() {
        val dir = Files.createTempDirectory("offline-sub").toFile()
        val srt = File(dir, "vid.srt").apply {
            writeText("1\n00:00:01,000 --> 00:00:02,000\nمرحبا\n")
        }
        val result = resolveSubtitleSource(srt, "https://example.test/lib/vid.srt")
        assertTrue(result is SubtitleSource.Local)
        assertEquals(srt, (result as SubtitleSource.Local).file)
    }

    @Test
    fun subtitle_noLocalFile_remoteUrlUsed() {
        val missing = File(Files.createTempDirectory("offline-sub2").toFile(), "nope.srt")
        val result = resolveSubtitleSource(missing, "https://example.test/lib/vid.srt")
        assertTrue(result is SubtitleSource.Remote)
        assertEquals("https://example.test/lib/vid.srt", (result as SubtitleSource.Remote).url)
    }

    @Test
    fun subtitle_nothingAvailable_isNone() {
        assertTrue(resolveSubtitleSource(null, null) is SubtitleSource.None)
        assertTrue(resolveSubtitleSource(null, "   ") is SubtitleSource.None)
        val missing = File(Files.createTempDirectory("offline-sub3").toFile(), "nope.srt")
        assertTrue(resolveSubtitleSource(missing, null) is SubtitleSource.None)
    }

    // ------------------------------------------------------------------
    // (c) An incomplete / corrupt tree is rejected, never blessed.
    // ------------------------------------------------------------------

    /** Compact scripted transport + crypto, same shape as
     * HlsDownloadResumeIntegrationTest's fake: the encryptor adds
     * the production 28 overhead bytes (12-byte IV + 16-byte tag). */
    private class FakeHlsTransport {
        val textCalls = mutableMapOf<String, Int>()
        val segmentCalls = mutableMapOf<String, Int>()
        val attemptDelays = mutableListOf<Long>()

        fun fetchText(url: String): HlsTextFetch {
            textCalls[url] = (textCalls[url] ?: 0) + 1
            return if (url == singleMasterUrl) HlsTextFetch.Ok(singleMasterText)
            else HlsTextFetch.Fail(HlsFailKind.RETRYABLE)
        }

        fun fetchSegment(url: String, partFile: File): HlsFailKind? {
            segmentCalls[url] = (segmentCalls[url] ?: 0) + 1
            partFile.writeBytes(segBytes)
            return null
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
            delayMs = { attemptDelays += it }
        )
    }

    /** A tree whose recorded plaintext total does not equal the
     * promised size never completes: the size gate fails every
     * resumed attempt and the download ends Failed (not terminal —
     * the temp tree is kept for a manual retry), so it is never
     * renamed into place and never shows as downloaded. The
     * segments fetched once in the first attempt are NOT fetched
     * again (resume still works while the gate refuses). */
    @Test
    fun incompleteTree_sizeGateRejects_andNeverCompletes() = runTest {
        val dir = Files.createTempDirectory("hls-incomplete").toFile()
        val tmpDir = File(dir, "vid9.dltmp")
        val fake = FakeHlsTransport()

        val result = fake.downloader().download(tmpDir, singleMasterUrl, singleExpectedTotal + 1) {}

        if (result !is HlsTreeDownloader.Result.Failed) {
            fail("a short tree must fail the size gate, was: $result")
        }
        val failed = result as HlsTreeDownloader.Result.Failed
        assertFalse("a size failure keeps the tree for manual retry", failed.terminal)
        assertEquals(SectionDownloadRetryPolicy.MAX_RETRIES, fake.attemptDelays.size)
        assertEquals(1, fake.segmentCalls[segUrl])
    }

    /** A recorded file whose bytes on disk are shorter than
     * plaintext + 28 is dropped from the progress record and
     * refetched — a truncated/corrupt segment is never trusted. */
    @Test
    fun corruptRecordedFile_isDroppedAndRefetched() = runTest {
        val dir = Files.createTempDirectory("hls-corrupt").toFile()
        val tmpDir = File(dir, "vid9.dltmp")
        tmpDir.mkdirs()
        File(tmpDir, "hls_progress.tsv").writeText(
            "#v1\t$singleExpectedTotal\t$singleMasterUrl\nseg_000.ts\t500\n"
        )
        // 10 bytes on disk where 500 + 28 are recorded: corrupt.
        File(tmpDir, "seg_000.ts").writeBytes(ByteArray(10) { 3 })
        val fake = FakeHlsTransport()

        val result = fake.downloader().download(tmpDir, singleMasterUrl, singleExpectedTotal) {}

        if (result !is HlsTreeDownloader.Result.Done) {
            fail("the corrupt record must be refetched and complete, was: $result")
        }
        val done = result as HlsTreeDownloader.Result.Done
        assertEquals(1, fake.segmentCalls[segUrl])
        assertEquals(500L, done.meta.getValue("seg_000.ts"))
        assertEquals(singleExpectedTotal, done.meta.values.sum())
        assertEquals(528L, File(tmpDir, "seg_000.ts").length())
    }
}
