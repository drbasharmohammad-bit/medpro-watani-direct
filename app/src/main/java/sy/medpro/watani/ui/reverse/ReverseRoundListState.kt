package sy.medpro.watani.ui.reverse

import sy.medpro.watani.data.ReverseRoundDto

// Wave 5 cluster 5 batch 5.2 detekt cure: ReverseRoundListState
// moved out of ReverseRoundList.kt into the file of its own
// name; its three filter values travel in ReverseRoundFilters
// so the constructor stays under the parameter threshold.
// Verbatim move; behaviour unchanged.

internal class ReverseRoundFilters(
    val systemFilter: String?,
    val patternFilter: String?,
    val difficultyFilter: Int?
)

internal class ReverseRoundListState(
    val rounds: List<ReverseRoundDto>,
    val bestScores: Map<String, Pair<Int, Int>>,
    val intruderStreak: Int,
    val intruderBestStreak: Int,
    val filters: ReverseRoundFilters
) {
    val systemFilter: String? get() = filters.systemFilter
    val patternFilter: String? get() = filters.patternFilter
    val difficultyFilter: Int? get() = filters.difficultyFilter
}

// The round list's five callbacks, bundled so the composable
// stays under the parameter threshold.
internal class ReverseRoundListCallbacks(
    val onSystemFilter: (String?) -> Unit,
    val onPatternFilter: (String?) -> Unit,
    val onDifficultyFilter: (Int?) -> Unit,
    val onPick: (ReverseRoundDto) -> Unit,
    val onMixed: () -> Unit
)
