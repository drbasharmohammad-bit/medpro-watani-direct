package sy.medpro.watani.data

import android.content.Context
import com.google.firebase.auth.FirebaseAuth
import org.json.JSONArray
import org.json.JSONObject

/**
 * «ملاحظة كتابية على سؤال» (1.2.76) — LOCAL-ONLY, for the
 * student himself. The written companion to the voice note
 * (QuestionVoiceNotes.kt, 1.2.74): the student types a short
 * note on any question — a reminder, a trap, a one-line summary
 * — and reads it when he revises the question.
 *
 * Same privacy rule as the voice note (owner correction 15:06,
 * 5 Dec 2026): the note lives ONLY on the student's device (a
 * per-account SharedPreferences JSON list). NOTHING about a text
 * note ever leaves the device — no upload, no server row, no
 * owner review. The owner does NOT review notes.
 *
 * Cap: 500 characters (the same cap as a report comment —
 * QUESTION_REPORT_MAX_COMMENT_CHARS) so one note can never
 * bloat the local list. One note per question: saving again
 * replaces the old text.
 */

/** A written note is at most 500 characters. */
const val TEXT_NOTE_MAX_CHARS: Int = 500

/** A written note saved LOCALLY on the student's device, tied
 * to one question (one note per question — saving again
 * replaces the old text). NOTHING about a text note ever
 * leaves the device: no upload, no server row, no owner
 * review (same rule as the voice note). */
data class TextNote(
    val questionKey: String,
    val questionId: String,
    val sourcePath: String,
    val subject: String,
    val title: String,
    val text: String,
    val updatedAt: Long
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("questionKey", questionKey)
        put("questionId", questionId)
        put("sourcePath", sourcePath)
        put("subject", subject)
        put("title", title)
        put("text", text)
        put("updatedAt", updatedAt)
    }

    companion object {
        fun fromJson(obj: JSONObject): TextNote? {
            val questionKey = obj.optString("questionKey", "")
            val text = obj.optString("text", "")
            if (questionKey.isBlank() || text.isBlank()) return null
            return TextNote(
                questionKey = questionKey,
                questionId = obj.optString("questionId", ""),
                sourcePath = obj.optString("sourcePath", ""),
                subject = obj.optString("subject", ""),
                title = obj.optString("title", ""),
                text = text,
                updatedAt = obj.optLong("updatedAt", 0L)
            )
        }
    }
}

/** Local text notes: a per-account SharedPreferences JSON list
 * (one row per question — the same per-account scoping as the
 * voice-note store, so a note belongs to the signed-in
 * student). No network is involved anywhere in this class:
 * nothing here is ever uploaded. */
class TextNoteStore(private val context: Context) {

    /** The saved note for this question, or null. */
    fun get(questionKey: String): TextNote? =
        load().firstOrNull { it.questionKey == questionKey }

    fun hasNote(questionKey: String): Boolean = get(questionKey) != null

    /** All saved notes, newest first. */
    fun list(): List<TextNote> =
        load().sortedByDescending { it.updatedAt }

    fun load(): List<TextNote> {
        val prefs = context.getSharedPreferences(prefsName(), Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_NOTES, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let { TextNote.fromJson(it) } }
        } catch (_: Exception) {
            emptyList()
        }
    }

    /** Saves (or replaces) the note for its question. */
    fun save(note: TextNote) {
        val current = load().toMutableList()
        current.removeAll { it.questionKey == note.questionKey }
        current.add(note)
        saveAll(current)
    }

    /** Deletes the note for a question. Returns true when a
     * note existed. */
    fun delete(questionKey: String): Boolean {
        val current = load().toMutableList()
        if (current.none { it.questionKey == questionKey }) return false
        current.removeAll { it.questionKey == questionKey }
        saveAll(current)
        return true
    }

    private fun saveAll(entries: List<TextNote>) {
        val arr = JSONArray()
        entries.forEach { arr.put(it.toJson()) }
        context.getSharedPreferences(prefsName(), Context.MODE_PRIVATE)
            .edit().putString(KEY_NOTES, arr.toString()).apply()
    }

    private fun prefsName(): String {
        // Defensive: FirebaseAuth.getInstance() throws when no
        // FirebaseApp is initialised (e.g. unit tests) — a
        // local-only note must never crash on that.
        val uid = try {
            FirebaseAuth.getInstance().currentUser?.uid
        } catch (_: Exception) {
            null
        }
        return if (uid.isNullOrBlank()) "watani_text_notes" else "watani_text_notes_$uid"
    }

    companion object {
        private const val KEY_NOTES = "notes_json"
    }
}

/** The question a text note belongs to — the five identity
 * fields the feedback context carries. Bundled so
 * [buildTextNote] stays under detekt's LongParameterList cap. */
data class TextNoteTarget(
    val questionKey: String,
    val questionId: String,
    val sourcePath: String,
    val subject: String,
    val title: String
)

/** Builds a local text-note row for the given text. Returns
 * null when the text is blank (the caller deletes the note
 * instead) or the key is blank — the caller shows nothing, it
 * never crashes. The text is trimmed and capped at
 * [TEXT_NOTE_MAX_CHARS]; the row is saved locally by
 * [TextNoteStore.save] and is never sent anywhere. */
fun buildTextNote(target: TextNoteTarget, text: String): TextNote? {
    val key = target.questionKey.trim().take(QUESTION_REPORT_MAX_KEY_CHARS)
    val clean = text.trim().take(TEXT_NOTE_MAX_CHARS)
    if (key.isBlank() || clean.isBlank()) return null
    return TextNote(
        questionKey = key,
        questionId = target.questionId.trim().take(QUESTION_REPORT_MAX_KEY_CHARS),
        sourcePath = target.sourcePath.trim().take(QUESTION_REPORT_MAX_KEY_CHARS),
        subject = target.subject.trim().take(QUESTION_REPORT_MAX_KEY_CHARS),
        title = target.title.trim().take(QUESTION_REPORT_MAX_KEY_CHARS),
        text = clean,
        updatedAt = System.currentTimeMillis()
    )
}
