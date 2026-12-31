@file:Suppress("LongParameterList") // 1.2.106 download system
package sy.medpro.watani.ui.host

import kotlinx.coroutines.CoroutineScope
import sy.medpro.watani.data.ClinicalCaseDto
import sy.medpro.watani.data.DownloadedSectionEntity
import sy.medpro.watani.data.SubjectEnvelope
import sy.medpro.watani.data.YearsEnvelope
import sy.medpro.watani.ui.home.BankSection
import sy.medpro.watani.ui.theme.ThemeMode
import sy.medpro.watani.ui.viewmodel.AppTab
import sy.medpro.watani.ui.viewmodel.UiState

/** Read-only values the tab hosts render from: the MainActivity
 * composition state, passed by value at every recomposition. */
internal class TabHostState(
    val uiState: UiState,
    val downloadedSections: List<DownloadedSectionEntity>,
    val casesList: List<ClinicalCaseDto>,
    val bankSection: BankSection,
    val girlMode: Boolean
)

/** The MainActivity-owned actions the tab hosts call back into
 * (tab gate, tools gate, activation prompts, drawer routing). */
internal class TabHostActions(
    val requestTab: (AppTab) -> Boolean,
    val openToolOrDrawer: (String) -> Unit,
    val onOpenActivationForTab: (AppTab) -> Unit,
    val onRequireActivation: () -> Unit,
    val onOpenDrawerScreen: (String) -> Unit,
    val onReaderFullscreenChange: (Boolean) -> Unit
)

/** The bank-host callbacks that stay lambdas of MainActivity
 * (subject opening warms the subject envelope there first). */
internal class TabHostCallbacks(
    val onOpenSubject: (String, String, AppTab) -> Unit,
    val onBankSectionChange: (BankSection) -> Unit
)

/** The three gate facts a fully-locked tab branch re-checks at
 * composition (device gate + live activation). */
internal class GatedTabState(
    val allowed: Boolean,
    val message: String?,
    val isActivated: Boolean
)

/** Read-only values the detail-screen hosts render from. */
internal class DetailHostState(
    val uiState: UiState,
    val downloadedSections: List<DownloadedSectionEntity>,
    val coroutineScope: CoroutineScope,
    val activeSubjectEnvelope: SubjectEnvelope?,
    val activeSubjectPath: String? = null,
    val activeYearsEnvelope: YearsEnvelope?,
    val activeYearsPath: String?
)

/** The MainActivity-owned writes the detail hosts call back into
 * (envelope warming + the tips drawer route). */
internal class DetailHostActions(
    val onSubjectEnvelope: (String?, SubjectEnvelope?) -> Unit,
    val onYearsEnvelope: (YearsEnvelope?) -> Unit,
    val onYearsPath: (String?) -> Unit,
    val onOpenTips: (String) -> Unit
)

/** Derived per-subject verdicts for the topic-selection host. */
internal class TopicFlags(
    val isDownloaded: Boolean,
    val yearsPath: String?
)

/** The topic-selection callbacks built by its effects host. */
internal class TopicCallbacks(
    val onYearClick: (Int, String) -> Unit,
    val onOpenEnglish: (String) -> Unit,
    val onOpenTips: ((String) -> Unit)?
)

/** Read-only drawer-screen values (auto-review flag + tips subject). */
internal class DrawerScreensState(
    val mistakesAutoReview: Boolean,
    val tipsInitialSubject: String?
)

/** The MainActivity-owned writes the drawer-screen hosts call. */
internal class DrawerScreensActions(
    val onDrawerScreenChange: (String?) -> Unit,
    val onMistakesAutoReviewChange: (Boolean) -> Unit,
    val onTipsSubjectChange: (String?) -> Unit,
    val onShowActivationPrompt: () -> Unit,
    val onReaderFullscreenChange: (Boolean) -> Unit = {}
)

/** The back-chain actions (drawer / screen / stack / tab / finish),
 * all owned by MainActivity. */
internal class BackNavActions(
    val onCloseDrawer: () -> Unit,
    val onCloseDrawerScreen: () -> Unit,
    val onGoBack: () -> Unit,
    /** 1.2.115: خطوة رجوع واحدة بأقسام البنك/التبويبات —
     * true إن استُهلكت الخطوة، وfalse عند الجذر الحقيقي. */
    val onGoBackSection: () -> Boolean,
    val onFinish: () -> Unit
)

/** The pre-content gate facts (update floor / splash / session /
 * one-time name ask), read from MainActivity state by value. */
internal class GateBranchState(
    /** Build 1.2.79 — maintenance wins over every other branch:
     * while true the whole app is the maintenance screen. */
    val maintenance: Boolean = false,
    val updateRequired: Boolean,
    val showSplash: Boolean,
    val currentUser: com.google.firebase.auth.FirebaseUser?,
    val nameGatePassed: Boolean
)

/** The gate-branch writes back into MainActivity state. */
internal class GateBranchActions(
    val onSplashDone: () -> Unit,
    val onSignedIn: () -> Unit,
    val onNameGatePassed: () -> Unit,
    /** Build 1.2.79 — the maintenance screen's «إعادة المحاولة»:
     * re-runs the config fetch and re-reads the stored flag. */
    val onMaintenanceRetry: () -> Unit = {}
)

/** The gate-dialog + activation-prompt writes (MainActivity-owned). */
internal class GateDialogActions(
    val onDismissGate: () -> Unit,
    val onDismissPrompt: () -> Unit,
    val onActivated: () -> Unit
)

/** The widget-route actions (tools gate / drawer / tab gate /
 * mistakes auto-review), all owned by MainActivity. */
internal class WidgetRouteActions(
    val openToolOrDrawer: (String) -> Unit,
    val onDrawerScreen: (String?) -> Unit,
    val requestTab: (AppTab) -> Boolean,
    val onMistakesReview: () -> Unit
)

/** The scaffold chrome facts (Girl mode / reader fullscreen /
 * top-bar title / wide-window top-bar rule), read by value. */
internal class ChromeState(
    val girlMode: Boolean,
    val readerFullscreen: Boolean,
    val topBarTitle: String,
    /** Tablet 1.2.75: hide the top bar on expanded (≥840 dp) windows
     * only — keyed on WIDTH, never on orientation. */
    val hideTopBar: Boolean
)

/** The bottom-bar facts (selected tab / badge counts / Girl mode). */
internal class BottomBarState(
    val readerFullscreen: Boolean,
    val currentTab: AppTab,
    val savedMistakesCount: Int,
    val faDueCount: Int,
    val girlMode: Boolean
)

/** The referral-dialog field state, read by value. */
internal class ReferralDialogState(
    val uid: String,
    val text: String,
    val busy: Boolean,
    val error: String?
)

/** The referral-dialog writes back into its host. */
internal class ReferralDialogActions(
    val onTextChange: (String) -> Unit,
    val onDismiss: () -> Unit,
    val onConfirm: () -> Unit,
    val onLater: () -> Unit
)

/** The drawer-action facts (current theme modes), read by value. */
internal class DrawerActionState(
    val themeMode: ThemeMode,
    val girlMode: Boolean
)

/** The MainActivity-owned writes the drawer title action calls. */
internal class DrawerActionDeps(
    val applyThemeMode: (ThemeMode) -> Unit,
    val onCloseDrawer: () -> Unit,
    val onDrawerScreenChange: (String?) -> Unit,
    val onPaymentPage: () -> Unit,
    val openToolOrDrawer: (String) -> Unit,
    /** 1.2.115: إغلاق كل شاشات اللوحة دفعة واحدة (دخول تبويب
     * من الدرج) — غير الرجوع خطوة الذي يسحب شاشة واحدة. */
    val onClearDrawerScreens: () -> Unit = {}
)

/** The MainActivity-owned writes the drawer entry gates call. */
internal class DrawerGateEffects(
    val onGateMessage: (String?) -> Unit,
    val onPendingDrawer: (String?) -> Unit,
    val onShowActivationPrompt: () -> Unit,
    val onDrawerScreen: (String?) -> Unit
)
