package sy.medpro.watani.ui.ecg

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import sy.medpro.watani.data.EcgEnvelope
import sy.medpro.watani.data.PackDownloadManager
import sy.medpro.watani.data.WataniRepository

/** Load state of the ECG course (batch 5.4 holder seam): the loaded
 * envelope, the loading flag and the sample-fallback flag, with the
 * disk-only reload that used to be a local function of the screen. */
internal class EcgLoadState {
    var envelope by mutableStateOf<EcgEnvelope?>(null)
    var isLoading by mutableStateOf(true)
    var usedSample by mutableStateOf(false)

    // Disk-only reload (cache audit fix F6, 1.2.45): reads the
    // installed pack, silently refreshes it if stale, falls back
    // to the bundled sample, and settles the screen state. NEVER
    // starts a download — the first download belongs to
    // PackDownloadManager (below), so it survives leaving this
    // screen; a reload that itself started downloads would loop
    // on the manager's completion signal.
    suspend fun reload(repo: WataniRepository) {
        var env = repo.getEcgEnvelope()
        // 1.2.6: a local pack is no longer the end of the story — if
        // the server republished ecg.json, silently swap in the new
        // file before first paint (any failure keeps the local copy).
        if (env != null && repo.refreshSectionIfStale("ecg.json")) {
            env = repo.getEcgEnvelope() ?: env
        }
        if (env == null) {
            env = repo.getBundledEcgEnvelope()
            usedSample = env != null
        }
        envelope = env
        isLoading = false
    }
}

/** Navigation state of the ECG course (batch 5.4 holder seam): the
 * internal (dest, patternId, stripId) stack of 1.2.22 plus the
 * progress tick that refreshes the home figures on every pop. */
internal class EcgNavState {
    var stack by mutableStateOf(listOf(EcgNavEntry(EcgDest.HOME)))
    var progressTick by mutableStateOf(0)

    val top: EcgNavEntry get() = stack.last()

    fun push(
        d: EcgDest,
        patternId: String? = top.patternId,
        stripId: String? = top.stripId
    ) {
        stack = stack + EcgNavEntry(d, patternId, stripId)
    }

    // One step back (1.2.22): shared by every sub-screen's top-bar
    // back and the system back button; exits the course only from
    // the course HOME.
    fun stepBack(onBack: () -> Unit) {
        if (stack.size > 1) {
            stack = stack.dropLast(1)
        } else {
            onBack()
        }
        progressTick++
    }
}

/** The load effects of the ECG course (batch 5.4): the first-open
 * download hand-off and the PackDownloadManager observers. */
@Composable
internal fun EcgLoadEffects(
    loadState: EcgLoadState,
    repo: WataniRepository,
    context: android.content.Context
) {
    LaunchedEffect(Unit) {
        if (repo.getEcgEnvelope() == null) {
            // F6: hand the first download to the process-level
            // manager and stay in the loading state — the observers
            // below reload from disk the moment it lands (or settle
            // through the bundled sample on failure).
            PackDownloadManager.startDownload(context, "ecg.json")
        } else {
            loadState.reload(repo)
        }
    }

    // F6: the manager announces the pack's fate.
    val packState by PackDownloadManager.state.collectAsStateWithLifecycle()
    LaunchedEffect(packState.completedRuns["ecg.json"]) {
        if (loadState.envelope == null && (packState.completedRuns["ecg.json"] ?: 0) > 0) {
            loadState.reload(repo)
        }
    }
    LaunchedEffect(packState.failed, packState.downloading) {
        if ("ecg.json" in packState.failed && "ecg.json" !in packState.downloading &&
            loadState.envelope == null
        ) {
            loadState.reload(repo)
        }
    }
}

@Composable
internal fun EcgStripUsageEffect(stripId: String?, context: android.content.Context) {
    // بوابة الأدوات (1.2.54): فتح شريط/وحدة تدريب = استخدام واحد
    // لأداة «القلب والإصغاء».
    LaunchedEffect(stripId) {
        if (stripId != null) {
            sy.medpro.watani.data.ToolUsageStore.recordUse(context, "ecg_course")
        }
    }
}
