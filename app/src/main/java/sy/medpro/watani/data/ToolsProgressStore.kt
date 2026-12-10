package sy.medpro.watani.data

import android.content.Context
import com.google.firebase.auth.FirebaseAuth

/**
 * 1.2.83 — per-student progress for the four new tools, local-first.
 *
 * Solved cases, best points per case, and the per-case mistake
 * count live in SharedPreferences (per account, like
 * [ToolUsageStore]). Scores count from the FIRST solve only —
 * re-solving a case for learning never changes its recorded
 * points or badge (DESIGN §2).
 */
object ToolsProgressStore {

    private fun prefs(context: Context) =
        context.getSharedPreferences(
            FirebaseAuth.getInstance().currentUser?.uid
                ?.takeIf { it.isNotBlank() }
                ?.let { "tools1283_progress_$it" } ?: "tools1283_progress",
            Context.MODE_PRIVATE
        )

    private fun solvedKey(tool: NewToolKind, caseId: String) =
        "${tool.key}:$caseId:solved"

    private fun pointsKey(tool: NewToolKind, caseId: String) =
        "${tool.key}:$caseId:points"

    private fun mistakesKey(tool: NewToolKind, caseId: String) =
        "${tool.key}:$caseId:mistakes"

    fun isSolved(context: Context, tool: NewToolKind, caseId: String): Boolean =
        prefs(context).getBoolean(solvedKey(tool, caseId), false)

    fun bestPoints(context: Context, tool: NewToolKind, caseId: String): Int =
        prefs(context).getInt(pointsKey(tool, caseId), 0)

    fun mistakeCount(context: Context, tool: NewToolKind, caseId: String): Int =
        prefs(context).getInt(mistakesKey(tool, caseId), 0)

    fun solvedCount(context: Context, tool: NewToolKind, totalCases: Int): Int {
        if (totalCases <= 0) return 0
        val prefs = prefs(context)
        var count = 0
        val prefix = "${tool.key}:"
        for ((key, value) in prefs.all) {
            if (key.startsWith(prefix) && key.endsWith(":solved") && value == true) count++
        }
        return count
    }

    fun totalPoints(context: Context, tool: NewToolKind): Int {
        val prefs = prefs(context)
        var total = 0
        val prefix = "${tool.key}:"
        for ((key, value) in prefs.all) {
            if (key.startsWith(prefix) && key.endsWith(":points") && value is Int) total += value
        }
        return total
    }

    /** Records a finished case. First solve only: later re-solves never overwrite. */
    fun recordSolved(
        context: Context,
        tool: NewToolKind,
        caseId: String,
        points: Int,
        mistakes: Int
    ) {
        val prefs = prefs(context)
        if (prefs.getBoolean(solvedKey(tool, caseId), false)) return
        prefs.edit()
            .putBoolean(solvedKey(tool, caseId), true)
            .putInt(pointsKey(tool, caseId), points)
            .putInt(mistakesKey(tool, caseId), mistakes)
            .apply()
    }
}
