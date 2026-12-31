package sy.medpro.watani
import android.content.Context
import android.content.res.Configuration
import android.net.ConnectivityManager
import android.net.Network
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import sy.medpro.watani.data.ClinicalCaseDto
import sy.medpro.watani.data.SubjectEnvelope
import sy.medpro.watani.ui.host.ActivationLossEffect
import sy.medpro.watani.ui.host.ActivationPromptHost
import sy.medpro.watani.ui.host.BackNavActions
import sy.medpro.watani.ui.host.BackNavHost
import sy.medpro.watani.ui.host.backStackPush
import sy.medpro.watani.ui.host.BottomBarHost
import sy.medpro.watani.ui.host.DrawerGateEffects
import sy.medpro.watani.ui.host.rememberThemeModeState
import sy.medpro.watani.ui.host.BottomBarState
import sy.medpro.watani.ui.host.CasesSyncEffect
import sy.medpro.watani.ui.host.ChromeHost
import sy.medpro.watani.ui.host.ChromeState
import sy.medpro.watani.ui.host.DetailHostActions
import sy.medpro.watani.ui.host.DetailHostState
import sy.medpro.watani.ui.host.DetailScreensHost
import sy.medpro.watani.ui.host.DrawerActionDeps
import sy.medpro.watani.ui.host.DrawerActionState
import sy.medpro.watani.ui.host.DrawerEdgeHost
import sy.medpro.watani.ui.host.CourseDownloadHost
import sy.medpro.watani.ui.host.DrawerHost
import sy.medpro.watani.ui.host.DrawerScreensActions
import sy.medpro.watani.ui.host.DrawerScreensHost
import sy.medpro.watani.ui.host.DrawerScreensState
import sy.medpro.watani.ui.host.DrawerScrimHost
import sy.medpro.watani.ui.host.DrawerTransitionHost
import sy.medpro.watani.ui.host.FcmUploadEffect
import sy.medpro.watani.ui.host.GateBranchActions
import sy.medpro.watani.ui.host.GateBranchState
import sy.medpro.watani.ui.host.GateBranchesHost
import sy.medpro.watani.ui.host.GateDialogActions
import sy.medpro.watani.ui.host.GateDialogHost
import sy.medpro.watani.ui.host.NotifPermissionEffect
import sy.medpro.watani.ui.host.PromptEffects
import sy.medpro.watani.ui.host.ReferralPromptHost
import sy.medpro.watani.ui.host.ScreenTransitionHost
import sy.medpro.watani.ui.host.SignInSyncEffect
import sy.medpro.watani.ui.host.TabContentHost
import sy.medpro.watani.ui.host.TabHostActions
import sy.medpro.watani.ui.host.TabHostCallbacks
import sy.medpro.watani.ui.host.TabHostState
import sy.medpro.watani.ui.host.TabTransitionHost
import sy.medpro.watani.ui.host.WhatsNewHost
import sy.medpro.watani.ui.host.WidgetRouteActions
import sy.medpro.watani.ui.host.WidgetRouteEffect
import sy.medpro.watani.ui.host.applySeasonalWindowEntry
import sy.medpro.watani.ui.host.drawerTitleAction
import sy.medpro.watani.ui.host.rememberMaintenance
import sy.medpro.watani.ui.host.rememberUpdateRequired
import sy.medpro.watani.ui.host.drawerGroups
import sy.medpro.watani.ui.host.drawerStandaloneItems
import sy.medpro.watani.ui.notify.EyeProtectionAppHost
import sy.medpro.watani.ui.notify.SensorSystemHost
import sy.medpro.watani.ui.notify.isSensorStudyActive
import sy.medpro.watani.ui.hideTopBarForWidth
import sy.medpro.watani.ui.theme.ThemeMode
import sy.medpro.watani.ui.theme.WataniTheme
import sy.medpro.watani.ui.viewmodel.AppTab
import sy.medpro.watani.ui.viewmodel.MainViewModel
import sy.medpro.watani.ui.viewmodel.ScreenState
@OptIn(ExperimentalMaterial3Api::class)
// Catch convention (docs/CATCH_CONVENTION.md §1.1): documented keep — see CLUSTER2 disposition plan. S8/T16:
// due-count derivation fails closed to 0 (badge hidden, recomputed on change) and the drawer logo is decorative (S1
// pattern).
@Suppress("SwallowedException", "TooGenericExceptionCaught")
class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(sy.medpro.watani.data.AppLanguage.wrap(newBase))
    }
    private val viewModel: MainViewModel by viewModels()
    // onCreate, unregistered in onDestroy).
    private var revocationNetworkCallback: ConnectivityManager.NetworkCallback? = null
    // 1.2.70 M11: the onStop progress-flush used to launch on a
    // brand-new ownerless CoroutineScope at EVERY onStop. It now
    // runs on this Activity-owned scope (SupervisorJob + IO),
    // cancelled in onDestroy — repeated onStops share one scope and
    // nothing outlives the activity.
    private val activityScope = CoroutineScope(
        kotlinx.coroutines.SupervisorJob() + Dispatchers.IO
    )
    companion object {
        /** 1.2.70 M3/S1: measured cost of the pre-content root
         * verdict on the latest cold start (ms). */
        @Volatile
        var lastRootCheckMs: Long = -1L
    }
    override fun onDestroy() {
        activityScope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
        revocationNetworkCallback?.let { callback ->
            try {
                (getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager)
                    .unregisterNetworkCallback(callback)
            } catch (_: Exception) { }
        }
        super.onDestroy()
    }
    // trigger pushes. Fully guarded — a lifecycle callback must never
    // crash (on the root-block path Firebase is not even initialised).
    override fun onStop() {
        super.onStop()
        try {
            val user = FirebaseAuth.getInstance().currentUser
            if (user != null) {
                val appContext = applicationContext
                // 1.2.70 M11: Activity-owned scope (see activityScope).
                activityScope.launch {
                    try {
                        sy.medpro.watani.data.WataniGatewaySync.ensureAndSyncUser(appContext, user)
                    } catch (_: Exception) { }
                }
            }
        } catch (_: Exception) { }
    }
    // Widget quick-action routing (build 1.2.25): the activity is
    // singleTop, so a widget-button tap while the app is running
    // arrives here instead of onCreate. The route extra is handed
    // to WidgetRouter and consumed once by the signed-in UI, which
    // opens the button's intended screen (focus / mistakes bank /
    // questions tab / library) — never a generic home landing.
    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        sy.medpro.watani.ui.library.ExternalPdfRouter.request(intent)
        // Audit fix (21 Nov 2026, SEC-P1): a route extra is honored
        // only when it carries this install's route nonce (stamped
        // by the app's own widget/notification PendingIntents) —
        // MainActivity is exported, so an unstamped route could come
        // from any installed app.
        try {
            if (sy.medpro.watani.ui.widget.WidgetRouter.isRouteAuthentic(this, intent)) {
                sy.medpro.watani.ui.widget.WidgetRouter.request(
                    intent.getStringExtra(sy.medpro.watani.ui.widget.WidgetRouter.EXTRA_ROUTE)
                )
            }
        } catch (_: Exception) { }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sy.medpro.watani.ui.library.ExternalPdfRouter.request(intent)
        // Widget quick-action routing (cold start): same handoff as
        // onNewIntent — stored in WidgetRouter until the signed-in
        // UI composes and consumes it exactly once.
        try {
            if (sy.medpro.watani.ui.widget.WidgetRouter.isRouteAuthentic(this, intent)) {
                sy.medpro.watani.ui.widget.WidgetRouter.request(
                    intent?.getStringExtra(sy.medpro.watani.ui.widget.WidgetRouter.EXTRA_ROUTE)
                )
            }
        } catch (_: Exception) { }
        // Crashlytics test path (phase-2 hardening, DEBUG BUILDS ONLY):
        // `adb shell am start -n sy.medpro.watani/.MainActivity
        // --ez watani_test_crash true` crashes the app on launch so the
        // Firebase console pipeline can be verified end to end. Release
        // builds compile this branch out via BuildConfig.DEBUG=false.
        if (sy.medpro.watani.BuildConfig.DEBUG &&
            intent?.getBooleanExtra("watani_test_crash", false) == true
        ) {
            throw RuntimeException("Watani Crashlytics test crash (debug builds only)")
        }
        // Whole-app root block (doctor's order, build 1.2.8): the
        // multi-signal verdict (RootBlock — blocking needs hits in
        // >= 2 independent signal categories, so a stock-ROM student
        // is never locked out by a lone test-keys/busybox signal) is
        // computed BEFORE any content wiring. On a blocked device the
        // revocation callback is never registered, Firebase is never
        // initialised, the ViewModel is never created and nothing is
        // fetched or shown — the only UI is the block screen, whose
        // button finishes the activity.
        // 1.2.70 M3/S1: the root verdict STAYS before any content
        // (it is a security gate, not housekeeping) — but its cost
        // is now measured on every cold start so the pre-frame price
        // is a number, not a guess (DEBUG log + [lastRootCheckMs]).
        val rootCheckStartNs = System.nanoTime()
        val rootBlocked = sy.medpro.watani.ui.security.RootBlockAndroid.isBlocked(this)
        lastRootCheckMs = (System.nanoTime() - rootCheckStartNs) / NANOS_PER_MILLI_L
        if (sy.medpro.watani.BuildConfig.DEBUG) {
            android.util.Log.d("WataniStartup", "root check: ${lastRootCheckMs}ms blocked=$rootBlocked")
        }
        if (rootBlocked) {
            enableEdgeToEdge()
            sy.medpro.watani.ui.security.SecurityChecks.install(this)
            setContent {
                WataniTheme(darkTheme = false) {
                    sy.medpro.watani.ui.security.RootBlockedScreen(onClose = { finish() })
                }
            }
            return
        }
        enableEdgeToEdge()
        applySeasonalWindowEntry(this)
        // 1.2.23: re-seed the local reminder alarms (they survive via
        // the boot receiver too, but a settings change made while the
        // process was dead, or an alarm dropped by the OS, heals here)
        // and refresh the home-screen widget with today's numbers.
        // 1.2.70 M3/S1: reminder re-seeding, the widget refresh
        // (RemoteViews + bitmap crops per placed widget) and the
        // countdown card used to run synchronously HERE — main
        // thread, before the first frame. None of them is a
        // precondition for drawing: they now run after the first
        // frame is posted, on Dispatchers.IO.
        try {
            val deferredContext = applicationContext
            window.decorView.post {
                lifecycleScope.launch(Dispatchers.IO) {
                    try {
                        sy.medpro.watani.notify.ReminderScheduler.rescheduleAll(deferredContext)
                        sy.medpro.watani.ui.widget.Widgets.updateAll(deferredContext)
                        // 1.2.30: بطاقة العدّاد الدائمة على القفل تُحدَّث عند فتح
                        // التطبيق أيضًا (تنشر نفسها إن كانت مفعّلة، وتُلغى إن عُطّلت).
                        sy.medpro.watani.notify.StudyNotifications.refreshCountdownCard(deferredContext)
                        // 1.2.70 M8: LRU caps for the regenerable
                        // folders (PDF text indexes, figure media).
                        sy.medpro.watani.data.DiskSpace.pruneRegenerableCaches(deferredContext)
                    } catch (_: Exception) { }
                }
            }
        } catch (_: Exception) { }
        // Offline-activation fix (Nov 2026, doctor's order): when
        // connectivity returns while the app is open, verify the
        // activation with the Worker — a cancelled activation is
        // stopped then (clear + wipe + prompt via the revocation
        // event). Offline nothing happens: the check itself is
        // connectivity-gated and throttled inside
        // WorkerActivationApi, and a failed check never cancels
        // anything. Unregistered in onDestroy.
        revocationNetworkCallback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                lifecycleScope.launch {
                    try {
                        if (sy.medpro.watani.data.WorkerActivationApi.isActivated(this@MainActivity)) {
                            sy.medpro.watani.data.WorkerActivationApi.checkRevocationIfOnline(this@MainActivity)
                        }
                    } catch (_: Exception) { }
                }
                // «زوادة الطالب» (1.2.51): connectivity return is one
                // of the outbox flush triggers — silent, best-effort.
                try {
                    sy.medpro.watani.data.TipsRepository.onAppStartScheduled(this@MainActivity) // 1.2.70 S5: deduped single scheduled run
                } catch (_: Exception) { }
            }
        }
        (getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager)
            .registerDefaultNetworkCallback(revocationNetworkCallback!!)
        // «زوادة الطالب» (1.2.51): app start is an outbox flush
        // trigger (silent; a signed-out start is a no-op).
        try {
            sy.medpro.watani.data.TipsRepository.onAppStartScheduled(this) // 1.2.70 S5: deduped single scheduled run
        } catch (_: Exception) { }
        // TEAM-3 device-protection (single wiring line): FLAG_SECURE on this
        // window (same call as before, via SecurityChecks) + app-close sweep
        // of plaintext temp files. No auth-gate logic touched.
        sy.medpro.watani.ui.security.SecurityChecks.install(this)
        if (com.google.firebase.FirebaseApp.getApps(this).isEmpty()) {
            val options = com.google.firebase.FirebaseOptions.Builder()
                .setApiKey("AIzaSyBlHOicffOYb5W5REVlEsF4KT0gEhzQ-u8")
                .setApplicationId("1:660952704333:android:69eb215833b3cb5a5fc304")
                .setProjectId("national-exam-8ecba")
                .setStorageBucket("national-exam-8ecba.firebasestorage.app")
                .build()
            com.google.firebase.FirebaseApp.initializeApp(this, options)
        }
        setContent {
            val context = androidx.compose.ui.platform.LocalContext.current
            val prefs = remember { context.getSharedPreferences("watani_settings", android.content.Context.MODE_PRIVATE) }
            val themeState = rememberThemeModeState(prefs)
            val themeMode = themeState.mode
            val girlMode = themeMode == ThemeMode.GIRL
            val applyThemeMode: (ThemeMode) -> Unit = themeState.apply
            WataniTheme(mode = themeMode) {
                // Auth state is observed so sign-in/out from any screen
                // (profile, activation prompt) refreshes the UI without a
                // manual trigger flag. Build 1.2.3 (doctor's order,
                // 11 Nov 2026 — supersedes the old "no sign-in wall"
                // rule): entry now requires a Google session; the gate
                // branch sits below, right after the splash and the
                // min_version floor. The gate checks ONLY the locally
                // persisted session (currentUser is read synchronously
                // from Firebase's local state): a saved session passes
                // with no network at all, and daily offline entry for
                // signed-in users is unchanged.
                var currentUser by remember { mutableStateOf(FirebaseAuth.getInstance().currentUser) }
                // Build 1.2.5: flips once the one-time name ask below is
                // continued past, so the check does not re-run mid-session.
                var nameGatePassed by remember { mutableStateOf(false) }
                DisposableEffect(Unit) {
                    val listener = FirebaseAuth.AuthStateListener { auth ->
                        currentUser = auth.currentUser
                        // Account binding: the progress vault follows the
                        // account, so a second account on this phone never
                        // inherits the first one's points (and sign-out
                        // drops to the empty guest store).
                        sy.medpro.watani.data.OfflineStudyVault.switchAccount(context, auth.currentUser?.uid)
                    }
                    FirebaseAuth.getInstance().addAuthStateListener(listener)
                    onDispose { FirebaseAuth.getInstance().removeAuthStateListener(listener) }
                }
                // Brand intro on every cold start (Nov 2026, doctor's
                // order; video deleted in build 1.2.21): the old
                // first-run welcome screen is abolished — no buttons,
                // no sign-in prompt; the code-drawn intro shows, tap
                // skips, and it advances on its own when done.
                // Phase-2 min-version gate: initialised SYNCHRONOUSLY
                // from the persisted last-known minVersion (offline
                // semantics in data/AppVersionGate), then refreshed
                // from GET /v1/config after every successful fetch —
                // the effect below runs once per cold start, which is
                // the app's config fetch point.
                val updateRequired = rememberUpdateRequired(context)
                // Build 1.2.79 — maintenance gate: same config
                // fetch point as the min-version gate above; the
                // stored flag decides offline, and the retry on
                // the maintenance screen re-runs the fetch.
                val maintenance = rememberMaintenance(context)
                // Privacy consent (build 1.2.29, doctor's correction):
                // NO gate stands here anymore — the 1.2.28 blocking
                // consent screen was removed the same day it shipped.
                // Consent now lives on the sign-in screen itself as a
                // checkbox under the Google button (data/PrivacyConsent
                // keeps the version-keyed acceptance); a saved Google
                // session flows straight through, untouched.
                var showSplash by remember { mutableStateOf(true) }
                var pendingTab by remember { mutableStateOf<AppTab?>(null) }
                var pendingDrawer by remember { mutableStateOf<String?>(null) }
                var showActivationPrompt by remember { mutableStateOf(false) }
                var gateDialogMessage by remember { mutableStateOf<String?>(null) }
                // Back-navigation fix (1.2.22): the bank section lives
                // here (rememberSaveable) instead of inside HomeScreen,
                // whose local copy was reset to WATANI every time the
                // screen recomposed after a detail-screen detour —
                // stepping back from a university subject landed on
                // the Watani list (the section start) instead of the
                // universities list the student came from.
                var bankSection by androidx.compose.runtime.saveable.rememberSaveable {
                    mutableStateOf(sy.medpro.watani.ui.home.BankSection.WATANI)
                }
                // 1.2.115: تاريخ أقسام البنك (وطني/جامعات/UWorld/
                // حالات) بأرقامها — الرجوع من قسم يعود للقسم
                // السابق الذي كان فيه الطالب، لا للرئيسية.
                var bankSectionHistory by androidx.compose.runtime.saveable.rememberSaveable {
                    mutableStateOf<List<Int>>(emptyList())
                }
                // min_version floor (build 1.2.3, protection phase 2):
                // SUPERSEDED as the enforcement point by the phase-2
                // hardening gate above (AppVersionGate): both read the
                // same `minVersion` field from GET /v1/config, and
                // AppVersionGate adds the persisted last-known value
                // with offline cold-start semantics, so the floor
                // feature lives on there — one gate, one state. The
                // in-memory 1.2.3 duplicate (and its second render
                // branch below) was removed at the 1.2.8 merge; the
                // app still never WRITES the floor — raising it stays
                // an admin-side act.
                PromptEffects(viewModel) { showActivationPrompt = true }
                // Gating point (UI): UWORLD and Library require
                // activation at the TAB level (both are locked in full).
                // BANK and UNIVERSITIES no longer gate here (1.2.47,
                // the doctor's free-subjects policy): every signed-in
                // student enters them — the three free subjects
                // (القلبية / التوليد / الكلية والشوارد) are open inside,
                // and every other subject gates itself at the quiz and
                // download layers (MainViewModel + repository), which
                // enforce the device gate, activation and lease per
                // subject. A gated tab tap shows the activation prompt
                // instead of switching; on success the pending tab opens.
                // (The fetch layer enforces the same rule independently:
                // restricted paths without a token are never fetched.)
                // M8: the device-integrity gate is checked here too, so a
                // blocked device cannot enter fully-locked tabs at all.
                val tabGateEffects = TabGateEffects(
                    onGateMessage = { gateDialogMessage = it },
                    onPendingTab = { pendingTab = it },
                    onShowActivationPrompt = { showActivationPrompt = true },
                    onBankSection = { bankSection = it },
                    onSetTab = { viewModel.setTab(it) }
                )
                fun requestTab(tab: AppTab): Boolean =
                    applyTabGate(context, tab, tabGateEffects)
                GateBranchesHost(
                    state = GateBranchState(
                        maintenance = maintenance.active,
                        updateRequired = updateRequired,
                        showSplash = showSplash,
                        currentUser = currentUser,
                        nameGatePassed = nameGatePassed
                    ),
                    actions = GateBranchActions(
                        onSplashDone = { showSplash = false },
                        onSignedIn = { currentUser = FirebaseAuth.getInstance().currentUser },
                        onNameGatePassed = { nameGatePassed = true },
                        onMaintenanceRetry = maintenance.onRetry
                    )
                ) {
                    val contextForSync = androidx.compose.ui.platform.LocalContext.current
                    // 1.2.70 S4: the post-sign-in network chain used
                    // to run FIVE trips strictly in sequence inside
                    // this one effect (restore -> user sync -> FCM
                    // upload -> revocation check, + the referral
                    // fetch in its own effect below). On a slow
                    // Syrian connection each trip costs seconds and
                    // «account state settled» waited for the SUM.
                    // Now: the independent trips run CONCURRENTLY
                    // (activation restore, user sync, revocation
                    // check — none reads another's result; each
                    // keeps its own internal guards: restore only
                    // when not activated, revocation only when
                    // activated + online + throttled), and the two
                    // non-critical trips (FCM token upload, referral
                    // fetch) are DEFERRED past the first interaction
                    // window (see the delays below) so they never
                    // compete with the student's first taps.
                    SignInSyncEffect(contextForSync, currentUser)
                    // 1.2.70 S4 (deferred): FCM token upload — not
                    // needed for the first interaction; fires a few
                    // seconds after entry instead of inside the
                    // sign-in chain (deduped inside; best-effort).
                    FcmUploadEffect(contextForSync, currentUser)
                    // رمز الإحالة (1.2.54): مطالبة لمرة واحدة لكل
                    // حساب عند أول دخول على بناء فيه الميزة، وفقط
                    // إن قالت البوابة إن الحساب ما زال يستطيع إدخال
                    // رمز (جديد وبلا إسناد). أي إغلاق — تسجيل أو
                    // تخطٍّ — ينهي المطالبة نهائيًا؛ الحقل الدائم
                    // يعيش بشاشة «ادعُ أصدقاءك» طوال نافذة الإدخال.
                    ReferralPromptHost(contextForSync, currentUser?.uid)
                    // POST_NOTIFICATIONS (Android 13+): ask once after
                    // sign-in, never blocking activation or content —
                    // denial only means no system notifications; the
                    // in-app notification list keeps working.
                    NotifPermissionEffect(contextForSync, prefs, currentUser)
                    sy.medpro.watani.data.OfflineStudyVault.ensureInitialized(context)
                    val vaultStats by sy.medpro.watani.data.OfflineStudyVault.statsFlow.collectAsStateWithLifecycle()
                    val faSrsChanges by sy.medpro.watani.ui.firstaid.FirstAidSrs.changes.collectAsStateWithLifecycle()
                    val faDueCount = remember(faSrsChanges) {
                        try {
                            sy.medpro.watani.ui.firstaid.FirstAidSrs.dueKeysAll(context).size
                        } catch (e: Exception) {
                            0
                        }
                    }
                    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                    val downloadedSections by viewModel.downloadedSections.collectAsStateWithLifecycle()
                    val coroutineScope = rememberCoroutineScope()
                    // درج بنيوي (إصلاح جذري — معيار الدكتور: «هو من الأول
                    // لازم ما يظهر»): لا حالة هندسية ولا مراسي إزاحة في
                    // مسار الإقلاع إطلاقًا. علم Boolean يُولد false من
                    // remember عادي (لا حفظ ولا استعادة بأي طبقة)، وورقة
                    // الدرج لا تُركَّب في شجرة التركيب أصلًا ما دام مغلقًا
                    // — فغيابه عند الإقلاع البارد والاستئناف وبعد الدخول
                    // غياب بنيوي من الإطار الأول، لا نتيجة إغلاق لاحق.
                    // الفتح بفعل مستخدم فقط: زر القائمة، أو سحب حافة
                    // البداية (شريط 24dp بذيل هذا الصندوق الجذري).
                    var drawerOpen by remember { mutableStateOf(false) }
                    var casesList by remember { mutableStateOf<List<ClinicalCaseDto>>(emptyList()) }
                    var activeSubjectEnvelope by remember { mutableStateOf<SubjectEnvelope?>(null) }
                    var activeSubjectPath by remember { mutableStateOf<String?>(null) }
                    // «حسب السنوات»: the open subject's years envelope
                    // and the path it was loaded from (so a stale
                    // envelope of a previous subject is never shown).
                    var activeYearsEnvelope by remember { mutableStateOf<sy.medpro.watani.data.YearsEnvelope?>(null) }
                    var activeYearsPath by remember { mutableStateOf<String?>(null) }
                    // 1.2.115: شاشات اللوحة الجانبية مكدّس، لا
                    // خانة واحدة — فتح شاشة من شاشة (الملف
                    // الشخصي ← حاسبة المعدل، أداة ← أخطائي)
                    // يدفع السابقة، والرجوع يسحب خطوة واحدة
                    // فيعود لها بدل القفز لما تحت الكل.
                    var drawerStack by remember { mutableStateOf<List<String>>(emptyList()) }
                    val drawerScreen = drawerStack.lastOrNull()
                    fun changeDrawerScreen(title: String?) {
                        drawerStack = if (title == null) {
                            drawerStack.dropLast(1)
                        } else {
                            backStackPush(drawerStack, title)
                        }
                    }
                    // 1.2.77: a Girls screen must never survive
                    // leaving Girl mode — the drawer stays open
                    // across the toggle on purpose, so the stale
                    // route is cleared here the moment the theme
                    // leaves GIRL. Other theme switches (light /
                    // dark) leave the open drawer screen alone.
                    var previousThemeMode by remember { mutableStateOf(themeMode) }
                    LaunchedEffect(themeMode) {
                        if (previousThemeMode == ThemeMode.GIRL && themeMode != ThemeMode.GIRL) {
                            drawerStack = emptyList()
                        }
                        previousThemeMode = themeMode
                    }
                    // «شو الجديد» (1.2.70، الحزمة A1): ملاحظات هذا
                    // البناء تُقرأ مرة عند الدخول من المخزن المحلي
                    // (قرار الظهور كله بـReleaseNotesStore)، وتُعرض
                    // كطبقة كاملة فوق المحتوى؛ إغلاقها يوسمها مرئية
                    // فلا تظهر لهذا البناء مرة ثانية أبدًا.
                    var whatsNew by remember {
                        mutableStateOf<sy.medpro.watani.data.ReleaseNotes?>(null)
                    }
                    LaunchedEffect(Unit) {
                        whatsNew = sy.medpro.watani.data.ReleaseNotesStore.pendingToShow(context)
                    }
                    // 1.2.30: توجيه «ابدأ المراجعة» من تنبيه الأخطاء
                    // المستحقة — يفتح «أخطائي» ويبدأ جلسته تلقائيًا
                    // مرة واحدة، ويُصفَّر عند مغادرة الشاشة.
                    var mistakesAutoReview by remember { mutableStateOf(false) }
                    // «زوادة الطالب» (1.2.51): the subject the tips
                    // section opens on — set by the in-bank subject
                    // strip; null = the subjects list.
                    var tipsInitialSubject by remember { mutableStateOf<String?>(null) }
                    val drawerGateEffects = DrawerGateEffects(
                        onGateMessage = { gateDialogMessage = it },
                        onPendingDrawer = { pendingDrawer = it },
                        onShowActivationPrompt = { showActivationPrompt = true },
                        onDrawerScreen = { changeDrawerScreen(it) }
                    )
                    fun openRestrictedDrawer(title: String) =
                        openRestrictedDrawer(context, title, drawerGateEffects)
                    fun openToolOrDrawer(title: String) =
                        openToolOrDrawer(context, title, drawerGateEffects)
                            // True fullscreen for readers: when a book/video
                            // goes fullscreen, the Scaffold chrome hides too.
                            var readerFullscreen by remember { mutableStateOf(false) }
                    val widgetRouteActions = WidgetRouteActions(
                        openToolOrDrawer = { openToolOrDrawer(it) },
                        onDrawerScreen = { changeDrawerScreen(it) },
                        requestTab = { requestTab(it) },
                        onMistakesReview = { mistakesAutoReview = true }
                    )
                    WidgetRouteEffect(widgetRouteActions)
                    ActivationLossEffect(viewModel, uiState.currentTab) { drawerStack = emptyList() }
                    CasesSyncEffect(viewModel, downloadedSections, casesList) { casesList = it }
                    val drawerScreensState = DrawerScreensState(
                        mistakesAutoReview = mistakesAutoReview,
                        tipsInitialSubject = tipsInitialSubject
                    )
                    val drawerScreensActions = DrawerScreensActions(
                        onDrawerScreenChange = { changeDrawerScreen(it) },
                        onMistakesAutoReviewChange = { mistakesAutoReview = it },
                        onTipsSubjectChange = { tipsInitialSubject = it },
                        onShowActivationPrompt = { showActivationPrompt = true },
                        onReaderFullscreenChange = { readerFullscreen = it }
                    )
                    val tabHostState = TabHostState(
                        uiState = uiState,
                        downloadedSections = downloadedSections,
                        casesList = casesList,
                        bankSection = bankSection,
                        girlMode = girlMode
                    )
                    val tabHostActions = TabHostActions(
                        requestTab = { requestTab(it) },
                        openToolOrDrawer = { openToolOrDrawer(it) },
                        onOpenActivationForTab = { tab ->
                            pendingTab = tab
                            showActivationPrompt = true
                        },
                        onRequireActivation = {
                            pendingTab = null
                            pendingDrawer = null
                            showActivationPrompt = true
                        },
                        onOpenDrawerScreen = { title ->
                            if (title == "زوادة الطالب") tipsInitialSubject = null
                            changeDrawerScreen(title)
                        },
                        onReaderFullscreenChange = { readerFullscreen = it }
                    )
                    val tabHostCallbacks = TabHostCallbacks(
                        onOpenSubject = { path, name, _ ->
                            // كان هنا حفظ «آخر مادة»
                            // لويدجت «تابع» الزجاجي —
                            // أُزيل مع إلغاء الزجاج
                            // نهائيًا (1.2.55).
                            activeSubjectPath = path
                            activeSubjectEnvelope = null
                            viewModel.openSubject(path, name)
                        },
                        onBankSectionChange = { section ->
                            if (section != bankSection) {
                                bankSectionHistory =
                                    backStackPush(bankSectionHistory, bankSection.ordinal)
                                bankSection = section
                            }
                        }
                    )
                    val detailHostState = DetailHostState(
                        uiState = uiState,
                        downloadedSections = downloadedSections,
                        coroutineScope = coroutineScope,
                        activeSubjectEnvelope = activeSubjectEnvelope,
                        activeSubjectPath = activeSubjectPath,
                        activeYearsEnvelope = activeYearsEnvelope,
                        activeYearsPath = activeYearsPath
                    )
                    val detailHostActions = DetailHostActions(
                        onSubjectEnvelope = { path, envelope -> activeSubjectPath = path; activeSubjectEnvelope = envelope },
                        onYearsEnvelope = { activeYearsEnvelope = it },
                        onYearsPath = { activeYearsPath = it },
                        onOpenTips = { subjectName ->
                            tipsInitialSubject = subjectName
                            changeDrawerScreen("زوادة الطالب")
                        }
                    )
                    val gateDialogActions = GateDialogActions(
                        onDismissGate = {
                            gateDialogMessage = null
                            viewModel.clearGateMessage()
                        },
                        onDismissPrompt = {
                            showActivationPrompt = false
                            pendingTab = null
                            pendingDrawer = null
                        },
                        onActivated = {
                            showActivationPrompt = false
                            // M5: uniform path — activation just
                            // succeeded, so requestTab switches.
                            // Detector fix (b4.5): a drawer target
                            // re-passes the device gate too (a
                            // debugger attached during the prompt
                            // window must not open a restricted
                            // drawer screen unchecked).
                            val target = pendingTab
                            pendingTab = null
                            val drawerTarget = pendingDrawer
                            pendingDrawer = null
                            if (drawerTarget != null) {
                                openRestrictedDrawer(drawerTarget)
                            } else if (target != null) {
                                requestTab(target)
                            }
                        }
                    )
                    val backNavActions = BackNavActions(
                        onCloseDrawer = { drawerOpen = false },
                        onCloseDrawerScreen = { changeDrawerScreen(null) },
                        onGoBack = { viewModel.goBack() },
                        // 1.2.115: خطوة واحدة — قسم البنك السابق،
                        // ثم التبويب السابق، ثم الرئيسية إن كانت
                        // هي السابقة فعلاً (دخول بارد من ويدجت).
                        onGoBackSection = {
                            val bankFamily = uiState.currentTab == AppTab.BANK ||
                                uiState.currentTab == AppTab.UNIVERSITIES ||
                                uiState.currentTab == AppTab.UWORLD
                            when {
                                bankFamily && bankSectionHistory.isNotEmpty() -> {
                                    bankSection = sy.medpro.watani.ui.home.BankSection
                                        .entries[bankSectionHistory.last()]
                                    bankSectionHistory = bankSectionHistory.dropLast(1)
                                    true
                                }
                                viewModel.goBackTab() -> true
                                uiState.currentTab != AppTab.HOME -> {
                                    viewModel.resetToHomeTab()
                                    true
                                }
                                else -> false
                            }
                        },
                        onFinish = { finish() }
                    )
                    val drawerActionDeps = DrawerActionDeps(
                        applyThemeMode = applyThemeMode,
                        onCloseDrawer = { drawerOpen = false },
                        onDrawerScreenChange = { changeDrawerScreen(it) },
                        onPaymentPage = {
                            pendingTab = null
                            pendingDrawer = null
                            showActivationPrompt = true
                        },
                        openToolOrDrawer = { openToolOrDrawer(it) },
                        onClearDrawerScreens = { drawerStack = emptyList() }
                    )
                    val drawerAction: (String) -> Unit = { title ->
                        drawerTitleAction(
                            title = title,
                            state = DrawerActionState(themeMode, girlMode),
                            context = context,
                            viewModel = viewModel,
                            deps = drawerActionDeps
                        )
                    }
                    CompositionLocalProvider(LocalLayoutDirection provides sy.medpro.watani.data.AppLanguage.layoutDirection()) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            WhatsNewHost(
                                notes = whatsNew,
                                onDismiss = {
                                    whatsNew?.let { notes ->
                                        sy.medpro.watani.data.ReleaseNotesStore.markSeen(context, notes.buildCode)
                                    }
                                    whatsNew = null
                                }
                            )
                            DrawerScrimHost(drawerOpen) { drawerOpen = false }
                            // ورقة الدرج: لا تُركَّب أصلًا ما دامت مغلقة؛
                            // تنزلق من حافة البداية عند فتحها بفعل مستخدم،
                            // وسحبها نحو حافتها يغلقها.
                            DrawerHost(
                                drawerOpen = drawerOpen,
                                themeMode = themeMode,
                                girlMode = girlMode,
                                onCloseDrawer = { drawerOpen = false },
                                onDrawerAction = drawerAction,
                                downloadAll = uiState.downloadAll,
                                onDownloadAllCourseFiles = {
                                    viewModel.downloadAllCourseFiles()
                                }
                            )
                            // تنبيه الأسئلة الجديدة لملفات محمّلة
                            // سابقاً + نتيجة «تحميل الكل»: حوار
                            // واضح يبقى حتى يغلقه الطالب بنفسه.
                            CourseDownloadHost(
                                notices = uiState.courseUpdateNotices,
                                downloadAllMessage = uiState.downloadAll.message,
                                onDismissNotices = {
                                    viewModel.dismissCourseUpdateNotices()
                                },
                                onDismissMessage = {
                                    viewModel.dismissDownloadAllMessage()
                                }
                            )
                            DrawerEdgeHost(drawerOpen) { drawerOpen = true }
                            BackNavHost(
                                drawerOpen = drawerOpen,
                                drawerScreen = drawerScreen,
                                screenState = uiState.screenState,
                                currentTab = uiState.currentTab,
                                actions = backNavActions
                            )
                            // Tablet 1.2.75: the top bar is hidden
                            // on WIDE windows only (≥840 dp — in
                            // practice landscape tablets), where
                            // vertical space is precious. The rule
                            // keys on WIDTH, never on orientation:
                            // a portrait tablet keeps its top bar
                            // and a landscape phone keeps its own.
                            val hideTopBar = hideTopBarForWidth(
                                LocalConfiguration.current.screenWidthDp.dp
                            )
                            val topBarTitle = when (uiState.currentTab) {
                                AppTab.BANK -> "بنك الأسئلة"
                                AppTab.CASES -> "المريض الافتراضي"
                                AppTab.LIBRARY -> "المكتبة"
                                AppTab.FIRSTAID -> "First Aid - Med Pro"
                                AppTab.DAVIDSON -> "Davidson"
                                AppTab.WADIH -> "الواضح في طب الأطفال"
                                AppTab.LEADERBOARD -> "الصدارة"
                                AppTab.TOOLS -> "أدوات"
                                else -> "Med Pro"
                            }
                            ChromeHost(
                                state = ChromeState(
                                    girlMode = girlMode,
                                    readerFullscreen = readerFullscreen,
                                    topBarTitle = topBarTitle,
                                    hideTopBar = hideTopBar
                                ),
                                onMenuClick = { drawerOpen = true },
                                bottomBar = {
                                    BottomBarHost(
                                        state = BottomBarState(
                                            readerFullscreen = readerFullscreen,
                                            currentTab = uiState.currentTab,
                                            savedMistakesCount = vaultStats.savedMistakes.size,
                                            faDueCount = faDueCount,
                                            girlMode = girlMode
                                        ),
                                        onSelectTab = { tab ->
                                            if (requestTab(tab)) drawerStack = emptyList()
                                        }
                                    )
                                }
                            ) {
                                    DrawerTransitionHost(drawerScreen) { activeDrawer ->
                                        if (activeDrawer != null) {
                                            DrawerScreensHost(
                                                title = activeDrawer,
                                                viewModel = viewModel,
                                                state = drawerScreensState,
                                                actions = drawerScreensActions
                                            )
                                        } else {
                                            // Light motion (Nov 2026, doctor's combined
                                            // build): detail screens (Home → subject →
                                            // quiz, university subjects, case player)
                                            // cross-fade with the same gentle spec the
                                            // drawer screens already use (fade 200ms +
                                            // 1/8 vertical slide) — no new durations,
                                            // no splash-video involvement, and tab
                                            // switches keep their own existing fade.
                                            ScreenTransitionHost(girlMode, uiState.screenState) { screen ->
                                                when (screen) {
                                                is ScreenState.Home -> {
                                                    TabTransitionHost(girlMode, uiState.currentTab) { tab ->
                                                        TabContentHost(tab, viewModel, tabHostState, tabHostActions, tabHostCallbacks)
                                                    }
                                                }
                                                else -> DetailScreensHost(screen, viewModel, detailHostState, detailHostActions)
                                                }
                                            }
                                        }
                                    }
                            }
                            EyeProtectionAppHost()
                            sy.medpro.watani.ui.library.ExternalPdfHost(onReaderFullscreenChange = { readerFullscreen = it })
                            SensorSystemHost(isSensorStudyActive(
                                drawerOpen, uiState.screenState !is ScreenState.Home,
                                uiState.currentTab != AppTab.HOME &&
                                    uiState.currentTab != AppTab.LEADERBOARD,
                                drawerScreen, drawerStandaloneItems + drawerGroups.first().second))
                        }
                    }
                    GateDialogHost(gateDialogMessage ?: uiState.gateMessage, gateDialogActions)
                    ActivationPromptHost(showActivationPrompt, gateDialogActions)
                }
            }
        }
    }
}
