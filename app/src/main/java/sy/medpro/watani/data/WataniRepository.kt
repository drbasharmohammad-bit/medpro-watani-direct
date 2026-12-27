package sy.medpro.watani.data

import android.content.Context
import com.squareup.moshi.Moshi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.Response
import java.io.File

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

    // D16-C (wave 5, §4.3 seam (e)): the section-refresh /
    // manifest-cache family lives in WataniManifestStore; its
    // public getters below are one-line delegates so every
    // existing caller is untouched. Lazy for the same
    // construction-order reason as [firstAid].
    val manifestStore: WataniManifestStore by lazy {
        WataniManifestStore(context, moshi, this)
    }

    // D16-C2 (wave 5, §4.3 seam (e)): the section-download core
    // lives in WataniSectionDownloadRepository; its public
    // getters below are one-line delegates so every existing
    // caller is untouched. Lazy for the same construction-order
    // reason as [firstAid].
    val sectionDownloads: WataniSectionDownloadRepository by lazy {
        WataniSectionDownloadRepository(context, this)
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

    // D16-C (wave 5, §4.3 seam (e)): the downloaded-sections
    // registry state lives in WataniManifestStore (see
    // [manifestStore]); these delegate properties keep every
    // existing reader untouched.
    internal val downloadedSectionsState get() = manifestStore.downloadedSectionsState

    val downloadedSectionsFlow: Flow<List<DownloadedSectionEntity>>
        get() = manifestStore.downloadedSectionsFlow


    private val registryScope = kotlinx.coroutines.CoroutineScope(
        kotlinx.coroutines.SupervisorJob() + Dispatchers.IO
    )

    // The initial registry load (M2 above). Suspend getters whose
    // correctness depends on the registry (the hash-stamped parse
    // caches) join this job first — see getYearsEnvelope.
    internal val registryLoadJob = registryScope.launch {
        // Under the registry lock (publishDownloadedSections):
        // a repository built while a download is landing must
        // never publish a pre-install snapshot over it.
        manifestStore.publishDownloadedSections()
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

    internal fun loadDownloadedSections(): List<DownloadedSectionEntity> =
        manifestStore.loadDownloadedSections()


    internal fun saveDownloadedSection(entity: DownloadedSectionEntity) =
        manifestStore.saveDownloadedSection(entity)

    fun refreshDownloadedSections() = manifestStore.refreshDownloadedSections()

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
        private const val SESSION_INDEX_MIN_FIELDS = 4
        internal const val PDF_HEADER_LENGTH = 5
        internal const val FILE_EXTENSION_MAX_LENGTH = 5
        // ذيل التشفير يبقى عند 99٪: جسم الملف بلغها ببايتات
        // حقيقية، والـ100 بعد نجاح التشفير والتثبيت فقط —
        // لا رجوع بالعداد إلى 95 ولا قفز وهمي.
        internal const val PROGRESS_TAIL_START = DOWNLOAD_IN_PROGRESS_CAP
        internal const val PROGRESS_TAIL_SPAN = 0f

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
        internal val TEST_CONTENT_HOST_PREFIXES = listOf(
            "dawrat_jami3at/aleppo/",
            "questions/",
            "questions_en/",
            "dawrat_sessions/"
        )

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

        /** Prefs file of the persisted lightweight subject index
         * (1.2.77, lag fix 1 — see [subjectIndexEntry]): topic
         * names + counts and session names/years + counts only. */
        const val SUBJECT_INDEX_PREFS = "watani_subject_index"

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

        /** 1.2.93 flicker fix: synchronous first-frame seeds
         * from the process parse caches (null until the pack
         * was parsed once this process). The screens' normal
         * background loads still run and replace the seed with
         * the stamp-validated value. */
        fun peekGermanCases(): List<ClinicalCaseDto>? =
            (sharedPackEnvelopeCache.peek("cases_de.json") as? CasesEnvelope)
                ?.cases?.takeIf { it.isNotEmpty() }

        fun peekConceptsUnits(): List<ConceptUnitDto>? =
            sharedConceptsEnvelopeCache.peek("concepts.json")
                ?.units?.filter { !it.id.isNullOrBlank() }
                ?.takeIf { it.isNotEmpty() }

        // The First Aid load-path pieces this comment block used to
        // introduce moved with their domain to FirstAidRepository
        // (1.2.70 C2); the block itself travels with them.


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

    fun cachedManifestSeed(): ManifestResponse? = manifestStore.cachedManifestSeed()

    suspend fun loadCachedManifestAsync(): ManifestResponse? = manifestStore.loadCachedManifestAsync()

    fun cachedManifest(): ManifestResponse? = manifestStore.cachedManifest()

    suspend fun fetchManifest(): Result<ManifestResponse> = manifestStore.fetchManifest()


    // D16-C2 (wave 5, §4.3 seam (e)): the section-download core
    // lives in WataniSectionDownloadRepository (see
    // [sectionDownloads]); these delegates keep every existing
    // caller untouched.
    internal fun getSectionFile(path: String): File = sectionDownloads.getSectionFile(path)

    fun sectionFileSizeBytes(path: String): Long = sectionDownloads.sectionFileSizeBytes(path)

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
    internal suspend fun fetchManifestForRefresh(): ManifestResponse? =
        manifestStore.fetchManifestForRefresh()

    suspend fun refreshSectionIfStale(path: String): Boolean =
        sectionDownloads.refreshSectionIfStale(path)

    suspend fun refreshInstalledBankSections(
        excludePaths: Set<String> = emptySet()
    ): List<CourseUpdateNotice> =
        sectionDownloads.refreshInstalledBankSections(excludePaths)

    // ------------------------------------------------------------------
    // Phase-2 hardening (Nov 2026): encrypted sections_cache.
    // THE central read/write point for section files lives in
    // WataniSectionDownloadRepository since D16-C2 (see
    // [sectionDownloads]); these delegates keep every existing
    // caller untouched.
    // ------------------------------------------------------------------

    internal fun readSectionText(path: String): String? = sectionDownloads.readSectionText(path)

    internal fun <T> withSectionStream(
        path: String,
        block: (java.io.InputStream) -> T?
    ): T? = sectionDownloads.withSectionStream(path, block)

    internal fun writeSectionText(path: String, text: String): Boolean =
        sectionDownloads.writeSectionText(path, text)

    internal fun writeSectionFile(path: String, plainFile: File): Boolean =
        sectionDownloads.writeSectionFile(path, plainFile)

    suspend fun downloadSection(
        path: String,
        entry: ManifestFileEntry,
        onProgress: (Float) -> Unit = {}
    ): Result<Int> = sectionDownloads.downloadSection(path, entry, onProgress)

    suspend fun downloadSectionPair(
        path: String,
        entry: ManifestFileEntry,
        twinPath: String,
        twinEntry: ManifestFileEntry,
        onProgress: (Float) -> Unit = {}
    ): Result<Int> = sectionDownloads.downloadSectionPair(path, entry, twinPath, twinEntry, onProgress)

    internal suspend fun stageSectionDownload(
        path: String,
        entry: ManifestFileEntry,
        onProgress: (Float) -> Unit = {}
    ): Result<WataniSectionDownloadRepository.StagedSectionDownload> =
        sectionDownloads.stageSectionDownload(path, entry, onProgress)

    internal fun copySectionBodyToTemp(
        state: CopySectionBodyToTempState,
        onProgress: (Float) -> Unit
    ): Result<Unit> = sectionDownloads.copySectionBodyToTemp(state, onProgress)

    internal fun installStagedSectionDownload(
        staged: WataniSectionDownloadRepository.StagedSectionDownload
    ): Result<Int> = sectionDownloads.installStagedSectionDownload(staged)

    suspend fun getSubjectEnvelope(path: String): SubjectEnvelope? = pack.getSubjectEnvelope(path)

    fun sessionCountsIndexEntry(path: String): SessionCountsIndexEntry? = pack.sessionCountsIndexEntry(path)

    fun subjectIndexEntry(path: String): SubjectIndexEntry? = pack.subjectIndexEntry(path)
    fun clearSectionCache(path: String) = sectionDownloads.clearSectionCache(path)
    fun sectionTempBytes(path: String): Long = sectionDownloads.sectionTempBytes(path)

    suspend fun getDawraSessionRecords(path: String): List<DawraSessionQuestionDto>? = pack.getDawraSessionRecords(path)

    suspend fun getYearsEnvelope(path: String): YearsEnvelope? = pack.getYearsEnvelope(path)

    suspend fun getCasesEnvelope(): CasesEnvelope? = pack.getCasesEnvelope()

    suspend fun getCasesDeEnvelope(): CasesEnvelope? = pack.getCasesDeEnvelope()

    suspend fun getGuideEnvelope(): GuideEnvelope? = pack.getGuideEnvelope()

    suspend fun getOsceEnvelope(): OsceEnvelope? = pack.getOsceEnvelope()

    suspend fun getAuscultationEnvelope(): AuscultationEnvelope? = pack.getAuscultationEnvelope()

    suspend fun getEcgEnvelope(): EcgEnvelope? = pack.getEcgEnvelope()

    suspend fun getPtbxlEnvelope(): PtbxlEnvelope? = pack.getPtbxlEnvelope()

    suspend fun getParallelEnvelope(): ParallelEnvelope? = pack.getParallelEnvelope()

    suspend fun getBundledPtbxlEnvelope(): PtbxlEnvelope? = pack.getBundledPtbxlEnvelope()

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
    ): Result<File> = sectionDownloads.fetchToTempResumable(requestFor, tempFile, expectedSize, onProgress)

    internal fun installTempFile(tempFile: File, targetFile: File): Boolean =
        sectionDownloads.installTempFile(tempFile, targetFile)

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
