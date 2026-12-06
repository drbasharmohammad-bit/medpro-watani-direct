package sy.medpro.watani.data

import android.content.Context
import com.google.firebase.auth.FirebaseUser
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
    internal const val XP_PER_CORRECT_ANSWER = 25

    /** Wall-clock time of the most recent failed sync attempt (0 = none); diagnostic only. */
    @Volatile var lastSyncFailureAtMs: Long = 0L

    // Build 1.2.15: per-account sync-gate state (fingerprint of the
    // last successful push + when it happened). Kept apart from the
    // vault on purpose: the vault is the progress source of truth;
    // this store only remembers what the server already has.

    /** One gateway pull. Null = any failure (network, non-200, bad
     * body): the caller must abort the sync without pushing. */
    private data class PullResult(val exists: Boolean, val doc: JSONObject?)

    private suspend fun pull(user: FirebaseUser): PullResult? {
        val res = WorkerActivationApi.getFromWorker(user, "/v1/user/me")
        val root = try {
            JSONObject(res.body ?: "")
        } catch (_: Exception) {
            null
        }
        return when {
            res.code != HTTP_OK -> null
            root == null -> null
            !root.optBoolean("ok", false) -> null
            else -> {
                val exists = root.optBoolean("exists", false)
                PullResult(exists, if (exists) root.optJSONObject("user") else null)
            }
        }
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

            // Solve-rate collection (DESIGN.md §3.2 A1): flush first
            // attempts recorded since the last sync. Best-effort and never
            // fatal to the sync itself: a failure leaves the entries queued
            // for the next trigger. The pending queue is itself a dirty
            // signal, so it runs before the ProgressSyncGate check below.
            flushPendingAnswers(context, user)

            // Favorites/notes are per-account too (same leak class).
            val details = readLocalDetails(context, user.uid)
            val favsPrefs = details.favsPrefs
            val notesPrefs = details.notesPrefs
            var favs = details.favs
            var notesJson = details.notesJson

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

            pullRestoreAndPush(context, user, gate, GatewayLocalState(favs, notesJson, favsPrefs, notesPrefs))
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

    /**
     * Upload first attempts recorded on this device (OfflineStudyVault queue).
     * Runs only for activated users — POST /v1/answers rejects anyone else,
     * so an unactivated account simply keeps its queue until activation.
     * Entries the server accepted are dropped from the queue; anything else
     * (network failure, rejection, partial accept) stays queued. The server
     * also dedupes per (uid, question), so a retry after a lost response is
     * harmless: the second send is ignored, not double-counted.
     */
    private suspend fun flushPendingAnswers(context: Context, user: FirebaseUser) {
        if (!WorkerActivationApi.isActivated(context)) return
        val pending = OfflineStudyVault.takePendingAnswers(context, user.uid)
        if (pending.isEmpty()) return
        // The server takes ≤ MAX_ANSWERS_PER_CALL per call; the queue is drained in chunks and
        // each chunk is dropped only after its own successful reply.
        for (chunk in pending.chunked(WorkerSolveRateApi.MAX_ANSWERS_PER_CALL)) {
            val resolved = WorkerActivationApi.postAnswers(user, chunk)
            if (resolved.isNullOrEmpty()) break
            // Drop exactly the ids the server resolved (stored now, stored
            // earlier, or owner-blocked). A retried chunk may mix already-stored
            // entries with new ones — dropping by count would drop the wrong
            // entries, and dropping nothing would retry the stored ones forever.
            OfflineStudyVault.dropUploadedAnswers(context, user.uid, resolved.toSet())
        }
    }

    /** The network round-trip after the gate opens: ensure the doc,
     * pull + restore, then push the merged snapshot and record the
     * gate. Extracted verbatim from ensureAndSyncUser (batch 5.6). */
    /** The local favorites/notes state the restore step merges. */
    private data class GatewayLocalState(
        val favs: List<String>,
        val notesJson: String,
        val favsPrefs: android.content.SharedPreferences,
        val notesPrefs: android.content.SharedPreferences
    )

    private suspend fun pullRestoreAndPush(
        context: Context,
        user: FirebaseUser,
        gate: android.content.SharedPreferences,
        local: GatewayLocalState
    ) {
        var favs = local.favs
        var notesJson = local.notesJson
        val favsPrefs = local.favsPrefs
        val notesPrefs = local.notesPrefs
        // 1) Ensure the doc exists (create with merge when absent).
        if (!ensureRemoteDoc(user)) return

        // (The account binding already happened at the gate above.)
        val statsBeforePull = OfflineStudyVault.statsFlow.value

        // Pull remote FIRST (see ensureAndSyncUser): only higher
        // remote totals win; pushing first would zero the server.
        val remoteData = pull(user)?.doc ?: return
        // عدّادات الأدوات (1.2.54): النسخة الخادمية تُطوى محليًا
        // بالأعلى لكل أداة (رتيبة — لا تنقص أبدًا)، والدفع بالأسفل
        // يحمل اللقطة المحلية ضمن وثيقة التقدم نفسها.
        ToolUsageStore.applyRemoteMax(context, remoteData.optJSONObject("toolUsage"))
        adoptRemoteTotalsIfWinning(context, remoteData, statsBeforePull)
        val stats = OfflineStudyVault.statsFlow.value

        restoreRemoteMistakes(context, remoteData)
        val restoredDetails = restoreRemoteDetails(favsPrefs, notesPrefs, remoteData, favs, notesJson)
        favs = restoredDetails.first
        notesJson = restoredDetails.second
        restoreSubjectStats(context, remoteData)

        // Fresh flow read: pushing a stale copy would overwrite
        // the cloud mistakes list with empty.
        val snapshot = GatewaySyncSnapshot(
            stats = stats,
            freshStats = OfflineStudyVault.statsFlow.value,
            pushedMistakes = OfflineStudyVault.statsFlow.value.savedMistakes,
            favs = favs,
            notesJson = notesJson
        )
        val syncJson = buildSyncJson(context, snapshot)

        if (put(user, syncJson)) {
            // Build 1.2.15: record the gate state ONLY here, after
            // the push actually landed, for exactly the pushed values.
            recordSyncGate(gate, user.uid, snapshot)

            // تثبيت النقاط على الـWorker (بذر الصدارة الجديدة؛ فشلها صامت ولا يمس المزامنة)
            try {
                val xp = stats.totalCorrect * XP_PER_CORRECT_ANSWER
                WorkerActivationApi.postToWorker(user, "/v1/score/set", JSONObject().put("points", xp))
            } catch (_: Exception) {
            }
        }
    }

    /** Step 1 of the sync: the first pull + the merge-create when the
     * doc is absent. False = abort the sync without pushing. */
    private suspend fun ensureRemoteDoc(user: FirebaseUser): Boolean {
        val firstPull = pull(user)
        return when {
            firstPull == null -> false
            !firstPull.exists -> put(
                user,
                JSONObject().apply {
                    put("name", user.displayName ?: "طبيب مقيم")
                    put("email", user.email ?: "")
                    put("createdAt", System.currentTimeMillis())
                }
            )
            else -> true
        }
    }

}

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
