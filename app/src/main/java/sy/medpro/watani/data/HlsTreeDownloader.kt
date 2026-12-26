package sy.medpro.watani.data

import kotlinx.coroutines.delay
import java.io.File

/** Why one low-level HLS fetch failed (build 1.2.68, library-video
 * resume fix — see the diagnosis in
 * library-video-diagnosis-2026-12-02: the pre-1.2.68 HLS download
 * was all-or-nothing with no resume, so one dropped segment on a
 * flaky connection wiped a 15–80 MB video download). RETRYABLE is
 * network weather; the other three are decisions the network
 * cannot change, mirroring [SectionDownloadRetryPolicy]. */
enum class HlsFailKind { RETRYABLE, AUTH, NEEDS_CODE, INVALID_URL }

/** One playlist-text fetch through the injected transport. */
sealed interface HlsTextFetch {
    class Ok(val text: String) : HlsTextFetch
    class Fail(val kind: HlsFailKind) : HlsTextFetch
}

/**
 * Downloads one HLS tree (master + variant playlists + every
 * segment) into a caller-owned temp dir, encrypted at rest, WITH
 * RESUME (1.2.68):
 *
 *  - Every stored file is recorded in a progress file inside the
 *    temp dir the moment it lands. A later attempt — automatic
 *    retry or the student's next tap — re-reads the record,
 *    verifies each recorded file is still on disk at exactly
 *    plaintext size + [ENCRYPTED_OVERHEAD], and fetches ONLY what
 *    is missing. Nothing already downloaded is fetched again.
 *  - Each segment (and each playlist) is retried on its own with
 *    the [SectionDownloadRetryPolicy] backoff before it may fail
 *    the attempt, and the whole attempt itself is retried under
 *    the same policy (bounded: 1 + MAX_RETRIES attempts), exactly
 *    like section downloads since 1.2.67.
 *  - Terminal decisions (activation revoked / needs a code /
 *    invalid URL / local encryption failure) stop at once and the
 *    temp tree is wiped — resuming it could never succeed. A
 *    retryable exhaustion KEEPS the temp tree, so the student's
 *    manual retry resumes where this run stopped.
 *
 * All transport and cryptography are injected, so the resume
 * contract is Layer-3 testable on the JVM with scripted fakes
 * (HlsDownloadResumeIntegrationTest) while production wires the
 * real OkHttp client and ContentEncryption (WataniRepository).
 * The class performs blocking I/O inside the injected fetchers;
 * callers run it on an I/O dispatcher.
 */
class HlsTreeDownloader(
    private val fetchText: (String) -> HlsTextFetch,
    /** Fetches one segment's plaintext into [partFile]; null on
     * success, else the failure kind. */
    private val fetchSegment: (url: String, partFile: File) -> HlsFailKind?,
    private val encryptFile: (plain: File, target: File) -> Boolean,
    private val encryptBytes: (bytes: ByteArray, target: File) -> Boolean,
    /** Blocking backoff inside one fetch (production: Thread.sleep
     * on the I/O dispatcher; tests record instead). */
    private val sleepMs: (Long) -> Unit,
    /** Backoff between whole attempts (production: coroutine
     * delay; tests record instead). */
    private val delayMs: suspend (Long) -> Unit = { delay(it) }
) {

    sealed interface Result {
        /** Tree complete; [meta] maps file name → plaintext size
         * for every file in the tree (the caller persists it as
         * the tree's integrity meta and renames the dir). */
        class Done(val meta: Map<String, Long>) : Result

        /** [terminal] failures wiped the temp tree; retryable
         * exhaustion kept it for the next resume. */
        class Failed(val message: String, val terminal: Boolean) : Result
    }

    private sealed interface AttemptOutcome {
        class Done(val meta: Map<String, Long>) : AttemptOutcome
        class Retryable(val message: String) : AttemptOutcome
        class Terminal(val message: String) : AttemptOutcome
    }

    private sealed interface FetchVerdict {
        object Stored : FetchVerdict
        object Skipped : FetchVerdict
        class RetryableFail : FetchVerdict
        class TerminalFail(val message: String) : FetchVerdict
    }

    /** Runs attempts under [SectionDownloadRetryPolicy] until the
     * tree completes, a terminal failure lands, or the retries
     * are exhausted. */
    suspend fun download(
        tmpDir: File,
        masterUrl: String,
        expectedTotal: Long,
        onProgress: (Float) -> Unit
    ): Result {
        var retriesUsed = 0
        var result: Result? = null
        while (result == null) {
            when (val outcome = attempt(tmpDir, masterUrl, expectedTotal, onProgress)) {
                is AttemptOutcome.Done -> result = Result.Done(outcome.meta)
                is AttemptOutcome.Terminal -> {
                    tmpDir.deleteRecursively()
                    result = Result.Failed(outcome.message, terminal = true)
                }
                is AttemptOutcome.Retryable -> {
                    if (retriesUsed >= SectionDownloadRetryPolicy.MAX_RETRIES) {
                        result = Result.Failed(outcome.message, terminal = false)
                    } else {
                        retriesUsed++
                        delayMs(SectionDownloadRetryPolicy.backoffMs(retriesUsed))
                    }
                }
            }
        }
        return checkNotNull(result)
    }

    // ----------------------------------------------------------------
    // One attempt: resume from the progress record, fetch the rest.
    // ----------------------------------------------------------------

    /** The attempt-ending outcome of a text fetch, or null when
     * it brought text. */
    private fun TextOutcome.failureOutcome(): AttemptOutcome? = when (this) {
        is TextOutcome.Ok -> null
        is TextOutcome.RetryableFail -> AttemptOutcome.Retryable(MSG_NETWORK)
        is TextOutcome.TerminalFail -> AttemptOutcome.Terminal(message)
    }

    // Guard-clause outcome propagation is the readable shape for
    // this staged pipeline (fetch -> store -> segments -> gate).
    @Suppress("ReturnCount")
    private suspend fun attempt(
        tmpDir: File,
        masterUrl: String,
        expectedTotal: Long,
        onProgress: (Float) -> Unit
    ): AttemptOutcome {
        tmpDir.mkdirs()
        val state = ResumeState(tmpDir, masterUrl, expectedTotal)
        // 1.2.72 D3: a size-less item (expectedTotal == 0 — the
        // live library's one such HLS entry) reports SEGMENT-COUNT
        // progress instead of the byte ratio it cannot compute;
        // without this the whole segment phase reported nothing.
        val progress = AttemptProgress(state, expectedTotal, onProgress)
        val masterFetch = fetchTextWithRetry(masterUrl)
        masterFetch.failureOutcome()?.let { return it }
        val masterText = (masterFetch as TextOutcome.Ok).text
        storePlaylist(state, masterText, playlistFileName(masterUrl))?.let { return it }
        val variantUrls = variantUrlsOf(masterUrl, masterText)
        if (variantUrls.isEmpty()) {
            fetchSegments(state, masterUrl, masterText, progress)
                ?.let { return it }
        }
        for (variantUrl in variantUrls) {
            val variantFetch = fetchTextWithRetry(variantUrl)
            variantFetch.failureOutcome()?.let { return it }
            val variantText = (variantFetch as TextOutcome.Ok).text
            storePlaylist(state, variantText, playlistFileName(variantUrl))?.let { return it }
            fetchSegments(state, variantUrl, variantText, progress)
                ?.let { return it }
        }
        // Integrity: the recorded plaintext total must equal the
        // size the content index promised — the same gate the
        // single-file library flow and the pre-1.2.68 HLS flow ran.
        if (expectedTotal > 0 && state.downloaded() != expectedTotal) {
            return AttemptOutcome.Retryable(MSG_SIZE)
        }
        return AttemptOutcome.Done(state.metaSnapshot())
    }

    /** Stores one playlist encrypted, unless the progress record
     * already holds it. Returns a Terminal outcome to propagate,
     * or null to continue. */
    private fun storePlaylist(
        state: ResumeState,
        text: String,
        fileName: String
    ): AttemptOutcome.Terminal? {
        val bytes = text.toByteArray(Charsets.UTF_8)
        return when {
            state.isRecorded(fileName) -> null
            !encryptBytes(bytes, File(state.tmpDir, fileName)) ->
                AttemptOutcome.Terminal(MSG_ENCRYPT)
            else -> {
                state.record(fileName, bytes.size.toLong())
                null
            }
        }
    }

    /** Fetches every not-yet-recorded segment of one playlist
     * with bounded parallelism. Returns an outcome to propagate
     * when the attempt must stop, or null when the playlist's
     * segments are all in the tree. */
    private suspend fun fetchSegments(
        state: ResumeState,
        playlistUrl: String,
        playlistText: String,
        progress: AttemptProgress
    ): AttemptOutcome? {
        val segUrls = HlsPlaylistRewrite.mediaReferences(playlistText)
            .map { ref -> resolvePlaylistUrl(playlistUrl, ref) }
        if (segUrls.isEmpty()) return null
        progress.addSegments(segUrls.size)
        val verdicts = ParallelFetch.mapBounded(
            segUrls, ParallelFetch.SEGMENT_CONCURRENCY
        ) { segUrl ->
            fetchOneSegment(state, segUrl, progress)
        }
        val terminal = verdicts.filterIsInstance<FetchVerdict.TerminalFail>().firstOrNull()
        return when {
            terminal != null -> AttemptOutcome.Terminal(terminal.message)
            verdicts.any { it is FetchVerdict.RetryableFail } ->
                AttemptOutcome.Retryable(MSG_NETWORK)
            else -> null
        }
    }

    /** One segment end-to-end: skip when recorded, else fetch to
     * a transient `.part` (with its own retries), encrypt into
     * the tree, record it. The fetch and the encryption run
     * outside the state's lock — each segment owns its files;
     * only the bookkeeping is serialized (as pre-1.2.68). */
    // Retry loop with verdict exits — guard clauses keep the
    // retry/terminal bookkeeping readable.
    @Suppress("ReturnCount")
    private fun fetchOneSegment(
        state: ResumeState,
        segUrl: String,
        progress: AttemptProgress
    ): FetchVerdict {
        val fileName = playlistFileName(segUrl)
        if (state.isRecorded(fileName)) {
            // A resume-skipped segment is settled work: it counts
            // toward count-mode progress exactly like a fresh one.
            progress.segmentSkipped()
            return FetchVerdict.Skipped
        }
        val partFile = File(state.tmpDir, "$fileName.part")
        var tries = 0
        while (true) {
            tries++
            val kind = fetchSegment(segUrl, partFile)
            if (kind == null) break
            partFile.delete()
            if (kind != HlsFailKind.RETRYABLE) {
                return FetchVerdict.TerminalFail(messageFor(kind))
            }
            if (tries > SEGMENT_MAX_RETRIES) return FetchVerdict.RetryableFail()
            sleepMs(SectionDownloadRetryPolicy.backoffMs(tries))
        }
        val plainSize = partFile.length()
        val ok = encryptFile(partFile, File(state.tmpDir, fileName))
        partFile.delete()
        if (!ok) return FetchVerdict.TerminalFail(MSG_ENCRYPT)
        state.record(fileName, plainSize)
        progress.segmentStored()
        return FetchVerdict.Stored
    }

    /**
     * One attempt's progress reporting (build 1.2.72, D3).
     *
     * Byte mode (a promised size exists): the recorded-bytes
     * ratio after every stored segment — the pre-1.2.72
     * behaviour, unchanged; resume-skipped segments report
     * nothing, as before.
     *
     * Count mode (no promised size — the live library's one
     * size-less HLS item reported NOTHING for its whole segment
     * phase before this build): the denominator is the segment
     * count of the playlists parsed SO FAR in this attempt (a
     * later variant can only grow it), the numerator the
     * segments settled so far — stored or resume-skipped.
     * Reports are serialized and never move backwards within
     * the attempt: when a new variant's segments grow the
     * denominator mid-round, the bar holds its last value until
     * the count catches up, instead of visibly rewinding.
     * Both modes cap at [PROGRESS_CAP].
     */
    private class AttemptProgress(
        private val state: ResumeState,
        private val expectedTotal: Long,
        private val onProgress: (Float) -> Unit
    ) {
        private var knownSegments = 0
        private var settledSegments = 0
        private var lastReported = 0f

        @Synchronized
        fun addSegments(count: Int) {
            knownSegments += count
        }

        @Synchronized
        fun segmentStored() {
            if (expectedTotal > 0) {
                onProgress(
                    (state.downloaded().toFloat() / expectedTotal)
                        .coerceIn(0f, PROGRESS_CAP)
                )
            } else {
                settledSegments++
                emitCount()
            }
        }

        @Synchronized
        fun segmentSkipped() {
            if (expectedTotal <= 0) {
                settledSegments++
                emitCount()
            }
        }

        private fun emitCount() {
            if (knownSegments <= 0) return
            val value = (settledSegments.toFloat() / knownSegments.toFloat())
                .coerceIn(0f, PROGRESS_CAP)
            if (value > lastReported) {
                lastReported = value
                onProgress(value)
            }
        }
    }

    // ----------------------------------------------------------------
    // Playlist text fetch with its own bounded retries.
    // ----------------------------------------------------------------

    private sealed interface TextOutcome {
        class Ok(val text: String) : TextOutcome
        object RetryableFail : TextOutcome
        class TerminalFail(val message: String) : TextOutcome
    }

    @Suppress("ReturnCount")
    private fun fetchTextWithRetry(url: String): TextOutcome {
        var tries = 0
        while (true) {
            tries++
            when (val fetched = fetchText(url)) {
                is HlsTextFetch.Ok -> return TextOutcome.Ok(fetched.text)
                is HlsTextFetch.Fail -> {
                    if (fetched.kind != HlsFailKind.RETRYABLE) {
                        return TextOutcome.TerminalFail(messageFor(fetched.kind))
                    }
                    if (tries > SEGMENT_MAX_RETRIES) return TextOutcome.RetryableFail
                    sleepMs(SectionDownloadRetryPolicy.backoffMs(tries))
                }
            }
        }
    }

    private fun messageFor(kind: HlsFailKind): String = when (kind) {
        HlsFailKind.AUTH -> MSG_AUTH
        HlsFailKind.NEEDS_CODE -> MSG_NEEDS_CODE
        HlsFailKind.INVALID_URL -> MSG_INVALID_URL
        HlsFailKind.RETRYABLE -> MSG_NETWORK
    }

    // ----------------------------------------------------------------
    // Resume state: the progress record inside the temp tree.
    // ----------------------------------------------------------------

    /**
     * The per-file progress record (`hls_progress.tsv`): a header
     * line binding the record to this item's master URL and
     * promised total, then one `name \t plaintextSize` line per
     * stored file. Loaded at every attempt start; each recorded
     * file is re-verified on disk (length == plaintext +
     * [ENCRYPTED_OVERHEAD]) before it is trusted — a record whose
     * file vanished or shrank is dropped and refetched. A header
     * that does not match this download (stale tree from another
     * item version) wipes the tree and starts clean.
     */
    private class ResumeState(
        val tmpDir: File,
        masterUrl: String,
        expectedTotal: Long
    ) {
        private val lock = Any()
        private val meta = mutableMapOf<String, Long>()
        private val progressFile = File(tmpDir, PROGRESS_NAME)
        private val header = "#v1\t$expectedTotal\t$masterUrl"

        init {
            val lines = if (progressFile.exists()) {
                progressFile.readLines().filter { it.isNotBlank() }
            } else {
                emptyList()
            }
            if (lines.isNotEmpty() && lines.first() == header) {
                for (line in lines.drop(1)) {
                    val parts = line.split('\t')
                    val name = parts.getOrNull(0)
                    val size = parts.getOrNull(1)?.toLongOrNull()
                    if (name != null && size != null) {
                        val f = File(tmpDir, name)
                        if (f.exists() && f.length() == size + ENCRYPTED_OVERHEAD) {
                            meta[name] = size
                        } else {
                            f.delete()
                        }
                    }
                }
            } else {
                // Stale or foreign tree: never resume from it.
                tmpDir.listFiles()?.forEach { it.deleteRecursively() }
                tmpDir.mkdirs()
            }
            persist()
        }

        fun isRecorded(fileName: String): Boolean = synchronized(lock) {
            meta.containsKey(fileName)
        }

        fun downloaded(): Long = synchronized(lock) { meta.values.sum() }

        fun metaSnapshot(): Map<String, Long> = synchronized(lock) { meta.toMap() }

        fun record(fileName: String, plainSize: Long) {
            synchronized(lock) {
                meta[fileName] = plainSize
                persist()
            }
        }

        private fun persist() {
            val text = buildString {
                append(header).append('\n')
                for ((name, size) in meta) {
                    append(name).append('\t').append(size).append('\n')
                }
            }
            progressFile.writeText(text)
        }
    }

    companion object {
        /** Progress reports cap below 100% — completion is the
         * caller's own signal once the tree is moved into place. */
        const val PROGRESS_CAP: Float = DOWNLOAD_IN_PROGRESS_CAP

        /** Ciphertext growth per stored file (12-byte IV + 16-byte
         * GCM tag) — the same constant [WataniRepository]'s
         * isHlsEncTreeValid verifies against. */
        const val ENCRYPTED_OVERHEAD: Long = 28L

        /** Retries per individual fetch AFTER its first try. */
        const val SEGMENT_MAX_RETRIES: Int = 2

        private const val PROGRESS_NAME = "hls_progress.tsv"

        private const val MSG_NETWORK = "فشل التحميل — تأكد من اتصال الإنترنت."
        private const val MSG_SIZE = "حجم الملف غير مطابق للمتوقع"
        private const val MSG_ENCRYPT = "فشل تشفير الملف"
        private const val MSG_AUTH =
            "انتهى التفعيل على هذا الجهاز — أعد إدخال كود التفعيل."
        private const val MSG_NEEDS_CODE =
            "هذا الملف يحتاج كود تفعيل — فعّل حسابك أولاً."
        private const val MSG_INVALID_URL = "رابط الملف غير صالح"

        private fun resolvePlaylistUrl(baseUrl: String, ref: String): String {
            if (ref.startsWith("http://") || ref.startsWith("https://")) return ref
            return java.net.URL(java.net.URL(baseUrl), ref).toString()
        }

        private fun playlistFileName(url: String): String =
            url.substringAfterLast('/').substringBefore('?')
                .takeIf { it.isNotBlank() } ?: "file"

        private fun variantUrlsOf(masterUrl: String, masterText: String): List<String> {
            val out = mutableListOf<String>()
            val lines = masterText.lines()
            for (i in lines.indices) {
                if (lines[i].startsWith("#EXT-X-STREAM-INF")) {
                    val next = lines.getOrNull(i + 1)?.trim().orEmpty()
                    if (next.isNotEmpty() && !next.startsWith("#")) {
                        out.add(resolvePlaylistUrl(masterUrl, next))
                    }
                }
            }
            return out
        }
    }
}
