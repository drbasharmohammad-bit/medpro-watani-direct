package sy.medpro.watani.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * D16-B (wave 5, CLUSTER5 §4.3 seam (d)): the library domain —
 * the library index, library files and encrypted files, HLS
 * trees and their migration, subtitle download and the playback
 * session — extracted from WataniRepository into its own
 * repository. This is a MOVE, not a rewrite: every function
 * below is the pre-extraction body verbatim, with the shared
 * platform services it always used (the section-cache read/write
 * points, the manifest refresh, the general HTTP client and the
 * pack cache) now called through [host], the WataniRepository
 * that owns them. All public entry points keep their names and
 * signatures as one-line delegates on WataniRepository, so no
 * caller changed.
 *
 * This class keeps only the domain's core: the envelope read,
 * the library fetch, the plain-file / HLS-dir / encrypted-file
 * path roots, the item safe-name, the decrypt temp and the
 * serialized open. The rest of the family lives on as
 * same-package extension functions in the sibling
 * WataniLibraryRepository*.kt files (the D16-A
 * TooManyFunctions cure pattern), plus the pre-existing
 * WataniRepositoryLibrary / LibraryFooter / Hls /
 * HlsMigration extraction children, whose library-domain
 * receivers moved here with their families.
 *
 * The family's own state moved with it: the library adapter
 * and the open mutex. The WataniRepository companion constants
 * the bodies use are read qualified through the host's
 * companion, exactly as the sibling extraction files already
 * read them.
 */
// Catch convention (docs/CATCH_CONVENTION.md §1.1): documented keep — see CLUSTER2 disposition plan. S14/T24:
// cache-read family returns null = «unavailable» (callers render that state); other sites convert to Result.failure
// or fall back to cache — documented family contract (the WataniRepository class-level keep, re-established
// here for the bodies that moved with this family).
@Suppress("SwallowedException", "TooGenericExceptionCaught")
class WataniLibraryRepository internal constructor(
    internal val context: Context,
    private val moshi: com.squareup.moshi.Moshi,
    internal val host: WataniRepository
) {

    internal val libraryAdapter get() = moshi.adapter(LibraryEnvelope::class.java)

    suspend fun getLibraryEnvelope(): LibraryEnvelope? {
        // 1.2.70 B1: the former lease gate on this restricted file is
        // removed with the lease itself — the cached copy is served
        // offline without any time limit.
        // Books never surface in-app (see LibraryEnvelope.videosOnly):
        // the raw parse is what the 1.2.48 pack cache holds, and the
        // videosOnly projection is applied per call as before.
        return host.pack.getCachedPack("library.json") { libraryAdapter.fromJson(it) }?.videosOnly()
    }

    suspend fun fetchLibrary(retries: Int = 3): Result<LibraryEnvelope?> = withContext(Dispatchers.IO) {
        val (earlyResult, libraryRequest) = fetchLibraryF3()
        if (earlyResult != null) return@withContext earlyResult
        val request = libraryRequest ?: error("fetchLibraryF3 returned neither a result nor a request")
        var lastError: Exception? = null
        var attempt = 0
        var finished: Result<LibraryEnvelope?>? = null
        while (attempt < retries && finished == null) {
            attempt++
            try {
                // D8/M7: the response lives under use{} — every exit
                // of this attempt (404, auth failure, HTTP failure,
                // empty body, parse/store failure, success) closes it.
                val outcome = fetchLibraryException(request, lastError)
                lastError = outcome.lastError
                when {
                    outcome.result != null -> finished = outcome.result
                    outcome.retryImmediately -> Unit
                    attempt < retries -> {
                        // 1.2.70 M9: delay() — fetchLibrary is a
                        // coroutine; Thread.sleep blocked the IO thread
                        // and ignored cancellation.
                        delay(WataniRepository.RETRY_BACKOFF_BASE_MS * attempt)
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
                if (attempt < retries) delay(WataniRepository.RETRY_BACKOFF_BASE_MS * attempt) // 1.2.70 M9: was Thread.sleep
            }
        }
        if (finished != null) return@withContext finished
        // Offline fallback: if we have a cached copy, serve it rather than failing.
        val cached = getLibraryEnvelope()
        if (cached != null) return@withContext Result.success(cached)
        Result.failure(Exception("تعذر تحميل المكتبة — تحقق من الاتصال وحاول مجددًا.", lastError))
    }

    fun getLibraryFile(item: LibraryItem): File {
        val dir = File(context.filesDir, "library_files_plain")
        if (!dir.exists()) dir.mkdirs()
        val rawName = item.id ?: item.fileUrl?.substringAfterLast('/') ?: "item"
        val safe = rawName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val ext = item.fileUrl?.substringAfterLast('.', "")?.takeIf {
            it.length in 1..WataniRepository.FILE_EXTENSION_MAX_LENGTH && it.none { c -> !c.isLetterOrDigit() }
        }
        val name = if (ext != null && !safe.endsWith(".$ext")) "$safe.$ext" else safe
        return File(dir, name)
    }

    internal fun libraryItemSafeName(item: LibraryItem): String {
        val rawName = item.id ?: item.fileUrl?.substringAfterLast('/')?.substringBefore('?') ?: "item"
        return rawName.replace(Regex("[^A-Za-z0-9._-]"), "_")
    }


    /** HLS items: fileUrl ends with .m3u8. The offline copy is the whole
     * playlist tree (master + variants + segments) in one directory, so a
     * local master playlist plays offline with its relative segments. */
    fun isHlsItem(item: LibraryItem): Boolean =
        item.fileUrl?.substringBefore('?')?.endsWith(".m3u8", ignoreCase = true) == true

    /** LEGACY plain HLS tree dir (pre-phase-3 downloads). Kept only so
     * migration and deletion can find old trees; nothing new is written
     * here for HLS items. */

    fun getLibraryHlsDir(item: LibraryItem): File {
        val dir = File(context.filesDir, "library_files_plain")
        if (!dir.exists()) dir.mkdirs()
        return File(dir, libraryItemSafeName(item))
    }

    /** Phase-3 (§4.2): the encrypted HLS tree root for an item —
     * `filesDir/library_hls_enc/<itemId>/`, same relative file names as
     * the origin tree, every file's content in ContentEncryption format,
     * plus a small `hls_meta.json` (names + PLAINTEXT sizes) that is the
     * integrity basis replacing the old whole-tree byte-sum check. */
    fun getLibraryHlsEncDir(item: LibraryItem): File {
        val root = File(context.filesDir, "library_hls_enc")
        if (!root.exists()) root.mkdirs()
        return File(root, libraryItemSafeName(item))
    }

    fun getLibraryEncryptedFile(item: LibraryItem): File {
        val dir = sy.medpro.watani.security.ContentEncryption.getEncryptedDir(context)
        val rawName = item.id ?: item.fileUrl?.substringAfterLast('/') ?: "item"
        val safe = rawName.replace(Regex("[^A-Za-z0-9._-]"), "_").replace(".", "_")
        return File(dir, "$safe.enc")
    }

    internal fun getDecryptTempFile(item: LibraryItem): File {
        val rawName = item.id ?: item.fileUrl?.substringAfterLast('/') ?: "item"
        val safe = rawName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        return File(context.cacheDir, "decrypt_temp_$safe")
    }

    // Serializes opens: two concurrent opens of the same book used to
    // decrypt into the same cache temp path and interleave, producing a
    // corrupt plaintext that the reader then rejected as "not in PDF
    // format".
    private val openMutex = Mutex()

    suspend fun openLibraryItem(item: LibraryItem): Result<File> = withContext(Dispatchers.IO) {
        openMutex.withLock {
            if (!isLibraryItemDownloaded(item)) {
                return@withContext Result.failure(Exception("العنصر غير محمّل"))
            }
            openLibraryItemException(item)?.let { return@withContext it }
            openLibraryItemException2(item)
        }
    }
}
