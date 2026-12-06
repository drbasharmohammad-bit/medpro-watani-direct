package sy.medpro.watani.ui.ddx

// Case-play pieces, split out of DdxCasePlay.kt (1.2.75): the
// session restore + the debounced save effect live here so the
// play file stays under detekt's TooManyFunctions cap. Same
// package, same behaviour - only the file changed.

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.debounce
import sy.medpro.watani.data.DdxStageDto

/** The play session, restored from the saved play when there is
 * one (1.2.75 universal resume): an unfinished play restores its
 * phase, reveal count and lists; a shorter re-downloaded pack
 * clamps the reveal count to its own stages. A committed play
 * never restores (its first attempt is saved separately). */
@Composable
internal fun rememberDdxPlaySession(
    context: Context,
    caseId: String,
    stages: List<DdxStageDto>
): DdxPlaySessionState {
    return remember(caseId) {
        DdxPlaySessionState().apply {
            val saved = DdxPlayProgressStore.load(context, caseId)
            if (saved != null) {
                phase = saved.phase
                revealedCount = saved.revealedCount.coerceIn(0, stages.size)
                working = saved.working
                mnmSelected = saved.mnmSelected
                dangerExtras = saved.dangerExtras
            }
        }
    }
}

/** Every edit is saved (debounced); the commit (phase 2) clears
 * the saved play instead, so re-opening starts fresh. */
@Composable
internal fun DdxPlaySaveEffect(session: DdxPlaySessionState, context: Context, caseId: String) {
    LaunchedEffect(session) {
        snapshotFlow {
            DdxPlaySnapshot(
                phase = session.phase,
                revealedCount = session.revealedCount,
                working = session.working,
                mnmSelected = session.mnmSelected,
                dangerExtras = session.dangerExtras
            )
        }
            .debounce(DDX_PLAY_PROGRESS_DEBOUNCE_MS)
            .collect { snapshot ->
                if (snapshot.phase == 2) {
                    DdxPlayProgressStore.clear(context, caseId)
                } else {
                    DdxPlayProgressStore.save(
                        context, caseId,
                        DdxPlayProgress(
                            phase = snapshot.phase,
                            revealedCount = snapshot.revealedCount,
                            working = snapshot.working,
                            mnmSelected = snapshot.mnmSelected,
                            dangerExtras = snapshot.dangerExtras
                        )
                    )
                }
            }
    }
}
