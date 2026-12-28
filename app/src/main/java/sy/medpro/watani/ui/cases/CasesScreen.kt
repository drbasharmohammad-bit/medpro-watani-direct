package sy.medpro.watani.ui.cases

import sy.medpro.watani.data.OfflineStudyVault

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.foundation.clickable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import kotlinx.coroutines.flow.debounce
import sy.medpro.watani.data.ClinicalCaseDto
import sy.medpro.watani.data.ToolsContentRepository
import sy.medpro.watani.ui.newtools.AudioPlayerController
import sy.medpro.watani.ui.newtools.AudioPositionPoller
import sy.medpro.watani.ui.newtools.CaseNarrationPlayer
import sy.medpro.watani.ui.newtools.NarrationPlayerPlaceholder
import sy.medpro.watani.ui.newtools.appToolTheme
import sy.medpro.watani.data.WorkerActivationApi
import sy.medpro.watani.ui.drawer.DrawerScreenScaffold
import sy.medpro.watani.ui.theme.studySurface

// A case plays the upgraded (v2) flow only when it carries the full
// v2 payload: the schema flag, a non-empty history bank, AND an
// opening vignette. Requiring the vignette keeps a malformed future
// record from silently opening with the full presentation text; such
// a record degrades to the legacy player instead.
internal fun ClinicalCaseDto.isUpgradedCase(): Boolean =
    schemaV2 == true && !historyBank.isNullOrEmpty() && !openingVignette.isNullOrBlank()

/**
 * Pure access rules for the case lists — kept free of Android so the
 * JVM tests pin them exactly.
 *
 * Activation gate (doctor's order): the first [FREE_CASES_PER_FAMILY]
 * cases of EACH family, in display order, are free for any signed-in
 * student; from the 11th case on, a case opens only for an activated
 * account (checked by the screens through the app's ONE unified
 * entitlement, WorkerActivationApi.isActivated — the same state First
 * Aid and every other paid surface read, stored token + expiry, so an
 * activated account stays activated offline). There is NO sequential
 * lock: any of the free ten opens in any order.
 *
 * Families in CasesScreen: the list mixes both kinds in ONE list, so
 * each case is ranked WITHIN ITS OWN FAMILY in display order — the
 * upgraded virtual-patient cases (schema v2, [isUpgradedCase]) form
 * one family and the legacy clinical cases the other. The German list
 * is a single family, so its ranks are simply its display indices
 * (all flags false here). Ranks are computed from the FULL unfiltered
 * list, never from a search-filtered subset, so searching can never
 * promote a locked case into the free ten.
 */
object CaseAccessRules {

    const val FREE_CASES_PER_FAMILY = 10

    /** True when a case at 0-based [rankInFamily] may open. */
    fun isFreeRank(rankInFamily: Int, activated: Boolean): Boolean =
        activated || rankInFamily in 0 until FREE_CASES_PER_FAMILY

    /** True when the case stays visible but locked (gold lock icon). */
    fun isLockedRank(rankInFamily: Int, activated: Boolean): Boolean =
        !isFreeRank(rankInFamily, activated)

    /**
     * The 0-based rank of every item WITHIN ITS OWN FAMILY, in
     * display order: [isUpgradedFlags] marks the family of each item
     * (true = upgraded virtual patient, false = legacy/German), and
     * the returned list is parallel to it.
     */
    fun familyRanks(isUpgradedFlags: List<Boolean>): List<Int> {
        var upgradedNext = 0
        var legacyNext = 0
        return isUpgradedFlags.map { upgraded ->
            if (upgraded) upgradedNext++ else legacyNext++
        }
    }
}

// Text shown for a case in lists and search: upgraded cases preview
// their opening vignette only — never the full presentation, which
// would hand the student the whole story before playing.
internal fun ClinicalCaseDto.listPreviewText(): String =
    if (isUpgradedCase()) openingVignette ?: "" else presentation ?: ""

@Composable
fun CasesScreen(cases: List<ClinicalCaseDto>, onCaseClick: (ClinicalCaseDto) -> Unit) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }

    // Unified activation gate: the ONLY entitlement check is
    // WorkerActivationApi.isActivated (offline, from stored prefs).
    var activated by remember { mutableStateOf(WorkerActivationApi.isActivated(context)) }
    var showActivation by remember { mutableStateOf(false) }
    // Re-read on entry (the student may have activated elsewhere).
    LaunchedEffect(Unit) { activated = WorkerActivationApi.isActivated(context) }
    CasesActivationGate(
        show = showActivation,
        onDismiss = { showActivation = false },
        onActivated = {
            activated = true
            showActivation = false
        }
    )

    // Family ranks on the FULL list (see CaseAccessRules);
    // search filtering never changes a rank.
    val familyRanks = remember(cases) {
        CaseAccessRules.familyRanks(cases.map { it.isUpgradedCase() })
    }
    val filteredCases = cases.withIndex().filter { (_, caseItem) ->
        caseItem.title?.contains(searchQuery, ignoreCase = true) == true ||
        caseItem.specialty?.contains(searchQuery, ignoreCase = true) == true ||
        caseItem.listPreviewText().contains(searchQuery, ignoreCase = true)
    }

    // Top-level tab screen: no back destination, so no back arrow
    // (null hides it in SlimSubBar instead of a dead tap).
    DrawerScreenScaffold(title = sy.medpro.watani.data.tr("المريض الافتراضي والحالات السريرية (${cases.size} حالة)"), onBack = null) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(studySurface())
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CasesSearchField(searchQuery) { searchQuery = it }

            CasesListColumn(
                filteredCases = filteredCases,
                familyRanks = familyRanks,
                activated = activated,
                onCardClick = { caseItem, rankInFamily ->
                    // Fresh read at the click: activation may
                    // have changed while this list was open.
                    val nowActivated = WorkerActivationApi.isActivated(context)
                    activated = nowActivated
                    if (CaseAccessRules.isFreeRank(rankInFamily, nowActivated)) {
                        onCaseClick(caseItem)
                    } else {
                        showActivation = true
                    }
                }
            )
        }
    }
}

/** Player chrome localization: Arabic (default) or German. */
internal fun localized(de: Boolean, ar: String, deu: String): String = if (de) deu else ar

@Composable
fun CasePlayerScreen(caseItem: ClinicalCaseDto, onBack: () -> Unit, german: Boolean = false) {
    // Fix 1.2.2: inside a German case EVERYTHING is German and LTR —
    // direction and every chrome label (doctor's device report: the
    // list was fine, the player interior stayed Arabic/RTL). The
    // Arabic path keeps the old behavior exactly.
    if (german) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            CasePlayerContent(caseItem, onBack, german = true)
        }
    } else {
        CasePlayerContent(caseItem, onBack, german = false)
    }
}

@Composable
// One screen: progress saving, German narration controller
// (above the scroll container) and the section list.
@Suppress("LongMethod")
private fun CasePlayerContent(caseItem: ClinicalCaseDto, onBack: () -> Unit, german: Boolean) {
    val de = german
    BackHandler { onBack() }
    val context = androidx.compose.ui.platform.LocalContext.current
    val state = remember(caseItem, de) { CasePlayerState(context, caseItem, de) }

    // 1.2.75 universal resume: every reveal / asked question /
    // diagnosis choice is saved (debounced) so leaving the case
    // mid-run and coming back restores it; revealing the diagnosis
    // clears the saved run, so the next open starts a fresh run
    // (the completion itself already lives in the vault).
    LaunchedEffect(state) {
        snapshotFlow {
            CaseProgressSnapshot(
                revealedHistory = state.revealedHistory,
                revealedExams = state.revealedExams,
                revealedTests = state.revealedTests,
                askedQuestions = state.askedQuestions,
                selectedDiagnosis = state.selectedDiagnosis,
                earlyDiagnosis = state.earlyDiagnosis,
                finished = state.showExplanation
            )
        }
            .debounce(CASE_PROGRESS_DEBOUNCE_MS)
            .collect { snapshot ->
                if (snapshot.finished) state.clearProgress() else state.saveProgress()
            }
    }

    LaunchedEffect(state.showExplanation) {
        if (state.showExplanation) {
            OfflineStudyVault.recordCaseCompletion(context)
            // بوابة الأدوات (1.2.54): الحالات الألمانية أداة بقسم
            // الأدوات — إنهاء حالة (كشف التشخيص والشرح) = استخدام
            // واحد. الحالات العربية هنا قسم الحالات لا أداة، فلا عدّ.
            if (german) {
                sy.medpro.watani.data.ToolUsageStore.recordUse(context, "german_cases")
            }
        }
    }

    if (state.pendingDiagnosis != null) {
        EarlyDiagnosisDialog(state)
    }

    // German narration (436 cases): downloaded on first open and
    // kept offline (audioDownloadOnFirstOpen). The controller
    // lives HERE, above the LazyColumn — never inside a scroll
    // item (audioKeepsPlayingOnScroll) — and is released when
    // leaving the case. Arabic cases (german=false) never fetch
    // or show narration; their player is unchanged.
    var narrationController by remember(caseItem.id, de) {
        mutableStateOf<AudioPlayerController?>(null)
    }
    var narrationTranscript by remember(caseItem.id, de) { mutableStateOf("") }
    var narrationLoading by remember(caseItem.id, de) { mutableStateOf(de) }
    var narrationFailed by remember(caseItem.id, de) { mutableStateOf(false) }
    var showNarrationText by remember(caseItem.id, de) { mutableStateOf(true) }
    var narrationRetry by remember(caseItem.id, de) { mutableIntStateOf(0) }
    LaunchedEffect(caseItem.id, de, narrationRetry) {
        if (!de) return@LaunchedEffect
        val caseId = caseItem.id ?: return@LaunchedEffect
        narrationLoading = true
        narrationFailed = false
        val narration = ToolsContentRepository(context).germanNarration(caseId)
        narrationLoading = false
        if (narration == null) {
            narrationFailed = true
        } else {
            narrationTranscript = narration.transcript
            if (narrationController == null) {
                // ExoPlayer must be created on the main thread,
                // whatever dispatcher resumed this effect.
                narrationController = kotlinx.coroutines.withContext(
                    kotlinx.coroutines.Dispatchers.Main
                ) { AudioPlayerController(context, narration.file) }
            }
        }
    }
    DisposableEffect(narrationController) {
        val controller = narrationController
        onDispose { controller?.release() }
    }
    AudioPositionPoller(controller = narrationController)

    DrawerScreenScaffold(
        title = caseItem.title ?: localized(de, "محاكي المريض الافتراضي", "Virtueller Patient"),
        onBack = onBack
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(studySurface())
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(bottom = 28.dp)
        ) {
            // Owner rule 2026-12-13: the player is fixed at the
            // TOP of the case from the first moment — ready, or
            // «عم يتحمّل الصوت» while the section download runs.
            if (de) {
                item {
                    GermanNarrationSection(
                        controller = narrationController,
                        transcript = narrationTranscript,
                        loading = narrationLoading,
                        failed = narrationFailed,
                        showText = showNarrationText,
                        onToggleText = { showNarrationText = !showNarrationText },
                        onRetry = { narrationRetry++ }
                    )
                }
            }
            caseHeaderItem(state, hidePresentationText = de && narrationTranscript.isNotBlank())
            caseHistoryBankItems(state)
            caseLegacyHistoryItems(state)
            caseExaminationItems(state)
            caseTestItems(state)
            caseDiagnosisItems(state)
            caseReportItem(state)
        }
    }
}

/**
 * German narration block inside a German case: the shared
 * luxury player (speeds, replay, visible German text) once the
 * slice is downloaded; a loading line while it fetches on first
 * open; a retry line when offline before first download — the
 * case itself stays fully playable either way.
 */
@Composable
@Suppress("LongParameterList")
private fun GermanNarrationSection(
    controller: AudioPlayerController?,
    transcript: String,
    loading: Boolean,
    failed: Boolean,
    showText: Boolean,
    onToggleText: () -> Unit,
    onRetry: () -> Unit
) {
    when {
        controller != null -> CaseNarrationPlayer(
            theme = appToolTheme(),
            controller = controller,
            title = sy.medpro.watani.data.tr("Fall anhören (Deutsch)"),
            transcript = transcript,
            transcriptTitle = "Falltext (Deutsch)",
            showTranscript = showText,
            onToggleTranscript = onToggleText,
            german = true
        )
        // Fixed player card from the first moment (owner rule
        // 2026-12-13): «عم يتحمّل الصوت» + section progress
        // while downloading, clear retry on failure — never a
        // tiny loading line, never a sudden pop-in.
        else -> NarrationPlayerPlaceholder(
            theme = appToolTheme(),
            title = sy.medpro.watani.data.tr("Fall anhören (Deutsch)"),
            section = sy.medpro.watani.data.AudioSection.GERMAN,
            failed = failed && !loading,
            onRetry = onRetry
        )
    }
}
