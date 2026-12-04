package sy.medpro.watani.ui.host

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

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
