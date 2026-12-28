package sy.medpro.watani.ui.ecg

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import sy.medpro.watani.ui.CenteredContent
import sy.medpro.watani.ui.WidthBreakpoints
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.PackDownloadManager
import sy.medpro.watani.data.WataniRepository

private const val TOTAL_ROUNDS = 10

/**
 * Auscultation quiz inside the cardiology course (build 1.2.4): ten
 * rounds, one random real clip each, four close label options
 * (same-category labels preferred as distractors), instant verdict
 * and a running score; the best score persists locally. Loading and
 * playback mirror AuscultationTrainerScreen exactly (manifest-driven
 * pack download, clips cached on device).
 */
@Composable
fun AuscultationQuizScreen(store: EcgProgressStore, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember { WataniRepository(context) }
    val state = remember { AuscultationQuizState(store, repo, TOTAL_ROUNDS) }

    LaunchedEffect(Unit) {
        if (repo.getAuscultationEnvelope() == null) {
            // F6: hand the first download to the process-level
            // manager and stay in the loading state — the observers
            // below reload from disk the moment it lands (or settle
            // the failure state), and leaving this screen no longer
            // kills the transfer.
            PackDownloadManager.startDownload(context, "auscultation.json")
        } else {
            state.reloadQuiz()
        }
    }

    // F6: the manager announces the pack's fate.
    val packState by PackDownloadManager.state.collectAsStateWithLifecycle()
    LaunchedEffect(packState.completedRuns["auscultation.json"]) {
        if (state.clips.isEmpty() && (packState.completedRuns["auscultation.json"] ?: 0) > 0) {
            state.reloadQuiz()
        }
    }
    LaunchedEffect(packState.failed, packState.downloading) {
        if ("auscultation.json" in packState.failed &&
            "auscultation.json" !in packState.downloading && state.clips.isEmpty()
        ) {
            state.reloadQuiz()
        }
    }

    DisposableEffect(Unit) {
        onDispose { state.stopPlayer() }
    }

    EcgSubScaffold(title = sy.medpro.watani.data.tr("اختبار الإصغاء"), onBack = onBack) {
        CenteredContent(maxWidth = WidthBreakpoints.READING_MAX) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when {
                state.isLoading -> CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                state.loadFailed -> Text(sy.medpro.watani.data.tr("حزمة الأصوات غير متاحة — نزّلها أولًا من وحدة الإصغاء القلبي."), fontSize = 14.sp)
                state.finished -> AuscQuizFinishedPane(state)
                else -> AuscQuizRoundPane(state, onPlay = { state.playCurrent(scope) }, onBack = onBack)
            }
        }
        }
    }
}
