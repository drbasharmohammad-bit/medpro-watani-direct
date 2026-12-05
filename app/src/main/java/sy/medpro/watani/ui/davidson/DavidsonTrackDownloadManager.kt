package sy.medpro.watani.ui.davidson

import kotlinx.coroutines.CancellationException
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
