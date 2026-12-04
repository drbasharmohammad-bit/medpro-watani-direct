package sy.medpro.watani.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/** The kept partial's two files (Wave 5 cluster 5 batch 5.3:
 * parameter-object cure for streamAttempt's LongParameterList —
 * the `.part` file and its meta sidecar always travel together). */
data class UpdatePartFiles(val part: File, val metaFile: File)

/** One stream attempt's source: the address, the resume offset
 * already resolved for it, and the request builder carrying any
 * Range/If-Range headers. */
data class UpdateStreamSource(
    val url: String,
    val initialOffset: Long,
    val request: Request.Builder
)

/** Everything one stream attempt needs, grouped so the attempt
 * function itself takes a single request object plus the progress
 * callback (batch 5.3 LongParameterList cure). */
data class UpdateStreamAttempt(
    val context: Context,
    val files: UpdatePartFiles,
    val meta: AppUpdate.PartMeta?,
    val source: UpdateStreamSource
)

/** Everything one stream pump needs, grouped so the pump itself
 * takes a single spec object plus the progress callback (detekt
 * cure, batch 5.3 follow-up: LongParameterList). */
data class UpdatePumpSpec(
    val input: java.io.InputStream,
    val part: File,
    val append: Boolean,
    val offset: Long,
    val total: Long
)

/**
 * Stream/download family of the in-app updater (Wave 5 cluster 5
 * batch 5.3: extracted from [AppUpdate] for the TooManyFunctions
 * cure — the pure helpers stay in [AppUpdate], the trust family
 * lives in [AppUpdateTrust], the install intents in
 * [AppUpdateInstall]). The download discipline is unchanged: the
 * partial is KEPT (a `.part` file plus a small meta sidecar) and
 * resumed with Range/If-Range, retries back off per candidate
 * address, and a completed file is installed only after
 * [AppUpdateTrust.isTrustedApk] passes.
 */
object AppUpdateDownload {

    private const val HTTP_RANGE_NOT_SATISFIABLE = 416
    private const val STREAM_BUFFER_BYTES = 64 * 1024

    private const val UPDATE_DIR = "updates"
    private const val UPDATE_FILE = "watani-update.apk"
    private const val PART_FILE = "watani-update.apk.part"
    private const val META_FILE = "watani-update.meta"

    /** Attempts per candidate address before failing over. */
    const val MAX_ATTEMPTS_PER_URL = 4

    // D12/C7: the factory DOWNLOAD profile — and, with it, the SPKI
    // pinning this client never had (the plan's pinning unification
    // for the update client). Deviation by design: the read timeout
    // is the profile's 60 s instead of a bespoke 120 s; a read
    // timeout is a per-read stall detector, and 60 s without a
    // single byte is dead on any link. No call cap, as before.
    private val downloadClient: okhttp3.OkHttpClient =
        sy.medpro.watani.security.NetworkFactory.client(
            sy.medpro.watani.security.NetworkFactory.Profile.DOWNLOAD
        )

    fun updateFile(context: Context): File =
        File(File(context.cacheDir, UPDATE_DIR), UPDATE_FILE)

    /** Downloads the APK from the single given address (kept for
     * API compatibility; the update screen uses the candidate
     * form). */
    suspend fun downloadApk(
        context: Context,
        url: String,
        onProgress: (downloaded: Long, total: Long) -> Unit
    ): File = downloadApkFromCandidates(context, listOf(url), onProgress)

    /** Tries each candidate address in order — up to
     * [MAX_ATTEMPTS_PER_URL] attempts each, resuming the kept
     * partial and backing off between attempts — until one
     * completes the file. Throws the last error when every
     * candidate is exhausted. */
    suspend fun downloadApkFromCandidates(
        context: Context,
        urls: List<String>,
        onProgress: (downloaded: Long, total: Long) -> Unit
    ): File = withContext(Dispatchers.IO) {
        val clean = urls.map { it.trim() }
            .filter { AppUpdate.isApkUrlAllowed(it) }
            .distinct()
        require(clean.isNotEmpty()) { "no trusted update url" }
        var lastError: Exception? = null
        for (url in clean) {
            for (attempt in 0 until MAX_ATTEMPTS_PER_URL) {
                try {
                    if (downloadOnce(context, url, onProgress)) {
                        // Audit fix (21 Nov 2026, SEC-C1): a completed
                        // download is verified against the pinned
                        // release certificate BEFORE it can be handed
                        // to the installer. A mismatch (poisoned mirror,
                        // swapped file) deletes the file and moves on
                        // to the next candidate address; no candidate
                        // may install an APK signed by anyone else.
                        val file = updateFile(context)
                        if (AppUpdateTrust.isTrustedApk(context, file)) {
                            return@withContext file
                        }
                        file.delete()
                        lastError = SecurityException(
                            "update apk signature mismatch"
                        )
                        break
                    }
                } catch (e: IOException) {
                    // T2 (catch convention §1.2/6): only I/O failures are
                    // retried — a programming error cannot be fixed by a
                    // backoff, so any other exception type propagates to
                    // the caller immediately instead of being retried blind.
                    lastError = e
                }
                if (attempt < MAX_ATTEMPTS_PER_URL - 1) {
                    delay(AppUpdate.backoffMs(attempt))
                }
            }
        }
        throw lastError ?: error("update download failed")
    }

    /** The kept partial's sidecar, parsed; null when the sidecar is
     * missing or unreadable (the partial is then discarded). */
    private fun loadPartMeta(metaFile: File): AppUpdate.PartMeta? =
        if (!metaFile.exists()) {
            null
        } else {
            try {
                AppUpdate.parseMeta(metaFile.readText())
            } catch (_: Exception) {
                null
            }
        }

    /** Where this attempt resumes from: the kept partial's offset
     * when it provably belongs to [url]; any other partial (another
     * address, no sidecar, complete-looking or oversized) is
     * deleted here so it is never resumed against this address. */
    private fun resumeOffsetFor(
        part: File,
        metaFile: File,
        meta: AppUpdate.PartMeta?,
        url: String
    ): Long {
        val resumable = meta != null && meta.url == url && part.exists()
        val offset = if (resumable) {
            AppUpdate.resumeOffset(part.length(), meta!!.total)
        } else {
            0L
        }
        when {
            !resumable -> {
                if (part.exists()) part.delete()
                if (metaFile.exists()) metaFile.delete()
            }
            offset == 0L && part.length() > 0L -> part.delete()
        }
        return offset
    }

    /** One download attempt against [url], resuming the kept
     * partial when it provably belongs to this URL. Returns true
     * when the file completed and was promoted to [updateFile];
     * false when the attempt was rejected in a way a fresh attempt
     * can fix (a stale partial answered 416). Throws on I/O and
     * HTTP failures — the caller retries with backoff. */
    private fun downloadOnce(
        context: Context,
        url: String,
        onProgress: (downloaded: Long, total: Long) -> Unit
    ): Boolean {
        val dir = File(context.cacheDir, UPDATE_DIR).apply { mkdirs() }
        val part = File(dir, PART_FILE)
        val metaFile = File(dir, META_FILE)
        val meta = loadPartMeta(metaFile)
        val offset = resumeOffsetFor(part, metaFile, meta, url)

        val request = Request.Builder().url(url).get()
        if (offset > 0L) {
            request.header("Range", "bytes=$offset-")
            if (!meta?.etag.isNullOrBlank()) {
                request.header("If-Range", meta!!.etag)
            }
        }

        return streamAttempt(
            UpdateStreamAttempt(
                context = context,
                files = UpdatePartFiles(part, metaFile),
                meta = meta,
                source = UpdateStreamSource(url, offset, request)
            ),
            onProgress
        )
    }

    /** N1: one HTTP attempt's streaming body, extracted from
     * [downloadOnce] (which keeps resume/meta preparation and the
     * promotion of the completed partial). Returns false on a 416
     * (stale partial dropped); throws on I/O and HTTP failures. */
    private fun streamAttempt(
        attempt: UpdateStreamAttempt,
        onProgress: (downloaded: Long, total: Long) -> Unit
    ): Boolean {
        val part = attempt.files.part
        val metaFile = attempt.files.metaFile
        val meta = attempt.meta
        var offset = attempt.source.initialOffset
        downloadClient.newCall(attempt.source.request.build()).execute().use { resp ->
            if (resp.code == HTTP_RANGE_NOT_SATISFIABLE) {
                // The kept partial no longer matches the server's
                // file; drop it so the next attempt starts clean.
                part.delete()
                metaFile.delete()
                return false
            }
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
            val body = resp.body ?: throw IOException("empty body")
            val append = AppUpdate.shouldAppend(resp.code)
            if (!append) offset = 0L
            val total = if (append) {
                AppUpdate.parseContentRangeTotal(resp.header("Content-Range"))
                    .takeIf { it > 0 } ?: meta?.total ?: -1L
            } else {
                body.contentLength()
            }
            // Persist the sidecar before streaming so an interrupted
            // attempt leaves a resumable, attributable partial.
            val etag = resp.header("ETag") ?: meta?.etag.orEmpty()
            try {
                metaFile.writeText(
                    AppUpdate.encodeMeta(AppUpdate.PartMeta(attempt.source.url, etag, total))
                )
            } catch (_: Exception) {
            }
            pumpStreamToPart(
                UpdatePumpSpec(body.byteStream(), part, append, offset, total),
                onProgress
            )
        }

        val target = updateFile(attempt.context)
        if (target.exists()) target.delete()
        if (!part.renameTo(target)) {
            part.copyTo(target, overwrite = true)
            part.delete()
        }
        metaFile.delete()
        return true
    }

    /** The stream copy itself (batch 5.3 extraction: it carried
     * streamAttempt's deepest nesting and its short-read throw):
     * copies the spec's input into the partial — appending when
     * the spec says so — reporting progress per buffer, and
     * returns the total byte count now in the partial. */
    private fun pumpStreamToPart(
        spec: UpdatePumpSpec,
        onProgress: (downloaded: Long, total: Long) -> Unit
    ): Long {
        var downloaded = spec.offset
        spec.input.use { stream ->
            FileOutputStream(spec.part, spec.append).use { out ->
                downloaded = transferPumpBuffers(stream, out, downloaded, spec.total, onProgress)
            }
        }
        if (!AppUpdate.isComplete(downloaded, spec.total)) {
            throw IOException("short read: $downloaded of ${spec.total}")
        }
        return downloaded
    }

    /** The pump's buffer loop, extracted so neither function nests
     * past two levels (detekt cure, batch 5.3 follow-up:
     * NestedBlockDepth): copies until end of stream, reporting
     * progress per buffer, and returns the new byte count. */
    private fun transferPumpBuffers(
        stream: java.io.InputStream,
        out: FileOutputStream,
        start: Long,
        total: Long,
        onProgress: (downloaded: Long, total: Long) -> Unit
    ): Long {
        var downloaded = start
        val buffer = ByteArray(STREAM_BUFFER_BYTES)
        while (true) {
            val n = stream.read(buffer)
            if (n < 0) break
            out.write(buffer, 0, n)
            downloaded += n
            onProgress(downloaded, total)
        }
        out.flush()
        return downloaded
    }
}
