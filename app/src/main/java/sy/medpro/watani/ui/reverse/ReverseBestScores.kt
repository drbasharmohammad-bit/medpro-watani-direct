package sy.medpro.watani.ui.reverse

import android.content.Context
import sy.medpro.watani.data.ReverseRoundDto

// Wave 5 cluster 5 batch 5.2: the local-progress store for
// «اقلبها» split out of ReverseTrainerScreen.kt (same package);
// verbatim moves; behaviour unchanged.

// Local progress for «اقلبها»: best score per round + intruder streak.
// Display-only gamification; the rounds themselves are 100% offline once
// the reverse.json section is downloaded.
internal const val REVERSE_PREFS = "reverse_trainer"
internal const val KEY_STREAK = "intruder_streak"
internal const val KEY_BEST_STREAK = "intruder_best_streak"

private fun bestScoreKey(roundId: String) = "best_score_$roundId"
private fun bestMaxKey(roundId: String) = "best_max_$roundId"

internal fun loadBestScores(context: Context, rounds: List<ReverseRoundDto>): Map<String, Pair<Int, Int>> {
    val prefs = context.getSharedPreferences(REVERSE_PREFS, Context.MODE_PRIVATE)
    val result = mutableMapOf<String, Pair<Int, Int>>()
    rounds.forEach { round ->
        val id = round.id ?: return@forEach
        if (prefs.contains(bestScoreKey(id))) {
            result[id] = prefs.getInt(bestScoreKey(id), 0) to prefs.getInt(bestMaxKey(id), 0)
        }
    }
    return result
}

internal fun saveBestScore(context: Context, roundId: String, score: Int, max: Int) {
    val prefs = context.getSharedPreferences(REVERSE_PREFS, Context.MODE_PRIVATE)
    val previous = if (prefs.contains(bestScoreKey(roundId))) prefs.getInt(bestScoreKey(roundId), 0) else -1
    if (score > previous) {
        prefs.edit()
            .putInt(bestScoreKey(roundId), score)
            .putInt(bestMaxKey(roundId), max)
            .apply()
    }
}
