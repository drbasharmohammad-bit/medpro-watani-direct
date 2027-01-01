package sy.medpro.watani.data

import android.content.Context
import com.google.firebase.auth.FirebaseAuth
import org.json.JSONArray
import org.json.JSONObject

/**
 * «حفظ السؤال» (1.2.76) — LOCAL-ONLY, for the student himself.
 *
 * The owner ordered a save-question action on the question card
 * plus a «Saved questions» list the student can open and review
 * from. The app already had a «Favorite» heart (fav_list) — but
 * its list shows only the raw question id and tapping a row does
 * NOT open the question, so the save → review flow did not exist
 * end to end. This store is the missing half: each saved question
 * carries its FULL re-askable payload (stem, options, correct
 * indices, explanation — the same pattern as MistakeEntry in the
 * mistakes bank), so the saved list always opens, even offline
 * and even if the section is not downloaded.
 *
 * LOCAL-ONLY by design: the store lives in a per-account
 * SharedPreferences file on the device (same account-binding
 * pattern as the mistakes bank). It is NEVER synced, never sent
 * to the gateway — unlike fav_list, which the gateway sync reads.
 * The heart / «المفضلة» feature is untouched.
 */

/** One saved question with everything needed to re-ask it
 * offline. Built by [sy.medpro.watani.ui.quiz.buildSavedQuestion]
 * from the question card; [toDto] rebuilds the question exactly
 * as the shared QuestionCard expects it. */
data class SavedQuestion(
    val key: String,
    val questionId: String,
    val sourcePath: String,
    val subject: String,
    val title: String,
    val stem: String,
    val options: List<String>,
    val correctIndices: List<Int>,
    val explanation: String,
    val whyCorrect: String?,
    val whyWrong: Map<String, String>?,
    val summary: String?,
    val zubda: String?,
    val ltr: Boolean,
    val savedAt: Long
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("key", key)
        put("questionId", questionId)
        put("sourcePath", sourcePath)
        put("subject", subject)
        put("title", title)
        put("stem", stem)
        put("options", JSONArray(options))
        put("correctIndices", JSONArray(correctIndices))
        put("explanation", explanation)
        if (whyCorrect != null) put("whyCorrect", whyCorrect)
        if (whyWrong != null) {
            val map = JSONObject()
            whyWrong.forEach { (k, v) -> map.put(k, v) }
            put("whyWrong", map)
        }
        if (summary != null) put("summary", summary)
        if (zubda != null) put("zubda", zubda)
        put("ltr", ltr)
        put("savedAt", savedAt)
    }

    /** Rebuilds the question exactly as the shared QuestionCard
     * expects it, so a saved question renders (and reveals its
     * explanation) identically to the original quiz. */
    fun toDto(): QuestionDto = QuestionDto(
        id = questionId.ifBlank { null },
        text = stem,
        options = options,
        optionLabels = null,
        correct = null,
        correctIndices = correctIndices,
        explanation = explanation.ifBlank { null },
        whyCorrect = whyCorrect,
        whyWrong = whyWrong,
        summary = summary,
        zubda = zubda,
        years = null,
        source = null,
        session = null,
        topics = null,
        free = null,
        qid = null
    )

    companion object {
        fun fromJson(obj: JSONObject): SavedQuestion? {
            val key = obj.optString("key", "")
            val stem = obj.optString("stem", "")
            if (key.isBlank() || stem.isBlank()) return null
            val optionsArr = obj.optJSONArray("options")
            val options = if (optionsArr == null) {
                emptyList()
            } else {
                // Null elements become "" (never dropped): dropping
                // would shift every later index and break the
                // positional correctIndices — same rule as
                // safeOptionTexts (crash fix 1.2.75, Bug 1).
                (0 until optionsArr.length()).map { i -> optionsArr.optString(i, "") }
            }
            val indicesArr = obj.optJSONArray("correctIndices")
            val correctIndices = if (indicesArr == null) {
                emptyList()
            } else {
                (0 until indicesArr.length()).mapNotNull { i ->
                    (indicesArr.opt(i) as? Number)?.toInt()?.takeIf { it >= 0 }
                }
            }
            val whyWrongObj = obj.optJSONObject("whyWrong")
            val whyWrong = if (whyWrongObj == null) {
                null
            } else {
                val map = mutableMapOf<String, String>()
                val keys = whyWrongObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    map[k] = whyWrongObj.optString(k, "")
                }
                map
            }
            return SavedQuestion(
                key = key,
                questionId = obj.optString("questionId", ""),
                sourcePath = obj.optString("sourcePath", ""),
                subject = obj.optString("subject", ""),
                title = obj.optString("title", ""),
                stem = stem,
                options = options,
                correctIndices = correctIndices,
                explanation = obj.optString("explanation", ""),
                whyCorrect = obj.optString("whyCorrect", "").ifBlank { null },
                whyWrong = whyWrong,
                summary = obj.optString("summary", "").ifBlank { null },
                zubda = obj.optString("zubda", "").ifBlank { null },
                ltr = obj.optBoolean("ltr", false),
                savedAt = obj.optLong("savedAt", 0L)
            )
        }
    }
}

/** Local saved questions: a per-account SharedPreferences JSON
 * list (one row per question — the same per-account scoping as
 * the mistakes bank, so saved questions belong to the signed-in
 * student). No network is involved anywhere in this class:
 * nothing here is ever uploaded or synced. */
class SavedQuestionsStore(
    private val context: Context,
    private val prefsBase: String = "watani_saved_questions"
) {

    /** The saved question for this key, or null. */
    fun get(key: String): SavedQuestion? =
        load().firstOrNull { it.key == key }

    fun hasSaved(key: String): Boolean = get(key) != null

    /** All saved questions, newest first. */
    fun list(): List<SavedQuestion> =
        load().sortedByDescending { it.savedAt }

    fun load(): List<SavedQuestion> {
        val prefs = context.getSharedPreferences(prefsName(), Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_ENTRIES, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let { SavedQuestion.fromJson(it) } }
        } catch (_: Exception) {
            emptyList()
        }
    }

    /** Saves (or replaces) the entry for its question. */
    fun save(entry: SavedQuestion) {
        val current = load().toMutableList()
        current.removeAll { it.key == entry.key }
        current.add(entry)
        saveAll(current)
    }

    /** Removes the saved question. Returns true when one
     * existed. */
    fun delete(key: String): Boolean {
        val current = load().toMutableList()
        if (current.none { it.key == key }) return false
        current.removeAll { it.key == key }
        saveAll(current)
        return true
    }

    /** Toggles the entry: saves it when absent, deletes it when
     * present. Returns true when the question is saved after
     * the toggle. */
    fun toggle(entry: SavedQuestion): Boolean {
        return if (hasSaved(entry.key)) {
            delete(entry.key)
            false
        } else {
            save(entry)
            true
        }
    }

    private fun saveAll(entries: List<SavedQuestion>) {
        val arr = JSONArray()
        entries.forEach { arr.put(it.toJson()) }
        context.getSharedPreferences(prefsName(), Context.MODE_PRIVATE)
            .edit().putString(KEY_ENTRIES, arr.toString()).apply()
    }

    private fun prefsName(): String {
        // Defensive: FirebaseAuth.getInstance() throws when no
        // FirebaseApp is initialised (e.g. unit tests) — a
        // local-only list must never crash on that.
        val uid = try {
            FirebaseAuth.getInstance().currentUser?.uid
        } catch (_: Exception) {
            null
        }
        return if (uid.isNullOrBlank()) prefsBase else "${prefsBase}_$uid"
    }

    companion object {
        private const val KEY_ENTRIES = "entries_json"

        /** «المفضلة» payload store (1.2.119): same full-payload
         * rows as saved questions, in their own per-account
         * file, so a hearted question opens from its list. */
        fun favorites(context: Context): SavedQuestionsStore =
            SavedQuestionsStore(context, "watani_favorite_questions")
    }
}
