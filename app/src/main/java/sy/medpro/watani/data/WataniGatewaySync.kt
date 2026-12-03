package sy.medpro.watani.data

import android.content.Context
import com.google.firebase.auth.FirebaseUser
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Migration phase 3 — user doc + progress sync on the Worker gateway
 * (GET/PUT /v1/user/me), replacing the retired Firestore sync
 * (WataniFirestoreSync — removed in the shutdown round) call-for-call.
 *
 * Semantics are copied LITERALLY from the Firestore implementation
 * (see INVENTORY.md §2.1):
 *  1. Read the doc first; when absent, create it (merge) with
 *     {name (displayName or «طبيب مقيم»), email, createdAt (millis)}.
 *  2. Bind the vault to THIS account before any stat is read or pushed
 *     ([OfflineStudyVault.switchAccount] + ensureInitialized).
 *  3. Pull BEFORE any push: a second read supplies the remote doc.
 *     Remote totals are adopted only when the remote xp wins —
 *     the judgement is on xp ALONE (same expression as the old code):
 *     when it wins, totalAnswered/totalCorrect are adopted as-is.
 *  4. Detail lists are restored on first sync only, gated on the local
 *     store being empty: mistakes (vault), favorites (prefs), notes
 *     (prefs, stored as a serialized JSON string — unchanged shape).
 *  5. Push is a partial merge (PUT /v1/user/me) of exactly the same
 *     fields the Firestore merge wrote; the mistakes list is re-read
 *     fresh from the flow after the restore step.
 *  6. After a successful push only: seed the Worker leaderboard via
 *     POST /v1/score/set — its failure is silent and never touches
 *     the sync itself (same as the old code).
 *
 * Transport: the gateway client of [WorkerActivationApi] — same
 * WORKER_BASE, same OkHttp client, same Firebase ID-token fetch
 * (getFromWorker / putToWorker / postToWorker).
 *
 * Error handling (documented choice, mirroring the old code): every
 * failure is swallowed silently — no retry is scheduled; the next
 * sync happens at the next existing trigger (sign-in / cold start,
 * quiz completion, quiz exit, and — since 1.2.15 — app
 * backgrounding). A failed pull ABORTS the sync before
 * any push, so a fresh zeroed vault can never overwrite server
 * totals. There is NO automatic fallback write to Firestore: the
 * Firestore sync object was deleted from the tree in the shutdown
 * round — this gateway path is the only user/progress sync.
 *
 * Batching gate (build 1.2.15 — free-plan ceiling): the triggers
 * invoke [ensureAndSyncUser] exactly as before, but the network sync
 * itself runs only when the pushed content actually changed since
 * the last successful push (content fingerprint, see
 * [ProgressSyncGate]) AND at least
 * [ProgressSyncGate.MIN_SYNC_INTERVAL_MS] has passed since that
 * push; otherwise the call is a local-only no-op. The vault on disk
 * stays the source of truth, so progress made between eligible
 * syncs is never lost — it is pushed by the next eligible trigger
 * (worst case the next cold start); only the leaderboard's
 * freshness lags. When a sync does run, steps 1–6 above execute
 * unchanged, and the gate state is recorded only after the push
 * lands, for exactly the values that were pushed.
 */
object WataniGatewaySync {
    // Wave5-C4: named constants (values byte-identical).
    private const val HTTP_OK = 200
    private const val XP_PER_CORRECT_ANSWER = 25

    /** Wall-clock time of the most recent failed sync attempt (0 = none); diagnostic only. */
    @Volatile var lastSyncFailureAtMs: Long = 0L

    // Build 1.2.15: per-account sync-gate state (fingerprint of the
    // last successful push + when it happened). Kept apart from the
    // vault on purpose: the vault is the progress source of truth;
    // this store only remembers what the server already has.
    private const val GATE_PREFS_NAME = "watani_sync_gate"

    private fun gatePrefs(context: Context) =
        context.applicationContext.getSharedPreferences(GATE_PREFS_NAME, Context.MODE_PRIVATE)

    private fun gateFpKey(uid: String) = "fp_$uid"

    private fun gateTsKey(uid: String) = "ts_$uid"

    private fun fingerprintOf(
        stats: OfflineStudyStats,
        favorites: List<String>,
        notesJson: String
    ): String = ProgressSyncGate.fingerprint(
        totalAnswered = stats.totalAnswered,
        totalCorrect = stats.totalCorrect,
        mistakes = stats.savedMistakes,
        favorites = favorites,
        notesJson = notesJson,
        subjectAnswered = stats.subjectAnswered,
        subjectCorrect = stats.subjectCorrect,
        dailyActivity = stats.dailyActivity
    )

    /** One gateway pull. Null = any failure (network, non-200, bad
     * body): the caller must abort the sync without pushing. */
    private data class PullResult(val exists: Boolean, val doc: JSONObject?)

    private suspend fun pull(user: FirebaseUser): PullResult? {
        val res = WorkerActivationApi.getFromWorker(user, "/v1/user/me")
        if (res.code != HTTP_OK) return null
        val root = try {
            JSONObject(res.body ?: "")
        } catch (_: Exception) {
            return null
        }
        if (!root.optBoolean("ok", false)) return null
        val exists = root.optBoolean("exists", false)
        return PullResult(exists, if (exists) root.optJSONObject("user") else null)
    }

    /** One gateway partial-merge push. True only on 200 + ok:true. */
    private suspend fun put(user: FirebaseUser, patch: JSONObject): Boolean {
        val res = WorkerActivationApi.putToWorker(user, "/v1/user/me", patch)
        if (res.code != HTTP_OK) return false
        return try {
            JSONObject(res.body ?: "").optBoolean("ok", false)
        } catch (_: Exception) {
            false
        }
    }

    @Suppress("TooGenericExceptionCaught")
    suspend fun ensureAndSyncUser(context: Context, user: FirebaseUser) = withContext(Dispatchers.IO) {
        try {
            // Build 1.2.15 gate: bind the vault and read the
            // per-account detail stores FIRST (all local), then let
            // [ProgressSyncGate] decide whether a network sync is due
            // at all. Binding ahead of the first pull changes nothing
            // in the steps below: the old order pulled the server doc
            // first, but no stat was read or pushed before binding
            // either way — and the pull still precedes any push.
            OfflineStudyVault.switchAccount(context, user.uid)
            OfflineStudyVault.ensureInitialized(context)

            // Favorites/notes are per-account too (same leak class).
            val favsPrefsName = if (user.uid.isBlank()) "watani_favorites" else "watani_favorites_${user.uid}"
            val favsPrefs = context.getSharedPreferences(favsPrefsName, Context.MODE_PRIVATE)
            var favs = favsPrefs.getStringSet("fav_list", emptySet())?.toList() ?: emptyList()

            val notesPrefsName = if (user.uid.isBlank()) "watani_notes" else "watani_notes_${user.uid}"
            val notesPrefs = context.getSharedPreferences(notesPrefsName, Context.MODE_PRIVATE)
            var notesJson = notesPrefs.getString("notes_json", "[]") ?: "[]"

            val gate = gatePrefs(context)
            if (!ProgressSyncGate.shouldSync(
                    fingerprintOf(OfflineStudyVault.statsFlow.value, favs, notesJson),
                    gate.getString(gateFpKey(user.uid), null),
                    gate.getLong(gateTsKey(user.uid), 0L),
                    System.currentTimeMillis()
                )
            ) {
                // Clean (nothing new since the last successful push)
                // or dirty but inside the minimum interval: no network
                // at all. Deferred progress stays in the vault and is
                // pushed by the next eligible trigger.
                return@withContext
            }

            // 1) Ensure the doc exists (create with merge when absent).
            val firstPull = pull(user) ?: return@withContext
            if (!firstPull.exists) {
                val initialData = JSONObject().apply {
                    put("name", user.displayName ?: "طبيب مقيم")
                    put("email", user.email ?: "")
                    put("createdAt", System.currentTimeMillis())
                }
                if (!put(user, initialData)) return@withContext
            }

            // (The account binding already happened at the gate above:
            // the vault belongs to THIS user before any stat is read
            // or pushed — otherwise the device's previous account
            // progress would be pushed to the new account.)
            val statsBeforePull = OfflineStudyVault.statsFlow.value

            // Pull remote FIRST: a fresh per-uid vault starts at zero, so
            // the account's own server totals must be restored BEFORE
            // anything is pushed — pushing first would overwrite the
            // server totals with zero. Only higher remote totals win.
            val remoteData = pull(user)?.doc ?: return@withContext
            // عدّادات الأدوات (1.2.54): النسخة الخادمية تُطوى محليًا
            // بالأعلى لكل أداة (رتيبة — لا تنقص أبدًا)، والدفع بالأسفل
            // يحمل اللقطة المحلية ضمن وثيقة التقدم نفسها.
            ToolUsageStore.applyRemoteMax(context, remoteData.optJSONObject("toolUsage"))
            val remoteXp = if (remoteData.has("xp") && !remoteData.isNull("xp")) {
                remoteData.optLong("xp", 0L)
            } else {
                0L
            }
            if (remoteXp > statsBeforePull.totalCorrect * XP_PER_CORRECT_ANSWER) {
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
            val stats = OfflineStudyVault.statsFlow.value

            // (Favorites/notes were already read at the gate above —
            // same per-account stores; the restores below may refill
            // them from the server copies.)

            // Restore the account's own detail lists on first sync only:
            // the local stores are empty on a fresh per-uid vault, so the
            // server copies refill them — and the push below then keeps
            // them instead of overwriting the cloud lists with empty ones.
            if (stats.savedMistakes.isEmpty()) {
                val remoteMistakesArr = remoteData.optJSONArray("mistakes")
                val remoteMistakes = buildList {
                    if (remoteMistakesArr != null) {
                        for (i in 0 until remoteMistakesArr.length()) {
                            val m = remoteMistakesArr.optJSONObject(i) ?: continue
                            val mistakeId = m.optString("id", "")
                            if (mistakeId.isEmpty()) continue
                            try {
                                add(
                                    SavedMistakeItem(
                                        id = mistakeId,
                                        subjectTitle = m.optString("subjectTitle", ""),
                                        questionText = m.optString("questionText", ""),
                                        selectedAnswer = m.optString("selectedAnswer", ""),
                                        correctAnswer = m.optString("correctAnswer", ""),
                                        explanation = m.optString("explanation", ""),
                                        timestamp = m.optLong("timestamp", 0L)
                                    )
                                )
                            } catch (_: Exception) {
                                // Skip the malformed item, like the old mapNotNull.
                            }
                        }
                    }
                }
                if (remoteMistakes.isNotEmpty()) OfflineStudyVault.adoptRemoteMistakes(context, remoteMistakes)
            }
            if (favs.isEmpty()) {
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
                    favs = remoteFavs
                }
            }
            if (notesJson.isBlank() || notesJson == "[]") {
                val remoteNotes = remoteData.optString("notes", "")
                if (remoteNotes.isNotBlank() && remoteNotes != "[]") {
                    notesPrefs.edit().putString("notes_json", remoteNotes).apply()
                    notesJson = remoteNotes
                }
            }

            // Subject performance / daily activity (monthly Telegram
            // study reports): same first-sync restore rule as the detail
            // lists above — the server copies are adopted only while the
            // local maps are empty, so newer local data is never
            // overwritten. Read fresh from the flow: the restores above
            // may have changed the vault since `stats` was captured.
            run {
                val fresh = OfflineStudyVault.statsFlow.value
                var adoptAns: Map<String, Int>? = null
                var adoptCor: Map<String, Int>? = null
                var adoptDaily: Map<String, Int>? = null
                if (fresh.subjectAnswered.isEmpty() && fresh.subjectCorrect.isEmpty()) {
                    val perf = remoteData.optJSONObject("subjectPerformance")
                    if (perf != null) {
                        val ansMap = mutableMapOf<String, Int>()
                        val corMap = mutableMapOf<String, Int>()
                        perf.optJSONObject("answered")?.let { o ->
                            o.keys().forEach { k -> ansMap[k] = o.optInt(k, 0) }
                        }
                        perf.optJSONObject("correct")?.let { o ->
                            o.keys().forEach { k -> corMap[k] = o.optInt(k, 0) }
                        }
                        if (ansMap.isNotEmpty() || corMap.isNotEmpty()) {
                            adoptAns = ansMap
                            adoptCor = corMap
                        }
                    }
                }
                if (fresh.dailyActivity.isEmpty()) {
                    remoteData.optJSONObject("dailyActivity")?.let { dailyObj ->
                        if (dailyObj.length() > 0) {
                            val dailyMap = mutableMapOf<String, Int>()
                            dailyObj.keys().forEach { k -> dailyMap[k] = dailyObj.optInt(k, 0) }
                            if (dailyMap.isNotEmpty()) adoptDaily = dailyMap
                        }
                    }
                }
                if (adoptAns != null || adoptCor != null || adoptDaily != null) {
                    OfflineStudyVault.adoptRemoteSubjectStats(context, adoptAns, adoptCor, adoptDaily)
                }
            }

            // Fresh flow read: the detail-pull above may have restored the
            // mistakes list into the vault — pushing the stale copy would
            // overwrite the cloud list with empty.
            val pushedMistakes = OfflineStudyVault.statsFlow.value.savedMistakes
            val mistakesArr = JSONArray()
            pushedMistakes.forEach { m ->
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
            favs.forEach { favsArr.put(it) }

            // Subject performance + daily activity for the monthly
            // Telegram study reports — read fresh from the flow (the
            // restore above may have just adopted the server copies, and
            // pushing stale empty maps would erase them server-side).
            val freshStats = OfflineStudyVault.statsFlow.value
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

            val syncJson = JSONObject().apply {
                put("totalAnswered", stats.totalAnswered)
                put("totalCorrect", stats.totalCorrect)
                put("xp", stats.totalCorrect * XP_PER_CORRECT_ANSWER)
                put("mistakes", mistakesArr)
                put("favorites", favsArr)
                put("notes", notesJson)
                put("subjectPerformance", subjectPerfJson)
                put("dailyActivity", dailyActivityJson)
                put("toolUsage", ToolUsageStore.snapshotJson(context))
                put("lastSyncedAt", System.currentTimeMillis())
            }

            if (!put(user, syncJson)) return@withContext

            // Build 1.2.15: record the gate state ONLY here — after
            // the push actually landed — and for exactly the values
            // that were pushed (the live flow may already hold newer
            // progress; that must stay "dirty" for the next trigger).
            // commit() on this IO thread: if the process is killed
            // right after the push, a persisted gate state merely
            // skips a duplicate sync, and a lost one costs only an
            // idempotent re-push — never progress.
            gate.edit()
                .putString(
                    gateFpKey(user.uid),
                    ProgressSyncGate.fingerprint(
                        totalAnswered = stats.totalAnswered,
                        totalCorrect = stats.totalCorrect,
                        mistakes = pushedMistakes,
                        favorites = favs,
                        notesJson = notesJson,
                        subjectAnswered = freshStats.subjectAnswered,
                        subjectCorrect = freshStats.subjectCorrect,
                        dailyActivity = freshStats.dailyActivity
                    )
                )
                .putLong(gateTsKey(user.uid), System.currentTimeMillis())
                .commit()

            // تثبيت النقاط على الـWorker (بذر الصدارة الجديدة؛ فشلها صامت ولا يمس المزامنة)
            try {
                val xp = stats.totalCorrect * XP_PER_CORRECT_ANSWER
                WorkerActivationApi.postToWorker(user, "/v1/score/set", JSONObject().put("points", xp))
            } catch (_: Exception) {
            }
        } catch (e: Exception) {
            // Catch convention (docs/CATCH_CONVENTION.md §1.2/2): a sync
            // failure is never silent — structured log only. Behaviour is
            // unchanged: the gate fingerprint is written only after a
            // successful put (above), so a later trigger retries the
            // idempotent push in full.
            android.util.Log.w("WataniGatewaySync", "progress sync failed", e)
            lastSyncFailureAtMs = System.currentTimeMillis()
        }
    }
}
