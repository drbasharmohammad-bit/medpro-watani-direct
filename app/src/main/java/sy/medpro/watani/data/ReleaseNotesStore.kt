package sy.medpro.watani.data

import android.content.Context
import org.json.JSONObject

/**
 * Persistence for «شو الجديد» (build 1.2.70, package A1),
 * following the repo's store pattern ([SeasonalPackStore]): the
 * last notes the gateway served are kept in plain
 * SharedPreferences, read synchronously wherever the entry flow
 * composes, and refreshed by the same GET /v1/config fetch that
 * carries minVersion ([AppVersionGate.refreshFromServer]).
 *
 * The seen marker is the last buildCode whose notes the student
 * dismissed — dismissal IS the mark (MainActivity calls
 * [markSeen] from the screen's close action), so each build's
 * notes show exactly once.
 */
object ReleaseNotesStore {

    private const val PREFS_NAME = "release_notes"
    private const val KEY_NOTES = "notes_json"
    private const val KEY_SEEN = "seen_build_code"

    /** The last notes the gateway served (null = none stored). */
    fun current(context: Context): ReleaseNotes? {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_NOTES, null) ?: return null
        return try {
            ReleaseNotes.fromJson(JSONObject(raw))
        } catch (_: Exception) {
            null
        }
    }

    /** The last buildCode whose notes were dismissed; 0 = none. */
    fun lastSeenBuildCode(context: Context): Int =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_SEEN, 0)

    /** Marks [buildCode]'s notes as seen (the screen's close). */
    fun markSeen(context: Context, buildCode: Int) {
        if (buildCode <= 0) return
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putInt(KEY_SEEN, buildCode).apply()
    }

    /**
     * Learns from one GET /v1/config body: when the body CARRIES
     * the `releaseNotes` field it replaces the stored notes (a
     * JSON null or a malformed value clears them — the owner
     * cleared the notes at the gateway); when the field is
     * absent entirely (older gateway, failed fetch) the stored
     * notes are left untouched.
     */
    fun updateFromConfig(context: Context, config: JSONObject?) {
        if (config == null || !config.has("releaseNotes")) return
        val notes = ReleaseNotes.parse(config)
        val editor = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
        if (notes == null) {
            editor.remove(KEY_NOTES)
        } else {
            editor.putString(KEY_NOTES, notes.toJson().toString())
        }
        editor.apply()
    }

    /**
     * The notes to show at entry, if any: the stored notes run
     * through the pure [ReleaseNotesPolicy] decision against
     * THIS build's real versionCode and the seen marker. This is
     * the exact seam MainActivity renders by.
     */
    fun pendingToShow(context: Context): ReleaseNotes? {
        val notes = current(context) ?: return null
        return if (
            ReleaseNotesPolicy.shouldShow(
                notes,
                AppVersionGate.currentVersionCode(context),
                lastSeenBuildCode(context)
            )
        ) {
            notes
        } else {
            null
        }
    }
}
