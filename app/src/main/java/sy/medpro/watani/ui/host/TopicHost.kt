@file:Suppress("ComplexCondition") // 1.2.109 years restore
@file:Suppress("UnusedParameter") // 1.2.106 download system
package sy.medpro.watani.ui.host

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import sy.medpro.watani.ui.home.TopicSelectionScreen
import sy.medpro.watani.ui.viewmodel.MainViewModel
import kotlinx.coroutines.launch
import sy.medpro.watani.ui.viewmodel.ScreenState
import sy.medpro.watani.ui.viewmodel.openDamascusQuiz
import sy.medpro.watani.ui.viewmodel.openDoctorQuiz

/** The topic-selection host family: derived flags, envelope
 * warming effects, callbacks and the screen call itself. */
internal fun topicSelectionFlags(
    screen: ScreenState.TopicSelection,
    state: DetailHostState
): TopicFlags {
// Hash-aware verdict when a manifest entry is
// available (see isSectionUpToDate in
// WataniContentModels.kt): a stale-hash section
// falls back to the download prompt below instead
// of opening outdated content. Without an entry,
// keep the previous presence-only verdict.
// Unified pair verdict (doctor's spec
// 23 Nov 2026, all-or-nothing): a
// university subject with a years twin
// in the manifest is "downloaded" only
// when BOTH files are present and
// current (isSectionPairUpToDate
// mirrors the old single-file verdict
// exactly for twin-less paths).
val isDownloaded = sy.medpro.watani.data.isSectionPairUpToDate(
    screen.path, state.uiState.files, state.downloadedSections
)
// «حسب السنوات»: the years twin the
// ViewModel resolved for this subject
// (null for every other family and
// for subjects without a years file).
// 1.2.78: a years-only subject's path
// IS its years file — the twin lookup
// (yearsPathFor) returns null for it,
// so the years path is the subject
// path itself.
val yearsPath = if (screen.startInYears) {
    screen.path
} else {
    state.uiState.subjectYearsPath
        ?.takeIf { it == sy.medpro.watani.data.yearsPathFor(screen.path) }
}
    return TopicFlags(isDownloaded, yearsPath)
}

@Composable
internal fun TopicSelectionEffects(
    screen: ScreenState.TopicSelection,
    viewModel: MainViewModel,
    state: DetailHostState,
    actions: DetailHostActions
) {
    val flags = topicSelectionFlags(screen, state)
    val isDownloaded = flags.isDownloaded
    val yearsPath = flags.yearsPath
LaunchedEffect(yearsPath, isDownloaded) {
    // 1.2.109 fix: «حسب السنوات» vanished from university
    // subjects in 1.2.106 — DetailHost pre-set activeYearsPath
    // to the twin before its envelope was loaded, so this
    // guard read "already loaded" and never fetched it. Load
    // whenever the envelope itself is missing, not only when
    // the path differs.
    if (isDownloaded && yearsPath != null &&
        (state.activeYearsPath != yearsPath || state.activeYearsEnvelope == null)
    ) {
        actions.onYearsEnvelope(viewModel.getYearsEnvelope(yearsPath))
        actions.onYearsPath(yearsPath)
    }
}
// Fix 1.2.1: a section downloaded from INSIDE
// this screen (the English twin is the main
// case) left activeSubjectEnvelope null, so
// the screen kept showing the download prompt
// forever and the download looked broken.
LaunchedEffect(screen.path, isDownloaded) {
    if (!isDownloaded) {
        val entry = state.uiState.files[screen.path]
        if (entry != null && screen.path !in state.uiState.downloadingPaths &&
            screen.path !in state.uiState.pausedPaths
        ) {
            viewModel.downloadSection(screen.path, entry)
        }
    }
    // 1.2.78: a years-only subject has no subject shard — no index
    // and no subject envelope exist for its path, so neither is
    // loaded (the years envelope above is its only content).
    if (!screen.startInYears && isDownloaded) {
        // 1.2.77 (lag fix 1): the lightweight index renders the
        // topic list instantly with no full parse — the envelope
        // is fetched only when no index exists for these bytes
        // (first entry after a fresh download; that parse builds
        // the index for the next entry, and the explanation
        // prefetch warms the envelope in the background anyway).
        val index = viewModel.loadSubjectIndex(screen.path)
        if (index == null &&
            (state.activeSubjectEnvelope == null || state.activeSubjectPath != screen.path)
        ) {
            actions.onSubjectEnvelope(screen.path, viewModel.getSubjectEnvelope(screen.path))
        }
    }
}
}

private fun topicTipsCallback(
    screen: ScreenState.TopicSelection,
    actions: DetailHostActions
): ((String) -> Unit)? {
    return if (
        screen.path.startsWith("questions/") &&
        sy.medpro.watani.data.TipsContract.isTipsSubject(screen.subjectName)
    ) {
        { subjectName: String ->
            actions.onOpenTips(subjectName)
        }
    } else {
        null
    }
}

private fun topicCallbacks(
    screen: ScreenState.TopicSelection,
    viewModel: MainViewModel,
    state: DetailHostState,
    actions: DetailHostActions,
    yearsPath: String?
): TopicCallbacks {
    return TopicCallbacks(
        onYearClick = { year, yearName ->
            if (yearsPath != null) {
                viewModel.openYearQuiz(
                    yearsPath, year, yearName
                )
            }
        },
        onOpenEnglish = { enPath ->
            actions.onSubjectEnvelope(enPath, null)
            viewModel.openSubject(enPath, screen.subjectName)
        },
        onOpenTips = topicTipsCallback(screen, actions)
    )
}

/** The English twin shard of a national subject, when the
 * manifest carries it; null for every other family. */
private fun englishTwinPath(
    screen: ScreenState.TopicSelection,
    state: DetailHostState
): String? {
    return if (screen.path.startsWith("questions/")) {
        val twin = "questions_en/" + screen.path.removePrefix("questions/")
        twin.takeIf { state.uiState.files.containsKey(it) }
    } else null
}

/** «حسب الدكاترة» (1.2.108): Damascus subjects only, decided
 * by the subject path — dawrat_jami3at/damascus/<subject>.json
 * and its years twin dawrat_jami3at/damascus_years/<subject>.json.
 * Every other bank never sees the chip. */
private fun showDoctorsClassification(screen: ScreenState.TopicSelection): Boolean {
    return screen.path.startsWith("dawrat_jami3at/damascus/") ||
        screen.path.startsWith("dawrat_jami3at/damascus_years/")
}

/** Re-open after a download error: warm the index/envelope
 * (and the years envelope) exactly as first entry does. */
private fun topicRetryOpen(
    screen: ScreenState.TopicSelection,
    viewModel: MainViewModel,
    state: DetailHostState,
    actions: DetailHostActions,
    yearsPath: String?
): () -> Unit {
    return {
        state.coroutineScope.launch {
            val index = viewModel.loadSubjectIndex(screen.path)
            if (index == null) {
                actions.onSubjectEnvelope(screen.path, viewModel.getSubjectEnvelope(screen.path))
            }
            if (yearsPath != null) {
                actions.onYearsEnvelope(viewModel.getYearsEnvelope(yearsPath))
                actions.onYearsPath(yearsPath)
            }
        }
    }
}

@Composable
internal fun TopicSelectionContent(
    screen: ScreenState.TopicSelection,
    viewModel: MainViewModel,
    state: DetailHostState,
    actions: DetailHostActions
) {
    val flags = topicSelectionFlags(screen, state)
    val isDownloaded = flags.isDownloaded
    val yearsPath = flags.yearsPath
    val callbacks = topicCallbacks(screen, viewModel, state, actions, yearsPath)
    val englishPath = englishTwinPath(screen, state)
TopicSelectionScreen(
    subjectName = screen.subjectName,
    subjectEnvelope = state.activeSubjectEnvelope.takeIf { state.activeSubjectPath == screen.path },
    // 1.2.77 (lag fix 1): the lightweight topic index renders the
    // list instantly when the full envelope has not been parsed.
    subjectIndex = state.uiState.subjectIndex.takeIf { state.uiState.subjectIndexPath == screen.path },
    downloaded = isDownloaded,
    isDownloading = state.uiState.downloadingPaths.contains(screen.path),
    downloadProgress = state.uiState.downloadingProgress[screen.path] ?: 0f,
    onDownloadClick = {
        state.uiState.files[screen.path]?.let { entry ->
            viewModel.downloadSection(screen.path, entry)
        }
    },
    downloadError = state.uiState.downloadError,
    isPaused = screen.path in state.uiState.pausedPaths,
    onPauseClick = { viewModel.pauseSectionDownload(screen.path) },
    onCancelClick = { viewModel.cancelSectionDownload(screen.path) },
    onRetryOpen = topicRetryOpen(screen, viewModel, state, actions, yearsPath),
    onRedownloadClick = {
        actions.onSubjectEnvelope(screen.path, null)
        viewModel.redownloadSubjectFromScratch(screen.path)
    },
    onTopicClick = { topicName ->
        viewModel.openTopicQuiz(screen.path, topicName)
    },
    onSessionClick = { sessionKey, sessionName ->
        viewModel.openSessionQuiz(screen.path, sessionKey, sessionName, screen.subjectName)
    },
    // وضع «حسب السنوات» من ملف السنوات
    // المستقل: صفّ السنة يفتح كويز
    // أسئلة السنة المسطّح مباشرة
    // (بلا مواضيع — تصحيح الدكتور
    // 23 Nov 2026).
    yearsEnvelope = state.activeYearsEnvelope.takeIf { yearsPath != null && state.activeYearsPath == yearsPath },
    // 1.2.78: a years-only subject opens straight into the years
    // view (its path IS the years file; no subject envelope).
    startInYears = screen.startInYears,
    onYearClick = callbacks.onYearClick,
    onBack = { viewModel.goBack() },
    // المدخل الثالث «باللغة الإنجليزية»: توأم
    // الشاردة الإنجليزي إن وُجد بالفهرس فقط —
    // يفتح بنفس شاشة المواضيع (ومسار الأسئلة
    // نفسه يضبط اتجاه LTR من البادئة).
    englishPath = englishPath,
    onOpenEnglish = callbacks.onOpenEnglish,
    // «زوادة الطالب» (1.2.51): the strip
    // shows on national-bank subjects
    // only (the tips contract's 27).
    onOpenTips = callbacks.onOpenTips,
    // «دمشق هامة» (1.2.104): the subject's own gate applies,
    // exactly like opening one of its topics.
    onDamascusTopicClick = { topic ->
viewModel.openDamascusQuiz(screen.subjectName, topic, gatePath = screen.path)
    },
    // «حسب الدكاترة» (1.2.108): see showDoctorsClassification;
    // the opening gate is the subject's own path, exactly like
    // «دمشق هامة» above.
    showDoctorsClassification = showDoctorsClassification(screen),
    onDoctorClick = { doctor ->
        viewModel.openDoctorQuiz(screen.subjectName, doctor, gatePath = screen.path)
    }
)
}
