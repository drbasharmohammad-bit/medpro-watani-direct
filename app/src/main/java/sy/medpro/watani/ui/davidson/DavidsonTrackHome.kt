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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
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
import sy.medpro.watani.data.DavidsonIndexDto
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

private enum class DavRowState { TODO, CURRENT, DONE }

/** The track screen's fixed wiring (store, language, strings,
 * navigation) bundled so the content composables stay within
 * the parameter budget. */
private class DavTrackModel(
    val store: DavidsonStore,
    val lang: String,
    val strings: DavStrings,
    val onNavigate: (DavDest) -> Unit,
    val onOpenPdf: (File, String) -> Unit
)

private data class DavTrackData(
    val index: DavidsonIndexDto,
    val unit: DavidsonUnitDto?,
    val layers: Map<String, DavidsonLayerDto>,
    val downloading: Boolean,
    val downloaded: Boolean,
    val onDownload: () -> Unit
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
    val problemsDone: Boolean,
    val skillsDone: Boolean,
    val unitDone: Boolean,
    val emergencyDone: Boolean
)

/**
 * Build 1.2.57 — the track home of the approved mockup: a
 * maroon hero for the chapter (progress ring + resume pill),
 * the patient's-journey rows in Davidson's own order
 * (presenting problems → examination & skills → the full unit
 * → emergencies & the branching case), and the chapter kit
 * with the real counts. Every number is computed from the
 * loaded content and the student's recorded progress — nothing
 * is dressed up. The index is silently revalidated on open so
 * server-side content fixes reach installed apps.
 */
@Composable
fun DavidsonTrackScreen(
    store: DavidsonStore,
    lang: String,
    onBack: () -> Unit,
    onNavigate: (DavDest) -> Unit,
    onOpenPdf: (File, String) -> Unit
) {
    val strings = remember(lang) { DavStrings(lang) }
    val scope = rememberCoroutineScope()
    var index by remember(lang) { mutableStateOf<DavidsonIndexDto?>(null) }
    var failed by remember(lang) { mutableStateOf(false) }
    var unit by remember(lang) { mutableStateOf<DavidsonUnitDto?>(null) }
    var layers by remember(lang) { mutableStateOf<Map<String, DavidsonLayerDto>>(emptyMap()) }
    var downloading by remember(lang) { mutableStateOf(false) }
    var downloaded by remember(lang) { mutableStateOf(false) }
    LaunchedEffect(lang) {
        val loaded = withContext(Dispatchers.IO) { store.loadIndex(lang) }
        if (loaded == null) {
            failed = true
            return@LaunchedEffect
        }
        index = loaded
        val uid = loaded.units.orEmpty().firstOrNull()?.id
        if (uid != null) {
            unit = withContext(Dispatchers.IO) { store.loadUnit(lang, uid) }
            downloaded = withContext(Dispatchers.IO) {
                store.readCached(lang, DavidsonAccess.unitCachePath(lang, uid)) != null
            }
        }
        val map = mutableMapOf<String, DavidsonLayerDto>()
        for (f in DavidsonAccess.LAYER_FILES) {
            withContext(Dispatchers.IO) { store.loadLayer(lang, f) }?.let { map[f] = it }
        }
        layers = map
        if (withContext(Dispatchers.IO) { store.revalidateIndex(lang) }) {
            // The cache now holds the fresh index. Swap the
            // on-screen copy only for a pure metadata refresh
            // (same unit ids — e.g. a corrected title); a
            // structural change applies from the next open
            // instead of swapping content under the student.
            val fresh = withContext(Dispatchers.IO) { store.loadIndex(lang) }
            val sameIds = fresh?.units.orEmpty().map { it.id } == loaded.units.orEmpty().map { it.id }
            if (fresh != null && sameIds) index = fresh
        }
    }
    Column(modifier = Modifier.fillMaxSize().background(RoseBackground)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            DavBackButton(onClick = onBack)
            Spacer(Modifier.width(12.dp))
            Text(strings.trackName, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaroonPrimary)
        }
        when {
            failed -> Text(strings.loadFailedIndex, modifier = Modifier.padding(16.dp), color = TextPrimary)
            index == null -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = MaroonPrimary)
            }
            else -> DavTrackContent(
                model = DavTrackModel(store, lang, strings, onNavigate, onOpenPdf),
                data = DavTrackData(
                    index = index!!,
                    unit = unit,
                    layers = layers,
                    downloading = downloading,
                    downloaded = downloaded,
                    onDownload = {
                        downloading = true
                        scope.launch {
                            downloaded = withContext(Dispatchers.IO) { store.downloadTrack(lang) }
                            downloading = false
                        }
                    }
                )
            )
        }
    }
}

@Composable
private fun DavTrackContent(model: DavTrackModel, data: DavTrackData) {
    val store = model.store
    val lang = model.lang
    val strings = model.strings
    val summary = data.index.units.orEmpty().firstOrNull()
    val state = davChapterState(store, lang, summary, data.unit, data.layers, data.downloaded)
    val stop = store.lastStop(lang)
    val scope = rememberCoroutineScope()
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            DavHero(
                strings = strings,
                state = state,
                stopLabel = davStopLabel(stop),
                onContinue = {
                    model.onNavigate(davResumeDest(stop, lang, summary?.id.orEmpty()))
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
        item {
            DavDownloadRow(
                downloading = data.downloading,
                downloaded = data.downloaded,
                strings = strings,
                onDownload = data.onDownload
            )
        }
        item { DavSectionHeader(strings.journeyTitle, strings.journeySub) }
        item { DavJourneyRows(model, summary, state, data.layers) }
        item { DavSectionHeader(strings.kitTitle, strings.kitSub) }
        item { DavKitRow(strings = strings, state = state) }
        item { Spacer(Modifier.height(20.dp)) }
    }
}

private fun davChapterState(
    store: DavidsonStore,
    lang: String,
    summary: DavidsonUnitSummaryDto?,
    unit: DavidsonUnitDto?,
    layers: Map<String, DavidsonLayerDto>,
    offlineReady: Boolean
): DavChapterState {
    val unitId = summary?.id.orEmpty()
    val totalBlocks = summary?.blocksCount ?: unit?.blocks?.size ?: 0
    val read = store.readingBlock(lang, unitId)
    val blocksRead = if (totalBlocks > 0) (read + 1).coerceIn(0, totalBlocks) else 0
    val exitPassed = unitId in store.doneUnits(lang)
    val problemsTotal = layers[DavidsonAccess.PROBLEMS_FILE]?.items?.size ?: 0
    val skillsTotal = layers[DavidsonAccess.SKILLS_FILE]?.items?.size ?: 0
    val drillsTotal = layers[DavidsonAccess.EMERGENCY_FILE]?.items?.size ?: 0
    val caseTotal = unit?.case?.steps?.size ?: 0
    val drillsDone = (store.drillKnown(lang) + store.drillReview(lang)).size
    val caseDone = store.caseAnswered(lang, unitId).size
    val problemsSeen = store.seenLayerItems(lang, DavidsonAccess.PROBLEMS_FILE).size
    val skillsSeen = store.seenLayerItems(lang, DavidsonAccess.SKILLS_FILE).size
    val unitPair = if (exitPassed && totalBlocks > 0) totalBlocks to totalBlocks else blocksRead to totalBlocks
    val percent = DavidsonAccess.chapterProgress(
        listOf(
            problemsSeen to problemsTotal,
            skillsSeen to skillsTotal,
            unitPair,
            (drillsDone + caseDone) to (drillsTotal + caseTotal)
        )
    )
    return DavChapterState(
        problemsSeen = problemsSeen,
        problemsTotal = problemsTotal,
        skillsSeen = skillsSeen,
        skillsTotal = skillsTotal,
        blocksRead = blocksRead,
        totalBlocks = totalBlocks,
        exitPassed = exitPassed,
        drillsDone = drillsDone,
        drillsTotal = drillsTotal,
        caseDone = caseDone,
        caseTotal = caseTotal,
        termsTotal = summary?.termsCount ?: unit?.terms?.size ?: 0,
        percent = percent,
        chapter = summary?.chapter,
        pages = summary?.bookPages,
        title = summary?.chapterTitle,
        offlineReady = offlineReady,
        problemsDone = problemsTotal > 0 && problemsSeen >= problemsTotal,
        skillsDone = skillsTotal > 0 && skillsSeen >= skillsTotal,
        unitDone = exitPassed && (totalBlocks == 0 || blocksRead >= totalBlocks),
        emergencyDone = drillsTotal > 0 && drillsDone >= drillsTotal && caseDone >= caseTotal
    )
}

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
private fun DavDownloadRow(
    downloading: Boolean,
    downloaded: Boolean,
    strings: DavStrings,
    onDownload: () -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Button(enabled = !downloading, onClick = onDownload) {
            Text(if (downloaded) strings.downloaded else strings.downloadTrack)
        }
        if (downloading) {
            Spacer(Modifier.width(10.dp))
            CircularProgressIndicator(color = MaroonPrimary, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun DavJourneyRows(
    model: DavTrackModel,
    summary: DavidsonUnitSummaryDto?,
    state: DavChapterState,
    layers: Map<String, DavidsonLayerDto>
) {
    val lang = model.lang
    val strings = model.strings
    val onNavigate = model.onNavigate
    val unitId = summary?.id.orEmpty()
    val problemsDone = state.problemsDone
    val skillsDone = state.skillsDone
    val unitDone = state.unitDone
    val emergencyDone = state.emergencyDone
    val dones = listOf(problemsDone, skillsDone, unitDone, emergencyDone)
    val currentIdx = dones.indexOfFirst { !it }
    fun rowState(i: Int): DavRowState = when {
        dones[i] -> DavRowState.DONE
        i == currentIdx -> DavRowState.CURRENT
        else -> DavRowState.TODO
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        DavJourneyRow(
            icon = Icons.Filled.Explore,
            title = strings.problemsTitle,
            sub = "",
            chip = if (state.problemsTotal > 0) {
                if (problemsDone) strings.doneChip(state.problemsSeen, state.problemsTotal)
                else strings.seenChip(state.problemsSeen, state.problemsTotal)
            } else null,
            rowState = rowState(0)
        ) { onNavigate(DavDest.Layer(lang, DavidsonAccess.PROBLEMS_FILE)) }
        DavJourneyRow(
            icon = Icons.Filled.MedicalServices,
            title = strings.skillsTitle,
            sub = "",
            chip = if (state.skillsTotal > 0) {
                if (skillsDone) strings.doneChip(state.skillsSeen, state.skillsTotal)
                else strings.seenChip(state.skillsSeen, state.skillsTotal)
            } else null,
            rowState = rowState(1)
        ) { onNavigate(DavDest.Layer(lang, DavidsonAccess.SKILLS_FILE)) }
        DavJourneyRow(
            icon = Icons.Filled.MenuBook,
            title = strings.unitRowTitle,
            sub = strings.unitRowSub(state.totalBlocks),
            chip = when {
                unitDone -> strings.doneChip(state.blocksRead, state.totalBlocks)
                state.blocksRead > 0 || state.exitPassed -> strings.inProgress
                else -> strings.notStarted
            },
            rowState = rowState(2)
        ) { onNavigate(DavDest.Unit(lang, unitId, 0)) }
        DavJourneyRow(
            icon = Icons.Filled.Flag,
            title = strings.emergencyRowTitle,
            sub = layers[DavidsonAccess.EMERGENCY_FILE]?.title.orEmpty(),
            chip = if (state.drillsTotal > 0) {
                if (emergencyDone) strings.doneChip(state.drillsDone, state.drillsTotal)
                else strings.drillsChip(state.drillsTotal)
            } else null,
            rowState = rowState(3)
        ) { onNavigate(DavDest.Emergency(lang)) }
    }
}

@Composable
private fun DavJourneyRow(
    icon: ImageVector,
    title: String,
    sub: String,
    chip: String?,
    rowState: DavRowState,
    onClick: () -> Unit
) {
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
                    if (rowState == DavRowState.DONE) Icons.Filled.Check else icon,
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
                Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                if (sub.isNotBlank()) {
                    Text(sub, fontSize = 12.5.sp, color = TextSecondary, maxLines = 1)
                }
            }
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
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = RoseSurface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(modifier = Modifier.padding(vertical = 14.dp, horizontal = 8.dp)) {
            DavKitTile(Icons.Filled.Explore, state.problemsTotal, strings.kitProblems, Modifier.weight(1f))
            DavKitTile(Icons.Filled.Timer, state.drillsTotal, strings.kitDrills, Modifier.weight(1f))
            DavKitTile(Icons.Filled.MedicalServices, state.skillsTotal, strings.kitSkills, Modifier.weight(1f))
            DavKitTile(Icons.Filled.Translate, state.termsTotal, strings.kitTerms, Modifier.weight(1f))
        }
    }
}

@Composable
private fun DavKitTile(icon: ImageVector, value: Int, label: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, contentDescription = null, tint = MaroonPrimary, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(4.dp))
        Text(value.toString(), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
        Text(label, fontSize = 11.5.sp, color = TextSecondary, maxLines = 1)
    }
}

private fun davStopLabel(stop: String): String? {
    if (stop.isBlank()) return null
    val parts = stop.split("|")
    return when (parts[0]) {
        "unit" -> parts.getOrNull(3)?.takeIf { it.isNotBlank() }
        "emergency", "layer" -> parts.getOrNull(2)?.takeIf { it.isNotBlank() }
        else -> null
    }
}

private fun davResumeDest(stop: String, lang: String, fallbackUnitId: String): DavDest {
    val parts = stop.split("|")
    return when (parts[0]) {
        "unit" -> DavDest.Unit(
            lang,
            parts.getOrNull(1)?.takeIf { it.isNotBlank() } ?: fallbackUnitId,
            parts.getOrNull(2)?.toIntOrNull() ?: 0
        )
        "emergency" -> DavDest.Emergency(lang)
        "layer" -> DavDest.Layer(lang, parts.getOrNull(1) ?: DavidsonAccess.PROBLEMS_FILE)
        else -> DavDest.Unit(lang, fallbackUnitId, 0)
    }
}
