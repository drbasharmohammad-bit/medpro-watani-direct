package sy.medpro.watani.ui.simulator

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.CoroutineScope

/** The candidates of the chosen source (1.2.92): the national
 * bank shards, the supporting pack, or both merged (mixed — the
 * pool builder dedupes by id, so a question never serves twice).
 * A past session never comes through here: it serves its own
 * real questions only. */
internal suspend fun candidatesForSource(
    context: android.content.Context,
    source: ExamSource
): List<ExamPoolQuestion> = when (source) {
    ExamSource.NATIONAL -> readShardCandidates(context)
    ExamSource.SUPPORTING -> readSupportingCandidates(context)
    ExamSource.MIXED -> readShardCandidates(context) + readSupportingCandidates(context)
}

/** The supporting pack's candidates (1.2.92): the downloaded
 * parallel_questions.json envelope mapped to pool questions with
 * normalized subject names; empty until the pack lands. */
internal suspend fun readSupportingCandidates(
    context: android.content.Context
): List<ExamPoolQuestion> {
    val envelope = sy.medpro.watani.data.WataniRepository(context)
        .getParallelEnvelope() ?: return emptyList()
    return envelope.usableQuestions().map { q ->
        ExamPoolQuestion(
            id = q.id,
            specialty = ExamPoolBuilder.normalizeSubjectName(q.subject ?: ""),
            stem = q.stem ?: "",
            options = (q.options ?: emptyList()).map { it ?: "" },
            correctIndex = q.correct ?: -1,
            explanation = q.explanation ?: ""
        )
    }
}


/** Supporting-pack download observer (1.2.92): when the pack
 * download lands, the setup re-reads its count and the start
 * button unlocks. */
@Composable
internal fun ExamSupportingPackEffect(state: ExamSessionState, scope: CoroutineScope) {
    val packState by sy.medpro.watani.data.PackDownloadManager.state
        .collectAsStateWithLifecycle()
    LaunchedEffect(
        packState.completedRuns[sy.medpro.watani.data.ParallelEnvelope.PACK_PATH]
    ) {
        if ((packState.completedRuns[
                sy.medpro.watani.data.ParallelEnvelope.PACK_PATH
            ] ?: 0) > 0
        ) {
            state.loadSupporting(scope)
        }
    }
}
