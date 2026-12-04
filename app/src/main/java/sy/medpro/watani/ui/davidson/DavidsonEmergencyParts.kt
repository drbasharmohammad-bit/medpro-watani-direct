package sy.medpro.watani.ui.davidson

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import sy.medpro.watani.data.DavidsonLayerItemDto
import sy.medpro.watani.ui.theme.DarkMaroonBackground
import sy.medpro.watani.ui.theme.MaroonDeep

/**
 * The loader / ticker / stage helpers of [DavEmergencyRoom]
 * (moved verbatim — batch 5.8).
 */
@Composable
internal fun DavEmergencyLoader(
    model: DavEmergencyModel,
    reloadTick: Int,
    onStart: () -> Unit,
    onLoaded: (DavEmergencyLoad) -> Unit,
    onFailed: () -> Unit
) {
    LaunchedEffect(model.lang, model.chapter, reloadTick) {
        onStart()
        val loaded = withContext(Dispatchers.IO) {
            davLoadEmergency(model.store, model.lang, model.chapter)
        }
        when (loaded) {
            null -> onFailed()
            else -> onLoaded(loaded)
        }
    }
}

@Composable
internal fun DavEmergencyTicker(onTick: () -> Unit) {
    LaunchedEffect(Unit) {
        while (true) { delay(TICK_MS); onTick() }
    }
}

@Composable
internal fun DavEmergencyStage(
    model: DavEmergencyModel,
    state: DavDrillState,
    item: DavidsonLayerItemDto?,
    actions: DavDrillActions
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(MaroonDeep, DarkMaroonBackground)))
    ) {
        DavEmergencyColumn(model = model, state = state, item = item, actions = actions)
    }
}
