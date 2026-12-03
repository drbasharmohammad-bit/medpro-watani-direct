package sy.medpro.watani.ui.explanation

import java.io.File

/**
 * One-time cleanup of legacy sanitized cache files (they are caches,
 * never user data, and are re-downloaded on demand if still needed).
 * Extracted verbatim from ExplanationRepository (Wave 5, D-16 seam):
 * the sweep is a self-contained maintenance concern over the cache
 * directory; the repository keeps only the once-only guard flag.
 */
internal object LegacyExplanationCacheCleanup {

    fun sweep(dir: File) {
        try {
            // G1: the ".fp" fingerprint sidecars are part of the cache
            // and survive the sweep alongside the shard files.
            val keep = Regex("^[0-9a-f]{16}\\.(json|tmp|fp)$")
            // Phase-2b: the encrypted store writes atomically via a
            // "<name>.enc.tmp" sibling (ContentEncryption) — never let
            // this sweep delete an in-flight encrypted write.
            val keepEncTmp = Regex("^[0-9a-f]{16}\\.json\\.enc\\.tmp$")
            dir.listFiles()?.forEach { f ->
                if (f.name == "index.json" || f.name == "index.json.enc.tmp") return@forEach
                if (!keep.matches(f.name) && !keepEncTmp.matches(f.name)) {
                    deleteLegacyQuietly(f)
                }
            }
        } catch (_: Exception) {
        }
    }

    /** N5: deletes one legacy cache file, swallowing any failure — the
     * sweep continues with the next file either way. */
    private fun deleteLegacyQuietly(file: File) {
        try {
            file.delete()
        } catch (_: Exception) {
        }
    }
}
