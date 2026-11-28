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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext
import sy.medpro.watani.data.DavidsonStore
import sy.medpro.watani.data.DavidsonTermDto
import sy.medpro.watani.data.DavidsonUnitDto
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.RoseBackground
import sy.medpro.watani.ui.theme.RoseSurface
import sy.medpro.watani.ui.theme.RoseSurfaceVariant
import sy.medpro.watani.ui.theme.SuccessGreen
import sy.medpro.watani.ui.theme.TextOnDark
import sy.medpro.watani.ui.theme.TextPrimary
import sy.medpro.watani.ui.theme.TextSecondary

private const val SEGMENTS = 10
private const val CHIP_BG_ALPHA = 0.12f

/**
 * Build 1.2.57 — the deep unit player of the approved mockup:
 * a slim header with the live block position and a segmented
 * progress bar, the unit's blocks in the rich renderers, and a
 * fixed bottom bar into the review cards, the branching case
 * and the exit test. Reading position is recorded as the
 * student scrolls, so the track home can offer «أكمل من حيث
 * توقفت» truthfully.
 */
@Composable
fun DavidsonUnitScreen(
    store: DavidsonStore,
    lang: String,
    unitId: String,
    startBlock: Int,
    onBack: () -> Unit,
    onNavigate: (DavDest) -> Unit
) {
    val strings = remember(lang) { DavStrings(lang) }
    var unit by remember(lang, unitId) { mutableStateOf<DavidsonUnitDto?>(null) }
    var failed by remember(lang, unitId) { mutableStateOf(false) }
    LaunchedEffect(lang, unitId) {
        val loaded = withContext(Dispatchers.IO) { store.loadUnit(lang, unitId) }
        if (loaded == null) failed = true else unit = loaded
    }
    Column(modifier = Modifier.fillMaxSize().background(RoseBackground)) {
        when {
            failed -> {
                DavPlayerTopBar(strings = strings, title = "", subtitle = "", onBack = onBack)
                Text(
                    strings.loadFailedUnit,
                    modifier = Modifier.padding(16.dp),
                    color = TextPrimary
                )
            }
            unit == null -> {
                DavPlayerTopBar(strings = strings, title = "", subtitle = "", onBack = onBack)
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaroonPrimary)
                }
            }
            else -> DavUnitBody(store, lang, unit!!, startBlock, onBack, onNavigate)
        }
    }
}

@Composable
private fun DavUnitBody(
    store: DavidsonStore,
    lang: String,
    unit: DavidsonUnitDto,
    startBlock: Int,
    onBack: () -> Unit,
    onNavigate: (DavDest) -> Unit
) {
    val strings = remember(lang) { DavStrings(lang) }
    val unitId = unit.id.orEmpty()
    val blocks = unit.blocks.orEmpty()
    val terms = unit.terms.orEmpty()
    val start = startBlock.coerceIn(0, maxOf(0, blocks.size - 1))
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = start)
    var current by remember(unitId) { mutableStateOf(start) }
    var term by remember { mutableStateOf<DavidsonTermDto?>(null) }
    LaunchedEffect(listState, unitId) {
        snapshotFlow { listState.firstVisibleItemIndex }
            .distinctUntilChanged()
            .collect { idx ->
                current = idx
                val title = blocks.getOrNull(idx)?.title
                withContext(Dispatchers.IO) {
                    store.recordReading(lang, unitId, idx, title)
                    store.recordLastStop(lang, "unit|" + unitId + "|" + idx + "|" + title.orEmpty())
                }
            }
    }
    val filled = if (blocks.isEmpty()) 0 else {
        ((current + 1) * SEGMENTS + blocks.size - 1) / blocks.size
    }
    Column(modifier = Modifier.fillMaxSize()) {
        DavPlayerTopBar(
            strings = strings,
            title = unit.chapterTitle ?: unitId,
            subtitle = strings.unitRowTitle + " · " + strings.blockOf(current + 1, blocks.size),
            onBack = onBack
        )
        Box(modifier = Modifier.padding(horizontal = 16.dp)) {
            DavSegments(filled = filled, total = SEGMENTS)
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item { Spacer(Modifier.height(6.dp)) }
            items(blocks) { block ->
                DavidsonBlockView(block, strings, terms) { term = it }
            }
            item { Spacer(Modifier.height(10.dp)) }
        }
        DavBottomBar(unit = unit, strings = strings, onNavigate = onNavigate)
    }
    term?.let { DavTermDialog(it, strings) { term = null } }
}

@Composable
private fun DavPlayerTopBar(
    strings: DavStrings,
    title: String,
    subtitle: String,
    onBack: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        DavBackButton(onClick = onBack)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            if (title.isNotBlank()) {
                Text(
                    title,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaroonPrimary,
                    maxLines = 1
                )
            }
            if (subtitle.isNotBlank()) {
                Text(subtitle, fontSize = 12.5.sp, color = TextSecondary)
            }
        }
        if (title.isNotBlank()) {
            DavPill(strings.offlineOkChip, SuccessGreen.copy(alpha = CHIP_BG_ALPHA), SuccessGreen)
        }
    }
}

@Composable
private fun DavBottomBar(
    unit: DavidsonUnitDto,
    strings: DavStrings,
    onNavigate: (DavDest) -> Unit
) {
    val lang = unit.lang.orEmpty()
    val unitId = unit.id.orEmpty()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(RoseSurface)
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        val cards = unit.cards.orEmpty()
        if (cards.isNotEmpty()) {
            DavBottomTile(
                icon = Icons.Filled.Layers,
                label = strings.cardsTile,
                sub = cards.size.toString(),
                maroon = false,
                modifier = Modifier.weight(1f)
            ) { onNavigate(DavDest.Cards(lang, unitId)) }
        }
        val steps = unit.case?.steps.orEmpty()
        if (steps.isNotEmpty()) {
            DavBottomTile(
                icon = Icons.Filled.Assignment,
                label = strings.caseTile,
                sub = strings.stepsLabel(steps.size),
                maroon = false,
                modifier = Modifier.weight(1f)
            ) { onNavigate(DavDest.Case(lang, unitId)) }
        }
        val exit = unit.exitTest.orEmpty()
        if (exit.isNotEmpty()) {
            DavBottomTile(
                icon = Icons.Filled.Quiz,
                label = strings.exitTile,
                sub = strings.exitSubLabel(exit.size),
                maroon = true,
                modifier = Modifier.weight(1f)
            ) { onNavigate(DavDest.Exit(lang, unitId)) }
        }
    }
}

@Composable
private fun DavBottomTile(
    icon: ImageVector,
    label: String,
    sub: String,
    maroon: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val bg = if (maroon) MaroonPrimary else RoseSurfaceVariant
    val fg = if (maroon) TextOnDark else TextPrimary
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .clickable { onClick() }
            .padding(vertical = 10.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(20.dp))
        Spacer(Modifier.height(4.dp))
        Text(label, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = fg, maxLines = 1)
        Text(sub, fontSize = 11.sp, color = fg, maxLines = 1)
    }
}
