package sy.medpro.watani.ui.davidson

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import sy.medpro.watani.data.DavidsonAccess
import sy.medpro.watani.data.DavidsonLayerDto
import sy.medpro.watani.data.DavidsonLayerItemDto
import sy.medpro.watani.data.DavidsonStore
import sy.medpro.watani.ui.theme.DarkMaroonBackground
import sy.medpro.watani.ui.theme.DarkMaroonSurface
import sy.medpro.watani.ui.theme.DarkMaroonSurfaceVariant
import sy.medpro.watani.ui.theme.ErrorRed
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.GoldAccentDark
import sy.medpro.watani.ui.theme.MaroonContainer
import sy.medpro.watani.ui.theme.MaroonDeep
import sy.medpro.watani.ui.theme.MaroonInk
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.RoseSurface
import sy.medpro.watani.ui.theme.RoseSurfaceVariant
import sy.medpro.watani.ui.theme.SuccessGreen
import sy.medpro.watani.ui.theme.TextOnDark
import sy.medpro.watani.ui.theme.TextPrimary

private const val TICK_MS = 1000L
private const val SECONDS_PER_MINUTE = 60
private const val ALPHA_TEXT = 0.75f
private const val ALPHA_FOOTER = 0.6f
private const val ALPHA_KNOWN_BG = 0.15f

private class DavEmergencyModel(
    val store: DavidsonStore,
    val lang: String,
    val strings: DavStrings,
    val onBack: () -> Unit
)

private data class DavDrillState(
    val layer: DavidsonLayerDto?,
    val failed: Boolean,
    val idx: Int,
    val revealed: Boolean,
    val seconds: Int,
    val known: Set<Int>,
    val review: Set<Int>
)

private class DavDrillActions(
    val onReveal: () -> Unit,
    val onAssess: (Boolean) -> Unit,
    val onNext: () -> Unit
)

private data class DavEmergencyLoad(
    val layer: DavidsonLayerDto,
    val known: Set<Int>,
    val review: Set<Int>,
    val startIdx: Int
)

/** Loads the emergency layer with the recorded assessments;
 * the room opens at the first drill not yet assessed. */
private suspend fun davLoadEmergency(store: DavidsonStore, lang: String): DavEmergencyLoad? {
    val loaded = store.loadLayer(lang, DavidsonAccess.EMERGENCY_FILE) ?: return null
    val known = store.drillKnown(lang)
    val review = store.drillReview(lang)
    val total = loaded.items.orEmpty().size
    val startIdx = (0 until total).firstOrNull { it !in known && it !in review } ?: 0
    return DavEmergencyLoad(loaded, known, review, startIdx)
}

/**
 * Build 1.2.57 — the immersive emergency mode of the approved
 * mockup (no counterpart in First Aid): a dark maroon room, a
 * live session timer, the chapter's emergency drills one at a
 * time — read the prompt, reveal the book's own answer, then
 * honestly assess yourself (أعرفها تمامًا / راجعها معي لاحقًا).
 * Assessments persist per track and feed the track home's
 * journey progress.
 */
@Composable
fun DavidsonEmergencyScreen(store: DavidsonStore, lang: String, onBack: () -> Unit) {
    val strings = remember(lang) { DavStrings(lang) }
    val model = remember(store, lang) { DavEmergencyModel(store, lang, strings, onBack) }
    DavEmergencyRoom(model)
}

@Composable
private fun DavEmergencyRoom(model: DavEmergencyModel) {
    val store = model.store
    val lang = model.lang
    var layer by remember(lang) { mutableStateOf<DavidsonLayerDto?>(null) }
    var failed by remember(lang) { mutableStateOf(false) }
    var idx by remember(lang) { mutableStateOf(0) }
    var revealed by remember(lang) { mutableStateOf(false) }
    var seconds by remember(lang) { mutableStateOf(0) }
    var known by remember(lang) { mutableStateOf<Set<Int>>(emptySet()) }
    var review by remember(lang) { mutableStateOf<Set<Int>>(emptySet()) }
    LaunchedEffect(lang) {
        val loaded = withContext(Dispatchers.IO) { davLoadEmergency(store, lang) }
        if (loaded == null) {
            failed = true
        } else {
            layer = loaded.layer
            known = loaded.known
            review = loaded.review
            idx = loaded.startIdx
        }
    }
    LaunchedEffect(Unit) {
        while (true) { delay(TICK_MS); seconds++ }
    }
    val items = layer?.items.orEmpty()
    val actions = DavDrillActions(
        onReveal = { revealed = true },
        onAssess = { isKnown ->
            store.recordDrill(lang, idx, isKnown)
            known = store.drillKnown(lang)
            review = store.drillReview(lang)
            val next = (0 until items.size).firstOrNull { it !in (known + review) }
            if (next != null) {
                idx = next
                revealed = false
                store.recordLastStop(lang, "emergency|" + next + "|" + model.strings.drillOf(next + 1, items.size))
            }
        },
        onNext = {
            val next = idx + 1
            if (next < items.size) {
                idx = next
                revealed = false
            } else {
                model.onBack()
            }
        }
    )
    val state = DavDrillState(layer, failed, idx, revealed, seconds, known, review)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(MaroonDeep, DarkMaroonBackground)))
    ) {
        DavEmergencyColumn(model = model, state = state, actions = actions)
    }
}

@Composable
private fun DavEmergencyColumn(model: DavEmergencyModel, state: DavDrillState, actions: DavDrillActions) {
    val strings = model.strings
    val items = state.layer?.items.orEmpty()
    val item = items.getOrNull(state.idx)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            DavBackButton(onClick = model.onBack, dark = true)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    strings.emergencyModeLabel,
                    color = GoldAccent,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    state.layer?.title ?: strings.emergencyRowTitle,
                    color = TextOnDark,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        Spacer(Modifier.height(18.dp))
        when {
            state.failed -> Text(strings.layerUnavailable, color = TextOnDark)
            state.layer == null -> CircularProgressIndicator(color = GoldAccent)
            item == null -> Text(strings.allDrillsDone, color = TextOnDark)
            else -> DavEmergencyBody(strings = strings, state = state, item = item, total = items.size, actions = actions)
        }
    }
}

@Composable
private fun DavEmergencyBody(
    strings: DavStrings,
    state: DavDrillState,
    item: DavidsonLayerItemDto,
    total: Int,
    actions: DavDrillActions
) {
    Column {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(14.dp))
                .background(DarkMaroonSurfaceVariant)
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Timer, contentDescription = null, tint = GoldAccent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    davFormatTime(state.seconds),
                    color = TextOnDark,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        DavSegments(filled = (state.known + state.review).size, total = total, dark = true)
        Spacer(Modifier.height(10.dp))
        Text(
            strings.drillOf(state.idx + 1, total) + " · " + strings.drillsTagline,
            color = Color.White.copy(alpha = ALPHA_TEXT),
            fontSize = 12.5.sp
        )
        Spacer(Modifier.height(14.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(DarkMaroonSurfaceVariant)
                .padding(18.dp)
        ) {
            Column {
                Text(
                    strings.currentDrillLabel,
                    color = GoldAccent,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(8.dp))
                Text(item.title.orEmpty(), color = TextOnDark, fontSize = 16.sp, lineHeight = 24.sp)
            }
        }
        Spacer(Modifier.height(14.dp))
        DavDrillCard(item = item, strings = strings, idx = state.idx, revealed = state.revealed, actions = actions)
        Spacer(Modifier.height(14.dp))
        DavEmergencyStats(strings = strings, state = state, total = total)
        Spacer(Modifier.height(16.dp))
        DavEmergencyFooter(strings = strings, state = state, total = total, onNext = actions.onNext)
    }
}

@Composable
private fun DavDrillCard(
    item: DavidsonLayerItemDto,
    strings: DavStrings,
    idx: Int,
    revealed: Boolean,
    actions: DavDrillActions
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = RoseSurface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            val ref = item.box?.takeIf { it.isNotBlank() } ?: DavidsonAccess.boxRefOf(item.title)
            Text(
                strings.drillWord + " " + (idx + 1) +
                    (ref?.let { " — " + strings.bookBox + " " + it } ?: ""),
                color = GoldAccentDark,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(12.dp))
            if (!revealed) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaroonPrimary)
                        .clickable { actions.onReveal() }
                        .padding(14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(strings.revealAnswer, color = TextOnDark, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            } else {
                DavAnswerBlock(item = item, strings = strings, onAssess = actions.onAssess)
            }
        }
    }
}

@Composable
private fun DavAnswerBlock(item: DavidsonLayerItemDto, strings: DavStrings, onAssess: (Boolean) -> Unit) {
    Column {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(MaroonContainer)
                .padding(14.dp)
        ) {
            Column {
                Text(strings.answerLabel, fontWeight = FontWeight.Bold, color = MaroonInk, fontSize = 14.sp)
                Spacer(Modifier.height(6.dp))
                Text(item.text.orEmpty(), color = TextPrimary, fontSize = 14.5.sp, lineHeight = 22.sp)
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(SuccessGreen.copy(alpha = ALPHA_KNOWN_BG))
                    .clickable { onAssess(true) }
                    .padding(12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(strings.knowIt, color = SuccessGreen, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(RoseSurfaceVariant)
                    .clickable { onAssess(false) }
                    .padding(12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(strings.reviewLater, color = ErrorRed, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun DavEmergencyStats(strings: DavStrings, state: DavDrillState, total: Int) {
    val cells = listOf(
        (state.idx + 1).toString() + "/" + total to strings.currentDrillLabel,
        davFormatTime(state.seconds) to strings.statElapsed,
        state.known.size.toString() to strings.statKnown,
        state.review.size.toString() to strings.statReview
    )
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        for ((value, label) in cells) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(DarkMaroonSurface)
                    .padding(vertical = 10.dp, horizontal = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(value, color = TextOnDark, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(
                    label,
                    color = Color.White.copy(alpha = ALPHA_TEXT),
                    fontSize = 11.sp,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun DavEmergencyFooter(strings: DavStrings, state: DavDrillState, total: Int, onNext: () -> Unit) {
    Column {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(GoldAccent)
                .clickable { onNext() }
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                if (state.idx < total - 1) strings.nextDrill else strings.finishDrills,
                color = MaroonInk,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
        }
        if ((state.known + state.review).size >= total) {
            Spacer(Modifier.height(10.dp))
            Text(
                strings.allDrillsDone,
                color = GoldAccent,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            strings.drillsFooter,
            color = Color.White.copy(alpha = ALPHA_FOOTER),
            fontSize = 12.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

private fun davFormatTime(totalSeconds: Int): String {
    val minutes = totalSeconds / SECONDS_PER_MINUTE
    val secs = totalSeconds % SECONDS_PER_MINUTE
    return minutes.toString().padStart(2, '0') + ":" + secs.toString().padStart(2, '0')
}
