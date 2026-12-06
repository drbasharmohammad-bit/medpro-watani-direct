package sy.medpro.watani.ui.davidson

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import sy.medpro.watani.data.DavidsonAccess
import sy.medpro.watani.data.DavidsonChapterDto
import sy.medpro.watani.data.DavidsonLayerDto
import sy.medpro.watani.data.DavidsonStore
import sy.medpro.watani.data.DavidsonUnitDto
import sy.medpro.watani.data.DavidsonUnitSummaryDto
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.MaroonDark
import sy.medpro.watani.ui.CenteredContent
import sy.medpro.watani.ui.WidthBreakpoints
import sy.medpro.watani.ui.isExpandedWidth
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.TextOnDark
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.screenBackdrop

private const val HERO_CHIP_ALPHA = 0.18f
private const val ROW_EMERGENCY_INDEX = 3

/** The chapter screen's fixed wiring, bundled like the track
 * screen's model (the section host builds it). */
class DavChapterModel(
    val store: DavidsonStore,
    val lang: String,
    val strings: DavStrings,
    val onNavigate: (DavDest) -> Unit,
    val onOpenPdf: (File, String) -> Unit
)

private data class DavLoadedChapter(
    val chapterDto: DavidsonChapterDto,
    val units: List<DavidsonUnitDto>,
    val layers: Map<String, DavidsonLayerDto>,
    val downloaded: Boolean
)

private data class DavChapterState(
    val problemsSeen: Int,
    val problemsTotal: Int,
    val skillsSeen: Int,
    val skillsTotal: Int,
    val blocksRead: Int,
    val totalBlocks: Int,
    val exitPassed: Boolean,
    val drillsDone: Int,
    val drillsTotal: Int,
    val caseDone: Int,
    val caseTotal: Int,
    val termsTotal: Int,
    val percent: Int,
    val chapter: Int?,
    val pages: String?,
    val title: String?,
    val offlineReady: Boolean,
    val unitIds: List<String>,
    val continueUnitId: String,
    // 1.2.75: the continue unit's own progress, so its journey
    // row resumes at the saved block (see DavJourneyRows).
    val continueBlocksRead: Int,
    val continueIsDone: Boolean
)

/**
 * Build 1.2.60 — one chapter's home, reached from the course
 * map: the approved mockup's shape (maroon hero with the
 * progress ring and the resume pill, the patient's-journey
 * rows in Davidson's own order, the chapter kit with real
 * counts), generalised from the phase-0 single unit to any
 * chapter: the journey's layers are filtered to this chapter,
 * the unit row continues the chapter's first unfinished unit,
 * and a multi-unit chapter lists its units below the journey.
 * Every number is computed from the loaded content and the
 * student's recorded progress — nothing is dressed up.
 */
@Composable
fun DavidsonChapterScreen(
    model: DavChapterModel,
    chapter: Int,
    onBack: () -> Unit
) {
    val store = model.store
    val lang = model.lang
    val strings = model.strings
    var loaded by remember(lang, chapter) { mutableStateOf<DavLoadedChapter?>(null) }
    var failed by remember(lang, chapter) { mutableStateOf(false) }
    var reloadTick by remember(lang, chapter) { mutableStateOf(0) }
    LaunchedEffect(lang, chapter, reloadTick) {
        failed = false; loaded = null
        val result = withContext(Dispatchers.IO) { davLoadChapter(store, lang, chapter) }
        if (result == null) failed = true else loaded = result
    }
    Column(modifier = Modifier.fillMaxSize().background(screenBackdrop())) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            DavBackButton(onClick = onBack)
            Spacer(Modifier.width(12.dp))
            Text(
                loaded?.chapterDto?.chapterTitle ?: strings.chapterLabel(chapter),
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = brandInk(),
                maxLines = 2,
                modifier = Modifier.weight(1f)
            )
        }
        when {
            failed -> DavRetryBlock(strings.loadFailedIndex, strings.retry) { reloadTick++ }
            loaded == null -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = brandInk())
            }
            else -> DavChapterContent(model = model, data = loaded!!)
        }
    }
}

/** Loads one chapter's home material: its index entry, its
 * full units (cache-first) and the three layers. */
@Suppress("NestedBlockDepth") // 1.2.73-private: the chapter load ladder (index, units, layers) is one nested decision chain by design.
private suspend fun davLoadChapter(store: DavidsonStore, lang: String, chapter: Int): DavLoadedChapter? {
    val index = store.loadIndex(lang)
    val chapterDto = index?.let { DavidsonAccess.chapterByNumber(it, chapter) }
    return chapterDto?.let { dto ->
        val units = store.loadUnits(lang, dto.units.orEmpty())
        val map = mutableMapOf<String, DavidsonLayerDto>()
        // 1.2.73: a track without layers (Wadih) has no layer
        // files — the chapter home renders from its units alone.
        if (store.track.hasLayers) {
            for (f in DavidsonAccess.LAYER_FILES) {
                store.loadLayer(lang, f)?.let { map[f] = it }
            }
        }
        val ids = dto.units.orEmpty().mapNotNull { it.id?.takeIf { id -> id.isNotBlank() } }
        // 1.2.70 M12: one manifest read + existence/size only.
        val downloaded = store.isDownloaded(lang, ids)
        DavLoadedChapter(dto, units, map, downloaded)
    }
}

@Composable
private fun DavChapterContent(model: DavChapterModel, data: DavLoadedChapter) {
    val store = model.store
    val lang = model.lang
    val strings = model.strings
    val state = davChapterState(store, lang, data)
    val stop = store.lastStop(lang)
    val resumeDest = davChapterResumeDest(stop, lang, state)
    val scope = rememberCoroutineScope()
    val summaries = data.chapterDto.units.orEmpty()
    // Tablet 1.2.75: on expanded windows the chapter splits into
    // two panes — the units list (~360 dp) on one side and the
    // hero + journey + kit on the other — instead of one long
    // stacked column. On narrower windows the same content reads
    // in a centred READING_MAX column.
    if (isExpandedWidth()) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            LazyColumn(
                modifier = Modifier.width(360.dp).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 20.dp)
            ) {
                if (summaries.size > 1) {
                    item { DavSectionHeader(strings.chapterUnitsTitle, strings.chapterUnitsSub) }
                }
                items(summaries) { summary ->
                    DavUnitRow(model = model, data = data, summary = summary)
                }
            }
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 20.dp)
            ) {
                item {
                    DavHero(
                        strings = strings,
                        state = state,
                        stopLabel = if (resumeDest != null) davStopLabel(stop) else null,
                        hasBooklet = store.track.hasBooklets,
                        onContinue = {
                            model.onNavigate(resumeDest ?: DavDest.Unit(lang, state.continueUnitId, 0))
                        },
                        onBooklet = {
                            val chapter = state.chapter
                            if (chapter != null) {
                                scope.launch {
                                    val file = withContext(Dispatchers.IO) { store.loadBooklet(lang, chapter) }
                                    if (file != null) model.onOpenPdf(file, strings.bookletTitle)
                                }
                            }
                        }
                    )
                }
                if (store.track.hasLayers) {
                    item { DavSectionHeader(strings.journeyTitle, strings.journeySub) }
                    item { DavJourneyRows(model, state, data.layers, davDones(state)) }
                }
                if (store.track.hasLayers) {
                    item { DavSectionHeader(strings.kitTitle, strings.kitSub) }
                    item { DavKitRow(strings = strings, state = state) }
                }
                item { Spacer(Modifier.height(20.dp)) }
            }
        }
        return
    }
    CenteredContent(maxWidth = WidthBreakpoints.READING_MAX) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            DavHero(
                strings = strings,
                state = state,
                stopLabel = if (resumeDest != null) davStopLabel(stop) else null,
                // 1.2.73: a track without booklets (Wadih) shows
                // no booklet chip — there is no booklet to open.
                hasBooklet = store.track.hasBooklets,
                onContinue = {
                    model.onNavigate(resumeDest ?: DavDest.Unit(lang, state.continueUnitId, 0))
                },
                onBooklet = {
                    val chapter = state.chapter
                    if (chapter != null) {
                        scope.launch {
                            val file = withContext(Dispatchers.IO) { store.loadBooklet(lang, chapter) }
                            if (file != null) model.onOpenPdf(file, strings.bookletTitle)
                        }
                    }
                }
            )
        }
        // 1.2.73: the patient's-journey rows are the Davidson
        // layers (problems / skills / emergency drills) — a
        // track without layers (Wadih) has no journey rows and
        // no chapter kit built from them; the units list below
        // is the chapter's whole content.
        if (store.track.hasLayers) {
            item { DavSectionHeader(strings.journeyTitle, strings.journeySub) }
            item { DavJourneyRows(model, state, data.layers, davDones(state)) }
        }
        if (summaries.size > 1) {
            item { DavSectionHeader(strings.chapterUnitsTitle, strings.chapterUnitsSub) }
            items(summaries) { summary ->
                DavUnitRow(model = model, data = data, summary = summary)
            }
        }
        if (store.track.hasLayers) {
            item { DavSectionHeader(strings.kitTitle, strings.kitSub) }
            item { DavKitRow(strings = strings, state = state) }
        }
        item { Spacer(Modifier.height(20.dp)) }
    }
    }
}

/** Where this chapter's «continue» goes for a recorded last
 * stop: the stop itself when it belongs to this chapter (its
 * unit, its drills, its layers), else null — the hero then
 * starts the chapter's first unfinished unit instead of
 * claiming a stop from another chapter. */
private fun davChapterResumeDest(stop: String, lang: String, state: DavChapterState): DavDest? {
    val parts = stop.split("|")
    return when (parts[0]) {
        "unit" -> parts.getOrNull(1)?.takeIf { it in state.unitIds }
            ?.let { davResumeDest(stop, lang, state.continueUnitId) }
        "emergency" -> DavDest.Emergency(lang, state.chapter)
        "layer" -> DavDest.Layer(lang, parts.getOrNull(1) ?: DavidsonAccess.PROBLEMS_FILE, state.chapter)
        else -> null
    }
}

/** The chapter state's per-unit arithmetic, bundled so the
 * state builder stays a flat assembly: block totals and
 * reading progress per summary (index counts first, the
 * loaded unit as fallback), the case/terms totals, and the
 * chapter's continue unit — the first one not fully read
 * and passed. */
private class DavChapterCalc(
    private val store: DavidsonStore,
    private val lang: String,
    private val data: DavLoadedChapter
) {
    val summaries: List<DavidsonUnitSummaryDto> = data.chapterDto.units.orEmpty()
    private val byId = data.units.associateBy { it.id.orEmpty() }
    val unitIds: List<String> = summaries.mapNotNull { it.id?.takeIf { id -> id.isNotBlank() } }
    val done: Set<String> = store.doneUnits(lang)

    fun blocksOf(summary: DavidsonUnitSummaryDto): Int =
        summary.blocksCount ?: byId[summary.id.orEmpty()]?.blocks?.size ?: 0

    fun readOf(summary: DavidsonUnitSummaryDto): Int {
        val total = blocksOf(summary)
        return if (total > 0) (store.readingBlock(lang, summary.id.orEmpty()) + 1).coerceIn(0, total) else 0
    }

    /** Whether a unit is finished: its exit passed and every
     * block read — a unit with no blocks counts as done once
     * its exit passed (same rule as DavUnitRow below). */
    fun isDone(summary: DavidsonUnitSummaryDto): Boolean {
        val total = blocksOf(summary)
        return summary.id.orEmpty() in done && (total == 0 || readOf(summary) >= total)
    }

    val totalBlocks: Int get() = summaries.sumOf { blocksOf(it) }
    val blocksRead: Int get() = summaries.sumOf { readOf(it) }
    val caseTotal: Int get() = data.units.sumOf { it.case?.steps?.size ?: 0 }
    val caseDone: Int get() = unitIds.sumOf { store.caseAnswered(lang, it).size }
    val termsTotal: Int get() = summaries.sumOf { it.termsCount ?: byId[it.id.orEmpty()]?.terms?.size ?: 0 }
    val exitPassed: Boolean get() = unitIds.isNotEmpty() && unitIds.all { it in done }

    val continueUnitId: String
        get() = summaries.firstOrNull { summary ->
            val id = summary.id.orEmpty()
            id.isNotBlank() && (id !in done || readOf(summary) < blocksOf(summary))
        }?.id ?: unitIds.firstOrNull().orEmpty()
}

private fun davChapterState(store: DavidsonStore, lang: String, data: DavLoadedChapter): DavChapterState {
    val chapterDto = data.chapterDto
    val calc = DavChapterCalc(store, lang, data)
    val continueSummary = calc.summaries.firstOrNull { it.id.orEmpty() == calc.continueUnitId }
    val problems = davSeenComponent(store, lang, DavidsonAccess.PROBLEMS_FILE, data.layers, chapterDto.chapter)
    val skills = davSeenComponent(store, lang, DavidsonAccess.SKILLS_FILE, data.layers, chapterDto.chapter)
    val drills = davDrillComponent(store, lang, data.layers, chapterDto.chapter)
    val unitPair = if (calc.exitPassed && calc.totalBlocks > 0) {
        calc.totalBlocks to calc.totalBlocks
    } else {
        calc.blocksRead to calc.totalBlocks
    }
    val percent = DavidsonAccess.chapterProgress(
        listOf(problems, skills, unitPair, (drills.first + calc.caseDone) to (drills.second + calc.caseTotal))
    )
    return DavChapterState(
        problemsSeen = problems.first,
        problemsTotal = problems.second,
        skillsSeen = skills.first,
        skillsTotal = skills.second,
        blocksRead = calc.blocksRead,
        totalBlocks = calc.totalBlocks,
        exitPassed = calc.exitPassed,
        drillsDone = drills.first,
        drillsTotal = drills.second,
        caseDone = calc.caseDone,
        caseTotal = calc.caseTotal,
        termsTotal = calc.termsTotal,
        percent = percent,
        chapter = chapterDto.chapter,
        pages = chapterDto.bookPages,
        title = chapterDto.chapterTitle ?: data.units.firstOrNull()?.chapterTitle,
        offlineReady = data.downloaded,
        unitIds = calc.unitIds,
        continueUnitId = calc.continueUnitId,
        continueBlocksRead = continueSummary?.let { calc.readOf(it) } ?: 0,
        continueIsDone = continueSummary?.let { calc.isDone(it) } ?: false
    )
}

/** The four journey steps' completion flags, in row order —
 * computed from the chapter state alone. */
private fun davDones(state: DavChapterState): List<Boolean> = listOf(
    state.problemsTotal > 0 && state.problemsSeen >= state.problemsTotal,
    state.skillsTotal > 0 && state.skillsSeen >= state.skillsTotal,
    state.exitPassed && (state.totalBlocks == 0 || state.blocksRead >= state.totalBlocks),
    state.drillsTotal > 0 && state.drillsDone >= state.drillsTotal &&
        state.caseDone >= state.caseTotal
)

@Suppress("LongParameterList", "LongMethod") // 1.2.73-private: chapter hero header.
@Composable
private fun DavHero(
    strings: DavStrings,
    state: DavChapterState,
    stopLabel: String?,
    // 1.2.73: false on tracks without a chapter booklet
    // (Wadih) — the booklet chip is then not rendered.
    hasBooklet: Boolean = true,
    onContinue: () -> Unit,
    onBooklet: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Brush.verticalGradient(listOf(MaroonPrimary, MaroonDark)))
            .padding(20.dp)
    ) {
        Column {
            val chapterLine = strings.chapterWord + " " + (state.chapter?.toString() ?: "") +
                (state.pages?.let { " · " + strings.bookPagesWord + " " + it } ?: "")
            Text(chapterLine, color = GoldAccent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            Text(
                state.title.orEmpty(),
                color = TextOnDark,
                fontSize = 27.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DavPill(strings.heroUnitChip, Color.White.copy(alpha = HERO_CHIP_ALPHA), TextOnDark)
                if (hasBooklet) {
                    DavPill(strings.heroBookletChip, Color.White.copy(alpha = HERO_CHIP_ALPHA), TextOnDark) { onBooklet() }
                }
                if (state.offlineReady) {
                    DavPill(strings.offlineChip, Color.White.copy(alpha = HERO_CHIP_ALPHA), TextOnDark)
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .clickable { onContinue() }
                        .padding(14.dp)
                ) {
                    Text(
                        if (stopLabel == null) strings.startChapter else strings.continueTitle,
                        color = brandInk(),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (stopLabel != null) {
                        Text(
                            strings.stoppedAtWord + ": " + stopLabel,
                            color = davMuted(),
                            fontSize = 12.sp,
                            maxLines = 1
                        )
                    }
                }
                Spacer(Modifier.width(14.dp))
                DavProgressRing(percent = state.percent)
            }
        }
    }
}

@Composable
private fun DavJourneyRows(
    model: DavChapterModel,
    state: DavChapterState,
    layers: Map<String, DavidsonLayerDto>,
    dones: List<Boolean>
) {
    val lang = model.lang
    val strings = model.strings
    val onNavigate = model.onNavigate
    // 1.2.75: the journey's unit row resumes the continue unit
    // where the student stopped — the saved block while it is in
    // progress, 0 when not started or finished (same rule as
    // DavUnitRow below).
    val continueBlock = if (state.continueBlocksRead > 0 && !state.continueIsDone) {
        model.store.readingBlock(lang, state.continueUnitId)
    } else 0
    val currentIdx = dones.indexOfFirst { !it }
    fun rowState(i: Int): DavRowState = when {
        dones[i] -> DavRowState.DONE
        i == currentIdx -> DavRowState.CURRENT
        else -> DavRowState.TODO
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        DavJourneyRow(
            DavJourneyRowData(
                icon = Icons.Filled.Explore,
                title = strings.problemsTitle,
                sub = "",
                chip = davSeenChip(strings, dones[0], state.problemsSeen, state.problemsTotal),
                rowState = rowState(0)
            )
        ) { onNavigate(DavDest.Layer(lang, DavidsonAccess.PROBLEMS_FILE, state.chapter)) }
        DavJourneyRow(
            DavJourneyRowData(
                icon = Icons.Filled.MedicalServices,
                title = strings.skillsTitle,
                sub = "",
                chip = davSeenChip(strings, dones[1], state.skillsSeen, state.skillsTotal),
                rowState = rowState(1)
            )
        ) { onNavigate(DavDest.Layer(lang, DavidsonAccess.SKILLS_FILE, state.chapter)) }
        DavJourneyRow(
            DavJourneyRowData(
                icon = Icons.Filled.MenuBook,
                title = strings.unitRowTitle,
                sub = strings.unitRowSub(state.totalBlocks),
                chip = when {
                    dones[2] -> strings.doneChip(state.blocksRead, state.totalBlocks)
                    state.blocksRead > 0 || state.exitPassed -> strings.inProgress
                    else -> strings.notStarted
                },
                rowState = rowState(2)
            )
        ) { onNavigate(DavDest.Unit(lang, state.continueUnitId, continueBlock)) }
        DavJourneyRow(
            DavJourneyRowData(
                icon = Icons.Filled.Flag,
                title = strings.emergencyRowTitle,
                sub = layers[DavidsonAccess.EMERGENCY_FILE]?.title.orEmpty(),
                chip = if (state.drillsTotal > 0) {
                    if (dones.last()) strings.doneChip(state.drillsDone, state.drillsTotal)
                    else strings.drillsChip(state.drillsTotal)
                } else null,
                rowState = rowState(ROW_EMERGENCY_INDEX)
            )
        ) { onNavigate(DavDest.Emergency(lang, state.chapter)) }
    }
}

/** One unit's row in a multi-unit chapter's list: its own
 * title, block count and honest progress chip. */
@Composable
private fun DavUnitRow(
    model: DavChapterModel,
    data: DavLoadedChapter,
    summary: DavidsonUnitSummaryDto
) {
    val store = model.store
    val lang = model.lang
    val strings = model.strings
    val unit = data.units.firstOrNull { it.id == summary.id }
    val totalBlocks = summary.blocksCount ?: unit?.blocks?.size ?: 0
    val blocksRead = if (totalBlocks > 0) {
        (store.readingBlock(lang, summary.id.orEmpty()) + 1).coerceIn(0, totalBlocks)
    } else {
        0
    }
    val exitDone = summary.id?.let { it in store.doneUnits(lang) } == true
    val isDone = exitDone && (totalBlocks == 0 || blocksRead >= totalBlocks)
    // 1.2.75: resume an in-progress unit at its saved block
    // instead of jumping back to the first block; not-started
    // and finished units still open at block 0.
    val startBlock = if (blocksRead > 0 && !isDone) {
        store.readingBlock(lang, summary.id.orEmpty())
    } else 0
    DavJourneyRow(
        DavJourneyRowData(
            icon = Icons.Filled.MenuBook,
            title = summary.title ?: summary.chapterTitle ?: summary.id.orEmpty(),
            sub = strings.unitRowSub(totalBlocks),
            chip = when {
                isDone -> strings.doneChip(blocksRead, totalBlocks)
                blocksRead > 0 || exitDone -> strings.inProgress
                else -> strings.notStarted
            },
            rowState = if (isDone) DavRowState.DONE else DavRowState.TODO
        )
    ) { model.onNavigate(DavDest.Unit(lang, summary.id.orEmpty(), startBlock)) }
}

@Composable
private fun DavKitRow(strings: DavStrings, state: DavChapterState) {
    val tiles = listOf(
        Triple(Icons.Filled.Explore, state.problemsTotal, strings.kitProblems),
        Triple(Icons.Filled.Timer, state.drillsTotal, strings.kitDrills),
        Triple(Icons.Filled.MedicalServices, state.skillsTotal, strings.kitSkills),
        Triple(Icons.Filled.Translate, state.termsTotal, strings.kitTerms)
    )
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(modifier = Modifier.padding(vertical = 14.dp, horizontal = 8.dp)) {
            for ((icon, value, label) in tiles) {
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(icon, contentDescription = null, tint = brandInk(), modifier = Modifier.size(22.dp))
                    Spacer(Modifier.height(4.dp))
                    Text(value.toString(), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = davInk())
                    Text(label, fontSize = 11.5.sp, color = davMuted(), maxLines = 1)
                }
            }
        }
    }
}
