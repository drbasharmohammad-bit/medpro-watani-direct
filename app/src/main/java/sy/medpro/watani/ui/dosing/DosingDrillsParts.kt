package sy.medpro.watani.ui.dosing

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import sy.medpro.watani.data.DosingDrillDto
import sy.medpro.watani.data.PackDownloadManager
import sy.medpro.watani.data.WataniRepository
import sy.medpro.watani.ui.skills.SkillsProgress

/** Load state of the dosing screen (batch 5.4 holder seam): the pack
 * list, the loading flag and the visible error — with the disk-only
 * reload and the entry-point load that used to be local functions of
 * the screen, moved verbatim. */
private fun isUsableDrill(drill: DosingDrillDto): Boolean {
    val options = drill.options
    val correct = drill.correctIndex
    return !options.isNullOrEmpty() && options.size >= 2 &&
        correct != null && correct in options.indices
}

internal class DosingLoadState {
    var drills by mutableStateOf<List<DosingDrillDto>>(emptyList())
    var isLoading by mutableStateOf(true)
    var errorMessage by mutableStateOf<String?>(null)

    // Disk-only reload (F6): reads the installed pack, silently
    // refreshes it if stale, falls back to the bundled drills, and
    // settles the screen state. NEVER starts a download — a reload
    // that did would loop on the manager's completion signal.
    // Catch convention: T9 documented keep — reload failure sets a visible Arabic errorMessage and finally ends loading.
    @Suppress("TooGenericExceptionCaught")
    suspend fun reload(context: android.content.Context) {
        // Skeleton only when nothing is shown yet (GermanCases pattern).
        if (drills.isEmpty()) isLoading = true
        errorMessage = null
        try {
            val repo = WataniRepository(context)
            var list = repo.getDosingDrills()
            // 1.2.6: silently refresh a stale local pack (see
            // WataniRepository.refreshSectionIfStale).
            if (!list.isNullOrEmpty() && repo.refreshSectionIfStale("dosing_drills.json")) {
                list = repo.getDosingDrills() ?: list
            }
            if (list.isNullOrEmpty()) {
                list = repo.getBundledDosingDrills()
            }
            val usable = list?.filter { isUsableDrill(it) } ?: emptyList()
            if (usable.isNotEmpty()) {
                drills = usable
            } else if (drills.isEmpty()) {
                errorMessage = "تعذر تحميل تدريبات الجرعات. يرجى التحقق من اتصال الإنترنت وإعادة المحاولة."
            }
        } catch (e: Exception) {
            if (drills.isEmpty()) errorMessage = "خطأ في الاتصال: ${e.localizedMessage ?: "تأكد من اتصالك بالإنترنت"}"
        } finally {
            isLoading = false
        }
    }

    // Entry point (cache audit fix F6, 1.2.45): with no pack on
    // disk, the first download is handed to the process-level
    // PackDownloadManager and the screen stays in its loading
    // state — leaving the screen no longer kills the transfer,
    // and the observers below reload from disk when it lands.
    suspend fun load(context: android.content.Context) {
        val repo = WataniRepository(context)
        if (repo.getDosingDrills().isNullOrEmpty()) {
            if (drills.isEmpty()) isLoading = true
            errorMessage = null
            PackDownloadManager.startDownload(context, "dosing_drills.json")
        } else {
            reload(context)
        }
    }
}

/** Session state of the dosing screen (batch 5.4 holder seam): the
 * shuffled pool, the position, the current choice and the recorded
 * answers, with the session transitions that used to be local
 * functions of the screen. */
internal class DosingSessionState {
    var inSession by mutableStateOf(false)
    var finished by mutableStateOf(false)
    var sessionDrills by mutableStateOf<List<DosingDrillDto>>(emptyList())
    var currentIndex by mutableIntStateOf(0)
    var chosen by mutableStateOf<Int?>(null)
    var answers by mutableStateOf<List<DrillAnswer>>(emptyList())

    fun startSession(pool: List<DosingDrillDto>) {
        sessionDrills = pool.shuffled()
        currentIndex = 0
        chosen = null
        answers = emptyList()
        finished = false
        inSession = true
    }

    fun choose(context: android.content.Context, idx: Int) {
        if (chosen != null) return
        val drill = sessionDrills[currentIndex]
        chosen = idx
        val correctIdx = drill.correctIndex ?: -1
        answers = answers + DrillAnswer(drill.id ?: "", idx, correctIdx)
        drill.id?.let {
            SkillsProgress.recordDrillAnswer(context, it, idx == correctIdx)
        }
    }

    fun next() {
        if (currentIndex >= sessionDrills.lastIndex) {
            finished = true
        } else {
            currentIndex++
            chosen = null
        }
    }
}

// بوابة الأدوات (1.2.54): إنهاء جلسة جرعات = استخدام واحد.
@Composable
internal fun DosingFinishedEffect(finished: Boolean, context: android.content.Context) {
    LaunchedEffect(finished) {
        if (finished) {
            sy.medpro.watani.data.ToolUsageStore.recordUse(context, "dosing_trainer")
        }
    }
}

@Composable
internal fun DosingPackEffects(loadState: DosingLoadState, context: android.content.Context) {
    // F6: the manager announces the pack's fate — completion
    // reloads from disk; failure also reloads, which settles the
    // screen through the bundled fallback (or the error text).
    val packState by PackDownloadManager.state.collectAsStateWithLifecycle()
    LaunchedEffect(packState.completedRuns["dosing_drills.json"]) {
        if (loadState.drills.isEmpty() && (packState.completedRuns["dosing_drills.json"] ?: 0) > 0) {
            loadState.reload(context)
        }
    }
    LaunchedEffect(packState.failed, packState.downloading) {
        if ("dosing_drills.json" in packState.failed &&
            "dosing_drills.json" !in packState.downloading && loadState.drills.isEmpty()
        ) {
            loadState.reload(context)
        }
    }
}

@Composable
internal fun DosingScreenBody(
    loadState: DosingLoadState,
    session: DosingSessionState,
    context: android.content.Context,
    scope: kotlinx.coroutines.CoroutineScope
) {
    when {
        loadState.isLoading -> DosingLoadingColumn()
        loadState.drills.isEmpty() -> DosingLoadErrorColumn(
            errorMessage = loadState.errorMessage,
            onRetry = { scope.launch { loadState.load(context) } }
        )
        session.finished -> DosingSessionResult(
            score = DosingScoring.score(session.answers),
            drillsById = loadState.drills.associateBy { it.id ?: "" },
            onRestart = { session.startSession(loadState.drills) },
            onHome = { session.inSession = false; session.finished = false }
        )
        session.inSession && session.sessionDrills.isNotEmpty() -> {
            val drill = session.sessionDrills[session.currentIndex]
            DosingDrillCard(
                state = DosingDrillState(drill, session.currentIndex + 1, session.sessionDrills.size, session.chosen),
                onChoose = { idx -> session.choose(context, idx) },
                onNext = { session.next() }
            )
        }
        else -> DosingHome(
            drills = loadState.drills,
            onStartAll = { session.startSession(loadState.drills) },
            onStartWeak = { weak ->
                val pool = loadState.drills.filter { (it.id ?: "") in weak }
                if (pool.isNotEmpty()) session.startSession(pool)
            }
        )
    }
}
