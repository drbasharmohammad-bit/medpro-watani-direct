package sy.medpro.watani.ui.firstaid
import sy.medpro.watani.data.tr

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.FirstAidIndexDto
import sy.medpro.watani.data.FirstAidIntegrationDto
import sy.medpro.watani.data.WataniRepository
import sy.medpro.watani.ui.theme.NotoSansArabicFontFamily
import java.io.File

/** Stages of the unit player (03-unit flow). */
internal enum class FaStage { HOME, PRECHECK, REFERENCE, TRAINING, EXIT, INTERACTIVE, FLASHCARDS, GLOSSARY }

// 1.2.38: LOCKED removed — no stage is ever locked (doctor's
// no-hard-locks decision); stages are DONE or openable (NOW/NEXT).
internal enum class FaStepState { DONE, NOW, NEXT }

/** Player inputs of the unit player (§3.1 (P) cure, batch 5.3). */
data class FaUnitPlayerState(
    val step: Int,
    val unitId: String,
    val isSession: Boolean,
    val index: FirstAidIndexDto,
    val integration: FirstAidIntegrationDto?
)

/** Player callbacks of the unit player (§3.1 (P) cure). */
data class FaUnitPlayerCallbacks(
    val unitTitleOf: (Int, String) -> String?,
    val onBack: () -> Unit,
    val onOpenUnit: (step: Int, unitId: String, isSession: Boolean) -> Unit,
    val onOpenBookletPdf: (File, String) -> Unit,
    val onBankAction: () -> Unit
)

/**
 * The unit player (merge phase 5, design models 03-unit + 04-quiz +
 * 05-reference):
 *
 * - Step 2 path unit, the literal flow: مدخل 5 ← مرجع ← تدريب 25 ←
 *   خروج 5 timed at [FA_EXIT_TIME_SECONDS], exit ≥60% opens the next
 *   unit via [FirstAidProgress]. The exit stage stays locked until
 *   the training is finished.
 * - Step 1 unit (no pre/exit/interactive in the source packs): مرجع ←
 *   تدريب كامل (15–25) ← بطاقات/قاموس; finishing the training
 *   completes the unit. Its media figures download WITH the unit and
 *   render at their in-text markers in the reference.
 * - Integration sessions: a single unlocked 25-question training.
 *
 * Wrong answers in every quiz stage go through
 * [FirstAidMistakeWiring] (phase 6). Integration links of the unit
 * navigate to the linked unit of the other book.
 */
@Composable
fun FirstAidUnitPlayer(
    state: FaUnitPlayerState,
    bankActionLabel: String?,
    callbacks: FaUnitPlayerCallbacks
) {
    val context = LocalContext.current
    val repo = remember { WataniRepository(context) }
    val scope = rememberCoroutineScope()
    val bookletOpener = rememberBookletOpener(repo, callbacks.onOpenBookletPdf)
    // 1.2.47: booklet titles derive from this step's systems.
    bookletOpener.systems = state.index.systems.orEmpty()

    // 1.2.45: the failure state carries a real retry — bumping the
    // attempt re-runs the load effect below (the doctor's rule: no
    // loading state without a resolution — content, or an error the
    // student can act on).
    val load = remember(state.unitId) { FaUnitLoadSession() }

    FaUnitResumeEffects(state, load, context)

    LaunchedEffect(state.unitId, load.loadAttempt) {
        load.loadFailed = false
        val loaded = repo.getFirstAidUnit(state.step, state.unitId)
        load.pkg = loaded
        load.loadFailed = loaded == null
        // Step-1 figures download WITH the unit (plan §4.3).
        load.mediaFiles = resolveUnitMedia(repo, state.unitId, loaded)
    }

    BackHandler(enabled = load.stage != FaStage.HOME) { load.stage = FaStage.HOME }

    val pack = load.pkg
    if (pack == null) {
        FaUnitLoadingState(
            title = callbacks.unitTitleOf(state.step, state.unitId) ?: state.unitId,
            loadFailed = load.loadFailed,
            onBack = callbacks.onBack,
            onRetry = { load.loadAttempt++ }
        )
        return
    }

    val meta = pack.unit
    val title = meta?.titleAr ?: callbacks.unitTitleOf(state.step, state.unitId) ?: state.unitId

    FaUnitPlayerLoaded(
        state = FaUnitLoadedState(
            stage = load.stage,
            home = FaUnitHomeState(
                step = state.step, isSession = state.isSession, pack = pack,
                title = title, progressTick = load.progressTick
            ),
            links = FaUnitHomeLinks(index = state.index, integration = state.integration),
            mediaFiles = load.mediaFiles,
            unitId = state.unitId
        ),
        actions = FaUnitLoadedActions(
            callbacks = callbacks,
            onStage = { load.stage = it },
            onOpenBooklet = { booklet -> bookletOpener.openIn(scope, booklet) },
            onProgressTick = { load.progressTick++ }
        ),
        bankActionLabel = bankActionLabel
    )
}

/** The unit's universal-resume effects (1.2.75): restore the
 * stored stage on open, record every stage change, and clear
 * the resume once the unit completes. */
@Composable
private fun FaUnitResumeEffects(
    state: FaUnitPlayerState,
    load: FaUnitLoadSession,
    context: Context
) {
// 1.2.75 universal resume: re-opening a unit lands on the
// stage the student was in — the Davidson reading-block
// pattern, per unit. A unit never opened, or already DONE,
// starts at its home ("start at 0 when not started or
// done"); a stored stage name that no longer exists is
// ignored the same way.
LaunchedEffect(state.unitId) {
    val stored = FirstAidUnitResume.unitStage(context, state.unitId)
    val stage = stored?.let { runCatching { FaStage.valueOf(it) }.getOrNull() }
    val done = FirstAidProgress.isUnitDone(
        context, state.step, state.unitId, state.isSession
    )
    if (stage != null && stage != FaStage.HOME && !done) {
        load.stage = stage
    }
}

// Every stage change is recorded — including the return to
// HOME, so a student who went back to the unit home and
// left re-opens at the home, not mid-stage.
LaunchedEffect(load.stage) {
    FirstAidUnitResume.recordUnitStage(context, state.unitId, load.stage.name)
}

// The moment the unit completes, its resume is cleared: the
// next open starts at the unit home, and the reference
// scroll with it. progressTick bumps on every progress mark
// (precheck / training / exit / flashcards), so the check
// re-runs exactly when completion can have happened.
LaunchedEffect(load.progressTick) {
    if (FirstAidProgress.isUnitDone(context, state.step, state.unitId, state.isSession)) {
        FirstAidUnitResume.clearUnitStage(context, state.unitId)
        FirstAidUnitResume.clearReferenceScroll(context, state.unitId)
    }
}
}

/**
 * First-open loading shape of the unit player (1.2.45). Before the
 * background warm-up existed, this state was a lone spinner on the
 * bare ivory field — the whole screen read as a washed-out blank page
 * for the full duration of the one genuine network fetch (device
 * report, 23 Nov 2026). The skeleton mirrors the unit home instead —
 * title block and the white stage card in the design's own track
 * colour — with a small spinner and caption, so the wait reads as the
 * unit arriving, not as an empty screen.
 */
// Skeleton proportions as named design constants (values unchanged
// from the drawn design; named in the 1.2.45 detekt pass).
private const val SKELETON_TITLE_FRACTION = 0.55f
private const val SKELETON_HEADING_FRACTION = 0.85f
private const val SKELETON_ROW_TITLE_FRACTION = 0.5f
private const val SKELETON_ROW_SUBTITLE_FRACTION = 0.75f
private const val SKELETON_ROW_COUNT = 3

@Composable
internal fun FaUnitLoadingSkeleton() {
    Column(modifier = Modifier.padding(top = 8.dp)) {
        Box(
            modifier = Modifier.fillMaxWidth(SKELETON_TITLE_FRACTION).height(15.dp)
                .clip(androidx.compose.foundation.shape.RoundedCornerShape(7.dp))
                .background(faTrack())
        )
        Spacer(modifier = Modifier.height(9.dp))
        Box(
            modifier = Modifier.fillMaxWidth(SKELETON_HEADING_FRACTION).height(24.dp)
                .clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                .background(faTrack())
        )
        FaCard(modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) {
            Column(
                modifier = Modifier.padding(horizontal = 15.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(15.dp)
            ) {
                repeat(SKELETON_ROW_COUNT) { FaUnitLoadingSkeletonRow() }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 18.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            CircularProgressIndicator(
                color = faAccentText(), modifier = Modifier.size(19.dp), strokeWidth = 2.2.dp
            )
            Spacer(modifier = Modifier.width(9.dp))
            Text(tr("جارٍ تحميل الوحدة…"),
                fontFamily = NotoSansArabicFontFamily, fontSize = 12.5.sp, color = faMuted()
            )
        }
    }
}

@Composable
internal fun FaUnitLoadingSkeletonRow() {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(38.dp).clip(CircleShape).background(faTrack())
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier.fillMaxWidth(SKELETON_ROW_TITLE_FRACTION).height(13.dp)
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(6.dp))
                    .background(faTrack())
            )
            Box(
                modifier = Modifier.fillMaxWidth(SKELETON_ROW_SUBTITLE_FRACTION).height(10.dp)
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(5.dp))
                    .background(faTrack())
            )
        }
    }
}

/** Structural mirror of the step row built in FaUnitHome (kept as a
 * data class so the timeline helper stays decoupled). */
internal data class FaStepRowData(
    val stage: FaStage,
    val label: String,
    val desc: String,
    val state: FaStepState,
    val stateLabel: String,
    val barFraction: Float? = null
)
