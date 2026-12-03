package sy.medpro.watani.data

import java.io.File

/** Batch 5.1 detekt cure, extraction child of
 * [WataniRepository.fetchToTempResumable]: one attempt's
 * request/outcome classification. Returns the finished result,
 * or null when the bounded retry loop should continue. */
internal fun fetchToTempAttemptOutcome(
    base: okhttp3.Request?,
    tempFile: File,
    attemptFetch: (okhttp3.Request) -> FetchOutcome
): Result<File>? {
    var result: Result<File>? = null
    if (base == null) {
        result = Result.failure(Exception("لا يوجد طلب صالح للتحميل"))
    } else {
        val outcome = attemptFetch(base)
        if (outcome == FetchOutcome.Done) {
            result = Result.success(tempFile)
        } else {
            // StalePartial: the temp was rejected — drop it and
            // let the bounded loop retry from zero.
            tempFile.delete()
        }
    }
    return result
}
