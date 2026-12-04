package sy.medpro.watani.data

import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Response

/** HLS downloaded check, plain-tree migration entry points,
 * the HLS download entry and the production playlist/segment
 * fetches of [WataniLibraryRepository], moved verbatim out of
 * the class (D16-B, D16-A TooManyFunctions cure pattern) as
 * same-package extension functions — every call site keeps its
 * receiver shape. [hlsTextFromResponse] and
 * [hlsSegmentFromResponse] stay private: their only callers
 * live in this file. */
fun WataniLibraryRepository.isHlsItemDownloaded(item: LibraryItem): Boolean {
    var result = isHlsEncTreeValid(item)
    if (!result) {
        // Legacy plain tree, still downloadable-looking until the
        // scheduled migration (§4.4) re-encrypts or invalidates it.
        val dir = getLibraryHlsDir(item)
        result = if (!dir.exists() || !getLibraryHlsMasterFile(item).exists()) {
            false
        } else {
            val expected = item.size ?: 0L
            expected <= 0L || hlsDirTotalBytes(dir) == expected
        }
    }
    return result
}

/**
 * Phase-3 §4.4 migration of ONE legacy plain HLS tree, modelled on
 * [migrateAnyPlainLibraryFile]: the plain tree is first verified
 * complete by the old rule (whole-tree byte sum == item.size), then
 * re-encrypted file by file into a temp dir, the meta is written,
 * the temp dir is renamed into place atomically, the plain SRT
 * side-car is encrypted into the tree, and only then is the plain
 * tree deleted. On ANY failure both copies are dropped and the item
 * shows as not downloaded (§4.4) — never a half-encrypted tree.
 * Runs on IO (called from LibraryViewModel.loadLibrary and lazily
 * from [openLibraryItem]); NEVER from a UI state check.
 */

fun WataniLibraryRepository.migratePlainHlsTree(item: LibraryItem): Boolean {
    migratePlainHlsTreeFile(item)?.let { return it }
    return migratePlainHlsTreeFile2(item)
}

/** Scheduled §4.4 migration sweep for every HLS item in the index.
 * Called once from LibraryViewModel.loadLibrary on IO — heavy disk
 * work that must never run inside a UI downloaded-state check. */

suspend fun WataniLibraryRepository.migratePlainHlsTrees(items: List<LibraryItem>) = withContext(Dispatchers.IO) {
    for (item in items) {
        try {
            migratePlainHlsTree(item)
        } catch (_: Exception) {
            // One bad tree must not stop the rest of the sweep.
        }
    }
}

/**
 * Downloads an HLS tree (master + variant playlists + all
 * segments) via [HlsTreeDownloader] — 1.2.68 resume fix (see
 * library-video-diagnosis-2026-12-02): completed segments are
 * KEPT in the temp tree between attempts and skipped on the
 * next one, each segment retries on its own with backoff, and
 * the whole download runs under the shared
 * [SectionDownloadRetryPolicy] — the pre-1.2.68 flow deleted
 * the temp tree on any single segment failure, so a large
 * video could never finish on a flaky connection. Files land
 * encrypted (Phase-3 §4.2) exactly as before; on success the
 * finished tree + `hls_meta.json` are renamed into
 * `library_hls_enc/<itemId>/` atomically, so a half-encrypted
 * tree never appears as downloaded.
 */

internal suspend fun WataniLibraryRepository.downloadHlsItem(
    item: LibraryItem,
    onProgress: (Float) -> Unit
): LibraryDownloadResult {
    var outcome: LibraryDownloadResult? = null
    val url = item.fileUrl
    if (url == null) {
        outcome = LibraryDownloadResult.fail("رابط الملف غير متوفر في محتوى المكتبة")
    }
    if (outcome == null && isHlsEncTreeValid(item)) {
        outcome = LibraryDownloadResult.ok(getLibraryHlsEncMasterFile(item))
    }
    if (outcome == null) {
        // A legacy plain tree still on disk: migrate it instead of
        // re-downloading (§4.4); a failed migration invalidates it
        // and the fresh download below proceeds from zero.
        if (getLibraryHlsDir(item).exists()) {
            migratePlainHlsTree(item)
            if (isHlsEncTreeValid(item)) {
                outcome = LibraryDownloadResult.ok(getLibraryHlsEncMasterFile(item))
            }
        }
    }
    return outcome ?: downloadHlsItemDownload(item, url!!, onProgress)
}

/** Production playlist fetch for [HlsTreeDownloader]: one
 * gateway-checked request, its outcome classified for the
 * downloader's retry policy (401/403 = an activation decision,
 * never network weather). */

// The two request guards (bad URL / needs code) plus the
// transport result are three distinct exits by design.
@Suppress("ReturnCount")
internal fun WataniLibraryRepository.hlsFetchText(targetUrl: String): HlsTextFetch {
    val request = try {
        WorkerActivationApi.contentRequestForUrl(context, targetUrl)
    } catch (_: IllegalArgumentException) {
        return HlsTextFetch.Fail(HlsFailKind.INVALID_URL)
    } ?: return HlsTextFetch.Fail(HlsFailKind.NEEDS_CODE)
    return try {
        host.client.newCall(request).execute().use { resp -> hlsTextFromResponse(resp) }
    } catch (_: Exception) {
        HlsTextFetch.Fail(HlsFailKind.RETRYABLE)
    }
}

/** Classifies one playlist response for the downloader. */
private fun WataniLibraryRepository.hlsTextFromResponse(resp: Response): HlsTextFetch {
    val text = if (resp.isSuccessful) resp.body?.string() else null
    return when {
        resp.code == WataniRepository.HTTP_UNAUTHORIZED || resp.code == WataniRepository.HTTP_FORBIDDEN -> {
            WorkerActivationApi.notifyActivationLost(context)
            HlsTextFetch.Fail(HlsFailKind.AUTH)
        }
        text != null -> HlsTextFetch.Ok(text)
        else -> HlsTextFetch.Fail(HlsFailKind.RETRYABLE)
    }
}

/** Production segment fetch for [HlsTreeDownloader]: streams
 * the body into the caller's transient `.part` file; the
 * downloader encrypts it into the tree and deletes the part. */

@Suppress("ReturnCount")
internal fun WataniLibraryRepository.hlsFetchSegment(targetUrl: String, partFile: File): HlsFailKind? {
    val request = try {
        WorkerActivationApi.contentRequestForUrl(context, targetUrl)
    } catch (_: IllegalArgumentException) {
        return HlsFailKind.INVALID_URL
    } ?: return HlsFailKind.NEEDS_CODE
    return try {
        host.client.newCall(request).execute().use { resp ->
            hlsSegmentFromResponse(resp, partFile)
        }
    } catch (_: Exception) {
        partFile.delete()
        HlsFailKind.RETRYABLE
    }
}

/** Classifies one segment response; on success the body is
 * streamed into [partFile] and null is returned. */

private fun WataniLibraryRepository.hlsSegmentFromResponse(resp: Response, partFile: File): HlsFailKind? {
    val body = if (resp.isSuccessful) resp.body else null
    return when {
        resp.code == WataniRepository.HTTP_UNAUTHORIZED || resp.code == WataniRepository.HTTP_FORBIDDEN -> {
            WorkerActivationApi.notifyActivationLost(context)
            HlsFailKind.AUTH
        }
        body == null -> HlsFailKind.RETRYABLE
        else -> {
            partFile.parentFile?.mkdirs()
            body.byteStream().use { input ->
                java.io.FileOutputStream(partFile).use { output ->
                    input.copyTo(output)
                }
            }
            null
        }
    }
}

