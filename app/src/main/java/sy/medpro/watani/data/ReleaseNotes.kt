package sy.medpro.watani.data

import org.json.JSONObject

/**
 * «شو الجديد» release notes (build 1.2.70, package A1 of the
 * unified build): the gateway serves the notes as the
 * `releaseNotes` object of GET /v1/config (app_config key
 * `release_notes`, owner-edited from the admin panel and
 * validated by the gateway before storage):
 *
 *   { "buildCode": 74344, "title": "…", "notes": ["…", "…"] }
 *
 * Contract (UNIFIED_1_2_70_PLAN package A): the app shows the
 * notes screen EXACTLY ONCE per build — only when the served
 * buildCode equals THIS build's versionCode and the student
 * has not seen that build's notes yet. A null / malformed /
 * different-build value NEVER shows a screen.
 */
data class ReleaseNotes(
    val buildCode: Int,
    val title: String,
    val notes: List<String>
) {
    fun toJson(): JSONObject {
        val arr = org.json.JSONArray()
        for (note in notes) arr.put(note)
        return JSONObject()
            .put("buildCode", buildCode)
            .put("title", title)
            .put("notes", arr)
    }

    companion object {
        private const val MAX_TITLE = 120
        private const val MAX_NOTES = 20
        private const val MAX_NOTE = 300

        /**
         * Parses the `releaseNotes` object out of a GET
         * /v1/config body (or the stored-prefs shape), mirroring
         * the gateway's own parseReleaseNotesValue: notes are
         * trimmed, blanks and over-long entries dropped, at most
         * 20 kept. Null when the field is absent, the buildCode
         * is not a positive integer, the title is over-long, or
         * no valid note remains — a bad value reads as NO notes.
         */
        fun parse(config: JSONObject?): ReleaseNotes? {
            val obj = config?.optJSONObject("releaseNotes") ?: return null
            return fromJson(obj)
        }

        // Validation guard clauses are the readable shape here
        // (same pattern as SeasonalEntry.fromJson).
        @Suppress("ReturnCount")
        fun fromJson(obj: JSONObject?): ReleaseNotes? {
            if (obj == null) return null
            val buildCode = obj.optInt("buildCode", 0)
            if (buildCode <= 0) return null
            val title = obj.optString("title", "").trim()
            if (title.length > MAX_TITLE) return null
            val arr = obj.optJSONArray("notes") ?: return null
            val notes = mutableListOf<String>()
            for (i in 0 until arr.length()) {
                val note = (arr.opt(i) as? String)?.trim().orEmpty()
                if (note.isNotEmpty() && note.length <= MAX_NOTE) notes += note
                if (notes.size == MAX_NOTES) break
            }
            return if (notes.isEmpty()) null else ReleaseNotes(buildCode, title, notes)
        }
    }
}

/** The pure show-once decision (Layer-3 tested). */
object ReleaseNotesPolicy {

    /**
     * Show only when the served notes belong to THIS build
     * (buildCode == current versionCode) and this build's notes
     * were not seen yet. Anything else — no notes, another
     * build's notes, an unknown current version, already seen —
     * never shows.
     */
    fun shouldShow(
        notes: ReleaseNotes?,
        currentVersionCode: Long,
        lastSeenBuildCode: Int
    ): Boolean =
        notes != null &&
            currentVersionCode > 0L &&
            notes.buildCode.toLong() == currentVersionCode &&
            lastSeenBuildCode != notes.buildCode
}
