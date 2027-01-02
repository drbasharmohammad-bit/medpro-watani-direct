package sy.medpro.watani.data

import android.content.Context
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.security.MessageDigest

/**
 * «زوادة الطالب» repository (build 1.2.51) — two halves:
 *
 * **Published packs (reading).** A subject's pack is a plain content
 * file (`tips/<subject>.json` on the content host, registered in the
 * manifest with a sha256[:16] hash + size). Packs are PUBLIC study
 * content — students' published tips — so they cache as plain files
 * under `filesDir/tips_cache/` (not in the encrypted sections cache,
 * whose family verification does not know the tips family). Rules:
 * - Cache-first: a cached pack renders instantly; opening a subject
 *   whose pack is missing downloads it; a manifest hash that differs
 *   from the cached one triggers a SILENT background refresh.
 * - A missing pack (not yet published for that subject) is a normal
 *   EMPTY section — never an error.
 * - Downloads verify size + sha256[:16] against the manifest entry
 *   when one is available; a failed verification keeps the old copy.
 * - Bank integration: [WataniRepository.downloadSection] calls
 *   [ensurePackForBankDownload] after a national-bank subject shard
 *   lands, so a full subject download brings its tips pack with it.
 * - Offline-first (1.2.121, owner's order): the whole زوادة lives
 *   ON the student's device, not live-linked. [syncAllPacks]
 *   downloads every published pack proactively — at app start and
 *   on connectivity return ([onAppStartScheduled]) and when the
 *   section opens — so reading never needs the network. We update
 *   the content server-side only; a manifest hash change silently
 *   refreshes that subject's pack on the next sync. A failed or
 *   offline sync keeps every cached pack exactly as it was.
 *
 * **Outbox (writing).** Per-account SharedPreferences store (the
 * repo's persistence pattern — Logbook/ProfileNameStore; no DataStore
 * exists in this codebase) feeding a [TipsSyncEngine] over the
 * worker gateway. Flush triggers: at submit, at app start
 * ([onAppStart]), on connectivity return (MainActivity's network
 * callback), and whenever the tips screens open.
 */
@Suppress("TooManyFunctions")
object TipsRepository {

    private const val PREF_PACK_HASHES = "watani_tips_packs"
    private const val PREF_CONFIG = "watani_tips_config"
    private const val KEY_WRITING_MODE = "tips_writing"
    private const val OUTBOX_PREF_BASE = "watani_tips_outbox"
    private const val KEY_OUTBOX = "outbox_json"
    private const val SHA_PREFIX_LENGTH = 16
    private const val DOWNLOAD_BUFFER_BYTES = 16 * 1024
    private const val KEY_LAST_PACK_SYNC_MS = "tips_last_pack_sync_ms"
    private const val KEY_PUBLISHED_PACK_COUNT = "tips_published_pack_count"
    // How often the proactive all-packs sync may re-check the
    // manifest (missing packs always bypass the throttle).
    private const val PACK_SYNC_MIN_INTERVAL_MS = 60 * 60 * 1000L

    // D12/C7: the factory INTERACTIVE profile (read 30 s -> 60 s
    // by design — the profile value; packs are small and the
    // longer stall window only ever helps a weak link finish).
    private val client: OkHttpClient =
        sy.medpro.watani.security.NetworkFactory.client(
            sy.medpro.watani.security.NetworkFactory.Profile.INTERACTIVE
        )

    // ---------------------------------------------------------------
    // Published packs
    // ---------------------------------------------------------------

    private fun packDir(context: Context): File =
        File(context.filesDir, "tips_cache").apply { if (!exists()) mkdirs() }

    private fun packFile(context: Context, subject: String): File =
        File(packDir(context), subject.trim() + ".json")

    /** The cached pack, synchronously — the screens' first paint. */
    fun cachedPack(context: Context, subject: String): TipsPack? {
        val file = packFile(context, subject)
        if (!file.exists()) return null
        return try {
            TipsPack.parse(file.readText(Charsets.UTF_8))
        } catch (_: Exception) {
            null
        }
    }

    fun hasCachedPack(context: Context, subject: String): Boolean =
        packFile(context, subject).exists()

    /** Cached tip counts per subject (home list) — cache only, no I/O
     * beyond the small pack files themselves. */
    fun cachedCounts(context: Context): Map<String, Int> =
        TipsContract.SUBJECTS.mapNotNull { subject ->
            cachedPack(context, subject)?.let { subject to it.totalCount }
        }.toMap()

    private fun storedPackHash(context: Context, subject: String): String? =
        context.getSharedPreferences(PREF_PACK_HASHES, Context.MODE_PRIVATE)
            .getString(subject, null)

    private fun storePackHash(context: Context, subject: String, hash: String) {
        context.getSharedPreferences(PREF_PACK_HASHES, Context.MODE_PRIVATE)
            .edit().putString(subject, hash).apply()
    }

    /** sha256 hex, first 16 chars — the manifest's tips-family hash
     * format (the shared contract). */
    fun sha256Prefix16(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }.substring(0, SHA_PREFIX_LENGTH)
    }

    /** Pure freshness verdict: refresh when there is no cached file,
     * or when a manifest hash exists and differs from the stored
     * one. A null entry (offline / pack unpublished) never forces a
     * refresh of an existing cache. */
    fun packNeedsDownload(hasFile: Boolean, storedHash: String?, entry: ManifestFileEntry?): Boolean {
        val manifestHash = entry?.hash?.trim()?.takeIf { it.isNotEmpty() }
        return !hasFile ||
            (manifestHash != null && !manifestHash.equals(storedHash?.trim(), ignoreCase = true))
    }

    /** What one subject needs from an all-packs sync. */
    enum class TipsPackSyncAction { DOWNLOAD, UPDATE, CURRENT, UNPUBLISHED }

    /** Pure per-subject sync verdict (unit-tested): no manifest
     * entry = nothing published for that subject yet; no file =
     * first download; hash moved = our content update; same hash =
     * already on the device, no network for it. */
    fun packSyncAction(hasFile: Boolean, storedHash: String?, entry: ManifestFileEntry?): TipsPackSyncAction {
        val manifestHash = entry?.hash?.trim()?.takeIf { it.isNotEmpty() }
        return when {
            entry == null -> TipsPackSyncAction.UNPUBLISHED
            !hasFile -> TipsPackSyncAction.DOWNLOAD
            manifestHash != null && !manifestHash.equals(storedHash?.trim(), ignoreCase = true) ->
                TipsPackSyncAction.UPDATE
            else -> TipsPackSyncAction.CURRENT
        }
    }

    /** Pure throttle verdict for the proactive sync (unit-tested):
     * run when forced, when it never ran, when a known published
     * pack is missing from the device, or when the interval passed
     * (that re-check is how our server-side updates reach students). */
    fun shouldSyncAllPacks(
        force: Boolean,
        nowMs: Long,
        lastSyncMs: Long,
        downloadedCount: Int,
        knownPublishedCount: Int
    ): Boolean =
        force || lastSyncMs <= 0L || downloadedCount < knownPublishedCount ||
            nowMs - lastSyncMs >= PACK_SYNC_MIN_INTERVAL_MS

    /** How many subject packs are already on this device. */
    fun downloadedPackCount(context: Context): Int =
        TipsContract.SUBJECTS.count { hasCachedPack(context, it) }

    /** Outcome of one all-packs sync, for tests and diagnostics. */
    data class TipsPackSyncResult(
        val published: Int,
        val downloaded: Int,
        val updated: Int,
        val current: Int,
        val failed: Int
    )

    /**
     * Download/refresh EVERY published pack in one pass (1.2.121):
     * one manifest fetch, then [ensurePack] per published subject —
     * missing packs land, hash-changed packs update silently,
     * current packs cost no network. Returns null when the manifest
     * is unreachable (offline) or the throttle says not yet; every
     * cached pack stands either way, so reading stays offline.
     */
    suspend fun syncAllPacks(context: Context, force: Boolean = false): TipsPackSyncResult? =
        withContext(Dispatchers.IO) {
            val prefs = context.getSharedPreferences(PREF_CONFIG, Context.MODE_PRIVATE)
            val due = shouldSyncAllPacks(
                force = force,
                nowMs = System.currentTimeMillis(),
                lastSyncMs = prefs.getLong(KEY_LAST_PACK_SYNC_MS, 0L),
                downloadedCount = downloadedPackCount(context),
                knownPublishedCount = prefs.getInt(KEY_PUBLISHED_PACK_COUNT, 0)
            )
            if (!due) return@withContext null
            val manifest = try {
                WataniRepository(context.applicationContext).fetchManifest().getOrNull()
            } catch (_: Exception) {
                null
            } ?: return@withContext null
            var published = 0
            var downloaded = 0
            var updated = 0
            var current = 0
            var failed = 0
            for (subject in TipsContract.SUBJECTS) {
                val entry = manifest.files?.get(TipsContract.packPath(subject))
                if (entry != null) {
                    published++
                    val action = packSyncAction(
                        hasFile = hasCachedPack(context, subject),
                        storedHash = storedPackHash(context, subject),
                        entry = entry
                    )
                    if (action == TipsPackSyncAction.CURRENT) {
                        current++
                    } else {
                        ensurePack(context, subject, entry)
                        val landed = hasCachedPack(context, subject) &&
                            entry.hash?.trim()
                                ?.equals(storedPackHash(context, subject)?.trim(), ignoreCase = true) == true
                        when {
                            !landed -> failed++
                            action == TipsPackSyncAction.DOWNLOAD -> downloaded++
                            else -> updated++
                        }
                    }
                }
            }
            // Record the pass only when nothing failed, so a partial
            // (weak-link) sync retries on the next trigger instead of
            // waiting out the throttle with packs still missing.
            if (failed == 0) {
                prefs.edit()
                    .putLong(KEY_LAST_PACK_SYNC_MS, System.currentTimeMillis())
                    .putInt(KEY_PUBLISHED_PACK_COUNT, published)
                    .apply()
            }
            TipsPackSyncResult(published, downloaded, updated, current, failed)
        }

    /**
     * Ensure [subject]'s pack is on the device and current against
     * [entry] (the FRESH manifest entry when the caller has one).
     * Downloads at most once per hash change. Returns the pack to
     * display (cached copy on any failure), or null when no pack
     * exists anywhere yet — a normal empty section.
     */
    suspend fun ensurePack(
        context: Context,
        subject: String,
        entry: ManifestFileEntry?
    ): TipsPack? = withContext(Dispatchers.IO) {
        val file = packFile(context, subject)
        val needs = packNeedsDownload(file.exists(), storedPackHash(context, subject), entry)
        if (needs) {
            try {
                val url = WataniApi.BASE_URL + TipsContract.packPath(subject)
                val request = Request.Builder().url(url).get().build()
                client.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        // D5: stream the pack straight to its temp
                        // file, computing size + sha256[:16] as it
                        // lands — the body is never held in memory.
                        val tmp = File(file.parentFile, file.name + ".tmp")
                        val body = response.body
                        if (body != null) {
                            val digest = MessageDigest.getInstance("SHA-256")
                            var written = 0L
                            body.byteStream().use { input ->
                                java.io.FileOutputStream(tmp).use { out ->
                                    val buffer = ByteArray(DOWNLOAD_BUFFER_BYTES)
                                    while (true) {
                                        val n = input.read(buffer)
                                        if (n < 0) break
                                        out.write(buffer, 0, n)
                                        digest.update(buffer, 0, n)
                                        written += n
                                    }
                                }
                            }
                            val streamedHash = digest.digest()
                                .joinToString("") { "%02x".format(it) }
                                .substring(0, SHA_PREFIX_LENGTH)
                            if (verifyAgainstEntry(written, streamedHash, entry)) {
                                // 1.2.70 D10: the hash is stored ONLY
                                // after a CONFIRMED install — a failed
                                // rename used to record the new hash
                                // while the old file stayed in place,
                                // so the stale pack posed as current
                                // until the manifest changed again.
                                val installedOk = installStreamedTmp(tmp, file, written)
                                if (installedOk) {
                                    val hash = entry?.hash?.trim()?.takeIf { it.isNotEmpty() }
                                        ?: streamedHash
                                    storePackHash(context, subject, hash)
                                } else {
                                    tmp.delete()
                                }
                            } else {
                                tmp.delete()
                            }
                        }
                    }
                }
            } catch (_: Exception) {
                // Offline / host failure: the cached copy (if any) stands.
            }
        }
        cachedPack(context, subject)
    }

    /** Installs a landed pack temp over its target: rename first,
     * with the BookletDownloadManager fallback (copy over, then
     * confirm by size) when the rename refuses. */
    private fun installStreamedTmp(tmp: File, file: File, written: Long): Boolean {
        var installedOk = tmp.renameTo(file)
        if (!installedOk) {
            installedOk = try {
                tmp.copyTo(file, overwrite = true)
                tmp.delete()
                file.exists() && file.length() == written
            } catch (_: Exception) {
                false
            }
        }
        return installedOk
    }

    /** Streaming form (D5): the verdict over a landed temp file's
     * size + streamed sha256[:16], identical rules to before. */
    private fun verifyAgainstEntry(
        written: Long,
        streamedHash: String,
        entry: ManifestFileEntry?
    ): Boolean {
        val expectedSize = entry?.size
        val expectedHash = entry?.hash?.trim()?.takeIf { it.isNotEmpty() }
        return when {
            entry == null -> written > 0L
            expectedSize != null && expectedSize > 0 && written != expectedSize -> false
            expectedHash == null -> true
            else -> streamedHash.equals(expectedHash, ignoreCase = true)
        }
    }

    /** Bank-download hook: after a national-bank subject shard is
     * downloaded in full, bring its tips pack along (best-effort,
     * silent — a tips failure never touches the bank result). */
    fun ensurePackForBankDownload(context: Context, subject: String, entry: ManifestFileEntry?) {
        if (!TipsContract.isTipsSubject(subject)) return
                // FIRE-AND-FORGET (1.2.70 M11, unified wording): this launch is
                // deliberately ownerless — a short, self-contained, fully
                // try/caught side effect whose result nobody awaits and whose
                // loss on process death is acceptable (the durable state lives
                // on disk / is re-driven by the next trigger). Do NOT convert
                // it into a stored Job unless a caller needs its result or its
                // cancellation; if it ever grows a result, it moves to a
                // lifecycle-owned scope instead.
        CoroutineScope(Dispatchers.IO).launch {
            try {
                ensurePack(context, subject, entry)
            } catch (_: Exception) {
            }
        }
    }

    /** Fresh manifest entry for a subject's pack, via the content
     * repository's manifest (its disk-cached manifest serves
     * offline). Null when unavailable. */
    suspend fun freshPackEntry(context: Context, subject: String): ManifestFileEntry? {
        return try {
            WataniRepository(context.applicationContext).fetchManifest().getOrNull()
                ?.files?.get(TipsContract.packPath(subject))
        } catch (_: Exception) {
            null
        }
    }

    // ---------------------------------------------------------------
    // Outbox + sync engine (per account)
    // ---------------------------------------------------------------

    private class SharedPrefsOutboxStore(
        private val context: Context,
        private val uid: String
    ) : TipsOutboxStore {
        private fun prefs() = context.applicationContext
            .getSharedPreferences("${OUTBOX_PREF_BASE}_$uid", Context.MODE_PRIVATE)

        override fun load(): List<OutboxTip> =
            TipsOutboxLogic.deserialize(prefs().getString(KEY_OUTBOX, null))

        override fun save(entries: List<OutboxTip>) {
            prefs().edit().putString(KEY_OUTBOX, TipsOutboxLogic.serialize(entries)).apply()
        }
    }

    @Volatile
    private var engine: TipsSyncEngine? = null

    @Volatile
    private var engineUid: String? = null

    /** The engine for the CURRENT account; switching accounts
     * rebinds the store (another account's outbox is never read). */
    @Synchronized
    fun engine(context: Context): TipsSyncEngine? {
        val user = FirebaseAuth.getInstance().currentUser
        val existing = engine
        return when {
            user == null -> null
            existing != null && engineUid == user.uid -> existing
            else -> TipsSyncEngine(
                SharedPrefsOutboxStore(context.applicationContext, user.uid),
                WorkerTipsGateway()
            ).also { created ->
                engine = created
                engineUid = user.uid
            }
        }
    }

    fun mineFlow(context: Context): StateFlow<List<OutboxTip>>? = engine(context)?.mine

    /** App-start / connectivity-return trigger: flush + refresh,
     * fully silent. Safe to call signed-out (no-op). */
    fun onAppStart(context: Context) {
        val eng = engine(context) ?: return
        // FIRE-AND-FORGET (1.2.70 M11, unified wording): this launch is
        // deliberately ownerless — a short, self-contained, fully
        // try/caught side effect whose result nobody awaits and whose
        // loss on process death is acceptable (the durable state lives
        // on disk / is re-driven by the next trigger). Do NOT convert
        // it into a stored Job unless a caller needs its result or its
        // cancellation; if it ever grows a result, it moves to a
        // lifecycle-owned scope instead.
        CoroutineScope(Dispatchers.IO).launch {
            try {
                eng.syncNow()
            } catch (_: Exception) {
            }
        }
    }

    fun syncInBackground(context: Context) = onAppStart(context)

    // 1.2.70 S5: onAppStart used to fire TWICE per cold start from
    // MainActivity (once directly in onCreate, once again from the
    // network callback's first onAvailable) and again at every
    // connectivity return. The internal outbox gate made that
    // harmless but wasteful at the most contended moment of the
    // process. This scheduled variant is the ONE entry MainActivity
    // uses now: concurrent/duplicate calls collapse into a single
    // run, and runs are spaced by [ON_APP_START_MIN_INTERVAL_MS].
    @Volatile
    private var onAppStartInFlight = false

    @Volatile
    private var lastOnAppStartRunMs = 0L

    fun onAppStartScheduled(context: Context) {
        val now = System.currentTimeMillis()
        val claimed = synchronized(this) {
            if (onAppStartInFlight || now - lastOnAppStartRunMs < ON_APP_START_MIN_INTERVAL_MS) {
                false
            } else {
                onAppStartInFlight = true
                lastOnAppStartRunMs = now
                true
            }
        }
        val eng = if (claimed) engine(context) else null
        // 1.2.121: the pack sync runs for every signed-in student
        // even when the outbox engine is unavailable — the زوادة
        // must be on the device before it is ever opened offline.
        val signedIn = claimed && FirebaseAuth.getInstance().currentUser != null
        if (eng == null && !signedIn) {
            if (claimed) {
                synchronized(this) { onAppStartInFlight = false }
            }
        } else {
            // FIRE-AND-FORGET (1.2.70 M11, unified wording): deliberately
            // ownerless — short, self-contained, fully try/caught; its
            // result is awaited by nobody and the outbox re-drives any
            // loss at the next trigger.
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    if (signedIn) syncAllPacks(context)
                    eng?.syncNow()
                } catch (_: Exception) {
                } finally {
                    synchronized(this@TipsRepository) { onAppStartInFlight = false }
                }
            }
        }
    }

    /** Pure S5 gate decision (unit-testable): may a scheduled run
     * start at [nowMs] given the last run and in-flight state? */
    fun onAppStartGateOpen(nowMs: Long, lastRunMs: Long, inFlight: Boolean): Boolean =
        !inFlight && nowMs - lastRunMs >= ON_APP_START_MIN_INTERVAL_MS

    private const val ON_APP_START_MIN_INTERVAL_MS = 30_000L

    // ---------------------------------------------------------------
    // Writing gate (GET /v1/config → tipsWriting)
    // ---------------------------------------------------------------

    fun cachedWritingMode(context: Context): String? =
        context.getSharedPreferences(PREF_CONFIG, Context.MODE_PRIVATE)
            .getString(KEY_WRITING_MODE, null)

    suspend fun refreshWritingMode(context: Context): String? {
        val mode = try {
            WorkerTipsGateway().fetchTipsWriting()
        } catch (_: Exception) {
            null
        }
        if (mode != null) {
            context.getSharedPreferences(PREF_CONFIG, Context.MODE_PRIVATE)
                .edit().putString(KEY_WRITING_MODE, mode).apply()
        }
        return mode ?: cachedWritingMode(context)
    }

    /** Whether THIS student may write right now (reading is never
     * gated). Uses the cached mode — instant, offline-safe. */
    fun canWrite(context: Context): Boolean =
        tipsWritingAllowed(
            cachedWritingMode(context),
            WorkerActivationApi.isActivated(context)
        )
}
