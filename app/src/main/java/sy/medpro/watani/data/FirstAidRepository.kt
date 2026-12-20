package sy.medpro.watani.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 1.2.70 C2 (first step of the audit's staged WataniRepository
 * split): the First Aid domain, extracted from the god class into
 * its own repository. This is a MOVE, not a rewrite — every
 * function below is the pre-extraction body verbatim, with the
 * shared platform services it always used (section-cache files,
 * manifest refresh, the resumable fetch, temp install) now called
 * through [host], the WataniRepository that owns them. All public
 * entry points keep their names and signatures as one-line
 * delegates on WataniRepository, so no caller changed.
 *
 * The domain's process-wide state (parsed-section cache, refresh
 * scope + stamps, refresh interval, seed assets) moved with it
 * into this class's companion — it was companion state on
 * WataniRepository for exactly the same process-sharing reason.
 *
 * What did NOT move (recorded debt, staged plan in
 * BUILD_STATUS.md): the bank/download core, the library/HLS
 * domain and the cases/packs getters still live in
 * WataniRepository; PdfViewerScreen and MainActivity.onCreate
 * are untouched. No behaviour change anywhere in this extraction.
 */
// Catch convention (docs/CATCH_CONVENTION.md §1.1): documented keep — see CLUSTER2 disposition plan. S6/T11:
// seed/getter failures fall back to the network read / a visible unavailable state.
@Suppress("SwallowedException", "TooGenericExceptionCaught")
class FirstAidRepository internal constructor(
    internal val context: Context,
    private val moshi: com.squareup.moshi.Moshi,
    internal val host: WataniRepository
) {

    // ---------------- First Aid - Med Pro (firstaid/, 1.2.36) ----------------
    // FREE family: files live on the public origin and flow through the
    // ordinary manifest + downloadSection path (never the gateway, never
    // a restricted list). Every getter is cache-first via readSectionText;
    // a cached copy is silently refreshed through refreshSectionIfStale
    // (hash-compare, no-op when current), and a missing copy is pulled
    // once through fetchManifest + downloadSection. Null on any failure —
    // the section screen owns the retry/empty states.

    /** Background stale-refresh for a First Aid path (1.2.43):
     * fire-and-forget on the process scope, throttled per path to
     * one attempt per [FIRST_AID_REFRESH_MIN_INTERVAL_MS] so tab
     * re-entries and unit opens never storm the network. A refresh
     * that installs a newer file changes the cache file's stamp, so
     * the in-memory parsed entry invalidates itself on next read. */
    private fun scheduleFirstAidRefresh(path: String) {
        val now = System.currentTimeMillis()
        val last = firstAidRefreshStamps[path] ?: 0L
        if (now - last < FIRST_AID_REFRESH_MIN_INTERVAL_MS) return
        firstAidRefreshStamps[path] = now
        firstAidRefreshScope.launch {
            try {
                host.refreshSectionIfStale(path)
            } catch (_: Exception) {
            }
        }
    }

    /** Installs the bundled structure seed for [path] (the two step
     * indexes only — see FIRST_AID_SEED_ASSETS) into the encrypted
     * section cache. Only when NO cache file exists yet: a real
     * downloaded copy is never overwritten by the older seed. */
    private fun seedFirstAidSection(path: String): Boolean {
        val asset = FIRST_AID_SEED_ASSETS[path]
        return asset != null && !host.getSectionFile(path).exists() && try {
            val text = context.assets.open(asset)
                .bufferedReader(Charsets.UTF_8).use { it.readText() }
            host.writeSectionText(path, text)
        } catch (e: Exception) {
            false
        }
    }

    private fun firstAidFileStamp(path: String): String? {
        val file = host.getSectionFile(path)
        return if (file.exists()) "${file.lastModified()}:${file.length()}" else null
    }

    internal suspend fun <T> getFirstAidSection(path: String, clazz: Class<T>): T? =
        withContext(Dispatchers.IO) {
            try {
                // 1.2.43 cache-first contract (doctor's order): a
                // parsed in-memory copy or the on-disk cache returns
                // IMMEDIATELY — the stale-refresh runs in the
                // background and never blocks the first draw again.
                val stamp = firstAidFileStamp(path)
                if (stamp != null) {
                    @Suppress("UNCHECKED_CAST")
                    val hit = sharedFirstAidCache.get(path, stamp) as? T
                    if (hit != null) {
                        scheduleFirstAidRefresh(path)
                        return@withContext hit
                    }
                }
                var text = host.readSectionText(path)
                if (text == null && seedFirstAidSection(path)) {
                    text = host.readSectionText(path)
                }
                val parsed = text?.let { moshi.adapter(clazz).fromJson(it) }
                if (parsed != null) {
                    firstAidFileStamp(path)?.let {
                        sharedFirstAidCache.put(path, it, text.length, parsed as Any)
                    }
                    scheduleFirstAidRefresh(path)
                    return@withContext parsed
                }
                // Nothing cached and no seed: the one genuine
                // network path — pull the file once (extracted
                // helper; this getter sits at the complexity gate).
                fetchFirstAidSectionFresh(path, clazz)
            } catch (e: Exception) {
                null
            }
        }

    /** The network tail of [getFirstAidSection]: manifest → download
     * → parse → memory-cache. Null on any failure. */
    private suspend fun <T> fetchFirstAidSectionFresh(path: String, clazz: Class<T>): T? {
        // Cache audit fix F2 (1.2.45, بند 6): the section screen
        // fires four of these loads in parallel at first open; each
        // used to fetch the manifest independently. The refresh
        // snapshot (60-second TTL) collapses the burst into one
        // shared fetch, exactly like every other refresh check.
        val entry = host.fetchManifestForRefresh()?.files?.get(path)
        val freshText = if (entry != null && host.downloadSection(path, entry).isSuccess) {
            host.readSectionText(path)
        } else {
            null
        }
        val fresh = freshText?.let { moshi.adapter(clazz).fromJson(it) }
        if (fresh != null) {
            firstAidFileStamp(path)?.let {
                sharedFirstAidCache.put(path, it, freshText?.length ?: 0, fresh as Any)
            }
        }
        return fresh
    }



















    companion object {
        // ── First Aid load-path repair (1.2.43, doctor's device
        // report: section jank + «الواجهة الثابتة تكون عند الطالب من
        // تحميل التطبيق») ──────────────────────────────────────────
        // Before 1.2.43 every First Aid getter AWAITED a full manifest
        // network fetch inline before returning even a warm cached
        // copy (refreshSectionIfStale → fetchManifest, no TTL), the
        // section host awaited four such loads sequentially behind a
        // spinner, tab switches destroyed the composition and repeated
        // the whole chain, and nothing was parsed-cached in memory.
        // The pieces below implement the mandated shape: cache-first
        // with INSTANT return, refresh in the background (throttled),
        // a process-wide parsed cache stamped by the cache file's own
        // (mtime, length) so a refreshed file invalidates itself, a
        // 60-second TTL on the manifest used by refresh checks, and
        // bundled STRUCTURE seeds for the two step indexes.

        private val sharedFirstAidCache = EnvelopeCache<Any>()

        /** 1.2.93 flicker fix: first-frame seed of a step index
         * from the process parse cache (null until parsed once
         * this process); the background load still validates. */
        fun peekFirstAidIndex(step: Int): FirstAidIndexDto? =
            sharedFirstAidCache.peek("firstaid/index_step$step.json")
                as? FirstAidIndexDto

        internal val firstAidRefreshScope = kotlinx.coroutines.CoroutineScope(
            kotlinx.coroutines.SupervisorJob() + Dispatchers.IO
        )

        private val firstAidRefreshStamps =
            java.util.concurrent.ConcurrentHashMap<String, Long>()

        private const val FIRST_AID_REFRESH_MIN_INTERVAL_MS = 5 * 60 * 1000L
        internal const val PDF_HEADER_LENGTH = 5

        /** Bundled seeds: ONLY the two step indexes — the section's
         * navigation skeleton (system names, unit titles, counts).
         * No questions, no explanations, no unit content: those keep
         * flowing through the normal download path (the doctor's
         * standing rule against embedding valuable content in the
         * APK stands). The seed installs into the encrypted section
         * cache on first use and is then silently refreshed like any
         * cached copy, so a fresh install shows the section's full
         * structure instantly, offline. */
        private val FIRST_AID_SEED_ASSETS: Map<String, String> = mapOf(
            "firstaid/index_step1.json" to "firstaid/index_step1.json",
            "firstaid/index_step2.json" to "firstaid/index_step2.json"
        )
    }
}
