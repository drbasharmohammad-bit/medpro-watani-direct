package sy.medpro.watani.ui.host

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import sy.medpro.watani.ui.davidson.DavidsonSectionScreen
import sy.medpro.watani.ui.davidson.WadihSectionScreen
import sy.medpro.watani.ui.firstaid.FirstAidSectionScreen
import sy.medpro.watani.ui.home.HomeDashboardScreen
import sy.medpro.watani.ui.home.HomeScreen
import sy.medpro.watani.ui.leaderboard.LeaderboardScreen
import sy.medpro.watani.ui.library.LibraryScreen
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.tools.ToolsScreen
import sy.medpro.watani.ui.viewmodel.AppTab
import sy.medpro.watani.LocalGateSession
import sy.medpro.watani.realGateSession
import sy.medpro.watani.ui.viewmodel.MainViewModel
import sy.medpro.watani.ui.viewmodel.openDamascusImportant
import sy.medpro.watani.ui.viewmodel.openMedBoss

/** Tab dispatch host: the tab body of the MainActivity tab
 * transition, one host per tab (the navigation-host seam). */
@Composable
internal fun TabContentHost(
    tab: AppTab,
    viewModel: MainViewModel,
    state: TabHostState,
    actions: TabHostActions,
    callbacks: TabHostCallbacks
) {
    when (tab) {
        AppTab.HOME -> HomeTabHost(state, actions)
        AppTab.BANK, AppTab.UNIVERSITIES, AppTab.UWORLD ->
            BankTabHost(tab, viewModel, state, actions, callbacks)
        AppTab.CASES -> CasesTabHost(viewModel, state)
        AppTab.LEADERBOARD -> LeaderboardScreen(
            onOpenProfile = { actions.onOpenDrawerScreen("الملف الشخصي") }
        )
        AppTab.LIBRARY -> LibraryTabHost(viewModel, state, actions)
        AppTab.FIRSTAID -> FirstAidSectionScreen(
            onReaderFullscreenChange = actions.onReaderFullscreenChange
        )
        AppTab.DAVIDSON -> DavidsonSectionScreen(
            onReaderFullscreenChange = actions.onReaderFullscreenChange
        )
        AppTab.WADIH -> WadihSectionScreen(
            onReaderFullscreenChange = actions.onReaderFullscreenChange
        )
        AppTab.TOOLS -> ToolsTabHost(actions)
    }
}

@Composable
private fun HomeTabHost(state: TabHostState, actions: TabHostActions) {
    HomeDashboardScreen(
        manifestVersion = state.uiState.manifestVersion,
        onOpenSupport = { actions.onOpenDrawerScreen("الدعم النفسي") },
        onOpenFocusTimer = { actions.onOpenDrawerScreen("مؤقت التركيز") },
        // 1.2.82: the home «review due» tile opens the merged
        // «أخطائي» on its Anki tab (the old Anki title is an
        // alias that still gates through the merged tool).
        onOpenReviewDue = { actions.openToolOrDrawer("المراجعة الذكية Anki") },
        onOpenTips = { actions.onOpenDrawerScreen("زوادة الطالب") },
        onOpenGirlsCards = { actions.onOpenDrawerScreen("بطاقات تحفيزية") },
        onOpenSelfCare = { actions.onOpenDrawerScreen("ركن العناية") },
    )
}

/** The shared fully-locked-tab gate: device block first,
 * then the mid-session activation re-check, then content. */
@Composable
internal fun GatedTabContent(
    state: GatedTabState,
    onOpenActivation: () -> Unit,
    onBackHome: () -> Unit,
    content: @Composable () -> Unit
) {
    if (!state.allowed) {
        GateBlockedMessage(
            message = state.message
                ?: "المحتوى المحمي غير متاح على هذا الجهاز.",
            onBackHome = onBackHome
        )
    } else if (!state.isActivated) {
        ActivationNeededMessage(
            onOpenActivation = onOpenActivation,
            onBackHome = onBackHome
        )
    } else {
        content()
    }
}

@Composable
private fun BankTabHost(
    tab: AppTab,
    viewModel: MainViewModel,
    state: TabHostState,
    actions: TabHostActions,
    callbacks: TabHostCallbacks
) {
    val context = LocalContext.current
    // M8: re-checked at composition, so a device
    // that becomes blocked mid-session (debugger
    // attached after entry) cannot keep browsing
    // restricted tabs. 1.2.47: this body-level
    // re-check guards the FULLY-LOCKED tab
    // (UWORLD) only — BANK and UNIVERSITIES
    // render for every signed-in student, and
    // their locked subjects keep the M4/M8
    // checks per subject in MainViewModel
    // and the repository.
    val injected = LocalGateSession.current
    val tabGate = remember(state.uiState.currentTab, injected) {
        injected ?: realGateSession(context)
    }
    val fullyLockedTab = tab == AppTab.UWORLD
    GatedTabContent(
        state = GatedTabState(
            allowed = !(fullyLockedTab && !tabGate.deviceAllowed),
            message = tabGate.deviceMessage,
            isActivated = !fullyLockedTab || tabGate.isActivated
        ),
        onOpenActivation = { actions.onOpenActivationForTab(state.uiState.currentTab) },
        onBackHome = { actions.requestTab(AppTab.HOME) }
    ) {
        BankHomeHost(viewModel, state, actions, callbacks)
    }
}

@Composable
private fun BankHomeHost(
    viewModel: MainViewModel,
    state: TabHostState,
    actions: TabHostActions,
    callbacks: TabHostCallbacks
) {
        HomeScreen(
            currentTab = state.uiState.currentTab,
            manifestVersion = state.uiState.manifestVersion,
            files = state.uiState.files,
            isLoadingManifest = state.uiState.isLoadingManifest,
            manifestError = state.uiState.manifestError,
            downloadedSections = state.downloadedSections,
            downloadingPaths = state.uiState.downloadingPaths,
            downloadingProgress = state.uiState.downloadingProgress,
            bundleProgressByPath = state.uiState.bundleProgressByPath,
            downloadError = state.uiState.downloadError,
            onRetryExplanations = if (state.uiState.explanationFailedPath != null) {
                { viewModel.retryExplanationPrefetch() }
            } else null,
            onRetryUworldMedia = if (state.uiState.uworldMediaFailedPath != null) {
                { viewModel.retryUworldMediaPrefetch() }
            } else null,
            casesList = state.casesList,
            // M5: the in-bank tab selector goes
            // through requestTab (activation +
            // device gate), never setTab directly.
            onTabSelected = { actions.requestTab(it) },
        onRefreshManifest = { viewModel.fetchManifest() },
        onDownloadSection = { path, entry -> viewModel.downloadSection(path, entry) },
        onOpenSubject = callbacks.onOpenSubject,
        onOpenFullDawra = { viewModel.openFullDawraList() },
        onOpenDamascusImportant = { viewModel.openDamascusImportant() },
        onOpenMedBoss = { viewModel.openMedBoss() },
        onOpenUniversity = { key, name -> viewModel.openUniversity(key, name) },
        onCaseClick = { caseItem -> viewModel.openCasePlayer(caseItem) },
        onBankSectionsShown = { viewModel.refreshInstalledBanksInBackground() },
        bankSection = state.bankSection,
        onBankSectionChange = callbacks.onBankSectionChange,
        pausedPaths = state.uiState.pausedPaths,
        groupDownloads = state.uiState.groupDownloads,
        onDownloadGroup = { key, label -> viewModel.downloadGroup(key, label) },
        onPauseGroup = { viewModel.pauseGroup(it) },
        onCancelGroup = { viewModel.cancelGroup(it) },
        onPauseSection = { viewModel.pauseSectionDownload(it) },
        onCancelSection = { viewModel.cancelSectionDownload(it) }
        )
}

@Composable
private fun LibraryTabHost(
    viewModel: MainViewModel,
    state: TabHostState,
    actions: TabHostActions
) {
    val context = LocalContext.current
    // M8: same mid-session re-check as the
    // bank tabs (see above).
    val injected = LocalGateSession.current
    val libGate = remember(state.uiState.currentTab, injected) {
        injected ?: realGateSession(context)
    }
    GatedTabContent(
        state = GatedTabState(
            allowed = libGate.deviceAllowed,
            message = libGate.deviceMessage,
            isActivated = libGate.isActivated
        ),
        onOpenActivation = { actions.onOpenActivationForTab(AppTab.LIBRARY) },
        onBackHome = { actions.requestTab(AppTab.HOME) }
    ) {
                LibraryScreen(
                    onReaderFullscreenChange = actions.onReaderFullscreenChange,
                    onOpenQuestionById = { qid ->
                        viewModel.openQuestionById(qid)
                    },
                    // Build 1.2.66 — the
                    // Library's Davidson
                    // card enters the
                    // section through the
                    // same owner-aware
                    // gate as every tab.
                    onOpenDavidson = { actions.requestTab(AppTab.DAVIDSON) },
                    // Wadih (1.2.73-private): the Library's Wadih
                    // card enters through the same owner-aware
                    // gate as Davidson.
                    onOpenWadih = { actions.requestTab(AppTab.WADIH) },
                    // 1.2.71 paywall package:
                    // locked surfaces inside
                    // the Library (videos
                    // entry, locked courses)
                    // open the same payment
                    // page as the tab gate.
                    onRequireActivation = actions.onRequireActivation
                )
    }
}

@Composable
private fun ToolsTabHost(actions: TabHostActions) {
    val context = LocalContext.current
    // بوابة الأدوات (1.2.54): حالة
    // التفعيل والعدّادات والحدّ
    // تُمرَّر للبلاطات لعرض القفل
    // والمتبقّي، والنقر يمرّ
    // بالبوابة نفسها.
    val toolUsageChanges by sy.medpro.watani.data.ToolUsageStore.changes.collectAsStateWithLifecycle()
    val toolsActivated = (LocalGateSession.current ?: realGateSession(context)).isActivated
    val toolCounts = remember(toolUsageChanges, toolsActivated) {
        sy.medpro.watani.data.ToolUsageStore.counts(context)
    }
    ToolsScreen(
        onToolClick = actions.openToolOrDrawer,
        toolsActivated = toolsActivated,
        toolCounts = toolCounts,
        toolsFreeLimit = sy.medpro.watani.data.ToolsLimitStore.current(context)
    )
}

/**
 * M4: full-screen block shown INSTEAD of a restricted tab's content when
 * the activation expired mid-session (no live activation, no local
 * content). Offers the activation prompt, or the way back home.
 */
@Composable
private fun ActivationNeededMessage(onOpenActivation: () -> Unit, onBackHome: () -> Unit) {
    Box(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(sy.medpro.watani.data.tr("انتهى التفعيل — هذا القسم يحتاج كود تفعيل ساريًا."),
                fontSize = 15.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            Spacer(modifier = Modifier.height(20.dp))
            Button(
                onClick = onOpenActivation,
                colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                shape = MaterialTheme.shapes.medium
            ) {
                Text(sy.medpro.watani.data.tr("فتح شاشة التفعيل"), fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.height(12.dp))
            TextButton(onClick = onBackHome) {
                Text(sy.medpro.watani.data.tr("العودة إلى الرئيسية"))
            }
        }
    }
}

/**
 * M8: full-screen block shown INSTEAD of a restricted tab's content when
 * the device gate blocks mid-session. Free sections keep working; this
 * screen only replaces restricted content, and offers the way back home.
 */
@Composable
private fun GateBlockedMessage(message: String, onBackHome: () -> Unit) {
    Box(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(sy.medpro.watani.data.tr(message),
                fontSize = 15.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            Spacer(modifier = Modifier.height(20.dp))
            Button(
                onClick = onBackHome,
                colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                shape = MaterialTheme.shapes.medium
            ) {
                Text(sy.medpro.watani.data.tr("العودة إلى الرئيسية"), fontWeight = FontWeight.Bold)
            }
        }
    }
}
