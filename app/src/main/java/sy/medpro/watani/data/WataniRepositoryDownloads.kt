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
        // كسر بايتات حقيقي بسقف 99٪ — التحقق والتشفير بعده.
        if (total > 0) onProgress(downloadFraction(copied, total))
    }
    output.flush()
}
