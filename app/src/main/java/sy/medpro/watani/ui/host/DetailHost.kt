package sy.medpro.watani.ui.host

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.launch
import sy.medpro.watani.ui.cases.CasePlayerScreen
import sy.medpro.watani.ui.quiz.QuizScreen
import sy.medpro.watani.ui.viewmodel.MainViewModel
import sy.medpro.watani.ui.viewmodel.ScreenState
import sy.medpro.watani.ui.viewmodel.openDamascusQuiz
import sy.medpro.watani.ui.home.UniversitySubjectsScreen

/** Detail-screen dispatch host (the non-Home ScreenState
 * branches of the MainActivity screen transition). */
@Composable
internal fun DetailScreensHost(
    screen: ScreenState,
    viewModel: MainViewModel,
    state: DetailHostState,
    actions: DetailHostActions
) {
    when (screen) {
        is ScreenState.Home -> Unit
        is ScreenState.TopicSelection -> {
            TopicSelectionEffects(screen, viewModel, state, actions)
            TopicSelectionContent(screen, viewModel, state, actions)
        }
        is ScreenState.UniversitySubjects -> UniSubjectsHost(screen, viewModel, state, actions)
        is ScreenState.FullDawraList -> FullDawraListHost(viewModel, state)
        is ScreenState.DamascusImportant -> sy.medpro.watani.ui.home.DamascusImportantScreen(
            onSubjectTopicClick = { subject, topic ->
                viewModel.openDamascusQuiz(subject, topic)
            },
            onBack = { viewModel.goBack() }
        )
        is ScreenState.MedBoss -> sy.medpro.watani.ui.medboss.MedBossScreen(
            viewModel = viewModel,
            onBack = { viewModel.goBack() }
        )
        is ScreenState.FullDawraDetail -> FullDawraDetailHost(screen, viewModel, state)
        is ScreenState.Quiz -> QuizHost(screen, viewModel)
        is ScreenState.ConceptUnit -> {
        sy.medpro.watani.ui.concepts.ConceptUnitScreen(
            unitId = screen.unitId,
            onBack = { viewModel.goBack() },
            onOpenQuestionById = { qid ->
                viewModel.openQuestionById(qid)
            }
        )
        }
        is ScreenState.CasePlayer -> {
        CasePlayerScreen(
            caseItem = screen.caseItem,
            onBack = { viewModel.goBack() }
        )
        }
    }
}

@Composable
private fun UniSubjectsHost(
    screen: ScreenState.UniversitySubjects,
    viewModel: MainViewModel,
    state: DetailHostState,
    actions: DetailHostActions
) {
UniversitySubjectsScreen(
    state = sy.medpro.watani.ui.home.UniversitySubjectsState(
        universityName = screen.universityName,
        universityKey = screen.universityKey,
        files = state.uiState.files,
        downloads = sy.medpro.watani.ui.home.HomeDownloadState(
            downloadedSections = state.downloadedSections,
            downloadingPaths = state.uiState.downloadingPaths,
            downloadingProgress = state.uiState.downloadingProgress,
            bundleProgressByPath = state.uiState.bundleProgressByPath,
            pausedPaths = state.uiState.pausedPaths,
            groupDownloads = state.uiState.groupDownloads
        )
    ),
    onDownloadSection = { path, entry -> viewModel.downloadSection(path, entry) },
    onOpenSubject = { path, name ->
        actions.onSubjectEnvelope(path, null)
        // 1.2.109 fix: do NOT pre-set the years path here —
        // TopicHost loads the years envelope only when the
        // active path differs (or the envelope is missing);
        // pre-setting it in 1.2.106 hid «حسب السنوات».
        actions.onYearsEnvelope(null)
        actions.onYearsPath(null)
        viewModel.openSubject(path, name)
    },
    // 1.2.78: years-only subject — no subject shard exists, so the
    // subject envelope is cleared (never warmed from the years
    // file) and the years envelope IS the content; the screen
    // opens straight into the years view.
    onOpenYearsSubject = { path, name ->
        actions.onSubjectEnvelope(path, null)
        actions.onYearsEnvelope(null)
        actions.onYearsPath(path)
        viewModel.openSubject(path, name, startInYears = true)
    },
    onBack = { viewModel.goBack() },
    onBankSectionsShown = { viewModel.refreshInstalledBanksInBackground() },
    onDownloadGroup = { key, label -> viewModel.downloadGroup(key, label) },
    onPauseGroup = { viewModel.pauseGroup(it) },
    onCancelGroup = { viewModel.cancelGroup(it) },
    onPauseSection = { viewModel.pauseSectionDownload(it) },
    onCancelSection = { viewModel.cancelSectionDownload(it) }
)
}

@Composable
private fun FullDawraListHost(
    viewModel: MainViewModel,
    state: DetailHostState
) {
// «دورة كاملة» (1.2.26): keep the
// light session tables in step
// with the downloaded set while
// the screen is shown.
LaunchedEffect(state.downloadedSections) {
    viewModel.loadFullDawraData()
}
sy.medpro.watani.ui.home.FullDawraListScreen(
    state = sy.medpro.watani.ui.home.FullDawraListState(
        inputs = state.uiState.fullDawraInputs,
        loading = state.uiState.fullDawraLoading,
        fileInputs = state.uiState.fullDawraFileInputs,
        files = state.uiState.files,
        refreshing = state.uiState.isLoadingManifest
    ),
    onDawraClick = { name -> viewModel.openFullDawraDetail(name) },
    onBack = { viewModel.goBack() },
    // 1.2.93 pull-to-refresh: refetch the manifest + dawra tables.
    onRefresh = {
        viewModel.fetchManifest()
        viewModel.loadFullDawraData()
    }
)
}

@Composable
private fun FullDawraDetailHost(
    screen: ScreenState.FullDawraDetail,
    viewModel: MainViewModel,
    state: DetailHostState
) {
LaunchedEffect(state.downloadedSections) {
    viewModel.loadFullDawraData()
}
sy.medpro.watani.ui.home.FullDawraDetailScreen(
    state = sy.medpro.watani.ui.home.FullDawraDetailState(
        dawraName = screen.dawraName,
        inputs = state.uiState.fullDawraInputs,
        files = state.uiState.files,
        downloadedSections = state.downloadedSections,
        downloadingPaths = state.uiState.downloadingPaths,
        downloadingProgress = state.uiState.downloadingProgress,
        bundleProgressByPath = state.uiState.bundleProgressByPath,
        fileInputs = state.uiState.fullDawraFileInputs,
        downloadError = state.uiState.downloadError,
        refreshing = state.uiState.isLoadingManifest
    ),
    onDownloadSection = { path, entry -> viewModel.downloadSection(path, entry) },
    onStart = { viewModel.openFullDawra(screen.dawraName) },
    onBack = { viewModel.goBack() },
    onRefresh = {
        viewModel.fetchManifest()
        viewModel.loadFullDawraData()
    }
)
}

@Composable
private fun QuizHost(screen: ScreenState.Quiz, viewModel: MainViewModel) {
    // UWorld bilingual: the language choice is fixed chrome inside
    // QuizScreen (labelled bar under the stats strip), shown only
    // when the English sidecar loaded — never a floating overlay.
    QuizScreen(
        title = screen.title,
        questions = screen.questions,
        onBack = { viewModel.goBack() },
        sourcePath = screen.sourcePath,
        subjectName = screen.subjectName,
        ltr = screen.ltr ||
            (screen.english.isNotEmpty() && !screen.uwLangAr),
        sections = screen.sections,
        enrichment = screen.enrichment,
        // Solve-rate stats: live gateway aggregates per question id.
        questionStats = screen.questionStats,
        // Empty bank quiz can re-download its own section.
        onRetrySection = screen.sourcePath?.let { p ->
            {
                viewModel.redownloadSection(p)
                viewModel.goBack()
            }
        },
        onOpenConceptUnit = { unitId ->
            viewModel.openConceptUnit(unitId)
        },
        uworldLangAr = if (screen.english.isNotEmpty()) screen.uwLangAr else null,
        onUworldLangChange = { ar -> viewModel.setUworldQuizLanguage(ar) }
    )
}
