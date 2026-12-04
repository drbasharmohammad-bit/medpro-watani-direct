package sy.medpro.watani.data

import android.content.Context
import com.squareup.moshi.Moshi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.io.File
import kotlin.text.Charsets

// Catch convention (docs/CATCH_CONVENTION.md §1.1): documented keep — see CLUSTER2 disposition plan. S14/T24:
// cache-read family returns null = «unavailable» (callers render that state); other sites convert to Result.failure
// or fall back to cache — documented family contract.
@Suppress("SwallowedException", "TooGenericExceptionCaught")
class WataniRepository(context: Context) {

    // 1.2.70 M13b: the repository stores the APPLICATION context,
    // never the caller's. Screens build repositories with
    // LocalContext.current (an Activity) inside remember/effects;
    // the old field kept that Activity reachable for the
    // repository's whole lifetime. Verified before this change:
    // every `context` use in this class is files, preferences,
    // assets or network — nothing depends on an Activity context
    // (no startActivity, theme, resources or window access), the
    // same normalization DavidsonStore already applied.
    internal val context: Context = context.applicationContext
    // D12: the shared Moshi from the one factory.
    private val moshi = sy.medpro.watani.security.NetworkFactory.moshi

    // 1.2.70 C2: the First Aid domain lives in its own repository
    // now (see FirstAidRepository); the public getters below are
    // one-line delegates so every existing caller is untouched.
    // Lazy: the delegate holds this repository as its platform
    // host, and lazy initialization keeps construction order safe.
    val firstAid: FirstAidRepository by lazy {
        FirstAidRepository(context, moshi, this)
    }

    // D16-A (wave 5, §4.3 seams (b)+(c)): the envelope/pack read
    // family lives in WataniPackRepository and the media-download
    // family in WataniMediaDownloadRepository; their public
    // getters below are one-line delegates so every existing
    // caller is untouched. Lazy for the same construction-order
    // reason as [firstAid].
    val pack: WataniPackRepository by lazy {
        WataniPackRepository(context, moshi, this)
    }

    val mediaDownloads: WataniMediaDownloadRepository by lazy {
        WataniMediaDownloadRepository(context, moshi, this)
    }

    // D16-B (wave 5, §4.3 seam (d)): the library domain lives in
    // WataniLibraryRepository; its public getters below are
    // one-line delegates so every existing caller is untouched.
    // Lazy for the same construction-order reason as [firstAid].
    val library: WataniLibraryRepository by lazy {
        WataniLibraryRepository(context, moshi, this)
    }

    // D12/C7: clients come from the one NetworkFactory — split by
    // path (CI 46831231686 reconciliation, F2 vs D9b):
    //  - [client] is the GENERAL profile (30 s connect / 60 s read
    //    / 120 s whole-call cap — the F2 discipline of cache audit
    //    1.2.45) and serves every general fetcher in this
    //    repository: library index, HLS playlists/segments,
    //    subtitles, auscultation clips, booklet/media resumable
    //    fetch and library-item downloads. The pre-factory client
    //    carried exactly this 120 s cap; routing ALL of it through
    //    DOWNLOAD in D12 silently dropped the cap (callTimeout 0).
    //  - [sectionDownloadClient] is the DOWNLOAD profile (no
    //    whole-call cap — the read timeout is the stall detector)
    //    and is used ONLY by the section-download path
    //    ([executeSectionFetch]): D9b's «no call cap on the section
    //    path» stays closed, scoped to sections exactly.
    internal val client = sy.medpro.watani.security.NetworkFactory.client(
        sy.medpro.watani.security.NetworkFactory.Profile.GENERAL
    )

    internal val sectionDownloadClient = sy.medpro.watani.security.NetworkFactory.client(
        sy.medpro.watani.security.NetworkFactory.Profile.DOWNLOAD
    )

    private val retrofit = Retrofit.Builder()
        .baseUrl(WataniApi.BASE_URL)
        // D12: Retrofit's API calls are interactive traffic — the
        // INTERACTIVE profile keeps a whole-call cap (45 s, the
        // gateway client's long-standing discipline) as the F2
        // hang protection for caller-waiting requests.
        .client(
            sy.medpro.watani.security.NetworkFactory.client(
                sy.medpro.watani.security.NetworkFactory.Profile.INTERACTIVE
            )
        )
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()

    private val api = retrofit.create(WataniApi::class.java)

    internal val prefs = context.getSharedPreferences("watani_downloaded_sections", Context.MODE_PRIVATE)

    // 1.2.70 M2: the registry is NOT read synchronously in the
    // constructor any more. Repositories are built on the main thread
    // (MainViewModel init, remember{} in screens), and the old
    // constructor ran SharedPreferences.all + a full parse before the
    // first frame. The flow now starts empty and is populated from
    // Dispatchers.IO by [init] below; every later mutation still
    // reloads synchronously on its own (background) call path, as
    // before.
    internal val downloadedSectionsState = MutableStateFlow<List<DownloadedSectionEntity>>(emptyList())
    val downloadedSectionsFlow: Flow<List<DownloadedSectionEntity>> = downloadedSectionsState.asStateFlow()

    private val registryScope = kotlinx.coroutines.CoroutineScope(
        kotlinx.coroutines.SupervisorJob() + Dispatchers.IO
    )

    // The initial registry load (M2 above). Suspend getters whose
    // correctness depends on the registry (the hash-stamped parse
    // caches) join this job first — see getYearsEnvelope.
    internal val registryLoadJob = registryScope.launch {
        downloadedSectionsState.value = loadDownloadedSections()
    }

    // Parsed-envelope cache (1.2.27): getSubjectEnvelope used to
    // re-read, re-decrypt and re-parse the whole shard on EVERY
    // call — entering «دورة كاملة» swept all 27 shards twice
    // (~110MB of JSON) before the quiz could start. Entries are
    // stamped with the registry hash of the bytes they were parsed
    // from, so a re-download (new hash) invalidates automatically;
    // saveDownloadedSection also evicts explicitly.
    internal val subjectEnvelopeCache = EnvelopeCache<SubjectEnvelope>()

    // Parsed years-envelope cache (cache audit fix F5, 1.2.45):
    // getYearsEnvelope used to re-read, re-decrypt and re-parse the
    // whole years file on EVERY call — every university subject
    // open and every year-quiz open paid the full parse of a file
    // up to megabytes. Same registry-hash stamping as the subject
    // cache: a re-download swaps the registry hash and the stale
    // parse can never be served.
    internal val yearsEnvelopeCache = EnvelopeCache<YearsEnvelope>()

    // Parsed-concepts cache (1.2.31): getConcepts used to re-read,
    // re-decrypt and re-parse the whole pack on EVERY call, and the
    // concept-unit screen calls it on every entry — returning from
    // a bank question re-parsed ~5MB before the page could render.
    // Same registry-hash guard as the envelope cache.
    // Audit fix (21 Nov 2026, item Z / N+1 sweep N1-01): the cache
    // used to be an INSTANCE field — but the concepts screens build
    // a brand-new WataniRepository on every composition effect, so
    // the cache was empty on every Library entry and the whole
    // 11.9MB pack was re-read, re-decrypted and re-parsed before
    // the «ادرس مع ميد برو» card could render, while the videos
    // card (held in LibraryViewModel state) appeared instantly.
    // The cache now lives in the companion object (process-wide,
    // EnvelopeCache is fully synchronized), so the pack is parsed
    // ONCE per process and served from memory everywhere after.
    internal val conceptsEnvelopeCache get() = sharedConceptsEnvelopeCache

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
        prefs.edit().putString(entity.sectionPath, value).apply()
        downloadedSectionsState.value = loadDownloadedSections()
        // Fresh bytes on disk: any envelope parsed from the previous
        // download of this section is stale (1.2.27 cache).
        subjectEnvelopeCache.evict(entity.sectionPath)
        yearsEnvelopeCache.evict(entity.sectionPath)
        pack.dawraRecordsCache.evict(entity.sectionPath)
        conceptsEnvelopeCache.evict(entity.sectionPath)
        // The registry fingerprint guard would catch this anyway;
        // dropping eagerly keeps a stale id->path map from ever
        // being served between the save and the next lookup.
        pack.questionIdIndex = null
        pack.questionIdIndexFingerprint = null
    }

    /** Reloads the downloaded-sections flow from prefs (after an
     * external wipe, e.g. sign-out or deactivation from another screen). */
    fun refreshDownloadedSections() {
        downloadedSectionsState.value = loadDownloadedSections()
        // An external wipe may have removed section files behind
        // the registry's back — never serve a parsed envelope for
        // content whose on-disk state was just reset (1.2.27).
        subjectEnvelopeCache.clear()
        conceptsEnvelopeCache.clear()
        pack.questionIdIndex = null
        pack.questionIdIndexFingerprint = null
    }

    /**
     * Gateway 401/403 handler (M3/M4): clears the activation, wipes
     * restricted downloads and returns the typed revocation failure.
     * Callers must surface [ActivationRevokedException] unwrapped (the
     * MainActivity prompt event fires from [WorkerActivationApi] itself).
     */
    internal fun gatewayAuthFailure(context: Context): ActivationRevokedException {
        WorkerActivationApi.notifyActivationLost(context)
        refreshDownloadedSections()
        return ActivationRevokedException("انتهى التفعيل على هذا الجهاز — أعد إدخال كود التفعيل.")
    }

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
    private fun manifestCacheFile(): File = File(context.filesDir, MANIFEST_CACHE_FILENAME)

    companion object {
        // Wave5-C4: named constants (values byte-identical; the 28L site
        // uses the Int const — Long + Int promotes identically).
        internal const val HTTP_PARTIAL_CONTENT = 206
        internal const val HTTP_UNAUTHORIZED = 401
        internal const val HTTP_FORBIDDEN = 403
        internal const val HTTP_NOT_FOUND = 404
        internal const val HTTP_RANGE_NOT_SATISFIABLE = 416
        internal const val BUFFER_SIZE_BYTES = 8192
        internal const val BUFFER_SIZE_16K_BYTES = 16384
        internal const val COPY_BUFFER_BYTES = 16 * 1024
        internal const val ENCRYPTED_OVERHEAD_BYTES = 28
        internal const val RETRY_BACKOFF_BASE_MS = 700L
        private const val MIN_PARTS_FOR_BUNDLE = 4
        private const val SESSION_INDEX_MIN_FIELDS = 4
        internal const val PDF_HEADER_LENGTH = 5
        internal const val FILE_EXTENSION_MAX_LENGTH = 5
        internal const val PROGRESS_TAIL_START = 0.95f
        internal const val PROGRESS_TAIL_SPAN = 0.04f

        /** Disk file of the manifest cache (see manifestCacheFile()).
         * Deleted by [RestrictedInventory.wipeRestrictedDownloads] on a
         * proven revocation: a stale copy would keep listing restricted
         * sections after the activation ended. */
        const val MANIFEST_CACHE_FILENAME = "manifest_cache.json"

        /** Miniature manifest seed file (1.2.70 M2 — see
         * [saveManifestSeed]); deleted together with the full cache
         * on revocation. */
        const val MANIFEST_SEED_FILENAME = "manifest_seed.txt"

        /** Pure parse of the seed line format: line 1 = version,
         * every following non-blank line = one section path mapped
         * to a name-only entry. Null for an empty/corrupt seed. */
        fun parseManifestSeed(text: String): ManifestResponse? {
            val lines = text.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
            if (lines.isEmpty()) return null
            val files = lines.drop(1).associateWith {
                ManifestFileEntry(hash = null, size = null, count = null, version = null)
            }
            return ManifestResponse(version = lines.first(), files = files)
        }

        /** Overall deadline of one HTTP call on the repository's
         * general client: 120 s (cache audit fix F2, 1.2.45 — now
         * carried by NetworkFactory's GENERAL profile; the section
         * path alone is uncapped, D9b). */

        /** Each half of a pair download's progress range (F4). */
        internal const val PAIR_PROGRESS_HALF = 0.5f

        /** Share of the concepts-pack download progress owned by
         * the concepts.json transfer itself; the image bundle owns
         * the rest (1.2.70 IMG — see downloadConceptsPack). */
        internal const val CONCEPTS_SECTION_PROGRESS_SHARE = 0.9f

        /** Process-wide parsed-concepts cache (see the field note in
         * the class body — audit item Z, 21 Nov 2026). */
        private val sharedConceptsEnvelopeCache =
            EnvelopeCache<ConceptsEnvelope>(EnvelopeCache.CONCEPTS_MAX_WEIGHT)

        /** Prefs file of the persisted session-count index
         * (1.2.48, performance item 3 — see [sessionCountsIndexEntry]). */
        const val SESSION_COUNTS_PREFS = "watani_session_counts_index"

        /** Process-wide parsed-pack cache (1.2.48, performance list
         * item 1 — search indexes instead of full scans): the small
         * section packs (cases, ddx, osce, ecg, library…) used to be
         * re-read, re-decrypted and re-parsed on EVERY getter call,
         * and screens build a fresh repository per effect and call a
         * pack getter up to three times per entry. Same idiom as the
         * First Aid cache: entries are stamped with the section
         * file's own (mtime, length), so a re-download rewrites the
         * file and the stale parse drops itself. */
        internal val sharedPackEnvelopeCache = EnvelopeCache<Any>()

        // The First Aid load-path pieces this comment block used to
        // introduce moved with their domain to FirstAidRepository
        // (1.2.70 C2); the block itself travels with them.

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

        // ── Concepts pack summary (audit item Z, 21 Nov 2026) ──
        // The doctor's mechanism for «ادرس مع ميد برو»: the pack is a
        // PERMANENT on-device cache — downloaded once through the
        // app's protected channel, stored ENCRYPTED in sections_cache
        // (SectionCacheCrypto, like every section; deliberately NOT
        // bundled in the APK — the doctor's 15 Nov 2026 rule), shown
        // instantly at every open, fully offline with no expiry, and
        // silently refreshed in the background when the network is
        // available. What was missing for "instantly" was a
        // renderable summary: the entry card needs only two numbers
        // (topics, subjects), and those are now persisted at
        // download/parse time so the card renders on the FIRST frame
        // from this tiny record while the full pack parse proceeds
        // in the background.
        private const val CONCEPTS_SUMMARY_PREFS = "watani_concepts_summary"
        private const val KEY_SUMMARY_HASH = "hash"
        private const val KEY_SUMMARY_UNITS = "unit_count"
        private const val KEY_SUMMARY_SUBJECTS = "subject_count"

        /** The persisted summary of the INSTALLED concepts pack, or
         * null when no pack is installed (or the summary was never
         * written). Synchronous and cheap: two SharedPreferences
         * reads, cross-checked against the downloaded-sections
         * registry so a wiped pack never leaves a phantom card. */
        fun conceptsInstalledSummary(context: Context): ConceptsPackSummary? {
            return try {
                val registry = context.getSharedPreferences(
                    "watani_downloaded_sections", Context.MODE_PRIVATE
                )
                val prefs = context.getSharedPreferences(
                    CONCEPTS_SUMMARY_PREFS, Context.MODE_PRIVATE
                )
                val units = prefs.getInt(KEY_SUMMARY_UNITS, 0)
                val subjects = prefs.getInt(KEY_SUMMARY_SUBJECTS, 0)
                val hash = prefs.getString(KEY_SUMMARY_HASH, null)
                if (registry.contains("concepts.json") && hash != null && units > 0) {
                    ConceptsPackSummary(hash = hash, unitCount = units, subjectCount = subjects)
                } else {
                    null
                }
            } catch (_: Exception) {
                null
            }
        }

        /** Persists the summary for the pack parsed under [hash]. */
        fun persistConceptsSummary(context: Context, hash: String, unitCount: Int, subjectCount: Int) {
            try {
                context.getSharedPreferences(CONCEPTS_SUMMARY_PREFS, Context.MODE_PRIVATE)
                    .edit()
                    .putString(KEY_SUMMARY_HASH, hash)
                    .putInt(KEY_SUMMARY_UNITS, unitCount)
                    .putInt(KEY_SUMMARY_SUBJECTS, subjectCount)
                    .apply()
            } catch (_: Exception) {
            }
        }

        /** The question-bank families swept by
         * [refreshInstalledBankSections] (build 1.2.21; dawrat_sessions/
         * added 1.2.32 so an installed standalone dawra file receives
         * content corrections silently like every other bank file).
         * Single-file packs (concepts.json and friends) are NOT bank
         * sections and keep their own refresh paths. */
        private val BANK_SECTION_PREFIXES =
            listOf("questions/", "questions_en/", "dawrat_jami3at/", "uworld/", "dawrat_sessions/")

        /**
         * Total questions across the downloaded question-bank sections
         * (build 1.2.23, smart daily goal + widget). Reads the same
         * `watani_downloaded_sections` registry [loadDownloadedSections]
         * parses (value format `version|hash|count|downloadedAt`) —
         * usable from processes/components that hold no repository
         * instance (widget, reminder receiver). Zero when no bank
         * section is downloaded.
         */
        fun downloadedBankQuestionTotal(context: Context): Int {
            // The total counts each bank question ONCE: the standalone
            // dawra files (dawrat_sessions/, 1.2.32) re-carry questions
            // the shards already count, so they stay OUT of this sum
            // even though the refresh sweep covers them.
            val totalPrefixes =
                listOf("questions/", "questions_en/", "dawrat_jami3at/", "uworld/")
            return try {
                val registry = context.applicationContext
                    .getSharedPreferences("watani_downloaded_sections", Context.MODE_PRIVATE)
                val total = registry.all.entries.sumOf { (path, value) ->
                    val text = value as? String
                    when {
                        text == null -> 0
                        totalPrefixes.none { path.startsWith(it) } -> 0
                        else -> {
                            val parts = text.split("|")
                            if (parts.size >= SESSION_INDEX_MIN_FIELDS) parts[2].toIntOrNull() ?: 0 else 0
                        }
                    }
                }
                total
                total
            } catch (_: Exception) {
                0
            }
        }
    }

    /** 1.2.70 M2: the miniature manifest seed — version + section
     * PATHS ONLY (no hashes/counts/content), one per line, in a tiny
     * raw file. Reading it synchronously costs microseconds, so the
     * home lists can render section NAMES at the first frame while
     * the full encrypted manifest decrypts/parses on IO. Written
     * alongside every full-cache save; wiped with it on revocation
     * (RestrictedInventory deletes both files). */
    private fun manifestSeedFile(): File = File(context.filesDir, MANIFEST_SEED_FILENAME)

    private fun saveManifestSeed(manifest: ManifestResponse) {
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
                parseManifestSeed(file.readText(Charsets.UTF_8))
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
            val response = api.getManifest()
            if (response.isSuccessful && response.body() != null) {
                val manifest = response.body()!!
                saveManifestCache(manifest)
                Result.success(manifest)
            } else {
                loadManifestCache()?.let { return@withContext Result.success(it) }
                Result.failure(Exception("تعذر جلب الفهرس — تحقق من الاتصال وحاول مجددًا."))
            }
        } catch (e: Exception) {
            loadManifestCache()?.let { return@withContext Result.success(it) }
            Result.failure(Exception("تعذر الاتصال بخادم الفهرس — تحقق من الشبكة وحاول مجددًا.", e))
        }
    }

    internal fun getSectionFile(path: String): File {
        val dir = File(context.filesDir, "sections_cache")
        if (!dir.exists()) dir.mkdirs()
        val sanitized = path.replace('/', '_').replace('\\', '_')
        return File(dir, "$sanitized.json")
    }

    /** 1.2.70 M8: on-disk size of a downloaded section file (0 when
     * absent) — the downloads surfaces show it so a student can see
     * what each section costs on the device. A stat call only. */
    fun sectionFileSizeBytes(path: String): Long {
        val file = getSectionFile(path)
        return if (file.exists()) file.length() else 0L
    }

    /**
     * Silent best-effort refresh of an already-downloaded section
     * (build 1.2.6): the self-loading pack screens call this AFTER a
     * local copy loaded successfully, so a republished pack reaches
     * the device without the user revisiting the sections manager.
     *
     * Contract: returns true only when a newer file was downloaded
     * and installed (the caller then re-reads the pack from disk).
     * ANY failure — offline, manifest fetch failure, stale cached
     * manifest, download/verification failure — returns false and
     * leaves the local copy untouched; this function never throws,
     * so callers can invoke it inside their existing load flow with
     * no error surfacing and no UI flicker.
     */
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

    suspend fun refreshSectionIfStale(path: String): Boolean {
        var result = false
        try {
            val manifest = fetchManifestForRefresh()
            val entry = manifest?.files?.get(path)
            val entity = downloadedSectionsState.value
                .firstOrNull { it.sectionPath == path }
            if (manifest != null && entry != null && sectionNeedsRefresh(entity, entry)) {
                result = downloadSection(path, entry).isSuccess
            }
        } catch (e: Exception) {
            result = false
        }
        return result
    }

    /**
     * Bank auto-update (build 1.2.21): the self-loading packs refresh
     * themselves on open via [refreshSectionIfStale], but the question
     * banks never called it from any screen — an installed bank only
     * updated when the student noticed the «تحميل» button return in
     * the section list and pressed it. This applies the SAME stale
     * check ([sectionNeedsRefresh] against a freshly fetched manifest)
     * to every ALREADY-INSTALLED section of the bank families
     * (questions/, questions_en/, dawrat_jami3at/, uworld/,
     * dawrat_sessions/) and
     * re-downloads the stale ones through the standard [downloadSection]
     * path — atomic as always: size + family hash + real count are
     * verified before install, and any failure keeps the working copy.
     *
     * Contract mirrors [refreshSectionIfStale]: best-effort and silent.
     * Sections that were never installed are NEVER downloaded here
     * (no entity -> skipped), the concepts pack is deliberately not
     * part of this sweep (it has its own explicit Library download
     * card), paths in [excludePaths] (a manual download in flight on
     * the same file) are skipped, and any failure leaves the local
     * copies untouched. Returns true when at least one section was
     * actually updated.
     */
    suspend fun refreshInstalledBankSections(excludePaths: Set<String> = emptySet()): Boolean {
        var result = false
        try {
            val manifest = fetchManifest().getOrNull()
            val files = manifest?.files
            if (files != null) {
                // registry as each section lands.
                val installed = downloadedSectionsState.value.filter { entity ->
                    entity.sectionPath !in excludePaths &&
                        BANK_SECTION_PREFIXES.any { entity.sectionPath.startsWith(it) }
                }
                val toRefresh = installed.mapNotNull { entity ->
                    val entry = files[entity.sectionPath] ?: return@mapNotNull null
                    if (sectionNeedsRefresh(entity, entry)) entity to entry else null
                }
                // Bounded parallelism (1.2.48, performance item 9): the
                // per-section downloads are independent; the registry
                // save reloads the full prefs state after each section
                // lands, so concurrent saves stay consistent.
                val results = ParallelFetch.mapBounded(
                    toRefresh, ParallelFetch.DOWNLOAD_CONCURRENCY
                ) { (entity, entry) ->
                    downloadSection(entity.sectionPath, entry).isSuccess
                }
                results.any { it }
                result = results.any { it }
            }
        } catch (e: Exception) {
            result = false
        }
        return result
    }

    // ------------------------------------------------------------------
    // Phase-2 hardening (Nov 2026): encrypted sections_cache.
    // THE central read/write point for section files — every getter
    // below reads through [readSectionText] and every save goes
    // through [writeSectionText]/[writeSectionFile], which store
    // AES-GCM ciphertext (see SectionCacheCrypto). Legacy plaintext
    // files are migrated to encrypted form on first read there.
    // (The ByteArray save variant was removed in 1.2.70: D5 made
    // every section save stream from a verified file instead.)
    // ------------------------------------------------------------------

    internal fun readSectionText(path: String): String? =
        SectionCacheCrypto.readText(context, getSectionFile(path))

    internal fun writeSectionText(path: String, text: String): Boolean =
        SectionCacheCrypto.writeText(getSectionFile(path), text)

    /** D5: streaming install — encrypts a verified plaintext FILE
     * into the section store without loading it into memory. */
    internal fun writeSectionFile(path: String, plainFile: File): Boolean =
        SectionCacheCrypto.writeFile(getSectionFile(path), plainFile)

    suspend fun downloadSection(
        path: String,
        entry: ManifestFileEntry,
        onProgress: (Float) -> Unit = {}
    ): Result<Int> = withContext(Dispatchers.IO) {
        // 1.2.70 M8: refuse BEFORE the first byte when the device
        // cannot hold the section plus the reserve — the old path
        // died mid-download with a generic error on a full phone.
        if (!DiskSpace.hasRoomFor(context.filesDir, entry.size ?: 0L)) {
            return@withContext Result.failure(Exception(DiskSpace.INSUFFICIENT_MESSAGE))
        }
        val staged = stageSectionDownload(path, entry, onProgress)
            .getOrElse { return@withContext Result.failure(it) }
        installStagedSectionDownload(staged)
    }

    /**
     * Pair-atomic download of a university subject and its «حسب
     * السنوات» twin (cache audit fix F4, 1.2.45). Before this, the
     * pair was downloaded as two sequential single downloads from
     * the view model: a twin failure left the NEW subject file
     * installed beside the OLD years file (version skew inside the
     * pair), and a first download that died between the two left a
     * subject file installed that no surface may present (the
     * pair-up-to-date verdict hides it — no data loss, but the
     * atomicity of بند 4 was incomplete).
     *
     * Both files are now STAGED first — fetched to their temp
     * files and fully verified (size + family hash + real count
     * via [SectionVerification]) — and only when BOTH verifications
     * pass is either file written and registered. Any failure
     * before the writes deletes both temps and leaves the working
     * pair exactly as it was. Progress is reported across the pair
     * (subject half, then twin half).
     */
    suspend fun downloadSectionPair(
        path: String,
        entry: ManifestFileEntry,
        twinPath: String,
        twinEntry: ManifestFileEntry,
        onProgress: (Float) -> Unit = {}
    ): Result<Int> = withContext(Dispatchers.IO) {
        val staged = downloadSectionPairException(path, entry, twinPath, twinEntry, onProgress)
            .getOrElse { return@withContext Result.failure(it) }
        val (failure, backup) = downloadSectionPairFile(staged.first, staged.second, path)
        if (failure != null) return@withContext failure
        downloadSectionPairContent(staged.second, path, backup!!)
    }

    /** One fully downloaded + verified section file, staged in its
     * temp file and ready to install (see [stageSectionDownload]).
     * [computedHash] and [actualCount] are derived from the staged
     * plaintext during verification — the registry never stores a
     * verbatim copy of the manifest's declared values (F-01). */
    internal class StagedSectionDownload(
        val path: String,
        val entry: ManifestFileEntry,
        val tempFile: File,
        val computedHash: String,
        val actualCount: Int
    )

    /**
     * The fetch + verify half of a section download: device gate,
     * gateway/Pages fetch into the temp file (Range-resumed), then
     * F-01/F-02 verification of the staged plaintext (manifest size
     * + family hash, then the real parsed count via
     * [SectionVerification]). NOTHING is written to the section
     * cache and nothing is registered here — that is
     * [installStagedSectionDownload], so [downloadSectionPair] can
     * stage two files and install them only when both verify.
     *
     * Temp-file discipline matches the historical single download:
     * a verification failure deletes the temp (its bytes are proven
     * wrong); a network/auth failure KEEPS it, so a later attempt
     * resumes via Range instead of restarting.
     */
    internal suspend fun stageSectionDownload(
        path: String,
        entry: ManifestFileEntry,
        onProgress: (Float) -> Unit = {}
    ): Result<StagedSectionDownload> = withContext(Dispatchers.IO) {
        try {
            val file = getSectionFile(path)
            val tempFile = File(file.parentFile, "${file.name}.tmp")

            // 1.2.67 weak-connection fix: the fetch runs under
            // SectionDownloadRetry — a mid-body drop on a flaky
            // connection no longer kills the attempt; it backs off
            // (2s/5s/12s, 3 retries) and resumes by Range from the
            // temp bytes already on disk. Terminal decisions (gate,
            // activation) surface immediately, unchanged.
            SectionDownloadRetry.run {
                fetchSectionToTemp(path, entry, tempFile, onProgress)
            }.getOrElse { return@withContext Result.failure(it) }

            // Phase-2 hardening (Nov 2026) — verification order is
            // UNCHANGED, only the final persisted form changed:
            // F-01/F-02 verification still runs on the PLAINTEXT bytes
            // (the downloaded temp file), BEFORE anything is saved;
            // the section is then stored ENCRYPTED (SectionCacheCrypto)
            // and the plaintext temp is deleted, so no plaintext
            // question JSON ever persists in sections_cache. The old
            // working copy is replaced only by the checked encrypted
            // write (F-07 spirit): a failed verification or a failed
            // encryption leaves the previously installed copy untouched.
            // D5: verification streams the staged file — size from
            // its length, family hash computed in 64 KB chunks
            // (incremental Blake2b / SHA-256); the file is never
            // read whole into a ByteArray. The count parse below is
            // the one remaining text read (a single String).
            val mismatch = SectionVerification.manifestMismatch(
                path, tempFile, entry.size, entry.hash
            )
            if (mismatch != null) {
                tempFile.delete()
                return@withContext Result.failure(Exception(mismatch))
            }
            val computedHash = SectionVerification.manifestHashHex(path, tempFile)

            // F-02/F-03/F-04: content verification (pure core in
            // SectionVerification): real parse + honest declared-count
            // comparison, no coerced counts anywhere.
            val jsonString = tempFile.readText(Charsets.UTF_8)
            val actualCount = try {
                SectionVerification.verifySectionCount(path, jsonString, moshi)
            } catch (e: IllegalStateException) {
                tempFile.delete()
                return@withContext Result.failure(Exception(e.message))
            }

            Result.success(
                StagedSectionDownload(
                    path = path,
                    entry = entry,
                    tempFile = tempFile,
                    computedHash = computedHash,
                    actualCount = actualCount
                )
            )
        } catch (e: ActivationRevokedException) {
            // Typed revocation passes through unwrapped (M3): callers
            // distinguish it from ordinary download failures.
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(Exception("تعذر التحميل — تحقق من اتصال الإنترنت وحاول مجددًا.", e))
        }
    }

    /**
     * The fetch half of staging: device gate, gateway/Pages request
     * (Range-resumed against the temp file), auth/status checks and
     * the body copy into [tempFile]. Failures are the historical
     * download failures, unchanged; exceptions propagate to the
     * caller's catch (which wraps them, M3).
     */
    private fun fetchSectionToTemp(
        path: String,
        entry: ManifestFileEntry,
        tempFile: File,
        onProgress: (Float) -> Unit
    ): Result<Unit> {
        // M8: device-integrity gate at the restricted-download entry.
        // Blocked devices never reach the gateway (and never get a
        // partial file to keep). 1.2.47: the gate guards content that
        // requires activation — the free-bank subjects are free
        // content and download without it, like any free section.
        val gateFailure = if (WorkerActivationApi.requiresActivation(path)) {
            val gate = sy.medpro.watani.ui.security.RestrictedContentGate.check(context)
            // 1.2.67: a gate refusal is a decision, not network
            // weather — marked terminal so SectionDownloadRetry
            // never retries it (message text unchanged).
            if (gate.allowed) null else TerminalSectionFetchException(
                gate.userMessage ?: "المحتوى المحمي غير متاح على هذا الجهاز."
            )
        } else {
            null
        }
        // THE fetch-layer switch point (Team 1): restricted paths
        // (questions/, dawrat/, dawrat_jami3at/, uworld/,
        // explanations/, books/, library.json) are fetched via the
        // Worker gateway with the activation token; free paths keep
        // fetching directly from Pages, unchanged. Null = restricted
        // but no usable token -> activation prompt, never a direct fetch.
        val baseRequest = if (gateFailure == null) {
            WorkerActivationApi.contentRequest(context, path)
        } else {
            null
        }
        return when {
            gateFailure != null -> Result.failure(gateFailure)
            baseRequest == null -> Result.failure(
                // 1.2.67: terminal for the retry policy (no token
                // can appear by retrying) — message unchanged.
                TerminalSectionFetchException("هذا القسم يحتاج كود تفعيل — فعّل حسابك من نافذة التفعيل أولاً.")
            )
            else -> executeSectionFetch(path, entry, tempFile, baseRequest, onProgress)
        }
    }

    /** Executes the built section request into [tempFile]:
     * Range resume, the 416 stale-range restart (detector fix b5:
     * a temp longer than a shrunk origin file restarts from zero
     * instead of looping on the same bad Range — the gateway now
     * passes 416 through instead of masking it as 502), then the
     * auth/status checks and the body copy. F-13: the response is
     * closed on EVERY exit path (use{}), including the early
     * 401/403 and HTTP-failure branches — an interrupted download
     * on a weak network must not leak connections or leave the
     * resume temp file unflushed. */
    private fun executeSectionFetch(
        path: String,
        entry: ManifestFileEntry,
        tempFile: File,
        baseRequest: okhttp3.Request,
        onProgress: (Float) -> Unit
    ): Result<Unit> {
        val (resp, existingBytes) = executeSectionFetchHeader(path, tempFile, baseRequest)
        val state = CopySectionBodyToTempState(resp, path, tempFile, existingBytes, entry)
        return executeSectionFetchException(resp, path, state, onProgress)
    }

    /** Streams a section response body into [tempFile], resuming
     * from [existingBytes] when the server answered 206 (A1: a 200
     * answer discards the partial temp and restarts from zero). */
    internal fun copySectionBodyToTemp(
        state: CopySectionBodyToTempState,
        onProgress: (Float) -> Unit
    ): Result<Unit> {
        val (failure, ready) = copySectionBodyToTempException(state)
        return failure ?: copySectionBodyToTempFileOutputStream(state, ready!!, onProgress)
    }

    /**
     * The install half of a section download: the staged, verified
     * plaintext is stored ENCRYPTED through the central write point,
     * the temp is deleted, and the section is registered with the
     * hash/count computed during verification. A failed write
     * deletes the temp and leaves the previously installed copy
     * untouched.
     */
    internal fun installStagedSectionDownload(staged: StagedSectionDownload): Result<Int> {
        // D5: the GCM encryption streams from the staged temp file
        // directly (ContentEncryption.encryptFile) — no in-memory
        // copy of the section exists at install time.
        if (!writeSectionFile(staged.path, staged.tempFile)) {
            staged.tempFile.delete()
            return Result.failure(Exception("تعذر حفظ ملف القسم على الجهاز — أعد المحاولة."))
        }
        staged.tempFile.delete()

        // F-01: the registry stores the hash COMPUTED from the
        // verified plaintext (never a verbatim copy of entry.hash),
        // so isSectionUpToDate compares two independently derived
        // values and a swapped/corrupt file cannot look current.
        val entity = DownloadedSectionEntity(
            sectionPath = staged.path,
            version = staged.entry.version ?: "1.0",
            hash = staged.computedHash,
            count = staged.actualCount,
            downloadedAt = System.currentTimeMillis()
        )
        saveDownloadedSection(entity)
        // Gentle lease: a successful restricted download is a
        // successful server verification.
        if (WorkerActivationApi.requiresActivation(staged.path)) {
            WorkerActivationApi.noteServerVerified(context)
        }
        // «زوادة الطالب» (1.2.51): a full national-bank subject
        // download brings the subject's tips pack with it — the
        // pack entry comes from the same manifest snapshot family
        // (fetchManifestForRefresh), and the hook is fire-and-forget:
        // a tips failure can never fail or delay the bank download.
        if (staged.path.startsWith("questions/")) {
            val tipsSubject = staged.path.removePrefix("questions/")
                .removeSuffix(".json")
            if (TipsContract.isTipsSubject(tipsSubject)) {
                                // FIRE-AND-FORGET (1.2.70 M11, unified wording): this launch is
                        // deliberately ownerless — a short, self-contained, fully
                        // try/caught side effect whose result nobody awaits and whose
                        // loss on process death is acceptable (the durable state lives
                        // on disk / is re-driven by the next trigger). Do NOT convert
                        // it into a stored Job unless a caller needs its result or its
                        // cancellation; if it ever grows a result, it moves to a
                        // lifecycle-owned scope instead.
                kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val tipsEntry = fetchManifestForRefresh()?.files
                            ?.get(TipsContract.packPath(tipsSubject))
                        TipsRepository.ensurePack(context, tipsSubject, tipsEntry)
                    } catch (_: Exception) {
                    }
                }
            }
        }
        return Result.success(staged.actualCount)
    }

    suspend fun getSubjectEnvelope(path: String): SubjectEnvelope? = pack.getSubjectEnvelope(path)

    fun sessionCountsIndexEntry(path: String): SessionCountsIndexEntry? = pack.sessionCountsIndexEntry(path)

    suspend fun getDawraSessionRecords(path: String): List<DawraSessionQuestionDto>? = pack.getDawraSessionRecords(path)

    suspend fun getYearsEnvelope(path: String): YearsEnvelope? = pack.getYearsEnvelope(path)

    suspend fun getCasesEnvelope(): CasesEnvelope? = pack.getCasesEnvelope()

    suspend fun getCasesDeEnvelope(): CasesEnvelope? = pack.getCasesDeEnvelope()

    suspend fun getGuideEnvelope(): GuideEnvelope? = pack.getGuideEnvelope()

    suspend fun getOsceEnvelope(): OsceEnvelope? = pack.getOsceEnvelope()

    suspend fun getAuscultationEnvelope(): AuscultationEnvelope? = pack.getAuscultationEnvelope()

    suspend fun getEcgEnvelope(): EcgEnvelope? = pack.getEcgEnvelope()

    // ---------------- First Aid - Med Pro (firstaid/, 1.2.36) ----------------
    // 1.2.70 C2: implemented by FirstAidRepository (extracted
    // domain); these delegates keep the public surface identical.

    suspend fun getFirstAidIndex(step: Int): FirstAidIndexDto? =
        firstAid.getFirstAidIndex(step)

    suspend fun getFirstAidUnit(step: Int, id: String): FirstAidUnitPackageDto? =
        firstAid.getFirstAidUnit(step, id)

    fun isFirstAidUnitCached(step: Int, id: String): Boolean =
        firstAid.isFirstAidUnitCached(step, id)

    fun prefetchFirstAidUnits(step: Int, ids: List<String>) {
        firstAid.prefetchFirstAidUnits(step, ids)
    }

    suspend fun getFirstAidIntegration(): FirstAidIntegrationDto? =
        firstAid.getFirstAidIntegration()

    suspend fun getFirstAidBanks(): FirstAidBanksDto? =
        firstAid.getFirstAidBanks()

    suspend fun getUworldEnrichment(subjectName: String): UworldEnrichFileDto? =
        pack.getUworldEnrichment(subjectName)

    suspend fun getUworldEnglish(subjectName: String): UworldEnglishFileDto? =
        pack.getUworldEnglish(subjectName)

    suspend fun getStep1BankIndex(): Step1BankIndexDto? =
        pack.getStep1BankIndex()

    suspend fun getStep1BankSubject(code: String): Step1BankSubjectDto? =
        pack.getStep1BankSubject(code)

    suspend fun getStep1BankLinks(): Step1BankLinksDto? =
        pack.getStep1BankLinks()

    suspend fun getStep2BankLinks(): Step2BankLinksDto? =
        pack.getStep2BankLinks()

    fun getFirstAidBookletFile(relativePath: String): File =
        mediaDownloads.getFirstAidBookletFile(relativePath)

    suspend fun downloadFirstAidBooklet(
        relativePath: String,
        expectedSize: Long = 0L,
        onProgress: (Float) -> Unit = {}
    ): Result<File> = mediaDownloads.downloadFirstAidBooklet(relativePath, expectedSize, onProgress)

    fun getFirstAidMediaFile(unitId: String, mediaFile: String): File =
        mediaDownloads.getFirstAidMediaFile(unitId, mediaFile)

    suspend fun downloadFirstAidMedia(
        unitId: String,
        mediaFile: String,
        expectedSize: Long = 0L
    ): Result<File> = mediaDownloads.downloadFirstAidMedia(unitId, mediaFile, expectedSize)

    // ---------------------------------------------------------------
    // D4 (1.2.70): unified resumable fetch for the booklet / media
    // paths — bounded retries under SectionDownloadRetryPolicy, Range
    // resume from the kept temp, append decisions by RangeResumePolicy.
    // The partial is KEPT on every network failure and deleted ONLY
    // by the caller's verification step (size / header / parse).
    // ---------------------------------------------------------------

    internal suspend fun fetchToTempResumable(
        requestFor: () -> okhttp3.Request?,
        tempFile: File,
        expectedSize: Long = 0L,
        onProgress: (Float) -> Unit = {}
    ): Result<File> {
        var lastError: Exception? = null
        var attempt = 0
        var result: Result<File>? = null
        while (result == null) {
            try {
                result = fetchToTempAttemptOutcome(requestFor(), tempFile) { base ->
                    mediaDownloads.attemptFetch(base, tempFile, expectedSize, onProgress)
                }
            } catch (e: java.io.IOException) {
                // Network failure: the partial is KEPT for resume.
                lastError = e
            } catch (e: Exception) {
                // Non-transport failure: not retried blindly, and the
                // partial is still kept (only verification deletes).
                result = Result.failure(e)
            }
            if (result == null) {
                attempt++
                if (attempt > SectionDownloadRetryPolicy.MAX_RETRIES) {
                    result = Result.failure(lastError ?: Exception("تعذر إكمال التحميل"))
                } else {
                    delay(SectionDownloadRetryPolicy.backoffMs(attempt))
                }
            }
        }
        return result!!
    }

    /** Installs a completed temp over its target (rename, copy
     * fallback — the BookletDownloadManager discipline). */
    internal fun installTempFile(tempFile: File, targetFile: File): Boolean =
        tempFile.exists() && run {
            if (targetFile.exists()) targetFile.delete()
            if (tempFile.renameTo(targetFile)) {
                true
            } else {
                try {
                    tempFile.copyTo(targetFile, overwrite = true)
                    tempFile.delete()
                    targetFile.exists() && targetFile.length() > 0L
                } catch (_: Exception) {
                    false
                }
            }
        }

    fun getUworldMediaFile(fileName: String): File = mediaDownloads.getUworldMediaFile(fileName)

    suspend fun downloadUworldMedia(
        fileName: String,
        expectedSize: Long = 0L
    ): Result<File> = mediaDownloads.downloadUworldMedia(fileName, expectedSize)

    fun getConceptImageFile(imagePath: String): File = mediaDownloads.getConceptImageFile(imagePath)

    suspend fun downloadConceptImage(imagePath: String): Result<File> = mediaDownloads.downloadConceptImage(imagePath)

    fun conceptImagesComplete(units: List<ConceptUnitDto>): Boolean = mediaDownloads.conceptImagesComplete(units)

    suspend fun getBundledEcgEnvelope(): EcgEnvelope? = pack.getBundledEcgEnvelope()

    suspend fun getDdxEnvelope(): DdxEnvelope? = pack.getDdxEnvelope()

    suspend fun getReverseEnvelope(): ReverseEnvelope? = pack.getReverseEnvelope()

    suspend fun getOsceProcedures(): List<ProcedureDto>? = pack.getOsceProcedures()

    suspend fun getBundledOsceProcedures(): List<ProcedureDto>? = pack.getBundledOsceProcedures()

    suspend fun getDosingDrills(): List<DosingDrillDto>? = pack.getDosingDrills()

    suspend fun getBundledDosingDrills(): List<DosingDrillDto>? = pack.getBundledDosingDrills()

    suspend fun getConcepts(): ConceptsEnvelope? = pack.getConcepts()

    suspend fun conceptsServerStatus(): Pair<Int?, Boolean> = pack.conceptsServerStatus()

    suspend fun conceptsServerStatusDetailed(): ConceptsServerStatus = pack.conceptsServerStatusDetailed()

    suspend fun downloadConceptsPack(
        onProgress: (Float) -> Unit = {},
        onImagesProgress: (done: Int, total: Int) -> Unit = { _, _ -> }
    ): ConceptsPackDownloadResult = pack.downloadConceptsPack(onProgress, onImagesProgress)

    suspend fun findQuestionsByIds(
        qids: Collection<String>
    ): Map<String, Pair<QuestionDto, String>> = pack.findQuestionsByIds(qids)

    suspend fun findQuestionById(qid: String): Pair<QuestionDto, String>? = pack.findQuestionById(qid)

    suspend fun getAuscultationArEnvelope(): AuscultationArEnvelope? = mediaDownloads.getAuscultationArEnvelope()

    suspend fun downloadAuscultationAr(): Result<AuscultationArEnvelope> = mediaDownloads.downloadAuscultationAr()

    fun getAuscultationClipFile(fileName: String): File = mediaDownloads.getAuscultationClipFile(fileName)

    suspend fun downloadAuscultationClip(
        fileName: String,
        expectedSize: Long = 0L,
        onProgress: (Float) -> Unit = {}
    ): Result<File> = mediaDownloads.downloadAuscultationClip(fileName, expectedSize, onProgress)

    // ---------------- Library (library.json + books/videos) ----------------

    // D16-B (wave 5, §4.3 seam (d)): implemented by
    // WataniLibraryRepository (extracted domain); these
    // delegates keep the public surface identical.

    suspend fun getLibraryEnvelope(): LibraryEnvelope? = library.getLibraryEnvelope()

    suspend fun fetchLibrary(retries: Int = 3): Result<LibraryEnvelope?> = library.fetchLibrary(retries)

    fun getLibraryFile(item: LibraryItem): File = library.getLibraryFile(item)

    fun getLibrarySubtitleFile(item: LibraryItem): File = library.getLibrarySubtitleFile(item)

    fun getLibraryEncryptedSubtitleFile(item: LibraryItem): File = library.getLibraryEncryptedSubtitleFile(item)

    fun getLibrarySubtitleFileIfExists(item: LibraryItem): File? = library.getLibrarySubtitleFileIfExists(item)

    fun isHlsItem(item: LibraryItem): Boolean = library.isHlsItem(item)

    fun getLibraryHlsDir(item: LibraryItem): File = library.getLibraryHlsDir(item)

    fun getLibraryHlsMasterFile(item: LibraryItem): File = library.getLibraryHlsMasterFile(item)

    fun getLibraryHlsEncDir(item: LibraryItem): File = library.getLibraryHlsEncDir(item)

    fun getLibraryHlsEncMasterFile(item: LibraryItem): File = library.getLibraryHlsEncMasterFile(item)

    fun isHlsEncTreeValid(item: LibraryItem): Boolean = library.isHlsEncTreeValid(item)

    fun isHlsItemDownloaded(item: LibraryItem): Boolean = library.isHlsItemDownloaded(item)

    fun migratePlainHlsTree(item: LibraryItem): Boolean = library.migratePlainHlsTree(item)

    suspend fun migratePlainHlsTrees(items: List<LibraryItem>) = library.migratePlainHlsTrees(items)

    fun getLibraryEncryptedFile(item: LibraryItem): File = library.getLibraryEncryptedFile(item)

    fun hashVerificationFor(item: LibraryItem): HashVerification = library.hashVerificationFor(item)

    fun isLibraryItemDownloaded(item: LibraryItem): Boolean = library.isLibraryItemDownloaded(item)

    fun listDownloadedLibraryItems(items: List<LibraryItem>): List<LibraryItem> = library.listDownloadedLibraryItems(items)

    fun deleteLibraryItem(item: LibraryItem): Boolean = library.deleteLibraryItem(item)

    suspend fun downloadLibraryItem(
        item: LibraryItem,
        onProgress: (Float) -> Unit = {}
    ): LibraryDownloadResult =
        library.downloadLibraryItem(item, onProgress)

    suspend fun openLibraryItem(item: LibraryItem): Result<File> = library.openLibraryItem(item)

    fun closeLibraryItem(item: LibraryItem) = library.closeLibraryItem(item)
}

/**
 * Pure first-wins fold for the question-id index (build 1.2.31):
 * [entries] are (section path -> its question ids in scan order)
 * in registry order; an id keeps the FIRST path that claims it —
 * exactly where the old per-lookup linear scan would have found
 * it. Pure so the rule is unit-testable off-device.
 */
internal fun buildQuestionIdIndex(
    entries: List<Pair<String, List<String>>>
): Map<String, String> {
    val index = LinkedHashMap<String, String>()
    for ((path, ids) in entries) {
        for (id in ids) {
            if (!index.containsKey(id)) index[id] = path
        }
    }
    return index
}
