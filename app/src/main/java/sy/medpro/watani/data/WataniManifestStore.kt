package sy.medpro.watani.data

import android.content.Context
import com.squareup.moshi.Moshi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlin.text.Charsets

/**
 * D16-C (wave 5, CLUSTER5 §4.3 seam (e)): the section-refresh /
 * manifest-cache family — the manifest fetch, the on-disk
 * manifest cache and its miniature seed, the refresh snapshot,
 * and the downloaded-sections registry state — extracted from
 * WataniRepository into its own store. This is a MOVE, not a
 * rewrite: every function below is the pre-extraction body
 * verbatim, with the shared platform services it always used
 * (the parsed-envelope caches and the pack repository's caches
 * and question-id index, which stay with the download core)
 * now called through [host], the WataniRepository that owns
 * them. All public entry points keep their names and
 * signatures as one-line delegates on WataniRepository, so no
 * caller changed.
 *
 * The family's own state moved with it: the registry prefs and
 * its state flow, the Retrofit manifest API (its only caller
 * was [fetchManifest]) and the companion refresh snapshot.
 * The manifest file-name constants and the pure seed parser
 * stay in the WataniRepository companion: RestrictedInventory
 * and the unit tests address them there, so the moved bodies
 * read them qualified through it, exactly as the sibling
 * extraction files already read the host's constants.
 */
// Catch convention (docs/CATCH_CONVENTION.md §1.1): documented keep — see CLUSTER2 disposition plan. S14/T24:
// cache-read family returns null = «unavailable» (callers render that state); other sites convert to Result.failure
// or fall back to cache — documented family contract (the WataniRepository class-level keep, re-established
// here for the bodies that moved with this family).
@Suppress("SwallowedException", "TooGenericExceptionCaught", "TooManyFunctions")
class WataniManifestStore internal constructor(
    internal val context: Context,
    private val moshi: Moshi,
    internal val host: WataniRepository
) {

    // 1.2.83 (§2): the manifest no longer comes from a Retrofit
    // call to the public manifest.json — [GatewayManifestFetch]
    // fetches it from GET /v1/manifest with a Bearer token. The
    // Retrofit instance that served the public manifest is gone.

    internal val prefs = context.getSharedPreferences("watani_downloaded_sections", Context.MODE_PRIVATE)

    // 1.2.70 M2: the registry is NOT read synchronously in the
    // constructor any more. Repositories are built on the main thread
    // (MainViewModel init, remember{} in screens), and the old
    // constructor ran SharedPreferences.all + a full parse before the
    // first frame. The flow now starts empty and is populated from
    // Dispatchers.IO by [init] below; every later mutation still
    // reloads synchronously on its own (background) call path, as
    // before.
    //
    // The state itself is PROCESS-WIDE (companion), not per
    // instance: screens and the pack managers build their own
    // WataniRepository, and a download finished through one of
    // those instances used to update only ITS flow — the main
    // view model's list stayed stale, so the downloaded section
    // appeared only after closing and reopening the app (owner's
    // report). One shared flow: every install publishes to every
    // observer in the same session, whichever instance ran it.
    internal val downloadedSectionsState: MutableStateFlow<List<DownloadedSectionEntity>>
        get() = sharedDownloadedSectionsState
    val downloadedSectionsFlow: Flow<List<DownloadedSectionEntity>> =
        sharedDownloadedSectionsState.asStateFlow()

    /** Republishes the registry from prefs under the registry
     * lock: the load and the assignment are one atomic step, so a
     * slow snapshot can never overwrite a newer install that
     * landed while it was being read (parallel downloads each
     * save + reload; without the lock the last ASSIGNMENT could
     * be the oldest snapshot and a finished section vanished
     * from the UI until the next app start). */
    internal fun publishDownloadedSections() {
        synchronized(registryLock) {
            downloadedSectionsState.value = loadDownloadedSections()
        }
    }

    /** Removes one registry entry and republishes, under the
     * same lock (the pair-download rollback path). */
    internal fun removeDownloadedSection(path: String) {
        synchronized(registryLock) {
            prefs.edit().remove(path).apply()
            downloadedSectionsState.value = loadDownloadedSections()
        }
    }

    internal fun loadDownloadedSections(): List<DownloadedSectionEntity> {
        val allEntries = prefs.all
        val list = mutableListOf<DownloadedSectionEntity>()
        for ((path, value) in allEntries) {
            if (value is String) {
                val parts = value.split("|")
                if (parts.size >= MIN_PARTS_FOR_BUNDLE) {
                    list.add(
                        DownloadedSectionEntity(
                            sectionPath = path,
                            version = parts[0],
                            hash = parts[1],
                            count = parts[2].toIntOrNull() ?: 0,
                            downloadedAt = parts[3].toLongOrNull() ?: 0L
                        )
                    )
                }
            }
        }
        return list
    }

    internal fun saveDownloadedSection(entity: DownloadedSectionEntity) {
        val value = "${entity.version}|${entity.hash}|${entity.count}|${entity.downloadedAt}"
        // Apply + reload + publish under the registry lock (see
        // publishDownloadedSections): concurrent installs can
        // never publish a snapshot that predates another install.
        synchronized(registryLock) {
            prefs.edit().putString(entity.sectionPath, value).apply()
            downloadedSectionsState.value = loadDownloadedSections()
        }
        // Fresh bytes on disk: any envelope parsed from the previous
        // download of this section is stale (1.2.27 cache).
        host.subjectEnvelopeCache.evict(entity.sectionPath)
        host.yearsEnvelopeCache.evict(entity.sectionPath)
        host.pack.dawraRecordsCache.evict(entity.sectionPath)
        host.conceptsEnvelopeCache.evict(entity.sectionPath)
        // The registry fingerprint guard would catch this anyway;
        // dropping eagerly keeps a stale id->path map from ever
        // being served between the save and the next lookup.
        host.pack.questionIdIndex = null
        host.pack.questionIdIndexFingerprint = null
    }

    /** Reloads the downloaded-sections flow from prefs (after an
     * external wipe, e.g. sign-out or deactivation from another screen). */
    fun refreshDownloadedSections() {
        publishDownloadedSections()
        // An external wipe may have removed section files behind
        // the registry's back — never serve a parsed envelope for
        // content whose on-disk state was just reset (1.2.27).
        host.subjectEnvelopeCache.clear()
        host.conceptsEnvelopeCache.clear()
        host.pack.questionIdIndex = null
        host.pack.questionIdIndexFingerprint = null
    }

    /** The miniature seed, synchronously (see [saveManifestSeed]):
     * a ManifestResponse whose file entries carry names only. Null
     * when no seed was ever written. Pure parse of the line format
     * lives in [parseManifestSeed] so it is unit-testable.
     *
     * Legacy fallback (CI 46831231686, F1 regression): an install
     * whose disk holds ONLY the full manifest cache — written
     * before M2 existed, so no miniature seed file was ever saved
     * — used to seed NOTHING synchronously (manifestVersion null
     * at the first frame, the F1 spinner back). When the seed file
     * is absent, the seed is derived ONCE from the full disk
     * manifest (its stored version + entries are exactly what F1
     * seeded) and the miniature seed is persisted alongside, so
     * every later cold start takes the miniature path alone and
     * the full decrypt+parse stays on IO in
     * [loadCachedManifestAsync]. The M2 design stands for every
     * install that has the seed file. */
    fun cachedManifestSeed(): ManifestResponse? {
        return try {
            val file = manifestSeedFile()
            if (file.exists()) {
                WataniRepository.parseManifestSeed(file.readText(Charsets.UTF_8))
            } else {
                val full = loadManifestCache() ?: return null
                saveManifestSeed(full)
                full
            }
        } catch (_: Exception) {
            null
        }
    }

    /** The FULL cached manifest, loaded/decrypted/parsed on
     * Dispatchers.IO (1.2.70 M2) — the async replacement for the old
     * synchronous main-thread [cachedManifest] seed in
     * MainViewModel.init. */
    suspend fun loadCachedManifestAsync(): ManifestResponse? =
        withContext(Dispatchers.IO) { loadManifestCache() }

    private fun saveManifestCache(manifest: ManifestResponse) {
        saveManifestSeed(manifest)
        try {
            // Phase-2b hardening: the disk copy lists restricted
            // sections and is already wiped on revocation
            // (RestrictedInventory) — it is now also stored ENCRYPTED
            // through the central point, after serialization of the
            // already-fetched (verified) manifest above.
            SectionCacheCrypto.writeText(
                manifestCacheFile(),
                moshi.adapter(ManifestResponse::class.java).toJson(manifest)
            )
        } catch (_: Exception) {
            // Best-effort: a failed cache write must never fail the fetch.
        }
    }

    private fun loadManifestCache(): ManifestResponse? {
        var result: ManifestResponse? = null
        try {
            val file = manifestCacheFile()
            if (file.exists()) {
                // Phase-2b: central decrypting read — a legacy plaintext
                // manifest_cache.json is migrated to encrypted form here.
                val text = SectionCacheCrypto.readText(context, file)
                if (text != null) {
                    result = moshi.adapter(ManifestResponse::class.java).fromJson(text)
                }
            }
        } catch (_: Exception) {
            result = null
        }
        return result
    }

    /**
     * The on-disk manifest cache, synchronously (cache audit fix
     * F1, 1.2.45): MainViewModel seeds its section lists from this
     * at construction, so a cold start renders the sections from
     * the complete signed manifest already on the device instead
     * of sitting behind the «جاري جلب الفهرس» spinner until the
     * network answers — the fetch then runs as a background
     * refresh whose success replaces the seed and whose failure
     * leaves it standing. Null when no cache was ever written.
     */
    fun cachedManifest(): ManifestResponse? = loadManifestCache()

    suspend fun fetchManifest(): Result<ManifestResponse> = withContext(Dispatchers.IO) {
        try {
            // 1.2.83 (§2): the manifest comes from the gateway
            // (GET /v1/manifest, Bearer token) — never from the
            // public manifest.json again. On failure the on-disk
            // cache is the fallback; there is no public fallback.
            val text = GatewayManifestFetch.fetchManifestText(context)
            if (text != null) {
                val manifest = moshi.adapter(ManifestResponse::class.java).fromJson(text)
                if (manifest != null) {
                    saveManifestCache(manifest)
                    return@withContext Result.success(manifest)
                }
            }
            loadManifestCache()?.let { return@withContext Result.success(it) }
            Result.failure(Exception("تعذر جلب الفهرس — تحقق من الاتصال وحاول مجددًا."))
        } catch (e: Exception) {
            loadManifestCache()?.let { return@withContext Result.success(it) }
            Result.failure(Exception("تعذر الاتصال بخادم الفهرس — تحقق من الشبكة وحاول مجددًا.", e))
        }
    }

    /** The manifest for refresh checks: a process-wide snapshot is
     * reused for [REFRESH_MANIFEST_TTL_MS] before a fresh fetch
     * (1.2.43 — see the companion note). Failure serves the snapshot
     * when one exists, else null. */
    internal suspend fun fetchManifestForRefresh(): ManifestResponse? {
        val now = System.currentTimeMillis()
        val snapshot = refreshManifestCache
        val fresh = if (snapshot != null && now - refreshManifestCacheAt < REFRESH_MANIFEST_TTL_MS) {
            null
        } else {
            fetchManifest().getOrNull()
        }
        if (fresh != null) {
            refreshManifestCache = fresh
            refreshManifestCacheAt = now
        }
        return fresh ?: snapshot
    }

    companion object {
        /** The one downloaded-sections registry state for the
         * whole process (see the property note above): every
         * WataniRepository instance publishes into and observes
         * this same flow. */
        internal val sharedDownloadedSectionsState =
            MutableStateFlow<List<DownloadedSectionEntity>>(emptyList())

        /** Serializes every registry mutation + republication
         * (save, remove, refresh, initial load) so the published
         * snapshot is never older than an install that already
         * landed. */
        internal val registryLock = Any()

        /** Manifest snapshot reused by refresh checks for 60 s
         * (1.2.43): collapses the burst of manifest fetches that
         * every section open used to fire (one per getter) into at
         * most one per minute. Refresh checks are best-effort and
         * hash-compare against this snapshot; explicit downloads keep
         * using [fetchManifest] directly. */
        @Volatile
        private var refreshManifestCache: ManifestResponse? = null

        @Volatile
        private var refreshManifestCacheAt: Long = 0L

        private const val REFRESH_MANIFEST_TTL_MS = 60_000L

        private const val MIN_PARTS_FOR_BUNDLE = 4
    }
}
