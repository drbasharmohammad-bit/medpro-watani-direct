package sy.medpro.watani.data

import java.io.File

/** Outcome of one resumable fetch attempt (batch 5.1: moved out of
 * WataniRepository so the attemptFetch extraction children can share
 * it; the class body is the verbatim nested enum). */
internal enum class FetchOutcome { Done, StalePartial }

/** Batch 5.1: the values the attemptFetch stream seam passes onward
 * (keeps every extraction child at five parameters or fewer). */
internal class AttemptFetchCopyRequest(
    val resp: okhttp3.Response,
    val body: okhttp3.ResponseBody,
    val decision: RangeResumePolicy.AppendDecision,
    val tempFile: File,
    val expectedSize: Long,
    val offset: Long
)

/** Batch 5.1 extraction child of attemptFetch: the resume-offset
 * head. Returns the finished outcome when the temp already holds
 * the whole file, else null plus the offset to resume from. */
internal fun WataniRepository.attemptFetchIOException(
    tempFile: File,
    expectedSize: Long
): Pair<FetchOutcome?, Long> {
    var offset = if (tempFile.exists()) tempFile.length() else 0L
    if (expectedSize > 0 && offset > expectedSize) {
        tempFile.delete()
        offset = 0L
    }
    // A previous attempt completed the temp and died
    // before installing it: it is already whole.
    val done = if (expectedSize > 0 && offset == expectedSize && offset > 0L) FetchOutcome.Done else null
    return done to offset
}

/** Batch 5.1 extraction child of attemptFetch: builds the (ranged)
 * request, executes it and classifies the response head. */
internal fun WataniRepository.attemptFetchException(
    base: okhttp3.Request,
    tempFile: File,
    expectedSize: Long,
    offset: Long,
    onProgress: (Float) -> Unit
): FetchOutcome {
    val builder = base.newBuilder()
    if (offset > 0L) builder.header("Range", "bytes=$offset-")
    return client.newCall(builder.build()).execute().use { resp ->
        when {
            resp.code == WataniRepository.HTTP_RANGE_NOT_SATISFIABLE -> FetchOutcome.StalePartial
            !resp.isSuccessful -> throw java.io.IOException("HTTP ${resp.code}")
            else -> {
                val body = resp.body
                    ?: throw java.io.IOException("empty body")
                val decision = RangeResumePolicy.decideAppend(
                    resp.code,
                    RangeResumePolicy.parseContentRangeStart(
                        resp.header("Content-Range")
                    ),
                    offset
                )
                attemptFetchFileOutputStream(
                    AttemptFetchCopyRequest(resp, body, decision, tempFile, expectedSize, offset),
                    onProgress
                )
            }
        }
    }
}

/** Batch 5.1 extraction child of attemptFetch: the append/discard
 * decision, the total-size computation and the short-read check. */
internal fun WataniRepository.attemptFetchFileOutputStream(
    request: AttemptFetchCopyRequest,
    onProgress: (Float) -> Unit
): FetchOutcome {
    val resp = request.resp
    val body = request.body
    val decision = request.decision
    val tempFile = request.tempFile
    val expectedSize = request.expectedSize
    val offset = request.offset
    return when (decision) {
        RangeResumePolicy.AppendDecision.DISCARD_AND_RETRY,
        RangeResumePolicy.AppendDecision.REJECT_AND_RETRY ->
            FetchOutcome.StalePartial
        else -> {
            val append =
                decision == RangeResumePolicy.AppendDecision.APPEND
            val startOffset = if (append) offset else 0L
            val total = when {
                expectedSize > 0L -> expectedSize
                append -> RangeResumePolicy
                    .parseContentRangeTotal(resp.header("Content-Range"))
                    .takeIf { it > 0L } ?: -1L
                else -> body.contentLength()
            }
            val downloaded = attemptFetchRange(request, append, startOffset, total, onProgress)
            if (total > 0L && downloaded != total) {
                throw java.io.IOException(
                    "short read: $downloaded of $total"
                )
            }
            FetchOutcome.Done
        }
    }
}

/** Batch 5.1 extraction child of attemptFetch: opens the body and
 * the temp streams and runs the byte copy. */
internal fun WataniRepository.attemptFetchRange(
    request: AttemptFetchCopyRequest,
    append: Boolean,
    startOffset: Long,
    total: Long,
    onProgress: (Float) -> Unit
): Long = request.body.byteStream().use { input ->
    java.io.FileOutputStream(request.tempFile, append).use { out ->
        attemptFetchCopy(input, out, startOffset, total, onProgress)
    }
}

/** Batch 5.1 extraction child of attemptFetch: the chunk copy loop
 * itself (kept apart so its nesting stays within limits). */
internal fun WataniRepository.attemptFetchCopy(
    input: java.io.InputStream,
    out: java.io.FileOutputStream,
    startOffset: Long,
    total: Long,
    onProgress: (Float) -> Unit
): Long {
    val buffer = ByteArray(WataniRepository.COPY_BUFFER_BYTES)
    var downloaded = startOffset
    while (true) {
        val n = input.read(buffer)
        if (n < 0) break
        out.write(buffer, 0, n)
        downloaded += n
        if (total > 0L) {
            onProgress(
                (downloaded.toFloat() / total.toFloat())
                    .coerceIn(0f, 1f)
            )
        }
    }
    return downloaded
}

/** Batch 5.1 extraction child of downloadLibraryItem: the byte copy
 * loop itself (kept apart so its nesting stays within limits). */
internal fun WataniRepository.copyLibraryBody(
    input: java.io.InputStream,
    output: java.io.FileOutputStream,
    startBytes: Long,
    total: Long,
    onProgress: (Float) -> Unit
) {
    val buf = ByteArray(WataniRepository.BUFFER_SIZE_16K_BYTES)
    var copied = startBytes
    var read: Int
    while (input.read(buf).also { read = it } != -1) {
        output.write(buf, 0, read)
        copied += read
        if (total > 0) onProgress((copied.toFloat() / total).coerceIn(0f, WataniRepository.CONCEPTS_SECTION_PROGRESS_SHARE))
    }
    output.flush()
}
