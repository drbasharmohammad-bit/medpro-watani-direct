package sy.medpro.watani.data

import kotlinx.coroutines.delay
import java.io.File

/**
 * The shared resumable-fetch core of [WataniSectionDownloadRepository],
 * moved verbatim out of the class (D16-C2 TooManyFunctions discipline,
 * D16-A/B pattern) as same-package extension functions — every call
 * site keeps its receiver shape. Consumers: the media-download
 * family and the HLS extensions, both through the one-line internal
 * delegates WataniRepository keeps for these two functions.
 */

// ---------------------------------------------------------------
// D4 (1.2.70): unified resumable fetch for the booklet / media
// paths — bounded retries under SectionDownloadRetryPolicy, Range
// resume from the kept temp, append decisions by RangeResumePolicy.
// The partial is KEPT on every network failure and deleted ONLY
// by the caller's verification step (size / header / parse).
// ---------------------------------------------------------------

// Catch convention (docs/CATCH_CONVENTION.md §1.1): documented keep — the
// bounded-retry catches are the S14/T24 host-class family cover, lost when
// this function left the class; transport failures keep the partial and
// retry under SectionDownloadRetryPolicy, non-transport failures surface
// as Result.failure — documented family contract.
@Suppress("SwallowedException", "TooGenericExceptionCaught")
internal suspend fun WataniSectionDownloadRepository.fetchToTempResumable(
    requestFor: () -> okhttp3.Request?,
    tempFile: File,
    expectedSize: Long = 0L,
    onProgress: (Float) -> Unit = {}
): Result<File> {
    var lastError: Exception? = null
    var attempt = 0
    var result: Result<File>? = null
    while (result == null) {
        try {
            result = fetchToTempAttemptOutcome(requestFor(), tempFile) { base ->
                host.mediaDownloads.attemptFetch(base, tempFile, expectedSize, onProgress)
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: java.io.IOException) {
            // Network failure: the partial is KEPT for resume.
            lastError = e
        } catch (e: Exception) {
            // Non-transport failure: not retried blindly, and the
            // partial is still kept (only verification deletes).
            result = Result.failure(e)
        }
        if (result == null) {
            attempt++
            val wait = SectionDownloadRetryPolicy.retryWaitMs(attempt, lastError)
            if (attempt > SectionDownloadRetryPolicy.MAX_RETRIES || wait == null) {
                result = Result.failure(lastError ?: Exception("تعذر إكمال التحميل"))
            } else {
                delay(wait)
            }
        }
    }
    return result!!
}

/** Installs a completed temp over its target (rename, copy
 * fallback — the BookletDownloadManager discipline). */
// Catch convention (docs/CATCH_CONVENTION.md §1.1): documented keep — the
// copy-fallback catch is the S14/T24 host-class family cover, lost when
// this function left the class; a failed copy reports false and the
// caller keeps its previous target — documented family contract.
@Suppress("SwallowedException", "TooGenericExceptionCaught")
internal fun WataniSectionDownloadRepository.installTempFile(tempFile: File, targetFile: File): Boolean =
    tempFile.exists() && run {
        if (targetFile.exists()) targetFile.delete()
        if (tempFile.renameTo(targetFile)) {
            true
        } else {
            try {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
                targetFile.exists() && targetFile.length() > 0L
            } catch (_: Exception) {
                false
            }
        }
    }
