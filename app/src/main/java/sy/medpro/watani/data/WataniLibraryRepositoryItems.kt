package sy.medpro.watani.data

import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Subtitle download, item deletion and the library-item
 * download entry of [WataniLibraryRepository], moved verbatim
 * out of the class (D16-B, D16-A TooManyFunctions cure pattern)
 * as same-package extension functions — every call site keeps
 * its receiver shape. [subtitleRequestOrNull] stays private:
 * its only caller lives in this file. */
/** Best-effort download of the item's SRT side-car. Never fails the
 * video download: a missing SRT only means subtitles are unavailable
 * for that video until the next download attempt.
 *
 * M10: subtitles go through the same switch point
 * ([WorkerActivationApi.contentRequestForUrl]), never a raw link —
 * so a restricted subtitle URL is gateway-checked like any other
 * restricted file, and a malformed (double-encoded) URL is rejected
 * instead of fetched. */
internal fun WataniLibraryRepository.downloadLibrarySubtitle(item: LibraryItem) {
    val url = item.subtitleUrl?.takeIf { it.isNotBlank() } ?: return
    try {
        val request = subtitleRequestOrNull(url) ?: return
        if (isHlsItem(item)) {
            downloadLibrarySubtitleFile(item, request)
        } else {
            downloadLibrarySubtitleFile2(item, request)
        }
    } catch (_: Exception) {
        // SRT download failure is non-fatal by design.
    }
}

/** N18: builds the audited gateway request for a subtitle URL
 * (M10 switch point); null when the URL is blank, malformed /
 * double-encoded (IllegalArgumentException from the audited
 * builder), or not fetchable — the caller then does nothing, as
 * before. The restricted-URL gateway check itself is unchanged. */

private fun WataniLibraryRepository.subtitleRequestOrNull(url: String): okhttp3.Request? {
    return try {
        WorkerActivationApi.contentRequestForUrl(context, url)
    } catch (_: IllegalArgumentException) {
        null
    }
}

fun WataniLibraryRepository.deleteLibraryItem(item: LibraryItem): Boolean {
    val encFile = getLibraryEncryptedFile(item)
    val plainFile = getLibraryFile(item)
    val plainTemp = getLibraryTempFile(plainFile)
    if (plainTemp.exists()) plainTemp.delete()
    plainFile.delete()
    encFile.delete()
    getLibrarySubtitleFile(item).delete()
    // Playback-session temps first: their names are derived from
    // the tree's meta, which is about to be deleted.
    deleteHlsSessionTemps(item)
    // Legacy plain HLS tree + the phase-3 encrypted tree (same
    // recursive delete — the encrypted layout changes only file
    // contents, never the tree shape, so every existing deletion
    // path keeps working on it).
    val hlsDir = getLibraryHlsDir(item)
    if (hlsDir.exists()) hlsDir.deleteRecursively()
    val hlsEncDir = getLibraryHlsEncDir(item)
    if (hlsEncDir.exists()) hlsEncDir.deleteRecursively()
    val srtTemp = getLibrarySubtitleTempFile(item)
    if (srtTemp.exists()) srtTemp.delete()
    return !plainFile.exists() && !encFile.exists() && !hlsDir.exists() && !hlsEncDir.exists()
}

suspend fun WataniLibraryRepository.downloadLibraryItem(
    item: LibraryItem,
    onProgress: (Float) -> Unit = {}
): LibraryDownloadResult = withContext(Dispatchers.IO) {
    downloadLibraryItemHeader(item, onProgress)?.let { return@withContext it }
    if (item.fileUrl == null) {
        return@withContext LibraryDownloadResult.fail("رابط الملف غير متوفر في محتوى المكتبة")
    }
    val plainTarget = getLibraryFile(item)
    val plainTemp = getLibraryTempFile(plainTarget)
    var attempt = 0
    var finalResult: LibraryDownloadResult? = null
    while (attempt < 2 && finalResult == null) {
        attempt++
        val attemptResult = downloadLibraryItemBody(item, plainTarget, plainTemp, attempt, onProgress)
        if (attemptResult != null) finalResult = attemptResult
    }
    finalResult ?: LibraryDownloadResult.fail("تعذر إكمال التحميل")
}
