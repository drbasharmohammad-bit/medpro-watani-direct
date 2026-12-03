package sy.medpro.watani.data

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Shared state of the one «ادرس مع ميد برو» pack download.
 * [completedRuns] counts SUCCESSFUL installs: screens watch it to
 * reload the pack from disk exactly once per finished download,
 * without the download itself living in any screen.
 *
 * 1.2.72: the image phase publishes its own live counts —
 * [imagesDone]/[imagesTotal] drive the completion card's counter
 * while the phase runs, and a run that lands most images but not
 * all ends DECIDED with [imagesRemaining] > 0 (not «failed»: the
 * pack works, the retry fetches only the missing images).
 */
data class ConceptsPackDownloadState(
    val downloading: Boolean = false,
    val progress: Float = 0f,
    val failed: Boolean = false,
    val completedRuns: Int = 0,
    val imagesDone: Int = 0,
    val imagesTotal: Int = 0,
    val imagesRemaining: Int = 0
)

/**
 * «ادرس مع ميد برو» pack download manager (concepts fix, build
 * 1.2.21 — root-cause fix for the section never appearing on slow
 * connections).
 *
 * Why this exists: the pack's only download used to run inside a
 * screen-scoped coroutine (a LaunchedEffect in
 * rememberConceptUnits, later a rememberCoroutineScope in
 * LibraryScreen), so leaving the Library tab, an ON_RESUME refresh
 * bump, or process death killed it mid-flight — and because the
 * Pages origin ignores Range requests (verified live: a Range
 * request is answered 200 with the full 5.2MB body), every killed
 * attempt restarted from zero and never finished.
 *
 * The bank sections solved the «download must outlive the screen»
 * half of this by running downloads in MainViewModel's
 * viewModelScope with progress in a shared StateFlow. This manager
 * follows the same pattern one level lower — a process-wide
 * singleton scope (SupervisorJob, like FocusTimerEngine) — because
 * the Library's own ViewModel is created inside the Library
 * composition and the pack state is also read from the quiz screen;
 * the download must survive ALL of those compositions coming and
 * going. A screen only STARTS the download and OBSERVES [state];
 * navigating away and back shows the live progress/completion as
 * it is, and an ON_RESUME re-check never touches a running job
 * (it only refreshes the manifest status in rememberConceptUnits).
 *
 * Resume note (verified 15 Nov 2026): true byte-range resume is
 * NOT possible for this pack today — the Pages origin ignores
 * Range (200 + full body), and the only Range-capable route, the
 * gateway's R2-backed /v1/content, requires an activation token
 * and serves only its restricted allow-list, which the free
 * concepts.json is deliberately not part of. So an interrupted
 * download still restarts the transfer — but it now restarts and
 * COMPLETES in the background instead of dying silently with the
 * screen, which is the behaviour the doctor ordered («تنزيل كامل
 * صريح ثم تصفح بلا إنترنت», exactly like the banks).
 *
 * 1.2.72: the run is also CANCELLABLE ([cancelDownload]) and its
 * image phase reports per-image counts — the 1.2.71 run could
 * neither be stopped nor observed, so on a slow connection its
 * 236 sequential image fetches sat behind a frozen bar for over
 * an hour, indistinguishable from a hang.
 */
object ConceptsPackManager {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null

    /**
     * Run generation: bumped on every start and every cancel, so
     * a late progress callback from a dying run can never write
     * into the state of the run that replaced it.
     */
    private var downloadSeq = 0

    private val _state = MutableStateFlow(ConceptsPackDownloadState())
    val state: StateFlow<ConceptsPackDownloadState> = _state.asStateFlow()

    /**
     * Starts the pack download/update unless one is already
     * running (extra taps and re-checks are no-ops — a refresh must
     * never cancel or restart an in-flight download). The result is
     * published on [state]: full success bumps
     * [ConceptsPackDownloadState.completedRuns]; a run whose image
     * bundle landed only partially ends with
     * [ConceptsPackDownloadState.imagesRemaining] set (decided, not
     * failed); a run that never got the pack ends
     * [ConceptsPackDownloadState.failed] so the card can offer a
     * retry. Never throws.
     *
     * 1.2.70 IMG: «success» here means the WHOLE bundle —
     * WataniRepository.downloadConceptsPack completes only when
     * the pack AND every clinical image its units reference are on
     * the device, so an image shortfall lands on this same state
     * and the card's retry re-runs the download, which then
     * fetches only the missing images.
     */
    @Suppress("TooGenericExceptionCaught")
    fun startDownload(context: Context) {
        if (_state.value.downloading) return
        val appContext = context.applicationContext
        val seq = ++downloadSeq
        _state.update {
            it.copy(
                downloading = true, progress = 0f, failed = false,
                imagesDone = 0, imagesTotal = 0, imagesRemaining = 0
            )
        }
        job = scope.launch {
            val result = try {
                WataniRepository(appContext).downloadConceptsPack(
                    onProgress = { p ->
                        if (seq == downloadSeq) {
                            _state.update { st -> st.copy(progress = p) }
                        }
                    },
                    onImagesProgress = { done, total ->
                        if (seq == downloadSeq) {
                            _state.update { st ->
                                st.copy(imagesDone = done, imagesTotal = total)
                            }
                        }
                    }
                )
            } catch (e: CancellationException) {
                // cancelDownload() already settled the visible
                // state; a cancelled run is not a failure and must
                // not overwrite it.
                throw e
            } catch (e: Exception) {
                // Catch convention §1.2/2+3: log the cause, and report the
                // remaining count from the last known progress instead of
                // a fabricated 0 (0 here would claim "nothing remains").
                Log.w("ConceptsPackManager", "concepts pack download failed", e)
                val st = _state.value
                val knownRemaining =
                    if (st.imagesTotal > 0) (st.imagesTotal - st.imagesDone).coerceAtLeast(0) else 0
                ConceptsPackDownloadResult(complete = false, imagesRemaining = knownRemaining)
            }
            // Cancelled while a blocking fetch was finishing:
            // cancelDownload() owns the visible state now.
            if (!isActive) return@launch
            _state.update { st ->
                when {
                    result.complete -> st.copy(
                        downloading = false,
                        progress = 1f,
                        failed = false,
                        imagesRemaining = 0,
                        completedRuns = st.completedRuns + 1
                    )
                    result.imagesRemaining > 0 -> st.copy(
                        downloading = false,
                        failed = false,
                        imagesRemaining = result.imagesRemaining
                    )
                    else -> st.copy(downloading = false, failed = true)
                }
            }
        }
    }

    /**
     * Cancels the in-flight pack download (1.2.72). The visible
     * state settles immediately (not downloading, NOT failed — a
     * user cancel is a decision, not an error), the run's job is
     * cancelled so no further image fetch starts, and the
     * generation bump keeps the dying run's late callbacks out of
     * any future run's state. Images already landed stay landed:
     * the next start fetches only the missing ones. A cancel with
     * nothing running is a harmless no-op.
     */
    fun cancelDownload() {
        if (!_state.value.downloading) return
        downloadSeq++
        job?.cancel()
        job = null
        _state.update { it.copy(downloading = false) }
    }
}
