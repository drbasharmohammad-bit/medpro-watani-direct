package sy.medpro.watani.ui.ecg

import android.content.Context

/**
 * Local progress for the ECG mini-course (build 1.2.4). Everything is
 * SharedPreferences on-device: finished method steps, guided reads
 * completed per strip, flash-drill best score, per-pattern miss counts
 * (the adaptive drill weighting), weak-pattern set and the
 * auscultation-quiz best score. No account, no network — fully offline,
 * and deliberately NOT part of the restricted-content stores.
 */
class EcgProgressStore(context: Context) {

    internal val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    // ---- method steps -------------------------------------------------
    fun isMethodStepDone(step: Int): Boolean = prefs.getBoolean("method_$step", false)

    fun markMethodStepDone(step: Int) {
        prefs.edit().putBoolean("method_$step", true).apply()
    }

    fun methodDoneCount(total: Int): Int = (1..total).count { isMethodStepDone(it) }

    // ---- guided reader -------------------------------------------------
    fun isGuidedDone(stripId: String): Boolean = prefs.getBoolean("guided_$stripId", false)

    fun markGuidedDone(stripId: String) {
        prefs.edit().putBoolean("guided_$stripId", true).apply()
    }

    fun guidedDoneCount(stripIds: List<String>): Int = stripIds.count { isGuidedDone(it) }

    // ---- patterns library ----------------------------------------------
    fun isPatternSeen(patternId: String): Boolean = prefs.getBoolean("seen_$patternId", false)

    fun markPatternSeen(patternId: String) {
        prefs.edit().putBoolean("seen_$patternId", true).apply()
    }

    // ---- lead map --------------------------------------------------------
    fun isLeadMapDone(): Boolean = prefs.getBoolean("leadmap_done", false)

    fun markLeadMapDone() {
        prefs.edit().putBoolean("leadmap_done", true).apply()
    }

    companion object {
        const val PREFS_NAME = "ecg_course_progress"
    }
}
