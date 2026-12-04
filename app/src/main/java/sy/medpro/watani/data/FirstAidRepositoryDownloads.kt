package sy.medpro.watani.data

import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
/**
 * Booklet/media download family of [FirstAidRepository], moved
 * verbatim out of the class (batch 5.7 TooManyFunctions cure) as
 * same-package extension functions — every call site keeps its
 * receiver shape.
 */
/** Local file of a First Aid booklet PDF (library-download pattern:
 * a plain filesDir asset, downloaded on first open, then read by
 * the existing PdfViewerScreen). [relativePath] is the index's
 * booklet "file" value prefixed with "firstaid/", e.g.
 * "firstaid/booklets2/FirstAid-Step2-CARD-Booklet.pdf". */
fun FirstAidRepository.getFirstAidBookletFile(relativePath: String): File {
    val dir = File(context.filesDir, "firstaid_booklets")
    if (!dir.exists()) dir.mkdirs()
    return File(dir, relativePath.replace('/', '_'))
}

suspend fun FirstAidRepository.downloadFirstAidBooklet(
    relativePath: String,
    expectedSize: Long = 0L,
    onProgress: (Float) -> Unit = {}
): Result<File> = withContext(Dispatchers.IO) {
    val targetFile = getFirstAidBookletFile(relativePath)
    val tempFile = File(targetFile.parentFile, "${targetFile.name}.tmp")
    // PDF magic check (1.2.37 hardening): a real booklet starts
    // with the five bytes "%PDF-". Applied to the cached copy
    // AND to every fresh download before it is installed — a
    // right-size-but-wrong-content file (HTML error page, a
    // truncated transfer) must never reach the reader.
    if (isCompleteLocalFile(targetFile, expectedSize)) {
        if (firstAidBookletHasPdfHeader(targetFile)) {
            return@withContext Result.success(targetFile)
        }
        // Cached copy has the right size but is not a PDF:
        // drop it and fall through to a fresh download.
        targetFile.delete()
    }
    // D4: resumable fetch — the partial survives network failures
    // and resumes by Range on the next attempt; it is deleted
    // only by the verification failures below.
    val fetched = host.fetchToTempResumable(
        requestFor = {
            okhttp3.Request.Builder()
                .url("${WataniApi.BASE_URL}$relativePath")
                .build()
        },
        tempFile = tempFile,
        expectedSize = expectedSize,
        onProgress = onProgress
    )
    if (fetched.isFailure) {
        return@withContext Result.failure(
            fetched.exceptionOrNull()
                ?: Exception("تعذر تحميل الكتيّب — تحقق من الاتصال وحاول مجددًا.")
        )
    }
    // Post-transfer verification (1.2.37, kept): expected size
    // AND the PDF magic header. A mismatch is a VERIFICATION
    // failure — the only kind that deletes the partial.
    if (expectedSize > 0 && tempFile.length() != expectedSize) {
        val actualSize = tempFile.length()
        if (tempFile.exists()) tempFile.delete()
        return@withContext Result.failure(
            java.io.IOException(
                "حجم الكتيّب غير مطابق: المتوقع $expectedSize بايت والواصل فعليًا $actualSize بايت — حُذفت النسخة الناقصة."
            )
        )
    }
    if (!firstAidBookletHasPdfHeader(tempFile)) {
        if (tempFile.exists()) tempFile.delete()
        return@withContext Result.failure(
            java.io.IOException(
                "الملف المحمّل ليس كتيّب PDF صالحًا: ترويسة %PDF- مفقودة من أول الملف — حُذفت النسخة التالفة."
            )
        )
    }
    if (!host.installTempFile(tempFile, targetFile)) {
        return@withContext Result.failure(
            java.io.IOException("تعذر تثبيت الكتيّب على الجهاز.")
        )
    }
    Result.success(targetFile)
}

/** Local file of one Step-1 First Aid media figure (disk asset on
 * the public origin, auscultation-clip pattern). The pack's media
 * [file] value is "media/<id>.png" relative to the unit; on the
 * origin the figure lives at "firstaid/media/<UNIT>/<id>.png". */
fun FirstAidRepository.getFirstAidMediaFile(unitId: String, mediaFile: String): File {
    val dir = File(context.filesDir, "firstaid_media")
    if (!dir.exists()) dir.mkdirs()
    val base = mediaFile.substringAfterLast('/')
    return File(dir, "${unitId}_$base")
}

/** Downloads one Step-1 media figure to its local file (no-op
 * success when already present). Figures download WITH their unit:
 * the unit player pulls every media entry of the open unit, then
 * the reference renderer shows each figure at its in-text marker. */
suspend fun FirstAidRepository.downloadFirstAidMedia(
    unitId: String,
    mediaFile: String,
    expectedSize: Long = 0L
): Result<File> =
    withContext(Dispatchers.IO) {
        val targetFile = getFirstAidMediaFile(unitId, mediaFile)
        val tempFile = File(targetFile.parentFile, "${targetFile.name}.tmp")
        if (targetFile.exists() && targetFile.length() > 0) {
            // D7: a cached figure is trusted only when its bytes
            // carry a known image signature — a truncated or
            // wrong-content file is dropped and re-downloaded
            // instead of being served forever.
            if (ImageHeaderCheck.fileMatchesKnownFormat(targetFile)) {
                return@withContext Result.success(targetFile)
            }
            targetFile.delete()
        }
        // D4: resumable fetch (partial kept on network failure).
        // D7: the fetch enforces the Content-Length / expected
        // size (when a caller has one) before returning, and the
        // landed temp must pass the image-header check below.
        val base = mediaFile.substringAfterLast('/')
        val fetched = host.fetchToTempResumable(
            requestFor = {
                okhttp3.Request.Builder()
                    .url("${WataniApi.BASE_URL}firstaid/media/$unitId/$base")
                    .build()
            },
            tempFile = tempFile,
            expectedSize = expectedSize
        )
        if (fetched.isFailure) {
            return@withContext Result.failure(
                fetched.exceptionOrNull()
                    ?: Exception("تعذر تحميل الشكل — تحقق من الاتصال.")
            )
        }
        if (!ImageHeaderCheck.fileMatchesKnownFormat(tempFile)) {
            // Verification failure: the only kind that deletes
            // the partial (D4 rule).
            tempFile.delete()
            return@withContext Result.failure(
                java.io.IOException("الملف المحمّل ليس صورة صالحة — حُذف ولن يُعرض.")
            )
        }
        if (!host.installTempFile(tempFile, targetFile)) {
            return@withContext Result.failure(
                java.io.IOException("تعذر تثبيت الشكل على الجهاز.")
            )
        }
        Result.success(targetFile)
    }

private fun firstAidBookletHasPdfHeader(f: File): Boolean = try {
    if (!f.exists() || f.length() < FirstAidRepository.PDF_HEADER_LENGTH) {
        false
    } else {
        f.inputStream().use { input ->
            val head = ByteArray(FirstAidRepository.PDF_HEADER_LENGTH)
            val off = readFirstAidHeaderBytes(input, head)
            off == head.size && String(head, Charsets.US_ASCII) == "%PDF-"
        }
    }
} catch (_: Exception) {
    false
}

/** Reads up to [head].size bytes from [input] into [head]; returns
 * the number of bytes actually read (batch 5.7 NestedBlockDepth
 * cure: the read loop of [firstAidBookletHasPdfHeader], verbatim). */
private fun readFirstAidHeaderBytes(input: java.io.InputStream, head: ByteArray): Int {
    var off = 0
    while (off < head.size) {
        val r = input.read(head, off, head.size - off)
        if (r < 0) break
        off += r
    }
    return off
}
