package sy.medpro.watani.ui.viewmodel

import android.app.Application
import android.content.Context
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONObject
import sy.medpro.watani.data.DAWRA_SESSIONS_PREFIX
import sy.medpro.watani.data.HardCandidate
import sy.medpro.watani.data.HardQuestion
import sy.medpro.watani.data.MistakeKeys
import sy.medpro.watani.data.MistakesBank
import sy.medpro.watani.data.MyMiss
import sy.medpro.watani.data.UworldStatsDto
import sy.medpro.watani.data.WorkerActivationApi
import sy.medpro.watani.data.buildHardQuestions
import sy.medpro.watani.data.dawraSessionNameOfPath
import sy.medpro.watani.data.isNamedDawra
import sy.medpro.watani.data.officialSubjectRank
import sy.medpro.watani.data.toQuestionDto

/**
 * «الأسئلة الصعبة» (1.2.103) — the loader behind the drawer
 * screen, split out of MainViewModel.kt for the C1 file-length
 * gate (the MainViewModelStats pattern).
 *
 * Source of questions: ONLY national material already on the
 * device under the student's current gate — the downloaded
 * `questions/<subject>.json` shards (their named-dawra sessions)
 * plus any downloaded standalone `dawrat_sessions/<دورة>.json`
 * files. Nothing is downloaded here and no locked content is
 * opened: the entry gate is the exact quiz-entry gate
 * ([quizEntryAllowed]) checked against a representative national
 * path, so the free-national window opens it to signed-in
 * students and the paid window keeps it activated-only, exactly
 * like opening any national quiz.
 *
 * Difficulty signals are real only (see HardQuestions.kt): the
 * gateway solve-rate aggregate per question id — fetched only
 * for an activated student, the same rule every quiz's stats row
 * already follows — and the student's own mistakes bank.
 */

/** What the hard-questions screen renders, with the real counts
 * behind every label it shows. */
data class HardQuestionsData(
    val hard: List<HardQuestion>,
    /** Distinct usable national questions swept on this device. */
    val sweptQuestions: Int,
    /** Named dawrat represented in the sweep. */
    val sweptDawrat: Int,
    /** Downloaded national subject shards swept. */
    val sweptSubjects: Int,
    /** True when gateway stats were actually fetched/cached for
     * this student (activated); false = personal signal only. */
    val cohortStatsAvailable: Boolean,
    /** Questions the gateway returned a publishable percentage
     * for (attempts at/above the server floor). */
    val cohortRatedQuestions: Int,
    /** Epoch millis of the stats snapshot behind the list, 0 when
     * no snapshot exists. */
    val statsFetchedAt: Long
)

/** Outcome of one hard-questions load: the gate verdict is part
 * of the result so the screen never renders question stems for a
 * student the national gate currently locks out. */
sealed class HardQuestionsLoad {
    data class Ready(val data: HardQuestionsData) : HardQuestionsLoad()
    object Locked : HardQuestionsLoad()
    object NothingDownloaded : HardQuestionsLoad()
}

private const val HARD_STATS_PREF_BASE = "watani_hard_questions_stats"
private const val HARD_STATS_KEY_JSON = "stats_json"
private const val HARD_STATS_KEY_AT = "fetched_at"
private const val HARD_STATS_KEY_SIGNATURE = "signature"
private const val HARD_STATS_TTL_MS = 24L * 60L * 60L * 1000L
private const val HARD_STATS_PROGRESS_CHUNK = 500
private const val HARD_SWEEP_PARALLELISM = 4

/**
 * Loads the hard list. [forceStatsRefresh] re-fetches the gateway
 * aggregates even inside the cache TTL (the screen's refresh
 * button); [onStatsProgress] reports real fetched/total id counts
 * while a fetch runs.
 */
internal suspend fun MainViewModel.loadHardQuestions(
    forceStatsRefresh: Boolean,
    onStatsProgress: (fetched: Int, total: Int) -> Unit
): HardQuestionsLoad {
    val context = getApplication<Application>().applicationContext
    val downloaded = downloadedSections.value.map { it.sectionPath }
    val shardPaths = downloaded
        .filter { it.startsWith("questions/") && it.endsWith(".json") }
        .sortedWith(
            compareBy(
                { officialSubjectRank(it.removePrefix("questions/").removeSuffix(".json")) },
                { it }
            )
        )
    val dawraPaths = downloaded
        .filter { it.startsWith(DAWRA_SESSIONS_PREFIX) && it.endsWith(".json") }
        .sorted()
    // The national gate, exactly as a national quiz entry checks
    // it — one representative path, the whole bank shares the
    // restriction class. A locked student gets no stems at all.
    val representative = shardPaths.firstOrNull() ?: dawraPaths.firstOrNull()
    return when {
        representative == null -> HardQuestionsLoad.NothingDownloaded
        !quizEntryAllowed(representative) -> HardQuestionsLoad.Locked
        else -> HardQuestionsLoad.Ready(
            buildHardData(context, shardPaths, dawraPaths, forceStatsRefresh, onStatsProgress)
        )
    }
}

/** The sweep + signals + real counts behind a Ready result. */
private suspend fun MainViewModel.buildHardData(
    context: Context,
    shardPaths: List<String>,
    dawraPaths: List<String>,
    forceStatsRefresh: Boolean,
    onStatsProgress: (fetched: Int, total: Int) -> Unit
): HardQuestionsData {
    val candidates = sweepHardCandidates(shardPaths, dawraPaths)
    val distinct = candidates.distinctBy { it.identity }
    val myMisses = withContext(Dispatchers.IO) { myMissesByIdentity(context) }
    val stats = loadHardStats(context, distinct, forceStatsRefresh, onStatsProgress)
    return HardQuestionsData(
        hard = buildHardQuestions(candidates, stats.byId, myMisses),
        sweptQuestions = distinct.count {
            sy.medpro.watani.data.isUsableHardCandidate(it)
        },
        sweptDawrat = distinct.map { it.session }.distinct().size,
        sweptSubjects = shardPaths.size,
        cohortStatsAvailable = stats.available,
        cohortRatedQuestions = stats.byId.values.count {
            it.percentCorrect != null &&
                (it.peopleTaken ?: 0) >= sy.medpro.watani.data.MIN_ATTEMPTS_FOR_PERCENT
        },
        statsFetchedAt = stats.fetchedAt
    )
}

/** Every named-dawra question in the downloaded national files,
 * subject shards first (official order), standalone dawra files
 * after — dedup keeps the shard's label for a shared question. */
private suspend fun MainViewModel.sweepHardCandidates(
    shardPaths: List<String>,
    dawraPaths: List<String>
): List<HardCandidate> = coroutineScope {
    val semaphore = Semaphore(HARD_SWEEP_PARALLELISM)
    val fromShards = shardPaths.map { path ->
        async {
            semaphore.withPermit {
                val envelope = repository.getSubjectEnvelope(path)
                val subject = envelope?.subjectName
                    ?: path.removePrefix("questions/").removeSuffix(".json")
                envelope?.sessions.orEmpty()
                    .filter { isNamedDawra(it.name) }
                    .flatMap { session ->
                        session.questions.orEmpty().map { question ->
                            HardCandidate(
                                question = question,
                                subject = subject,
                                session = session.name.orEmpty(),
                                sourcePath = path
                            )
                        }
                    }
            }
        }
    }.awaitAll().flatten()
    val fromFiles = dawraPaths.map { path ->
        async {
            semaphore.withPermit {
                val sessionName = dawraSessionNameOfPath(path).orEmpty()
                repository.getDawraSessionRecords(path).orEmpty()
                    .filter { it.subject?.isNotBlank() == true }
                    .map { record ->
                        HardCandidate(
                            question = record.toQuestionDto(),
                            subject = record.subject.orEmpty().trim(),
                            session = record.session?.takeIf { it.isNotBlank() }
                                ?: sessionName,
                            sourcePath = path
                        )
                    }
            }
        }
    }.awaitAll().flatten()
    fromShards + fromFiles
}

/** The student's own misses keyed by hard-candidate identity:
 * by question id when the mistake carries one, else by stem hash
 * — the same two identities the candidates dedup by. */
private fun myMissesByIdentity(context: Context): Map<String, MyMiss> {
    val out = HashMap<String, MyMiss>()
    for (entry in MistakesBank.entries(context)) {
        val identity = entry.questionId.trim().takeIf { it.isNotEmpty() }
            ?.let { "id:$it" }
            ?: ("stem:" + MistakeKeys.stemHash(entry.stem))
        val previous = out[identity]
        // A re-missed question is one bank entry already; two
        // entries can still share an identity across banks — the
        // stronger (unmastered, higher-count) record wins.
        val candidate = MyMiss(entry.wrongCount, entry.mastered)
        out[identity] = when {
            previous == null -> candidate
            previous.mastered && !candidate.mastered -> candidate
            !previous.mastered && candidate.mastered -> previous
            else -> if (candidate.wrongCount > previous.wrongCount) candidate else previous
        }
    }
    return out
}

private class HardStatsSnapshot(
    val byId: Map<String, UworldStatsDto>,
    val available: Boolean,
    val fetchedAt: Long
)

/**
 * Gateway solve-rate aggregates for the swept ids. Activated
 * students only — the server enforces it and every quiz stats
 * row already follows it; a non-activated student in the free
 * window gets the personal signal alone and the screen says so.
 * The snapshot is cached per account for a day (keyed also by
 * the swept-id signature, so downloading another subject
 * refreshes it) — re-opening the screen never re-fires dozens of
 * stats calls.
 */
private suspend fun MainViewModel.loadHardStats(
    context: Context,
    distinct: List<HardCandidate>,
    forceRefresh: Boolean,
    onStatsProgress: (fetched: Int, total: Int) -> Unit
): HardStatsSnapshot {
    val user = FirebaseAuth.getInstance().currentUser
    return if (user == null || !WorkerActivationApi.isActivated(context)) {
        HardStatsSnapshot(emptyMap(), available = false, fetchedAt = 0L)
    } else {
        fetchOrCachedHardStats(context, user, distinct, forceRefresh, onStatsProgress)
    }
}

private suspend fun fetchOrCachedHardStats(
    context: Context,
    user: com.google.firebase.auth.FirebaseUser,
    distinct: List<HardCandidate>,
    forceRefresh: Boolean,
    onStatsProgress: (fetched: Int, total: Int) -> Unit
): HardStatsSnapshot {
    val ids = distinct.mapNotNull {
        it.question.id?.trim()?.takeIf { id -> id.isNotEmpty() }
    }.distinct()
    val signature = ids.size.toString() + ":" +
        MistakeKeys.stemHash(ids.joinToString(","))
    val prefs = hardStatsPrefs(context)
    val cachedAt = prefs.getLong(HARD_STATS_KEY_AT, 0L)
    val cacheFresh = !forceRefresh &&
        prefs.getString(HARD_STATS_KEY_SIGNATURE, null) == signature &&
        System.currentTimeMillis() - cachedAt < HARD_STATS_TTL_MS
    val cached = if (cacheFresh) {
        parseHardStats(prefs.getString(HARD_STATS_KEY_JSON, null))
    } else {
        null
    }
    return if (cached != null) {
        HardStatsSnapshot(cached, available = true, fetchedAt = cachedAt)
    } else {
        val fetched = LinkedHashMap<String, UworldStatsDto>()
        var done = 0
        for (chunk in ids.chunked(HARD_STATS_PROGRESS_CHUNK)) {
            fetched += WorkerActivationApi.getQuestionStats(user, chunk)
            done += chunk.size
            onStatsProgress(done, ids.size)
        }
        val now = System.currentTimeMillis()
        withContext(Dispatchers.IO) {
            prefs.edit()
                .putString(HARD_STATS_KEY_JSON, serializeHardStats(fetched))
                .putLong(HARD_STATS_KEY_AT, now)
                .putString(HARD_STATS_KEY_SIGNATURE, signature)
                .apply()
        }
        HardStatsSnapshot(fetched, available = true, fetchedAt = now)
    }
}

private fun hardStatsPrefs(context: Context) =
    context.getSharedPreferences(
        FirebaseAuth.getInstance().currentUser?.uid
            ?.let { "${HARD_STATS_PREF_BASE}_$it" } ?: HARD_STATS_PREF_BASE,
        Context.MODE_PRIVATE
    )

/** Only the fields the hard list renders are persisted:
 * attempts, percent, source. */
private fun serializeHardStats(stats: Map<String, UworldStatsDto>): String {
    val root = JSONObject()
    for ((id, row) in stats) {
        root.put(
            id,
            JSONObject()
                .put("a", row.peopleTaken ?: 0)
                .put("p", row.percentCorrect ?: JSONObject.NULL)
                .put("s", row.source ?: JSONObject.NULL)
        )
    }
    return root.toString()
}

@Suppress("TooGenericExceptionCaught") // a corrupt cache is a cache miss, never a crash
private fun parseHardStats(raw: String?): Map<String, UworldStatsDto>? {
    if (raw.isNullOrBlank()) return null
    return try {
        val root = JSONObject(raw)
        val out = LinkedHashMap<String, UworldStatsDto>()
        val keys = root.keys()
        while (keys.hasNext()) {
            val id = keys.next()
            val row = root.optJSONObject(id) ?: continue
            out[id] = UworldStatsDto(
                peopleTaken = row.optInt("a", 0),
                correctTaken = null,
                percentCorrect = if (row.isNull("p")) null else row.optDouble("p"),
                choicePercents = null,
                difficulty = null,
                source = if (row.isNull("s")) null else row.optString("s").takeIf { it.isNotBlank() }
            )
        }
        out
    } catch (_: Exception) {
        null
    }
}
