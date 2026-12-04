package sy.medpro.watani.data

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * D16-A (wave 5, CLUSTER5 §4.3 seam (b)): the envelope/pack read
 * family — subject/years envelopes, the small section packs, the
 * bank getters, the concepts pack and the question-id index —
 * extracted from WataniRepository into its own repository. This
 * is a MOVE, not a rewrite: every function below is the
 * pre-extraction body verbatim, with the shared platform
 * services it always used (the section-cache read point, the
 * manifest fetch, the downloaded-sections registry and its
 * parse caches) now called through [host], the
 * WataniRepository that owns them. All public entry points
 * keep their names and signatures as one-line delegates on
 * WataniRepository, so no caller changed.
 *
 * The family's own state moved with it: the dawra-records
 * parse cache and the question-id index (the host's registry
 * save/refresh paths invalidate the index through this class,
 * exactly where the old fields were written). The process-wide
 * caches stay where they were — the pack cache and the
 * concepts cache are companion state on WataniRepository and
 * are read through [host], so the sharing semantics are
 * unchanged.
 */
// Catch convention (docs/CATCH_CONVENTION.md §1.1): documented keep — see CLUSTER2 disposition plan. S14/T24:
// cache-read family returns null = «unavailable» (callers render that state); other sites convert to Result.failure
// or fall back to cache — documented family contract (the WataniRepository class-level keep, re-established
// here for the bodies that moved with this family).
@Suppress("SwallowedException", "TooGenericExceptionCaught")
class WataniPackRepository internal constructor(
    internal val context: Context,
    private val moshi: com.squareup.moshi.Moshi,
    internal val host: WataniRepository
) {

    // Parsed standalone-dawra records cache (cache audit fix F5,
    // same shape as the years cache): getDawraSessionRecords
    // re-parsed the whole session file per call.
    internal val dawraRecordsCache = EnvelopeCache<List<DawraSessionQuestionDto>>()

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
    internal var questionIdIndex: Map<String, String>? = null

    @Volatile
    internal var questionIdIndexFingerprint: String? = null

    suspend fun getSubjectEnvelope(path: String): SubjectEnvelope? = withContext(Dispatchers.IO) {
        try {
            // 1.2.72 (diagnosed from CI: Performance1248's intermittent
            // AssertionError): same M2 race getYearsEnvelope's comment
            // documents — the registry loads in the background, so a
            // getter racing the initial load saw a null hash, the parse
            // was never stamped and the session-count index was never
            // persisted. Join the initial load first, exactly as
            // getYearsEnvelope does.
            host.registryLoadJob.join()
            // 1.2.70 B1: downloaded restricted sections are served
            // from cache with no lease/time gate (lease removed).
            // Cache (1.2.27): served only when the registry holds
            // this path AND the entry was parsed from bytes with
            // the registry's current hash — a re-download swaps
            // the hash and the stale parse is dropped inside get().
            val registryHash = host.downloadedSectionsState.value
                .firstOrNull { it.sectionPath == path }?.hash
            if (registryHash != null) {
                host.subjectEnvelopeCache.get(path, registryHash)?.let { return@withContext it }
            }
            val jsonString = host.readSectionText(path) ?: return@withContext null
            val parsed = moshi.adapter(SubjectEnvelope::class.java).fromJson(jsonString)
            if (parsed != null && registryHash != null) {
                host.subjectEnvelopeCache.put(path, registryHash, jsonString.length, parsed)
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
        context.getSharedPreferences(WataniRepository.SESSION_COUNTS_PREFS, Context.MODE_PRIVATE)
    }

    /** The persisted light session-count index for the shard at
     * [path] — subject name + per-session question counts, in shard
     * order — or null when no entry was built from the bytes the
     * downloaded-sections registry currently holds for the path
     * (never downloaded, hash moved on, or the entry is unreadable).
     * Cheap and synchronous: two prefs reads, no file I/O, no parse
     * of the shard body. */
    fun sessionCountsIndexEntry(path: String): SessionCountsIndexEntry? {
        val registryHash = host.downloadedSectionsState.value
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
                val registryHash = host.downloadedSectionsState.value
                    .firstOrNull { it.sectionPath == path }?.hash
                if (registryHash != null) {
                    dawraRecordsCache.get(path, registryHash)?.let { return@withContext it }
                }
                val jsonString = host.readSectionText(path) ?: return@withContext null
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
            host.registryLoadJob.join()
            // Parse cache (cache audit fix F5, 1.2.45): mirror of
            // getSubjectEnvelope — served only when the registry
            // holds this path AND the entry was parsed from bytes
            // with the registry's current hash; a re-download swaps
            // the hash and the stale parse is dropped inside get().
            val registryHash = host.downloadedSectionsState.value
                .firstOrNull { it.sectionPath == path }?.hash
            if (registryHash != null) {
                host.yearsEnvelopeCache.get(path, registryHash)?.let { return@withContext it }
            }
            val jsonString = host.readSectionText(path) ?: return@withContext null
            val parsed = moshi.adapter(YearsEnvelope::class.java).fromJson(jsonString)
            if (parsed != null && registryHash != null) {
                host.yearsEnvelopeCache.put(path, registryHash, jsonString.length, parsed)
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
        val file = host.getSectionFile(path)
        return if (file.exists()) "${file.lastModified()}:${file.length()}" else null
    }

    /** Read + parse a small section pack through the process-wide
     * parse cache ([WataniRepository.sharedPackEnvelopeCache]): a repeat call for
     * unchanged bytes returns the parsed value with no disk read,
     * no decrypt and no parse. Null when the file is absent or does
     * not parse — a null is never cached. Semantics are otherwise
     * identical to the pre-1.2.48 direct read+parse getters. */
    internal suspend fun <T> getCachedPack(path: String, parse: (String) -> T?): T? =
        withContext(Dispatchers.IO) {
            try {
                val stamp = packFileStamp(path)
                if (stamp != null) {
                    @Suppress("UNCHECKED_CAST")
                    val hit = WataniRepository.sharedPackEnvelopeCache.get(path, stamp) as? T
                    if (hit != null) return@withContext hit
                }
                val text = host.readSectionText(path) ?: return@withContext null
                val parsed = parse(text) ?: return@withContext null
                packFileStamp(path)?.let {
                    WataniRepository.sharedPackEnvelopeCache.put(path, it, text.length, parsed as Any)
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

    /**
     * UWorld enrichment for one subject (build 1.2.63): responder
     * statistics + original explanation/attached figures, keyed by the
     * published question id. Dormant files — requested only by the
     * UWorld quiz and the First Aid bank layer.
     */
    suspend fun getUworldEnrichment(subjectName: String): UworldEnrichFileDto? =
        host.firstAid.getFirstAidSection("uwenrich/$subjectName.json", UworldEnrichFileDto::class.java)

    /**
     * UWorld English originals for one subject (build 1.2.65): the
     * proven English stem/options/explanation per published
     * question id, from the uworlden sidecar files. Requested only
     * by the UWorld quiz, like the enrichment beside it.
     */
    suspend fun getUworldEnglish(subjectName: String): UworldEnglishFileDto? =
        host.firstAid.getFirstAidSection("uworlden/$subjectName.json", UworldEnglishFileDto::class.java)

    /** First Aid Step 1 practice bank: index, per-subject files, links. */
    suspend fun getStep1BankIndex(): Step1BankIndexDto? =
        host.firstAid.getFirstAidSection("firstaid/step1bank/index.json", Step1BankIndexDto::class.java)

    suspend fun getStep1BankSubject(code: String): Step1BankSubjectDto? =
        host.firstAid.getFirstAidSection("firstaid/step1bank/$code.json", Step1BankSubjectDto::class.java)

    suspend fun getStep1BankLinks(): Step1BankLinksDto? =
        host.firstAid.getFirstAidSection("firstaid/step1bank/links.json", Step1BankLinksDto::class.java)

    /** Step 2 unit/section links into the published UWorld bank. */
    suspend fun getStep2BankLinks(): Step2BankLinksDto? =
        host.firstAid.getFirstAidSection("firstaid/step2bank_links.json", Step2BankLinksDto::class.java)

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
            val registryHash = host.downloadedSectionsState.value
                .firstOrNull { it.sectionPath == "concepts.json" }?.hash
            if (registryHash != null) {
                host.conceptsEnvelopeCache.get("concepts.json", registryHash)
                    ?.let { return@withContext it }
            }
            // Encrypted sections_cache (phase-2 hardening): read through
            // the central crypto point like every other section getter.
            val jsonString = host.readSectionText("concepts.json") ?: return@withContext null
            val parsed = moshi.adapter(ConceptsEnvelope::class.java).fromJson(jsonString)
            if (parsed != null && registryHash != null) {
                host.conceptsEnvelopeCache.put("concepts.json", registryHash, jsonString.length, parsed)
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
                WataniRepository.persistConceptsSummary(context, registryHash, unitCount, subjectCount)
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
                val manifest = host.fetchManifest().getOrNull()
                    ?: return@withContext ConceptsServerStatus(known = false)
                val entry = manifest.files?.get("concepts.json")
                    ?: return@withContext ConceptsServerStatus(known = false)
                val entity = host.downloadedSectionsState.value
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
                val manifest = host.fetchManifest().getOrNull()
                    ?: return@withContext ConceptsPackDownloadResult(false, 0)
                val entry = manifest.files?.get("concepts.json")
                    ?: return@withContext ConceptsPackDownloadResult(false, 0)
                val installed = host.downloadedSectionsState.value
                    .firstOrNull { it.sectionPath == "concepts.json" }
                val sectionOk = if (installed != null && !sectionNeedsRefresh(installed, entry)) {
                    onProgress(WataniRepository.CONCEPTS_SECTION_PROGRESS_SHARE)
                    true
                } else {
                    host.downloadSection("concepts.json", entry) { p ->
                        onProgress(p * WataniRepository.CONCEPTS_SECTION_PROGRESS_SHARE)
                    }.isSuccess
                }
                if (!sectionOk) return@withContext ConceptsPackDownloadResult(false, 0)
                // Item Z: warm the process-wide parse cache and
                // persist the renderable summary NOW, so the card
                // the student returns to is already instant.
                val envelope = try { getConcepts() } catch (_: Exception) { null }
                    ?: return@withContext ConceptsPackDownloadResult(false, 0)
                val outcome = host.mediaDownloads.prefetchConceptImages(envelope.units.orEmpty()) { done, total ->
                    onImagesProgress(done, total)
                    onProgress(
                        conceptsPackProgress(WataniRepository.CONCEPTS_SECTION_PROGRESS_SHARE, done, total)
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
    internal suspend fun questionIndex(): Map<String, String> {
        val fingerprint = host.downloadedSectionsState.value
            .joinToString(";") { "${it.sectionPath}|${it.hash}" }
        val cached = questionIdIndex
        if (cached != null && questionIdIndexFingerprint == fingerprint) return cached
        val entries = host.downloadedSectionsState.value.mapNotNull { entity ->
            val path = entity.sectionPath
            // Only subject-envelope families can hold bank
            // questions; the pack files (cases.json, ecg.json, …)
            // parse to empty envelopes and are skipped by shape.
            if (!path.contains('/')) {
                null
            } else {
                getSubjectEnvelope(path)?.let { envelope -> path to envelopeQuestionIds(envelope) }
            }
        }
        val built = buildQuestionIdIndex(entries)
        questionIdIndex = built
        questionIdIndexFingerprint = fingerprint
        return built
    }

    /** N19: one envelope's question ids in first-hit order (topics
     * first, then sessions) — the pure collection step of
     * [questionIndex], which keeps only the fingerprint + cache. */
    private fun envelopeQuestionIds(envelope: SubjectEnvelope): List<String> {
        val fromTopics = envelope.topics.orEmpty().flatMap { it.questions.orEmpty() }
        val fromSessions = envelope.sessions.orEmpty().flatMap { it.questions.orEmpty() }
        return (fromTopics + fromSessions)
            .mapNotNull { q -> q.id?.trim()?.takeIf { it.isNotEmpty() } }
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
        val head = host.findQuestionsByIdsHeader(qids) ?: return@withContext emptyMap()
        host.findQuestionsByIdsBody(head)
    }

    /** Single-id convenience over [findQuestionsByIds] — same
     * record, same title, same null-when-absent contract as the
     * pre-1.2.31 linear scan. */
    suspend fun findQuestionById(qid: String): Pair<QuestionDto, String>? =
        findQuestionsByIds(listOf(qid))[qid.trim()]
}
