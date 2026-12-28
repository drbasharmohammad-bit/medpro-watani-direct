package sy.medpro.watani.ui.firstaid

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.flow.debounce
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.FirstAidUnitPackageDto
import sy.medpro.watani.data.WataniRepository
import sy.medpro.watani.ui.theme.NotoKufiFontFamily
import sy.medpro.watani.ui.theme.NotoSansArabicFontFamily
import java.io.File

/**
 * Stage family of the FirstAid unit player (Wave 5 cluster 5
 * batch 5.3: extracted from FirstAidUnitPlayer.kt for its
 * Cyclomatic/LongMethod cures). The player keeps the stage
 * state; [FaStageContent] dispatches to the stage children
 * below, bodies verbatim.
 */

/** Stage inputs shared by the stage children. */
data class FaStageInput(
    val pack: FirstAidUnitPackageDto,
    val title: String,
    val isSession: Boolean,
    val unitId: String
)

/** Stage callbacks shared by the stage children. */
data class FaStageCallbacks(
    val onClose: () -> Unit,
    val onWrong: (FaQuizItem) -> Unit,
    val onPrecheckDone: () -> Unit,
    val onTrainingDone: () -> Unit,
    val onExitRecorded: (Int, Int) -> Unit
)

/** Step-1 figures download WITH the unit (plan §4.3): resolve
 * every pack media entry to a local file, downloading the
 * missing ones — verbatim from the player's load effect. */
internal suspend fun resolveUnitMedia(
    repo: WataniRepository,
    unitId: String,
    loaded: FirstAidUnitPackageDto?
): Map<String, File> {
    val media = loaded?.media.orEmpty().filter { !it.file.isNullOrBlank() && !it.id.isNullOrBlank() }
    if (media.isEmpty()) return emptyMap()
    val resolved = mutableMapOf<String, File>()
    for (m in media) {
        val local = repo.getFirstAidMediaFile(unitId, m.file!!)
        if (local.exists() && local.length() > 0) {
            resolved[m.id!!] = local
        } else {
            repo.downloadFirstAidMedia(unitId, m.file!!).getOrNull()?.let { resolved[m.id!!] = it }
        }
    }
    return resolved
}

/** The not-yet-loaded state of the unit player (loading skeleton
 * or the failure card with its retry), verbatim. */
@Composable
internal fun FaUnitLoadingState(
    title: String,
    loadFailed: Boolean,
    onBack: () -> Unit,
    onRetry: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize().background(faReadingBackground())
            .padding(horizontal = 16.dp)
    ) {
        FaScreenHeader(title = title, onBack = onBack)
        if (loadFailed) {
            FaCard(modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(sy.medpro.watani.data.tr("تعذّر تحميل الوحدة — تحقق من الاتصال وحاول مجددًا."),
                        fontFamily = NotoSansArabicFontFamily, fontSize = 13.5.sp, color = faMuted()
                    )
                    Spacer(modifier = Modifier.height(13.dp))
                    FaPrimaryButton(text = "إعادة المحاولة") { onRetry() }
                }
            }
        } else {
            FaUnitLoadingSkeleton()
        }
    }
}

/** The stage dispatch of the unit player (the HOME stage stays
 * with the player, which owns the home inputs). */
@Composable
internal fun FaStageContent(
    stage: FaStage,
    input: FaStageInput,
    mediaFiles: Map<String, File>,
    callbacks: FaStageCallbacks,
    onFlashcardsDone: () -> Unit
) {
    when (stage) {
        FaStage.HOME -> Unit
        FaStage.PRECHECK -> FaQuizStagePrecheck(input, callbacks)
        FaStage.REFERENCE -> FaReferenceStage(input, mediaFiles, callbacks)
        FaStage.TRAINING -> FaQuizStageTraining(input, callbacks)
        FaStage.EXIT -> FaQuizStageExit(input, callbacks)
        FaStage.INTERACTIVE -> FaInteractiveStage(input, callbacks)
        FaStage.FLASHCARDS -> FirstAidFlashcardsPlayer(
    title = sy.medpro.watani.data.tr("بطاقات الوحدة"),
    cards = input.pack.flashcards.orEmpty().mapIndexed { i, card ->
        FaDeckCard(input.unitId, i, card.front.orEmpty(), card.back.orEmpty())
    },
    // 1.2.75: the unit deck resumes at its card; the due review
    // (FirstAidSubScreens) passes no key — its list is rebuilt
    // from today's due set, so an index could point elsewhere.
    resumeKey = "unit:${input.unitId}",
    onClose = callbacks.onClose,
    onDeckFinished = onFlashcardsDone
)
        FaStage.GLOSSARY -> FirstAidGlossaryScreen(
    title = input.title,
    glossary = input.pack.glossary.orEmpty(),
    onClose = callbacks.onClose
)
    }
}

/** The precheck quiz stage, verbatim. */
@Composable
internal fun FaQuizStagePrecheck(input: FaStageInput, callbacks: FaStageCallbacks) {
    FirstAidQuizPlayer(
    title = sy.medpro.watani.data.tr("اختبار المدخل"),
    subtitle = input.title,
    items = input.pack.precheck.orEmpty().mapIndexed { i, q -> q.toFaQuizItem(i) },
    // 1.2.75: the precheck resumes at its question.
    resumeKey = "${input.unitId}:pre",
    onWrong = callbacks.onWrong,
    onFinish = { _, _ -> callbacks.onPrecheckDone() },
    onClose = callbacks.onClose
)
}

/** The reference stage: the unit's long reading text, with its
 * scroll position saved and restored (1.2.75) — the reference
 * is one long item, so the pixel offset IS the position. */
@Composable
internal fun FaReferenceStage(
    input: FaStageInput,
    mediaFiles: Map<String, File>,
    callbacks: FaStageCallbacks
) {
    val context = LocalContext.current
    val listState = rememberLazyListState()
    LaunchedEffect(input.unitId) {
        val saved = FirstAidUnitResume.referenceScroll(context, input.unitId)
        if (saved != null) listState.scrollToItem(saved.first, saved.second)
    }
    LaunchedEffect(listState, input.unitId) {
        snapshotFlow {
            listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
        }
            .debounce(FA_SCROLL_DEBOUNCE_MS)
            .collect { (index, offset) ->
                FirstAidUnitResume.recordReferenceScroll(
                    context, input.unitId, index, offset
                )
            }
    }
    Column(
    modifier = Modifier.fillMaxSize().background(faReadingBackground())
) {
    FaScreenHeader(title = sy.medpro.watani.data.tr("مرجع الوحدة"), subtitle = input.title, onBack = callbacks.onClose)
    LazyColumn(state = listState, modifier = Modifier.fillMaxWidth()) {
        item {
            FaCard(modifier = Modifier.fillMaxWidth()) {
                Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 15.dp)) {
                    FirstAidReferenceView(
                        markdown = input.pack.referenceMd.orEmpty(),
                        figureFile = { id -> mediaFiles[id] },
                        figureCaption = { id ->
                            input.pack.media.orEmpty().firstOrNull { it.id == id }?.captionAr
                        }
                    )
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}
}

/** The training quiz stage, verbatim. */
@Composable
internal fun FaQuizStageTraining(input: FaStageInput, callbacks: FaStageCallbacks) {
    FirstAidQuizPlayer(
    title = if (input.isSession) "جلسة التكامل" else "تدريب الوحدة",
    subtitle = input.title,
    items = input.pack.quiz.orEmpty().mapIndexed { i, q -> q.toFaQuizItem(i) },
    // 1.2.75: the training resumes at its question.
    resumeKey = "${input.unitId}:train",
    onWrong = callbacks.onWrong,
    onFinish = { _, _ -> callbacks.onTrainingDone() },
    onClose = callbacks.onClose
)
}

/** The exit quiz stage, verbatim. */
@Composable
internal fun FaQuizStageExit(input: FaStageInput, callbacks: FaStageCallbacks) {
    FirstAidQuizPlayer(
    title = sy.medpro.watani.data.tr("اختبار الخروج"),
    subtitle = sy.medpro.watani.data.tr("${input.title} • ${FA_EXIT_TIME_SECONDS / SECONDS_PER_MINUTE} دقائق • النجاح من 60%"),
    items = input.pack.exitcheck.orEmpty().mapIndexed { i, q -> q.toFaQuizItem(i) },
    timedSeconds = FA_EXIT_TIME_SECONDS,
    // 1.2.75: deliberately NO resumeKey — a timed check
    // restarts from its first question with a fresh timer.
    onWrong = callbacks.onWrong,
    onFinish = { correct, total -> callbacks.onExitRecorded(correct, total) },
    onClose = callbacks.onClose
)
}

/** The interactive stage, verbatim. */
@Composable
internal fun FaInteractiveStage(input: FaStageInput, callbacks: FaStageCallbacks) {
    val interactive = input.pack.interactive
    if (interactive != null) {
        FirstAidInteractivePlayer(
            interactive = interactive,
            // 1.2.75: branching cases resume at their step,
            // keyed by this unit.
            unitId = input.unitId,
            onClose = callbacks.onClose
        )
    } else {
        Column(modifier = Modifier.fillMaxSize().background(faReadingBackground())) {
            FaScreenHeader(title = sy.medpro.watani.data.tr("التفاعليات"), subtitle = input.title, onBack = callbacks.onClose)
            Text(sy.medpro.watani.data.tr("لا تفاعليات في هذه الوحدة."),
                fontFamily = NotoSansArabicFontFamily, fontSize = 13.sp, color = faMuted()
            )
        }
    }
}

/** The state disc of a flow step (03-unit .step .n), verbatim
 * from FaFlowStep. */
@Composable
internal fun FaFlowStepDisc(number: Int, r: FaStepRowData) {
Box(
    modifier = Modifier
        .size(38.dp)
        .then(
            // .step.now .n in the design: maroon disc with
            // a soft maroon ring shadow.
            if (r.state == FaStepState.NOW) {
                Modifier.shadow(6.dp, CircleShape, clip = false)
            } else Modifier
        )
        .clip(CircleShape)
        .background(
            when (r.state) {
                FaStepState.DONE -> FaColors.Green
                FaStepState.NOW -> FaColors.Maroon
                FaStepState.NEXT -> if (sy.medpro.watani.ui.theme.wataniDarkTheme()) {
                    sy.medpro.watani.ui.theme.DarkMaroonSurfaceVariant
                } else {
                    sy.medpro.watani.ui.theme.RoseSurfaceVariant
                }
            }
        ),
    contentAlignment = Alignment.Center
) {
    when (r.state) {
        FaStepState.DONE -> Icon(
            Icons.Filled.Check, contentDescription = null,
            tint = Color.White, modifier = Modifier.size(18.dp)
        )
        else -> Text(sy.medpro.watani.data.tr("$number"),
            fontFamily = NotoKufiFontFamily, fontWeight = FontWeight.ExtraBold,
            fontSize = 13.5.sp,
            color = if (r.state == FaStepState.NOW) Color.White
                else if (r.state == FaStepState.NEXT && sy.medpro.watani.ui.theme.wataniDarkTheme()) faAccentText()
                else FaColors.Maroon
        )
    }
}
}

/** The state chip of a flow step, verbatim from FaFlowStep. */
@Composable
internal fun FaFlowStepStateChip(r: FaStepRowData) {
FaChip(
    r.stateLabel,
    bg = when (r.state) {
        FaStepState.DONE -> faGreenTint()
        FaStepState.NOW -> faChipCodeBg()
        FaStepState.NEXT -> faChipCodeBg()
    },
    fg = when (r.state) {
        FaStepState.DONE -> faGreenText()
        FaStepState.NOW -> faCodeText()
        FaStepState.NEXT -> faCodeText()
    },
    modifier = Modifier.padding(top = 4.dp)
)
}
