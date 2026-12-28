package sy.medpro.watani.ui.davidson
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.DavidsonStore
import sy.medpro.watani.ui.theme.brandInk
import kotlinx.coroutines.CancellationException
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import sy.medpro.watani.data.DavTrack


/**
 * Build 1.2.72 (downloads audit D2) — the Davidson whole-track
 * download round lives HERE, on a process-owned scope, not on
 * the track screen's composition scope.
 *
 * On 1.2.71 the round ran in the screen's rememberCoroutineScope:
 * navigating away killed it mid-track with no trace, the only
 * progress signal was an indeterminate spinner (no file counter),
 * and a failed round looked exactly like a track that was never
 * downloaded. The manager publishes the round's (done/total)
 * file counter and a DECIDED end state (succeeded / failed) that
 * the screen renders; the round itself survives the screen.
 *
 * The store round is injected as [start]'s runner so the state
 * machine is unit-testable without the store or the network.
 */
class DavidsonTrackDownloadManager(
    private val scope: CoroutineScope =
        CoroutineScope(SupervisorJob() + Dispatchers.IO)
) {

    data class State(
        /** Which track the round belongs to (1.2.73: the
         * manager is shared by every Davidson-style track, so
         * Davidson-ar and Wadih-ar are different rounds). */
        val trackId: String? = null,
        val lang: String? = null,
        val running: Boolean = false,
        val done: Int = 0,
        val total: Int = 0,
        /** Decided failure of the last finished round. */
        val failed: Boolean = false,
        /** Successful rounds completed by this manager. */
        val completedRuns: Int = 0
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    private var job: Job? = null

    /**
     * Starts a round for [lang] of the Davidson track; a
     * no-op while one is already running (a second tap never
     * doubles the round). Kept for the Davidson callers and
     * the 1.2.72 tests — new tracks use
     * [start(trackId, lang, runner)][start].
     */
    @Suppress("TooGenericExceptionCaught", "SwallowedException")
    fun start(
        lang: String,
        runner: suspend (onProgress: (done: Int, total: Int) -> Unit) -> Boolean
    ) = start(DavTrack.DAVIDSON.id, lang, runner)

    /**
     * Starts a round for [lang] of the track [trackId]; a
     * no-op while a round is already running (one round at a
     * time across all tracks — the published state is a
     * single slot, so two concurrent rounds would clobber
     * each other's counter). [runner] performs the actual
     * download, reporting (done, total) file counts, and
     * returns true only when the track is complete.
     *
     * The broad catch is the contract, not a swallow: ANY runner
     * failure becomes the round's published decided failure
     * state — it is surfaced in the UI, never hidden.
     */
    @Suppress("TooGenericExceptionCaught", "SwallowedException")
    fun start(
        trackId: String,
        lang: String,
        runner: suspend (onProgress: (done: Int, total: Int) -> Unit) -> Boolean
    ) {
        if (_state.value.running) return
        _state.value = State(trackId = trackId, lang = lang, running = true)
        job = scope.launch {
            val ok = try {
                runner { done, total ->
                    _state.update { st ->
                        if (st.running) st.copy(done = done, total = total) else st
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                false
            }
            _state.update { st ->
                st.copy(
                    running = false,
                    failed = !ok,
                    completedRuns =
                        if (ok) st.completedRuns + 1 else st.completedRuns
                )
            }
        }
    }

    companion object {
        /** The process-wide manager the track screen uses. */
        val shared = DavidsonTrackDownloadManager()
    }
}

/** Starts the manager's whole-track round for [lang] of this
 * store's track. */
internal fun startDavTrackDownload(store: DavidsonStore, lang: String) {
    DavidsonTrackDownloadManager.shared.start(store.track.id, lang) { onProgress ->
        store.downloadTrack(lang, onProgress)
    }
}

/**
 * 1.2.72 D2: collects the download manager's state and fires
 * [onRoundCompleted] once when a round for [lang] finishes
 * successfully while the collecting screen is alive. Extracted
 * from DavidsonTrackScreen so the screen stays within its
 * length/complexity budget; the behaviour is the wiring that
 * used to sit inline there.
 */
@Composable
internal fun rememberDavDownloadState(
    trackId: String,
    lang: String,
    onRoundCompleted: () -> Unit
): DavidsonTrackDownloadManager.State {
    val state by DavidsonTrackDownloadManager.shared.state.collectAsStateWithLifecycle()
    var seenCompletedRuns by remember(trackId, lang) { mutableStateOf(state.completedRuns) }
    LaunchedEffect(state.completedRuns) {
        if (state.completedRuns != seenCompletedRuns) {
            seenCompletedRuns = state.completedRuns
            if (state.lang == lang && state.trackId == trackId) onRoundCompleted()
        }
    }
    return state
}

// 1.2.72 D2: deliberate Compose state/callback threading — the
// row's whole contract is the round's published state (the
// ConceptsImagesIncompleteCard LongParameterList precedent).
@Suppress("LongParameterList")
@Composable
internal fun DavDownloadRow(
    downloading: Boolean,
    downloaded: Boolean,
    strings: DavStrings,
    onDownload: () -> Unit,
    // 1.2.72 D2: the running round's file counter («جارٍ التحميل
    // 3/25») and the decided failure text of a finished round.
    progressText: String? = null,
    failureText: String? = null
) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Button(enabled = !downloading, onClick = onDownload) {
                Text(if (downloaded) strings.downloaded else strings.downloadTrack)
            }
            if (downloading) {
                Spacer(Modifier.width(10.dp))
                CircularProgressIndicator(color = brandInk(), modifier = Modifier.size(20.dp))
                if (progressText != null) {
                    Spacer(Modifier.width(10.dp))
                    Text(sy.medpro.watani.data.tr(progressText), fontSize = 13.sp, color = davMuted())
                }
            }
        }
        if (failureText != null) {
            Spacer(Modifier.height(6.dp))
            Text(sy.medpro.watani.data.tr(failureText),
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}
