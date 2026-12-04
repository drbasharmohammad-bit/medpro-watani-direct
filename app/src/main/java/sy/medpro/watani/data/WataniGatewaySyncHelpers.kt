package sy.medpro.watani.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/** Batch 5.6 extraction from [WataniGatewaySync.ensureAndSyncUser]:
 * the restore / push-payload / gate-record blocks, verbatim, as
 * top-level helpers in the same package. The sync's step order and
 * every pushed field are unchanged. */

/** The per-account local detail stores read at the sync gate. */
internal data class GatewayLocalDetails(
    val favs: List<String>,
    val favsPrefs: SharedPreferences,
    val notesJson: String,
    val notesPrefs: SharedPreferences
)

/** Reads the per-account favorites/notes stores (same names as the
 * host read inline before the extraction). */
internal fun readLocalDetails(context: Context, uid: String): GatewayLocalDetails {
    val favsPrefsName = if (uid.isBlank()) "watani_favorites" else "watani_favorites_${uid}"
    val favsPrefs = context.getSharedPreferences(favsPrefsName, Context.MODE_PRIVATE)
    val favs = favsPrefs.getStringSet("fav_list", emptySet())?.toList() ?: emptyList()
    val notesPrefsName = if (uid.isBlank()) "watani_notes" else "watani_notes_${uid}"
    val notesPrefs = context.getSharedPreferences(notesPrefsName, Context.MODE_PRIVATE)
    val notesJson = notesPrefs.getString("notes_json", "[]") ?: "[]"
    return GatewayLocalDetails(favs, favsPrefs, notesJson, notesPrefs)
}

/** Adopts the remote totals when the remote xp wins (judged on xp
 * ALONE, the original expression), as-is. */
internal fun adoptRemoteTotalsIfWinning(
    context: Context,
    remoteData: JSONObject,
    statsBeforePull: OfflineStudyStats
) {
    val remoteXp = if (remoteData.has("xp") && !remoteData.isNull("xp")) {
        remoteData.optLong("xp", 0L)
    } else {
        0L
    }
    if (remoteXp > statsBeforePull.totalCorrect * WataniGatewaySync.XP_PER_CORRECT_ANSWER) {
        val rAns = (if (remoteData.has("totalAnswered") && !remoteData.isNull("totalAnswered")) {
            remoteData.optLong("totalAnswered")
        } else {
            statsBeforePull.totalAnswered.toLong()
        }).toInt()
        val rCor = (if (remoteData.has("totalCorrect") && !remoteData.isNull("totalCorrect")) {
            remoteData.optLong("totalCorrect")
        } else {
            statsBeforePull.totalCorrect.toLong()
        }).toInt()
        OfflineStudyVault.adoptRemoteTotals(context, rAns, rCor)
    }
}

/** One remote mistake entry, or null when malformed/id-less (the
 * loop that calls this keeps no jump statements of its own). */
internal fun parseRemoteMistake(m: JSONObject?): SavedMistakeItem? {
    val mistakeId = m?.optString("id", "").orEmpty()
    return if (m == null || mistakeId.isEmpty()) {
        null
    } else {
        try {
            SavedMistakeItem(
                id = mistakeId,
                subjectTitle = m.optString("subjectTitle", ""),
                questionText = m.optString("questionText", ""),
                selectedAnswer = m.optString("selectedAnswer", ""),
                correctAnswer = m.optString("correctAnswer", ""),
                explanation = m.optString("explanation", ""),
                timestamp = m.optLong("timestamp", 0L)
            )
        } catch (_: Exception) {
            // Skip the malformed item, like the old mapNotNull.
            null
        }
    }
}

/** Restores the account's mistakes list on first sync only (local
 * store empty), exactly as the host did inline. */
internal fun restoreRemoteMistakes(context: Context, remoteData: JSONObject) {
    val stats = OfflineStudyVault.statsFlow.value
    if (stats.savedMistakes.isEmpty()) {
        val remoteMistakesArr = remoteData.optJSONArray("mistakes")
        val remoteMistakes = buildList {
            if (remoteMistakesArr != null) {
                for (i in 0 until remoteMistakesArr.length()) {
                    parseRemoteMistake(remoteMistakesArr.optJSONObject(i))?.let { add(it) }
                }
            }
        }
        if (remoteMistakes.isNotEmpty()) OfflineStudyVault.adoptRemoteMistakes(context, remoteMistakes)
    }
}

/** Restores favorites/notes on first sync only; returns the
 * (possibly refilled) favorites list and notes JSON. */
internal fun restoreRemoteDetails(
    favsPrefs: SharedPreferences,
    notesPrefs: SharedPreferences,
    remoteData: JSONObject,
    favs: List<String>,
    notesJson: String
): Pair<List<String>, String> {
    var restoredFavs = favs
    var restoredNotes = notesJson
    if (restoredFavs.isEmpty()) {
        val remoteFavsArr = remoteData.optJSONArray("favorites")
        val remoteFavs = buildList {
            if (remoteFavsArr != null) {
                for (i in 0 until remoteFavsArr.length()) {
                    (remoteFavsArr.opt(i) as? String)?.let { add(it) }
                }
            }
        }
        if (remoteFavs.isNotEmpty()) {
            favsPrefs.edit().putStringSet("fav_list", remoteFavs.toSet()).apply()
            restoredFavs = remoteFavs
        }
    }
    if (restoredNotes.isBlank() || restoredNotes == "[]") {
        val remoteNotes = remoteData.optString("notes", "")
        if (remoteNotes.isNotBlank() && remoteNotes != "[]") {
            notesPrefs.edit().putString("notes_json", remoteNotes).apply()
            restoredNotes = remoteNotes
        }
    }
    return Pair(restoredFavs, restoredNotes)
}

/** Subject performance / daily activity first-sync restore: the
 * server copies are adopted only while the local maps are empty. */
internal fun restoreSubjectStats(context: Context, remoteData: JSONObject) {
    val fresh = OfflineStudyVault.statsFlow.value
    var adoptAns: Map<String, Int>? = null
    var adoptCor: Map<String, Int>? = null
    var adoptDaily: Map<String, Int>? = null
    if (fresh.subjectAnswered.isEmpty() && fresh.subjectCorrect.isEmpty()) {
        val parsed = parseSubjectPerformance(remoteData.optJSONObject("subjectPerformance"))
        if (parsed != null) {
            adoptAns = parsed.first
            adoptCor = parsed.second
        }
    }
    if (fresh.dailyActivity.isEmpty()) {
        adoptDaily = parseDailyActivity(remoteData.optJSONObject("dailyActivity"))
    }
    if (adoptAns != null || adoptCor != null || adoptDaily != null) {
        OfflineStudyVault.adoptRemoteSubjectStats(context, adoptAns, adoptCor, adoptDaily)
    }
}

/** The remote subjectPerformance maps (answered + correct), or
 * null when absent or both empty — verbatim from
 * restoreSubjectStats. */
private fun parseSubjectPerformance(perf: JSONObject?): Pair<Map<String, Int>, Map<String, Int>>? {
    if (perf == null) return null
    val ansMap = mutableMapOf<String, Int>()
    val corMap = mutableMapOf<String, Int>()
    val answered = perf.optJSONObject("answered")
    if (answered != null) {
        answered.keys().forEach { k -> ansMap[k] = answered.optInt(k, 0) }
    }
    val correct = perf.optJSONObject("correct")
    if (correct != null) {
        correct.keys().forEach { k -> corMap[k] = correct.optInt(k, 0) }
    }
    return if (ansMap.isNotEmpty() || corMap.isNotEmpty()) Pair(ansMap, corMap) else null
}

/** The remote dailyActivity map, or null when absent/empty —
 * verbatim from restoreSubjectStats. */
private fun parseDailyActivity(dailyObj: JSONObject?): Map<String, Int>? {
    if (dailyObj == null || dailyObj.length() == 0) return null
    val dailyMap = mutableMapOf<String, Int>()
    dailyObj.keys().forEach { k -> dailyMap[k] = dailyObj.optInt(k, 0) }
    return if (dailyMap.isNotEmpty()) dailyMap else null
}

/** The values one sync round pushes (captured fresh from the flow
 * after the restores, so a stale copy never overwrites the cloud). */
internal data class GatewaySyncSnapshot(
    val stats: OfflineStudyStats,
    val freshStats: OfflineStudyStats,
    val pushedMistakes: List<SavedMistakeItem>,
    val favs: List<String>,
    val notesJson: String
)

/** Builds the partial-merge push document, field for field as the
 * host built it inline. */
internal fun buildSyncJson(context: Context, snapshot: GatewaySyncSnapshot): JSONObject {
    val stats = snapshot.stats
    val freshStats = snapshot.freshStats
    val mistakesArr = JSONArray()
    snapshot.pushedMistakes.forEach { m ->
        mistakesArr.put(
            JSONObject().apply {
                put("id", m.id)
                put("subjectTitle", m.subjectTitle)
                put("questionText", m.questionText)
                put("selectedAnswer", m.selectedAnswer)
                put("correctAnswer", m.correctAnswer)
                put("explanation", m.explanation)
                put("timestamp", m.timestamp)
            }
        )
    }
    val favsArr = JSONArray()
    snapshot.favs.forEach { favsArr.put(it) }

    // Subject performance + daily activity for the monthly
    // Telegram study reports — read fresh from the flow (the
    // restore above may have just adopted the server copies, and
    // pushing stale empty maps would erase them server-side).
    val subjectPerfJson = JSONObject().apply {
        put("answered", JSONObject().apply {
            freshStats.subjectAnswered.forEach { (k, v) -> put(k, v) }
        })
        put("correct", JSONObject().apply {
            freshStats.subjectCorrect.forEach { (k, v) -> put(k, v) }
        })
    }
    val dailyActivityJson = JSONObject().apply {
        freshStats.dailyActivity.forEach { (k, v) -> put(k, v) }
    }

    return JSONObject().apply {
        put("totalAnswered", stats.totalAnswered)
        put("totalCorrect", stats.totalCorrect)
        put("xp", stats.totalCorrect * WataniGatewaySync.XP_PER_CORRECT_ANSWER)
        put("mistakes", mistakesArr)
        put("favorites", favsArr)
        put("notes", snapshot.notesJson)
        put("subjectPerformance", subjectPerfJson)
        put("dailyActivity", dailyActivityJson)
        put("toolUsage", ToolUsageStore.snapshotJson(context))
        put("lastSyncedAt", System.currentTimeMillis())
    }
}

/** Records the gate state after a landed push, for exactly the
 * values that were pushed. commit() on the IO thread: if the
 * process is killed right after the push, a persisted gate state
 * merely skips a duplicate sync, and a lost one costs only an
 * idempotent re-push — never progress. */
internal fun recordSyncGate(gate: SharedPreferences, uid: String, snapshot: GatewaySyncSnapshot) {
    val stats = snapshot.stats
    val freshStats = snapshot.freshStats
    gate.edit()
        .putString(
            "fp_$uid",
            ProgressSyncGate.fingerprint(
                totalAnswered = stats.totalAnswered,
                totalCorrect = stats.totalCorrect,
                mistakes = snapshot.pushedMistakes,
                favorites = snapshot.favs,
                notesJson = snapshot.notesJson,
                subjectAnswered = freshStats.subjectAnswered,
                subjectCorrect = freshStats.subjectCorrect,
                dailyActivity = freshStats.dailyActivity
            )
        )
        .putLong("ts_$uid", System.currentTimeMillis())
        .commit()
}
