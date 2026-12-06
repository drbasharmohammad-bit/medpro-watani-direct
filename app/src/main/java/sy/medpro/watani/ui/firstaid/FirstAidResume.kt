package sy.medpro.watani.ui.firstaid

import android.content.Context

/**
 * In-unit reading position (1.2.75 universal resume) — the
 * position INSIDE a First Aid unit: which stage the student was
 * in, and, inside the reading-heavy stages, how far they had
 * got. Split out of [FirstAidProgressStages] (detekt
 * TooManyFunctions: the stage flags live there, the resume
 * triples live here, one object per concern family). Same
 * per-account prefs file as the flags
 * ([FirstAidProgress.prefs]).
 *
 * Every value is validated on read: a stage name that no longer
 * exists, or an index past the end of a shorter re-downloaded
 * unit, degrades to "start at the top" instead of jumping wrong.
 * A finished unit never resumes: the player clears the stage
 * (and the reference scroll) the moment the unit completes, so
 * the next open starts at the unit home.
 */

/** The unit-level resume: the stage + the reference scroll. */
object FirstAidUnitResume {

    /** The stage the student was last in (a [FaStage] name), or
     * null when they never left the unit home. */
    fun recordUnitStage(context: Context, unitId: String, stageName: String) {
        FirstAidProgress.prefs(context).edit()
            .putString("stage_$unitId", stageName).apply()
    }

    fun unitStage(context: Context, unitId: String): String? =
        FirstAidProgress.prefs(context).getString("stage_$unitId", null)
            ?.takeIf { it.isNotBlank() }

    fun clearUnitStage(context: Context, unitId: String) {
        FirstAidProgress.prefs(context).edit().remove("stage_$unitId").apply()
    }

    /** The reference reader's scroll: (item index, pixel offset)
     * — the reference is one long item, so the offset is the
     * position. Null when the student never scrolled it. */
    fun recordReferenceScroll(context: Context, unitId: String, itemIndex: Int, offset: Int) {
        FirstAidProgress.prefs(context).edit()
            .putString("refscroll_$unitId", "$itemIndex:$offset").apply()
    }

    fun referenceScroll(context: Context, unitId: String): Pair<Int, Int>? {
        val raw = FirstAidProgress.prefs(context)
            .getString("refscroll_$unitId", null)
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

    fun clearReferenceScroll(context: Context, unitId: String) {
        FirstAidProgress.prefs(context).edit().remove("refscroll_$unitId").apply()
    }
}

/** The exercise-level resume: quiz places, deck places,
 * branching-case steps. */
object FirstAidExerciseResume {

    /** A training/precheck quiz's place: (question index,
     * correct-so-far). Keyed by the caller ("<unitId>:pre" /
     * "<unitId>:train" / the printed-bank test id) — the timed
     * exit check is deliberately never keyed: a timed check
     * restarts from its first question. */
    fun recordQuizPosition(context: Context, key: String, index: Int, correct: Int) {
        FirstAidProgress.prefs(context).edit()
            .putString("faquiz_$key", "$index:$correct").apply()
    }

    fun quizPosition(context: Context, key: String): Pair<Int, Int>? {
        val raw = FirstAidProgress.prefs(context)
            .getString("faquiz_$key", null)
        val parts = raw?.split(":")
        val index = parts?.getOrNull(0)?.toIntOrNull()
        val correct = parts?.getOrNull(1)?.toIntOrNull()
        return if (parts?.size == 2 && index != null && index >= 0 &&
            correct != null && correct >= 0
        ) {
            index to correct
        } else {
            null
        }
    }

    fun clearQuizPosition(context: Context, key: String) {
        FirstAidProgress.prefs(context).edit().remove("faquiz_$key").apply()
    }

    /** A unit deck's place: the card index. Keyed by the caller
     * ("unit:<unitId>") — the section-wide due review passes no
     * key: its card list is rebuilt from today's due set, so an
     * index from yesterday could point at another card. */
    fun recordFlashcardIndex(context: Context, key: String, index: Int) {
        FirstAidProgress.prefs(context).edit()
            .putInt("facard_$key", index).apply()
    }

    fun flashcardIndex(context: Context, key: String): Int? {
        val raw = FirstAidProgress.prefs(context).getInt("facard_$key", -1)
        return if (raw < 0) null else raw
    }

    fun clearFlashcardIndex(context: Context, key: String) {
        FirstAidProgress.prefs(context).edit().remove("facard_$key").apply()
    }

    /** A branching case's place: the step index. Keyed by
     * "<unitId>:<caseId>" — the interactive player receives the
     * unit id from the stage that hosts it. */
    fun recordBranchingStep(context: Context, key: String, step: Int) {
        FirstAidProgress.prefs(context).edit()
            .putInt("fabranch_$key", step).apply()
    }

    fun branchingStep(context: Context, key: String): Int? {
        val raw = FirstAidProgress.prefs(context).getInt("fabranch_$key", -1)
        return if (raw < 0) null else raw
    }

    fun clearBranchingStep(context: Context, key: String) {
        FirstAidProgress.prefs(context).edit().remove("fabranch_$key").apply()
    }
}
