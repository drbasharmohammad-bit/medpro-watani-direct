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

// ---- in-course reading position (1.2.75 universal resume) --------
//
// Top-level extensions, not members: the store class stays at
// its ten functions (detekt TooManyFunctions), and the call
// sites read exactly as before (`store.guidedStep(...)`).

/** The guided reader's step (0..4) for one strip: the
 * five-step read used to restart at step 0 whenever the student
 * left the strip. A finished read clears its step, so a re-read
 * starts over. */
fun EcgProgressStore.guidedStep(stripId: String): Int = prefs.getInt("guided_step_$stripId", 0)

fun EcgProgressStore.recordGuidedStep(stripId: String, step: Int) {
    prefs.edit().putInt("guided_step_$stripId", step).apply()
}

fun EcgProgressStore.clearGuidedStep(stripId: String) {
    prefs.edit().remove("guided_step_$stripId").apply()
}

/** A method lesson's reading scroll: (first visible item index,
 * pixel offset), like the concepts unit page. A lesson never
 * opened reads null and starts at the top. */
fun EcgProgressStore.methodLessonScroll(lessonId: String): Pair<Int, Int>? {
    val raw = prefs.getString("method_scroll_$lessonId", null)
    val parts = raw?.split(":")
    val index = parts?.getOrNull(0)?.toIntOrNull()
    val offset = parts?.getOrNull(1)?.toIntOrNull()
    return if (parts?.size == 2 && index != null && index >= 0 &&
        offset != null && offset >= 0
    ) {
        index to offset
    } else {
        null
    }
}

fun EcgProgressStore.recordMethodLessonScroll(lessonId: String, itemIndex: Int, offset: Int) {
    prefs.edit().putString("method_scroll_$lessonId", "$itemIndex:$offset").apply()
}
