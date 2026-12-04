package sy.medpro.watani.ui.explanation

import okhttp3.Request
import sy.medpro.watani.data.WorkerActivationApi
import java.io.File
import java.io.FileOutputStream

/** One shard-download attempt's verdict (detekt cure, batch 5.3
 * follow-up): [result] is the finished outcome, or null when the
 * attempt must be retried inside the caller's loop. */
internal data class ShardAttemptResult(val result: Result<String>?)

/** One attempt of [ExplanationRepository.downloadShard], verbatim:
 * the resume Range header, the revocation and stale-range paths,
 * and the body copy whose failure keeps the partial for resume. */
@Suppress("TooGenericExceptionCaught")
// T10 documented keep (docs/CATCH_CONVENTION.md): download failures convert to Result.failure with the cause
// preserved — the same conversion the class-level T10 cover gave this code in its old home.
internal fun ExplanationRepository.runShardAttempt(
    baseRequest: Request,
    tempFile: File,
    attempt: Int
): ShardAttemptResult {
    val existingBytes = if (tempFile.exists()) tempFile.length() else 0L
    val builder = baseRequest.newBuilder()
    if (existingBytes > 0) builder.header("Range", "bytes=$existingBytes-")
    val resp = client.newCall(builder.build()).execute()
    return resp.use {
        when {
            it.code == ExplanationRepository.HTTP_UNAUTHORIZED ||
                it.code == ExplanationRepository.HTTP_FORBIDDEN -> {
                // M3: same revocation path as the index fetch.
                WorkerActivationApi.notifyActivationLost(context)
                ShardAttemptResult(Result.failure(Exception("انتهى التفعيل")))
            }
            it.code == ExplanationRepository.HTTP_RANGE_NOT_SATISFIABLE -> {
                // Stale Range — drop the temp and retry from zero once.
                tempFile.delete()
                if (attempt < 2) {
                    ShardAttemptResult(null)
                } else {
                    ShardAttemptResult(
                        Result.failure(Exception("تعذر استئناف تحميل الشرح — أعد المحاولة"))
                    )
                }
            }
            !it.isSuccessful && it.code != ExplanationRepository.HTTP_PARTIAL_CONTENT ->
                ShardAttemptResult(Result.failure(Exception("تعذر تحميل الشرح — تحقق من الاتصال")))
            else -> shardAttemptSuccess(it, tempFile, existingBytes, attempt)
        }
    }
}

/** The success path of one shard attempt, verbatim: restart or
 * resume bookkeeping, the body copy, and the success read-back.
 * A copy failure keeps the partial file for resume and retries
 * inside the call (the next question still resumes from it). */
@Suppress("TooGenericExceptionCaught")
// T10 documented keep (docs/CATCH_CONVENTION.md): download failures convert to Result.failure with the cause
// preserved — the same conversion the class-level T10 cover gave this code in its old home.
private fun ExplanationRepository.shardAttemptSuccess(
    resp: okhttp3.Response,
    tempFile: File,
    existingBytes: Long,
    attempt: Int
): ShardAttemptResult {
    val isPartial = resp.code == ExplanationRepository.HTTP_PARTIAL_CONTENT
    val startBytes = if (isPartial) existingBytes else {
        if (tempFile.exists()) tempFile.delete()
        0L
    }
    val body = resp.body
    val copyError = if (body == null) {
        null
    } else {
        try {
            copyShardBodyToTemp(body.byteStream(), tempFile, startBytes)
            null
        } catch (e: Exception) {
            e
        }
    }
    return when {
        body == null ->
            ShardAttemptResult(Result.failure(Exception("استجابة فارغة من الخادم")))
        copyError == null ->
            ShardAttemptResult(Result.success(tempFile.readText(Charsets.UTF_8)))
        attempt >= 2 -> ShardAttemptResult(Result.failure(copyError))
        else -> ShardAttemptResult(null)
    }
}

/** The byte copy of one shard-download attempt: streams [input]
 * into the resume temp, appending when [startBytes] > 0. Throws
 * on I/O failure — the caller keeps the partial for resume. */
internal fun ExplanationRepository.copyShardBodyToTemp(
    input: java.io.InputStream,
    tempFile: java.io.File,
    startBytes: Long
) {
    input.use { stream ->
        FileOutputStream(tempFile, startBytes > 0).use { output ->
            val buf = ByteArray(ExplanationRepository.BUFFER_SIZE_16K_BYTES)
            var read: Int
            while (stream.read(buf).also { read = it } != -1) {
                output.write(buf, 0, read)
            }
            output.flush()
        }
    }
}
