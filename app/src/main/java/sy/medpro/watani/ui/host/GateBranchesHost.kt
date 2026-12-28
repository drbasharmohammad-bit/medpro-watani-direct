package sy.medpro.watani.ui.host

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import sy.medpro.watani.ui.welcome.BrandIntroScreen

/** The pre-content gate branches of MainActivity's setContent
 * (update floor / brand intro / sign-in gate / one-time name ask),
 * in the original order; the signed-in content is [content]. */
@Composable
internal fun GateBranchesHost(
    state: GateBranchState,
    actions: GateBranchActions,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    when {
        // Build 1.2.79 — maintenance FIRST, before the update
        // floor: while the gateway says the app is under
        // maintenance, nobody reaches any other branch.
        state.maintenance -> {
        CompositionLocalProvider(LocalLayoutDirection provides sy.medpro.watani.data.AppLanguage.layoutDirection()) {
            sy.medpro.watani.ui.security.MaintenanceScreen(
                onRetry = actions.onMaintenanceRetry
            )
        }
        }
        state.updateRequired -> {
        CompositionLocalProvider(LocalLayoutDirection provides sy.medpro.watani.data.AppLanguage.layoutDirection()) {
            sy.medpro.watani.ui.security.UpdateRequiredScreen()
        }
        }
        state.showSplash -> {
        CompositionLocalProvider(LocalLayoutDirection provides sy.medpro.watani.data.AppLanguage.layoutDirection()) {
            BrandIntroScreen(onDone = actions.onSplashDone)
        }
        }
        state.currentUser == null -> {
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
        CompositionLocalProvider(LocalLayoutDirection provides sy.medpro.watani.data.AppLanguage.layoutDirection()) {
            sy.medpro.watani.ui.auth.SignInGate(
                onSignedIn = actions.onSignedIn
            )
        }
        }
        !state.nameGatePassed &&
            !sy.medpro.watani.data.ProfileNameStore.isNamePromptDone(context, state.currentUser?.uid) &&
            sy.medpro.watani.data.ProfileNameStore.savedName(context, state.currentUser?.uid) == null -> {
        // One-time name ask (build 1.2.5): an already
        // signed-in account that has no saved display name
        // yet sees the same gate card once — name only, no
        // Google step, no network, and continuing with an
        // empty field is allowed (the Google displayName is
        // stored as fallback). The prompt-done flag is set
        // by the gate itself, so it never reappears; daily
        // offline entry afterwards is the plain else branch.
        CompositionLocalProvider(LocalLayoutDirection provides sy.medpro.watani.data.AppLanguage.layoutDirection()) {
            sy.medpro.watani.ui.auth.SignInGate(
                existingUser = state.currentUser,
                onSignedIn = actions.onNameGatePassed
            )
        }
        }
        else -> content()
    }
}
