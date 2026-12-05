package sy.medpro.watani.data

import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.security.MessageDigest
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody

/**
 * D-31.1 — Range resume for [DavidsonStore.streamToTemp], moved
 * to this sibling file (file-length gate): a failed booklet
 * transfer no longer restarts from byte 0. The temp a previous
 * attempt left behind is resumed with `Range: bytes=N-`, the
 * sha256 digest is rebuilt by reading the kept bytes back through
 * it, and only then is the remainder streamed — so the returned
 * (written, sha256[:16], contentLength) triple always describes
 * the COMPLETE file, exactly as
 * [DavidsonAccess.downloadMatchesManifest] expects.
 *
 * Server answers, decided by the shared [RangeResumePolicy]
 * (the same pure policy the section/booklet paths use):
 *  - 206 with a Content-Range starting at N: append at N.
 *  - 200 (Range ignored): truncate and stream fresh, same call.
 *  - 416, or a 206 whose range does not start at N: the temp is
 *    discarded and the stream restarts from zero, same call.
 * Any other failure returns null with the partial KEPT, so the
 * caller's bounded retry loop resumes from it; verification
 * failure still discards the temp at the caller, as before.
 */

/** One pass outcome: the completed triple, or null plus whether
 * the temp proved stale and the pass must restart from zero. */
internal data class DavidsonStreamStep(
    val result: Triple<Long, String?, Long>?,
    val retryFresh: Boolean
)

/** The pump parameters of one resumed stream pass. */
internal data class DavidsonPumpSpec(
    val tmp: File,
    val append: Boolean,
    val start: Long,
    val digest: MessageDigest,
    val bufferBytes: Int
)

/** Streams [url] to [tmp], resuming from the temp's current
 * length when one is kept; null on any transport failure.
 * The runCatching shell is the moved §1.1 catch of the original
 * streamToTemp body: every transport/IO failure inside a pass
 * collapses to the same null the callers already handle. */
internal fun streamDavidsonToTemp(
    client: OkHttpClient,
    url: String,
    tmp: File,
    bufferBytes: Int
): Triple<Long, String?, Long>? = runCatching {
    var step = streamDavidsonOnce(client, url, tmp, resumeOffsetOf(tmp), bufferBytes)
    if (step.retryFresh) {
        tmp.delete()
        step = streamDavidsonOnce(client, url, tmp, 0L, bufferBytes)
    }
    if (step.retryFresh) null else step.result
}.getOrNull()

/** The offset a kept temp resumes from (0 when absent). */
private fun resumeOffsetOf(tmp: File): Long = if (tmp.isFile) tmp.length() else 0L

/** One HTTP pass against [tmp], resuming at [resumeFrom]. */
private fun streamDavidsonOnce(
    client: OkHttpClient,
    url: String,
    tmp: File,
    resumeFrom: Long,
    bufferBytes: Int
): DavidsonStreamStep {
    val builder = Request.Builder().url(url).get()
    if (resumeFrom > 0L) builder.header("Range", "bytes=$resumeFrom-")
    return client.newCall(builder.build()).execute().use { resp ->
        val decision = RangeResumePolicy.decideAppend(
            resp.code,
            RangeResumePolicy.parseContentRangeStart(resp.header("Content-Range")),
            resumeFrom
        )
        when (decision) {
            RangeResumePolicy.AppendDecision.DISCARD_AND_RETRY,
            RangeResumePolicy.AppendDecision.REJECT_AND_RETRY ->
                DavidsonStreamStep(null, retryFresh = true)
            else -> streamDavidsonBody(resp, tmp, decision, resumeFrom, bufferBytes)
        }
    }
}

/** Streams one decided response body into [tmp]: appends at
 * [resumeFrom] (digest re-seeded from the kept bytes first) or
 * truncates and streams fresh on a 200. */
private fun streamDavidsonBody(
    resp: Response,
    tmp: File,
    decision: RangeResumePolicy.AppendDecision,
    resumeFrom: Long,
    bufferBytes: Int
): DavidsonStreamStep {
    val body = resp.body
    return if (!resp.isSuccessful || body == null) {
        DavidsonStreamStep(null, retryFresh = false)
    } else {
        val append = decision == RangeResumePolicy.AppendDecision.APPEND
        val digest = MessageDigest.getInstance("SHA-256")
        val seeded = !append ||
            runCatching { seedDigestFromTemp(tmp, digest, bufferBytes) }.getOrDefault(false)
        if (!seeded) {
            DavidsonStreamStep(null, retryFresh = true)
        } else {
            val spec = DavidsonPumpSpec(tmp, append, if (append) resumeFrom else 0L, digest, bufferBytes)
            val written = pumpDavidsonBody(body, spec)
            val sha16 = digest.digest().joinToString("") { "%02x".format(it) }
                .substring(0, MANIFEST_HASH_LENGTH)
            val total = davidsonTotalLength(
                append,
                resumeFrom,
                body.contentLength(),
                RangeResumePolicy.parseContentRangeTotal(resp.header("Content-Range"))
            )
            DavidsonStreamStep(Triple(written, sha16, total), retryFresh = false)
        }
    }
}

/** Feeds the kept temp bytes through [digest] so an appended
 * stream's fingerprint covers the whole file; false when the
 * temp cannot be read back in full (it is then stale). */
internal fun seedDigestFromTemp(tmp: File, digest: MessageDigest, bufferBytes: Int): Boolean {
    val expected = tmp.length()
    var read = 0L
    tmp.inputStream().use { input ->
        val buffer = ByteArray(bufferBytes)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            digest.update(buffer, 0, n)
            read += n
        }
    }
    return read == expected
}

/** Pumps [body] into the temp (append per spec), updating the
 * digest; returns the total bytes now in the file. The inner
 * read/write loop lives in [pumpDavidsonLoop] so this shell's
 * block nesting stays shallow (detekt NestedBlockDepth, run
 * 47476571244). */
private fun pumpDavidsonBody(body: ResponseBody, spec: DavidsonPumpSpec): Long {
    return body.byteStream().use { input ->
        FileOutputStream(spec.tmp, spec.append).use { out ->
            val written = pumpDavidsonLoop(input, out, spec)
            out.flush()
            written
        }
    }
}

/** The read/write loop of [pumpDavidsonBody], extracted
 * verbatim: copies [input] into [out] chunk by chunk, feeding
 * every chunk through the spec's digest; returns the total
 * bytes now in the file (the spec's start offset plus what
 * this pass wrote). */
private fun pumpDavidsonLoop(
    input: InputStream,
    out: FileOutputStream,
    spec: DavidsonPumpSpec
): Long {
    var written = spec.start
    val buffer = ByteArray(spec.bufferBytes)
    while (true) {
        val n = input.read(buffer)
        if (n < 0) break
        out.write(buffer, 0, n)
        spec.digest.update(buffer, 0, n)
        written += n
    }
    return written
}

/** The contentLength the verifier compares against: the
 * COMPLETE file's length. A Content-Range total wins; on a 206
 * without one it is the resume offset plus the body's length
 * (the body alone is only the remaining tail); on a 200 it is
 * the body length itself; unknown stays -1. */
internal fun davidsonTotalLength(
    append: Boolean,
    resumeFrom: Long,
    bodyLength: Long,
    rangeTotal: Long
): Long = when {
    rangeTotal > 0L -> rangeTotal
    bodyLength < 0L -> -1L
    append -> resumeFrom + bodyLength
    else -> bodyLength
}
