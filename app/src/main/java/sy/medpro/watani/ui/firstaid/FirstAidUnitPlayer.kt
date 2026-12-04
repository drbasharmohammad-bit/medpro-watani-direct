package sy.medpro.watani.ui.firstaid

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.FirstAidIndexDto
import sy.medpro.watani.data.FirstAidIntegrationDto
import sy.medpro.watani.data.FirstAidUnitPackageDto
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
    val step = state.step
    val unitId = state.unitId
    val isSession = state.isSession
    val index = state.index
    val integration = state.integration
    val context = LocalContext.current
    val repo = remember { WataniRepository(context) }
    val scope = rememberCoroutineScope()
    val bookletOpener = rememberBookletOpener(repo, callbacks.onOpenBookletPdf)
    // 1.2.47: booklet titles derive from this step's systems.
    bookletOpener.systems = index.systems.orEmpty()

    var pkg by remember(unitId) { mutableStateOf<FirstAidUnitPackageDto?>(null) }
    var loadFailed by remember(unitId) { mutableStateOf(false) }
    // 1.2.45: the failure state carries a real retry — bumping the
    // attempt re-runs the load effect below (the doctor's rule: no
    // loading state without a resolution — content, or an error the
    // student can act on).
    var loadAttempt by remember(unitId) { mutableIntStateOf(0) }
    var stage by remember(unitId) { mutableStateOf(FaStage.HOME) }
    var progressTick by remember(unitId) { mutableIntStateOf(0) }
    var mediaFiles by remember(unitId) { mutableStateOf<Map<String, File>>(emptyMap()) }

    LaunchedEffect(unitId, loadAttempt) {
        loadFailed = false
        val loaded = repo.getFirstAidUnit(step, unitId)
        pkg = loaded
        loadFailed = loaded == null
        // Step-1 figures download WITH the unit (plan §4.3).
        mediaFiles = resolveUnitMedia(repo, unitId, loaded)
    }

    BackHandler(enabled = stage != FaStage.HOME) { stage = FaStage.HOME }

    val pack = pkg
    if (pack == null) {
        FaUnitLoadingState(
            title = callbacks.unitTitleOf(step, unitId) ?: unitId,
            loadFailed = loadFailed,
            onBack = callbacks.onBack,
            onRetry = { loadAttempt++ }
        )
        return
    }

    val meta = pack.unit
    val title = meta?.titleAr ?: callbacks.unitTitleOf(step, unitId) ?: unitId
    val flashcardCount = pack.flashcards.orEmpty().size

    fun wireWrong(item: FaQuizItem) {
        FirstAidMistakeWiring.recordWrong(
            context = context,
            file = unitId,
            subject = title,
            item = item,
            flashcardCount = flashcardCount
        )
    }

    if (stage == FaStage.HOME) {
        FaUnitHome(
            state = FaUnitHomeState(
                step = step,
                isSession = isSession,
                pack = pack,
                title = title,
                progressTick = progressTick
            ),
            links = FaUnitHomeLinks(index = index, integration = integration),
            bankActionLabel = bankActionLabel,
            nav = FaUnitHomeNav(
                unitTitleOf = callbacks.unitTitleOf,
                onBack = callbacks.onBack,
                onOpenUnit = callbacks.onOpenUnit
            ),
            actions = FaUnitHomeActions(
                onStage = { stage = it },
                onOpenBooklet = { booklet -> bookletOpener.openIn(scope, booklet) },
                onBankAction = callbacks.onBankAction
            )
        )
    } else {
        FaStageContent(
            stage = stage,
            input = FaStageInput(pack = pack, title = title, isSession = isSession, unitId = unitId),
            mediaFiles = mediaFiles,
            callbacks = FaStageCallbacks(
                onClose = { stage = FaStage.HOME },
                onWrong = { wireWrong(it) },
                onPrecheckDone = {
                    FirstAidProgress.markPrecheckDone(context, unitId)
                    progressTick++
                },
                onTrainingDone = {
                    FirstAidProgress.markTrainingDone(context, unitId)
                    progressTick++
                },
                onExitRecorded = { correct, total ->
                    FirstAidProgress.recordExit(context, unitId, correct, total)
                    progressTick++
                }
            ),
            onFlashcardsDone = {
                FirstAidProgress.markFlashcardsDone(context, unitId)
                progressTick++
            }
        )
    }
}
) {
    val context = LocalContext.current
    val repo = remember { WataniRepository(context) }
    val scope = rememberCoroutineScope()
    val bookletOpener = rememberBookletOpener(repo, onOpenBookletPdf)
    // 1.2.47: booklet titles derive from this step's systems.
    bookletOpener.systems = index.systems.orEmpty()

    var pkg by remember(unitId) { mutableStateOf<FirstAidUnitPackageDto?>(null) }
    var loadFailed by remember(unitId) { mutableStateOf(false) }
    // 1.2.45: the failure state carries a real retry — bumping the
    // attempt re-runs the load effect below (the doctor's rule: no
    // loading state without a resolution — content, or an error the
    // student can act on).
    var loadAttempt by remember(unitId) { mutableIntStateOf(0) }
    var stage by remember(unitId) { mutableStateOf(FaStage.HOME) }
    var progressTick by remember(unitId) { mutableIntStateOf(0) }
    var mediaFiles by remember(unitId) { mutableStateOf<Map<String, File>>(emptyMap()) }

    LaunchedEffect(unitId, loadAttempt) {
        loadFailed = false
        val loaded = repo.getFirstAidUnit(step, unitId)
        pkg = loaded
        loadFailed = loaded == null
        // Step-1 figures download WITH the unit (plan §4.3).
        val media = loaded?.media.orEmpty().filter { !it.file.isNullOrBlank() && !it.id.isNullOrBlank() }
        if (media.isNotEmpty()) {
            val resolved = mutableMapOf<String, File>()
            for (m in media) {
                val local = repo.getFirstAidMediaFile(unitId, m.file!!)
                if (local.exists() && local.length() > 0) {
                    resolved[m.id!!] = local
                } else {
                    repo.downloadFirstAidMedia(unitId, m.file!!).getOrNull()?.let { resolved[m.id!!] = it }
                }
            }
            mediaFiles = resolved
        }
    }

    BackHandler(enabled = stage != FaStage.HOME) { stage = FaStage.HOME }

    val pack = pkg
    if (pack == null) {
        Column(
            modifier = Modifier.fillMaxSize().background(faReadingBackground())
                .padding(horizontal = 16.dp)
        ) {
            FaScreenHeader(title = unitTitleOf(step, unitId) ?: unitId, onBack = onBack)
            if (loadFailed) {
                FaCard(modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            "تعذّر تحميل الوحدة — تحقق من الاتصال وحاول مجددًا.",
                            fontFamily = NotoSansArabicFontFamily, fontSize = 13.5.sp, color = faMuted()
                        )
                        Spacer(modifier = Modifier.height(13.dp))
                        FaPrimaryButton(text = "إعادة المحاولة") { loadAttempt++ }
                    }
                }
            } else {
                FaUnitLoadingSkeleton()
            }
        }
        return
    }

    val meta = pack.unit
    val title = meta?.titleAr ?: unitTitleOf(step, unitId) ?: unitId
    val flashcardCount = pack.flashcards.orEmpty().size

    fun wireWrong(item: FaQuizItem) {
        FirstAidMistakeWiring.recordWrong(
            context = context,
            file = unitId,
            subject = title,
            item = item,
            flashcardCount = flashcardCount
        )
    }

    when (stage) {
        FaStage.HOME -> FaUnitHome(
            step = step,
            isSession = isSession,
            pack = pack,
            title = title,
            index = index,
            integration = integration,
            progressTick = progressTick,
            unitTitleOf = unitTitleOf,
            onBack = onBack,
            onStage = { stage = it },
            onOpenUnit = onOpenUnit,
            onOpenBooklet = { booklet -> bookletOpener.openIn(scope, booklet) },
            bankActionLabel = bankActionLabel,
            onBankAction = onBankAction
        )

        FaStage.PRECHECK -> FirstAidQuizPlayer(
            title = "اختبار المدخل",
            subtitle = title,
            items = pack.precheck.orEmpty().mapIndexed { i, q -> q.toFaQuizItem(i) },
            onWrong = { wireWrong(it) },
            onFinish = { _, _ ->
                FirstAidProgress.markPrecheckDone(context, unitId)
                progressTick++
            },
            onClose = { stage = FaStage.HOME }
        )

        FaStage.REFERENCE -> Column(
            modifier = Modifier.fillMaxSize().background(faReadingBackground())
        ) {
            FaScreenHeader(title = "مرجع الوحدة", subtitle = title, onBack = { stage = FaStage.HOME })
            LazyColumn(modifier = Modifier.fillMaxWidth()) {
                item {
                    FaCard(modifier = Modifier.fillMaxWidth()) {
                        Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 15.dp)) {
                            FirstAidReferenceView(
                                markdown = pack.referenceMd.orEmpty(),
                                figureFile = { id -> mediaFiles[id] },
                                figureCaption = { id ->
                                    pack.media.orEmpty().firstOrNull { it.id == id }?.captionAr
                                }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                }
            }
        }

        FaStage.TRAINING -> FirstAidQuizPlayer(
            title = if (isSession) "جلسة التكامل" else "تدريب الوحدة",
            subtitle = title,
            items = pack.quiz.orEmpty().mapIndexed { i, q -> q.toFaQuizItem(i) },
            onWrong = { wireWrong(it) },
            onFinish = { _, _ ->
                FirstAidProgress.markTrainingDone(context, unitId)
                progressTick++
            },
            onClose = { stage = FaStage.HOME }
        )

        FaStage.EXIT -> FirstAidQuizPlayer(
            title = "اختبار الخروج",
            subtitle = "$title • ${FA_EXIT_TIME_SECONDS / SECONDS_PER_MINUTE} دقائق • النجاح من 60%",
            items = pack.exitcheck.orEmpty().mapIndexed { i, q -> q.toFaQuizItem(i) },
            timedSeconds = FA_EXIT_TIME_SECONDS,
            onWrong = { wireWrong(it) },
            onFinish = { correct, total ->
                FirstAidProgress.recordExit(context, unitId, correct, total)
                progressTick++
            },
            onClose = { stage = FaStage.HOME }
        )

        FaStage.INTERACTIVE -> {
            val interactive = pack.interactive
            if (interactive != null) {
                FirstAidInteractivePlayer(interactive = interactive, onClose = { stage = FaStage.HOME })
            } else {
                Column(modifier = Modifier.fillMaxSize().background(faReadingBackground())) {
                    FaScreenHeader(title = "التفاعليات", subtitle = title, onBack = { stage = FaStage.HOME })
                    Text(
                        "لا تفاعليات في هذه الوحدة.",
                        fontFamily = NotoSansArabicFontFamily, fontSize = 13.sp, color = faMuted()
                    )
                }
            }
        }

        FaStage.FLASHCARDS -> FirstAidFlashcardsPlayer(
            title = "بطاقات الوحدة",
            cards = pack.flashcards.orEmpty().mapIndexed { i, card ->
                FaDeckCard(unitId, i, card.front.orEmpty(), card.back.orEmpty())
            },
            onClose = { stage = FaStage.HOME },
            onDeckFinished = {
                FirstAidProgress.markFlashcardsDone(context, unitId)
                progressTick++
            }
        )

        FaStage.GLOSSARY -> FirstAidGlossaryScreen(
            title = title,
            glossary = pack.glossary.orEmpty(),
            onClose = { stage = FaStage.HOME }
        )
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
            Text(
                "جارٍ تحميل الوحدة…",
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
