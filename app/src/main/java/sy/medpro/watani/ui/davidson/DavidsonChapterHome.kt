package sy.medpro.watani.ui.davidson

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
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
import androidx.compose.ui.graphics.vector.ImageVector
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
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.RoseBackground
import sy.medpro.watani.ui.theme.RoseSurface
import sy.medpro.watani.ui.theme.RoseSurfaceVariant
import sy.medpro.watani.ui.theme.SuccessGreen
import sy.medpro.watani.ui.theme.TextOnDark
import sy.medpro.watani.ui.theme.TextPrimary
import sy.medpro.watani.ui.theme.TextSecondary

private const val CHIP_BG_ALPHA = 0.12f
private const val HERO_CHIP_ALPHA = 0.18f
private const val ROW_EMERGENCY_INDEX = 3

private enum class DavRowState { TODO, CURRENT, DONE }

/** The chapter screen's fixed wiring, bundled like the track
 * screen's model. */
private class DavChapterModel(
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
    val continueUnitId: String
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
    store: DavidsonStore,
    lang: String,
    chapter: Int,
    onBack: () -> Unit,
    onNavigate: (DavDest) -> Unit,
    onOpenPdf: (File, String) -> Unit
) {
    val strings = remember(lang) { DavStrings(lang) }
    var loaded by remember(lang, chapter) { mutableStateOf<DavLoadedChapter?>(null) }
    var failed by remember(lang, chapter) { mutableStateOf(false) }
    LaunchedEffect(lang, chapter) {
        val result = withContext(Dispatchers.IO) { davLoadChapter(store, lang, chapter) }
        if (result == null) failed = true else loaded = result
    }
    Column(modifier = Modifier.fillMaxSize().background(RoseBackground)) {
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
                color = MaroonPrimary,
                maxLines = 1
            )
        }
        when {
            failed -> Text(strings.loadFailedIndex, modifier = Modifier.padding(16.dp), color = TextPrimary)
            loaded == null -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = MaroonPrimary)
            }
            else -> DavChapterContent(
                model = DavChapterModel(store, lang, strings, onNavigate, onOpenPdf),
                data = loaded!!
            )
        }
    }
}

/** Loads one chapter's home material: its index entry, its
 * full units (cache-first) and the three layers. */
private suspend fun davLoadChapter(store: DavidsonStore, lang: String, chapter: Int): DavLoadedChapter? {
    val index = store.loadIndex(lang) ?: return null
    val chapterDto = DavidsonAccess.chapterByNumber(index, chapter) ?: return null
    val units = store.loadUnits(lang, chapterDto.units.orEmpty())
    val map = mutableMapOf<String, DavidsonLayerDto>()
    for (f in DavidsonAccess.LAYER_FILES) {
        store.loadLayer(lang, f)?.let { map[f] = it }
    }
    val ids = chapterDto.units.orEmpty().mapNotNull { it.id?.takeIf { id -> id.isNotBlank() } }
    val downloaded = ids.isNotEmpty() && ids.all {
        store.readCached(lang, DavidsonAccess.unitCachePath(lang, it)) != null
    }
    return DavLoadedChapter(chapterDto, units, map, downloaded)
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
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            DavHero(
                strings = strings,
                state = state,
                stopLabel = if (resumeDest != null) davStopLabel(stop) else null,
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
        item { DavSectionHeader(strings.journeyTitle, strings.journeySub) }
        item { DavJourneyRows(model, state, data.layers, davDones(state)) }
        val summaries = data.chapterDto.units.orEmpty()
        if (summaries.size > 1) {
            item { DavSectionHeader(strings.chapterUnitsTitle, strings.chapterUnitsSub) }
            items(summaries) { summary ->
                DavUnitRow(model = model, data = data, summary = summary)
            }
        }
        item { DavSectionHeader(strings.kitTitle, strings.kitSub) }
        item { DavKitRow(strings = strings, state = state) }
        item { Spacer(Modifier.height(20.dp)) }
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

private fun davChapterState(store: DavidsonStore, lang: String, data: DavLoadedChapter): DavChapterState {
    val chapterDto = data.chapterDto
    val summaries = chapterDto.units.orEmpty()
    val byId = data.units.associateBy { it.id.orEmpty() }
    fun blocksOf(summary: DavidsonUnitSummaryDto): Int =
        summary.blocksCount ?: byId[summary.id.orEmpty()]?.blocks?.size ?: 0
    fun readOf(summary: DavidsonUnitSummaryDto): Int {
        val total = blocksOf(summary)
        return if (total > 0) (store.readingBlock(lang, summary.id.orEmpty()) + 1).coerceIn(0, total) else 0
    }
    val unitIds = summaries.mapNotNull { it.id?.takeIf { id -> id.isNotBlank() } }
    val done = store.doneUnits(lang)
    val exitPassed = unitIds.isNotEmpty() && unitIds.all { it in done }
    val problems = davSeenComponent(store, lang, DavidsonAccess.PROBLEMS_FILE, data.layers, chapterDto.chapter)
    val skills = davSeenComponent(store, lang, DavidsonAccess.SKILLS_FILE, data.layers, chapterDto.chapter)
    val drills = davDrillComponent(store, lang, data.layers, chapterDto.chapter)
    val totalBlocks = summaries.sumOf { blocksOf(it) }
    val blocksRead = summaries.sumOf { readOf(it) }
    val caseTotal = data.units.sumOf { it.case?.steps?.size ?: 0 }
    val caseDone = unitIds.sumOf { store.caseAnswered(lang, it).size }
    val termsTotal = summaries.sumOf { it.termsCount ?: byId[it.id.orEmpty()]?.terms?.size ?: 0 }
    val continueUnitId = summaries.firstOrNull { summary ->
        val id = summary.id.orEmpty()
        id.isNotBlank() && (id !in done || readOf(summary) < blocksOf(summary))
    }?.id ?: unitIds.firstOrNull().orEmpty()
    val unitPair = if (exitPassed && totalBlocks > 0) totalBlocks to totalBlocks else blocksRead to totalBlocks
    val percent = DavidsonAccess.chapterProgress(
        listOf(problems, skills, unitPair, (drills.first + caseDone) to (drills.second + caseTotal))
    )
    return DavChapterState(
        problemsSeen = problems.first,
        problemsTotal = problems.second,
        skillsSeen = skills.first,
        skillsTotal = skills.second,
        blocksRead = blocksRead,
        totalBlocks = totalBlocks,
        exitPassed = exitPassed,
        drillsDone = drills.first,
        drillsTotal = drills.second,
        caseDone = caseDone,
        caseTotal = caseTotal,
        termsTotal = termsTotal,
        percent = percent,
        chapter = chapterDto.chapter,
        pages = chapterDto.bookPages,
        title = chapterDto.chapterTitle ?: data.units.firstOrNull()?.chapterTitle,
        offlineReady = data.downloaded,
        unitIds = unitIds,
        continueUnitId = continueUnitId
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

@Composable
private fun DavHero(
    strings: DavStrings,
    state: DavChapterState,
    stopLabel: String?,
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
                DavPill(strings.heroBookletChip, Color.White.copy(alpha = HERO_CHIP_ALPHA), TextOnDark) { onBooklet() }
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
                        .background(RoseSurface)
                        .clickable { onContinue() }
                        .padding(14.dp)
                ) {
                    Text(
                        if (stopLabel == null) strings.startChapter else strings.continueTitle,
                        color = MaroonPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (stopLabel != null) {
                        Text(
                            strings.stoppedAtWord + ": " + stopLabel,
                            color = TextSecondary,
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
        ) { onNavigate(DavDest.Unit(lang, state.continueUnitId, 0)) }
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
    ) { model.onNavigate(DavDest.Unit(lang, summary.id.orEmpty(), 0)) }
}

private data class DavJourneyRowData(
    val icon: ImageVector,
    val title: String,
    val sub: String,
    val chip: String?,
    val rowState: DavRowState
)

@Composable
private fun DavJourneyRow(data: DavJourneyRowData, onClick: () -> Unit) {
    val rowState = data.rowState
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = RoseSurface),
        border = if (rowState == DavRowState.CURRENT) BorderStroke(1.5.dp, GoldAccent) else null,
        modifier = Modifier.fillMaxWidth().clickable { onClick() }
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val circleBg = when (rowState) {
                DavRowState.DONE -> SuccessGreen.copy(alpha = CHIP_BG_ALPHA)
                DavRowState.CURRENT -> MaroonPrimary
                DavRowState.TODO -> RoseSurfaceVariant
            }
            Box(
                modifier = Modifier.size(44.dp).clip(CircleShape).background(circleBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    if (rowState == DavRowState.DONE) Icons.Filled.Check else data.icon,
                    contentDescription = null,
                    tint = when (rowState) {
                        DavRowState.DONE -> SuccessGreen
                        DavRowState.CURRENT -> TextOnDark
                        DavRowState.TODO -> MaroonPrimary
                    },
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(data.title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                if (data.sub.isNotBlank()) {
                    Text(data.sub, fontSize = 12.5.sp, color = TextSecondary, maxLines = 1)
                }
            }
            val chip = data.chip
            if (chip != null) {
                DavPill(
                    chip,
                    if (rowState == DavRowState.DONE) {
                        SuccessGreen.copy(alpha = CHIP_BG_ALPHA)
                    } else {
                        RoseSurfaceVariant
                    },
                    if (rowState == DavRowState.DONE) SuccessGreen else TextSecondary
                )
            }
        }
    }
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
        colors = CardDefaults.cardColors(containerColor = RoseSurface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(modifier = Modifier.padding(vertical = 14.dp, horizontal = 8.dp)) {
            for ((icon, value, label) in tiles) {
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(icon, contentDescription = null, tint = MaroonPrimary, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.height(4.dp))
                    Text(value.toString(), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                    Text(label, fontSize = 11.5.sp, color = TextSecondary, maxLines = 1)
                }
            }
        }
    }
}
