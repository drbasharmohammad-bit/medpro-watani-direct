package sy.medpro.watani.ui.firstaid

import android.content.Context

/**
 * The per-stage flags + exit-check half of [FirstAidProgress]
 * (moved verbatim — batch 5.8): precheck / training / flashcards
 * done flags and the best exit fraction, all in the same
 * per-account prefs file [FirstAidProgress] owns.
 */
object FirstAidProgressStages {

    private const val FRACTION_STORAGE_SCALE = 1000
    private const val FRACTION_STORAGE_SCALE_D = 1000.0

    // ---- stage flags ---------------------------------------------------

    fun isPrecheckDone(context: Context, unitId: String): Boolean =
        FirstAidProgress.prefs(context).getBoolean("pre_$unitId", false)

    fun markPrecheckDone(context: Context, unitId: String) {
        FirstAidProgress.prefs(context).edit().putBoolean("pre_$unitId", true).apply()
    }

    fun isTrainingDone(context: Context, unitId: String): Boolean =
        FirstAidProgress.prefs(context).getBoolean("train_$unitId", false)

    fun markTrainingDone(context: Context, unitId: String) {
        FirstAidProgress.prefs(context).edit().putBoolean("train_$unitId", true).apply()
    }

    fun isFlashcardsDone(context: Context, unitId: String): Boolean =
        FirstAidProgress.prefs(context).getBoolean("cards_$unitId", false)

    fun markFlashcardsDone(context: Context, unitId: String) {
        FirstAidProgress.prefs(context).edit().putBoolean("cards_$unitId", true).apply()
    }

    // ---- exit check ------------------------------------------------------

    /** Best exit fraction ever scored, or null when never attempted. */
    fun exitBestFraction(context: Context, unitId: String): Double? {
        val raw = FirstAidProgress.prefs(context).getInt("exit_$unitId", -1)
        return if (raw < 0) null else raw / FRACTION_STORAGE_SCALE_D
    }

    /** Records an exit attempt, keeping the best fraction. Returns the
     * pass verdict of THIS attempt (see [FirstAidProgressRules.exitPasses]). */
    fun recordExit(context: Context, unitId: String, correct: Int, total: Int): Boolean {
        if (total > 0) {
            val fraction = correct.toDouble() / total.toDouble()
            val best = exitBestFraction(context, unitId) ?: 0.0
            if (fraction > best) {
                FirstAidProgress.prefs(context).edit()
                    .putInt("exit_$unitId", (fraction * FRACTION_STORAGE_SCALE).toInt())
                    .apply()
            }
        }
        return FirstAidProgressRules.exitPasses(correct, total)
    }

}
