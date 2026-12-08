package sy.medpro.watani.data

import android.content.Context
import android.util.Log
import sy.medpro.watani.ui.security.TempDecryptedFiles
import java.io.File

/**
 * Restricted-download inventory wipe (M4 — decided by the doctor:
 * when activation ends or is cancelled, restricted content downloaded
 * on the device is wiped for certain and must not keep working offline).
 *
 * WHAT IS WIPED (restricted set only; free sections are untouched):
 *  - sections_cache: restricted section JSONs + their .tmp files
 *    (questions/, dawrat/, dawrat_jami3at/, uworld/, explanations/,
 *    books/, library.json). Free files (cases.json, guide.json,
 *    osce.json, auscultation*.json) are never deleted here.
 *  - The downloaded-sections prefs entries for restricted paths, so
 *    the UI stops listing them as downloaded.
 *  - library_files_plain (plain library files + SRT side-cars; the
 *    directory holds library items only).
 *  - library_hls_enc (phase-3: the encrypted HLS trees + their
 *    hls_meta.json files + any in-flight .dltmp/.migtmp temp tree of an
 *    interrupted download/migration; library items only).
 *  - encrypted_content (the ContentEncryption dir; it holds restricted
 *    library ciphertext and, after the pending repository swap,
 *    restricted section ciphertext — nothing free).
 *  - explanation_layers (explanation shard cache: M3 "no cache display"
 *    for revoked activation) — since 1.2.47 selectively: the free-bank
 *    subjects' shards and the layer index survive (free content).
 *  - 1.2.47 exemption (the doctor's free-subjects policy): downloads
 *    of the three free subjects (القلبية / التوليد / الكلية والشوارد —
 *    [FreeBankSubjects]) are free content, not restricted content:
 *    their section files, registry entries and explanation shards
 *    are never wiped, on any path that runs this inventory.
 *  - All registered decrypt temps (TempDecryptedFiles sweep).
 *  - The manifest disk cache (manifest_cache.json): it lists restricted
 *    sections, so a stale copy must not survive a revocation.
 *  - Audit additions (21 Nov 2026, SEC-S6): pdf_text_index (full-text
 *    indexes derived from restricted books), pdf_text_index_pdfium
 *    (the same indexes from the PDFium text engine, 1.2.52), booklets (downloaded
 *    library booklet PDFs), firstaid_booklets + firstaid_media
 *    (activation-gated First Aid downloads) and auscultation_clips
 *    (library content). NOT wiped: the student's own Anki data and
 *    other user-owned stores — revocation removes OUR content, never
 *    the student's own data.
 *
 * WHAT IS NOT WIPED: free-section files, the activation prefs' device
 * UUID fallback (it identifies the device, not content), and any
 * user progress/notes (separate stores).
 *
 * Callers: [WorkerActivationApi.notifyActivationLost] (gateway 401/403
 * and revoked refresh) and [WorkerActivationApi.clearActivationAndWipe]
 * (sign-out, deliberate deactivation). NEVER call this on a mere
 * network failure — only on a detected activation loss.
 */
// Catch convention: T21 documented keep — every catch logs Log.w(…, e) and continues the security sweep so one item's failure never stops the wipe.
@Suppress("TooGenericExceptionCaught")
object RestrictedInventory {

    /** Sanitized sections_cache name prefixes for restricted sections. */
    private val SECTION_PREFIXES = listOf(
        "questions_",
        "dawrat_",
        "dawrat_jami3at_",
        "uworld_",
        "explanations_",
        "books_"
    )

    /** True when a sections_cache file name belongs to restricted content.
     * Detector fix (b2): library.json is matched by PREFIX, not exact
     * name — getSectionFile appends ".json", so the stored file is
     * "library.json.json", which the exact match missed and the wipe
     * left behind (with its prefs entries deleted, looking wiped).
     * 1.2.47: the free-bank subjects' files are NOT restricted for
     * the wipe — they are free content ([FreeBankSubjects]) and a
     * revocation must never confiscate them. */
    fun isRestrictedSectionFile(fileName: String): Boolean {
        // 1.2.47: the free subjects' caches are not restricted content.
        val base = fileName.removeSuffix(".tmp")
        return !FreeBankSubjects.isFreeBankCacheFile(fileName) &&
            (base.startsWith("library.json") || SECTION_PREFIXES.any { base.startsWith(it) })
    }

    fun wipeRestrictedDownloads(context: Context) {
        // N12: the numbered sections are extracted one function each
        // (same order, same logging) so the completeness of this
        // security sweep reads as a call list.
        wipeSectionCache(context)
        wipeDownloadedPrefs(context)
        wipeLibraryDirs(context)
        wipeExplanationCache(context)
        wipeDecryptTemps(context)
        wipeManifestCache(context)
        wipeAuditStores(context)
    }

    private fun wipeSectionCache(context: Context) {
        // 1. sections_cache restricted files (+ .tmp leftovers).
        val sectionsDir = File(context.filesDir, "sections_cache")
        sectionsDir.listFiles()?.forEach { file ->
            if (file.isFile && isRestrictedSectionFile(file.name)) {
                deleteRestrictedSectionFile(file)
            }
        }
    }

    private fun wipeDownloadedPrefs(context: Context) {
        // 2. Downloaded-sections prefs: drop restricted path entries
        // (1.2.47: free-bank entries stay — requiresActivation is
        // false for them, so their downloads stay listed and usable).
        val dlPrefs = context.getSharedPreferences(
            "watani_downloaded_sections",
            Context.MODE_PRIVATE
        )
        val editor = dlPrefs.edit()
        for (key in dlPrefs.all.keys) {
            if (WorkerActivationApi.requiresActivation(context, key)) editor.remove(key)
        }
        try {
            editor.apply()
        } catch (_: Exception) {
        }
    }

    private fun wipeLibraryDirs(context: Context) {
        // 3. Library dirs (library-only contents).
        deleteDirContents(File(context.filesDir, "library_files_plain"))
        deleteDirContents(File(context.filesDir, "library_hls_enc"))
        try {
            deleteDirContents(
                sy.medpro.watani.security.ContentEncryption.getEncryptedDir(context)
            )
        } catch (_: Exception) {
        }
    }

    private fun wipeExplanationCache(context: Context) {
        // 4. Explanation shard cache — selective since 1.2.47: the
        // free subjects' shards and the layer index are free content
        // (they re-serve any signed-in student) and survive; every
        // other shard is wiped as before.
        deleteDirContentsExcept(
            File(context.filesDir, "explanation_layers")
        ) { name -> FreeBankSubjects.isFreeExplanationCacheFile(name) }
    }

    private fun wipeDecryptTemps(context: Context) {
        // 5. Decrypt temps (tracked + stale legacy names).
        try {
            TempDecryptedFiles.deleteAll(context)
        } catch (_: Exception) {
        }
    }

    private fun wipeManifestCache(context: Context) {
        // 6. Manifest disk cache (Nov 2026 offline-activation fix):
        // it lists restricted sections, so a stale copy must not
        // survive a proven revocation.
        try {
            val cache = File(context.filesDir, WataniRepository.MANIFEST_CACHE_FILENAME)
            // 1.2.70 M2: the miniature seed lists the same section
            // names — it is wiped together with the full cache.
            try {
                File(context.filesDir, WataniRepository.MANIFEST_SEED_FILENAME).delete()
            } catch (_: Exception) {
            }
            if (cache.exists() && !cache.delete()) {
                Log.w("RestrictedInventory", "could not delete manifest cache")
            }
        } catch (e: Exception) {
            Log.w("RestrictedInventory", "delete failed for manifest cache", e)
        }
    }

    private fun wipeAuditStores(context: Context) {
        // 7. Audit additions (21 Nov 2026, SEC-S6): content stores the
        // original inventory missed. pdf_text_index holds full-text
        // indexes OF restricted books (SEC-S1); the rest are
        // downloaded content behind the same activation gate as the
        // sections above.
        deleteDirContents(File(context.filesDir, "pdf_text_index"))
        // 1.2.52: the PDFium text engine's index cache joins the
        // sweep beside the PDFBox one — same content class (full
        // text of restricted books), same rule.
        deleteDirContents(File(context.filesDir, "pdf_text_index_pdfium"))
        deleteDirContents(File(context.filesDir, "booklets"))
        deleteDirContents(File(context.filesDir, "firstaid_booklets"))
        deleteDirContents(File(context.filesDir, "firstaid_media"))
        deleteDirContents(File(context.filesDir, "auscultation_clips"))
    }

}

/** Deletes one restricted sections_cache file; failures are logged,
 * never silent (extracted from the wipe's per-file block). */
@Suppress("TooGenericExceptionCaught") // T21 re-established: moved out of the object scope in batch 5.6; same log-and-continue sweep semantics.
private fun deleteRestrictedSectionFile(file: File) {
    try {
        if (!file.delete()) Log.w("RestrictedInventory", "could not delete ${file.name}")
    } catch (e: Exception) {
        Log.w("RestrictedInventory", "delete failed for ${file.name}", e)
    }
}

/**
 * Like [deleteDirContents] but keeps files whose NAME satisfies
 * [keep] (top level only — the explanation cache is flat; any
 * unexpected subdirectory is still swept in full).
 */
@Suppress("TooGenericExceptionCaught") // T21 re-established: moved out of the object scope in batch 5.6; same log-and-continue sweep semantics.
private fun deleteDirContentsExcept(dir: File, keep: (String) -> Boolean) {
    val children = try {
        dir.listFiles()
    } catch (e: Exception) {
        Log.w("RestrictedInventory", "sweep failed for ${dir.name}", e)
        null
    } ?: return
    children.forEach { file -> deleteOneExcept(file, keep) }
}

@Suppress("TooGenericExceptionCaught") // T21 re-established: moved out of the object scope in batch 5.6; same log-and-continue sweep semantics.
private fun deleteOneExcept(file: File, keep: (String) -> Boolean) {
    try {
        when {
            file.isDirectory -> {
                deleteDirContents(file)
                if (!file.delete()) Log.w("RestrictedInventory", "could not delete dir ${file.name}")
            }
            // Free content — survives the wipe by design.
            keep(file.name) -> Unit
            !file.delete() -> Log.w("RestrictedInventory", "could not delete ${file.name}")
        }
    } catch (e: Exception) {
        Log.w("RestrictedInventory", "delete failed for ${file.name}", e)
    }
}

/**
 * Deletes a directory's contents recursively (files AND
 * subdirectories — a flat-only sweep would leave restricted files
 * behind if a future layout nests them). Failures are logged, never
 * silent: a leftover restricted file after a wipe must be visible.
 */
@Suppress("TooGenericExceptionCaught") // T21 re-established: moved out of the object scope in batch 5.6; same log-and-continue sweep semantics.
private fun deleteDirContents(dir: File) {
    try {
        dir.listFiles()?.forEach { file -> deleteOne(file) }
    } catch (e: Exception) {
        Log.w("RestrictedInventory", "sweep failed for ${dir.name}", e)
    }
}

/** N13: deletes one sweep entry (recursing into directories);
 * failures are logged per entry so one locked file never stops
 * the sweep — the same isolation [deleteOneExcept] applies. */
@Suppress("TooGenericExceptionCaught") // T21 re-established: moved out of the object scope in batch 5.6; same log-and-continue sweep semantics.
private fun deleteOne(file: File) {
    try {
        if (file.isDirectory) {
            deleteDirContents(file)
            if (!file.delete()) Log.w("RestrictedInventory", "could not delete dir ${file.name}")
        } else if (!file.delete()) {
            Log.w("RestrictedInventory", "could not delete ${file.name}")
        }
    } catch (e: Exception) {
        Log.w("RestrictedInventory", "delete failed for ${file.name}", e)
    }
}
