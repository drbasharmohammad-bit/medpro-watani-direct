package sy.medpro.watani.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
 *
 * TMF cure (CI run 47375187208): the section-pack, bundled,
 * bank-getter, concepts-status and question-lookup families
 * live on as same-package extension functions in the sibling
 * WataniPackRepository*.kt files; this class keeps only its
 * state and the core envelope/cache/index members.
 */
// Catch convention (docs/CATCH_CONVENTION.md §1.1): documented keep — see CLUSTER2 disposition plan. S14/T24:
// cache-read family returns null = «unavailable» (callers render that state); other sites convert to Result.failure
// or fall back to cache — documented family contract (the WataniRepository class-level keep, re-established
// here for the bodies that moved with this family).
@Suppress("SwallowedException", "TooGenericExceptionCaught")
class WataniPackRepository internal constructor(
    internal val context: Context,
    internal val moshi: com.squareup.moshi.Moshi,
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

    // 1.2.77 (lag fix 1) — in-flight dedup: one subject entry used
    // to fire three concurrent getSubjectEnvelope calls for the same
    // path (the warm call, the explanation prefetch, the topic
    // screen effect), each missing the cold cache and re-reading +
    // decrypting + re-parsing the whole shard (up to ~11 MB). The
    // first call now owns the parse; later calls for the same path
    // await its Deferred instead of parsing again. The scope is
    // process-lifetime (this repository lives as long as the app)
    // and supervised, so a caller cancelling its wait never cancels
    // the shared parse — it keeps running for the other waiters.
    private val envelopeInFlightScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val envelopeInFlightMutex = Mutex()
    private val envelopeInFlight = mutableMapOf<String, Deferred<SubjectEnvelope?>>()

    suspend fun getSubjectEnvelope(path: String): SubjectEnvelope? {
        val deferred = envelopeInFlightMutex.withLock {
            envelopeInFlight.getOrPut(path) {
                envelopeInFlightScope.async { loadSubjectEnvelope(path) }
            }
        }
        return try {
            deferred.await()
        } finally {
            // NonCancellable: a waiter cancelled mid-parse must still
            // drop a COMPLETED entry — otherwise the next call after
            // a re-download could reuse this parse of the old bytes.
            // An entry still in flight is left alone for its other
            // waiters (isCompleted is false).
            withContext(NonCancellable) {
                envelopeInFlightMutex.withLock {
                    if (envelopeInFlight[path] == deferred && deferred.isCompleted) {
                        envelopeInFlight.remove(path)
                    }
                }
            }
        }
    }

    /** The pre-1.2.77 body of [getSubjectEnvelope], verbatim — the
     * read + decrypt + full Moshi parse of one subject shard, its
     * cache stamp, and the two light indexes built from the same
     * parse. Called only through the in-flight dedup above. */
    private suspend fun loadSubjectEnvelope(path: String): SubjectEnvelope? = withContext(Dispatchers.IO) {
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
                // 1.2.77 (lag fix 1): the lightweight topic index
                // (names + counts only) from the same parse, so the
                // topic screen renders instantly next entry with no
                // full parse at all.
                persistSubjectIndex(path, registryHash, parsed)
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

    private val subjectIndexPrefs by lazy {
        context.getSharedPreferences(WataniRepository.SUBJECT_INDEX_PREFS, Context.MODE_PRIVATE)
    }

    /** The persisted lightweight topic index for the shard at
     * [path] — topic names + question counts + session names/years
     * + counts, no question text — or null when no entry was built
     * from the bytes the downloaded-sections registry currently
     * holds for the path (never parsed, hash moved on after a
     * re-download, or the entry is unreadable). Cheap and
     * synchronous: two prefs reads, no file I/O, no parse of the
     * shard body — the topic screen renders from this instantly. */
    fun subjectIndexEntry(path: String): SubjectIndexEntry? {
        val registryHash = host.downloadedSectionsState.value
            .firstOrNull { it.sectionPath == path }?.hash
        return try {
            val raw = registryHash?.let { subjectIndexPrefs.getString(path, null) }
            if (raw == null || raw.substringBefore('\n') != registryHash) {
                null
            } else {
                moshi.adapter(SubjectIndexEntry::class.java)
                    .fromJson(raw.substringAfter('\n'))
            }
        } catch (e: Exception) {
            null
        }
    }

    /** Builds/persists the lightweight topic index for a freshly
     * parsed subject [envelope], stamped with the registry
     * [registryHash] of the bytes it was parsed from (same
     * invalidation as the session-count index). Best-effort: a
     * failure here only means the next topic entry falls back to
     * the full envelope. */
    private fun persistSubjectIndex(
        path: String,
        registryHash: String,
        envelope: SubjectEnvelope
    ) {
        try {
            val entry = SubjectIndexEntry(
                subjectName = envelope.subjectName,
                topics = envelope.topics.orEmpty().map {
                    SubjectIndexTopic(
                        name = it.name,
                        count = it.questions?.size ?: 0
                    )
                },
                sessions = envelope.sessions.orEmpty().map {
                    SubjectIndexSession(
                        id = it.id,
                        name = it.name,
                        year = it.year,
                        count = it.questions?.size ?: it.questionCount ?: 0
                    )
                }
            )
            val json = moshi.adapter(SubjectIndexEntry::class.java).toJson(entry)
            subjectIndexPrefs.edit().putString(path, "$registryHash\n$json").apply()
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
}
