package sy.medpro.watani.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

// Wave 5 cluster 5 batch 5.2: the booklet download attempt loop
// moved verbatim out of BookletDownloadManager.startDownload
// (BookletData.kt) into this sibling file — same package, same
// behaviour. The manager's client, in-flight call registry and
// progress callback are passed in; the retry/resume policy is
// unchanged (1.2.70 D4: bounded attempts under
// SectionDownloadRetryPolicy, the partial KEPT on every network
// failure and resumed by Range, deleted ONLY on verification
// failure or explicit delete()).

/** Wave5-C4: named constants (values byte-identical). */
private const val HTTP_RANGE_NOT_SATISFIABLE = 416
private const val DOWNLOAD_BUFFER_BYTES = 16 * 1024

/** Outcome of one download attempt inside the retry loop. */
internal enum class BookletAttemptOutcome {
    INSTALLED,
    STALE_PARTIAL
}

/** The bounded retry loop of one booklet download: repeats
 * [attemptBookletDownloadOnce] until it installs, converting a
 * stale partial and every IOException into the shared
 * attempt/backoff bookkeeping of the original loop. */
internal suspend fun CoroutineScope.downloadBookletWithRetries(
    client: OkHttpClient,
    calls: ConcurrentHashMap<String, Call>,
    path: String,
    expectedSize: Long,
    target: File,
    temp: File,
    onProgress: (Float) -> Unit
) {
    var attempt = 0
    var lastError: Exception? = null
    var installed = false
    while (!installed) {
        try {
            when (
                attemptBookletDownloadOnce(
                    client, calls, path, expectedSize, target, temp, onProgress
                )
            ) {
                BookletAttemptOutcome.INSTALLED -> installed = true
                BookletAttemptOutcome.STALE_PARTIAL -> {
                    temp.delete()
                    attempt++
                    bookletRetryOrThrow(
                        attempt, lastError ?: IOException("تعذر إكمال تنزيل الكتيّب")
                    )
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: IOException) {
            // Network failure: partial KEPT for resume.
            lastError = e
            attempt++
            bookletRetryOrThrow(attempt, e)
        }
    }
}

/** The shared retry tail of the download loop: throws [error]
 * once the bounded attempts are exhausted, otherwise backs off
 * for the next attempt. */
private suspend fun bookletRetryOrThrow(attempt: Int, error: Exception) {
    if (attempt > SectionDownloadRetryPolicy.MAX_RETRIES) throw error
    delay(SectionDownloadRetryPolicy.backoffMs(attempt))
}

/** One attempt: resume from the temp's current offset (or
 * verify it in place when a previous attempt completed it and
 * died before installing), then run one HTTP fetch. */
internal suspend fun CoroutineScope.attemptBookletDownloadOnce(
    client: OkHttpClient,
    calls: ConcurrentHashMap<String, Call>,
    path: String,
    expectedSize: Long,
    target: File,
    temp: File,
    onProgress: (Float) -> Unit
): BookletAttemptOutcome {
    var offset = if (temp.exists()) temp.length() else 0L
    if (expectedSize > 0 && offset > expectedSize) {
        temp.delete()
        offset = 0L
    }
    if (expectedSize > 0 && offset == expectedSize && offset > 0L) {
        // A previous attempt completed the temp
        // and died before installing: fall through
        // to verification with no network at all.
        verifyAndInstall(temp, target, expectedSize)
        return BookletAttemptOutcome.INSTALLED
    }
    val requestBuilder = Request.Builder()
        .url(WataniApi.BASE_URL + path)
    if (offset > 0L) {
        requestBuilder.header("Range", "bytes=$offset-")
    }
    val call = client.newCall(requestBuilder.build())
    calls[path] = call
    val stalePartial = call.execute().use { response ->
        handleBookletResponse(response, temp, offset, expectedSize, onProgress)
    }
    calls.remove(path)
    return if (stalePartial) {
        BookletAttemptOutcome.STALE_PARTIAL
    } else {
        verifyAndInstall(temp, target, expectedSize)
        BookletAttemptOutcome.INSTALLED
    }
}

/** Response handling of one attempt: true when the partial on
 * disk is stale and the attempt must restart from zero. */
internal suspend fun CoroutineScope.handleBookletResponse(
    response: Response,
    temp: File,
    offset: Long,
    expectedSize: Long,
    onProgress: (Float) -> Unit
): Boolean = when {
    response.code == HTTP_RANGE_NOT_SATISFIABLE -> true
    !response.isSuccessful -> throw IOException("HTTP ${response.code}")
    else -> {
        val body = response.body
            ?: throw IOException("استجابة فارغة من الخادم")
        val decision = RangeResumePolicy.decideAppend(
            response.code,
            RangeResumePolicy.parseContentRangeStart(
                response.header("Content-Range")
            ),
            offset
        )
        when (decision) {
            RangeResumePolicy.AppendDecision.DISCARD_AND_RETRY,
            RangeResumePolicy.AppendDecision.REJECT_AND_RETRY -> true
            else -> {
                val append = decision ==
                    RangeResumePolicy.AppendDecision.APPEND
                val totalBytes = bookletTotalBytes(response, body, append, expectedSize)
                copyBookletBodyToTemp(
                    body, temp, append, if (!append) 0L else offset, totalBytes, onProgress
                )
                false
            }
        }
    }
}

/** The byte total the progress fraction is measured against. */
private fun bookletTotalBytes(
    response: Response,
    body: ResponseBody,
    append: Boolean,
    expectedSize: Long
): Long = when {
    expectedSize > 0 -> expectedSize
    append -> RangeResumePolicy.parseContentRangeTotal(
        response.header("Content-Range")
    ).takeIf { it > 0 } ?: -1L
    body.contentLength() > 0 -> body.contentLength()
    else -> -1L
}

/** Streams [body] into the temp file (appending on a Range
 * resume), reporting progress and failing on a short read. */
internal suspend fun CoroutineScope.copyBookletBodyToTemp(
    body: ResponseBody,
    temp: File,
    append: Boolean,
    offset: Long,
    totalBytes: Long,
    onProgress: (Float) -> Unit
) {
    body.byteStream().use { input ->
        FileOutputStream(temp, append).use { output ->
            val buffer = ByteArray(DOWNLOAD_BUFFER_BYTES)
            var readSoFar = offset
            while (true) {
                if (!isActive) {
                    throw kotlinx.coroutines.CancellationException(
                        "cancelled"
                    )
                }
                val n = input.read(buffer)
                if (n < 0) break
                output.write(buffer, 0, n)
                readSoFar += n
                if (totalBytes > 0) {
                    onProgress(
                        (readSoFar.toFloat() / totalBytes.toFloat())
                            .coerceIn(0f, 1f)
                    )
                }
            }
            if (totalBytes > 0 && readSoFar != totalBytes) {
                throw IOException(
                    "short read: $readSoFar of $totalBytes"
                )
            }
        }
    }
}
