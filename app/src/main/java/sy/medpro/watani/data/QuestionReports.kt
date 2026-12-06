package sy.medpro.watani.data

import android.content.Context
import com.google.firebase.auth.FirebaseAuth
import org.json.JSONArray
import org.json.JSONObject
import sy.medpro.watani.BuildConfig
import java.util.UUID

/**
 * «إبلاغ عن سؤال» (1.2.74): the student's report about a question
 * that looks wrong — wrong key, spelling, unclear stem, wrong
 * options, or anything else.
 *
 * Design (follows the «زوادة الطالب» seam exactly):
 * - Local-first outbox: a report is written to the device
 *   immediately (the submit always "succeeds" locally — the
 *   network never blocks the student) and a flush sends it to
 *   the gateway when connectivity allows: at submit time and
 *   whenever a quiz opens.
 * - Identity is the Firebase ID token ONLY (the server extracts
 *   the uid from the verified token; the client never sends a
 *   uid). The payload ALSO carries the anonymous device id
 *   ([WorkerActivationApi.deviceId]) — no name, no email, no
 *   phone — so the server can count DISTINCT devices per
 *   question (one device can never inflate a question's count).
 * - The server stores one row per (questionKey, deviceId): a
 *   re-report from the same device updates the reason/comment
 *   instead of adding a second row. The owner reviews per
 *   question with its reporter count (GET /v1/admin/question-reports).
 * - Nothing goes to Telegram: reports live on the server only.
 */

/** The five report reasons, in the order the dialog shows them.
 * [serverValue] is the wire value (validated server-side). */
enum class QuestionReportReason(val serverValue: String, val arabicLabel: String) {
    WRONG_ANSWER("wrong_answer", "إجابة خاطئة"),
    SPELLING("spelling", "خطأ إملائي"),
    UNCLEAR("unclear", "سؤال غير واضح"),
    WRONG_OPTIONS("wrong_options", "خيارات خاطئة"),
    OTHER("other", "أخرى");

    companion object {
        fun fromServerValue(value: String?): QuestionReportReason? =
            entries.firstOrNull { it.serverValue == value }
    }
}

/** Maximum comment length (characters). The server enforces the
 * same cap; the dialog trims to it so the student never sees a
 * server rejection for a too-long comment. */
const val QUESTION_REPORT_MAX_COMMENT_CHARS: Int = 500

/** Maximum question-key length the server accepts. */
const val QUESTION_REPORT_MAX_KEY_CHARS: Int = 200

/** The question-text snippet shown with a report is capped at the
 * same 200 chars, so the owner can recognise the question even when
 * its key is a fallback. */
const val QUESTION_REPORT_SNIPPET_MAX_CHARS: Int = 200

data class QuestionReport(
    /** Local idempotency id (a fresh UUID per report). */
    val localId: String,
    /** The canonical question key (explanationKeyOf(id, qid), or the
     * sitting fallback when the question carries neither). */
    val questionKey: String,
    /** The question's own id field (may be blank when the key is a
     * fallback). */
    val questionId: String,
    /** The bank path the question came from (e.g.
     * dawrat_jami3at/damascus/أطفال.json), or "". */
    val sourcePath: String,
    /** Subject label shown on the card. */
    val subject: String,
    /** Quiz title (the topic/session the question was opened from). */
    val title: String,
    /** First 200 chars of the stem, so the owner can recognise the
     * question even when its key is a fallback. */
    val questionTextSnippet: String,
    val reason: QuestionReportReason,
    val comment: String,
    val appVersion: String,
    val deviceId: String,
    val createdAt: Long,
    /** True once the gateway accepted the report. */
    val sent: Boolean = false
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("localId", localId)
        put("questionKey", questionKey)
        put("questionId", questionId)
        put("sourcePath", sourcePath)
        put("subject", subject)
        put("title", title)
        put("questionTextSnippet", questionTextSnippet)
        put("reason", reason.serverValue)
        put("comment", comment)
        put("appVersion", appVersion)
        put("deviceId", deviceId)
        put("createdAt", createdAt)
        put("sent", sent)
    }

    companion object {
        fun fromJson(obj: JSONObject): QuestionReport? {
            val localId = obj.optString("localId", "")
            val questionKey = obj.optString("questionKey", "")
            val reason = QuestionReportReason.fromServerValue(obj.optString("reason", ""))
            return if (localId.isBlank() || questionKey.isBlank() || reason == null) {
                null
            } else {
                QuestionReport(
                    localId = localId,
                    questionKey = questionKey,
                    questionId = obj.optString("questionId", ""),
                    sourcePath = obj.optString("sourcePath", ""),
                    subject = obj.optString("subject", ""),
                    title = obj.optString("title", ""),
                    questionTextSnippet = obj.optString("questionTextSnippet", ""),
                    reason = reason,
                    comment = obj.optString("comment", ""),
                    appVersion = obj.optString("appVersion", ""),
                    deviceId = obj.optString("deviceId", ""),
                    createdAt = obj.optLong("createdAt", 0L),
                    sent = obj.optBoolean("sent", false)
                )
            }
        }
    }
}

/** Pure outbox transitions (unit-testable off-device, like
 * TipsOutboxLogic): one PENDING report per question — a second
 * report on the same question replaces the pending one (the
 * student's latest reason/comment wins); a SENT report is kept
 * for the record and never re-sent. */
object QuestionReportsOutboxLogic {

    /** Enqueue a report, replacing any still-pending report on
     * the same question key. Returns the new list. */
    fun enqueue(entries: List<QuestionReport>, report: QuestionReport): List<QuestionReport> {
        val kept = entries.filterNot { !it.sent && it.questionKey == report.questionKey }
        return kept + report
    }

    /** Mark a report sent (by localId). Returns the new list. */
    fun markSent(entries: List<QuestionReport>, localId: String): List<QuestionReport> =
        entries.map { if (it.localId == localId) it.copy(sent = true) else it }

    fun pending(entries: List<QuestionReport>): List<QuestionReport> =
        entries.filter { !it.sent }

    fun serialize(entries: List<QuestionReport>): String {
        val arr = JSONArray()
        entries.forEach { arr.put(it.toJson()) }
        return arr.toString()
    }

    fun deserialize(raw: String?): List<QuestionReport> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let { QuestionReport.fromJson(it) } }
        } catch (_: Exception) {
            emptyList()
        }
    }
}

/** Per-account SharedPreferences persistence for the reports
 * outbox — the same shape as the tips outbox
 * (watani_tips_outbox_<uid>). */
class QuestionReportsStore(private val context: Context) {

    private fun prefsName(): String {
        val uid = FirebaseAuth.getInstance().currentUser?.uid
        return if (uid.isNullOrBlank()) "watani_question_reports_outbox" else "watani_question_reports_outbox_$uid"
    }

    fun load(): List<QuestionReport> {
        val prefs = context.getSharedPreferences(prefsName(), Context.MODE_PRIVATE)
        return QuestionReportsOutboxLogic.deserialize(prefs.getString(KEY_OUTBOX, null))
    }

    fun save(entries: List<QuestionReport>) {
        context.getSharedPreferences(prefsName(), Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_OUTBOX, QuestionReportsOutboxLogic.serialize(entries))
            .apply()
    }

    companion object {
        private const val KEY_OUTBOX = "outbox_json"
    }
}

/** The gateway seam for question reports (the TipsGateway shape):
 * one submit call; the reply carries the HTTP code so the outbox,
 * never the student, absorbs failures. */
interface QuestionReportsGateway {
    suspend fun submit(report: QuestionReport): TipsGatewayReply
}

/** Production gateway: the signed-in Firebase user + the shared
 * worker client. Every call fails soft (negative/HTTP code in the
 * reply). The server extracts the uid from the verified token;
 * the payload carries no identity beyond the anonymous device id. */
class WorkerQuestionReportsGateway : QuestionReportsGateway {

    override suspend fun submit(report: QuestionReport): TipsGatewayReply {
        val user = FirebaseAuth.getInstance().currentUser ?: return TipsGatewayReply(-1)
        val body = JSONObject().apply {
            put("questionKey", report.questionKey)
            put("questionId", report.questionId)
            put("sourcePath", report.sourcePath)
            put("subject", report.subject)
            put("title", report.title)
            put("questionTextSnippet", report.questionTextSnippet)
            put("reason", report.reason.serverValue)
            put("comment", report.comment)
            put("appVersion", report.appVersion)
            put("deviceId", report.deviceId)
            put("clientId", report.localId)
        }
        val res = WorkerActivationApi.postToWorker(user, "/v1/question-reports", body)
        return TipsGatewayReply(res.code)
    }
}

/** Builds a report from the card context (pure apart from the
 * device id + app version reads). The comment is trimmed to the
 * server cap here so the dialog never submits an over-long one. */
// 1.2.74: the 9 params ARE the report (its 8 fields + the context
// for the device id + app version); bundling them into a params
// object would hide the build contract for no gain.
@Suppress("LongParameterList")
fun buildQuestionReport(
    questionKey: String,
    questionId: String,
    sourcePath: String,
    subject: String,
    title: String,
    questionTextSnippet: String,
    reason: QuestionReportReason,
    comment: String,
    context: Context
): QuestionReport? {
    val key = questionKey.trim().take(QUESTION_REPORT_MAX_KEY_CHARS)
    if (key.isBlank()) return null
    return QuestionReport(
        localId = UUID.randomUUID().toString(),
        questionKey = key,
        questionId = questionId.trim().take(QUESTION_REPORT_MAX_KEY_CHARS),
        sourcePath = sourcePath.trim().take(QUESTION_REPORT_MAX_KEY_CHARS),
        subject = subject.trim().take(QUESTION_REPORT_MAX_KEY_CHARS),
        title = title.trim().take(QUESTION_REPORT_MAX_KEY_CHARS),
        questionTextSnippet = questionTextSnippet.trim().take(QUESTION_REPORT_MAX_KEY_CHARS),
        reason = reason,
        comment = comment.trim().take(QUESTION_REPORT_MAX_COMMENT_CHARS),
        appVersion = BuildConfig.VERSION_NAME,
        deviceId = WorkerActivationApi.deviceId(context),
        createdAt = System.currentTimeMillis()
    )
}

/** Flushes every pending report to the gateway. A no-op (no
 * network at all) when the outbox holds nothing pending — safe
 * to call on every quiz open. Returns the number sent. */
object QuestionReportsSync {

    suspend fun flushPending(
        context: Context,
        gateway: QuestionReportsGateway = WorkerQuestionReportsGateway()
    ): Int {
        val store = QuestionReportsStore(context)
        val entries = store.load()
        val pending = QuestionReportsOutboxLogic.pending(entries)
        if (pending.isEmpty()) return 0
        var sent = 0
        var current = entries
        for (report in pending) {
            val reply = try {
                gateway.submit(report)
            } catch (_: Exception) {
                TipsGatewayReply(GATEWAY_EXCEPTION_CODE)
            }
            if (reply.isSuccess) {
                current = QuestionReportsOutboxLogic.markSent(current, report.localId)
                sent++
            } else if (reply.isAuthFailure) {
                // Signed out / token dead: stop here, keep the rest
                // pending for the next flush (after sign-in).
                break
            }
            // Any other failure (offline, 5xx): leave pending and
            // keep trying the next one — a later flush retries it.
        }
        if (sent > 0) store.save(current)
        return sent
    }
}
