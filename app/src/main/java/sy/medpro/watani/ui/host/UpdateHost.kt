package sy.medpro.watani.ui.host

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch

/** The maintenance gate state (build 1.2.79): the flag plus the
 * retry that re-runs the config fetch (the «إعادة المحاولة»
 * button on the maintenance screen). */
internal class MaintenanceState(
    val active: Boolean,
    val onRetry: () -> Unit
)

/** The maintenance gate (build 1.2.79): initialised
 * SYNCHRONOUSLY from the persisted last-known maintenance flag
 * (offline semantics in data/MaintenanceStore — never learned
 * means not in maintenance), then refreshed from GET /v1/config
 * after every successful fetch — the effect runs once per cold
 * start, which is the app's config fetch point. The retry
 * re-runs the same fetch and re-reads the store, so flipping
 * the switch back to '0' restores entry without restarting. */
@Composable
// Catch convention (docs/CATCH_CONVENTION.md §1.1): documented keep —
// the config-fetch catch mirrors rememberUpdateRequired; a failure
// keeps the persisted last-known flag — fail-closed, refreshed on
// the next successful fetch.
@Suppress("SwallowedException", "TooGenericExceptionCaught")
internal fun rememberMaintenance(context: Context): MaintenanceState {
    var active by remember {
        mutableStateOf(sy.medpro.watani.data.MaintenanceStore.isActive(context))
    }
    val scope = rememberCoroutineScope()
    fun refresh() {
        scope.launch {
            try {
                sy.medpro.watani.data.AppVersionGate.refreshFromServer(context)
                active = sy.medpro.watani.data.MaintenanceStore.isActive(context)
            } catch (_: Exception) { }
        }
    }
    LaunchedEffect(Unit) { refresh() }
    return MaintenanceState(active, ::refresh)
}

/** The phase-2 min-version gate state (see MainActivity): initialised
 * SYNCHRONOUSLY from the persisted last-known minVersion (offline
 * semantics in data/AppVersionGate), then refreshed from
 * GET /v1/config after every successful fetch — the effect runs once
 * per cold start, which is the app's config fetch point. */
@Composable
// Catch convention (docs/CATCH_CONVENTION.md §1.1): documented keep — the
// config-fetch catch is the MainActivity class family cover, lost when
// this body left the class; a failure keeps the persisted last-known min-
// version floor — fail-closed, refreshed on the next successful fetch.
@Suppress("SwallowedException", "TooGenericExceptionCaught")
internal fun rememberUpdateRequired(context: Context): Boolean {
    var updateRequired by remember {
        mutableStateOf(sy.medpro.watani.data.AppVersionGate.isUpdateRequired(context))
    }
    LaunchedEffect(Unit) {
        try {
            updateRequired = sy.medpro.watani.data.AppVersionGate.refreshFromServer(context)
        } catch (_: Exception) { }
    }
    return updateRequired
}
