package sy.medpro.watani.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * The JSON codec + cap guard of the mistakes bank, split out of
 * [MistakesBank] (which keeps the store itself): entries persist
 * as one JSON array in the per-account prefs file, and the cap
 * guard keeps the store bounded. Pure transformations — the
 * caller ([MistakesBank]) holds the lock and the prefs handle.
 */
internal object MistakeEntryCodec {
    private const val MAX_ENTRIES = 1000

    /** Cap guard: mastered items are evicted first (oldest miss first),
     * then the stalest active items. Keeps the store bounded no matter
     * how many quizzes the student takes. */
    internal fun trimLocked(list: MutableList<MistakeEntry>) {
        while (list.size > MAX_ENTRIES) {
            val victim = list.filter { it.mastered }.minByOrNull { it.lastWrongAt }
                ?: list.minByOrNull { it.lastWrongAt }
                ?: return
            list.remove(victim)
        }
    }

    internal fun serializeEntries(entries: List<MistakeEntry>): String {
        val arr = JSONArray()
        entries.forEach { e ->
            val o = JSONObject()
            o.put("key", e.key)
            o.put("bank", e.bank)
            o.put("file", e.file)
            o.put("questionId", e.questionId)
            o.put("subject", e.subject)
            o.put("stem", e.stem)
            val opts = JSONArray()
            e.options.forEach { opts.put(it) }
            o.put("options", opts)
            o.put("correctIndex", e.correctIndex)
            o.put("explanation", e.explanation)
            o.put("whyCorrect", e.whyCorrect ?: JSONObject.NULL)
            o.put("summary", e.summary ?: JSONObject.NULL)
            if (e.whyWrong != null) {
                val ww = JSONObject()
                e.whyWrong.forEach { (k, v) -> ww.put(k, v) }
                o.put("whyWrong", ww)
            } else {
                o.put("whyWrong", JSONObject.NULL)
            }
            o.put("ltr", e.ltr)
            o.put("firstWrongAt", e.firstWrongAt)
            o.put("lastWrongAt", e.lastWrongAt)
            o.put("wrongCount", e.wrongCount)
            o.put("intervalDays", e.intervalDays)
            o.put("longIntervalStreak", e.longIntervalStreak)
            o.put("mastered", e.mastered)
            o.put("dueAt", e.dueAt)
            arr.put(o)
        }
        return arr.toString()
    }

    internal fun parseEntries(json: String): MutableList<MistakeEntry> {
        return try {
            val arr = JSONArray(json)
            // N10: per-element conversion lives in parseEntry; the
            // caller keeps only the array walk (mapNotNull semantics —
            // parseEntry never returns null today, the shape leaves
            // room for skipping malformed elements later).
            (0 until arr.length())
                .mapNotNull { parseEntry(arr.getJSONObject(it)) }
                .toMutableList()
        } catch (_: Exception) {
            mutableListOf()
        }
    }

    /** N10: converts one stored JSON object to a [MistakeEntry]. */
    private fun parseEntry(o: org.json.JSONObject): MistakeEntry {
        val optsArr = o.optJSONArray("options") ?: JSONArray()
        val opts = buildList {
            for (j in 0 until optsArr.length()) add(optsArr.optString(j, ""))
        }
        val wwObj = o.optJSONObject("whyWrong")
        val ww = wwObj?.let {
            val m = mutableMapOf<String, String>()
            it.keys().forEach { k -> m[k] = it.optString(k, "") }
            m.toMap()
        }
        return MistakeEntry(
                key = o.optString("key", ""),
                bank = o.optString("bank", "quiz"),
                file = o.optString("file", ""),
                questionId = o.optString("questionId", ""),
                subject = o.optString("subject", ""),
                stem = o.optString("stem", ""),
                options = opts,
                correctIndex = o.optInt("correctIndex", 0),
                explanation = o.optString("explanation", ""),
                whyCorrect = if (o.isNull("whyCorrect")) null else o.optString("whyCorrect", ""),
                whyWrong = ww,
                summary = if (o.isNull("summary")) null else o.optString("summary", ""),
                ltr = o.optBoolean("ltr", false),
                firstWrongAt = o.optLong("firstWrongAt", 0L),
                lastWrongAt = o.optLong("lastWrongAt", 0L),
                wrongCount = o.optInt("wrongCount", 1),
                intervalDays = o.optInt("intervalDays", 1),
                longIntervalStreak = o.optInt("longIntervalStreak", 0),
                mastered = o.optBoolean("mastered", false),
                dueAt = o.optLong("dueAt", 0L)
            )
    }
}
