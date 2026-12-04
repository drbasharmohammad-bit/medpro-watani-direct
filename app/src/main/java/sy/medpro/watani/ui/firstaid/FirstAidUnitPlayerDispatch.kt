package sy.medpro.watani.ui.firstaid

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import sy.medpro.watani.data.FirstAidUnitPackageDto
import androidx.compose.ui.platform.LocalContext
import sy.medpro.watani.data.FirstAidBookletDto
import java.io.File

/** The mutable load session of the unit player (holder
 * pattern): the six `remember(unitId)` states of
 * [FirstAidUnitPlayer] live here so the host stays a flat wiring
 * host. The host remembers one holder per unit id, exactly like
 * the six remembered states it replaces. */
internal class FaUnitLoadSession {
    var pkg by mutableStateOf<FirstAidUnitPackageDto?>(null)
    var loadFailed by mutableStateOf(false)
    var loadAttempt by mutableIntStateOf(0)
    var stage by mutableStateOf(FaStage.HOME)
    var progressTick by mutableIntStateOf(0)
    var mediaFiles by mutableStateOf<Map<String, File>>(emptyMap())
}

/** Loaded-content inputs of the unit player (detekt cure, batch
 * 5.3 follow-up): the stage, the home bundle, the home links, the
 * resolved media and the route unit id travel together. */
internal data class FaUnitLoadedState(
    val stage: FaStage,
    val home: FaUnitHomeState,
    val links: FaUnitHomeLinks,
    val mediaFiles: Map<String, File>,
    val unitId: String
)

/** Loaded-content actions of the unit player: the player
 * callbacks plus the stage/open-booklet/wrong/tick lambdas the
 * dispatch forwards. */
internal data class FaUnitLoadedActions(
    val callbacks: FaUnitPlayerCallbacks,
    val onStage: (FaStage) -> Unit,
    val onOpenBooklet: (FirstAidBookletDto) -> Unit,
    val onProgressTick: () -> Unit
)

/** The loaded unit player: home at HOME stage, the stage content
 * otherwise — verbatim dispatch from [FirstAidUnitPlayer]. */
@Composable
internal fun FaUnitPlayerLoaded(
    state: FaUnitLoadedState,
    actions: FaUnitLoadedActions,
    bankActionLabel: String?
) {
    if (state.stage == FaStage.HOME) {
        FaUnitHome(
            state = state.home,
            links = state.links,
            bankActionLabel = bankActionLabel,
            nav = FaUnitHomeNav(
                unitTitleOf = actions.callbacks.unitTitleOf,
                onBack = actions.callbacks.onBack,
                onOpenUnit = actions.callbacks.onOpenUnit
            ),
            actions = FaUnitHomeActions(
                onStage = actions.onStage,
                onOpenBooklet = actions.onOpenBooklet,
                onBankAction = actions.callbacks.onBankAction
            )
        )
    } else {
        FaUnitPlayerStageContent(state, actions)
    }
}

/** The non-home stage content of the unit player, verbatim:
 * progress marks are recorded here, then the tick lambda tells
 * the player to refresh its home snapshot. */
@Composable
internal fun FaUnitPlayerStageContent(
    state: FaUnitLoadedState,
    actions: FaUnitLoadedActions
) {
    val context = LocalContext.current
    val unitId = state.unitId
    FaStageContent(
        stage = state.stage,
        input = FaStageInput(
            pack = state.home.pack,
            title = state.home.title,
            isSession = state.home.isSession,
            unitId = unitId
        ),
        mediaFiles = state.mediaFiles,
        callbacks = FaStageCallbacks(
            onClose = { actions.onStage(FaStage.HOME) },
            onWrong = { item ->
                FirstAidMistakeWiring.recordWrong(
                    context = context,
                    file = unitId,
                    subject = state.home.title,
                    item = item,
                    flashcardCount = state.home.pack.flashcards.orEmpty().size
                )
            },
            onPrecheckDone = {
                FirstAidProgressStages.markPrecheckDone(context, unitId)
                actions.onProgressTick()
            },
            onTrainingDone = {
                FirstAidProgressStages.markTrainingDone(context, unitId)
                actions.onProgressTick()
            },
            onExitRecorded = { correct, total ->
                FirstAidProgressStages.recordExit(context, unitId, correct, total)
                actions.onProgressTick()
            }
        ),
        onFlashcardsDone = {
            FirstAidProgressStages.markFlashcardsDone(context, unitId)
            actions.onProgressTick()
        }
    )
}
