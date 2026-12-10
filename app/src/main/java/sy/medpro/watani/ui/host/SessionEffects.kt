package sy.medpro.watani.ui.host

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import sy.medpro.watani.DEFERRED_POST_ENTRY_MS
import sy.medpro.watani.data.ClinicalCaseDto
import sy.medpro.watani.data.DownloadedSectionEntity
import sy.medpro.watani.ui.viewmodel.AppTab
import sy.medpro.watani.ui.viewmodel.MainViewModel

/** The two prompt collectors of MainActivity's setContent:
 * the gateway revocation event (M3) and the quiz-entry
 * activation request (M4/M8) both open the activation prompt. */
@Composable
internal fun PromptEffects(viewModel: MainViewModel, onShowPrompt: () -> Unit) {
    // Gateway revocation event (M3): any repository fetch that
    // gets 401/403 clears + wipes and emits here; the prompt
    // opens even when the user is deep in a restricted screen.
    LaunchedEffect(Unit) {
        sy.medpro.watani.data.WorkerActivationApi.activationLostEvents.collect {
            viewModel.refreshDownloadedSections()
            onShowPrompt()
        }
    }

    // Quiz-entry activation request (M4/M8): a restricted
    // quiz tapped without a live activation opens the prompt
    // instead of the quiz (see MainViewModel.openTopicQuiz).
    LaunchedEffect(Unit) {
        viewModel.activationPromptRequests.collect {
            onShowPrompt()
        }
    }
}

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
@Composable
// Catch convention (docs/CATCH_CONVENTION.md §1.1): documented keep — the
// user-sync catch is the MainActivity class family cover, lost when this
// body left the class; the sync is best-effort bookkeeping after sign-in
// and a failure changes no gate or content state.
@Suppress("SwallowedException", "TooGenericExceptionCaught")
internal fun SignInSyncEffect(context: Context, user: FirebaseUser?) {
    LaunchedEffect(user) {
        if (user != null) {
            kotlinx.coroutines.coroutineScope {
                val restore = async { restoreActivationIfNeeded(context, user) }
                val syncUser = async {
                    try {
                        sy.medpro.watani.data.WataniGatewaySync.ensureAndSyncUser(context, user)
                    } catch (_: Exception) { }
                }
                val revocation = async { checkRevocationQuietly(context) }
                restore.await()
                syncUser.await()
                revocation.await()
            }
        }
    }
}

// Catch convention (docs/CATCH_CONVENTION.md §1.1): documented keep — the
// restore catch is the MainActivity class family cover, lost when this
// body left the class; a failed restore leaves the account un-restored for
// this session and the activation prompt path stays available — fail-
// closed.
@Suppress("SwallowedException", "TooGenericExceptionCaught")
private suspend fun restoreActivationIfNeeded(context: Context, user: FirebaseUser) {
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
    if (!sy.medpro.watani.data.WorkerActivationApi.isActivated(context)) {
        try {
            sy.medpro.watani.data.WorkerActivationApi.tryRestoreActivation(context, user)
        } catch (_: Exception) { }
    }
}

// Catch convention (docs/CATCH_CONVENTION.md §1.1): documented keep — the
// revocation catch is the MainActivity class family cover, lost when this
// body left the class; the check is connectivity-gated and throttled
// inside the API, and a failed check never cancels anything.
@Suppress("SwallowedException", "TooGenericExceptionCaught")
private suspend fun checkRevocationQuietly(context: Context) {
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
    try { sy.medpro.watani.data.WorkerActivationApi.checkRevocationIfOnline(context) } catch (_: Exception) { }
}

@Composable
// Catch convention (docs/CATCH_CONVENTION.md §1.1): documented keep — the
// FCM upload catch is the MainActivity class family cover, lost when this
// body left the class; the token upload is deferred best-effort (deduped
// inside) and a failure is retried on a later entry.
@Suppress("SwallowedException", "TooGenericExceptionCaught")
internal fun FcmUploadEffect(context: Context, user: FirebaseUser?) {
    // 1.2.70 S4 (deferred): FCM token upload — not
    // needed for the first interaction; fires a few
    // seconds after entry instead of inside the
    // sign-in chain (deduped inside; best-effort).
    LaunchedEffect(user) {
        if (user != null) {
            kotlinx.coroutines.delay(DEFERRED_POST_ENTRY_MS)
            try { sy.medpro.watani.data.WorkerActivationApi.uploadFcmToken(context) } catch (_: Exception) { }
        }
    }
}

/** POST_NOTIFICATIONS (Android 13+): ask once after sign-in. */
@Composable
internal fun NotifPermissionEffect(
    context: Context,
    prefs: SharedPreferences,
    user: FirebaseUser?
) {
    // POST_NOTIFICATIONS (Android 13+): ask once after
    // sign-in, never blocking activation or content —
    // denial only means no system notifications; the
    // in-app notification list keeps working.
    val notificationPermissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { }
    LaunchedEffect(user) {
        // C8: ask for the notification permission exactly once.
        val shouldAskNotificationPermission = user != null &&
            android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
            androidx.core.content.ContextCompat.checkSelfPermission(
                context, android.Manifest.permission.POST_NOTIFICATIONS
            ) != android.content.pm.PackageManager.PERMISSION_GRANTED &&
            !prefs.getBoolean("notif_perm_asked", false)
        if (shouldAskNotificationPermission) {
            prefs.edit().putBoolean("notif_perm_asked", true).apply()
            notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

@Composable
internal fun ActivationLossEffect(
    viewModel: MainViewModel,
    currentTab: AppTab,
    onCloseDrawerScreen: () -> Unit
) {
    // M4: on activation loss, close restricted UI state
    // too — an open quiz keeps its questions in memory,
    // and the wipe only deletes files. (The outer
    // collector above opens the prompt; this one resets
    // the screens underneath it.)
    LaunchedEffect(Unit) {
        sy.medpro.watani.data.WorkerActivationApi.activationLostEvents.collect {
            onCloseDrawerScreen()
            viewModel.navigateToHome()
            // C9: the bank-family tabs reset to HOME on activation loss.
            val isBankFamilyTab = currentTab == AppTab.BANK ||
                currentTab == AppTab.UNIVERSITIES ||
                currentTab == AppTab.UWORLD ||
                currentTab == AppTab.LIBRARY
            if (isBankFamilyTab) {
                viewModel.setTab(AppTab.HOME)
            }
        }
    }
}

/** The cases-list load + silent-refresh effect (cache audit
 * fix F7, 1.2.45): re-reads the on-disk cases envelope on every
 * registry change and fires the standard silent refresh. */
@Composable
internal fun CasesSyncEffect(
    viewModel: MainViewModel,
    downloadedSections: List<DownloadedSectionEntity>,
    currentCases: List<ClinicalCaseDto>,
    onCasesList: (List<ClinicalCaseDto>) -> Unit
) {
    LaunchedEffect(downloadedSections) {
        val casesEnv = viewModel.getCasesEnvelope()
        onCasesList(casesEnv?.cases ?: emptyList())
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
                    onCasesList(viewModel.getCasesEnvelope()?.cases ?: currentCases)
                }
            }
        }
    }

}

@Composable
internal fun WidgetRouteEffect(actions: WidgetRouteActions) {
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
                    actions.openToolOrDrawer(destination.title)
                } else {
                    actions.onDrawerScreen(destination.title)
                }
            }
            is sy.medpro.watani.ui.widget.WidgetDestination.Tab -> actions.requestTab(destination.tab)
            sy.medpro.watani.ui.widget.WidgetDestination.MistakesReview -> {
                actions.onMistakesReview()
                // 1.2.82: the merged «أخطائي» opens on the
                // spaced-review tab and auto-starts the session.
                actions.onDrawerScreen("أخطائي")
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
}
