package sy.medpro.watani.data

import android.content.Context
import android.os.StatFs
import java.io.File
import java.util.Locale

/**
 * 1.2.70 M8 — disk-space discipline.
 *
 * Before M8 the app had NO free-space check anywhere (StatFs:
 * zero hits) and no size cap on any on-disk cache: a download on a
 * nearly-full phone failed mid-way with a generic network-style
 * error, and regenerable caches (PDF text indexes, figure media)
 * grew for the life of the install.
 *
 * This object owns the three pieces:
 *  1. [hasRoomFor] — the pure decision used before section, book
 *     and video downloads: usable space must cover the expected
 *     bytes PLUS a fixed reserve, so a download never fills the
 *     device to zero.
 *  2. [pruneToCap] — LRU-by-mtime eviction for regenerable folders.
 *  3. [formatBytes] — the one Arabic size formatter for the UI.
 */
object DiskSpace {

    /** Always kept free after any download we start. */
    const val RESERVE_BYTES = 50L * 1024 * 1024

    /** Caps for regenerable folders (rebuilt/re-fetched on demand). */
    const val PDF_TEXT_INDEX_CAP_BYTES = 100L * 1024 * 1024
    const val FIGURE_MEDIA_CAP_BYTES = 200L * 1024 * 1024

    /** The one clear message every insufficient-space failure uses. */
    const val INSUFFICIENT_MESSAGE =
        "مساحة التخزين غير كافية على الجهاز — حرّر بعض المساحة ثم حاول مجددًا."

    /** Pure decision: may a download of [neededBytes] start when
     * [usableBytes] are free? Unknown sizes (<= 0) still require
     * the reserve to be free. */
    fun hasRoomFor(usableBytes: Long, neededBytes: Long): Boolean =
        usableBytes >= neededBytes.coerceAtLeast(0L) + RESERVE_BYTES

    /** Usable bytes of the volume holding [dir] (StatFs). -1 when
     * it cannot be determined — callers treat -1 as "do not block"
     * (a measurement failure must never brick downloads). */
    fun usableBytes(dir: File): Long = try {
        StatFs(dir.absolutePath).availableBytes
    } catch (_: Exception) {
        -1L
    }

    /** Gate for a download into [dir]: true when the download may
     * start. A StatFs failure never blocks. */
    fun hasRoomFor(dir: File, neededBytes: Long): Boolean {
        val usable = usableBytes(dir)
        return usable < 0L || hasRoomFor(usable, neededBytes)
    }

    /** Total size of a file or directory tree (0 when missing). */
    fun sizeOf(file: File): Long = when {
        !file.exists() -> 0L
        file.isFile -> file.length()
        else -> file.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    /**
     * Evicts least-recently-modified files from [dir] until the
     * tree fits [capBytes]. Returns how many files were deleted.
     * Only for REGENERABLE folders (indexes/media that rebuild or
     * re-fetch on demand) — never for downloaded sections/books.
     */
    fun pruneToCap(dir: File, capBytes: Long): Int {
        val files = if (dir.exists()) {
            dir.walkTopDown().filter { it.isFile }
                .sortedBy { it.lastModified() }.toList()
        } else {
            emptyList()
        }
        var total = sizeOf(dir)
        var deleted = 0
        for (file in files) {
            if (total <= capBytes) break
            val length = file.length()
            if (file.delete()) {
                total -= length
                deleted++
            }
        }
        return deleted
    }

    /** Prunes every regenerable folder to its cap. Background-thread
     * work (called from the deferred startup block). */
    fun pruneRegenerableCaches(context: Context) {
        val filesDir = context.filesDir
        pruneToCap(File(filesDir, "pdf_text_index"), PDF_TEXT_INDEX_CAP_BYTES)
        pruneToCap(File(filesDir, "pdf_text_index_pdfium"), PDF_TEXT_INDEX_CAP_BYTES)
        pruneToCap(File(filesDir, "uwenrich_media"), FIGURE_MEDIA_CAP_BYTES)
        pruneToCap(File(filesDir, "firstaid_media"), FIGURE_MEDIA_CAP_BYTES)
    }

    private const val BYTES_PER_KIB = 1024L
    private const val BYTES_PER_MIB = BYTES_PER_KIB * BYTES_PER_KIB

    /** Size label with Latin digits on every locale: «12.4 MB» /
     * «850 KB» / «300 B» — Locale.US is pinned deliberately: the
     * default locale would render Arabic-Indic digits and a comma
     * decimal separator for the app's own students. */
    fun formatBytes(bytes: Long): String = when {
        bytes >= BYTES_PER_MIB ->
            String.format(Locale.US, "%.1f MB", bytes / BYTES_PER_MIB.toDouble())
        bytes >= BYTES_PER_KIB ->
            String.format(Locale.US, "%.0f KB", bytes / BYTES_PER_KIB.toDouble())
        else -> "$bytes B"
    }
}
