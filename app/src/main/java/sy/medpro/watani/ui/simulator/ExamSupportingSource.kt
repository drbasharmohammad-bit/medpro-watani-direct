package sy.medpro.watani.ui.simulator

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** The candidates of the chosen source (four sources, 1.2.104):
 * the national bank shards, the bundled «بورد هامة» pack, the
 * bundled «دمشق هامة» pack, or the supporting pack. A past
 * session never comes through here: it serves its own real
 * questions only. */
internal suspend fun candidatesForSource(
    context: android.content.Context,
    source: ExamSource
): List<ExamPoolQuestion> = when (source) {
    ExamSource.NATIONAL -> ExamCandidatesCache.national(context)
    ExamSource.BOARD -> readImportantCandidates(
        context, sy.medpro.watani.data.ImportantPacks.BOARD_ASSET
    )
    ExamSource.DAMASCUS -> readImportantCandidates(
        context, sy.medpro.watani.data.ImportantPacks.DAMASCUS_ASSET
    )
    ExamSource.SUPPORTING -> ExamCandidatesCache.supporting(context)
}

/** A bundled important pack's candidates (1.2.104), mapped
 * exactly like the supporting pack's. */
internal fun readImportantCandidates(
    context: android.content.Context,
    asset: String
): List<ExamPoolQuestion> =
    sy.medpro.watani.data.ImportantPacks.load(context, asset).map { q ->
        ExamPoolQuestion(
            id = q.id,
            specialty = ExamPoolBuilder.normalizeSubjectName(q.subject ?: ""),
            stem = q.stem ?: "",
            options = (q.options ?: emptyList()).map { it ?: "" },
            correctIndex = q.correct ?: -1,
            explanation = q.explanation ?: ""
        )
    }

/**
 * Process cache of the sitting candidates (1.2.93, owner's
 * phone: «جارٍ تجهيز الأسئلة» stuck for a long time). Building a
 * sitting used to decrypt+parse EVERY downloaded bank shard
 * (and re-map the 5,560 supporting questions) on every Start
 * tap. The parsed candidates are now kept for the process,
 * keyed by the cache files' fingerprint (name+mtime+length),
 * and pre-warmed when the setup screen opens — Start then
 * draws from memory and begins at once. A changed download
 * changes the fingerprint and the next read re-parses.
 */
internal object ExamCandidatesCache {
    @Volatile private var nationalKey: String? = null
    @Volatile private var nationalValue: List<ExamPoolQuestion> = emptyList()
    @Volatile private var supportingKey: String? = null
    @Volatile private var supportingValue: List<ExamPoolQuestion> = emptyList()

    private fun fingerprint(context: android.content.Context): String {
        val dir = java.io.File(context.filesDir, "sections_cache")
        val files = dir.listFiles().orEmpty()
            .filter { it.name.endsWith(".json") }
            .sortedBy { it.name }
        return files.joinToString("|") {
            "${it.name}:${it.lastModified()}:${it.length()}"
        }
    }

    @Synchronized
    fun national(context: android.content.Context): List<ExamPoolQuestion> {
        val key = fingerprint(context)
        if (key != nationalKey) {
            nationalValue = readShardCandidates(context)
            nationalKey = key
        }
        return nationalValue
    }

    suspend fun supporting(
        context: android.content.Context
    ): List<ExamPoolQuestion> {
        val key = fingerprint(context)
        if (key != supportingKey) {
            supportingValue = readSupportingCandidates(context)
            supportingKey = key
        }
        return supportingValue
    }

    /** Warms both pools in the background (setup entry). */
    fun prewarm(context: android.content.Context) {
        val appContext = context.applicationContext
        kotlinx.coroutines.CoroutineScope(
            kotlinx.coroutines.SupervisorJob() +
                kotlinx.coroutines.Dispatchers.IO
        ).launch {
            runCatching { national(appContext) }
            runCatching { supporting(appContext) }
        }
    }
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
