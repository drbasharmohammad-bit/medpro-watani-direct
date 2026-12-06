package sy.medpro.watani.ui.firstaid

// Unit-home pieces, split out of FirstAidUnitHome.kt (1.2.75): the
// due-count + stage-progress helpers live here so the home file
// stays under detekt's TooManyFunctions cap. Same package, same
// behaviour - only the file changed.

import android.content.Context
import sy.medpro.watani.data.FirstAidUnitPackageDto

/** Due flashcard count for this unit. */
internal fun faUnitDueCount(context: Context, pack: FirstAidUnitPackageDto, unitId: String): Int {
    val keys = pack.flashcards.orEmpty().indices.map { FirstAidSrs.cardKey(unitId, it) }
    return FirstAidSrs.dueCount(context, keys)
}

/** The stage states from the account-bound progress store. */
internal fun faUnitStageProgress(context: Context, unitId: String): FaProgressSnapshot {
    val preDone = FirstAidProgressStages.isPrecheckDone(context, unitId)
    val trainDone = FirstAidProgressStages.isTrainingDone(context, unitId)
    val exitFraction = FirstAidProgressStages.exitBestFraction(context, unitId)
    val exitDone = exitFraction != null && exitFraction >= FirstAidProgressRules.EXIT_PASS_THRESHOLD
    return FaProgressSnapshot(preDone, trainDone, exitFraction, exitDone)
}
