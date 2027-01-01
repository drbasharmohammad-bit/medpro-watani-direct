@file:Suppress("ThrowsCount", "UseCheckOrError") // retry loop rethrows real reasons

package sy.medpro.watani.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Shared state of the self-loading packs' first downloads, keyed
 * by section path. [completedRuns] counts SUCCESSFUL installs per
 * path: screens watch their path's counter to reload the pack from
 * disk exactly once per finished download, without the download
 * itself living in any screen.
 */
data class PackDownloadState(
    val downloading: Set<String> = emptySet(),
    val progress: Map<String, Float> = emptyMap(),
    val failed: Set<String> = emptySet(),
    val completedRuns: Map<String, Int> = emptyMap(),
    /** Last real failure reason per path (1.2.93) — banners
     * show it instead of a generic «check your connection». */
    val errors: Map<String, String> = emptyMap()
)

/**
 * First-download manager for the self-loading packs (build 1.2.45,
 * cache audit fix F6) — DDx, «اقلبها», the ECG course, OSCE
 * stations + procedures, dosing drills, auscultation, the study
 * guide and the German cases.
 *
 * Why this exists: each pack's first download used to run inside
 * its screen's own coroutine (a LaunchedEffect / rememberCoroutine
 * Scope in the screen), so leaving the screen mid-download killed
 * the job, and the next entry restarted the transfer (the Range
 * resume in downloadSection only softened this). That is the exact
 * defect class the concepts pack already solved with
 * ConceptsPackManager and the banks solved with MainViewModel's
 * scope. This manager applies the same pattern to the packs: a
 * process-wide singleton scope (SupervisorJob) owns the jobs, a
 * screen only STARTS its pack's download and OBSERVES [state] —
 * navigating away and back shows the live progress, and completion
 * is announced on [state] for whichever composition is present.
 *
 * Contract: [startDownload] is a no-op while the path is already
 * downloading (a re-entry or re-check never restarts an in-flight
 * job); success bumps the path's completedRuns and clears its
 * failure mark; failure marks the path failed and NEVER bumps
 * completedRuns. The job itself is the packs' historical first-
 * download flow — manifest, then the verified atomic
 * [WataniRepository.downloadSection] — unchanged.
 */
private const val HTTP_BAD_REQUEST = 400
private const val HTTP_NOT_FOUND = 404
private const val HTTP_GONE = 410

object PackDownloadManager {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(PackDownloadState())
    val state: StateFlow<PackDownloadState> = _state.asStateFlow()

    /** Starts [path]'s first download on the process scope unless
     * one is already running for it. Never throws. */
    @Suppress("LoopWithTooManyJumpStatements")
    fun startDownload(context: Context, path: String) {
        if (!markStarted(path)) return
        val appContext = context.applicationContext
        scope.launch {
            // fetchManifest and downloadSection already report
            // their own failures as Result; anything escaping them
            // (construction, IO) is simply this pack's failure
            // mark — except CancellationException, rethrown below.
            // 1.2.93 (owner's phone: supporting pack failed
            // with a generic message): retry the whole fetch
            // up to 3 times with backoff — a transient gateway/
            // network failure no longer ends the download —
            // and keep the REAL last reason for the banner.
            var lastError: String? = null
            var ok = false
            try {
                for (attempt in 1..MAX_ATTEMPTS) {
                    val result = downloadAttempt(appContext, path)
                    if (result.isSuccess) {
                        ok = true
                        break
                    }
                    lastError = result.exceptionOrNull()?.message
                        ?.takeIf { it.isNotBlank() }
                    // 1.2.116: الرفض الحاسم (404/400/410 أو قرار
                    // تفعيل/جهاز) لا يشفى بإعادة المحاولة —
                    // يُعرض فوراً بدل 3 جولات × إعادة تحميل.
                    val cause = result.exceptionOrNull()
                    if (cause is TerminalSectionFetchException ||
                        (cause is HttpDownloadException &&
                            cause.code in setOf(HTTP_BAD_REQUEST, HTTP_NOT_FOUND, HTTP_GONE))
                    ) break
                    if (attempt < MAX_ATTEMPTS) {
                        kotlinx.coroutines.delay(
                            RETRY_BACKOFF_MS * attempt
                        )
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                // Never leave the path marked downloading forever:
                // settle it as failed (retry stays possible), then
                // let the cancellation propagate.
                markFinished(path, false, lastError)
                throw e
            }
            markFinished(path, ok, lastError)
        }
    }

    /** One manifest+download attempt: failure as Result, except
     * CancellationException, which always propagates (never a
     * retryable download failure). */
    // Catch convention: any attempt failure becomes the pack's
    // failure mark after retries; cancellation rethrows.
    @Suppress("TooGenericExceptionCaught")
    private suspend fun downloadAttempt(
        appContext: Context,
        path: String
    ): Result<Unit> = try {
        val repo = WataniRepository(appContext)
        val entry = repo.fetchManifest()
            .getOrElse { throw it }?.files?.get(path)
            ?: throw IllegalStateException(
                "الحزمة غير موجودة في فهرس المحتوى"
            )
        repo.downloadSection(path, entry) { p ->
            markProgress(path, p)
        }.getOrElse { throw it }
        Result.success(Unit)
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    /** Marks [path] downloading; false when it already was (the
     * caller must then NOT start a second job). CAS loop so two
     * near-simultaneous starts can never both win. */
    internal fun markStarted(path: String): Boolean {
        while (true) {
            val current = _state.value
            if (path in current.downloading) return false
            val next = current.copy(
                downloading = current.downloading + path,
                progress = current.progress + (path to 0f),
                failed = current.failed - path
            )
            if (_state.compareAndSet(current, next)) return true
        }
    }

    /** Publishes the live progress of [path]'s running download. */
    internal fun markProgress(path: String, value: Float) {
        _state.update { st -> st.copy(progress = st.progress + (path to value)) }
    }

    /** Settles [path]'s download: success bumps its completedRuns
     * (the screens' reload trigger) and clears the failure mark;
     * failure marks it failed and leaves completedRuns untouched. */
    internal fun markFinished(path: String, success: Boolean, error: String? = null) {
        _state.update { st ->
            st.copy(
                downloading = st.downloading - path,
                progress = st.progress - path,
                failed = if (success) st.failed - path else st.failed + path,
                errors = if (success || error == null) {
                    st.errors - path
                } else {
                    st.errors + (path to error)
                },
                completedRuns = if (success) {
                    st.completedRuns + (path to ((st.completedRuns[path] ?: 0) + 1))
                } else {
                    st.completedRuns
                }
            )
        }
    }

    /** Test-only reset of the shared bookkeeping. */
    internal fun resetForTest() {
        _state.value = PackDownloadState()
    }

    private const val MAX_ATTEMPTS = 3
    private const val RETRY_BACKOFF_MS = 2_000L
}
