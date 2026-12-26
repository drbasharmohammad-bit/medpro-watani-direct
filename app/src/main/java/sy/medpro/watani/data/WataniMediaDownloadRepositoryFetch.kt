package sy.medpro.watani.data

import java.io.File

/**
 * The unified resumable-fetch attempt chain of [WataniMediaDownloadRepository],
 * moved verbatim out of the class (D16-A TooManyFunctions cure, CI run
 * 47375187208) as same-package extension functions — every call site keeps
 * its receiver shape.
 */

/** N17: one fetch attempt of [fetchToTempResumable] — request,
 * Range negotiation, streaming write and verification — extracted
 * verbatim; the caller keeps only the bounded retry loop and its
 * policy. Returns the attempt's [FetchOutcome]. */
internal fun WataniMediaDownloadRepository.attemptFetch(
    base: okhttp3.Request,
    tempFile: File,
    expectedSize: Long,
    onProgress: (Float) -> Unit
): FetchOutcome {
    val (done, offset) = attemptFetchIOException(tempFile, expectedSize)
    return done ?: attemptFetchException(base, tempFile, expectedSize, offset, onProgress)
}

/** Batch 5.1 extraction child of attemptFetch: the resume-offset
 * head. Returns the finished outcome when the temp already holds
 * the whole file, else null plus the offset to resume from. */
private fun WataniMediaDownloadRepository.attemptFetchIOException(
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
private fun WataniMediaDownloadRepository.attemptFetchException(
    base: okhttp3.Request,
    tempFile: File,
    expectedSize: Long,
    offset: Long,
    onProgress: (Float) -> Unit
): FetchOutcome {
    val builder = base.newBuilder()
    if (offset > 0L) builder.header("Range", "bytes=$offset-")
    return host.sectionDownloadClient.newCall(builder.build()).execute().use { resp ->
        when {
            resp.code == WataniRepository.HTTP_RANGE_NOT_SATISFIABLE -> FetchOutcome.StalePartial
            !resp.isSuccessful -> throw httpDownloadException(
                resp.code, resp.header("Retry-After"), "HTTP ${resp.code}"
            )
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
private fun WataniMediaDownloadRepository.attemptFetchFileOutputStream(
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
private fun WataniMediaDownloadRepository.attemptFetchRange(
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
private fun WataniMediaDownloadRepository.attemptFetchCopy(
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
            // سقف 99٪ حتى يكتمل الفحص والتثبيت بعد النقل.
            onProgress(downloadFraction(downloaded, total))
        }
    }
    return downloaded
}
