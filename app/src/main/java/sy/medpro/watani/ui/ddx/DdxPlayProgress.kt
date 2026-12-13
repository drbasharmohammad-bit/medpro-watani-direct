package sy.medpro.watani.ui.ddx

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import sy.medpro.watani.data.DdxListEntry

/**
 * In-progress state of one DDx case play (1.2.75 universal
 * resume): the phase (0 = staged play, 1 = commit decision),
 * how many stages have been revealed, and the three lists the
 * student built (working list, must-not-miss flags, danger
 * extras). The play used to keep all of this in memory only —
 * leaving a case halfway wiped the working list and the reveal
 * progress, and the student started from a blank presentation
 * card again.
 *
 * Same prefs file as the first-attempt records
 * (`watani_ddx_progress` — see DdxTrainerScreen), one JSON
 * record per case id under `play_<caseId>`. Entries are stored
 * whole (keyEn + labels + free-text flag), so a restore rebuilds
 * the exact lists without consulting the dictionary — a pack
 * update can never rebind a list entry to another diagnosis.
 * A COMMITTED play (phase 2, the reveal) never restores: the
 * first attempt is already saved separately, and re-opening
 * starts a fresh run (a replay, marked practice when a first
 * attempt exists).
 */
data class DdxPlayProgress(
    val phase: Int = 0,
    val revealedCount: Int = 0,
    val working: List<DdxListEntry> = emptyList(),
    val mnmSelected: Set<DdxListEntry> = emptySet(),
    val dangerExtras: List<DdxListEntry> = emptyList(),
    // Audit 2026-12-13: pre-stage draft snapshot; absent in
    // records saved before it existed (reads back empty).
    val draftSnapshot: List<DdxListEntry> = emptyList()
)

/** One snapshot of a play session, for the snapshotFlow that
 * saves it (DdxCasePlay): structural equality dedupes unchanged
 * snapshots, so only real changes write. */
internal data class DdxPlaySnapshot(
    val phase: Int,
    val revealedCount: Int,
    val working: List<DdxListEntry>,
    val mnmSelected: Set<DdxListEntry>,
    val dangerExtras: List<DdxListEntry>,
    val draftSnapshot: List<DdxListEntry>
)

/** The play-save quiet period (ms) — rapid list edits settle
 * to one disk write instead of one per tap. */
internal const val DDX_PLAY_PROGRESS_DEBOUNCE_MS = 500L

object DdxPlayProgressStore {

    /** The saved in-progress play of a case, or null when the
     * student never started it, finished it, or committed it. */
    fun load(context: Context, caseId: String): DdxPlayProgress? = try {
        val raw = context.getSharedPreferences(DDX_PLAY_PREFS_NAME, Context.MODE_PRIVATE)
            .getString(playKey(caseId), null)
        val root = raw?.let { JSONObject(it) }
        val phase = root?.optInt("phase", 0) ?: 0
        val revealed = (root?.optInt("revealed", 0) ?: 0).coerceAtLeast(0)
        val working = readEntries(root?.optJSONArray("working"))
        val mnm = readEntries(root?.optJSONArray("mnm")).toSet()
        val danger = readEntries(root?.optJSONArray("danger"))
        val draft = readEntries(root?.optJSONArray("draft"))
        val untouched = phase == 0 && revealed == 0 && working.isEmpty() &&
            mnm.isEmpty() && danger.isEmpty() && draft.isEmpty()
        if (root == null || phase !in 0..1 || untouched) {
            null
        } else {
            DdxPlayProgress(
                phase = phase,
                revealedCount = revealed,
                working = working,
                mnmSelected = mnm,
                dangerExtras = danger,
                draftSnapshot = draft
            )
        }
    } catch (_: Exception) {
        null
    }

    fun save(context: Context, caseId: String, progress: DdxPlayProgress) {
        val root = JSONObject()
            .put("phase", progress.phase)
            .put("revealed", progress.revealedCount)
            .put("working", writeEntries(progress.working))
            .put("mnm", writeEntries(progress.mnmSelected.toList()))
            .put("danger", writeEntries(progress.dangerExtras))
            .put("draft", writeEntries(progress.draftSnapshot))
        context.getSharedPreferences(DDX_PLAY_PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString(playKey(caseId), root.toString()).apply()
    }

    fun clear(context: Context, caseId: String) {
        context.getSharedPreferences(DDX_PLAY_PREFS_NAME, Context.MODE_PRIVATE).edit()
            .remove(playKey(caseId)).apply()
    }

    private fun readEntries(array: JSONArray?): List<DdxListEntry> {
        if (array == null) return emptyList()
        val out = mutableListOf<DdxListEntry>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i)
            val labelAr = obj?.optString("l", "")
            if (obj != null && !labelAr.isNullOrBlank()) {
                out += DdxListEntry(
                    keyEn = obj.optString("k", null)?.takeIf { it.isNotBlank() },
                    labelAr = labelAr,
                    labelEn = obj.optString("e", null)?.takeIf { it.isNotBlank() },
                    isFreeText = obj.optBoolean("f", false)
                )
            }
        }
        return out
    }

    private fun writeEntries(entries: List<DdxListEntry>): JSONArray {
        val array = JSONArray()
        for (entry in entries) {
            array.put(
                JSONObject()
                    .put("k", entry.keyEn)
                    .put("l", entry.labelAr)
                    .put("e", entry.labelEn)
                    .put("f", entry.isFreeText)
            )
        }
        return array
    }

    private fun playKey(caseId: String): String = "play_$caseId"

    private const val DDX_PLAY_PREFS_NAME = "watani_ddx_progress"
}
