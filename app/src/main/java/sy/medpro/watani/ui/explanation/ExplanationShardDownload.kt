@file:Suppress("MagicNumber", "ReturnCount", "NestedBlockDepth", "CyclomaticComplexMethod", "LongMethod") // 1.2.106 download system
package sy.medpro.watani.ui.explanation

import okhttp3.Request
import sy.medpro.watani.data.RangeResumePolicy
import sy.medpro.watani.data.SectionVerification
import sy.medpro.watani.data.WorkerActivationApi
import sy.medpro.watani.data.httpDownloadException
import java.io.File
import java.io.FileOutputStream

/** One attempt of [ExplanationRepository.downloadShard], verbatim:
 * the resume Range header, the revocation and stale-range paths,
 * and the body copy whose failure keeps the partial for resume. */
@Suppress("TooGenericExceptionCaught")
// T10 documented keep (docs/CATCH_CONVENTION.md): download failures convert to Result.failure with the cause
// preserved — the same conversion the class-level T10 cover gave this code in its old home.
internal fun ExplanationRepository.runShardAttempt(
    baseRequest: Request,
    tempFile: File,
    attempt: Int,
    shardName: String = ""
): ShardAttemptResult {
    val existingBytes = if (tempFile.exists()) tempFile.length() else 0L
    val builder = baseRequest.newBuilder()
    if (existingBytes > 0) builder.header("Range", "bytes=$existingBytes-")
    val resp = client.newCall(builder.build()).execute()
    return resp.use {
        when {
            it.code == ExplanationRepository.HTTP_UNAUTHORIZED ||
                it.code == ExplanationRepository.HTTP_FORBIDDEN -> {
                // No wipe here: downloadShard forces one token
                // renewal and retries; only proven revocation wipes.
                ShardAttemptResult(
                    Result.failure(httpDownloadException(it.code, null, "انتهى التفعيل"))
                )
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
                ShardAttemptResult(
                    Result.failure(
                        httpDownloadException(
                            it.code, it.header("Retry-After"),
                            "تعذر تحميل الشرح — تحقق من الاتصال"
                        )
                    )
                )
            else -> shardAttemptSuccess(it, tempFile, existingBytes, attempt, shardName)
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
    attempt: Int,
    shardName: String = ""
): ShardAttemptResult {
    val isPartial = resp.code == ExplanationRepository.HTTP_PARTIAL_CONTENT
    if (isPartial && RangeResumePolicy.parseContentRangeStart(
            resp.header("Content-Range")
        ) != existingBytes
    ) {
        tempFile.delete()
        return if (attempt < 3) ShardAttemptResult(null)
        else ShardAttemptResult(Result.failure(Exception("تعذر استئناف تحميل الشرح — أعد المحاولة")))
    }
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
    if (body != null && copyError == null) {
        val entry = cachedIndex?.files?.get(shardName)
        val expectedSize = entry?.size
        val rangeTotal = RangeResumePolicy.parseContentRangeTotal(resp.header("Content-Range"))
            .takeIf { it > 0 }
        val promised = expectedSize ?: rangeTotal
            ?: body.contentLength().takeIf { it > 0 }?.plus(startBytes)
        val actual = if (tempFile.exists()) tempFile.length() else 0L
        if (promised != null && actual < promised) {
            return if (attempt < 3) ShardAttemptResult(null)
            else ShardAttemptResult(Result.failure(Exception("انقطع تحميل الشرح — سيُستأنف من حيث توقف")))
        }
        if (promised != null && actual > promised) {
            tempFile.delete()
            return if (attempt < 3) ShardAttemptResult(null)
            else ShardAttemptResult(Result.failure(Exception("وصل شرح بحجم غير متوقع — أعد المحاولة")))
        }
        val expectedHash = entry?.hash?.trim()?.takeIf { it.isNotEmpty() }
        if (expectedHash != null && shardName.isNotEmpty()) {
            val computed = SectionVerification.manifestHashHex(
                "$layerBasePath$shardName", tempFile
            )
            if (!computed.equals(expectedHash, ignoreCase = true) &&
                !expectedHash.startsWith(computed, ignoreCase = true) &&
                !computed.startsWith(expectedHash, ignoreCase = true)
            ) {
                tempFile.delete()
                return if (attempt < 3) ShardAttemptResult(null)
                else ShardAttemptResult(Result.failure(Exception("وصل شرح غير مطابق — أعد المحاولة")))
            }
        }
    }
    return when {
        body == null ->
            ShardAttemptResult(Result.failure(Exception("استجابة فارغة من الخادم")))
        copyError == null ->
            ShardAttemptResult(Result.success(tempFile.readText(Charsets.UTF_8)))
        attempt >= 3 -> ShardAttemptResult(Result.failure(copyError))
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
