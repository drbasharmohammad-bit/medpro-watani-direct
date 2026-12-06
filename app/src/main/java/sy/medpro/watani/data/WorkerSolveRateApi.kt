package sy.medpro.watani.data

import com.google.firebase.auth.FirebaseUser
import org.json.JSONObject

/**
 * Solve-rate endpoints (DESIGN.md §3.2 A2 / §3.3 B1) — the /v1/answers
 * submit and /v1/questions/stats fetch behind the UWorld-style solve
 * percentage shown beside each question.
 *
 * C1 file-length split (1.2.74, re-applied 1.2.75): these two endpoints
 * lived on [WorkerActivationApi] and pushed it over the 800-line cap
 * enforced by the verifyFileLength gate (which rides the detekt task,
 * so the detekt step could not pass). They move here verbatim;
 * [WorkerActivationApi] keeps one-line delegates so the public surface
 * — and every caller (MainViewModel, WataniGatewaySync) — is unchanged.
 * Transport goes direct to [WorkerGatewayTransport]; the result type is
 * still [WorkerActivationApi.WorkerIdResult].
 */
// Catch convention: same T25 keep as WorkerActivationApi — a malformed
// stats chunk is skipped, a failed submit returns null so the caller
// keeps the entries queued; never crash on a bad payload.
@Suppress("TooGenericExceptionCaught")
object WorkerSolveRateApi {

    /** HTTP 200 - the worker's success code for these endpoints. */
    const val HTTP_OK: Int = 200

    /** POST /v1/answers takes at most 200 answers per call (server
     * limit); the caller (WataniGatewaySync) chunks the queue to
     * this size. */
    const val MAX_ANSWERS_PER_CALL: Int = 200

    /** GET /v1/questions/stats takes at most 100 ids per call. */
    const val MAX_STATS_IDS_PER_CALL: Int = 100

    // --- Solve-rate endpoints (DESIGN.md §3.2 A2 / §3.3 B1) ---
    // POST /v1/answers — activated users only (server enforces). Batch ≤ 200.
    // Returns the list of question ids the client never needs to send again
    // (`resolvedIds`: stored in this call, already stored earlier, or blocked
    // by the owner exclusion list), or null when the call failed / was rejected
    // (caller keeps the entries queued; see WataniGatewaySync). Ids — not just
    // a count — because a retried chunk can mix already-stored and new entries,
    // and the client must drop exactly the resolved ones.
    suspend fun postAnswers(user: FirebaseUser, answers: List<JSONObject>): List<String>? {
        if (answers.isEmpty()) return emptyList()
        return submitAnswers(user, answers)
    }

    /** One /v1/answers call: null when the call failed / was rejected
     * (the caller keeps the entries queued). */
    private suspend fun submitAnswers(user: FirebaseUser, answers: List<JSONObject>): List<String>? {
        val body = JSONObject().apply {
            put("answers", org.json.JSONArray(answers))
        }
        val res = WorkerGatewayTransport.postToWorker(user, "/v1/answers", body)
        if (res.code != HTTP_OK || res.body.isNullOrBlank()) return null
        return try {
            val arr = JSONObject(res.body).optJSONArray("resolvedIds")
            if (arr == null) null else (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { s -> s.isNotBlank() } }
        } catch (_: Exception) {
            null
        }
    }

    // GET /v1/questions/stats?ids=... — activated users only. At most 100 ids
    // per call; the server returns aggregates only, and only for questions with
    // ≥ 10 attempts (below that it returns { attempts } with no percentages).
    // Unknown ids are simply absent from the map.
    suspend fun getQuestionStats(
        user: FirebaseUser,
        ids: List<String>,
    ): Map<String, UworldStatsDto> {
        if (ids.isEmpty()) return emptyMap()
        val out = mutableMapOf<String, UworldStatsDto>()
        for (chunk in ids.chunked(MAX_STATS_IDS_PER_CALL)) {
            out += fetchStatsChunk(user, chunk)
        }
        return out
    }

    /** One chunk of the stats fetch: a bad chunk (bad HTTP code, empty
     * body, malformed JSON) yields an empty map - the rest still load. */
    private suspend fun fetchStatsChunk(
        user: FirebaseUser,
        chunk: List<String>,
    ): Map<String, UworldStatsDto> {
        val res = WorkerGatewayTransport.getFromWorker(user, "/v1/questions/stats?ids=" + chunk.joinToString(","))
        if (res.code != HTTP_OK || res.body.isNullOrBlank()) return emptyMap()
        return try {
            parseStats(JSONObject(res.body).optJSONObject("stats"))
        } catch (_: Exception) {
            emptyMap() // malformed chunk: skip, keep the rest
        }
    }

    /** Parses the server's "stats" object into per-question rows.
     * Only questions with >= 10 attempts carry percentages (the server
     * omits them below that); unknown ids are simply absent. */
    private fun parseStats(stats: JSONObject?): Map<String, UworldStatsDto> {
        if (stats == null) return emptyMap()
        val out = mutableMapOf<String, UworldStatsDto>()
        val keys = stats.keys()
        while (keys.hasNext()) {
            val id = keys.next()
            val o = stats.optJSONObject(id) ?: continue
            val attempts = o.optInt("attempts", 0)
            val pct = if (o.has("percentCorrect")) o.optDouble("percentCorrect") else null
            val choices = o.optJSONArray("choicePercents")?.let { arr ->
                (0 until arr.length()).map { arr.optInt(it) }
            }
            val difficulty = o.optString("difficulty", null)
            val source = o.optString("source", null)
            out[id] = UworldStatsDto(
                peopleTaken = attempts,
                correctTaken = null, // server never exposes raw correct counts
                percentCorrect = pct,
                choicePercents = choices,
                difficulty = difficulty,
                source = source,
            )
        }
        return out
    }

}
