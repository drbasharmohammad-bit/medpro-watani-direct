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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import sy.medpro.watani.data.DavidsonAccess
import sy.medpro.watani.data.DavidsonStore
import sy.medpro.watani.data.DavidsonTermDto
import sy.medpro.watani.data.DavidsonUnitDto
import sy.medpro.watani.ui.WidthBreakpoints
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.SuccessGreen
import sy.medpro.watani.ui.theme.TextOnDark
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.screenBackdrop
import sy.medpro.watani.ui.theme.successInk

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
/** The unit player's fixed wiring, bundled so the player
 * composables stay within the parameter budget. */
class DavUnitModel(
    val store: DavidsonStore,
    val lang: String,
    val unitId: String,
    val startBlock: Int,
    val onBack: () -> Unit,
    val onNavigate: (DavDest) -> Unit
)

@Composable
fun DavidsonUnitScreen(model: DavUnitModel) {
    val lang = model.lang
    val unitId = model.unitId
    val strings = remember(lang) { DavStrings(lang) }
    var unit by remember(lang, unitId) { mutableStateOf<DavidsonUnitDto?>(null) }
    var failed by remember(lang, unitId) { mutableStateOf(false) }
    var reloadTick by remember(lang, unitId) { mutableStateOf(0) }
    LaunchedEffect(lang, unitId, reloadTick) {
        failed = false; unit = null
        val loaded = withContext(Dispatchers.IO) { model.store.loadUnit(lang, unitId) }
        if (loaded == null) {
            failed = true
        } else {
            unit = loaded
            // Build 1.2.59: warm this unit's figures in the
            // background, so a figure card reached by scrolling
            // renders its local file at once.
            withContext(Dispatchers.IO) { model.store.prefetchFigures(loaded) }
        }
    }
    Column(modifier = Modifier.fillMaxSize().background(screenBackdrop())) {
        when {
            failed -> {
                DavPlayerTopBar(strings = strings, title = sy.medpro.watani.data.tr(""), subtitle = sy.medpro.watani.data.tr(""), onBack = model.onBack)
                DavRetryBlock(strings.loadFailedUnit, strings.retry) { reloadTick++ }
            }
            unit == null -> {
                DavPlayerTopBar(strings = strings, title = sy.medpro.watani.data.tr(""), subtitle = sy.medpro.watani.data.tr(""), onBack = model.onBack)
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = brandInk())
                }
            }
            else -> DavUnitBody(model, unit!!)
        }
    }
}

@Composable
private fun DavUnitBody(model: DavUnitModel, unit: DavidsonUnitDto) {
    val store = model.store
    val lang = model.lang
    val startBlock = model.startBlock
    val onBack = model.onBack
    val onNavigate = model.onNavigate
    val strings = remember(lang) { DavStrings(lang) }
    val unitId = unit.id.orEmpty()
    val blocks = unit.blocks.orEmpty()
    val terms = unit.terms.orEmpty()
    val checks = unit.checks.orEmpty()
    val start = startBlock.coerceIn(0, maxOf(0, blocks.size - 1))
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = start + 1)
    var current by remember(unitId) { mutableStateOf(start) }
    var term by remember { mutableStateOf<DavidsonTermDto?>(null) }
    var checkChosen by remember(unitId) { mutableStateOf<Map<Int, Int>>(emptyMap()) }
    DavTrackReadingPosition(model, listState, blocks, unitId) { current = it }
    val filled = davFilledSegments(current, blocks.size)
    Column(modifier = Modifier.fillMaxSize()) {
        DavUnitTopBar(strings, unit.chapterTitle ?: unitId, strings.unitRowTitle + " · " + strings.blockOf(current + 1, blocks.size), onBack)
        // Tablet 1.2.75: the reading column is capped at
        // READING_MAX (880 dp) and centred, so unit text never
        // stretches to ~1168 dp lines on a landscape tablet.
        // The top bar and bottom action bar stay full-width.
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
        DavSegmentsBar(filled)
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .widthIn(max = WidthBreakpoints.READING_MAX)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "sp-top") { Spacer(Modifier.height(6.dp)) }
            itemsIndexed(blocks, key = { i, _ -> "b" + i }) { i, block ->
                Column {
                    DavidsonBlockView(block, strings, terms, store) { term = it }
                    for (ci in DavidsonAccess.checkIndicesForBlock(checks, i)) {
                        Spacer(Modifier.height(14.dp))
                        DavCheckCard(
                            check = checks[ci],
                            strings = strings,
                            chosen = checkChosen[ci]
                        ) { oi -> checkChosen = checkChosen + (ci to oi) }
                    }
                }
            }
            davFinaleItems(unit = unit, strings = strings, lang = lang, unitId = unitId, onNavigate = onNavigate)
        }
        } // end centred reading column
        DavBottomBar(unit = unit, strings = strings, onNavigate = onNavigate)
    }
    term?.let { DavTermDialog(it, strings) { term = null } }
}

/** How many of the progress segments are filled for the current
 * block: the (current + 1)th of [blockCount], rounded up. */
private fun davFilledSegments(current: Int, blockCount: Int): Int {
    return if (blockCount == 0) 0 else {
        ((current + 1) * SEGMENTS + blockCount - 1) / blockCount
    }
}

/** The progress segments bar above the reading column. */
@Composable
private fun DavSegmentsBar(filled: Int) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = WidthBreakpoints.READING_MAX)
            .padding(horizontal = 16.dp)
    ) {
        DavSegments(filled = filled, total = SEGMENTS)
    }
}

/**
 * The reading position follows the first visible BLOCK (items
 * are keyed "b<index>"), so the in-reading checks and the
 * finale items never shift the block accounting.
 */
@Composable
private fun DavTrackReadingPosition(
    model: DavUnitModel,
    listState: LazyListState,
    blocks: List<sy.medpro.watani.data.DavidsonBlockDto>,
    unitId: String,
    onBlock: (Int) -> Unit
) {
    val store = model.store
    val lang = model.lang
    LaunchedEffect(listState, unitId) {
        snapshotFlow {
            listState.layoutInfo.visibleItemsInfo
                .firstOrNull { (it.key as? String)?.startsWith("b") == true }
                ?.key as? String
        }
            .distinctUntilChanged()
            .collect { key ->
                val idx = key?.removePrefix("b")?.toIntOrNull() ?: return@collect
                onBlock(idx)
                val title = blocks.getOrNull(idx)?.title
                withContext(Dispatchers.IO) {
                    store.recordReading(lang, unitId, idx, title)
                    store.recordLastStop(lang, "unit|" + unitId + "|" + idx + "|" + title.orEmpty())
                }
            }
    }
}

/** The unit's finale: the big-case card, then the related chapters. */
private fun LazyListScope.davFinaleItems(
    unit: DavidsonUnitDto,
    strings: DavStrings,
    lang: String,
    unitId: String,
    onNavigate: (DavDest) -> Unit
) {
    val bigSteps = unit.bigCase?.steps.orEmpty()
    if (bigSteps.isNotEmpty()) {
        item(key = "finale-case") {
            DavFinaleCaseCard(strings = strings, stepsCount = bigSteps.size) {
                onNavigate(DavDest.BigCase(lang, unitId))
            }
        }
    }
    val related = unit.related.orEmpty()
    if (related.isNotEmpty()) {
        item(key = "finale-related") {
            DavRelatedSection(related = related, strings = strings) { relUnitId ->
                onNavigate(DavDest.Unit(lang, relUnitId, 0))
            }
        }
    }
    item(key = "sp-end") { Spacer(Modifier.height(10.dp)) }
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
                Text(sy.medpro.watani.data.tr(title),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = brandInk(),
                    maxLines = 2,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
            }
            if (subtitle.isNotBlank()) {
                Text(sy.medpro.watani.data.tr(subtitle), fontSize = 12.5.sp, color = davMuted())
            }
        }
        if (title.isNotBlank()) {
            DavPill(strings.offlineOkChip, SuccessGreen.copy(alpha = CHIP_BG_ALPHA), successInk())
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
            .background(MaterialTheme.colorScheme.surface)
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        val cards = unit.cards.orEmpty()
        if (cards.isNotEmpty()) {
            DavBottomTile(
                DavTileSpec(Icons.Filled.Layers, strings.cardsTile, cards.size.toString(), false),
                modifier = Modifier.weight(1f)
            ) { onNavigate(DavDest.Cards(lang, unitId)) }
        }
        val steps = unit.case?.steps.orEmpty()
        if (steps.isNotEmpty()) {
            DavBottomTile(
                DavTileSpec(Icons.Filled.Assignment, strings.caseTile, strings.stepsLabel(steps.size), false),
                modifier = Modifier.weight(1f)
            ) { onNavigate(DavDest.Case(lang, unitId)) }
        }
        val exit = unit.exitTest.orEmpty()
        if (exit.isNotEmpty()) {
            DavBottomTile(
                DavTileSpec(Icons.Filled.Quiz, strings.exitTile, strings.exitSubLabel(exit.size), true),
                modifier = Modifier.weight(1f)
            ) { onNavigate(DavDest.Exit(lang, unitId)) }
        }
        val zubda = unit.zubda.orEmpty()
        if (zubda.isNotEmpty()) {
            DavBottomTile(
                DavTileSpec(Icons.Filled.Star, strings.zubdaTile, strings.zubdaSub(zubda.size), false),
                modifier = Modifier.weight(1f)
            ) { onNavigate(DavDest.Zubda(lang, unitId)) }
        }
    }
}

private data class DavTileSpec(
    val icon: ImageVector,
    val label: String,
    val sub: String,
    val maroon: Boolean
)

@Composable
private fun DavBottomTile(spec: DavTileSpec, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val bg = if (spec.maroon) MaroonPrimary
        else MaterialTheme.colorScheme.surfaceVariant
    val fg = if (spec.maroon) TextOnDark else davInk()
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .clickable { onClick() }
            .padding(vertical = 10.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(spec.icon, contentDescription = null, tint = fg, modifier = Modifier.size(20.dp))
        Spacer(Modifier.height(4.dp))
        Text(sy.medpro.watani.data.tr(spec.label), fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = fg, maxLines = 1)
        Text(spec.sub, fontSize = 11.sp, color = fg, maxLines = 1)
    }
}

/** The unit player's top bar: chapter title + «block x of y». */
@Composable
private fun DavUnitTopBar(strings: DavStrings, title: String, subtitle: String, onBack: () -> Unit) {
    DavPlayerTopBar(strings = strings, title = title, subtitle = subtitle, onBack = onBack)
}
