package sy.medpro.watani.data

import java.io.File

/**
 * Download-once asset cache for the seasonal pack (1.2.68): the
 * Lottie JSON and the banner image are fetched at most once per
 * pack fingerprint, kept under the app's files dir, and reused
 * on every later launch — the entry path only ever READS this
 * cache, so a slow or dead network can never delay or break the
 * student's entry; the worst case is the default look.
 *
 * One cache instance serves ONE entry (its own directory).
 * The transport is injected so the cache contract (fetch once,
 * refetch on fingerprint change, failure leaves no half state
 * and never throws) is Layer-3 testable on the JVM
 * (SeasonalPackIntegrationTest) while production wires OkHttp
 * ([SeasonalPackStore]).
 */
class SeasonalAssetCache(
    private val dir: File,
    private val fetch: (String) -> ByteArray?
) {

    fun animationFile(): File = File(dir, "anim.json")

    private fun fingerprintFile(): File = File(dir, "fingerprint.txt")

    /**
     * Ensures the pack's assets are on disk. Returns true when
     * every asset the pack asks for is present afterwards. A
     * fingerprint match means the assets are already the pack's
     * own — nothing is fetched again. Any failure returns false
     * and leaves the fingerprint unwritten, so a later launch
     * retries the download instead of blessing a half pack.
     */
    fun ensure(pack: SeasonalEntry): Boolean {
        return try {
            dir.mkdirs()
            val fp = pack.fingerprint()
            val stored = try {
                fingerprintFile().takeIf { it.exists() }?.readText()
            } catch (_: Exception) {
                null
            }
            if (stored == fp) return assetsPresent(pack)
            // Another entry version: its file is not this
            // entry's — drop it before fetching fresh.
            animationFile().delete()
            fingerprintFile().delete()
            // Entry-screen-only scope: the animation is the one
            // asset the app ever fetches or reads.
            val ok = fetchTo(pack.animationUrl, animationFile())
            if (ok && assetsPresent(pack)) {
                fingerprintFile().writeText(fp)
                true
            } else {
                false
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun fetchTo(url: String, target: File): Boolean {
        val bytes = try {
            fetch(url)
        } catch (_: Exception) {
            null
        }
        return if (bytes == null || bytes.isEmpty()) {
            false
        } else {
            try {
                target.writeBytes(bytes)
                target.length() > 0L
            } catch (_: Exception) {
                false
            }
        }
    }

    private fun assetsPresent(pack: SeasonalEntry): Boolean {
        return animationFile().exists() && animationFile().length() > 0L
    }

    /** Drops every cached asset (pack removed at the gateway). */
    fun clear() {
        try {
            dir.deleteRecursively()
        } catch (_: Exception) {
            // A cache that cannot be cleared is still never read
            // for a pack that is gone — the store stops asking.
        }
    }
}
