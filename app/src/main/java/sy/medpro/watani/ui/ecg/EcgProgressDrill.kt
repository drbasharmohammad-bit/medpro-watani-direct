package sy.medpro.watani.ui.ecg

/**
 * Flash-drill and auscultation-quiz families of [EcgProgressStore],
 * moved verbatim out of the class (batch 5.7 TooManyFunctions cure)
 * as same-package extension functions — every call site keeps its
 * `store.` shape.
 */

// ---- flash drill -----------------------------------------------------
fun EcgProgressStore.drillBestScore(): Int = prefs.getInt("drill_best", 0)

fun EcgProgressStore.recordDrillScore(score: Int, total: Int) {
    if (score > drillBestScore()) {
        prefs.edit().putInt("drill_best", score).apply()
    }
    prefs.edit().putInt("drill_last_total", total).apply()
}

/** Miss counts drive the adaptive weighting (more misses → drawn more). */
fun EcgProgressStore.missCount(patternId: String): Int = prefs.getInt("miss_$patternId", 0)

fun EcgProgressStore.recordMiss(patternId: String) {
    prefs.edit().putInt("miss_$patternId", missCount(patternId) + 1).apply()
}

fun EcgProgressStore.recordHit(patternId: String) {
    val current = missCount(patternId)
    if (current > 0) {
        prefs.edit().putInt("miss_$patternId", current - 1).apply()
    }
}

/** Patterns missed at least twice — the student's weak set. */
fun EcgProgressStore.weakPatternIds(patternIds: List<String>): List<String> =
    patternIds.filter { missCount(it) >= 2 }

/** Draw weight for the adaptive drill picker: 1 + misses. */
fun EcgProgressStore.drawWeight(patternId: String): Int = 1 + missCount(patternId)

// ---- auscultation quiz ------------------------------------------------
fun EcgProgressStore.auscQuizBestScore(): Int = prefs.getInt("ausc_quiz_best", 0)

fun EcgProgressStore.recordAuscQuizScore(score: Int) {
    if (score > auscQuizBestScore()) {
        prefs.edit().putInt("ausc_quiz_best", score).apply()
    }
}
