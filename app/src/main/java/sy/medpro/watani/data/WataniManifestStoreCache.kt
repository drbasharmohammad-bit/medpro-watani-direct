package sy.medpro.watani.data

import java.io.File
import kotlin.text.Charsets

/**
 * D16-C (wave 5, §4.3 seam (e)): the manifest-cache file
 * helpers of [WataniManifestStore] — the cache/seed file
 * roots and the miniature-seed writer — as same-package
 * extension functions (the D16-A/B TooManyFunctions cure
 * pattern), bodies verbatim from WataniRepository.
 */
/**
 * Offline-activation fix (Nov 2026, doctor's order): the manifest is
 * a FREE path (fetched directly from Pages, never through the
 * gateway), so a copy is cached on disk. An activated account must
 * keep seeing its sections offline — without a cache, every cold
 * start offline failed the fetch and HomeScreen showed only a
 * "connection error" wall even though the sections were downloaded.
 * On any fetch failure the cached manifest is served instead; only
 * when there is no cache at all does the failure reach the UI (and
 * MainViewModel then falls back to the downloaded-sections registry).
 * The cache never grants access by itself: restricted tabs and quiz
 * entry still re-check the local activation, and restricted fetches
 * still go through the gateway.
 */
internal fun WataniManifestStore.manifestCacheFile(): File = File(context.filesDir, WataniRepository.MANIFEST_CACHE_FILENAME)

/** 1.2.70 M2: the miniature manifest seed — version + section
 * PATHS ONLY (no hashes/counts/content), one per line, in a tiny
 * raw file. Reading it synchronously costs microseconds, so the
 * home lists can render section NAMES at the first frame while
 * the full encrypted manifest decrypts/parses on IO. Written
 * alongside every full-cache save; wiped with it on revocation
 * (RestrictedInventory deletes both files). */
internal fun WataniManifestStore.manifestSeedFile(): File = File(context.filesDir, WataniRepository.MANIFEST_SEED_FILENAME)

internal fun WataniManifestStore.saveManifestSeed(manifest: ManifestResponse) {
    try {
        val text = buildString {
            append(manifest.version ?: "").append('\n')
            manifest.files?.keys?.forEach { append(it).append('\n') }
        }
        manifestSeedFile().writeText(text, Charsets.UTF_8)
    } catch (_: Exception) {
        // Best-effort like the full cache write.
    }
}
