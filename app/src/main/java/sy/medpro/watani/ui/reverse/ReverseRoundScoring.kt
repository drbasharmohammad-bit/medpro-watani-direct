package sy.medpro.watani.ui.reverse

import sy.medpro.watani.data.ReverseRoundDto
import kotlin.random.Random

// The intruder + complete round scoring of «اقلبها» (moved verbatim
// from ReverseScoring.kt — batch 5.8). Same DESIGN.md sections 2-3
// rules; the build-round scoring stays in ReverseScoring.kt.

/** Index of the single intruder feature in an intruder round, or -1. */
fun intruderIndex(round: ReverseRoundDto): Int =
    round.features.orEmpty().indexOfFirst { it.isIntruder() }

/** Intruder round: hitting the intruder = +5, anything else = 0. */
fun scoreIntruder(round: ReverseRoundDto, pickedIndex: Int): Int =
    if (pickedIndex >= 0 && pickedIndex == intruderIndex(round)) INTRUDER_HIT_POINTS else 0

fun intruderMaxScore(): Int = INTRUDER_HIT_POINTS

/** Complete round: key = +5, true_weak = +2, rival (or unknown) = 0. */
fun scoreComplete(round: ReverseRoundDto, pickedIndex: Int): Int {
    val option = round.options.orEmpty().getOrNull(pickedIndex) ?: return 0
    return when (option.verdict) {
        ReverseVerdicts.KEY -> COMPLETE_KEY_POINTS
        ReverseVerdicts.TRUE_WEAK -> COMPLETE_TRUE_WEAK_POINTS
        else -> 0
    }
}

fun completeMaxScore(): Int = COMPLETE_KEY_POINTS

fun keyOptionIndex(round: ReverseRoundDto): Int =
    round.options.orEmpty().indexOfFirst { it.verdict == ReverseVerdicts.KEY }

/**
 * Deterministic shuffled display order for a round, seeded by the round
 * id so the order is fixed for the whole lifetime of the round and does
 * not change on recomposition or re-entry.
 */
fun seededShuffledIndices(seedKey: String, size: Int): List<Int> {
    if (size <= 1) return (0 until size).toList()
    return (0 until size).toList().shuffled(Random(seedKey.hashCode()))
}
