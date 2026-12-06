package sy.medpro.watani.ui.cases

import android.content.Context
import android.content.SharedPreferences
import com.google.firebase.auth.FirebaseAuth

/**
 * In-progress state of one clinical case (1.2.75 universal
 * resume): which history / examination / test cards the student
 * has already revealed, which virtual-patient questions they
 * asked, and the early-diagnosis flag that feeds the report
 * score. The case player used to keep all of this in memory
 * only — leaving a case halfway (back to the list, a concept
 * detour, a killed process) wiped the whole run and the student
 * started from a blank case again.
 *
 * Per-account prefs, like the favorites the same player owns
 * (`case_progress_<uid>`, guest file without a suffix). One
 * record per case id ([CasePlayerState.cId]); a FINISHED case
 * (diagnosis revealed) never restores — its completion is
 * already in the study vault, and the next open starts a fresh
 * run instead of a solved one.
 */
data class CaseProgress(
    val revealedHistory: Set<Int> = emptySet(),
    val revealedExams: Set<Int> = emptySet(),
    val revealedTests: Set<Int> = emptySet(),
    val askedQuestions: Set<String> = emptySet(),
    val selectedDiagnosis: String? = null,
    val earlyDiagnosis: Boolean = false,
    val finished: Boolean = false
)

object CaseProgressStore {

    private fun prefs(context: Context): SharedPreferences {
        val uid = try {
            FirebaseAuth.getInstance().currentUser?.uid
        } catch (_: Exception) {
            null
        }
        val name = if (uid.isNullOrBlank()) "case_progress" else "case_progress_$uid"
        return context.applicationContext.getSharedPreferences(name, Context.MODE_PRIVATE)
    }

    /** The saved in-progress state of a case, or null when the
     * student never started it — or finished it (a finished case
     * starts fresh; see the file doc). */
    fun load(context: Context, caseId: String): CaseProgress? {
        val p = prefs(context)
        val finished = p.getBoolean(doneKey(caseId), false)
        val history = intSet(p.getString(historyKey(caseId), null))
        val exams = intSet(p.getString(examsKey(caseId), null))
        val tests = intSet(p.getString(testsKey(caseId), null))
        val asked = p.getStringSet(askedKey(caseId), null)?.toSet().orEmpty()
        val diagnosis = p.getString(diagnosisKey(caseId), null)?.takeIf { it.isNotBlank() }
        val early = p.getBoolean(earlyKey(caseId), false)
        val untouched = history.isEmpty() && exams.isEmpty() && tests.isEmpty() &&
            asked.isEmpty() && diagnosis == null && !early
        return if (finished || untouched) {
            null
        } else {
            CaseProgress(
                revealedHistory = history,
                revealedExams = exams,
                revealedTests = tests,
                askedQuestions = asked,
                selectedDiagnosis = diagnosis,
                earlyDiagnosis = early,
                finished = false
            )
        }
    }

    fun save(context: Context, caseId: String, progress: CaseProgress) {
        prefs(context).edit()
            .putString(historyKey(caseId), progress.revealedHistory.joinToString(","))
            .putString(examsKey(caseId), progress.revealedExams.joinToString(","))
            .putString(testsKey(caseId), progress.revealedTests.joinToString(","))
            .putStringSet(askedKey(caseId), progress.askedQuestions)
            .putString(diagnosisKey(caseId), progress.selectedDiagnosis)
            .putBoolean(earlyKey(caseId), progress.earlyDiagnosis)
            .putBoolean(doneKey(caseId), progress.finished)
            .apply()
    }

    fun clear(context: Context, caseId: String) {
        prefs(context).edit()
            .remove(historyKey(caseId))
            .remove(examsKey(caseId))
            .remove(testsKey(caseId))
            .remove(askedKey(caseId))
            .remove(diagnosisKey(caseId))
            .remove(earlyKey(caseId))
            .remove(doneKey(caseId))
            .apply()
    }

    private fun intSet(raw: String?): Set<Int> {
        if (raw.isNullOrBlank()) return emptySet()
        return raw.split(",").mapNotNull { it.trim().toIntOrNull() }.toSet()
    }
}

/** One snapshot of a case player's mutable run, for the
 * snapshotFlow that saves it (CasesScreen): structural equality
 * dedupes unchanged snapshots, so only real changes write. */
internal data class CaseProgressSnapshot(
    val revealedHistory: Set<Int>,
    val revealedExams: Set<Int>,
    val revealedTests: Set<Int>,
    val askedQuestions: Set<String>,
    val selectedDiagnosis: String?,
    val earlyDiagnosis: Boolean,
    val finished: Boolean
)

// The per-case prefs keys, as file-private top-level functions:
// the store object stays at its five functions (detekt
// TooManyFunctions), and the keys stay in one place.
private fun historyKey(caseId: String): String = "hist_$caseId"
private fun examsKey(caseId: String): String = "exam_$caseId"
private fun testsKey(caseId: String): String = "test_$caseId"
private fun askedKey(caseId: String): String = "asked_$caseId"
private fun diagnosisKey(caseId: String): String = "diag_$caseId"
private fun earlyKey(caseId: String): String = "early_$caseId"
private fun doneKey(caseId: String): String = "done_$caseId"
