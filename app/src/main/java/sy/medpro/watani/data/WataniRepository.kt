package sy.medpro.watani.data

import android.content.Context
import com.squareup.moshi.Moshi
import kotlinx.coroutines.CancellationException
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
    private val context: Context = context.applicationContext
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
    private val client = sy.medpro.watani.security.NetworkFactory.client(
        sy.medpro.watani.security.NetworkFactory.Profile.GENERAL
    )

    private val sectionDownloadClient = sy.medpro.watani.security.NetworkFactory.client(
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

    private val prefs = context.getSharedPreferences("watani_downloaded_sections", Context.MODE_PRIVATE)

    // 1.2.70 M2: the registry is NOT read synchronously in the
    // constructor any more. Repositories are built on the main thread
    // (MainViewModel init, remember{} in screens), and the old
    // constructor ran SharedPreferences.all + a full parse before the
    // first frame. The flow now starts empty and is populated from
    // Dispatchers.IO by [init] below; every later mutation still
    // reloads synchronously on its own (background) call path, as
    // before.
    private val _downloadedSectionsFlow = MutableStateFlow<List<DownloadedSectionEntity>>(emptyList())
    val downloadedSectionsFlow: Flow<List<DownloadedSectionEntity>> = _downloadedSectionsFlow.asStateFlow()

    private val registryScope = kotlinx.coroutines.CoroutineScope(
        kotlinx.coroutines.SupervisorJob() + Dispatchers.IO
    )

    // The initial registry load (M2 above). Suspend getters whose
    // correctness depends on the registry (the hash-stamped parse
    // caches) join this job first — see getYearsEnvelope.
    private val registryLoadJob = registryScope.launch {
        _downloadedSectionsFlow.value = loadDownloadedSections()
    }

    // Parsed-envelope cache (1.2.27): getSubjectEnvelope used to
    // re-read, re-decrypt and re-parse the whole shard on EVERY
    // call — entering «دورة كاملة» swept all 27 shards twice
    // (~110MB of JSON) before the quiz could start. Entries are
    // stamped with the registry hash of the bytes they were parsed
    // from, so a re-download (new hash) invalidates automatically;
    // saveDownloadedSection also evicts explicitly.
    private val subjectEnvelopeCache = EnvelopeCache<SubjectEnvelope>()

    // Parsed years-envelope cache (cache audit fix F5, 1.2.45):
    // getYearsEnvelope used to re-read, re-decrypt and re-parse the
    // whole years file on EVERY call — every university subject
    // open and every year-quiz open paid the full parse of a file
    // up to megabytes. Same registry-hash stamping as the subject
    // cache: a re-download swaps the registry hash and the stale
    // parse can never be served.
    private val yearsEnvelopeCache = EnvelopeCache<YearsEnvelope>()

    // Parsed standalone-dawra records cache (cache audit fix F5,
    // same shape as the years cache): getDawraSessionRecords
    // re-parsed the whole session file per call.
    private val dawraRecordsCache = EnvelopeCache<List<DawraSessionQuestionDto>>()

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
    private val conceptsEnvelopeCache get() = sharedConceptsEnvelopeCache

    // Question-id index (1.2.31): qid -> section path of its FIRST
    // occurrence in registry order (topics before sessions inside
    // an envelope — the exact scan order the old findQuestionById
    // used). Built lazily from the parsed envelopes (which the
    // build itself caches), then guarded by a fingerprint of the
    // downloaded-sections registry: any download/wipe changes the
    // fingerprint and the index rebuilds. Before this index, every
    // lookup rescanned — and on a cold envelope cache re-parsed —
    // every downloaded shard from the top, once per self-test
    // question on the unit screen and again on the open click:
    // the «اذهب إلى مصدر السؤال يطول» freeze.
    @Volatile
    private var questionIdIndex: Map<String, String>? = null

    @Volatile
    private var questionIdIndexFingerprint: String? = null

    private fun loadDownloadedSections(): List<DownloadedSectionEntity> {
        val allEntries = prefs.all
        val list = mutableListOf<DownloadedSectionEntity>()
        for ((path, value) in allEntries) {
            if (value is String) {
                val parts = value.split("|")
                if (parts.size >= 4) {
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

    private fun saveDownloadedSection(entity: DownloadedSectionEntity) {
        val value = "${entity.version}|${entity.hash}|${entity.count}|${entity.downloadedAt}"
        prefs.edit().putString(entity.sectionPath, value).apply()
        _downloadedSectionsFlow.value = loadDownloadedSections()
        // Fresh bytes on disk: any envelope parsed from the previous
        // download of this section is stale (1.2.27 cache).
        subjectEnvelopeCache.evict(entity.sectionPath)
        yearsEnvelopeCache.evict(entity.sectionPath)
        dawraRecordsCache.evict(entity.sectionPath)
        conceptsEnvelopeCache.evict(entity.sectionPath)
        // The registry fingerprint guard would catch this anyway;
        // dropping eagerly keeps a stale id->path map from ever
        // being served between the save and the next lookup.
        questionIdIndex = null
        questionIdIndexFingerprint = null
    }

    /** Reloads the downloaded-sections flow from prefs (after an
     * external wipe, e.g. sign-out or deactivation from another screen). */
    fun refreshDownloadedSections() {
        _downloadedSectionsFlow.value = loadDownloadedSections()
        // An external wipe may have removed section files behind
        // the registry's back — never serve a parsed envelope for
        // content whose on-disk state was just reset (1.2.27).
        subjectEnvelopeCache.clear()
        conceptsEnvelopeCache.clear()
        questionIdIndex = null
        questionIdIndexFingerprint = null
    }

    /**
     * Gateway 401/403 handler (M3/M4): clears the activation, wipes
     * restricted downloads and returns the typed revocation failure.
     * Callers must surface [ActivationRevokedException] unwrapped (the
     * MainActivity prompt event fires from [WorkerActivationApi] itself).
     */
    private fun gatewayAuthFailure(context: Context): ActivationRevokedException {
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
        private const val PAIR_PROGRESS_HALF = 0.5f

        /**
         * Section-path prefixes the private-test build fetches
         * straight from the test content host (1.2.73-private):
         * the Aleppo university files, the national subject banks,
         * the English banks and the national session files — the
         * files the test host stages (re-published explanations,
         * spelling fixes). Every other path keeps the normal
         * gateway/Pages route; production builds (TEST_CONTENT_HOST
         * blank) never reach this list at all.
         */
        private val TEST_CONTENT_HOST_PREFIXES = listOf(
            "dawrat_jami3at/aleppo/",
            "questions/",
            "questions_en/",
            "dawrat_sessions/"
        )

        /** Share of the concepts-pack download progress owned by
         * the concepts.json transfer itself; the image bundle owns
         * the rest (1.2.70 IMG — see downloadConceptsPack). */
        private const val CONCEPTS_SECTION_PROGRESS_SHARE = 0.9f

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
        private val sharedPackEnvelopeCache = EnvelopeCache<Any>()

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
                var total = 0
                for ((path, value) in registry.all) {
                    if (value !is String) continue
                    if (totalPrefixes.none { path.startsWith(it) }) continue
                    val parts = value.split("|")
                    if (parts.size >= 4) total += parts[2].toIntOrNull() ?: 0
                }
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
                context, manifestCacheFile(),
                moshi.adapter(ManifestResponse::class.java).toJson(manifest)
            )
        } catch (_: Exception) {
            // Best-effort: a failed cache write must never fail the fetch.
        }
    }

    private fun loadManifestCache(): ManifestResponse? {
        return try {
            val file = manifestCacheFile()
            if (!file.exists()) return null
            // Phase-2b: central decrypting read — a legacy plaintext
            // manifest_cache.json is migrated to encrypted form here.
            val text = SectionCacheCrypto.readText(context, file) ?: return null
            moshi.adapter(ManifestResponse::class.java).fromJson(text)
        } catch (_: Exception) {
            null
        }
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
        return try {
            val manifest = fetchManifestForRefresh() ?: return false
            val entry = manifest.files?.get(path) ?: return false
            val entity = _downloadedSectionsFlow.value
                .firstOrNull { it.sectionPath == path }
            if (!sectionNeedsRefresh(entity, entry)) return false
            downloadSection(path, entry).isSuccess
        } catch (e: Exception) {
            false
        }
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
        return try {
            val manifest = fetchManifest().getOrNull() ?: return false
            val files = manifest.files ?: return false
            // Snapshot first: downloadSection rewrites the downloaded
            // registry as each section lands.
            val installed = _downloadedSectionsFlow.value.filter { entity ->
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
        } catch (e: Exception) {
            false
        }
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
        SectionCacheCrypto.writeText(context, getSectionFile(path), text)

    /** D5: streaming install — encrypts a verified plaintext FILE
     * into the section store without loading it into memory. */
    private fun writeSectionFile(path: String, plainFile: File): Boolean =
        SectionCacheCrypto.writeFile(context, getSectionFile(path), plainFile)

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
        // 1.2.70 M8: the pair gate covers BOTH files' sizes.
        if (!DiskSpace.hasRoomFor(context.filesDir, (entry.size ?: 0L) + (twinEntry.size ?: 0L))) {
            return@withContext Result.failure(Exception(DiskSpace.INSUFFICIENT_MESSAGE))
        }
        // The pair's temp files (the staging discipline of
        // stageSectionDownload): any failure BEFORE the installs
        // deletes both, so no half-staged pair ever survives.
        val subjectFile = getSectionFile(path)
        val subjectTemp = File(subjectFile.parentFile, "${subjectFile.name}.tmp")
        val twinFile = getSectionFile(twinPath)
        val twinTemp = File(twinFile.parentFile, "${twinFile.name}.tmp")
        // Bounded parallelism (1.2.48, performance item 9): the two
        // stagings are independent network fetches, so they now run
        // concurrently instead of one after the other. The atomic
        // install below is untouched — both files are still written
        // and registered only after BOTH verifications pass, and any
        // staging failure deletes every temp of the pair.
        val stagedResults = coroutineScope {
            val subjectDeferred = async {
                stageSectionDownload(path, entry) { p ->
                    onProgress(p * PAIR_PROGRESS_HALF)
                }
            }
            val twinDeferred = async {
                stageSectionDownload(twinPath, twinEntry) { p ->
                    onProgress(PAIR_PROGRESS_HALF + p * PAIR_PROGRESS_HALF)
                }
            }
            subjectDeferred.await() to twinDeferred.await()
        }
        val stagedSubject = stagedResults.first.getOrElse {
            subjectTemp.delete()
            twinTemp.delete()
            stagedResults.second.getOrNull()?.tempFile?.delete()
            return@withContext Result.failure(it)
        }
        val stagedTwin = stagedResults.second.getOrElse {
            stagedSubject.tempFile.delete()
            twinTemp.delete()
            return@withContext Result.failure(it)
        }
        // 1.2.70 D9a: compensating rollback for the install step.
        // Staging is pair-atomic, but the installs are sequential —
        // if the TWIN's install failed after the subject's had
        // landed, the registry held a NEW subject beside an OLD
        // twin: exactly the version skew this function exists to
        // prevent. Before the subject install, its current on-disk
        // file is snapshotted (a streamed copy — the file is final
        // ciphertext, so a raw copy restores it byte for byte) and
        // its registry entity remembered; a twin failure restores
        // both and re-registers the previous entity (or unregisters
        // a subject that was never there before).
        val subjectTarget = getSectionFile(path)
        val subjectBackup = File(subjectTarget.parentFile, "${subjectTarget.name}.pairbak")
        val hadSubjectFile = subjectTarget.exists()
        val previousSubjectEntity = _downloadedSectionsFlow.value
            .firstOrNull { it.sectionPath == path }
        if (hadSubjectFile) {
            try {
                subjectTarget.copyTo(subjectBackup, overwrite = true)
            } catch (e: Exception) {
                stagedSubject.tempFile.delete()
                stagedTwin.tempFile.delete()
                return@withContext Result.failure(
                    Exception("تعذر تجهيز نسخة احتياطية للقسم الحالي — أعد المحاولة.", e)
                )
            }
        }
        val installed = installStagedSectionDownload(stagedSubject)
        if (installed.isFailure) {
            subjectBackup.delete()
            stagedTwin.tempFile.delete()
            return@withContext installed
        }
        val twinInstalled = installStagedSectionDownload(stagedTwin)
        if (twinInstalled.isFailure) {
            // Roll the subject back to its pre-pair state.
            if (hadSubjectFile) {
                try {
                    subjectBackup.copyTo(subjectTarget, overwrite = true)
                } catch (_: Exception) {
                    // Best effort: a failed restore still unregisters
                    // below, so the pair never presents as current.
                }
            } else {
                subjectTarget.delete()
            }
            if (previousSubjectEntity != null) {
                saveDownloadedSection(previousSubjectEntity)
            } else {
                prefs.edit().remove(path).apply()
                _downloadedSectionsFlow.value = loadDownloadedSections()
                subjectEnvelopeCache.evict(path)
                yearsEnvelopeCache.evict(path)
            }
            subjectBackup.delete()
            return@withContext twinInstalled
        }
        subjectBackup.delete()
        twinInstalled
    }

    /** One fully downloaded + verified section file, staged in its
     * temp file and ready to install (see [stageSectionDownload]).
     * [computedHash] and [actualCount] are derived from the staged
     * plaintext during verification — the registry never stores a
     * verbatim copy of the manifest's declared values (F-01). */
    private class StagedSectionDownload(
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
    private suspend fun stageSectionDownload(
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
            // F-01 with stale-manifest recovery (1.2.73-private,
            // the approach fix — the Dec 2026 ophthalmology
            // incident): the manifest entry the UI seeded from can
            // be STALE — the app seeds its section lists from the
            // on-disk manifest cache, and the Cloudflare edge near
            // Syria can serve a cached manifest older than the file
            // just published (ophthalmology: expected 211,690 by
            // the old manifest, actual 1,112,276 — the section
            // refused to load even after sign-out + a full app
            // restart). A size/hash mismatch against a stale entry
            // is NOT proof the file is wrong, so it never
            // hard-fails the download by itself. Recovery order
            // (see [effectiveEntryForStagedFile]):
            //   1. Re-fetch a FRESH manifest and re-check the same
            //      path against the fresh entry — a match means the
            //      stale entry was the problem (and the fresh entry
            //      is the one the install registers against; the
            //      fetch also refreshes the on-disk manifest cache).
            //   2. A remaining mismatch (or a failed fresh fetch)
            //      does NOT fail here: the parse check below
            //      (F-02/F-03/F-04) is the arbiter — a well-formed
            //      file is accepted, a corrupt/partial one fails
            //      there (temp deleted, exactly as before). The
            //      registry records the hash/count COMPUTED from the
            //      file itself (see installStagedSectionDownload),
            //      so a parse-fallback install never looks stale.
            val effectiveEntry = effectiveEntryForStagedFile(path, tempFile, entry)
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
                    entry = effectiveEntry,
                    tempFile = tempFile,
                    computedHash = computedHash,
                    actualCount = actualCount
                )
            )
        } catch (e: Exception) {
            // Typed revocation passes through unwrapped (M3): callers
            // distinguish it from ordinary download failures.
            if (e is ActivationRevokedException) {
                Result.failure(e)
            } else {
                Result.failure(Exception("تعذر التحميل — تحقق من اتصال الإنترنت وحاول مجددًا.", e))
            }
        }
    }

    /**
     * Stale-manifest recovery for the F-01 check (1.2.73-private,
     * the approach fix — see the recovery-order comment in
     * [stageSectionDownload]). Returns the manifest entry the
     * staged file should be registered against: the FRESH entry
     * when a fresh manifest fetch re-checks the file as matching
     * (the seeded entry was stale), the ORIGINAL entry otherwise.
     * A remaining mismatch is deliberately NOT an error here —
     * the caller falls through to the parse check, which is the
     * arbiter for a well-formed file vs a corrupt one — so this
     * function never fails the download; it only ever refreshes
     * the entry.
     */
    private suspend fun effectiveEntryForStagedFile(
        path: String,
        tempFile: File,
        entry: ManifestFileEntry
    ): ManifestFileEntry {
        val entryMismatch = SectionVerification.manifestMismatch(
            path, tempFile, entry.size, entry.hash
        ) != null
        val freshEntry = if (entryMismatch) fetchManifest().getOrNull()?.files?.get(path) else null
        return freshEntry?.takeIf {
            SectionVerification.manifestMismatch(path, tempFile, it.size, it.hash) == null
        } ?: entry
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
        // Private-test builds (1.2.73-private): section files in
        // TEST_CONTENT_HOST_PREFIXES are fetched straight from the
        // test content host — plain GET, no gateway, no token — so
        // the owner can verify re-published content (explanations,
        // spelling fixes) staged on the test host without touching
        // live content. The device-integrity gate above still
        // applies; the branch runs BEFORE contentRequest, so a test
        // fetch never spends a token refresh and never fails for
        // want of a token. Production builds (TEST_CONTENT_HOST
        // blank) get null here and the normal path below runs
        // unchanged.
        if (gateFailure == null) {
            testContentRequest(path)?.let { testRequest ->
                return executeSectionFetch(
                    path, entry, tempFile, testRequest, onProgress,
                    isTestHostFetch = true
                )
            }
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

    /**
     * Private-test builds only (flavor privateTest, 1.2.73-private):
     * builds the direct request for a section file the test content
     * host carries ([TEST_CONTENT_HOST_PREFIXES] — the Aleppo
     * university files, the national subject banks, the English
     * banks and the national session files). Plain GET against
     * "$TEST_CONTENT_ORIGIN/v1/<path>", no gateway, no token: the
     * test host is a separate Pages project serving these files
     * publicly. Returns null on production builds
     * (TEST_CONTENT_HOST blank) and for every other path, so the
     * normal gateway/Pages route runs unchanged. The app only ever
     * requests files listed in the manifest, so a file the test
     * host does not carry is simply never requested.
     */
    private fun testContentRequest(path: String): okhttp3.Request? =
        // OkHttp percent-encodes the non-ASCII path segments
        // (Arabic file names, spaces) when parsing the URL string,
        // so no manual segment encoding is needed here.
        AppEndpoints.TEST_CONTENT_ORIGIN.takeIf { it.isNotBlank() }
            ?.takeIf { TEST_CONTENT_HOST_PREFIXES.any { prefix -> path.startsWith(prefix) } }
            ?.let { origin -> okhttp3.Request.Builder().url("$origin/v1/$path").build() }

    /** Executes the built section request into [tempFile]:
     * Range resume, the 416 stale-range restart (detector fix b5:
     * a temp longer than a shrunk origin file restarts from zero
     * instead of looping on the same bad Range — the gateway now
     * passes 416 through instead of masking it as 502), then the
     * auth/status checks and the body copy. F-13: the response is
     * closed on EVERY exit path (use{}), including the early
     * 401/403 and HTTP-failure branches — an interrupted download
     * on a weak network must not leak connections or leave the
     * resume temp file unflushed.
     *
     * [isTestHostFetch] (1.2.73-private): a request built by
     * [testContentRequest] for the test content host. Its 401/403
     * is a plain fetch failure, never an activation loss — the test
     * host carries no activation state, so the gatewayAuthFailure
     * branch below must not run for it.
     */
    private fun executeSectionFetch(
        path: String,
        entry: ManifestFileEntry,
        tempFile: File,
        baseRequest: okhttp3.Request,
        onProgress: (Float) -> Unit,
        isTestHostFetch: Boolean = false
    ): Result<Unit> {
        // D6: the resume is no longer blind. The temp's sidecar
        // (path + ETag + total, AppUpdate.PartMeta pattern) must
        // belong to THIS path, and the ETag goes back as If-Range
        // so a re-published file cannot be spliced onto the old
        // partial's tail. An orphaned sidecar (no temp) is dropped.
        val metaFile = SectionResumeMeta.fileFor(tempFile)
        var meta = if (tempFile.exists()) SectionResumeMeta.read(metaFile) else null
        if (!tempFile.exists()) SectionResumeMeta.delete(metaFile)
        var existingBytes = if (tempFile.exists()) tempFile.length() else 0L
        if (meta != null && meta.url != path) {
            tempFile.delete()
            SectionResumeMeta.delete(metaFile)
            meta = null
            existingBytes = 0L
        }
        val requestBuilder = baseRequest.newBuilder()
        if (existingBytes > 0) {
            requestBuilder.header("Range", "bytes=$existingBytes-")
            if (!meta?.etag.isNullOrBlank()) {
                requestBuilder.header("If-Range", meta!!.etag)
            }
        }
        // D9b: section downloads run on the no-call-cap DOWNLOAD
        // profile (see sectionDownloadClient) — never on [client].
        var resp = sectionDownloadClient.newCall(requestBuilder.build()).execute()
        if (resp.code == 416) {
            if (tempFile.exists()) tempFile.delete()
            SectionResumeMeta.delete(metaFile)
            resp.close()
            resp = sectionDownloadClient.newCall(baseRequest).execute()
        }
        return resp.use {
            when {
                // M3: no generic HTTP message, no cached fallback —
                // activation is lost (cleared + wiped + prompt event).
                // 1.2.47: that semantics belongs to requests that
                // carried an ACTIVATION token. A free-bank download
                // by a student with no activation token carried a
                // Firebase ID token instead — its 401/403 means the
                // sign-in session needs a refresh, never an
                // activation loss (no wipe, no revocation prompt).
                resp.code == 401 || resp.code == 403 ->
                    if (isTestHostFetch) {
                        // The test host carries no activation state:
                        // its 401/403 is a plain fetch failure, never
                        // an activation loss — wiping the owner's live
                        // activation because the TEST host refused a
                        // file would be exactly the wrong outcome.
                        Result.failure(
                            Exception("فشل التحميل من خادم الاختبار — تأكد من وجود الملف وحاول مجددًا.")
                        )
                    } else if (WorkerActivationApi.requiresActivation(path) ||
                        WorkerActivationApi.isActivated(context)
                    ) {
                        Result.failure(gatewayAuthFailure(context))
                    } else {
                        Result.failure(
                            Exception("انتهت جلسة تسجيل الدخول — أعد تسجيل الدخول ثم حاول مجددًا.")
                        )
                    }
                !resp.isSuccessful && resp.code != 206 -> Result.failure(
                    Exception("فشل التحميل — تأكد من اتصال الإنترنت أو صحة الرابط.")
                )
                else -> copySectionBodyToTemp(resp, path, tempFile, existingBytes, entry, onProgress)
            }
        }
    }

    /** Streams a section response body into [tempFile], resuming
     * from [existingBytes] when the server answered 206 (A1: a 200
     * answer discards the partial temp and restarts from zero). */
    private fun copySectionBodyToTemp(
        resp: okhttp3.Response,
        path: String,
        tempFile: File,
        existingBytes: Long,
        entry: ManifestFileEntry,
        onProgress: (Float) -> Unit
    ): Result<Unit> {
        // A1: Resume safety - if server answered HTTP 200 instead of 206 with full body, discard partial temp file
        val isPartial = (resp.code == 206)
        // D6: a 206 may be appended ONLY when its Content-Range
        // starts exactly at the offset we asked for. A mismatched
        // partial response is rejected (temp + sidecar dropped);
        // the retry layer then restarts the section cleanly
        // instead of splicing two different files together.
        if (isPartial && RangeResumePolicy.decideAppend(
                resp.code,
                RangeResumePolicy.parseContentRangeStart(resp.header("Content-Range")),
                existingBytes
            ) != RangeResumePolicy.AppendDecision.APPEND
        ) {
            if (tempFile.exists()) tempFile.delete()
            SectionResumeMeta.delete(SectionResumeMeta.fileFor(tempFile))
            return Result.failure(
                Exception("استجابة استئناف غير مطابقة لموضع التحميل — يعاد التحميل من البداية.")
            )
        }
        val actualExistingBytes = if (isPartial) existingBytes else {
            if (tempFile.exists()) tempFile.delete()
            0L
        }

        val body = resp.body ?: return Result.failure(Exception("استجابة فارغة من الخادم."))
        val contentLength = body.contentLength()
        val totalBytes = if (contentLength > 0) contentLength + actualExistingBytes else (entry.size ?: 1L)

        body.byteStream().use { inputStream ->
            java.io.FileOutputStream(tempFile, actualExistingBytes > 0).use { outputStream ->
                val buffer = ByteArray(8192)
                var bytesCopied = actualExistingBytes
                var read: Int
                while (inputStream.read(buffer).also { read = it } != -1) {
                    outputStream.write(buffer, 0, read)
                    bytesCopied += read
                    val progress = (bytesCopied.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                    onProgress(progress)
                }
                outputStream.flush()
            }
        }
        // D6: persist the resume sidecar for the next attempt —
        // this path, the response's ETag (or the previous one),
        // and the best known total.
        val total = RangeResumePolicy.parseContentRangeTotal(resp.header("Content-Range"))
            .takeIf { it > 0 } ?: entry.size ?: -1L
        val etag = resp.header("ETag")
            ?: SectionResumeMeta.read(SectionResumeMeta.fileFor(tempFile))?.etag.orEmpty()
        SectionResumeMeta.write(
            SectionResumeMeta.fileFor(tempFile),
            AppUpdate.PartMeta(path, etag, total)
        )
        return Result.success(Unit)
    }

    /**
     * The install half of a section download: the staged, verified
     * plaintext is stored ENCRYPTED through the central write point,
     * the temp is deleted, and the section is registered with the
     * hash/count computed during verification. A failed write
     * deletes the temp and leaves the previously installed copy
     * untouched.
     */
    private fun installStagedSectionDownload(staged: StagedSectionDownload): Result<Int> {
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

    suspend fun getSubjectEnvelope(path: String): SubjectEnvelope? = withContext(Dispatchers.IO) {
        try {
            // 1.2.70 B1: downloaded restricted sections are served
            // from cache with no lease/time gate (lease removed).
            // Cache (1.2.27): served only when the registry holds
            // this path AND the entry was parsed from bytes with
            // the registry's current hash — a re-download swaps
            // the hash and the stale parse is dropped inside get().
            val registryHash = _downloadedSectionsFlow.value
                .firstOrNull { it.sectionPath == path }?.hash
            if (registryHash != null) {
                subjectEnvelopeCache.get(path, registryHash)?.let { return@withContext it }
            }
            val jsonString = readSectionText(path) ?: return@withContext null
            val parsed = moshi.adapter(SubjectEnvelope::class.java).fromJson(jsonString)
            if (parsed != null && registryHash != null) {
                subjectEnvelopeCache.put(path, registryHash, jsonString.length, parsed)
                // Build the light session-count index from the same
                // parse (1.2.48, performance item 3), so the «دورة
                // كاملة» list never has to parse this body again
                // just to count its sessions.
                persistSessionCountsIndex(path, registryHash, parsed)
            }
            parsed
        } catch (e: Exception) {
            null
        }
    }

    private val sessionCountsPrefs by lazy {
        context.getSharedPreferences(SESSION_COUNTS_PREFS, Context.MODE_PRIVATE)
    }

    /** The persisted light session-count index for the shard at
     * [path] — subject name + per-session question counts, in shard
     * order — or null when no entry was built from the bytes the
     * downloaded-sections registry currently holds for the path
     * (never downloaded, hash moved on, or the entry is unreadable).
     * Cheap and synchronous: two prefs reads, no file I/O, no parse
     * of the shard body. */
    fun sessionCountsIndexEntry(path: String): SessionCountsIndexEntry? {
        val registryHash = _downloadedSectionsFlow.value
            .firstOrNull { it.sectionPath == path }?.hash
        return try {
            val raw = registryHash?.let { sessionCountsPrefs.getString(path, null) }
            if (raw == null || raw.substringBefore('\n') != registryHash) {
                null
            } else {
                moshi.adapter(SessionCountsIndexEntry::class.java)
                    .fromJson(raw.substringAfter('\n'))
            }
        } catch (e: Exception) {
            null
        }
    }

    /** Builds/persists the session-count index for a freshly parsed
     * subject [envelope], stamped with the registry [registryHash]
     * of the bytes it was parsed from. Best-effort: a failure here
     * only means the next list build falls back to the envelope. */
    private fun persistSessionCountsIndex(
        path: String,
        registryHash: String,
        envelope: SubjectEnvelope
    ) {
        try {
            val entry = SessionCountsIndexEntry(
                subjectName = envelope.subjectName,
                counts = SectionIndex.sessionCounts(envelope)
            )
            val json = moshi.adapter(SessionCountsIndexEntry::class.java).toJson(entry)
            sessionCountsPrefs.edit().putString(path, "$registryHash\n$json").apply()
        } catch (_: Exception) {
        }
    }

    /**
     * Standalone dawra file records (build 1.2.32): the downloaded
     * `dawrat_sessions/<session>.json` section parsed as unified
     * question records; null when the file is not downloaded or does
     * not parse. (1.2.70 B1: the former 30-day lease gate on this
     * restricted path is removed — an activated install's downloaded
     * content opens offline without any time limit.)
     */
    suspend fun getDawraSessionRecords(path: String): List<DawraSessionQuestionDto>? =
        withContext(Dispatchers.IO) {
            try {
                // Parse cache (F5, 1.2.45): same registry-hash guard
                // as getSubjectEnvelope — served only when parsed
                // from bytes with the registry's current hash.
                val registryHash = _downloadedSectionsFlow.value
                    .firstOrNull { it.sectionPath == path }?.hash
                if (registryHash != null) {
                    dawraRecordsCache.get(path, registryHash)?.let { return@withContext it }
                }
                val jsonString = readSectionText(path) ?: return@withContext null
                val listType = com.squareup.moshi.Types.newParameterizedType(
                    List::class.java, DawraSessionQuestionDto::class.java
                )
                val parsed = moshi.adapter<List<DawraSessionQuestionDto>>(listType)
                    .fromJson(jsonString)
                if (parsed != null && registryHash != null) {
                    dawraRecordsCache.put(path, registryHash, jsonString.length, parsed)
                }
                parsed
            } catch (e: Exception) {
                null
            }
        }

    /**
     * «حسب السنوات» لمواد الجامعات: غلاف ملف السنوات المستقل
     * (`dawrat_jami3at/<uni>_years/<subject>.json`). مرآة
     * [getSubjectEnvelope]: بوابة الإيجار المنتهي أولًا للمسارات
     * المقيدة (مسارات الجامعات مقيدة، فالغلاف المحفوظ لا يُقدَّم
     * أبدًا بعد انتهاء الإيجار), ثم القراءة عبر [readSectionText]
     * (الكاش المشفّر) وتحليل Moshi. null عند غياب الملف أو فساد
     * تحليله — الشاشة تعرض عندها قائمة فارغة ولا تنهار.
     */
    suspend fun getYearsEnvelope(path: String): YearsEnvelope? = withContext(Dispatchers.IO) {
        try {
            // CI 46831231686 (M2 regression): the registry now loads
            // in the background (constructor no longer reads it
            // synchronously), so a getter racing the initial load
            // saw a null hash — the parse was never stamped into
            // the cache and the second read re-parsed into a NEW
            // instance (F5's assertSame broke). Joining the initial
            // load here restores the hash stamp deterministically
            // while the constructor stays main-thread-cheap: this
            // getter already runs on Dispatchers.IO.
            registryLoadJob.join()
            // Parse cache (cache audit fix F5, 1.2.45): mirror of
            // getSubjectEnvelope — served only when the registry
            // holds this path AND the entry was parsed from bytes
            // with the registry's current hash; a re-download swaps
            // the hash and the stale parse is dropped inside get().
            val registryHash = _downloadedSectionsFlow.value
                .firstOrNull { it.sectionPath == path }?.hash
            if (registryHash != null) {
                yearsEnvelopeCache.get(path, registryHash)?.let { return@withContext it }
            }
            val jsonString = readSectionText(path) ?: return@withContext null
            val parsed = moshi.adapter(YearsEnvelope::class.java).fromJson(jsonString)
            if (parsed != null && registryHash != null) {
                yearsEnvelopeCache.put(path, registryHash, jsonString.length, parsed)
            }
            parsed
        } catch (e: Exception) {
            null
        }
    }

    // ── Parsed-pack cache plumbing (1.2.48, performance item 1) ──
    /** (mtime, length) stamp of a section file — the same
     * self-invalidating stamp the First Aid cache uses: any
     * re-download rewrites the file, changes the stamp and drops
     * the stale parse inside [EnvelopeCache.get]. */
    private fun packFileStamp(path: String): String? {
        val file = getSectionFile(path)
        return if (file.exists()) "${file.lastModified()}:${file.length()}" else null
    }

    /** Read + parse a small section pack through the process-wide
     * parse cache ([sharedPackEnvelopeCache]): a repeat call for
     * unchanged bytes returns the parsed value with no disk read,
     * no decrypt and no parse. Null when the file is absent or does
     * not parse — a null is never cached. Semantics are otherwise
     * identical to the pre-1.2.48 direct read+parse getters. */
    private suspend fun <T> getCachedPack(path: String, parse: (String) -> T?): T? =
        withContext(Dispatchers.IO) {
            try {
                val stamp = packFileStamp(path)
                if (stamp != null) {
                    @Suppress("UNCHECKED_CAST")
                    val hit = sharedPackEnvelopeCache.get(path, stamp) as? T
                    if (hit != null) return@withContext hit
                }
                val text = readSectionText(path) ?: return@withContext null
                val parsed = parse(text) ?: return@withContext null
                packFileStamp(path)?.let {
                    sharedPackEnvelopeCache.put(path, it, text.length, parsed as Any)
                }
                parsed
            } catch (e: Exception) {
                null
            }
        }

    suspend fun getCasesEnvelope(): CasesEnvelope? =
        getCachedPack("cases.json") { moshi.adapter(CasesEnvelope::class.java).fromJson(it) }

    // الحالات الألمانية (نقل 9 نوفمبر): نفس غلاف الحالات تمامًا، ملف مستقل.
    suspend fun getCasesDeEnvelope(): CasesEnvelope? =
        getCachedPack("cases_de.json") { moshi.adapter(CasesEnvelope::class.java).fromJson(it) }

    suspend fun getGuideEnvelope(): GuideEnvelope? =
        getCachedPack("guide.json") { moshi.adapter(GuideEnvelope::class.java).fromJson(it) }

    suspend fun getOsceEnvelope(): OsceEnvelope? =
        getCachedPack("osce.json") { moshi.adapter(OsceEnvelope::class.java).fromJson(it) }

    suspend fun getAuscultationEnvelope(): AuscultationEnvelope? = getCachedPack("auscultation.json") {
        moshi.adapter(AuscultationEnvelope::class.java).fromJson(it)
    }

    /**
     * ECG mini-course pack (1.2.4) — mirrors [getAuscultationEnvelope]
     * exactly: the downloaded "ecg.json" section file from
     * sections_cache, parsed leniently; null when the pack has not been
     * downloaded yet (the course screen then pulls it through the
     * manifest + downloadSection path, like the auscultation trainer).
     */
    suspend fun getEcgEnvelope(): EcgEnvelope? =
        // Encrypted sections_cache (phase-2 hardening): the cached
        // path still reads through the central crypto point.
        getCachedPack("ecg.json") { moshi.adapter(EcgEnvelope::class.java).fromJson(it) }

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
        firstAid.getUworldEnrichment(subjectName)

    suspend fun getUworldEnglish(subjectName: String): UworldEnglishFileDto? =
        firstAid.getUworldEnglish(subjectName)

    suspend fun getStep1BankIndex(): Step1BankIndexDto? =
        firstAid.getStep1BankIndex()

    suspend fun getStep1BankSubject(code: String): Step1BankSubjectDto? =
        firstAid.getStep1BankSubject(code)

    suspend fun getStep1BankLinks(): Step1BankLinksDto? =
        firstAid.getStep1BankLinks()

    suspend fun getStep2BankLinks(): Step2BankLinksDto? =
        firstAid.getStep2BankLinks()

    fun getFirstAidBookletFile(relativePath: String): File =
        firstAid.getFirstAidBookletFile(relativePath)

    suspend fun downloadFirstAidBooklet(
        relativePath: String,
        expectedSize: Long = 0L,
        onProgress: (Float) -> Unit = {}
    ): Result<File> = firstAid.downloadFirstAidBooklet(relativePath, expectedSize, onProgress)

    fun getFirstAidMediaFile(unitId: String, mediaFile: String): File =
        firstAid.getFirstAidMediaFile(unitId, mediaFile)

    suspend fun downloadFirstAidMedia(
        unitId: String,
        mediaFile: String,
        expectedSize: Long = 0L
    ): Result<File> = firstAid.downloadFirstAidMedia(unitId, mediaFile, expectedSize)

    // ---------------------------------------------------------------
    // D4 (1.2.70): unified resumable fetch for the booklet / media
    // paths — bounded retries under SectionDownloadRetryPolicy, Range
    // resume from the kept temp, append decisions by RangeResumePolicy.
    // The partial is KEPT on every network failure and deleted ONLY
    // by the caller's verification step (size / header / parse).
    // ---------------------------------------------------------------
    private enum class FetchOutcome { Done, StalePartial }

    internal suspend fun fetchToTempResumable(
        requestFor: () -> okhttp3.Request?,
        tempFile: File,
        expectedSize: Long = 0L,
        onProgress: (Float) -> Unit = {}
    ): Result<File> {
        var lastError: Exception? = null
        var attempt = 0
        while (true) {
            try {
                val base = requestFor()
                    ?: return Result.failure(Exception("لا يوجد طلب صالح للتحميل"))
                var offset = if (tempFile.exists()) tempFile.length() else 0L
                if (expectedSize > 0 && offset > expectedSize) {
                    tempFile.delete()
                    offset = 0L
                }
                if (expectedSize > 0 && offset == expectedSize && offset > 0L) {
                    // A previous attempt completed the temp and died
                    // before installing it: it is already whole.
                    return Result.success(tempFile)
                }
                val builder = base.newBuilder()
                if (offset > 0L) builder.header("Range", "bytes=$offset-")
                val outcome = client.newCall(builder.build()).execute().use { resp ->
                    when {
                        resp.code == 416 -> FetchOutcome.StalePartial
                        !resp.isSuccessful -> throw java.io.IOException("HTTP ${resp.code}")
                        else -> {
                            val body = resp.body
                                ?: throw java.io.IOException("empty body")
                            val decision = RangeResumePolicy.decideAppend(
                                resp.code,
                                RangeResumePolicy.parseContentRangeStart(
                                    resp.header("Content-Range")
                                ),
                                offset
                            )
                            when (decision) {
                                RangeResumePolicy.AppendDecision.DISCARD_AND_RETRY,
                                RangeResumePolicy.AppendDecision.REJECT_AND_RETRY ->
                                    FetchOutcome.StalePartial
                                else -> {
                                    val append =
                                        decision == RangeResumePolicy.AppendDecision.APPEND
                                    if (!append) offset = 0L
                                    val total = when {
                                        expectedSize > 0L -> expectedSize
                                        append -> RangeResumePolicy
                                            .parseContentRangeTotal(resp.header("Content-Range"))
                                            .takeIf { it > 0L } ?: -1L
                                        else -> body.contentLength()
                                    }
                                    var downloaded = offset
                                    body.byteStream().use { input ->
                                        java.io.FileOutputStream(tempFile, append).use { out ->
                                            val buffer = ByteArray(16 * 1024)
                                            while (true) {
                                                val n = input.read(buffer)
                                                if (n < 0) break
                                                out.write(buffer, 0, n)
                                                downloaded += n
                                                if (total > 0L) {
                                                    onProgress(
                                                        (downloaded.toFloat() / total.toFloat())
                                                            .coerceIn(0f, 1f)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    if (total > 0L && downloaded != total) {
                                        throw java.io.IOException(
                                            "short read: $downloaded of $total"
                                        )
                                    }
                                    FetchOutcome.Done
                                }
                            }
                        }
                    }
                }
                if (outcome == FetchOutcome.Done) return Result.success(tempFile)
                // StalePartial: the temp was rejected — drop it and
                // let the bounded loop retry from zero.
                tempFile.delete()
            } catch (e: java.io.IOException) {
                // Network failure: the partial is KEPT for resume.
                lastError = e
            } catch (e: Exception) {
                // Non-transport failure: not retried blindly, and the
                // partial is still kept (only verification deletes).
                return Result.failure(e)
            }
            attempt++
            if (attempt > SectionDownloadRetryPolicy.MAX_RETRIES) break
            delay(SectionDownloadRetryPolicy.backoffMs(attempt))
        }
        return Result.failure(lastError ?: Exception("تعذر إكمال التحميل"))
    }

    /** Installs a completed temp over its target (rename, copy
     * fallback — the BookletDownloadManager discipline). */
    internal fun installTempFile(tempFile: File, targetFile: File): Boolean {
        if (!tempFile.exists()) return false
        if (targetFile.exists()) targetFile.delete()
        if (tempFile.renameTo(targetFile)) return true
        return try {
            tempFile.copyTo(targetFile, overwrite = true)
            tempFile.delete()
            targetFile.exists() && targetFile.length() > 0L
        } catch (_: Exception) {
            false
        }
    }

    /** Local file of one UWorld enrichment figure (build 1.2.63):
     * figures live in one flat cache dir, downloaded on demand from
     * `uwenrich/media/` and then read offline forever. */
    fun getUworldMediaFile(fileName: String): File {
        val dir = File(context.filesDir, "uwenrich_media")
        if (!dir.exists()) dir.mkdirs()
        return File(dir, fileName.substringAfterLast('/'))
    }

    /** Downloads one enrichment figure to its local file (no-op success
     * when already present), same tmp-then-rename discipline as the
     * First Aid media downloads. */
    suspend fun downloadUworldMedia(
        fileName: String,
        expectedSize: Long = 0L
    ): Result<File> =
        withContext(Dispatchers.IO) {
            val targetFile = getUworldMediaFile(fileName)
            val tempFile = File(targetFile.parentFile, "${targetFile.name}.tmp")
            if (targetFile.exists() && targetFile.length() > 0) {
                // D7: same trust rule as the First Aid figures — a
                // cached file without a known image signature is
                // dropped and re-downloaded, never served forever.
                if (ImageHeaderCheck.fileMatchesKnownFormat(targetFile)) {
                    return@withContext Result.success(targetFile)
                }
                targetFile.delete()
            }
            val base = fileName.substringAfterLast('/')
            // Enrichment figures are restricted content (1.2.63):
            // routed through the gateway with the activation token
            // by the shared switch point — null when no usable
            // token exists (the caller then shows no figure).
            if (WorkerActivationApi.contentRequest(context, "uwenrich/media/$base") == null) {
                return@withContext Result.failure(
                    Exception("الشكل ضمن المحتوى المقيّد — فعّل التطبيق أولًا.")
                )
            }
            // D4: resumable fetch; the request is rebuilt per attempt
            // so a refreshed token is picked up between retries.
            val fetched = fetchToTempResumable(
                requestFor = {
                    WorkerActivationApi.contentRequest(context, "uwenrich/media/$base")
                },
                tempFile = tempFile,
                expectedSize = expectedSize
            )
            if (fetched.isFailure) {
                return@withContext Result.failure(
                    fetched.exceptionOrNull()
                        ?: Exception("تعذر تحميل الشكل — تحقق من الاتصال.")
                )
            }
            if (!ImageHeaderCheck.fileMatchesKnownFormat(tempFile)) {
                tempFile.delete()
                return@withContext Result.failure(
                    java.io.IOException("الملف المحمّل ليس صورة صالحة — حُذف ولن يُعرض.")
                )
            }
            if (!installTempFile(tempFile, targetFile)) {
                return@withContext Result.failure(
                    java.io.IOException("تعذر تثبيت الشكل على الجهاز.")
                )
            }
            Result.success(targetFile)
        }

    /** Local file of one concept clinical image (1.2.70 IMG):
     * images live in one flat cache dir (the UWorld figures
     * pattern), keyed by the base name of the unit's published
     * relative path. A reference [conceptImageFileName] rejects
     * resolves to a file named after nothing — callers must check
     * the reference first; this getter is only ever called with a
     * validated path. */
    fun getConceptImageFile(imagePath: String): File {
        val dir = File(context.filesDir, "concept_images")
        if (!dir.exists()) dir.mkdirs()
        return File(dir, imagePath.substringAfterLast('/'))
    }

    /**
     * Downloads one concept clinical image to its local file
     * (no-op success when already present and valid), same
     * discipline as [downloadFirstAidMedia] / [downloadUworldMedia]:
     * D7 header trust on the cached copy, D4 resumable fetch, the
     * landed temp must pass the image-header check, tmp-then-install.
     *
     * The concepts pack is FREE public content (it is deliberately
     * not on the gateway's restricted allow-list — see
     * ConceptsPackManager), so the image is fetched from the public
     * origin at exactly the path the pack publishes, relative to
     * the content root: WataniApi.BASE_URL + "concept-images/<file>".
     * An unusable reference (see [conceptImageRelativePath]) fails
     * without any request.
     */
    suspend fun downloadConceptImage(imagePath: String): Result<File> =
        withContext(Dispatchers.IO) {
            val relative = conceptImageRelativePath(imagePath)
                ?: return@withContext Result.failure(
                    java.io.IOException("مرجع صورة غير صالح في الحزمة — لن يُجلب.")
                )
            val targetFile = getConceptImageFile(relative)
            val tempFile = File(targetFile.parentFile, "${targetFile.name}.tmp")
            if (targetFile.exists() && targetFile.length() > 0) {
                if (ImageHeaderCheck.fileMatchesKnownFormat(targetFile)) {
                    return@withContext Result.success(targetFile)
                }
                targetFile.delete()
            }
            val fetched = fetchToTempResumable(
                requestFor = {
                    okhttp3.Request.Builder()
                        .url("${WataniApi.BASE_URL}$relative")
                        .build()
                },
                tempFile = tempFile
            )
            if (fetched.isFailure) {
                return@withContext Result.failure(
                    fetched.exceptionOrNull()
                        ?: Exception("تعذر تحميل الصورة — تحقق من الاتصال.")
                )
            }
            if (!ImageHeaderCheck.fileMatchesKnownFormat(tempFile)) {
                tempFile.delete()
                return@withContext Result.failure(
                    java.io.IOException("الملف المحمّل ليس صورة صالحة — حُذف ولن يُعرض.")
                )
            }
            if (!installTempFile(tempFile, targetFile)) {
                return@withContext Result.failure(
                    java.io.IOException("تعذر تثبيت الصورة على الجهاز.")
                )
            }
            Result.success(targetFile)
        }

    /** True when every image the pack's units reference is already
     * on the device as a valid image file — the offline completeness
     * check behind [prefetchConceptImages] and the unit screen's
     * local-only rendering (a listed image that is not here simply
     * does not render; the pack download is what guarantees it). */
    fun conceptImagesComplete(units: List<ConceptUnitDto>): Boolean =
        conceptImagePaths(units).all { path ->
            val file = getConceptImageFile(path)
            file.exists() && file.length() > 0 &&
                ImageHeaderCheck.fileMatchesKnownFormat(file)
        }

    /**
     * 1.2.70 IMG — the O3 bundle rule for the concepts pack: lands
     * every image the installed pack's units reference;
     * already-present images are no-op successes inside
     * [downloadConceptImage], so a retry fetches only what is
     * missing.
     *
     * 1.2.72 — rebuilt on [prefetchConceptImagesResilient]: the
     * 1.2.71 loop fetched the 236 images strictly one by one, sent
     * NO progress for the whole phase (the bar sat at the section
     * share), and aborted the entire bundle on the FIRST failure
     * — on the doctor's slow connection the completion ran past
     * an hour looking exactly like a hang. Now: per-image
     * (done, total) progress via [onImagesProgress], bounded
     * parallelism, failures collected into the outcome's
     * remaining set, and cancellation propagates (never caught
     * here). Ordinary failures never throw.
     */
    private suspend fun prefetchConceptImages(
        units: List<ConceptUnitDto>,
        onImagesProgress: (done: Int, total: Int) -> Unit = { _, _ -> }
    ): ConceptImagesOutcome = prefetchConceptImagesResilient(
        paths = conceptImagePaths(units),
        fetch = { path -> downloadConceptImage(path).isSuccess },
        onProgress = onImagesProgress
    )

    /**
     * Bundled fallback (assets/ecg_sample.json): a small sample pack so
     * the ECG course opens and teaches even before the pipeline's real
     * ecg.json is published to the manifest. Used ONLY when neither the
     * downloaded pack nor a manifest download is available — the server
     * pack always wins when present.
     */
    suspend fun getBundledEcgEnvelope(): EcgEnvelope? = withContext(Dispatchers.IO) {
        try {
            val jsonString = context.assets.open("ecg_sample.json")
                .bufferedReader(Charsets.UTF_8).use { it.readText() }
            moshi.adapter(EcgEnvelope::class.java).fromJson(jsonString)
        } catch (e: Exception) {
            null
        }
    }

    suspend fun getDdxEnvelope(): DdxEnvelope? =
        getCachedPack("ddx.json") { moshi.adapter(DdxEnvelope::class.java).fromJson(it) }

    suspend fun getReverseEnvelope(): ReverseEnvelope? =
        getCachedPack("reverse.json") { moshi.adapter(ReverseEnvelope::class.java).fromJson(it) }

    /**
     * OSCE procedures pack (build 1.2.6): the downloaded
     * "osce_procedures.json" section file from sections_cache — a BARE
     * ARRAY of procedures (see SkillsModels), parsed leniently; null
     * when the pack has not been downloaded yet (the procedures wing
     * then pulls it through the manifest + downloadSection path, like
     * the OSCE stations screen).
     */
    suspend fun getOsceProcedures(): List<ProcedureDto>? =
        // Encrypted sections_cache (phase-2 hardening): the cached
        // path still reads through the central crypto point.
        getCachedPack("osce_procedures.json") {
            val listType = com.squareup.moshi.Types.newParameterizedType(
                List::class.java, ProcedureDto::class.java
            )
            moshi.adapter<List<ProcedureDto>>(listType).fromJson(it)
        }

    /**
     * Bundled fallback (assets/osce_procedures_sample.json): one full
     * sample procedure so the procedures wing opens and teaches even
     * before the pipeline's real pack is published to the manifest.
     * Used ONLY when neither the downloaded pack nor a manifest
     * download is available — the server pack always wins when present.
     */
    suspend fun getBundledOsceProcedures(): List<ProcedureDto>? = withContext(Dispatchers.IO) {
        try {
            val jsonString = context.assets.open("osce_procedures_sample.json")
                .bufferedReader(Charsets.UTF_8).use { it.readText() }
            val listType = com.squareup.moshi.Types.newParameterizedType(
                List::class.java, ProcedureDto::class.java
            )
            moshi.adapter<List<ProcedureDto>>(listType).fromJson(jsonString)
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Dosing drills pack (build 1.2.6): the downloaded
     * "dosing_drills.json" section file from sections_cache — a BARE
     * ARRAY of drills (see SkillsModels); null when not downloaded yet
     * (the drills screen then pulls it through the manifest +
     * downloadSection path).
     */
    suspend fun getDosingDrills(): List<DosingDrillDto>? =
        // Encrypted sections_cache (phase-2 hardening): the cached
        // path still reads through the central crypto point.
        getCachedPack("dosing_drills.json") {
            val listType = com.squareup.moshi.Types.newParameterizedType(
                List::class.java, DosingDrillDto::class.java
            )
            moshi.adapter<List<DosingDrillDto>>(listType).fromJson(it)
        }

    /**
     * Bundled fallback (assets/dosing_drills_sample.json): two sample
     * drills (adult + pediatric) used ONLY when neither the downloaded
     * pack nor a manifest download is available.
     */
    suspend fun getBundledDosingDrills(): List<DosingDrillDto>? = withContext(Dispatchers.IO) {
        try {
            val jsonString = context.assets.open("dosing_drills_sample.json")
                .bufferedReader(Charsets.UTF_8).use { it.readText() }
            val listType = com.squareup.moshi.Types.newParameterizedType(
                List::class.java, DosingDrillDto::class.java
            )
            moshi.adapter<List<DosingDrillDto>>(listType).fromJson(jsonString)
        } catch (e: Exception) {
            null
        }
    }

    /**
     * «ادرس مع ميد برو» concepts pack (build 1.2.13): the downloaded
     * "concepts.json" section file from sections_cache — an envelope
     * of concept units (see ConceptsModels); null when not downloaded
     * yet (the calling screens then pull it through the manifest +
     * downloadSection path, exactly like dosing_drills.json). There
     * is deliberately NO bundled fallback: the Library section stays
     * hidden until a real pack with units exists on the device.
     */
    suspend fun getConcepts(): ConceptsEnvelope? = withContext(Dispatchers.IO) {
        try {
            // Cache (1.2.31): served only when the entry was parsed
            // from bytes with the registry's current hash for
            // concepts.json — a republished pack swaps the hash and
            // the stale parse is dropped inside get(). Without a
            // registry entry there is nothing to guard against, so
            // the pack is read fresh exactly as before.
            val registryHash = _downloadedSectionsFlow.value
                .firstOrNull { it.sectionPath == "concepts.json" }?.hash
            if (registryHash != null) {
                conceptsEnvelopeCache.get("concepts.json", registryHash)
                    ?.let { return@withContext it }
            }
            // Encrypted sections_cache (phase-2 hardening): read through
            // the central crypto point like every other section getter.
            val jsonString = readSectionText("concepts.json") ?: return@withContext null
            val parsed = moshi.adapter(ConceptsEnvelope::class.java).fromJson(jsonString)
            if (parsed != null && registryHash != null) {
                conceptsEnvelopeCache.put("concepts.json", registryHash, jsonString.length, parsed)
                // Item Z: persist the renderable summary (same
                // filters the UI applies: non-blank id for topics;
                // non-blank subject+topic for the subject count) so
                // the Library card renders instantly next launch.
                val allUnits = parsed.units.orEmpty()
                val unitCount = allUnits.count { !it.id.isNullOrBlank() }
                val subjectCount = allUnits
                    .filter { !it.subject.isNullOrBlank() && !it.topic.isNullOrBlank() }
                    .map { it.subject!!.trim() }
                    .distinct()
                    .size
                persistConceptsSummary(context, registryHash, unitCount, subjectCount)
            }
            parsed
        } catch (e: Exception) {
            null
        }
    }

    /**
     * «ادرس مع ميد برو» server status (build 1.2.17, doctor's order):
     * what the manifest currently offers for concepts.json vs what is
     * on the device — (server unit count, updateAvailable). Downloads
     * NOTHING; the Library uses it to show the explicit download card
     * (pack absent) and the «new topics» badge (pack stale) so content
     * additions stay a server-only publish the student pulls on
     * demand, never a new APK. Any failure (offline, no manifest
     * entry) returns (null, false) and the UI falls back to the
     * on-device pack alone.
     */
    suspend fun conceptsServerStatus(): Pair<Int?, Boolean> =
        conceptsServerStatusDetailed().let { it.serverCount to it.updateAvailable }

    /**
     * Detailed variant of [conceptsServerStatus] (concepts fix,
     * build 1.2.21): the old Pair could not distinguish «the server
     * was checked and offers a pack» from «the check itself failed»
     * (offline with no cached manifest, fetch error) — both came
     * back (null, false), and the Library hid the whole section in
     * the second case. [ConceptsServerStatus.known] is true ONLY
     * when a manifest (live or the cached fallback inside
     * [fetchManifest]) was actually read AND carries a concepts.json
     * entry; the UI shows the explicit «تعذّر التحقق» card whenever
     * it is false, so the section never disappears silently again.
     */
    suspend fun conceptsServerStatusDetailed(): ConceptsServerStatus =
        withContext(Dispatchers.IO) {
            try {
                val manifest = fetchManifest().getOrNull()
                    ?: return@withContext ConceptsServerStatus(known = false)
                val entry = manifest.files?.get("concepts.json")
                    ?: return@withContext ConceptsServerStatus(known = false)
                val entity = _downloadedSectionsFlow.value
                    .firstOrNull { it.sectionPath == "concepts.json" }
                ConceptsServerStatus(
                    known = true,
                    serverCount = entry.count,
                    updateAvailable = sectionNeedsRefresh(entity, entry)
                )
            } catch (e: Exception) {
                ConceptsServerStatus(known = false)
            }
        }

    /**
     * Explicit concepts-pack download/update for the Library card
     * button (build 1.2.17): resolves the current manifest entry and
     * runs the standard section download (verification included).
     * Complete only when the new pack is installed with its images.
     *
     * 1.2.70 IMG — the O3 bundle rule applied to this pack: the
     * download is NOT complete until the clinical images the pack's
     * units reference are on the device too (see
     * [prefetchConceptImages]). An image failure therefore ends
     * the result incomplete, which ConceptsPackManager publishes
     * as its decided end state and the Library card answers with
     * its retry — never silence. The section half is skipped when
     * the installed pack already matches the manifest entry
     * ([sectionNeedsRefresh]), so that retry fetches only the
     * missing images, exactly like O3's «إعادة محاولة الأشكال»
     * fetches only missing figures.
     * Progress: the section transfer owns 0..0.9, the image bundle
     * the remaining stretch.
     *
     * 1.2.72: the result is a [ConceptsPackDownloadResult], not a
     * Boolean — a partially-landed image bundle reports its exact
     * remaining count instead of collapsing into the same «false»
     * as a dead manifest. The image phase also reports (done,
     * total) per image through [onImagesProgress] and drives the
     * bar through [conceptsPackProgress], so neither the bar nor
     * the counter ever freezes for the length of the phase.
     * Cancellation propagates: the manager's cancel is real, and
     * this function never converts it into a failure result.
     */
    suspend fun downloadConceptsPack(
        onProgress: (Float) -> Unit = {},
        onImagesProgress: (done: Int, total: Int) -> Unit = { _, _ -> }
    ): ConceptsPackDownloadResult =
        withContext(Dispatchers.IO) {
            try {
                val manifest = fetchManifest().getOrNull()
                    ?: return@withContext ConceptsPackDownloadResult(false, 0)
                val entry = manifest.files?.get("concepts.json")
                    ?: return@withContext ConceptsPackDownloadResult(false, 0)
                val installed = _downloadedSectionsFlow.value
                    .firstOrNull { it.sectionPath == "concepts.json" }
                val sectionOk = if (installed != null && !sectionNeedsRefresh(installed, entry)) {
                    onProgress(CONCEPTS_SECTION_PROGRESS_SHARE)
                    true
                } else {
                    downloadSection("concepts.json", entry) { p ->
                        onProgress(p * CONCEPTS_SECTION_PROGRESS_SHARE)
                    }.isSuccess
                }
                if (!sectionOk) return@withContext ConceptsPackDownloadResult(false, 0)
                // Item Z: warm the process-wide parse cache and
                // persist the renderable summary NOW, so the card
                // the student returns to is already instant.
                val envelope = try { getConcepts() } catch (_: Exception) { null }
                    ?: return@withContext ConceptsPackDownloadResult(false, 0)
                val outcome = prefetchConceptImages(envelope.units.orEmpty()) { done, total ->
                    onImagesProgress(done, total)
                    onProgress(
                        conceptsPackProgress(CONCEPTS_SECTION_PROGRESS_SHARE, done, total)
                    )
                }
                if (outcome.complete) onProgress(1f)
                ConceptsPackDownloadResult(outcome.complete, outcome.remaining)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ConceptsPackDownloadResult(false, 0)
            }
        }

    /** The question-id index for the CURRENT downloaded set,
     * rebuilt only when the registry fingerprint moved (1.2.31).
     * Ids are collected topics-first then sessions, per envelope in
     * registry order — the old linear scan's exact first-hit order,
     * so an id living in two places resolves to the same record it
     * always did. Building parses each envelope once through
     * [getSubjectEnvelope], which caches the parse for later. */
    private suspend fun questionIndex(): Map<String, String> {
        val fingerprint = _downloadedSectionsFlow.value
            .joinToString(";") { "${it.sectionPath}|${it.hash}" }
        val cached = questionIdIndex
        if (cached != null && questionIdIndexFingerprint == fingerprint) return cached
        val entries = mutableListOf<Pair<String, List<String>>>()
        for (entity in _downloadedSectionsFlow.value) {
            val path = entity.sectionPath
            // Only subject-envelope families can hold bank
            // questions; the pack files (cases.json, ecg.json, …)
            // parse to empty envelopes and are skipped by shape.
            if (!path.contains('/')) continue
            val envelope = getSubjectEnvelope(path) ?: continue
            val ids = mutableListOf<String>()
            for (topic in envelope.topics.orEmpty()) {
                for (q in topic.questions.orEmpty()) {
                    q.id?.trim()?.takeIf { it.isNotEmpty() }?.let { ids.add(it) }
                }
            }
            for (session in envelope.sessions.orEmpty()) {
                for (q in session.questions.orEmpty()) {
                    q.id?.trim()?.takeIf { it.isNotEmpty() }?.let { ids.add(it) }
                }
            }
            entries.add(path to ids)
        }
        val built = buildQuestionIdIndex(entries)
        questionIdIndex = built
        questionIdIndexFingerprint = fingerprint
        return built
    }

    /**
     * Finds bank questions by their ids across the DOWNLOADED
     * subject envelopes (topics and sessions), for the concepts
     * self-test «افتح السؤال في البنك» button. Returns, per found
     * id, the question plus a display title (its topic/session
     * name, else the envelope's subject name); ids not on the
     * device are simply absent — the caller then hides the button
     * entirely. Restricted-envelope lease rules apply through
     * [getSubjectEnvelope] itself.
     *
     * Build 1.2.31: resolution goes through the question-id index —
     * after its one build, a lookup loads only the envelope(s)
     * actually holding the wanted ids (normally already cached),
     * instead of rescanning every shard per question.
     */
    suspend fun findQuestionsByIds(
        qids: Collection<String>
    ): Map<String, Pair<QuestionDto, String>> = withContext(Dispatchers.IO) {
        val wanted = qids.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (wanted.isEmpty()) return@withContext emptyMap()
        val index = questionIndex()
        val result = mutableMapOf<String, Pair<QuestionDto, String>>()
        val byPath = wanted.groupBy { index[it] }
        for ((path, ids) in byPath) {
            if (path == null) continue
            val envelope = getSubjectEnvelope(path) ?: continue
            val idSet = ids.toSet()
            for (topic in envelope.topics.orEmpty()) {
                for (q in topic.questions.orEmpty()) {
                    val id = q.id?.trim()
                    if (id != null && id in idSet && id !in result) {
                        result[id] = q to (topic.name ?: envelope.subjectName ?: "")
                    }
                }
            }
            for (session in envelope.sessions.orEmpty()) {
                for (q in session.questions.orEmpty()) {
                    val id = q.id?.trim()
                    if (id != null && id in idSet && id !in result) {
                        result[id] = q to (session.name ?: envelope.subjectName ?: "")
                    }
                }
            }
        }
        result
    }

    /** Single-id convenience over [findQuestionsByIds] — same
     * record, same title, same null-when-absent contract as the
     * pre-1.2.31 linear scan. */
    suspend fun findQuestionById(qid: String): Pair<QuestionDto, String>? =
        findQuestionsByIds(listOf(qid))[qid.trim()]

    suspend fun getAuscultationArEnvelope(): AuscultationArEnvelope? = getCachedPack("auscultation_ar.json") {
        moshi.adapter(AuscultationArEnvelope::class.java).fromJson(it)
    }

    suspend fun downloadAuscultationAr(): Result<AuscultationArEnvelope> = withContext(Dispatchers.IO) {
        val file = getSectionFile("auscultation_ar.json")
        val tempFile = File(file.parentFile, "${file.name}.tmp")
        // D4: resumable fetch under the unified policy — the partial
        // survives network failures and resumes by Range; it is
        // deleted only when the downloaded content fails validation
        // below. The overlay's absence stays fully silent exactly as
        // before (any failure is the internal "no overlay" signal).
        val fetched = fetchToTempResumable(
            requestFor = {
                okhttp3.Request.Builder()
                    .url("${WataniApi.BASE_URL}auscultation_ar.json")
                    .build()
            },
            tempFile = tempFile
        )
        if (fetched.isFailure) {
            return@withContext Result.failure(
                fetched.exceptionOrNull()
                    ?: Exception("auscultation_ar unavailable")
            )
        }
        val parsed = try {
            val jsonString = tempFile.readText(Charsets.UTF_8)
            moshi.adapter(AuscultationArEnvelope::class.java).fromJson(jsonString)
        } catch (e: Exception) {
            null
        }
        val clips = parsed?.clips
        if (parsed == null || clips.isNullOrEmpty() || parsed.count != clips.size) {
            // Verification failure: the partial can never become
            // valid — this is the one case that deletes it.
            if (tempFile.exists()) tempFile.delete()
            return@withContext Result.failure(Exception("محتوى ملف الوصف العربي غير مطابق"))
        }
        // Phase-2 hardening: validated plaintext is stored
        // encrypted through the central section write point.
        val jsonString = tempFile.readText(Charsets.UTF_8)
        if (!writeSectionText("auscultation_ar.json", jsonString)) {
            if (tempFile.exists()) tempFile.delete()
            return@withContext Result.failure(Exception("تعذر حفظ ملف الوصف العربي"))
        }
        if (tempFile.exists()) tempFile.delete()
        Result.success(parsed)
    }

    fun getAuscultationClipFile(fileName: String): File {
        val dir = File(context.filesDir, "auscultation_clips")
        if (!dir.exists()) dir.mkdirs()
        return File(dir, fileName.replace('/', '_'))
    }

    suspend fun downloadAuscultationClip(fileName: String, expectedSize: Long = 0L, onProgress: (Float) -> Unit = {}): Result<File> = withContext(Dispatchers.IO) {
        val targetFile = getAuscultationClipFile(fileName)
        val tempFile = File(targetFile.parentFile, "${targetFile.name}.tmp")
        if (targetFile.exists() && targetFile.length() > 0 && (expectedSize <= 0 || targetFile.length() == expectedSize)) {
            return@withContext Result.success(targetFile)
        }
        val fileUrl = "${WataniApi.BASE_URL}$fileName"
        // 1.2.72 D4: the clip fetch rides the unified resumable
        // path (was: a single hand-rolled attempt whose every
        // failure path deleted the temp, so a drop at 90% meant
        // restarting the clip from zero). Bounded retries, Range
        // resume from the kept partial, and a temp that already
        // holds the whole clip installs with no refetch. The
        // partial is KEPT on failure — only the size verification
        // below may delete it (the fetchToTempResumable contract).
        // The 1.2.70 D3 rule is untouched: the working target copy
        // is never deleted by a failed update; it is replaced
        // only after the new temp is complete and size-verified.
        val fetched = fetchToTempResumable(
            requestFor = { okhttp3.Request.Builder().url(fileUrl).build() },
            tempFile = tempFile,
            expectedSize = expectedSize,
            onProgress = onProgress
        )
        if (fetched.isFailure) {
            return@withContext Result.failure(
                Exception(
                    "تعذر تحميل الصوت — تحقق من الاتصال وحاول مجددًا.",
                    fetched.exceptionOrNull()
                )
            )
        }
        if (expectedSize > 0 && tempFile.length() != expectedSize) {
            // Verification failure: the partial can never become
            // valid — this is the one case that deletes it.
            if (tempFile.exists()) tempFile.delete()
            return@withContext Result.failure(Exception("حجم الملف غير مطابق للمتوقع"))
        }
        if (tempFile.exists()) {
            if (targetFile.exists()) targetFile.delete()
            tempFile.renameTo(targetFile)
        }
        Result.success(targetFile)
    }

    // ---------------- Library (library.json + books/videos) ----------------

    private val libraryAdapter get() = moshi.adapter(LibraryEnvelope::class.java)

    suspend fun getLibraryEnvelope(): LibraryEnvelope? {
        // 1.2.70 B1: the former lease gate on this restricted file is
        // removed with the lease itself — the cached copy is served
        // offline without any time limit.
        // Books never surface in-app (see LibraryEnvelope.videosOnly):
        // the raw parse is what the 1.2.48 pack cache holds, and the
        // videosOnly projection is applied per call as before.
        return getCachedPack("library.json") { libraryAdapter.fromJson(it) }?.videosOnly()
    }

    suspend fun fetchLibrary(retries: Int = 3): Result<LibraryEnvelope?> = withContext(Dispatchers.IO) {
        // Cache audit fix F3 (1.2.45): freshness short-circuit —
        // before this, EVERY library entry re-downloaded the whole
        // index even when the copy on disk was already the
        // manifest's current one. The stored copy's hash (computed
        // from its own bytes with the family algorithm) is compared
        // with the manifest entry through the same TTL snapshot the
        // refresh checks use; a match serves the disk copy with no
        // download at all. Any doubt (no snapshot, no stored copy,
        // no declared hash) falls through to the full fetch below.
        val snapshotEntry = fetchManifestForRefresh()?.files?.get("library.json")
        if (snapshotEntry != null) {
            val storedText = readSectionText("library.json")
            val storedHash = storedText?.let {
                SectionVerification.manifestHashHex("library.json", it.toByteArray(Charsets.UTF_8))
            }
            if (storedHash != null &&
                storedHash.equals(snapshotEntry.hash?.trim().orEmpty(), ignoreCase = true)
            ) {
                getLibraryEnvelope()?.let { return@withContext Result.success(it) }
            }
        }
        // library.json is a restricted path (contract): via the Worker
        // gateway with the activation token. Null = not activated.
        val libraryRequest = WorkerActivationApi.contentRequest(context, "library.json")
            ?: return@withContext Result.failure(Exception("المكتبة تحتاج كود تفعيل — فعّل حسابك أولاً."))
        var lastError: Exception? = null
        for (attempt in 1..retries) {
            try {
                // D8/M7: the response lives under use{} — every exit
                // of this attempt (404, auth failure, HTTP failure,
                // empty body, parse/store failure, success) closes it.
                var retryImmediately = false
                val attemptResult: Result<LibraryEnvelope?>? =
                    client.newCall(libraryRequest).execute().use { resp ->
                        when {
                            resp.code == 404 -> Result.success(null)
                            resp.code == 401 || resp.code == 403 ->
                                // M3: revoked activation — no retry, no
                                // cached fallback, prompt event fires
                                // from the gateway path.
                                Result.failure(gatewayAuthFailure(context))
                            !resp.isSuccessful -> {
                                lastError = Exception("فشل جلب المكتبة — تأكد من اتصال الإنترنت.")
                                null
                            }
                            else -> {
                                val body = resp.body
                                if (body == null) {
                                    lastError = Exception("استجابة فارغة من الخادم.")
                                    retryImmediately = true
                                    null
                                } else {
                                    // D5: the index streams to a temp
                                    // file and is parsed from it, then
                                    // stored ENCRYPTED by streaming
                                    // from that same file.
                                    val libraryTemp = File(context.cacheDir, "library_fetch.tmp")
                                    body.byteStream().use { input ->
                                        java.io.FileOutputStream(libraryTemp).use { out ->
                                            input.copyTo(out)
                                        }
                                    }
                                    val parsed = libraryTemp.inputStream().use { input ->
                                        libraryAdapter.fromJson(okio.Buffer().readFrom(input))
                                    } ?: throw Exception("ملف المكتبة غير صالح")
                                    // Phase-2 hardening: verified
                                    // (parsed) above, then stored
                                    // ENCRYPTED through the central
                                    // write point. F-07 spirit: a failed
                                    // save surfaces as a failure, never
                                    // as success; the old copy stays.
                                    if (!writeSectionFile("library.json", libraryTemp)) {
                                        throw Exception("تعذر حفظ ملف المكتبة على الجهاز")
                                    }
                                    libraryTemp.delete()
                                    WorkerActivationApi.noteServerVerified(context)
                                    // Books never surface in-app; the
                                    // stored copy stays complete — only
                                    // the returned envelope is filtered.
                                    Result.success(parsed.videosOnly())
                                }
                            }
                        }
                    }
                if (attemptResult != null) return@withContext attemptResult
                if (retryImmediately) continue
                if (attempt < retries) {
                    // 1.2.70 M9: delay() — fetchLibrary is a
                    // coroutine; Thread.sleep blocked the IO thread
                    // and ignored cancellation.
                    delay(700L * attempt)
                    continue
                }
                break
            } catch (e: Exception) {
                lastError = e
                if (attempt < retries) delay(700L * attempt) // 1.2.70 M9: was Thread.sleep
            }
        }
        // Offline fallback: if we have a cached copy, serve it rather than failing.
        val cached = getLibraryEnvelope()
        if (cached != null) return@withContext Result.success(cached)
        Result.failure(Exception("تعذر تحميل المكتبة — تحقق من الاتصال وحاول مجددًا.", lastError))
    }

    fun getLibraryFile(item: LibraryItem): File {
        val dir = File(context.filesDir, "library_files_plain")
        if (!dir.exists()) dir.mkdirs()
        val rawName = item.id ?: item.fileUrl?.substringAfterLast('/') ?: "item"
        val safe = rawName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val ext = item.fileUrl?.substringAfterLast('.', "")?.takeIf { it.length in 1..5 && it.none { c -> !c.isLetterOrDigit() } }
        val name = if (ext != null && !safe.endsWith(".$ext")) "$safe.$ext" else safe
        return File(dir, name)
    }

    /** Plain side-car SRT file for a video, next to its plain file.
     * Paired strictly by the same item (same base name), never by guesswork:
     * the SRT belongs to this item's id/file only. Stored in the app's
     * private filesDir (not external storage) and deleted with the item.
     * LEGACY layout for HLS items (pre-phase-3): new HLS downloads keep
     * the SRT encrypted inside the encrypted tree (see
     * [getLibraryEncryptedSubtitleFile]); this path remains for the
     * non-HLS flow and for migration/deletion of legacy copies. */
    fun getLibrarySubtitleFile(item: LibraryItem): File {
        val plain = getLibraryFile(item)
        return File(plain.parentFile, "${plain.nameWithoutExtension}.srt")
    }

    private fun libraryItemSafeName(item: LibraryItem): String {
        val rawName = item.id ?: item.fileUrl?.substringAfterLast('/')?.substringBefore('?') ?: "item"
        return rawName.replace(Regex("[^A-Za-z0-9._-]"), "_")
    }

    /** Encrypted SRT side-car of an HLS item, inside its encrypted tree:
     * same file name as the legacy plain side-car, but the CONTENT is in
     * [sy.medpro.watani.security.ContentEncryption] format (phase-3 task
     * decision: SRT side-cars are encrypted too, closing the documented
     * U3 gap for HLS items). */
    fun getLibraryEncryptedSubtitleFile(item: LibraryItem): File =
        File(getLibraryHlsEncDir(item), "${libraryItemSafeName(item)}.srt")

    /** Cache temp the encrypted SRT is decrypted into at presentation
     * time only. Name carries the legacy `decrypt_temp_` prefix, so the
     * app-close sweep (TempDecryptedFiles) collects it even after a
     * process kill; [closeLibraryItem] deletes it deterministically. */
    private fun getLibrarySubtitleTempFile(item: LibraryItem): File {
        val file = File(context.cacheDir, "decrypt_temp_${libraryItemSafeName(item)}_srt.srt")
        sy.medpro.watani.ui.security.TempDecryptedFiles.track(file)
        return file
    }

    fun getLibrarySubtitleFileIfExists(item: LibraryItem): File? {
        if (isHlsItem(item)) {
            val enc = getLibraryEncryptedSubtitleFile(item)
            if (enc.exists()) {
                // Decrypted ONLY when presented to the player (§4.2
                // principle, same as the playlists): a small text file
                // in cacheDir, never a plaintext copy in filesDir.
                val bytes = sy.medpro.watani.security.ContentEncryption
                    .decryptFileToBytes(enc) ?: return null
                val temp = getLibrarySubtitleTempFile(item)
                return try {
                    temp.writeBytes(bytes)
                    temp
                } catch (_: Exception) {
                    null
                }
            }
        }
        val f = getLibrarySubtitleFile(item)
        return if (f.exists()) f else null
    }

    /** HLS items: fileUrl ends with .m3u8. The offline copy is the whole
     * playlist tree (master + variants + segments) in one directory, so a
     * local master playlist plays offline with its relative segments. */
    fun isHlsItem(item: LibraryItem): Boolean =
        item.fileUrl?.substringBefore('?')?.endsWith(".m3u8", ignoreCase = true) == true

    /** LEGACY plain HLS tree dir (pre-phase-3 downloads). Kept only so
     * migration and deletion can find old trees; nothing new is written
     * here for HLS items. */
    fun getLibraryHlsDir(item: LibraryItem): File {
        val dir = File(context.filesDir, "library_files_plain")
        if (!dir.exists()) dir.mkdirs()
        return File(dir, libraryItemSafeName(item))
    }

    fun getLibraryHlsMasterFile(item: LibraryItem): File {
        val name = item.fileUrl?.substringAfterLast('/')?.substringBefore('?')?.takeIf { it.isNotBlank() } ?: "master.m3u8"
        return File(getLibraryHlsDir(item), name)
    }

    /** Phase-3 (§4.2): the encrypted HLS tree root for an item —
     * `filesDir/library_hls_enc/<itemId>/`, same relative file names as
     * the origin tree, every file's content in ContentEncryption format,
     * plus a small `hls_meta.json` (names + PLAINTEXT sizes) that is the
     * integrity basis replacing the old whole-tree byte-sum check. */
    fun getLibraryHlsEncDir(item: LibraryItem): File {
        val root = File(context.filesDir, "library_hls_enc")
        if (!root.exists()) root.mkdirs()
        return File(root, libraryItemSafeName(item))
    }

    fun getLibraryHlsEncMasterFile(item: LibraryItem): File {
        val name = item.fileUrl?.substringAfterLast('/')?.substringBefore('?')?.takeIf { it.isNotBlank() } ?: "master.m3u8"
        return File(getLibraryHlsEncDir(item), name)
    }

    private fun hlsMetaFile(dir: File): File = File(dir, "hls_meta.json")

    /** Reads `hls_meta.json`: file name -> plaintext size. Null when the
     * meta file is missing or unparseable (tree treated as absent). */
    private fun readHlsMeta(dir: File): Map<String, Long>? {
        val meta = hlsMetaFile(dir)
        if (!meta.exists()) return null
        return try {
            val filesJson = org.json.JSONObject(meta.readText(Charsets.UTF_8))
                .getJSONObject("files")
            val out = mutableMapOf<String, Long>()
            val keys = filesJson.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                out[k] = filesJson.getLong(k)
            }
            out
        } catch (_: Exception) {
            null
        }
    }

    private fun writeHlsMeta(dir: File, files: Map<String, Long>): Boolean {
        return try {
            val filesJson = org.json.JSONObject()
            var total = 0L
            for ((name, size) in files) {
                filesJson.put(name, size)
                total += size
            }
            val root = org.json.JSONObject()
                .put("plainTotal", total)
                .put("files", filesJson)
            hlsMetaFile(dir).writeText(root.toString())
            true
        } catch (_: Exception) {
            false
        }
    }

    /** §4.3 downloaded check for the encrypted tree: meta present, the
     * master listed, and every listed file present at exactly
     * plaintext size + 28 (12-byte IV + 16-byte GCM tag). A segment that
     * fails the GCM tag later, at open, fails playback explicitly and
     * the tree is purged there — the same level the book flow uses
     * (size at rest, header/tag verified at open). */
    fun isHlsEncTreeValid(item: LibraryItem): Boolean {
        val dir = getLibraryHlsEncDir(item)
        if (!dir.exists()) return false
        val meta = readHlsMeta(dir) ?: return false
        val masterName = getLibraryHlsEncMasterFile(item).name
        if (!meta.containsKey(masterName)) return false
        return meta.all { (name, plainSize) ->
            val f = File(dir, name)
            f.exists() && f.length() == plainSize + 28L
        }
    }

    private fun hlsDirTotalBytes(dir: File): Long =
        if (!dir.exists()) 0L else dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    fun isHlsItemDownloaded(item: LibraryItem): Boolean {
        if (isHlsEncTreeValid(item)) return true
        // Legacy plain tree, still downloadable-looking until the
        // scheduled migration (§4.4) re-encrypts or invalidates it.
        val dir = getLibraryHlsDir(item)
        if (!dir.exists() || !getLibraryHlsMasterFile(item).exists()) return false
        val expected = item.size ?: 0L
        return expected <= 0L || hlsDirTotalBytes(dir) == expected
    }

    /**
     * Phase-3 §4.4 migration of ONE legacy plain HLS tree, modelled on
     * [migrateAnyPlainLibraryFile]: the plain tree is first verified
     * complete by the old rule (whole-tree byte sum == item.size), then
     * re-encrypted file by file into a temp dir, the meta is written,
     * the temp dir is renamed into place atomically, the plain SRT
     * side-car is encrypted into the tree, and only then is the plain
     * tree deleted. On ANY failure both copies are dropped and the item
     * shows as not downloaded (§4.4) — never a half-encrypted tree.
     * Runs on IO (called from LibraryViewModel.loadLibrary and lazily
     * from [openLibraryItem]); NEVER from a UI state check.
     */
    fun migratePlainHlsTree(item: LibraryItem): Boolean {
        if (!isHlsItem(item)) return false
        val plainDir = getLibraryHlsDir(item)
        val plainSrt = getLibrarySubtitleFile(item)
        if (isHlsEncTreeValid(item)) {
            // Already migrated earlier; drop any plain leftover.
            if (plainDir.exists()) plainDir.deleteRecursively()
            if (plainSrt.exists()) plainSrt.delete()
            return true
        }
        if (!plainDir.exists() || !getLibraryHlsMasterFile(item).exists()) return false
        val expected = item.size ?: 0L
        if (expected > 0 && hlsDirTotalBytes(plainDir) != expected) {
            // Incomplete/corrupt legacy tree: §4.4 — invalidate, do not bless.
            plainDir.deleteRecursively()
            if (plainSrt.exists()) plainSrt.delete()
            return false
        }
        val encDir = getLibraryHlsEncDir(item)
        val tmpDir = File(encDir.parentFile, encDir.name + ".migtmp")
        fun failMigration(): Boolean {
            tmpDir.deleteRecursively()
            encDir.deleteRecursively()
            plainDir.deleteRecursively()
            if (plainSrt.exists()) plainSrt.delete()
            return false
        }
        try {
            if (tmpDir.exists()) tmpDir.deleteRecursively()
            tmpDir.mkdirs()
            val meta = mutableMapOf<String, Long>()
            val plainFiles = plainDir.walkTopDown().filter { it.isFile }.toList()
            for (plainFile in plainFiles) {
                val target = File(tmpDir, plainFile.name)
                if (!sy.medpro.watani.security.ContentEncryption
                        .encryptFile(context, plainFile, target)
                ) return failMigration()
                meta[plainFile.name] = plainFile.length()
            }
            if (plainSrt.exists()) {
                val srtTarget = File(tmpDir, plainSrt.name)
                if (!sy.medpro.watani.security.ContentEncryption
                        .encryptFile(context, plainSrt, srtTarget)
                ) return failMigration()
            }
            if (!writeHlsMeta(tmpDir, meta)) return failMigration()
            if (encDir.exists()) encDir.deleteRecursively()
            if (!tmpDir.renameTo(encDir)) return failMigration()
        } catch (_: Exception) {
            return failMigration()
        }
        plainDir.deleteRecursively()
        if (plainSrt.exists()) plainSrt.delete()
        return isHlsEncTreeValid(item)
    }

    /** Scheduled §4.4 migration sweep for every HLS item in the index.
     * Called once from LibraryViewModel.loadLibrary on IO — heavy disk
     * work that must never run inside a UI downloaded-state check. */
    suspend fun migratePlainHlsTrees(items: List<LibraryItem>) = withContext(Dispatchers.IO) {
        for (item in items) {
            try {
                migratePlainHlsTree(item)
            } catch (_: Exception) {
                // One bad tree must not stop the rest of the sweep.
            }
        }
    }

    /**
     * Downloads an HLS tree (master + variant playlists + all
     * segments) via [HlsTreeDownloader] — 1.2.68 resume fix (see
     * library-video-diagnosis-2026-12-02): completed segments are
     * KEPT in the temp tree between attempts and skipped on the
     * next one, each segment retries on its own with backoff, and
     * the whole download runs under the shared
     * [SectionDownloadRetryPolicy] — the pre-1.2.68 flow deleted
     * the temp tree on any single segment failure, so a large
     * video could never finish on a flaky connection. Files land
     * encrypted (Phase-3 §4.2) exactly as before; on success the
     * finished tree + `hls_meta.json` are renamed into
     * `library_hls_enc/<itemId>/` atomically, so a half-encrypted
     * tree never appears as downloaded.
     */
    private suspend fun downloadHlsItem(
        item: LibraryItem,
        onProgress: (Float) -> Unit
    ): LibraryDownloadResult {
        val url = item.fileUrl
            ?: return LibraryDownloadResult.fail("رابط الملف غير متوفر في محتوى المكتبة")
        if (isHlsEncTreeValid(item)) {
            return LibraryDownloadResult.ok(getLibraryHlsEncMasterFile(item))
        }
        // A legacy plain tree still on disk: migrate it instead of
        // re-downloading (§4.4); a failed migration invalidates it
        // and the fresh download below proceeds from zero.
        if (getLibraryHlsDir(item).exists()) {
            migratePlainHlsTree(item)
            if (isHlsEncTreeValid(item)) {
                return LibraryDownloadResult.ok(getLibraryHlsEncMasterFile(item))
            }
        }
        val encDir = getLibraryHlsEncDir(item)
        if (encDir.exists()) encDir.deleteRecursively()
        // NOTE: the temp tree is deliberately NOT deleted here —
        // it carries the resume record across attempts (the
        // downloader itself wipes it only on a terminal failure
        // or when its record belongs to another item version).
        val tmpDir = File(encDir.parentFile, encDir.name + ".dltmp")
        val downloader = HlsTreeDownloader(
            fetchText = { targetUrl -> hlsFetchText(targetUrl) },
            fetchSegment = { targetUrl, partFile ->
                hlsFetchSegment(targetUrl, partFile)
            },
            encryptFile = { plain, target ->
                sy.medpro.watani.security.ContentEncryption
                    .encryptFile(context, plain, target)
            },
            encryptBytes = { bytes, target ->
                sy.medpro.watani.security.ContentEncryption
                    .encryptBytesToFile(bytes, target)
            },
            sleepMs = { ms -> Thread.sleep(ms) }
        )
        val result = downloader.download(tmpDir, url, item.size ?: 0L, onProgress)
        return when (result) {
            is HlsTreeDownloader.Result.Done -> {
                if (!writeHlsMeta(tmpDir, result.meta)) {
                    LibraryDownloadResult.fail("تعذر حفظ ملف المكتبة على الجهاز")
                } else if (!tmpDir.renameTo(encDir)) {
                    LibraryDownloadResult.fail("تعذر حفظ الملف على الجهاز")
                } else {
                    downloadLibrarySubtitle(item)
                    onProgress(1f)
                    LibraryDownloadResult.ok(getLibraryHlsEncMasterFile(item))
                }
            }
            is HlsTreeDownloader.Result.Failed ->
                LibraryDownloadResult.fail(result.message)
        }
    }

    /** Production playlist fetch for [HlsTreeDownloader]: one
     * gateway-checked request, its outcome classified for the
     * downloader's retry policy (401/403 = an activation decision,
     * never network weather). */
    // The two request guards (bad URL / needs code) plus the
    // transport result are three distinct exits by design.
    @Suppress("ReturnCount")
    private fun hlsFetchText(targetUrl: String): HlsTextFetch {
        val request = try {
            WorkerActivationApi.contentRequestForUrl(context, targetUrl)
        } catch (_: IllegalArgumentException) {
            return HlsTextFetch.Fail(HlsFailKind.INVALID_URL)
        } ?: return HlsTextFetch.Fail(HlsFailKind.NEEDS_CODE)
        return try {
            client.newCall(request).execute().use { resp -> hlsTextFromResponse(resp) }
        } catch (_: Exception) {
            HlsTextFetch.Fail(HlsFailKind.RETRYABLE)
        }
    }

    /** Classifies one playlist response for the downloader. */
    private fun hlsTextFromResponse(resp: Response): HlsTextFetch {
        val text = if (resp.isSuccessful) resp.body?.string() else null
        return when {
            resp.code == 401 || resp.code == 403 -> {
                WorkerActivationApi.notifyActivationLost(context)
                HlsTextFetch.Fail(HlsFailKind.AUTH)
            }
            text != null -> HlsTextFetch.Ok(text)
            else -> HlsTextFetch.Fail(HlsFailKind.RETRYABLE)
        }
    }

    /** Production segment fetch for [HlsTreeDownloader]: streams
     * the body into the caller's transient `.part` file; the
     * downloader encrypts it into the tree and deletes the part. */
    @Suppress("ReturnCount")
    private fun hlsFetchSegment(targetUrl: String, partFile: File): HlsFailKind? {
        val request = try {
            WorkerActivationApi.contentRequestForUrl(context, targetUrl)
        } catch (_: IllegalArgumentException) {
            return HlsFailKind.INVALID_URL
        } ?: return HlsFailKind.NEEDS_CODE
        return try {
            client.newCall(request).execute().use { resp ->
                hlsSegmentFromResponse(resp, partFile)
            }
        } catch (_: Exception) {
            partFile.delete()
            HlsFailKind.RETRYABLE
        }
    }

    /** Classifies one segment response; on success the body is
     * streamed into [partFile] and null is returned. */
    private fun hlsSegmentFromResponse(resp: Response, partFile: File): HlsFailKind? {
        val body = if (resp.isSuccessful) resp.body else null
        return when {
            resp.code == 401 || resp.code == 403 -> {
                WorkerActivationApi.notifyActivationLost(context)
                HlsFailKind.AUTH
            }
            body == null -> HlsFailKind.RETRYABLE
            else -> {
                partFile.parentFile?.mkdirs()
                body.byteStream().use { input ->
                    java.io.FileOutputStream(partFile).use { output ->
                        input.copyTo(output)
                    }
                }
                null
            }
        }
    }

    /** Best-effort download of the item's SRT side-car. Never fails the
     * video download: a missing SRT only means subtitles are unavailable
     * for that video until the next download attempt.
     *
     * M10: subtitles go through the same switch point
     * ([WorkerActivationApi.contentRequestForUrl]), never a raw link —
     * so a restricted subtitle URL is gateway-checked like any other
     * restricted file, and a malformed (double-encoded) URL is rejected
     * instead of fetched. */
    private fun downloadLibrarySubtitle(item: LibraryItem) {
        val url = item.subtitleUrl?.takeIf { it.isNotBlank() } ?: return
        try {
            val request = try {
                WorkerActivationApi.contentRequestForUrl(context, url)
            } catch (_: IllegalArgumentException) {
                return
            } ?: return
            if (isHlsItem(item)) {
                // Phase-3: an HLS item's SRT is stored ENCRYPTED inside
                // its encrypted tree. It is fetched to a transient temp,
                // encrypted into place, and the temp is deleted — no
                // plaintext SRT persists in filesDir.
                val target = getLibraryEncryptedSubtitleFile(item)
                target.parentFile?.mkdirs()
                val tmp = java.io.File(target.parentFile, "${target.name}.tmp")
                client.newCall(request).execute().use { resp ->
                    if (!resp.isSuccessful) return
                    val body = resp.body ?: return
                    body.byteStream().use { input ->
                        java.io.FileOutputStream(tmp).use { output -> input.copyTo(output) }
                    }
                    sy.medpro.watani.security.ContentEncryption
                        .encryptFile(context, tmp, target)
                    tmp.delete()
                }
                return
            }
            val target = getLibrarySubtitleFile(item)
            // Detector fix (b9): write to a temp file and rename — a
            // direct write interrupted mid-stream left a partial SRT
            // that later counted as "existing".
            val tmp = java.io.File(target.parentFile, "${target.name}.tmp")
            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return
                val body = resp.body ?: return
                body.byteStream().use { input ->
                    java.io.FileOutputStream(tmp).use { output -> input.copyTo(output) }
                }
                tmp.renameTo(target)
            }
        } catch (_: Exception) {
            // SRT download failure is non-fatal by design.
        }
    }

    fun getLibraryEncryptedFile(item: LibraryItem): File {
        val dir = sy.medpro.watani.security.ContentEncryption.getEncryptedDir(context)
        val rawName = item.id ?: item.fileUrl?.substringAfterLast('/') ?: "item"
        val safe = rawName.replace(Regex("[^A-Za-z0-9._-]"), "_").replace(".", "_")
        return File(dir, "$safe.enc")
    }

    private fun getLibraryTempFile(target: File): File = File(target.parentFile, "${target.name}.part")

    private fun isItemDownloadedAndEncrypted(item: LibraryItem): Boolean {
        val encFile = getLibraryEncryptedFile(item)
        if (!encFile.exists()) return false
        // Encrypted-aware existence check: length >= 28 (12 IV + 16 tag)
        // and matches plaintext size + 28 when plaintext size is declared.
        // Hash check is not valid for ciphertext (integrity was verified on plaintext before encryption at download).
        val len = encFile.length()
        if (len < 28) return false
        val expectedSize = item.size ?: 0L
        if (expectedSize > 0 && len != expectedSize + 28) return false
        return true
    }

    private fun migrateAnyPlainLibraryFile(item: LibraryItem): Boolean {
        val plainFile = getLibraryFile(item)
        if (!plainFile.exists()) return false
        // Never bless a stale/corrupt plain copy: an unverified plain file
        // becomes "downloaded but broken" after migration. Drop it so the
        // user re-downloads a clean copy instead of being stuck.
        if (verifyLibraryFile(plainFile, item) != null) {
            plainFile.delete()
            return false
        }
        if (isPdfItem(item) && !hasPdfHeader(plainFile)) {
            plainFile.delete()
            return false
        }
        val encryptedFile = getLibraryEncryptedFile(item)
        return sy.medpro.watani.security.ContentEncryption.encryptFile(context, plainFile, encryptedFile).also {
            if (it) plainFile.delete()
        }
    }

    private fun expectedHashFormat(hash: String?): String? {
        if (hash.isNullOrBlank()) return null
        val h = hash.trim().lowercase()
        return when {
            h.matches(Regex("^[a-f0-9]{64}$")) -> "sha256"
            h.matches(Regex("^[a-f0-9]{40}$")) -> "sha1"
            h.matches(Regex("^[a-f0-9]{32}$")) -> "md5"
            else -> null
        }
    }

    private fun hashFile(file: File, algo: String): String {
        val digest = java.security.MessageDigest.getInstance(algo)
        file.inputStream().use { input ->
            val buf = ByteArray(8192)
            var read: Int
            while (input.read(buf).also { read = it } != -1) digest.update(buf, 0, read)
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /** Verifies an existing file against library.json. Returns null when verified, otherwise a reason. */
    private fun verifyLibraryFile(file: File, item: LibraryItem): String? {
        if (!file.exists()) return "الملف غير موجود"
        val expectedSize = item.size ?: 0L
        if (expectedSize > 0 && file.length() != expectedSize) return "حجم الملف غير مطابق"
        val algo = expectedHashFormat(item.hash)
        if (algo != null) {
            val actual = hashFile(file, algo)
            if (!actual.equals(item.hash!!.trim(), ignoreCase = true)) return "بصمة الملف غير مطابقة"
        }
        return null
    }

    /** A downloaded book must start with the PDF magic. Gateway/error
     * bytes that happen to match the declared size must never be blessed
     * as a downloaded book — they only surface later as a corrupt open. */
    private fun hasPdfHeader(file: File): Boolean {
        if (!file.exists() || file.length() < 5) return false
        return try {
            val head = ByteArray(5)
            java.io.FileInputStream(file).use { it.read(head) == 5 } && head.decodeToString() == "%PDF-"
        } catch (_: Exception) {
            false
        }
    }

    private fun isPdfItem(item: LibraryItem): Boolean =
        item.fileUrl?.substringBefore('?')?.endsWith(".pdf", ignoreCase = true) == true

    fun hashVerificationFor(item: LibraryItem): HashVerification {
        if (item.hash.isNullOrBlank()) return HashVerification.SIZE_ONLY
        return if (expectedHashFormat(item.hash) != null) HashVerification.VERIFIED else HashVerification.UNKNOWN_FORMAT
    }

    fun isLibraryItemDownloaded(item: LibraryItem): Boolean {
        if (isHlsItem(item)) return isHlsItemDownloaded(item)
        if (isItemDownloadedAndEncrypted(item)) return true
        // Migration succeeds → returns encrypted state result directly
        if (migrateAnyPlainLibraryFile(item)) return isItemDownloadedAndEncrypted(item)
        val file = getLibraryFile(item)
        return file.exists() && verifyLibraryFile(file, item) == null
    }

    fun listDownloadedLibraryItems(items: List<LibraryItem>): List<LibraryItem> =
        items.filter { it.fileUrl != null && isLibraryItemDownloaded(it) }

    fun deleteLibraryItem(item: LibraryItem): Boolean {
        val encFile = getLibraryEncryptedFile(item)
        val plainFile = getLibraryFile(item)
        val plainTemp = getLibraryTempFile(plainFile)
        if (plainTemp.exists()) plainTemp.delete()
        plainFile.delete()
        encFile.delete()
        getLibrarySubtitleFile(item).delete()
        // Playback-session temps first: their names are derived from
        // the tree's meta, which is about to be deleted.
        deleteHlsSessionTemps(item)
        // Legacy plain HLS tree + the phase-3 encrypted tree (same
        // recursive delete — the encrypted layout changes only file
        // contents, never the tree shape, so every existing deletion
        // path keeps working on it).
        val hlsDir = getLibraryHlsDir(item)
        if (hlsDir.exists()) hlsDir.deleteRecursively()
        val hlsEncDir = getLibraryHlsEncDir(item)
        if (hlsEncDir.exists()) hlsEncDir.deleteRecursively()
        val srtTemp = getLibrarySubtitleTempFile(item)
        if (srtTemp.exists()) srtTemp.delete()
        return !plainFile.exists() && !encFile.exists() && !hlsDir.exists() && !hlsEncDir.exists()
    }

    suspend fun downloadLibraryItem(
        item: LibraryItem,
        onProgress: (Float) -> Unit = {}
    ): LibraryDownloadResult = withContext(Dispatchers.IO) {
        val integrityResult = sy.medpro.watani.security.DeviceIntegrityCheck.checkDeviceIntegrity(context)
        if (integrityResult is sy.medpro.watani.security.DeviceIntegrityCheck.IntegrityResult.Compromised) {
            return@withContext LibraryDownloadResult.fail(sy.medpro.watani.security.DeviceIntegrityCheck.getBlockMessage(integrityResult))
        }

        val url = item.fileUrl
            ?: return@withContext LibraryDownloadResult.fail("رابط الملف غير متوفر في محتوى المكتبة")

        if (isHlsItem(item)) {
            return@withContext downloadHlsItem(item, onProgress)
        }

        if (isItemDownloadedAndEncrypted(item)) {
            return@withContext LibraryDownloadResult.ok(getLibraryEncryptedFile(item))
        }

        // 1.2.70 M8: free-space gate for book/video downloads (see
        // DiskSpace) — a clear message instead of a mid-download
        // failure on a full device.
        if (!DiskSpace.hasRoomFor(context.filesDir, item.size ?: 0L)) {
            return@withContext LibraryDownloadResult.fail(DiskSpace.INSUFFICIENT_MESSAGE)
        }

        val plainTarget = getLibraryFile(item)
        val plainTemp = getLibraryTempFile(plainTarget)

        var attempt = 0
        while (attempt < 2) {
            attempt++
            try {
                val existingBytes = if (plainTemp.exists()) plainTemp.length() else 0L
                // Same switch point for absolute file URLs: Pages /v1/
                // URLs under a restricted prefix (e.g. books/) go via the
                // Worker gateway; other hosts stay direct, unchanged.
                val itemRequest = try {
                    WorkerActivationApi.contentRequestForUrl(context, url)
                } catch (_: IllegalArgumentException) {
                    return@withContext LibraryDownloadResult.fail("رابط الملف غير صالح")
                } ?: return@withContext LibraryDownloadResult.fail("هذا الملف يحتاج كود تفعيل — فعّل حسابك أولاً.")
                val builder = itemRequest.newBuilder()
                if (existingBytes > 0) builder.header("Range", "bytes=$existingBytes-")
                client.newCall(builder.build()).execute().use { resp ->
                    if (resp.code == 401 || resp.code == 403) {
                        // M3: revoked activation — the prompt itself
                        // fires from the activationLost event; the
                        // failure text stands alone, no HTTP generic.
                        WorkerActivationApi.notifyActivationLost(context)
                        refreshDownloadedSections()
                        return@withContext LibraryDownloadResult.fail(
                            "انتهى التفعيل على هذا الجهاز — أعد إدخال كود التفعيل."
                        )
                    }
                    if (resp.code == 416) {
                        // Detector fix (b5): stale Range — drop the temp
                        // and let the attempt loop retry from zero.
                        plainTemp.delete()
                        if (attempt < 2) continue
                        return@withContext LibraryDownloadResult.fail("تعذر استئناف التحميل — أعد المحاولة.")
                    }
                    if (!resp.isSuccessful && resp.code != 206) {
                        return@withContext LibraryDownloadResult.fail("فشل التحميل — تأكد من اتصال الإنترنت.")
                    }
                    val isPartial = resp.code == 206
                    val startBytes = if (isPartial) existingBytes else {
                        if (plainTemp.exists()) plainTemp.delete()
                        0L
                    }
                    val body = resp.body
                        ?: return@withContext LibraryDownloadResult.fail("استجابة فارغة من الخادم.")
                    val contentLength = body.contentLength()
                    val total = when {
                        contentLength > 0 -> contentLength + startBytes
                        (item.size ?: 0L) > 0 -> item.size!! + startBytes
                        else -> 0L
                    }
                    body.byteStream().use { input ->
                        java.io.FileOutputStream(plainTemp, startBytes > 0).use { output ->
                            val buf = ByteArray(16384)
                            var copied = startBytes
                            var read: Int
                            while (input.read(buf).also { read = it } != -1) {
                                output.write(buf, 0, read)
                                copied += read
                                if (total > 0) onProgress((copied.toFloat() / total).coerceIn(0f, 0.9f))
                            }
                            output.flush()
                        }
                    }
                }

                if (item.size != null && item.size > 0 && plainTemp.length() != item.size) {
                    plainTemp.delete()
                    if (attempt < 2) continue
                    return@withContext LibraryDownloadResult.fail("حجم الملف غير مطابق للمتوقع")
                }

                if (plainTarget.exists()) plainTarget.delete()
                if (!plainTemp.renameTo(plainTarget)) {
                    plainTemp.delete()
                    return@withContext LibraryDownloadResult.fail("تعذر حفظ الملف على الجهاز")
                }

                val reason = verifyLibraryFile(plainTarget, item)
                if (reason != null) {
                    plainTarget.delete()
                    if (attempt < 2) continue
                    return@withContext LibraryDownloadResult.fail("الملف تالف ($reason) — أعد المحاولة")
                }

                if (isPdfItem(item) && !hasPdfHeader(plainTarget)) {
                    plainTarget.delete()
                    if (attempt < 2) continue
                    return@withContext LibraryDownloadResult.fail("الملف المحمّل ليس PDF سليمًا — أعد المحاولة")
                }

                onProgress(0.95f)
                val encFile = getLibraryEncryptedFile(item)
                if (!sy.medpro.watani.security.ContentEncryption.encryptFile(context, plainTarget, encFile) { p ->
                        onProgress(0.95f + p * 0.04f)
                    }) {
                    plainTarget.delete()
                    encFile.delete()
                    return@withContext LibraryDownloadResult.fail("فشل تشفير الملف")
                }

                plainTarget.delete()
                // Side-car SRT travels with the video; its failure never
                // fails the video download (see downloadLibrarySubtitle).
                downloadLibrarySubtitle(item)
                onProgress(1f)
                return@withContext LibraryDownloadResult.ok(encFile)
            } catch (e: Exception) {
                if (attempt >= 2) {
                    // Book-download fix: KEEP the partial temp file on a
                    // network failure so the next tap resumes via Range
                    // (the gateway now serves ranges from cache) instead
                    // of restarting a 20MB book from zero every time.
                    return@withContext LibraryDownloadResult.fail(
                        "تعذر التحميل — تحقق من اتصال الإنترنت وحاول مجددًا (سيُستأنف من حيث توقف)."
                    )
                }
            }
        }
        LibraryDownloadResult.fail("تعذر إكمال التحميل")
    }

    private fun getDecryptTempFile(item: LibraryItem): File {
        val rawName = item.id ?: item.fileUrl?.substringAfterLast('/') ?: "item"
        val safe = rawName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        return File(context.cacheDir, "decrypt_temp_$safe")
    }

    // ------------------------------------------------------------------
    // Phase-3 (§4.2): HLS playback session.
    //
    // openLibraryItem for an HLS item no longer returns a stored file:
    // the three playlists (master + variants, each < a few KB) are
    // decrypted IN MEMORY ONLY, rewritten, and written as small temp
    // playlists in cacheDir (registered in TempDecryptedFiles, so the
    // app-close sweep collects them even after a process kill):
    //  - master: variant references become the bare temp file names;
    //  - variants: segment references become watani-enc:/// URIs that
    //    EncryptedHlsDataSource decrypts in memory while streaming.
    // Segments are NEVER written decrypted anywhere. The returned File
    // keeps the exact signature/call chain the UI already uses.
    // ------------------------------------------------------------------

    /** Deterministic session temp playlist for [fileName] of [item]. */
    private fun getHlsSessionTempFile(item: LibraryItem, fileName: String): File {
        val file = sy.medpro.watani.ui.security.TempDecryptedFiles.newTempFile(
            context, "hls_${libraryItemSafeName(item)}_$fileName"
        )
        return file
    }

    /** Every session temp this item could have produced (master +
    * variants listed in its meta). Used by close/delete. */
    private fun hlsSessionTempFiles(item: LibraryItem): List<File> {
        val names = mutableSetOf<String>()
        names += getLibraryHlsEncMasterFile(item).name
        readHlsMeta(getLibraryHlsEncDir(item))?.keys
            ?.filter { it.endsWith(".m3u8", ignoreCase = true) }
            ?.let { names += it }
        return names.map { getHlsSessionTempFile(item, it) }
    }

    private fun deleteHlsSessionTemps(item: LibraryItem) {
        for (file in hlsSessionTempFiles(item)) {
            sy.medpro.watani.ui.security.TempDecryptedFiles.delete(file)
        }
    }

    /** Builds the playback session for an encrypted HLS tree. Returns
     * the temp master playlist file, or null on any failure — including
     * a segment-independent failure here (playlist GCM failure): the
     * caller then purges the tree so the next tap re-downloads, the
     * same open-time integrity behaviour as the book flow. */
    private fun buildHlsPlaybackSession(item: LibraryItem): File? {
        val encDir = getLibraryHlsEncDir(item)
        val masterEnc = getLibraryHlsEncMasterFile(item)
        val masterBytes = sy.medpro.watani.security.ContentEncryption
            .decryptFileToBytes(masterEnc) ?: return null
        val masterText = String(masterBytes, Charsets.UTF_8)
        deleteHlsSessionTemps(item)
        // Decrypt + rewrite each variant playlist referenced by the master.
        val variantNames = HlsPlaylistRewrite.mediaReferences(masterText)
            .map { HlsPlaylistRewrite.fileNameOf(it) }
            .filter { it.endsWith(".m3u8", ignoreCase = true) }
        val itemKey = libraryItemSafeName(item)
        for (variantName in variantNames) {
            val variantBytes = sy.medpro.watani.security.ContentEncryption
                .decryptFileToBytes(File(encDir, variantName)) ?: return null
            val rewritten = HlsPlaylistRewrite.rewriteVariant(
                String(variantBytes, Charsets.UTF_8), itemKey
            )
            val temp = getHlsSessionTempFile(item, variantName)
            try {
                temp.writeText(rewritten, Charsets.UTF_8)
            } catch (_: Exception) {
                return null
            }
        }
        // A master that itself carries segments (single-playlist tree):
        // rewrite its segment references the same way.
        val rewrittenMaster = if (variantNames.isEmpty()) {
            HlsPlaylistRewrite.rewriteVariant(masterText, itemKey)
        } else {
            // Offline-playback fix (Dec 2026): reference variants via
            // `watani-enc:///` (from the encrypted tree), not bare names
            // — bare names do not match the session variant temps' real
            // names (`restricted_tmp_hls_<itemId>_<variant>`), so the
            // variant load failed and a downloaded video never played.
            HlsPlaylistRewrite.rewriteMasterForSession(masterText, itemKey)
        }
        val masterTemp = getHlsSessionTempFile(item, masterEnc.name)
        return try {
            masterTemp.writeText(rewrittenMaster, Charsets.UTF_8)
            masterTemp
        } catch (_: Exception) {
            null
        }
    }

    // Serializes opens: two concurrent opens of the same book used to
    // decrypt into the same cache temp path and interleave, producing a
    // corrupt plaintext that the reader then rejected as "not in PDF
    // format".
    private val openMutex = Mutex()

    suspend fun openLibraryItem(item: LibraryItem): Result<File> = withContext(Dispatchers.IO) {
        openMutex.withLock {
        if (!isLibraryItemDownloaded(item)) {
            return@withContext Result.failure(Exception("العنصر غير محمّل"))
        }

        if (isHlsItem(item)) {
            // Phase-3 (§4.2/§4.4): a legacy plain tree still on disk is
            // migrated on this first open after the update if the
            // scheduled sweep has not reached it yet.
            if (!isHlsEncTreeValid(item) && getLibraryHlsDir(item).exists()) {
                migratePlainHlsTree(item)
            }
            if (!isHlsEncTreeValid(item)) {
                return@withContext Result.failure(Exception("تعذر العثور على الملف المحمّل"))
            }
            val sessionMaster = buildHlsPlaybackSession(item)
            if (sessionMaster == null || !sessionMaster.exists()) {
                // Playlist integrity failed at open: purge the tree so
                // the next tap re-downloads (book-flow behaviour).
                deleteLibraryItem(item)
                return@withContext Result.failure(
                    Exception("النسخة المحفوظة تالفة — حُذفت، أعد تحميل الفيديو")
                )
            }
            return@withContext Result.success(sessionMaster)
        }

        val encFile = getLibraryEncryptedFile(item)
        if (!encFile.exists()) {
            return@withContext Result.failure(Exception("تعذر العثور على الملف المحمّل"))
        }

        val tempFile = getDecryptTempFile(item)
        if (tempFile.exists()) tempFile.delete()

        val success = sy.medpro.watani.security.ContentEncryption.decryptFile(context, encFile, tempFile)
        if (!success || !tempFile.exists()) {
            tempFile.delete()
            return@withContext Result.failure(Exception("تعذر فتح الملف المحمّل — أعد تحميله"))
        }

        // Open-time integrity gate (Nov 2026, doctor's order): a stored
        // copy is trusted by size alone, so a damaged-but-right-sized
        // copy used to reach the reader as "file not in PDF format or
        // corrupted" again and again. A decrypted copy that fails the
        // size or the PDF-header check is purged together with its
        // stored copy, so the next tap cleanly re-downloads instead of
        // reopening the same corruption.
        val expectedSize = item.size ?: 0L
        val badDecrypted = (expectedSize > 0 && tempFile.length() != expectedSize) ||
            (isPdfItem(item) && !hasPdfHeader(tempFile))
        if (badDecrypted) {
            tempFile.delete()
            encFile.delete()
            return@withContext Result.failure(Exception("النسخة المحفوظة تالفة — حُذفت، أعد تحميل الكتاب"))
        }

        Result.success(tempFile)
        }
    }

    fun closeLibraryItem(item: LibraryItem) {
        val tempFile = getDecryptTempFile(item)
        if (tempFile.exists()) tempFile.delete()
        if (isHlsItem(item)) {
            // Phase-3 (§4.2): closing an HLS reader deletes its session
            // playlist temps and the decrypted SRT temp — after close,
            // no plaintext of the item remains anywhere (segments were
            // never written at all).
            deleteHlsSessionTemps(item)
            val srtTemp = getLibrarySubtitleTempFile(item)
            if (srtTemp.exists()) srtTemp.delete()
        }
    }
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
