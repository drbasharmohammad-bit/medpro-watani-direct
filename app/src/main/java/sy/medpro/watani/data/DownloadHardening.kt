@file:Suppress("ReturnCount", "MagicNumber") // 1.2.106 download system
package sy.medpro.watani.data

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/** HTTP failure carrying the server's own retry delay (429). */
class HttpDownloadException(
    val code: Int,
    val retryAfterMs: Long?,
    message: String
) : java.io.IOException(message)

/** Parses Retry-After as delta-seconds or an HTTP date. */
fun parseRetryAfterMs(header: String?, nowMs: Long = System.currentTimeMillis()): Long? {
    val value = header?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    value.toLongOrNull()?.let { return (it.coerceAtLeast(0L)) * 1000L }
    return try {
        val format = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", Locale.US)
        format.timeZone = TimeZone.getTimeZone("GMT")
        val at = format.parse(value)?.time ?: return null
        (at - nowMs).coerceAtLeast(0L)
    } catch (_: Exception) {
        null
    }
}

fun httpDownloadException(code: Int, retryAfterHeader: String?, message: String): HttpDownloadException =
    HttpDownloadException(code, parseRetryAfterMs(retryAfterHeader), message)

/**
 * One gate for every section staging: at most three transfers at
 * once process-wide, and never two writers for the same path.
 * The path lock is taken before a global permit so same-path
 * waiters do not consume permits. Cancellation releases both and
 * leaves the partial + sidecar on disk for Range resume.
 */
object SectionDownloadGate {
    private const val MAX_CONCURRENT = 3
    private val permits = Semaphore(MAX_CONCURRENT)
    private val guard = Any()
    private val locks = mutableMapOf<String, Entry>()

    private class Entry(val mutex: Mutex = Mutex(), var refs: Int = 0)

    suspend fun <T> withSection(path: String, skipIfBusy: Boolean = false, block: suspend () -> T): T? {
        val entry = synchronized(guard) {
            locks.getOrPut(path) { Entry() }.also { it.refs++ }
        }
        var locked = false
        try {
            if (skipIfBusy) {
                if (!entry.mutex.tryLock()) return null
                locked = true
            } else {
                entry.mutex.lock()
                locked = true
            }
            return permits.withPermit { block() }
        } finally {
            if (locked) entry.mutex.unlock()
            synchronized(guard) {
                entry.refs--
                if (entry.refs <= 0) locks.remove(path)
            }
        }
    }
}

/** Manifest identity used when the server sends no ETag. It is
 * stored in the sidecar only, never sent as If-Range. */
fun sectionResumeIdentity(entry: ManifestFileEntry): String? {
    val hash = entry.hash?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return "manifest:$hash:${entry.size ?: -1L}"
}

fun isSyntheticResumeIdentity(etag: String?): Boolean =
    etag?.startsWith("manifest:") == true
