package sy.medpro.watani.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Auscultation overlay/clip family of [WataniMediaDownloadRepository], moved
 * verbatim out of the class (D16-A TooManyFunctions cure, CI run 47375187208)
 * as same-package extension functions — every call site keeps its receiver shape.
 */

suspend fun WataniMediaDownloadRepository.getAuscultationArEnvelope(): AuscultationArEnvelope? = host.pack.getCachedPack("auscultation_ar.json") {
    moshi.adapter(AuscultationArEnvelope::class.java).fromJson(it)
}

// Catch convention (docs/CATCH_CONVENTION.md §1.1): documented keep — the
// parse catch is the S14/T24 host-class family cover, lost when this
// function left the class; the read is fail-closed — a parse failure
// settles parsed = null, which the validation below converts to a
// visible Result.failure (the fallback is of the same failure kind).
@Suppress("SwallowedException", "TooGenericExceptionCaught")
suspend fun WataniMediaDownloadRepository.downloadAuscultationAr(): Result<AuscultationArEnvelope> = withContext(Dispatchers.IO) {
    val file = host.getSectionFile("auscultation_ar.json")
    val tempFile = File(file.parentFile, "${file.name}.tmp")
    // D4: resumable fetch under the unified policy — the partial
    // survives network failures and resumes by Range; it is
    // deleted only when the downloaded content fails validation
    // below. The overlay's absence stays fully silent exactly as
    // before (any failure is the internal "no overlay" signal).
    val fetched = host.fetchToTempResumable(
        requestFor = {
            okhttp3.Request.Builder()
                .url("${WataniApi.BASE_URL}auscultation_ar.json")
                .build()
        },
        tempFile = tempFile
    )
    if (fetched.isFailure) {
        return@withContext Result.failure(
            fetched.exceptionOrNull()
                ?: Exception("auscultation_ar unavailable")
        )
    }
    val parsed = try {
        val jsonString = tempFile.readText(Charsets.UTF_8)
        moshi.adapter(AuscultationArEnvelope::class.java).fromJson(jsonString)
    } catch (e: Exception) {
        null
    }
    val clips = parsed?.clips
    if (parsed == null || clips.isNullOrEmpty() || parsed.count != clips.size) {
        // Verification failure: the partial can never become
        // valid — this is the one case that deletes it.
        if (tempFile.exists()) tempFile.delete()
        return@withContext Result.failure(Exception("محتوى ملف الوصف العربي غير مطابق"))
    }
    // Phase-2 hardening: validated plaintext is stored
    // encrypted through the central section write point.
    val jsonString = tempFile.readText(Charsets.UTF_8)
    if (!host.writeSectionText("auscultation_ar.json", jsonString)) {
        if (tempFile.exists()) tempFile.delete()
        return@withContext Result.failure(Exception("تعذر حفظ ملف الوصف العربي"))
    }
    if (tempFile.exists()) tempFile.delete()
    Result.success(parsed)
}

fun WataniMediaDownloadRepository.getAuscultationClipFile(fileName: String): File {
    val dir = File(context.filesDir, "auscultation_clips")
    if (!dir.exists()) dir.mkdirs()
    return File(dir, fileName.replace('/', '_'))
}

suspend fun WataniMediaDownloadRepository.downloadAuscultationClip(
    fileName: String,
    expectedSize: Long = 0L,
    onProgress: (Float) -> Unit = {}
): Result<File> = withContext(Dispatchers.IO) {
    val fetch = host.downloadAuscultationClipFile(fileName, expectedSize, onProgress)
    fetch.finished ?: host.downloadAuscultationClipException(fetch)
}
