package sy.medpro.watani.ui.ecg

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import sy.medpro.watani.ui.CenteredContent
import sy.medpro.watani.ui.WidthBreakpoints
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import sy.medpro.watani.data.EcgEnvelope

private const val TOTAL_ROUNDS = 10
private const val SECONDS_PER_ROUND = 10
private const val ROUND_TICK_MS = 1000L
private const val MILLIS_PER_SECOND = 1000L

/**
 * Flash drills (build 1.2.4): ten strips, ten seconds each, four
 * close options (same category first). Instant verdict; misses are
 * recorded per pattern and raise that pattern's draw weight in later
 * rounds and later sessions — the drill adapts to the student's own
 * errors. The end screen reviews every missed pattern.
 */
@Composable
fun FlashDrillScreen(
    envelope: EcgEnvelope,
    store: EcgProgressStore,
    onOpenPattern: (String) -> Unit,
    onBack: () -> Unit
) {
    val state = remember {
        FlashDrillState(envelope, store, TOTAL_ROUNDS, SECONDS_PER_ROUND)
    }

    LaunchedEffect(state.started, state.round, state.pickedId, state.timedOut) {
        // C7: the countdown runs only while the interaction is unlocked.
        val interactionLocked = !state.started || state.finished || state.pickedId != null || state.timedOut
        if (interactionLocked) return@LaunchedEffect
        // موعد نهائي على ساعة رتيبة — لا انحراف عدّ نبضات.
        val deadlineMs = android.os.SystemClock.elapsedRealtime() +
            state.secondsLeft * MILLIS_PER_SECOND
        while (true) {
            val left = sy.medpro.watani.data.remainingSecondsUntil(
                deadlineMs, android.os.SystemClock.elapsedRealtime()
            )
            state.secondsLeft = left
            if (left <= 0) break
            delay(ROUND_TICK_MS)
        }
        if (state.pickedId == null && !state.finished) {
            state.answer(null)
        }
    }

    EcgSubScaffold(title = sy.medpro.watani.data.tr("تدريب اللمحات"), onBack = onBack) {
        CenteredContent(maxWidth = WidthBreakpoints.READING_MAX) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!state.started) {
                DrillStartPane {
                    state.started = true
                    state.nextRound()
                }
                return@Column
            }
            if (state.finished) {
                DrillFinishedPane(state, onOpenPattern)
                return@Column
            }
            val q = state.question
            if (q == null) {
                Text(sy.medpro.watani.data.tr("لا شرائط كافية للتدريب بعد."), fontSize = 14.sp)
                return@Column
            }
            DrillQuestionPane(state, q)
        }
        }
    }
}
