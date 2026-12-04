package sy.medpro.watani

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.content.Context
import android.content.res.Configuration
import android.net.ConnectivityManager
import android.net.Network
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.LocalFlorist
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.NoteAlt
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import sy.medpro.watani.data.ClinicalCaseDto
import sy.medpro.watani.data.SubjectEnvelope
import sy.medpro.watani.ui.SlimMainBar
import sy.medpro.watani.ui.activation.ActivationPromptDialog
import sy.medpro.watani.ui.welcome.BrandIntroScreen
import sy.medpro.watani.ui.cases.CasePlayerScreen
import sy.medpro.watani.ui.cases.CasesScreen
import sy.medpro.watani.ui.cases.GermanCasesScreen
import sy.medpro.watani.ui.clinical.BedsideClinicalTab
import sy.medpro.watani.ui.drawer.ActivationScreen
import sy.medpro.watani.ui.drawer.BadgesScreen
import sy.medpro.watani.ui.drawer.ContactScreen
import sy.medpro.watani.ui.drawer.DailyChallengeScreen
import sy.medpro.watani.ui.drawer.DrawerScreenScaffold
import sy.medpro.watani.ui.drawer.ExamSimulationScreen
import sy.medpro.watani.ui.drawer.FavoritesScreen
import sy.medpro.watani.ui.drawer.FlashcardsReviewScreen
import sy.medpro.watani.ui.drawer.FocusTimerScreen
import sy.medpro.watani.ui.drawer.HeartAuscultationScreen
import sy.medpro.watani.ui.drawer.LabsAndAbgScreen
import sy.medpro.watani.ui.drawer.MedicalCalculatorsScreen
import sy.medpro.watani.ui.drawer.MyNotesScreen
import sy.medpro.watani.ui.drawer.PrivacyPolicyScreen
import sy.medpro.watani.ui.drawer.ProfileScreen
import sy.medpro.watani.ui.drawer.StudyGuideScreen
import sy.medpro.watani.ui.drawer.TelegramLinkScreen
import sy.medpro.watani.ui.drawer.WeakPointsScreen
import sy.medpro.watani.ui.drawer.WrongAnswersScreen
import sy.medpro.watani.ui.ecg.EcgCourseScreen
import sy.medpro.watani.ui.home.HomeDashboardScreen
import sy.medpro.watani.ui.home.HomeScreen
import sy.medpro.watani.ui.home.SupportScreen
import sy.medpro.watani.ui.home.TopicSelectionScreen
import sy.medpro.watani.ui.home.UniversitySubjectsScreen
import sy.medpro.watani.ui.leaderboard.LeaderboardScreen
import sy.medpro.watani.ui.logbook.LogbookScreen
import sy.medpro.watani.ui.tips.TipsRootScreen
import sy.medpro.watani.ui.mistakes.MistakesBankScreen
import sy.medpro.watani.ui.ddx.DdxTrainerScreen
import sy.medpro.watani.ui.dosing.DosingDrillsScreen
import sy.medpro.watani.ui.reverse.ReverseTrainerScreen
import sy.medpro.watani.ui.library.LibraryScreen
import sy.medpro.watani.ui.offline.EponymsAtlasScreen
import sy.medpro.watani.ui.offline.SmartStudyPlannerScreen
import sy.medpro.watani.ui.tools.ToolsScreen
import sy.medpro.watani.ui.quiz.QuizScreen
import sy.medpro.watani.ui.quiz.UworldLangToggle
import sy.medpro.watani.ui.reference.ClinicalAlgorithmsScreen
import sy.medpro.watani.ui.reference.FirstLineDrugsScreen
import sy.medpro.watani.ui.osce.OsceStationsScreen
import sy.medpro.watani.ui.features.EmergencyRoomScreen
import sy.medpro.watani.ui.features.NightShiftSimulatorScreen
import sy.medpro.watani.ui.theme.GoldAccent
import androidx.compose.material3.ExperimentalMaterial3Api
import sy.medpro.watani.ui.theme.MaroonDeep
import sy.medpro.watani.ui.library.LibColors
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.WataniTheme
import sy.medpro.watani.ui.theme.GirlAccent
import sy.medpro.watani.ui.theme.GirlBarGlass
import sy.medpro.watani.ui.theme.GirlMotion
import sy.medpro.watani.ui.theme.GirlPetalDeep
import sy.medpro.watani.ui.theme.GirlRoseDeep
import sy.medpro.watani.ui.theme.GirlSurfaceVariant
import sy.medpro.watani.ui.theme.GirlTabInactive
import sy.medpro.watani.ui.theme.RoseSprig
import sy.medpro.watani.ui.theme.RoseSprigCornerSize
import sy.medpro.watani.ui.theme.SPRIG_CORNER_ALPHA
import sy.medpro.watani.ui.theme.SPRIG_MINI_ALPHA
import sy.medpro.watani.ui.theme.RoseSprigMiniSize
import sy.medpro.watani.ui.theme.SmallRose
import sy.medpro.watani.ui.theme.ThemeMode
import sy.medpro.watani.ui.theme.girlBackgroundBrush
import sy.medpro.watani.ui.theme.storedValue
import sy.medpro.watani.ui.theme.themeModeFromStored
import sy.medpro.watani.ui.viewmodel.AppTab
import sy.medpro.watani.ui.viewmodel.MainViewModel
import sy.medpro.watani.ui.viewmodel.ScreenState

/** Bottom-bar badge counts render verbatim up to this cap, then as "99+". */
private const val BADGE_COUNT_CAP = 99

/** 1.2.70 S4: non-critical post-entry network trips (FCM token
 * upload, referral fetch) wait this long after entry so they never
 * compete with the student's first interaction. */
private const val DEFERRED_POST_ENTRY_MS = 4_000L

@OptIn(ExperimentalMaterial3Api::class)
// Catch convention (docs/CATCH_CONVENTION.md §1.1): documented keep — see CLUSTER2 disposition plan. S8/T16:
// due-count derivation fails closed to 0 (badge hidden, recomputed on change) and the drawer logo is decorative (S1
// pattern).
@Suppress("SwallowedException", "TooGenericExceptionCaught")
class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    // Offline-activation fix: connectivity callback (registered in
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

    // Progress-sync flush on backgrounding (build 1.2.15): leaving the
    // app ends the study session, so attempt a flush here too (this is
    // the only trigger that also fires when the user leaves from a
    // non-quiz screen). The batching gate inside WataniGatewaySync
    // makes the attempt a local-only no-op unless progress changed
    // and the minimum interval since the last actual sync has passed,
    // so extra firings (sign-in activity on top, config recreation)
    // cost nothing. If the process is killed before the flush lands,
    // nothing is lost: the vault on disk is the source of truth and
    // the gate fingerprint keeps mismatching until an eligible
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
        // 1.2.70 S-BAR — pre-first-frame seasonal bars. The
        // launch window (Theme.MyApplication) is maroon and, on
        // Android 15+, window.statusBarColor is ignored in
        // favour of what is drawn behind the bar — so the FIRST
        // composed frame must already be the entry's cream.
        // SeasonalPackStore.appearance() is synchronous by
        // contract (stored pack in SharedPreferences + an
        // on-disk File.exists/length check only — no network,
        // no download, no waiting; verified in
        // SeasonalPackStore/SeasonalAssetCache), so resolving
        // it here costs no startup time. When an entry is in
        // force: claim the bars for the entry (WataniTheme's
        // SideEffect then never writes its maroon — see
        // SeasonalStatusBarOverride) and paint both bars the
        // pack cream with dark icons, right now, before
        // setContent. BrandIntroScreen remains the restore
        // point: it restores the previous bar state as it
        // leaves, after which the theme reclaims ownership.
        // No entry in force: this block writes NOTHING and the
        // startup path is byte-for-byte the old one. (The
        // RootBlock path above returns before this point and
        // is untouched.)
        try {
            val seasonalNow = sy.medpro.watani.data.SeasonalPackStore.appearance(this)
            if (seasonalNow is sy.medpro.watani.data.SeasonalAppearance.Active) {
                sy.medpro.watani.ui.theme.SeasonalStatusBarOverride.setClaimed(true)
                val creamArgb = sy.medpro.watani.ui.theme.SeasonalCream.toArgb()
                @Suppress("DEPRECATION")
                window.statusBarColor = creamArgb
                @Suppress("DEPRECATION")
                window.navigationBarColor = creamArgb
                val barController = androidx.core.view.WindowCompat
                    .getInsetsController(window, window.decorView)
                barController.isAppearanceLightStatusBars = true
                barController.isAppearanceLightNavigationBars = true
                // 1.2.71 item C: the WINDOW background too. Before
                // the first frame the window shows the launch
                // theme's background (maroon + logo tile); with an
                // entry in force that maroon phase is exactly the
                // «red interface» the doctor photographed flashing
                // before the cream entry. Repainting the window
                // background cream here — before setContent — makes
                // the entry own every frame the app itself draws.
                // No entry in force: nothing is written and the
                // launch background stays as shipped.
                window.setBackgroundDrawable(
                    android.graphics.drawable.ColorDrawable(creamArgb)
                )
            }
        } catch (_: Exception) { }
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
            // Appearance mode (1.2.66): light / dark / «Girl». The
            // stored «theme_mode» wins; the legacy «dark» boolean is
            // the fallback and is kept in sync on every change (the
            // home-screen widget reads it too). Switching is instant
            // and fully reversible from the drawer's picker — the
            // mode is an appearance layer only.
            var themeMode by remember {
                mutableStateOf(
                    themeModeFromStored(
                        prefs.getString("theme_mode", null),
                        prefs.getBoolean("dark", false)
                    )
                )
            }
            DisposableEffect(prefs) {
                val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { sharedPreferences, key ->
                    if (key == "dark" || key == "theme_mode") {
                        themeMode = themeModeFromStored(
                            sharedPreferences.getString("theme_mode", null),
                            sharedPreferences.getBoolean("dark", false)
                        )
                    }
                }
                prefs.registerOnSharedPreferenceChangeListener(listener)
                onDispose {
                    prefs.unregisterOnSharedPreferenceChangeListener(listener)
                }
            }
            val applyThemeMode: (ThemeMode) -> Unit = { mode ->
                prefs.edit()
                    .putString("theme_mode", mode.storedValue())
                    .putBoolean("dark", mode == ThemeMode.DARK)
                    .apply()
            }
            val girlMode = themeMode == ThemeMode.GIRL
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
                var updateRequired by remember {
                    mutableStateOf(sy.medpro.watani.data.AppVersionGate.isUpdateRequired(context))
                }
                LaunchedEffect(Unit) {
                    try {
                        updateRequired = sy.medpro.watani.data.AppVersionGate.refreshFromServer(context)
                    } catch (_: Exception) { }
                }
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

                // Gateway revocation event (M3): any repository fetch that
                // gets 401/403 clears + wipes and emits here; the prompt
                // opens even when the user is deep in a restricted screen.
                LaunchedEffect(Unit) {
                    sy.medpro.watani.data.WorkerActivationApi.activationLostEvents.collect {
                        viewModel.refreshDownloadedSections()
                        showActivationPrompt = true
                    }
                }

                // Quiz-entry activation request (M4/M8): a restricted
                // quiz tapped without a live activation opens the prompt
                // instead of the quiz (see MainViewModel.openTopicQuiz).
                LaunchedEffect(Unit) {
                    viewModel.activationPromptRequests.collect {
                        showActivationPrompt = true
                    }
                }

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
                fun requestTab(tab: AppTab): Boolean {
                    // Build 1.2.53 — section switches (the doctor's
                    // «مرونة» order): the tab's section state from
                    // the admin panel (SectionSwitchStore, defaults
                    // == the pre-1.2.53 behaviour) decides FIRST:
                    // LOCKED refuses everyone with the lock message,
                    // ACTIVATED routes a non-activated student to
                    // the activation prompt, OPEN lets the tap
                    // through. The device-integrity and lease checks
                    // below are security checks, independent of the
                    // switches, and keep applying to the two
                    // fully-restricted tabs exactly as before.
                    val sectionKey = when (tab) {
                        AppTab.BANK, AppTab.UNIVERSITIES -> sy.medpro.watani.data.SectionKey.BANKS
                        AppTab.CASES -> sy.medpro.watani.data.SectionKey.CASES
                        AppTab.FIRSTAID -> sy.medpro.watani.data.SectionKey.FIRSTAID
                        AppTab.DAVIDSON -> sy.medpro.watani.data.SectionKey.DAVIDSON
                        AppTab.UWORLD -> sy.medpro.watani.data.SectionKey.UWORLD
                        AppTab.LIBRARY -> sy.medpro.watani.data.SectionKey.LIBRARY
                        else -> null
                    }
                    val isActivated = sy.medpro.watani.data.WorkerActivationApi.isActivated(context)
                    // Build 1.2.56 — Davidson is owner-aware: while
                    // its switch is HIDDEN only the owner's account
                    // may enter, and everyone else is refused
                    // SILENTLY (the section does not exist for them
                    // — no lock message, no prompt). In any other
                    // state the usual three-state decision applies
                    // to everyone, the owner included.
                    if (tab == AppTab.DAVIDSON) {
                        val davDecision = sy.medpro.watani.data.DavidsonAccess.gateDecision(context, isActivated)
                        if (davDecision == sy.medpro.watani.data.SectionSwitches.EntryDecision.LOCKED) {
                            if (!sy.medpro.watani.data.DavidsonAccess.isHiddenNow(context)) {
                                gateDialogMessage = sy.medpro.watani.data.SectionSwitches.LOCKED_MESSAGE
                            }
                            return false
                        }
                        if (davDecision == sy.medpro.watani.data.SectionSwitches.EntryDecision.NEEDS_ACTIVATION) {
                            pendingTab = tab
                            showActivationPrompt = true
                            return false
                        }
                    } else if (sectionKey != null) {
                        when (sy.medpro.watani.data.SectionSwitchStore.decision(context, sectionKey, isActivated)) {
                            sy.medpro.watani.data.SectionSwitches.EntryDecision.LOCKED -> {
                                gateDialogMessage = sy.medpro.watani.data.SectionSwitches.LOCKED_MESSAGE
                                return false
                            }
                            sy.medpro.watani.data.SectionSwitches.EntryDecision.NEEDS_ACTIVATION -> {
                                pendingTab = tab
                                showActivationPrompt = true
                                return false
                            }
                            sy.medpro.watani.data.SectionSwitches.EntryDecision.ALLOW -> Unit
                        }
                    }
                    val restricted = tab == AppTab.UWORLD || tab == AppTab.LIBRARY
                    if (restricted) {
                        val gate = sy.medpro.watani.ui.security.RestrictedContentGate.check(context)
                        if (!gate.allowed) {
                            gateDialogMessage = gate.userMessage
                            return false
                        }
                    }
                    // Explicit tab entries preset the bank section
                    // (1.2.22 hoisting): a UNIVERSITIES/UWORLD entry
                    // opens the bank on that section; any other entry
                    // keeps the section the student left it on.
                    when (tab) {
                        AppTab.UNIVERSITIES -> bankSection = sy.medpro.watani.ui.home.BankSection.UNIVERSITIES
                        AppTab.UWORLD -> bankSection = sy.medpro.watani.ui.home.BankSection.UWORLD
                        else -> Unit
                    }
                    viewModel.setTab(tab)
                    return true
                }

                if (updateRequired) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        sy.medpro.watani.ui.security.UpdateRequiredScreen()
                    }
                } else if (showSplash) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        BrandIntroScreen(onDone = { showSplash = false })
                    }
                } else if (currentUser == null) {
                    // Sign-in gate (doctor's order, build 1.2.3): opening
                    // the app requires a Google session — no anonymous
                    // browsing anymore. The check is the LOCALLY
                    // persisted Firebase session only: a saved session
                    // never locks and never needs the network at open
                    // (this branch is simply not taken), Firebase
                    // re-verifies silently when the network is available,
                    // and after sign-in the free sections are open at
                    // once while the paid ones keep the activation gate
                    // below, completely unchanged.
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        sy.medpro.watani.ui.auth.SignInGate(
                            onSignedIn = { currentUser = FirebaseAuth.getInstance().currentUser }
                        )
                    }
                } else if (!nameGatePassed &&
                    !sy.medpro.watani.data.ProfileNameStore.isNamePromptDone(context, currentUser?.uid) &&
                    sy.medpro.watani.data.ProfileNameStore.savedName(context, currentUser?.uid) == null
                ) {
                    // One-time name ask (build 1.2.5): an already
                    // signed-in account that has no saved display name
                    // yet sees the same gate card once — name only, no
                    // Google step, no network, and continuing with an
                    // empty field is allowed (the Google displayName is
                    // stored as fallback). The prompt-done flag is set
                    // by the gate itself, so it never reappears; daily
                    // offline entry afterwards is the plain else branch.
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        sy.medpro.watani.ui.auth.SignInGate(
                            existingUser = currentUser,
                            onSignedIn = { nameGatePassed = true }
                        )
                    }
                } else {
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
                    LaunchedEffect(currentUser) {
                        val user = currentUser
                        if (user != null) {
                            kotlinx.coroutines.coroutineScope {
                                val restore = async {
                                    // Activation restore (Nov 2026):
                                    // one silent attempt at this
                                    // sign-in moment only, and only
                                    // when the account has no local
                                    // activation. Success stores the
                                    // activation (the code prompt
                                    // simply never appears); rejection
                                    // changes nothing — manual code
                                    // entry stays as it was. Daily
                                    // entry never depends on the
                                    // network: this effect is the
                                    // sign-in moment, which needs
                                    // network anyway.
                                    if (!sy.medpro.watani.data.WorkerActivationApi.isActivated(contextForSync)) {
                                        try {
                                            sy.medpro.watani.data.WorkerActivationApi.tryRestoreActivation(contextForSync, user)
                                        } catch (_: Exception) { }
                                    }
                                }
                                val syncUser = async {
                                    try {
                                        sy.medpro.watani.data.WataniGatewaySync.ensureAndSyncUser(contextForSync, user)
                                    } catch (_: Exception) { }
                                }
                                val revocation = async {
                                    // Offline-activation fix (Nov 2026,
                                    // doctor's order): once per sign-in
                                    // / cold start, when the account is
                                    // activated AND the device is
                                    // online, verify with the Worker
                                    // whether the activation was
                                    // cancelled. Offline the check is
                                    // skipped entirely inside
                                    // checkRevocationIfOnline — the
                                    // local activation keeps working.
                                    try { sy.medpro.watani.data.WorkerActivationApi.checkRevocationIfOnline(contextForSync) } catch (_: Exception) { }
                                }
                                restore.await()
                                syncUser.await()
                                revocation.await()
                            }
                        }
                    }
                    // 1.2.70 S4 (deferred): FCM token upload — not
                    // needed for the first interaction; fires a few
                    // seconds after entry instead of inside the
                    // sign-in chain (deduped inside; best-effort).
                    LaunchedEffect(currentUser) {
                        if (currentUser != null) {
                            kotlinx.coroutines.delay(DEFERRED_POST_ENTRY_MS)
                            try { sy.medpro.watani.data.WorkerActivationApi.uploadFcmToken(contextForSync) } catch (_: Exception) { }
                        }
                    }
                    // رمز الإحالة (1.2.54): مطالبة لمرة واحدة لكل
                    // حساب عند أول دخول على بناء فيه الميزة، وفقط
                    // إن قالت البوابة إن الحساب ما زال يستطيع إدخال
                    // رمز (جديد وبلا إسناد). أي إغلاق — تسجيل أو
                    // تخطٍّ — ينهي المطالبة نهائيًا؛ الحقل الدائم
                    // يعيش بشاشة «ادعُ أصدقاءك» طوال نافذة الإدخال.
                    var referralPromptUid by remember { mutableStateOf<String?>(null) }
                    var referralClaimText by remember { mutableStateOf("") }
                    var referralClaimBusy by remember { mutableStateOf(false) }
                    var referralClaimError by remember { mutableStateOf<String?>(null) }
                    val referralPromptScope = rememberCoroutineScope()
                    LaunchedEffect(currentUser?.uid) {
                        val uid = currentUser?.uid
                        // 1.2.70 S4 (deferred): the referral fetch is
                        // a one-time, non-critical trip — it waits
                        // out the first-interaction window instead of
                        // queueing behind the sign-in chain.
                        if (uid != null) kotlinx.coroutines.delay(DEFERRED_POST_ENTRY_MS)
                        if (uid != null &&
                            !sy.medpro.watani.data.ReferralPromptStore.isDone(contextForSync, uid)
                        ) {
                            try {
                                val reply = sy.medpro.watani.data.WorkerReferralGateway().fetchMine()
                                if (reply.me?.canClaim == true && reply.me.referredByCode == null) {
                                    referralPromptUid = uid
                                }
                            } catch (_: Exception) { }
                        }
                    }
                    referralPromptUid?.let { promptUid ->
                        AlertDialog(
                            onDismissRequest = {
                                sy.medpro.watani.data.ReferralPromptStore.markDone(contextForSync, promptUid)
                                referralPromptUid = null
                            },
                            title = { Text("عندك رمز إحالة؟", fontWeight = FontWeight.Bold) },
                            text = {
                                Column {
                                    Text("إذا دعاك صديق إلى Med Pro، أدخل رمز الإحالة الخاص به — يُحتسب له عندما تُفعّل حسابك.")
                                    Spacer(Modifier.height(10.dp))
                                    OutlinedTextField(
                                        value = referralClaimText,
                                        onValueChange = { referralClaimText = it },
                                        singleLine = true,
                                        label = { Text("رمز الإحالة") },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    referralClaimError?.let { err ->
                                        Spacer(Modifier.height(6.dp))
                                        Text(err, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
                                    }
                                }
                            },
                            confirmButton = {
                                TextButton(
                                    enabled = referralClaimText.isNotBlank() && !referralClaimBusy,
                                    onClick = {
                                        referralClaimBusy = true
                                        referralClaimError = null
                                        referralPromptScope.launch {
                                            val reply = sy.medpro.watani.data.WorkerReferralGateway()
                                                .claim(referralClaimText)
                                            referralClaimBusy = false
                                            if (reply.isSuccess) {
                                                sy.medpro.watani.data.ReferralPromptStore
                                                    .markDone(contextForSync, promptUid)
                                                referralPromptUid = null
                                            } else {
                                                referralClaimError = sy.medpro.watani.data
                                                    .referralClaimErrorMessage(reply.error)
                                            }
                                        }
                                    }
                                ) { Text(if (referralClaimBusy) "جارٍ التسجيل…" else "تسجيل الرمز") }
                            },
                            dismissButton = {
                                TextButton(onClick = {
                                    sy.medpro.watani.data.ReferralPromptStore.markDone(contextForSync, promptUid)
                                    referralPromptUid = null
                                }) { Text("لاحقًا") }
                            }
                        )
                    }
                    // POST_NOTIFICATIONS (Android 13+): ask once after
                    // sign-in, never blocking activation or content —
                    // denial only means no system notifications; the
                    // in-app notification list keeps working.
                    val notificationPermissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
                    ) { }
                    LaunchedEffect(currentUser) {
                        // C8: ask for the notification permission exactly once.
                        val shouldAskNotificationPermission = currentUser != null &&
                            android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
                            androidx.core.content.ContextCompat.checkSelfPermission(
                                contextForSync, android.Manifest.permission.POST_NOTIFICATIONS
                            ) != android.content.pm.PackageManager.PERMISSION_GRANTED &&
                            !prefs.getBoolean("notif_perm_asked", false)
                        if (shouldAskNotificationPermission) {
                            prefs.edit().putBoolean("notif_perm_asked", true).apply()
                            notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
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
                    // «حسب السنوات»: the open subject's years envelope
                    // and the path it was loaded from (so a stale
                    // envelope of a previous subject is never shown).
                    var activeYearsEnvelope by remember { mutableStateOf<sy.medpro.watani.data.YearsEnvelope?>(null) }
                    var activeYearsPath by remember { mutableStateOf<String?>(null) }
                    var drawerScreen by remember { mutableStateOf<String?>(null) }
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
                    // المستحقة — يفتح «بنك أخطائي» ويبدأ جلسته تلقائيًا
                    // مرة واحدة، ويُصفَّر عند مغادرة الشاشة.
                    var mistakesAutoReview by remember { mutableStateOf(false) }
                    // «زوادة الطالب» (1.2.51): the subject the tips
                    // section opens on — set by the in-bank subject
                    // strip; null = the subjects list.
                    var tipsInitialSubject by remember { mutableStateOf<String?>(null) }

                    // Shared guarded entry for restricted drawer screens,
                    // used by drawer taps AND home shortcuts alike:
                    // device gate first, then activation; on success the
                    // screen opens, else the prompt (with a pending drawer
                    // target) or the gate message.
                    fun openRestrictedDrawer(title: String) {
                        val drawerGate = sy.medpro.watani.ui.security.RestrictedContentGate.check(context)
                        if (!drawerGate.allowed) {
                            gateDialogMessage = drawerGate.userMessage
                        } else if (!sy.medpro.watani.data.WorkerActivationApi.isActivated(context)) {
                            pendingDrawer = title
                            showActivationPrompt = true
                        } else {
                            drawerScreen = title
                        }
                    }

                    // بوابة الأدوات (1.2.54، أمر الدكتور): كل أداة تمنح
                    // عددًا من الاستخدامات المجانية (من إعدادات البوابة،
                    // افتراضي 10) ثم تصير للمفعّلين فقط. القرار محلي
                    // بالكامل (عدّاد محلي + حالة تفعيل محلية) فلا يُحرم
                    // مفعّل أوف لاين أبدًا. الأدوات المرجعية (ENTRY)
                    // يُحتسب استخدامها عند الفتح نفسه؛ أدوات الإتمام
                    // (COMPLETION) تُحتسب من شاشاتها عند الإتمام.
                    // العنوان غير المعروف كأداة يفتح كما كان دائمًا.
                    // ملاحظة مقصودة: بلاطتا «المراجعة الذكية» و«محاكاة
                    // الامتحان» كانتا مقفلتين كليًا لغير المفعّل، وصارتا
                    // ضمن بوابة الأدوات بأمر الدكتور (10 استخدامات
                    // مجانية ثم التفعيل).
                    fun openToolOrDrawer(title: String) {
                        val def = sy.medpro.watani.data.ToolGate.byTitle(title)
                        if (def == null) {
                            drawerScreen = title
                            return
                        }
                        val activated = sy.medpro.watani.data.WorkerActivationApi.isActivated(context)
                        val decision = sy.medpro.watani.data.ToolGate.decide(
                            sy.medpro.watani.data.ToolUsageStore.count(context, def.id),
                            sy.medpro.watani.data.ToolsLimitStore.current(context),
                            activated
                        )
                        if (decision.access == sy.medpro.watani.data.ToolGate.Access.LOCKED) {
                            pendingDrawer = title
                            showActivationPrompt = true
                            return
                        }
                        if (def.usageKind == sy.medpro.watani.data.ToolUsageKind.ENTRY && !activated) {
                            sy.medpro.watani.data.ToolUsageStore.recordUse(context, def.id)
                        }
                        drawerScreen = title
                    }

                    // Widget quick-action routing (build 1.2.25,
                    // doctor's explicit order): a route delivered
                    // by a widget button is consumed exactly once,
                    // here inside the signed-in UI, and opens the
                    // button's OWN screen — a drawer screen by its
                    // real title, or a main tab through requestTab
                    // with its gates intact. A route that arrives
                    // before sign-in simply waits in WidgetRouter
                    // until this UI composes.
                    val pendingWidgetRoute by sy.medpro.watani.ui.widget.WidgetRouter.pending.collectAsStateWithLifecycle()
                    LaunchedEffect(pendingWidgetRoute) {
                        val route = pendingWidgetRoute ?: return@LaunchedEffect
                        when (val destination = sy.medpro.watani.ui.widget.WidgetRouter.destinationFor(route)) {
                            is sy.medpro.watani.ui.widget.WidgetDestination.Drawer -> {
                                // Sweep fix L-5: widget routes used to assign
                                // drawerScreen directly, bypassing the gate
                                // that drawer taps and tool tiles apply. All
                                // current widget destinations are free, but a
                                // future restricted destination must not slip
                                // in ungated — apply the same check here.
                                if (sy.medpro.watani.data.ToolGate.byTitle(destination.title) != null) {
                                    openToolOrDrawer(destination.title)
                                } else {
                                    drawerScreen = destination.title
                                }
                            }
                            is sy.medpro.watani.ui.widget.WidgetDestination.Tab -> requestTab(destination.tab)
                            sy.medpro.watani.ui.widget.WidgetDestination.MistakesReview -> {
                                mistakesAutoReview = true
                                drawerScreen = "بنك أخطائي"
                            }
                            // وجهتا «زوادة اليوم» و«تابع» كانتا لويدجتَي
                            // الزجاج (1.2.51) — أُلغيتا مع إلغاء عائلة
                            // الزجاج نهائيًا (1.2.55): الموجّه المستعاد
                            // لا ينتجهما، ونقرات الويدجتات القديمة
                            // المتبقية على الأجهزة تسقط على الرئيسية.
                            sy.medpro.watani.ui.widget.WidgetDestination.Home -> Unit
                        }
                        sy.medpro.watani.ui.widget.WidgetRouter.consume()
                    }

                    // M4: on activation loss, close restricted UI state
                    // too — an open quiz keeps its questions in memory,
                    // and the wipe only deletes files. (The outer
                    // collector above opens the prompt; this one resets
                    // the screens underneath it.)
                    LaunchedEffect(Unit) {
                        sy.medpro.watani.data.WorkerActivationApi.activationLostEvents.collect {
                            drawerScreen = null
                            viewModel.navigateToHome()
                            // C9: the bank-family tabs reset to HOME on activation loss.
                            val isBankFamilyTab = uiState.currentTab == AppTab.BANK ||
                                uiState.currentTab == AppTab.UNIVERSITIES ||
                                uiState.currentTab == AppTab.UWORLD ||
                                uiState.currentTab == AppTab.LIBRARY
                            if (isBankFamilyTab) {
                                viewModel.setTab(AppTab.HOME)
                            }
                        }
                    }

                    LaunchedEffect(downloadedSections) {
                        val casesEnv = viewModel.getCasesEnvelope()
                        casesList = casesEnv?.cases ?: emptyList()
                        // Cache audit fix F7 (1.2.45): the cases list
                        // was the one surface with NO background
                        // refresh — it re-read the on-disk envelope
                        // on every registry change but never checked
                        // whether cases.json itself had been updated
                        // on the server, so new cases only appeared
                        // after an unrelated section download. Now a
                        // successful cached read fires the standard
                        // silent refresh in the background and the
                        // list reloads only when it actually changed.
                        if (casesEnv != null) {
                            launch {
                                if (viewModel.refreshSectionIfStale("cases.json")) {
                                    casesList = viewModel.getCasesEnvelope()?.cases ?: casesList
                                }
                            }
                        }
                    }

                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            // «شو الجديد» (1.2.70، A1): طبقة كاملة فوق
                            // كل المحتوى حين توجد ملاحظات غير مرئية
                            // لهذا البناء؛ الإغلاق يوسمها مرئية.
                            whatsNew?.let { notes ->
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .zIndex(Z_INDEX_LAYER_TOP)
                                        .background(MaterialTheme.colorScheme.background)
                                ) {
                                    sy.medpro.watani.ui.whatsnew.WhatsNewScreen(
                                        notes = notes,
                                        onDismiss = {
                                            sy.medpro.watani.data.ReleaseNotesStore
                                                .markSeen(context, notes.buildCode)
                                            whatsNew = null
                                        }
                                    )
                                }
                            }
                            // ستارة الدرج: مركَّبة فقط حين الفتح، وضغطها يغلق.
                            AnimatedVisibility(
                                visible = drawerOpen,
                                modifier = Modifier.zIndex(Z_INDEX_LAYER_BADGE),
                                enter = fadeIn(),
                                exit = fadeOut()
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color.Black.copy(alpha = 0.32f))
                                        .clickable { drawerOpen = false }
                                )
                            }
                            // ورقة الدرج: لا تُركَّب أصلًا ما دامت مغلقة؛
                            // تنزلق من حافة البداية عند فتحها بفعل مستخدم،
                            // وسحبها نحو حافتها يغلقها.
                            AnimatedVisibility(
                                visible = drawerOpen,
                                modifier = Modifier
                                    .zIndex(Z_INDEX_LAYER_PANEL)
                                    .align(Alignment.CenterStart),
                                enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(),
                                exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut()
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(300.dp)
                                        .fillMaxHeight()
                                        .shadow(12.dp)
                                        .background(MaterialTheme.colorScheme.surface)
                                        .pointerInput(Unit) {
                                            var sheetDrag = 0f
                                            detectHorizontalDragGestures(
                                                onDragStart = { sheetDrag = 0f },
                                                onDragEnd = {
                                                    if (sheetDrag > 96.dp.toPx()) drawerOpen = false
                                                },
                                                onDragCancel = { sheetDrag = 0f },
                                                onHorizontalDrag = { _, dragAmount -> sheetDrag += dragAmount }
                                            )
                                        }
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(MaterialTheme.colorScheme.surface)
                                            .padding(16.dp)
                                    ) {
                                        // Premium drawer header: a maroon
                                        // gradient band (primary -> deep)
                                        // carrying the logo + slogan as
                                        // before — same content, new skin.
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(
                                                    Brush.verticalGradient(
                                                        listOf(MaroonPrimary, MaroonDeep)
                                                    )
                                                )
                                                .padding(horizontal = 12.dp, vertical = 12.dp)
                                        ) {
                                            // شعار المنصة الرسمي مكان أيقونة الشنطة
                                            // (أمر الدكتور، بناء 1.2.17): أيقونة
                                            // التطبيق نفسها (M أبيض وذهبي على
                                            // عنابي) مرسّمة بنفس نمط SignInGate
                                            // المثبت — بلا رسم بديل.
                                            val drawerLogoBitmap = remember(context) {
                                                try {
                                                    val drawable = context.packageManager.getApplicationIcon(context.packageName)
                                                    val bmp = android.graphics.Bitmap.createBitmap(
                                                        ICON_RASTER_SIZE_PX, ICON_RASTER_SIZE_PX, android.graphics.Bitmap.Config.ARGB_8888
                                                    )
                                                    val canvas = android.graphics.Canvas(bmp)
                                                    drawable.setBounds(0, 0, ICON_RASTER_SIZE_PX, ICON_RASTER_SIZE_PX)
                                                    drawable.draw(canvas)
                                                    bmp.asImageBitmap()
                                                } catch (e: Exception) {
                                                    null
                                                }
                                            }
                                            if (drawerLogoBitmap != null) {
                                                Image(
                                                    bitmap = drawerLogoBitmap,
                                                    contentDescription = "شعار Med Pro",
                                                    modifier = Modifier
                                                        .size(40.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                )
                                            } else {
                                                Icon(
                                                    Icons.Default.MedicalServices,
                                                    contentDescription = null,
                                                    tint = GoldAccent,
                                                    modifier = Modifier.size(36.dp)
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Column {
                                                Text(
                                                    "Med Pro",
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 18.sp,
                                                    color = Color.White
                                                )
                                            }
                                        }
                                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                                        // تجميع 28 أكتوبر 2026 (بأمر الدكتور): كل فكرة واحدة تحت
                                        // تبويب واحد — القلب والإصغاء، المختبرات وغازات الدم،
                                        // المراجعة الذكية، والتواصل — بلا حذف أي محتوى.
                                        // Premium grouping: the SAME 24
                                        // items with the SAME titles and
                                        // destinations, presented under
                                        // small gold group headers
                                        // (study / tools / account &
                                        // support) instead of one flat
                                        // list. No item added, removed,
                                        // renamed or re-routed.
                                        val drawerGroups = listOf(
                                            "الدراسة" to listOf(
                                                "المراجعة الذكية Anki",
                                                "دليل الدراسة",
                                                "سجل أخطائي والاختبارات",
                                                "المريض الافتراضي",
                                                "نقاط الضعف",
                                                "مؤقت التركيز",
                                                "الإنجازات والأوسمة",
                                                "المفضلة",
                                                "ملاحظاتي",
                                                "سجلّ حالاتي",
                                                "زوادة الطالب",
                                                "محطات OSCE",
                                                "القلب والإصغاء",
                                                "غرفة الطوارئ",
                                                "المختبرات وغازات الدم"
                                            ),
                                            "الأدوات" to listOf(
                                                "مركز الإعلانات",
                                                "الإشعارات والتذكير",
                                                "إعدادات الويدجت",
                                                "الوضع الليلي",
                                                "Girl"
                                            ),
                                            "الحساب والدعم" to listOf(
                                                "الملف الشخصي",
                                                "ربط التليجرام",
                                                "الاشتراك وتفعيل الحساب",
                                                "ادعُ أصدقاءك",
                                                "التواصل",
                                                "سياسة الخصوصية والشروط",
                                                "تسجيل الخروج"
                                            )
                                        )
                                        var drawerQuery by remember { mutableStateOf("") }
                                        var expandedGroup by remember { mutableStateOf<String?>("الدراسة") }
                                        OutlinedTextField(
                                            value = drawerQuery,
                                            onValueChange = { drawerQuery = it },
                                            singleLine = true,
                                            placeholder = { Text("ابحث في الأقسام…", fontSize = 13.sp) },
                                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = brandInk()) },
                                            trailingIcon = if (drawerQuery.isNotEmpty()) {
                                                { IconButton(onClick = { drawerQuery = "" }) { Icon(Icons.Default.Close, contentDescription = "مسح البحث") } }
                                            } else null,
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                                        )
                                        val drawerDestination: @Composable (String) -> Unit = { title ->
                                                // Direction-2 drawer icons (Nov 2026):
                                                // every drawer title has a custom
                                                // drawing; the vector below remains
                                                // only as a fallback for unmapped titles.
                                                val drawerIconRes = sy.medpro.watani.ui.DrawerIcons.forTitle(title)
                                                val icon = when (title) {
                                                    "الملف الشخصي" -> Icons.Default.Person
                                                    "ربط التليجرام" -> Icons.Default.Send
                                                    "ادعُ أصدقاءك" -> Icons.Default.GroupAdd
                                                    "الاشتراك وتفعيل الحساب" -> Icons.Default.VpnKey
                                                    "المراجعة الذكية Anki" -> Icons.Default.Style
                                                    "دليل الدراسة" -> Icons.Default.Book
                                                    "سجل أخطائي والاختبارات" -> Icons.Default.History
                                                    "المريض الافتراضي" -> Icons.Default.LocalHospital
                                                    "نقاط الضعف" -> Icons.Default.Assessment
                                                    "مؤقت التركيز" -> Icons.Default.Timer
                                                    "الإنجازات والأوسمة" -> Icons.Default.WorkspacePremium
                                                    "المفضلة" -> Icons.Default.Favorite
                                                    "ملاحظاتي" -> Icons.Default.NoteAlt
                                                    "سجلّ حالاتي" -> Icons.Default.Assignment
                                                    "زوادة الطالب" -> Icons.Default.Lightbulb
                                                    "مركز الإعلانات" -> Icons.Default.Campaign
                                                    "الإشعارات والتذكير" -> Icons.Default.Notifications
                                                    "إعدادات الويدجت" -> Icons.Default.Widgets
                                                    "الوضع الليلي" -> Icons.Default.DarkMode
                                                    "Girl" -> Icons.Default.LocalFlorist
                                                    "التواصل" -> Icons.Default.SupportAgent
                                                    "محطات OSCE" -> Icons.Default.MedicalServices
                                                    "القلب والإصغاء" -> Icons.Default.MonitorHeart
                                                    "غرفة الطوارئ" -> Icons.Default.LocalHospital
                                                    "المختبرات وغازات الدم" -> Icons.Default.Science
                                                    "سياسة الخصوصية والشروط" -> Icons.Default.Policy
                                                    else -> Icons.Default.Logout
                                                }
                                                NavigationDrawerItem(
                                                    icon = {
                                                        if (title == "Girl") {
                                                            // The mode's symbol
                                                            // (doctor's order): a
                                                            // drawn pink rose —
                                                            // never a stock icon.
                                                            SmallRose(Modifier.size(26.dp))
                                                        } else if (drawerIconRes != null) {
                                                            Image(
                                                                painter = painterResource(drawerIconRes),
                                                                contentDescription = null,
                                                                modifier = Modifier.size(26.dp)
                                                            )
                                                        } else {
                                                            Icon(icon, contentDescription = null, tint = brandInk())
                                                        }
                                                    },
                                                    label = { Text(title, fontWeight = FontWeight.Medium, fontSize = 13.sp) },
                                                    selected = false,
                                                    badge = when (title) {
                                                        "الوضع الليلي" -> {
                                                            {
                                                                Switch(
                                                                    checked = themeMode == ThemeMode.DARK,
                                                                    onCheckedChange = {
                                                                        applyThemeMode(if (it) ThemeMode.DARK else ThemeMode.LIGHT)
                                                                    },
                                                                    colors = SwitchDefaults.colors(checkedThumbColor = MaterialTheme.colorScheme.primary)
                                                                )
                                                            }
                                                        }
                                                        "Girl" -> {
                                                            {
                                                                Switch(
                                                                    checked = girlMode,
                                                                    onCheckedChange = {
                                                                        applyThemeMode(if (it) ThemeMode.GIRL else ThemeMode.LIGHT)
                                                                    },
                                                                    colors = SwitchDefaults.colors(checkedThumbColor = GirlAccent)
                                                                )
                                                            }
                                                        }
                                                        else -> null
                                                    },
                                                    onClick = {
                                                        if (title == "الوضع الليلي") {
                                                            // تبديل مباشر للوضع الليلي (بأمر الدكتور، نوفمبر 2026):
                                                            // يحل محل شاشة «إعدادات وسجل الإشعارات» التي لم يكن
                                                            // فيها سوى هذا المفتاح. الدرج يبقى مفتوحًا ليرى
                                                            // الطالب أثر التبديل فورًا، ومستمع التفضيلات أعلاه
                                                            // يطبّق السمة مباشرة.
                                                            applyThemeMode(
                                                                if (themeMode == ThemeMode.DARK) ThemeMode.LIGHT else ThemeMode.DARK
                                                            )
                                                        } else if (title == "Girl") {
                                                            // وضع «Girl» (1.2.66): طبقة مظهر
                                                            // وردية — تبديل فوري وقابل للعكس من
                                                            // نفس المنتقي، والدرج يبقى مفتوحًا
                                                            // لترى الطالبة التغيّر على التطبيق كله.
                                                            applyThemeMode(if (girlMode) ThemeMode.LIGHT else ThemeMode.GIRL)
                                                        } else {
                                                            drawerOpen = false
                                                            if (title == "تسجيل الخروج") {
                                                                // AuthStateListener above refreshes currentUser;
                                                                // since build 1.2.3 (doctor's order) signing
                                                                // out returns the app to the Google sign-in
                                                                // gate at entry — there is no signed-out
                                                                // browsing anymore.
                                                                // Activation is NOT cleared here (Nov 2026
                                                                // fix): it is stored per account, so signing
                                                                // back in with the same account keeps it,
                                                                // while a different account finds no token
                                                                // and must activate itself. The old M2 wipe
                                                                // made every sign-out lose the activation.
                                                                FirebaseAuth.getInstance().signOut()
                                                                viewModel.refreshDownloadedSections()
                                                            } else if (title == "المريض الافتراضي") {
                                                                drawerScreen = null
                                                                viewModel.setTab(AppTab.CASES)
                                                            } else if (title == "الاشتراك وتفعيل الحساب") {
                                                                // 1.2.71 paywall package
                                                                // (the doctor's order): the
                                                                // drawer's activation entry
                                                                // opens the payment page —
                                                                // the Library model — for a
                                                                // student who is not
                                                                // activated yet; the account
                                                                // screen stays for an
                                                                // activated student (status
                                                                // + remove-activation live
                                                                // there). Policy:
                                                                // ActivationEntryPolicy.
                                                                when (
                                                                    sy.medpro.watani.data.ActivationEntryPolicy.target(
                                                                        sy.medpro.watani.data.WorkerActivationApi.isActivated(context)
                                                                    )
                                                                ) {
                                                                    sy.medpro.watani.data.ActivationEntryTarget.PAYMENT_PAGE -> {
                                                                        pendingTab = null
                                                                        pendingDrawer = null
                                                                        showActivationPrompt = true
                                                                    }
                                                                    sy.medpro.watani.data.ActivationEntryTarget.ACCOUNT_SCREEN ->
                                                                        drawerScreen = title
                                                                }
                                                            } else if (title == "المراجعة الذكية Anki") {
                                                                // 1.2.54: the smart review is a
                                                                // gated TOOL now (10 free
                                                                // sessions, then activation —
                                                                // the doctor's tools gate),
                                                                // decided by the same helper
                                                                // as the tool tiles.
                                                                openToolOrDrawer(title)
                                                            } else if (sy.medpro.watani.data.ToolGate.byTitle(title) != null) {
                                                                openToolOrDrawer(title)
                                                            } else {
                                                                drawerScreen = title
                                                            }
                                                        }
                                                    }
                                                )
                                        }
                                        LazyColumn(
                                            verticalArrangement = Arrangement.spacedBy(2.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            if (drawerQuery.isNotEmpty()) {
                                                val matches = drawerGroups.flatMap { it.second }
                                                    .filter { it.contains(drawerQuery.trim()) }
                                                if (matches.isEmpty()) {
                                                    item {
                                                        Text(
                                                            "لا توجد وجهة مطابقة لبحثك",
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            fontSize = 13.sp,
                                                            modifier = Modifier.padding(12.dp)
                                                        )
                                                    }
                                                } else {
                                                    items(matches) { title -> drawerDestination(title) }
                                                }
                                            } else {
                                                drawerGroups.forEach { (groupTitle, groupItems) ->
                                                    item {
                                                        val expanded = expandedGroup == groupTitle
                                                        val chevronRotation by animateFloatAsState(
                                                            targetValue = if (expanded) 180f else 0f,
                                                            label = "drawerGroupChevron"
                                                        )
                                                        Row(
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .clip(RoundedCornerShape(10.dp))
                                                                .clickable {
                                                                    expandedGroup = if (expanded) null else groupTitle
                                                                }
                                                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                                        ) {
                                                            Text(
                                                                groupTitle,
                                                                color = GoldAccent,
                                                                fontWeight = FontWeight.Bold,
                                                                fontSize = 12.5.sp
                                                            )
                                                            Spacer(modifier = Modifier.width(6.dp))
                                                            Text(
                                                                "(${groupItems.size})",
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                fontSize = 11.sp
                                                            )
                                                            Spacer(modifier = Modifier.weight(1f))
                                                            Icon(
                                                                Icons.Default.ExpandMore,
                                                                contentDescription = null,
                                                                modifier = Modifier.rotate(chevronRotation)
                                                            )
                                                        }
                                                    }
                                                    if (expandedGroup == groupTitle) {
                                                        items(groupItems) { title -> drawerDestination(title) }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            // شريط حافة البداية (24dp): سحب نحو الداخل
                            // يفتح الدرج — إيماءة الحافة المطلوبة في الوضع
                            // الأفقي حيث لا شريط علوي ولا زر قائمة. لا
                            // يُركَّب والدرج مفتوح (الستارة/الورقة أولى باللمس).
                            if (!drawerOpen) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.CenterStart)
                                        .fillMaxHeight()
                                        .width(24.dp)
                                        .zIndex(Z_INDEX_LAYER_CARD)
                                        .pointerInput(Unit) {
                                            var edgeDrag = 0f
                                            detectHorizontalDragGestures(
                                                onDragStart = { edgeDrag = 0f },
                                                onDragEnd = {
                                                    if (edgeDrag < -56.dp.toPx()) drawerOpen = true
                                                },
                                                onDragCancel = { edgeDrag = 0f },
                                                onHorizontalDrag = { _, dragAmount -> edgeDrag += dragAmount }
                                            )
                                        }
                                )
                            }

                            // Back navigation + exit confirmation: the app
                            // used to have NO back handling at all, so the
                            // system back button finished the activity from
                            // anywhere — mid-quiz, mid-drawer-screen — and
                            // the app "exited randomly". Chain: close the
                            // drawer, close the drawer screen, leave the
                            // detail screen, go to Home, and only at Home
                            // ask "هل تريد تأكيد الخروج من التطبيق؟".
                            var showExitConfirm by remember { mutableStateOf(false) }
                            androidx.activity.compose.BackHandler {
                                when {
                                    // درج مفتوح: الرجوع يغلقه أولًا، ولا
                                    // يسقط أبدًا إلى مطالبة الخروج.
                                    drawerOpen -> drawerOpen = false
                                    drawerScreen != null -> drawerScreen = null
                                    uiState.screenState != ScreenState.Home -> viewModel.goBack()
                                    uiState.currentTab != AppTab.HOME -> viewModel.setTab(AppTab.HOME)
                                    else -> showExitConfirm = true
                                }
                            }
                            if (showExitConfirm) {
                                AlertDialog(
                                    onDismissRequest = { showExitConfirm = false },
                                    title = { Text("الخروج من التطبيق", fontWeight = FontWeight.Bold) },
                                    text = { Text("هل تريد تأكيد الخروج من التطبيق؟") },
                                    confirmButton = {
                                        TextButton(onClick = {
                                            showExitConfirm = false
                                            this@MainActivity.finish()
                                        }) {
                                            Text("خروج", color = MaterialTheme.colorScheme.error)
                                        }
                                    },
                                    dismissButton = {
                                        TextButton(onClick = { showExitConfirm = false }) {
                                            Text("إلغاء")
                                        }
                                    }
                                )
                            }
                            // Top title: the section's full name once the
                            // student is inside a section (bottom labels
                            // stay short so the bar never wraps); the
                            // brand name stays on Home.
                            // True fullscreen for readers: when a book/video
                            // goes fullscreen, the Scaffold chrome hides too.
                            var readerFullscreen by remember { mutableStateOf(false) }
                            // Landscape: students use tablets in landscape,
                            // where vertical space is precious — the top bar
                            // eats it. In landscape only the bottom bar
                            // stays; the drawer still opens by edge swipe
                            // (the drawer opens via the root edge-swipe strip).
                            val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
                            val topBarTitle = when (uiState.currentTab) {
                                AppTab.BANK -> "بنك الأسئلة"
                                AppTab.CASES -> "المريض الافتراضي"
                                AppTab.LIBRARY -> "المكتبة"
                                AppTab.FIRSTAID -> "First Aid - Med Pro"
                                AppTab.DAVIDSON -> "Davidson"
                                AppTab.LEADERBOARD -> "الصدارة"
                                AppTab.TOOLS -> "أدوات"
                                else -> "Med Pro"
                            }
                            Scaffold(
                                // Girl mode: the Scaffold itself
                                // carries the models' pink gradient
                                // and a transparent container, so
                                // every screen whose root fill is
                                // transparent (screenBackdrop /
                                // libScreenBackground /
                                // faScreenBackground) floats over
                                // it exactly as in the models. Other
                                // modes: the default scheme background,
                                // passed explicitly — unchanged.
                                modifier = if (girlMode) {
                                    Modifier.background(girlBackgroundBrush())
                                } else {
                                    Modifier
                                },
                                containerColor = if (girlMode) {
                                    Color.Transparent
                                } else {
                                    MaterialTheme.colorScheme.background
                                },
                                topBar = {
                                    // Slim chrome (1.2.7): one 52dp row —
                                    // drawer icon + tab title only. The
                                    // slogan left the bar for good (it
                                    // lives on the sign-in screen only);
                                    // the old two-line 64dp block is gone.
                                    if (!readerFullscreen && !isLandscape)
                                    SlimMainBar(
                                        title = topBarTitle,
                                        onMenuClick = { drawerOpen = true }
                                    )
                                },
                                bottomBar = {
                                    // Floating bottom bar (proposal 10): 16dp side
                                    // margins, large corners, shadow. The Scaffold
                                    // measures the whole slot, so innerPadding
                                    // already clears bar height + bottom gap.
                                    // Slim chrome (1.2.7): same bar, tighter
                                    // vertical footprint — 72dp tall (was the
                                    // 80dp stock height; 72 leaves the items
                                    // their full room above the gesture
                                    // inset the bar pads for internally)
                                    // and an 8dp bottom gap (was 12dp).
                                    // Icons/labels/behavior are identical.
                                    // Bottom-bar crop fix (device report 11 Nov):
                                    // the app is edge-to-edge, so without the
                                    // navigation-bar inset the floating bar's
                                    // own bottom sits under the gesture zone
                                    // and looks sliced. navigationBarsPadding()
                                    // lifts the whole slot by the system inset
                                    // (Scaffold measures it, so content
                                    // innerPadding grows with it).
                                    if (!readerFullscreen)
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 16.dp, end = 16.dp, bottom = 8.dp)
                                            .navigationBarsPadding()
                                            // 1.2.67 Girl bars package: in
                                            // Girl mode the floating bar is
                                            // pink GLASS (GirlBarGlass) with
                                            // a soft PINK shadow (the Surface
                                            // shadow is switched off and the
                                            // tinted modifier shadow replaces
                                            // it); other modes unchanged.
                                            .then(
                                                if (girlMode) {
                                                    Modifier.shadow(
                                                        elevation = 10.dp,
                                                        shape = MaterialTheme.shapes.extraLarge,
                                                        ambientColor = GirlPetalDeep.copy(alpha = 0.35f),
                                                        spotColor = GirlPetalDeep.copy(alpha = 0.35f)
                                                    )
                                                } else {
                                                    Modifier
                                                }
                                            ),
                                        shape = MaterialTheme.shapes.extraLarge,
                                        color = if (girlMode) GirlBarGlass else MaterialTheme.colorScheme.surface,
                                        shadowElevation = if (girlMode) 0.dp else 4.dp
                                    ) {
                                    BoxWithConstraints(modifier = Modifier.fillMaxWidth().height(72.dp)) {
                                        // Direction-2 tab icons (Nov 2026): custom
                                        // two-tone drawings per tab (TabIcons);
                                        // selection is signalled by the sliding gold
                                        // indicator at the top of the bar plus the
                                        // bold maroon label (the old gold dot under
                                        // the label is gone).
                                        // Build 1.2.66 — Davidson has NO
                                        // bottom-bar tab anymore (the
                                        // doctor's order): the bar is the
                                        // fixed seven tabs for EVERY
                                        // account, and the course's only
                                        // entry is the card inside the
                                        // Library (DavidsonLibraryEntry,
                                        // gated by the same DavidsonAccess
                                        // visibility — owner-only while
                                        // HIDDEN). While the student is
                                        // inside Davidson (entered from
                                        // the Library) no bar tab is
                                        // selected and the indicator is
                                        // not drawn.
                                        val tabs = listOf(
                                            AppTab.HOME to "الرئيسية",
                                            AppTab.BANK to "بنك",
                                            AppTab.CASES to "المريض",
                                            AppTab.LIBRARY to "المكتبة",
                                            AppTab.FIRSTAID to "First Aid",
                                            AppTab.LEADERBOARD to "الصدارة",
                                            AppTab.TOOLS to "أدوات"
                                        )
                                        val cellWidth = maxWidth / tabs.size
                                        val selectedIndex = tabs.indexOfFirst { it.first == uiState.currentTab }
                                        val indicatorOffset by animateDpAsState(
                                            targetValue = cellWidth * selectedIndex.coerceAtLeast(0) +
                                                (cellWidth - 28.dp) / 2,
                                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                            label = "bottomBarIndicator"
                                        )
                                        // 1.2.67 Girl bars package: the gold
                                        // indicator line is the LIGHT/DARK
                                        // selection language; in Girl mode
                                        // selection is carried by the pink
                                        // capsule + small rose inside the
                                        // selected cell (below), so the
                                        // line is not drawn.
                                        if (selectedIndex >= 0 && !girlMode) {
                                            Box(
                                                modifier = Modifier
                                                    .offset(x = indicatorOffset, y = 6.dp)
                                                    .width(28.dp)
                                                    .height(3.5.dp)
                                                    .clip(RoundedCornerShape(99.dp))
                                                    .background(LibColors.Gold)
                                            )
                                        }
                                        Row(modifier = Modifier.fillMaxSize()) {
                                            tabs.forEach { (tab, label) ->
                                                val selected = uiState.currentTab == tab
                                                val badgeCount = when (tab) {
                                                    AppTab.BANK -> vaultStats.savedMistakes.size
                                                    AppTab.FIRSTAID -> faDueCount
                                                    else -> 0
                                                }
                                                // Bottom-bar fix: tapping a tab while a
                                                // drawer screen is open used to change
                                                // the tab state but leave the drawer
                                                // screen on top, so the bar looked dead.
                                                // On a successful switch, close the
                                                // drawer screen too; on a gate failure
                                                // (prompt shown) keep it, so the user
                                                // does not lose their place.
                                                Box(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .fillMaxHeight()
                                                        .selectable(selected = selected, role = Role.Tab) {
                                                            if (requestTab(tab)) drawerScreen = null
                                                        },
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    // 1.2.67 Girl bars package:
                                                    // the selected tab sits in a
                                                    // soft pink capsule with a
                                                    // small rose above it — the
                                                    // mode's selection language,
                                                    // Girl mode only.
                                                    if (girlMode && selected) {
                                                        Box(
                                                            modifier = Modifier
                                                                .matchParentSize()
                                                                .padding(horizontal = 5.dp, vertical = 7.dp)
                                                                .clip(RoundedCornerShape(99.dp))
                                                                .background(GirlSurfaceVariant)
                                                        )
                                                        SmallRose(
                                                            modifier = Modifier
                                                                .align(Alignment.TopCenter)
                                                                .offset(y = 1.dp)
                                                                .size(13.dp)
                                                        )
                                                    }
                                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                        Box {
                                                            Image(
                                                                painter = painterResource(sy.medpro.watani.ui.TabIcons.forTab(tab)),
                                                                contentDescription = label,
                                                                modifier = Modifier.size(24.dp)
                                                            )
                                                            if (badgeCount > 0) {
                                                                Box(
                                                                    modifier = Modifier
                                                                        .align(Alignment.TopEnd)
                                                                        .offset(x = 8.dp, y = (-3).dp)
                                                                        .clip(CircleShape)
                                                                        // 1.2.67: in Girl mode the
                                                                        // count badge wears the
                                                                        // mode's deep-rose pink
                                                                        // (GirlRoseDeep — clearly
                                                                        // pink, white text 5.9:1),
                                                                        // not the red-leaning
                                                                        // accent.
                                                                        .background(if (girlMode) GirlRoseDeep else LibColors.Maroon)
                                                                        .padding(horizontal = 4.dp, vertical = 1.dp)
                                                                ) {
                                                                    Text(
                                                                        if (badgeCount > BADGE_COUNT_CAP) "99+" else badgeCount.toString(),
                                                                        color = Color.White,
                                                                        fontWeight = FontWeight.Bold,
                                                                        fontSize = 9.sp
                                                                    )
                                                                }
                                                            }
                                                        }
                                                        Text(
                                                            label,
                                                            color = when {
                                                                // Girl (models): rose
                                                                // active, soft
                                                                // rose-grey idle.
                                                                girlMode && selected -> GirlAccent
                                                                girlMode -> GirlTabInactive
                                                                selected -> LibColors.Maroon
                                                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                                                            },
                                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                                            style = MaterialTheme.typography.labelMedium,
                                                            maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    }
                                }
                            ) { innerPadding ->
                                Box(modifier = Modifier.padding(innerPadding)) {
                                    // Girl mode corner bouquets (the
                                    // models' unified rose sprig):
                                    // the full sprig at the top corner
                                    // and its faint mirrored twin at
                                    // the opposite bottom corner,
                                    // behind all content.
                                    if (girlMode) {
                                        RoseSprig(
                                            modifier = Modifier
                                                .align(androidx.compose.ui.AbsoluteAlignment.TopLeft)
                                                .offset(x = (-24).dp, y = (-16).dp)
                                                .size(RoseSprigCornerSize)
                                                .alpha(SPRIG_CORNER_ALPHA)
                                        )
                                        RoseSprig(
                                            mirrored = true,
                                            modifier = Modifier
                                                .align(androidx.compose.ui.AbsoluteAlignment.BottomRight)
                                                .offset(x = 16.dp, y = 10.dp)
                                                .size(RoseSprigMiniSize)
                                                .alpha(SPRIG_MINI_ALPHA)
                                        )
                                    }
                                    AnimatedContent(
                                        targetState = drawerScreen,
                                        transitionSpec = {
                                            (fadeIn(animationSpec = tween(TAB_FADE_IN_MS)) + slideInVertically(
                                                initialOffsetY = { it / 8 },
                                                animationSpec = tween(TAB_FADE_IN_MS)
                                            )) togetherWith (fadeOut(animationSpec = tween(TAB_FADE_OUT_MS)) + slideOutVertically(
                                                targetOffsetY = { it / 8 },
                                                animationSpec = tween(TAB_FADE_OUT_MS)
                                            ))
                                        },
                                        label = "drawerScreenTransition"
                                    ) { activeDrawer ->
                                        if (activeDrawer != null) {
                                            when (activeDrawer) {
                                                "الملف الشخصي" -> ProfileScreen(onBack = { drawerScreen = null })
                                                "ربط التليجرام" -> TelegramLinkScreen(onBack = { drawerScreen = null })
                                                "ادعُ أصدقاءك" -> sy.medpro.watani.ui.referral.ReferralRoute(onBack = { drawerScreen = null })
                                                "الاشتراك وتفعيل الحساب" -> ActivationScreen(
                                                    onBack = { drawerScreen = null },
                                                    onActivationChanged = { viewModel.refreshDownloadedSections() }
                                                )
                                                "دليل الدراسة" -> StudyGuideScreen(onBack = { drawerScreen = null })
                                                "سجل أخطائي والاختبارات" -> WrongAnswersScreen(
                                                    onBack = { drawerScreen = null },
                                                    onOpenAnkiWrong = { drawerScreen = "المراجعة الذكية Anki - الخاطئة" }
                                                )
                                                "المراجعة الذكية Anki" -> FlashcardsReviewScreen(
                                                    onBack = { drawerScreen = null }
                                                )
                                                "المراجعة الذكية Anki - الخاطئة" -> FlashcardsReviewScreen(
                                                    ankiWrongOnly = true,
                                                    // Sequential back (1.2.54): this
                                                    // screen is reachable ONLY from
                                                    // «سجل أخطائي والاختبارات», so its
                                                    // back returns there — the same
                                                    // one-step pattern as the night
                                                    // shift returning to the ER — not
                                                    // out of the drawer entirely.
                                                    onBack = { drawerScreen = "سجل أخطائي والاختبارات" }
                                                )
                                                "بنك أخطائي" -> MistakesBankScreen(
                                                    autoStartReview = mistakesAutoReview,
                                                    onBack = {
                                                        drawerScreen = null
                                                        mistakesAutoReview = false
                                                    }
                                                )
                                                "التحدي اليومي" -> DailyChallengeScreen(onBack = { drawerScreen = null })
                                                "نقاط الضعف" -> WeakPointsScreen(onBack = { drawerScreen = null })
                                                "مؤقت التركيز" -> FocusTimerScreen(onBack = { drawerScreen = null })
                                                "الإنجازات والأوسمة" -> BadgesScreen(onBack = { drawerScreen = null })
                                                "المفضلة" -> FavoritesScreen(onBack = { drawerScreen = null })
                                                "ملاحظاتي" -> MyNotesScreen(onBack = { drawerScreen = null })
                                                "سجلّ حالاتي" -> LogbookScreen(onBack = { drawerScreen = null })
                                                "زوادة الطالب" -> {
                                                    // Build 1.2.53: the tips section
                                                    // switch gates the drawer screen
                                                    // itself, so every entry point
                                                    // (drawer, home card, subject
                                                    // strip, widget) is covered by
                                                    // this one render-point check.
                                                    val tipsDecision = sy.medpro.watani.data.SectionSwitchStore.decision(
                                                        context,
                                                        sy.medpro.watani.data.SectionKey.TIPS,
                                                        sy.medpro.watani.data.WorkerActivationApi.isActivated(context)
                                                    )
                                                    when (tipsDecision) {
                                                        sy.medpro.watani.data.SectionSwitches.EntryDecision.ALLOW ->
                                                            TipsRootScreen(
                                                                onBack = { drawerScreen = null; tipsInitialSubject = null },
                                                                initialSubject = tipsInitialSubject
                                                            )
                                                        else -> sy.medpro.watani.ui.tips.TipsLockedScreen(
                                                            needsActivation = tipsDecision ==
                                                                sy.medpro.watani.data.SectionSwitches.EntryDecision.NEEDS_ACTIVATION,
                                                            onBack = { drawerScreen = null; tipsInitialSubject = null },
                                                            onActivate = {
                                                                drawerScreen = null
                                                                showActivationPrompt = true
                                                            }
                                                        )
                                                    }
                                                }
                                                // مركز الإعلانات (1.2.70، A2): مدخله من
                                                // الدرج الجانبي (مجموعة «الأدوات») حصرًا —
                                                // الدرج قائمة تنقّل قائمة بذاتها، فلا
                                                // تتكرر بطاقة على الرئيسية ولا بتبويب
                                                // الأدوات، وتبقى «الإشعارات والتذكير»
                                                // (إعدادات تنبيهات الجهاز) وجهة منفصلة.
                                                "مركز الإعلانات" -> sy.medpro.watani.ui.announce.AnnouncementCenterScreen(onBack = { drawerScreen = null })
                                                "الإشعارات والتذكير" -> sy.medpro.watani.ui.notify.NotificationSettingsScreen(onBack = { drawerScreen = null })
                                                "إعدادات الويدجت" -> sy.medpro.watani.ui.widget.WidgetSettingsScreen(onBack = { drawerScreen = null })
                                                "الحالات الألمانية" -> GermanCasesScreen(onBack = { drawerScreen = null })
                                                "الدعم النفسي" -> SupportScreen(onBack = { drawerScreen = null })
                                                "سياسة الخصوصية والشروط" -> PrivacyPolicyScreen(onBack = { drawerScreen = null })
                                                "التواصل" -> ContactScreen(onBack = { drawerScreen = null })
                                                "التواصل مع الإدارة" -> ContactScreen(onBack = { drawerScreen = null })
                                                "روابط التواصل" -> ContactScreen(onBack = { drawerScreen = null })
                                                "خوارزميات التدبير" -> ClinicalAlgorithmsScreen(onBack = { drawerScreen = null })
                                                "الخطوط العلاجية الأولى" -> FirstLineDrugsScreen(onBack = { drawerScreen = null })
                                                "موسوعة المتلازمات" -> EponymsAtlasScreen(onBack = { drawerScreen = null })
                                                "مخطط جدول الدراسة" -> SmartStudyPlannerScreen(onBack = { drawerScreen = null })
                                                // مجموعات 28 أكتوبر: الأسماء القديمة أسماء مستعارة تفتح
                                                // المجموعة على التبويب المقابل، فلا تنكسر روابط الرئيسية.
                                                // بناء 1.2.4: مدخل «القلب والإصغاء» صار كورس
                                                // القلب المصغّر التفاعلي (ECG + إصغاء). الأسماء
                                                // المستعارة القديمة تحتها تبقى على شاشة التبويبات.
                                                "القلب والإصغاء" -> EcgCourseScreen(onBack = { drawerScreen = null })
                                                "مدرب تخطيط القلب" -> HeartAuscultationScreen(initialTab = 0, onBack = { drawerScreen = null })
                                                "أطلس تخطيط القلب" -> HeartAuscultationScreen(initialTab = 1, onBack = { drawerScreen = null })
                                                "مدرب الإصغاء" -> HeartAuscultationScreen(initialTab = 2, onBack = { drawerScreen = null })
                                                // إعادة تنظيم لوحة الأدوات (نوفمبر 2026): مجموعتان
                                                // منفصلتان — «المختبرات وغازات الدم» (غازات + قيم
                                                // مرجعية) و«الحاسبات الطبية» الموحّدة (موسّعة +
                                                // سريرية + عناية وجرعات). الأسماء القديمة أسماء
                                                // مستعارة تفتح المجموعة على التبويب المقابل.
                                                "المختبرات وغازات الدم" -> LabsAndAbgScreen(onBack = { drawerScreen = null })
                                                "المختبرات والحاسبات" -> LabsAndAbgScreen(onBack = { drawerScreen = null })
                                                "مختبر غازات الدم" -> LabsAndAbgScreen(initialTab = 0, onBack = { drawerScreen = null })
                                                "مختبر القيم المخبرية" -> LabsAndAbgScreen(initialTab = 1, onBack = { drawerScreen = null })
                                                "الحاسبات الطبية" -> MedicalCalculatorsScreen(onBack = { drawerScreen = null })
                                                "الحاسبات السريرية الموسعة" -> MedicalCalculatorsScreen(initialTab = 0, onBack = { drawerScreen = null })
                                                "الحاسبات السريرية" -> MedicalCalculatorsScreen(initialTab = 1, onBack = { drawerScreen = null })
                                                "حاسبات العناية والسوائل" -> MedicalCalculatorsScreen(
                                                    initialTab = 2,
                                                    initialBedsideTab = BedsideClinicalTab.ICU_INFUSIONS,
                                                    onBack = { drawerScreen = null }
                                                )
                                                "الصادات والكلية والأطفال" -> MedicalCalculatorsScreen(
                                                    initialTab = 2,
                                                    initialBedsideTab = BedsideClinicalTab.RENAL_ANTIBIOTICS,
                                                    onBack = { drawerScreen = null }
                                                )
                                                "محطات OSCE" -> OsceStationsScreen(onBack = { drawerScreen = null })
                                                "مدرب الجرعات" -> DosingDrillsScreen(onBack = { drawerScreen = null })
                                                "مدرّب التشخيص التفريقي" -> DdxTrainerScreen(onBack = { drawerScreen = null })
                                                "اقلبها" -> ReverseTrainerScreen(onBack = { drawerScreen = null })
                                                "غرفة الطوارئ" -> EmergencyRoomScreen(
                                                    onBack = { drawerScreen = null },
                                                    onOpenNightShift = { drawerScreen = "محاكاة المناوبة الليلية" }
                                                )
                                                "محاكاة المناوبة الليلية" -> NightShiftSimulatorScreen(onBack = { drawerScreen = "غرفة الطوارئ" })
                                                "محاكاة الامتحان" -> ExamSimulationScreen(onBack = { drawerScreen = null })
                                                else -> {
                                                    // Sweep fix M-2: an unknown drawer title
                                                    // used to fall through to the Profile
                                                    // screen, silently masking any mistyped
                                                    // or stale route from a tile, shortcut,
                                                    // widget or notification. Now it logs
                                                    // the offending title and shows an
                                                    // explicit unavailable screen instead.
                                                    android.util.Log.w("WataniDrawer", "Unknown drawer route title: $activeDrawer")
                                                    DrawerScreenScaffold(title = activeDrawer, onBack = { drawerScreen = null }) { scaffoldPadding ->
                                                        Box(
                                                            modifier = Modifier.fillMaxSize().padding(scaffoldPadding),
                                                            contentAlignment = Alignment.Center
                                                        ) {
                                                            Text("هذه الصفحة غير متاحة حاليًا")
                                                        }
                                                    }
                                                }
                                            }
                                        } else {
                                            // Light motion (Nov 2026, doctor's combined
                                            // build): detail screens (Home → subject →
                                            // quiz, university subjects, case player)
                                            // cross-fade with the same gentle spec the
                                            // drawer screens already use (fade 200ms +
                                            // 1/8 vertical slide) — no new durations,
                                            // no splash-video involvement, and tab
                                            // switches keep their own existing fade.
                                            AnimatedContent(
                                                targetState = uiState.screenState,
                                                transitionSpec = {
                                                    // 1.2.67 Girl touches: inside
                                                    // Girl mode only, the detail
                                                    // transitions soften (longer
                                                    // fades, shallower slide —
                                                    // GirlMotion); the other modes
                                                    // keep the shared spec exactly.
                                                    if (girlMode) {
                                                        (fadeIn(animationSpec = tween(GirlMotion.FADE_IN_MS)) + slideInVertically(
                                                            initialOffsetY = { it / GirlMotion.SLIDE_DIVISOR },
                                                            animationSpec = tween(GirlMotion.FADE_IN_MS)
                                                        )) togetherWith (fadeOut(animationSpec = tween(GirlMotion.FADE_OUT_MS)) + slideOutVertically(
                                                            targetOffsetY = { it / GirlMotion.SLIDE_DIVISOR },
                                                            animationSpec = tween(GirlMotion.FADE_OUT_MS)
                                                        ))
                                                    } else {
                                                        (fadeIn(animationSpec = tween(TAB_FADE_IN_MS)) + slideInVertically(
                                                            initialOffsetY = { it / 8 },
                                                            animationSpec = tween(TAB_FADE_IN_MS)
                                                        )) togetherWith (fadeOut(animationSpec = tween(TAB_FADE_OUT_MS)) + slideOutVertically(
                                                            targetOffsetY = { it / 8 },
                                                            animationSpec = tween(TAB_FADE_OUT_MS)
                                                        ))
                                                    }
                                                },
                                                label = "screenTransition"
                                            ) { screen ->
                                                when (screen) {
                                                is ScreenState.Home -> {
                                                    AnimatedContent(
                                                        targetState = uiState.currentTab,
                                                        transitionSpec = {
                                                            // 1.2.67 Girl touches: tab
                                                            // switches soften the same
                                                            // way inside Girl mode only
                                                            // (fade + a shallow slide);
                                                            // other modes keep the
                                                            // plain fade, unchanged.
                                                            if (girlMode) {
                                                                (fadeIn(animationSpec = tween(GirlMotion.FADE_IN_MS)) + slideInVertically(
                                                                    initialOffsetY = { it / GirlMotion.SLIDE_DIVISOR },
                                                                    animationSpec = tween(GirlMotion.FADE_IN_MS)
                                                                )) togetherWith (fadeOut(animationSpec = tween(GirlMotion.FADE_OUT_MS)) + slideOutVertically(
                                                                    targetOffsetY = { it / GirlMotion.SLIDE_DIVISOR },
                                                                    animationSpec = tween(GirlMotion.FADE_OUT_MS)
                                                                ))
                                                            } else {
                                                                fadeIn(tween(TAB_FADE_IN_MS)) togetherWith fadeOut(tween(TAB_FADE_OUT_MS))
                                                            }
                                                        },
                                                        label = "tabTransition"
                                                    ) { tab ->
                                                        when (tab) {
                                                        AppTab.HOME -> {
                                                            HomeDashboardScreen(
                                                                manifestVersion = uiState.manifestVersion,
                                                                onOpenSupport = { drawerScreen = "الدعم النفسي" },
                                                                onOpenFocusTimer = { drawerScreen = "مؤقت التركيز" },
                                                                onOpenReviewDue = { openToolOrDrawer("المراجعة الذكية Anki") },
                                                                onOpenTips = {
                                                                    tipsInitialSubject = null
                                                                    drawerScreen = "زوادة الطالب"
                                                                },
                                                            )
                                                        }
                                                        AppTab.BANK, AppTab.UNIVERSITIES, AppTab.UWORLD -> {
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
                                                            val tabGate = remember(uiState.currentTab) {
                                                                sy.medpro.watani.ui.security.RestrictedContentGate.check(context)
                                                            }
                                                            val fullyLockedTab = tab == AppTab.UWORLD
                                                            if (fullyLockedTab && !tabGate.allowed) {
                                                                GateBlockedMessage(
                                                                    message = tabGate.userMessage
                                                                        ?: "المحتوى المحمي غير متاح على هذا الجهاز.",
                                                                    onBackHome = { requestTab(AppTab.HOME) }
                                                                )
                                                            } else if (fullyLockedTab && !sy.medpro.watani.data.WorkerActivationApi.isActivated(context)) {
                                                                // M4: activation expired mid-session —
                                                                // never render restricted content from
                                                                // local files without a live activation.
                                                                ActivationNeededMessage(
                                                                    onOpenActivation = {
                                                                        pendingTab = uiState.currentTab
                                                                        showActivationPrompt = true
                                                                    },
                                                                    onBackHome = { requestTab(AppTab.HOME) }
                                                                )
                                                            } else {
                                                                HomeScreen(
                                                                    currentTab = uiState.currentTab,
                                                                    manifestVersion = uiState.manifestVersion,
                                                                    files = uiState.files,
                                                                    isLoadingManifest = uiState.isLoadingManifest,
                                                                    manifestError = uiState.manifestError,
                                                                    downloadedSections = downloadedSections,
                                                                    downloadingPaths = uiState.downloadingPaths,
                                                                    downloadingProgress = uiState.downloadingProgress,
                                                                    bundleProgressByPath = uiState.bundleProgressByPath,
                                                                    downloadError = uiState.downloadError,
                                                                    onRetryExplanations = if (uiState.explanationFailedPath != null) {
                                                                        { viewModel.retryExplanationPrefetch() }
                                                                    } else null,
                                                                    onRetryUworldMedia = if (uiState.uworldMediaFailedPath != null) {
                                                                        { viewModel.retryUworldMediaPrefetch() }
                                                                    } else null,
                                                                    casesList = casesList,
                                                                    // M5: the in-bank tab selector goes
                                                                    // through requestTab (activation +
                                                                    // device gate), never setTab directly.
                                                                    onTabSelected = { requestTab(it) },
                                                                onRefreshManifest = { viewModel.fetchManifest() },
                                                                onDownloadSection = { path, entry -> viewModel.downloadSection(path, entry) },
                                                                onOpenSubject = { path, name, tab ->
                                                                    // كان هنا حفظ «آخر مادة»
                                                                    // لويدجت «تابع» الزجاجي —
                                                                    // أُزيل مع إلغاء الزجاج
                                                                    // نهائيًا (1.2.55).
                                                                    coroutineScope.launch {
                                                                        activeSubjectEnvelope = viewModel.getSubjectEnvelope(path)
                                                                        viewModel.openSubject(path, name, tab)
                                                                    }
                                                                },
                                                                onOpenFullDawra = { viewModel.openFullDawraList() },
                                                                onOpenUniversity = { key, name -> viewModel.openUniversity(key, name) },
                                                                onCaseClick = { caseItem -> viewModel.openCasePlayer(caseItem) },
                                                                onBankSectionsShown = { viewModel.refreshInstalledBanksInBackground() },
                                                                bankSection = bankSection,
                                                                onBankSectionChange = { bankSection = it }
                                                                )
                                                            }
                                                        }
                                                        AppTab.CASES -> {
                                                            // Hash-aware gate (overseer condition on the
                                                            // manifest-hash fix): a cases.json whose stored
                                                            // hash differs from the current manifest must
                                                            // fall back to the download card below instead
                                                            // of opening stale cases forever. With no
                                                            // manifest entry, keep the presence verdict.
                                                            val casesGateEntry = uiState.files["cases.json"]
                                                            val casesGateEntity = downloadedSections.firstOrNull { it.sectionPath == "cases.json" }
                                                            val casesUpToDate = if (casesGateEntry != null) {
                                                                sy.medpro.watani.data.isSectionUpToDate(casesGateEntity, casesGateEntry)
                                                            } else {
                                                                casesList.isNotEmpty()
                                                            }
                                                            if (casesList.isEmpty() || !casesUpToDate) {
                                                                val casesEntry = uiState.files["cases.json"]
                                                                Box(
                                                                    modifier = Modifier
                                                                        .fillMaxSize()
                                                                        .padding(16.dp),
                                                                    contentAlignment = Alignment.Center
                                                                ) {
                                                                    if (casesEntry != null) {
                                                                        Card(
                                                                            shape = MaterialTheme.shapes.large,
                                                                            colors = CardDefaults.cardColors(
                                                                                containerColor =
                                                                                    MaterialTheme.colorScheme.surface
                                                                            ),
                                                                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                                                                            modifier = Modifier.fillMaxWidth()
                                                                        ) {
                                                                            Column(
                                                                                modifier = Modifier.padding(20.dp),
                                                                                verticalArrangement = Arrangement.spacedBy(12.dp)
                                                                            ) {
                                                                                Row(
                                                                                    verticalAlignment = Alignment.CenterVertically,
                                                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                                                    modifier = Modifier.fillMaxWidth()
                                                                                ) {
                                                                                    Column(modifier = Modifier.weight(1f)) {
                                                                                        Text(
                                                                                            text = "الحالات السريرية التفاعلية",
                                                                                            fontWeight = FontWeight.Bold,
                                                                                            fontSize = 18.sp,
                                                                                            color = MaterialTheme.colorScheme.onSurface
                                                                                        )
                                                                                        Spacer(modifier = Modifier.height(4.dp))
                                                                                        Text(
                                                                                            text = "عدد الحالات: " +
                                                                                "${casesEntry.count ?: 436} " +
                                                                                "| الحجم: " +
                                                                                "${((casesEntry.size ?: 0) / 1024)} " +
                                                                                "كيلوبايت",
                                                                                            fontSize = 13.sp,
                                                                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                                                                        )
                                                                                    }
                                                                                }
                                                                                val isDownloading = uiState.downloadingPaths.contains("cases.json")
                                                                                if (isDownloading) {
                                                                                    Row(
                                                                                        modifier = Modifier.fillMaxWidth(),
                                                                                        horizontalArrangement = Arrangement.Center
                                                                                    ) {
                                                                                        CircularProgressIndicator(
                                                                                            modifier = Modifier.size(36.dp),
                                                                                            color = MaterialTheme.colorScheme.primary,
                                                                                            strokeWidth = 3.dp
                                                                                        )
                                                                                    }
                                                                                } else {
                                                                                    Button(
                                                                                        onClick = { viewModel.downloadSection("cases.json", casesEntry) },
                                                                                        colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                                                                                        shape = MaterialTheme.shapes.small,
                                                                                        modifier = Modifier.fillMaxWidth()
                                                                                    ) {
                                                                                        Icon(
                                                                                            Icons.Default.CloudDownload,
                                                                                            contentDescription = null,
                                                                                            modifier = Modifier.size(
                                                                                                18.dp
                                                                                            )
                                                                                        )
                                                                                        Spacer(modifier = Modifier.width(8.dp))
                                                                                        Text("تحميل الحالات السريرية", fontSize = 14.sp)
                                                                                    }
                                                                                }
                                                                            }
                                                                        }
                                                                    } else {
                                                                        Text(
                                                                            text = "لا توجد حالات متاحة حالياً",
                                                                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                                                                            fontSize = 14.sp
                                                                        )
                                                                    }
                                                                }
                                                            } else {
                                                                CasesScreen(
                                                                    cases = casesList,
                                                                    onCaseClick = { caseItem -> viewModel.openCasePlayer(caseItem) }
                                                                )
                                                            }
                                                        }
                                                        AppTab.LEADERBOARD -> {
                                                            LeaderboardScreen()
                                                        }
                                                        AppTab.LIBRARY -> {
                                                            // M8: same mid-session re-check as the
                                                            // bank tabs (see above).
                                                            val libGate = remember(uiState.currentTab) {
                                                                sy.medpro.watani.ui.security.RestrictedContentGate.check(context)
                                                            }
                                                            if (!libGate.allowed) {
                                                                GateBlockedMessage(
                                                                    message = libGate.userMessage
                                                                        ?: "المحتوى المحمي غير متاح على هذا الجهاز.",
                                                                    onBackHome = { requestTab(AppTab.HOME) }
                                                                )
                                                            } else if (!sy.medpro.watani.data.WorkerActivationApi.isActivated(context)) {
                                                                // M4: same mid-session activation
                                                                // re-check as the bank tabs above.
                                                                ActivationNeededMessage(
                                                                    onOpenActivation = {
                                                                        pendingTab = AppTab.LIBRARY
                                                                        showActivationPrompt = true
                                                                    },
                                                                    onBackHome = { requestTab(AppTab.HOME) }
                                                                )
                                                            } else {
                                                                LibraryScreen(
                                                                    onReaderFullscreenChange = { readerFullscreen = it },
                                                                    onOpenQuestionById = { qid ->
                                                                        viewModel.openQuestionById(qid)
                                                                    },
                                                                    // Build 1.2.66 — the
                                                                    // Library's Davidson
                                                                    // card enters the
                                                                    // section through the
                                                                    // same owner-aware
                                                                    // gate as every tab.
                                                                    onOpenDavidson = { requestTab(AppTab.DAVIDSON) },
                                                                    // 1.2.71 paywall package:
                                                                    // locked surfaces inside
                                                                    // the Library (videos
                                                                    // entry, locked courses)
                                                                    // open the same payment
                                                                    // page as the tab gate.
                                                                    onRequireActivation = {
                                                                        pendingTab = null
                                                                        pendingDrawer = null
                                                                        showActivationPrompt = true
                                                                    }
                                                                )
                                                            }
                                                        }
                                                        AppTab.FIRSTAID -> {
                                                            // First Aid - Med Pro (1.2.36; gate
                                                            // added 1.2.38 by the doctor's
                                                            // decision, superseding the fully-free
                                                            // model): sign-in for everyone, the
                                                            // first 3 path units of each step are
                                                            // free, everything else follows the
                                                            // app's code activation — enforced
                                                            // inside the section host itself.
                                                            sy.medpro.watani.ui.firstaid.FirstAidSectionScreen(
                                                                onReaderFullscreenChange = { readerFullscreen = it }
                                                            )
                                                        }
                                                        AppTab.DAVIDSON -> {
                                                            // Davidson (1.2.56, phase 0):
                                                            // entry was already decided
                                                            // owner-aware in requestTab;
                                                            // the host simply renders
                                                            // the section.
                                                            sy.medpro.watani.ui.davidson.DavidsonSectionScreen(
                                                                onReaderFullscreenChange = { readerFullscreen = it }
                                                            )
                                                        }
                                                        AppTab.TOOLS -> {
                                                            // بوابة الأدوات (1.2.54): حالة
                                                            // التفعيل والعدّادات والحدّ
                                                            // تُمرَّر للبلاطات لعرض القفل
                                                            // والمتبقّي، والنقر يمرّ
                                                            // بالبوابة نفسها.
                                                            val toolUsageChanges by sy.medpro.watani.data.ToolUsageStore.changes.collectAsStateWithLifecycle()
                                                            val toolsActivated = sy.medpro.watani.data.WorkerActivationApi.isActivated(context)
                                                            val toolCounts = remember(toolUsageChanges, toolsActivated) {
                                                                sy.medpro.watani.data.ToolUsageStore.counts(context)
                                                            }
                                                            ToolsScreen(
                                                                onToolClick = { title -> openToolOrDrawer(title) },
                                                                toolsActivated = toolsActivated,
                                                                toolCounts = toolCounts,
                                                                toolsFreeLimit = sy.medpro.watani.data.ToolsLimitStore.current(context)
                                                            )
                                                        }
                                                    }
                                                    }
                                                }
                                                is ScreenState.TopicSelection -> {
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
                                                        screen.path, uiState.files, downloadedSections
                                                    )
                                                    // «حسب السنوات»: the years twin the
                                                    // ViewModel resolved for this subject
                                                    // (null for every other family and
                                                    // for subjects without a years file).
                                                    val yearsPath = uiState.subjectYearsPath
                                                        ?.takeIf { it == sy.medpro.watani.data.yearsPathFor(screen.path) }
                                                    LaunchedEffect(yearsPath, isDownloaded) {
                                                        if (isDownloaded && yearsPath != null && activeYearsPath != yearsPath) {
                                                            activeYearsEnvelope = viewModel.getYearsEnvelope(yearsPath)
                                                            activeYearsPath = yearsPath
                                                        }
                                                    }
                                                    // Fix 1.2.1: a section downloaded from INSIDE
                                                    // this screen (the English twin is the main
                                                    // case) left activeSubjectEnvelope null, so
                                                    // the screen kept showing the download prompt
                                                    // forever and the download looked broken.
                                                    LaunchedEffect(screen.path, isDownloaded) {
                                                        if (isDownloaded && activeSubjectEnvelope == null) {
                                                            activeSubjectEnvelope = viewModel.getSubjectEnvelope(screen.path)
                                                        }
                                                    }
                                                    TopicSelectionScreen(
                                                        subjectName = screen.subjectName,
                                                        subjectEnvelope = activeSubjectEnvelope,
                                                        downloaded = isDownloaded,
                                                        isDownloading = uiState.downloadingPaths.contains(screen.path),
                                                        downloadProgress = uiState.downloadingProgress[screen.path] ?: 0f,
                                                        onDownloadClick = {
                                                            uiState.files[screen.path]?.let { entry ->
                                                                viewModel.downloadSection(screen.path, entry)
                                                            }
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
                                                        yearsEnvelope = activeYearsEnvelope.takeIf { yearsPath != null && activeYearsPath == yearsPath },
                                                        onYearClick = { year, yearName ->
                                                            if (yearsPath != null) {
                                                                viewModel.openYearQuiz(
                                                                    yearsPath, year, yearName
                                                                )
                                                            }
                                                        },
                                                        onBack = { viewModel.goBack() },
                                                        // المدخل الثالث «باللغة الإنجليزية»: توأم
                                                        // الشاردة الإنجليزي إن وُجد بالفهرس فقط —
                                                        // يفتح بنفس شاشة المواضيع (ومسار الأسئلة
                                                        // نفسه يضبط اتجاه LTR من البادئة).
                                                        englishPath = if (screen.path.startsWith("questions/")) {
                                                            val twin = "questions_en/" + screen.path.removePrefix("questions/")
                                                            twin.takeIf { uiState.files.containsKey(it) }
                                                        } else null,
                                                        onOpenEnglish = { enPath ->
                                                            coroutineScope.launch {
                                                                activeSubjectEnvelope = viewModel.getSubjectEnvelope(enPath)
                                                                viewModel.openSubject(enPath, screen.subjectName, AppTab.BANK)
                                                            }
                                                        },
                                                        // «زوادة الطالب» (1.2.51): the strip
                                                        // shows on national-bank subjects
                                                        // only (the tips contract's 27).
                                                        onOpenTips = if (
                                                            screen.path.startsWith("questions/") &&
                                                            sy.medpro.watani.data.TipsContract.isTipsSubject(screen.subjectName)
                                                        ) {
                                                            { subjectName: String ->
                                                                tipsInitialSubject = subjectName
                                                                drawerScreen = "زوادة الطالب"
                                                            }
                                                        } else {
                                                            null
                                                        }
                                                    )
                                                }
                                                is ScreenState.UniversitySubjects -> {
                                                    UniversitySubjectsScreen(
                                                        state = sy.medpro.watani.ui.home.UniversitySubjectsState(
                                                            universityName = screen.universityName,
                                                            universityKey = screen.universityKey,
                                                            files = uiState.files,
                                                            downloads = sy.medpro.watani.ui.home.HomeDownloadState(
                                                                downloadedSections = downloadedSections,
                                                                downloadingPaths = uiState.downloadingPaths,
                                                                downloadingProgress = uiState.downloadingProgress,
                                                                bundleProgressByPath = uiState.bundleProgressByPath
                                                            )
                                                        ),
                                                        onDownloadSection = { path, entry -> viewModel.downloadSection(path, entry) },
                                                        onOpenSubject = { path, name ->
                                                            coroutineScope.launch {
                                                                activeSubjectEnvelope = viewModel.getSubjectEnvelope(path)
                                                                // «حسب السنوات»: warm the years
                                                                // envelope of the same subject
                                                                // alongside its subject envelope.
                                                                val twin = sy.medpro.watani.data.yearsPathFor(path)
                                                                    ?.takeIf { uiState.files.containsKey(it) }
                                                                activeYearsEnvelope = twin?.let { viewModel.getYearsEnvelope(it) }
                                                                activeYearsPath = twin
                                                                viewModel.openSubject(path, name, AppTab.UNIVERSITIES)
                                                            }
                                                        },
                                                        onBack = { viewModel.goBack() },
                                                        onBankSectionsShown = { viewModel.refreshInstalledBanksInBackground() }
                                                    )
                                                }
                                                is ScreenState.FullDawraList -> {
                                                    // «دورة كاملة» (1.2.26): keep the
                                                    // light session tables in step
                                                    // with the downloaded set while
                                                    // the screen is shown.
                                                    LaunchedEffect(downloadedSections) {
                                                        viewModel.loadFullDawraData()
                                                    }
                                                    sy.medpro.watani.ui.home.FullDawraListScreen(
                                                        inputs = uiState.fullDawraInputs,
                                                        loading = uiState.fullDawraLoading,
                                                        onDawraClick = { name -> viewModel.openFullDawraDetail(name) },
                                                        onBack = { viewModel.goBack() },
                                                        fileInputs = uiState.fullDawraFileInputs,
                                                        files = uiState.files
                                                    )
                                                }
                                                is ScreenState.FullDawraDetail -> {
                                                    LaunchedEffect(downloadedSections) {
                                                        viewModel.loadFullDawraData()
                                                    }
                                                    sy.medpro.watani.ui.home.FullDawraDetailScreen(
                                                        dawraName = screen.dawraName,
                                                        inputs = uiState.fullDawraInputs,
                                                        files = uiState.files,
                                                        downloadedSections = downloadedSections,
                                                        downloadingPaths = uiState.downloadingPaths,
                                                        downloadingProgress = uiState.downloadingProgress,
                                                        bundleProgressByPath = uiState.bundleProgressByPath,
                                                        onDownloadSection = { path, entry -> viewModel.downloadSection(path, entry) },
                                                        onStart = { viewModel.openFullDawra(screen.dawraName) },
                                                        onBack = { viewModel.goBack() },
                                                        fileInputs = uiState.fullDawraFileInputs
                                                    )
                                                }
                                                is ScreenState.Quiz -> {
                                                    // UWorld bilingual (1.2.65): the
                                                    // language chips float over the
                                                    // quiz (below its top bar) only
                                                    // when the English sidecar
                                                    // loaded for this quiz.
                                                    Box(modifier = Modifier.fillMaxSize()) {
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
                                                            // 1.2.70 O5: an empty bank quiz can
                                                            // re-download its own section and
                                                            // step back to the subject screen,
                                                            // where the download progress shows.
                                                            onRetrySection = screen.sourcePath?.let { p ->
                                                                {
                                                                    viewModel.redownloadSection(p)
                                                                    viewModel.goBack()
                                                                }
                                                            },
                                                            onOpenConceptUnit = { unitId ->
                                                                viewModel.openConceptUnit(unitId)
                                                            }
                                                        )
                                                        if (screen.english.isNotEmpty()) {
                                                            UworldLangToggle(
                                                                langAr = screen.uwLangAr,
                                                                onToggleLang = { ar ->
                                                                    viewModel.setUworldQuizLanguage(ar)
                                                                },
                                                                modifier = Modifier
                                                                    .align(Alignment.TopEnd)
                                                                    .padding(top = 64.dp, end = 16.dp)
                                                            )
                                                        }
                                                    }
                                                }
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
                                        }
                                    }
                                }
                            }
                        }
                    }
                    // Device-gate block dialog (M8): from requestTab or
                    // from the ViewModel quiz-entry check. Dismissing
                    // clears both sources so it cannot stick.
                    val gateMessage = gateDialogMessage ?: uiState.gateMessage
                    if (gateMessage != null) {
                        AlertDialog(
                            onDismissRequest = {
                                gateDialogMessage = null
                                viewModel.clearGateMessage()
                            },
                            title = { Text("المحتوى المحمي غير متاح", fontWeight = FontWeight.Bold) },
                            text = { Text(gateMessage, fontSize = 14.sp) },
                            confirmButton = {
                                TextButton(onClick = {
                                    gateDialogMessage = null
                                    viewModel.clearGateMessage()
                                }) {
                                    Text("حسنًا")
                                }
                            }
                        )
                    }
                    // Activation prompt overlay (Team 1 gating point):
                    // shown instead of switching to a restricted tab.
                    if (showActivationPrompt) {
                        ActivationPromptDialog(
                            onDismiss = {
                                showActivationPrompt = false
                                pendingTab = null
                                pendingDrawer = null
                            },
                            onActivated = {
                                showActivationPrompt = false
                                val target = pendingTab
                                pendingTab = null
                                val drawerTarget = pendingDrawer
                                pendingDrawer = null
                                // M5: uniform path — activation just
                                // succeeded, so requestTab switches.
                                // Detector fix (b4.5): a drawer target
                                // re-passes the device gate too (a
                                // debugger attached during the prompt
                                // window must not open a restricted
                                // drawer screen unchecked).
                                if (drawerTarget != null) {
                                    openRestrictedDrawer(drawerTarget)
                                } else if (target != null) {
                                    requestTab(target)
                                }
                            }
                        )
                    }
                }
            }
        }
    }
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
            Text(
                "انتهى التفعيل — هذا القسم يحتاج كود تفعيل ساريًا.",
                fontSize = 15.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            Spacer(modifier = Modifier.height(20.dp))
            Button(
                onClick = onOpenActivation,
                colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                shape = MaterialTheme.shapes.medium
            ) {
                Text("فتح شاشة التفعيل", fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.height(12.dp))
            TextButton(onClick = onBackHome) {
                Text("العودة إلى الرئيسية")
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
            Text(
                message,
                fontSize = 15.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            Spacer(modifier = Modifier.height(20.dp))
            Button(
                onClick = onBackHome,
                colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                shape = MaterialTheme.shapes.medium
            ) {
                Text("العودة إلى الرئيسية", fontWeight = FontWeight.Bold)
            }
        }
    }
}
