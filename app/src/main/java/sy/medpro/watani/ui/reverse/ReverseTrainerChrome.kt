package sy.medpro.watani.ui.reverse

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import sy.medpro.watani.data.PackDownloadManager
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.brandInk

// Wave 5 cluster 5 batch 5.2: ReverseTrainerScreen's pack
// observers and its loading / empty branches, split out of
// ReverseTrainerScreen.kt (same package); verbatim moves;
// behaviour unchanged.

// F6: the manager announces the pack's fate — a finished
// download reloads the screen from disk, a failed one settles
// the loading state, and the live progress feeds the bar.
@Composable
internal fun ReverseTrainerPackObservers(state: ReverseTrainerState) {
    val packState by PackDownloadManager.state.collectAsStateWithLifecycle()
    LaunchedEffect(packState.completedRuns["reverse.json"]) {
        if (state.reverseEnvelope == null && (packState.completedRuns["reverse.json"] ?: 0) > 0) {
            state.reloadPack()
        }
    }
    LaunchedEffect(packState.failed, packState.downloading) {
        if ("reverse.json" in packState.failed && "reverse.json" !in packState.downloading &&
            state.reverseEnvelope == null
        ) {
            state.isLoading = false
        }
    }
    LaunchedEffect(packState.progress["reverse.json"]) {
        packState.progress["reverse.json"]?.let { state.downloadProgress = it }
    }
}

@Composable
internal fun ReverseTrainerLoadingContent(statusText: String, downloadProgress: Float) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        CircularProgressIndicator(color = brandInk())
        Spacer(modifier = Modifier.height(16.dp))
        Text(sy.medpro.watani.data.tr(statusText), fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(8.dp))
        LinearProgressIndicator(progress = { downloadProgress }, modifier = Modifier.fillMaxWidth().height(8.dp), color = brandInk())
    }
}

@Composable
internal fun ReverseTrainerEmptyContent(onRetry: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Default.CloudDownload, contentDescription = null, tint = brandInk(), modifier = Modifier.size(64.dp))
        Spacer(modifier = Modifier.height(12.dp))
        Text(sy.medpro.watani.data.tr("تعذر تحميل حزمة «اقلبها»."), fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Spacer(modifier = Modifier.height(8.dp))
        Button(
            shape = MaterialTheme.shapes.medium,
            onClick = onRetry,
            colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary)
        ) {
            Text(sy.medpro.watani.data.tr("إعادة المحاولة"))
        }
    }
}

@Composable
internal fun ReverseTrainerContent(state: ReverseTrainerState, modifier: Modifier = Modifier) {
    Box(modifier = modifier.background(MaterialTheme.colorScheme.background)) {
        when {
            state.isLoading -> ReverseTrainerLoadingContent(state.statusText, state.downloadProgress)
            state.reverseEnvelope?.rounds.isNullOrEmpty() -> ReverseTrainerEmptyContent { state.loadPack() }
            state.currentRound != null -> {
                val round = state.currentRound!!
                key(round.id, state.roundAttempt) {
                    ReverseRoundPlay(
                        round = round,
                        onFinished = state::onRoundFinished,
                        onExit = { state.currentRound = null },
                        onReplay = { state.roundAttempt++ }
                    )
                }
            }
            else -> {
                val rounds = state.reverseEnvelope!!.rounds!!
                ReverseRoundList(
                    state = ReverseRoundListState(
                        rounds = rounds,
                        bestScores = state.bestScores,
                        intruderStreak = state.intruderStreak,
                        intruderBestStreak = state.intruderBestStreak,
                        filters = ReverseRoundFilters(
                            systemFilter = state.systemFilter,
                            patternFilter = state.patternFilter,
                            difficultyFilter = state.difficultyFilter
                        )
                    ),
                    callbacks = ReverseRoundListCallbacks(
                        onSystemFilter = { state.systemFilter = it },
                        onPatternFilter = { state.patternFilter = it },
                        onDifficultyFilter = { state.difficultyFilter = it },
                        onPick = { picked -> state.pickRound(picked) },
                        onMixed = { state.pickMixed(rounds) }
                    )
                )
            }
        }
    }
}
