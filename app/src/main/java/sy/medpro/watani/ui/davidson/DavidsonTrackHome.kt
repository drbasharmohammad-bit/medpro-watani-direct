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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import sy.medpro.watani.data.DavidsonAccess
import sy.medpro.watani.data.DavidsonChapterDto
import sy.medpro.watani.data.DavidsonIndexDto
import sy.medpro.watani.data.DavidsonLayerDto
import sy.medpro.watani.data.DavidsonStore
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.RoseSurface
import sy.medpro.watani.ui.theme.SuccessGreen
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.screenBackdrop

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
    val layers: Map<String, DavidsonLayerDto>,
    val downloading: Boolean,
    val downloaded: Boolean,
    val onDownload: () -> Unit,
    // 1.2.72 D2: the manager round's file counter + decided
    // failure flag, rendered by the download row.
    val downloadDone: Int = 0,
    val downloadTotal: Int = 0,
    val downloadFailed: Boolean = false
)

private data class DavLoadedTrack(
    val index: DavidsonIndexDto,
    val layers: Map<String, DavidsonLayerDto>,
    val downloaded: Boolean
)

private data class DavChapterCardData(
    val chapter: Int?,
    val title: String,
    val sub: String,
    val filled: Int,
    /** How many journey segments this track's chapter has
     * (4 for Davidson, 1 — units only — for Wadih). */
    val segmentsTotal: Int,
    val unitsDone: Int,
    val unitsTotal: Int,
    val complete: Boolean
)

/**
 * Build 1.2.60 — the track screen is now the COURSE MAP
 * (SPEC §6): the book's own sections (18, by system), each
 * chapter a card with its real progress, opening the
 * chapter's home. A v1 index (everything published before
 * the flip) renders as one unheaded group with its single
 * chapter, so nothing already published breaks. The whole
 * track still downloads as one whole, and the silent
 * revalidation still runs behind the rendered map.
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
    var index by remember(lang) { mutableStateOf<DavidsonIndexDto?>(null) }
    var baseTrack by remember(lang) { mutableStateOf<DavLoadedTrack?>(null) }
    var failed by remember(lang) { mutableStateOf(false) }
    var reloadTick by remember(lang) { mutableStateOf(0) }
    var layers by remember(lang) { mutableStateOf<Map<String, DavidsonLayerDto>>(emptyMap()) }
    var downloaded by remember(lang) { mutableStateOf(false) }
    // 1.2.72 D2: the download round is owned by the process-wide
    // manager (its scope outlives this screen); the screen only
    // renders its published state for this track + language.
    // 1.2.73: the manager's state is shared by every track, so
    // the round is identified by the track id AND the language
    // (Davidson-ar and Wadih-ar are different rounds).
    val dlState = rememberDavDownloadState(store.track.id, lang) { downloaded = true }
    val downloading = dlState.running && dlState.lang == lang && dlState.trackId == store.track.id
    val downloadFailed = !dlState.running && dlState.failed && dlState.lang == lang &&
        dlState.trackId == store.track.id
    LaunchedEffect(lang, reloadTick) {
        failed = false; baseTrack = null; index = null
        val loaded = withContext(Dispatchers.IO) { davLoadTrack(store, lang) }
        if (loaded == null) {
            failed = true
        } else {
            baseTrack = loaded; index = loaded.index; layers = loaded.layers; downloaded = loaded.downloaded
        }
    }
    // Build 1.2.59: the whole-track revalidation runs behind
    // the rendered map, never on its wait path.
    LaunchedEffect(baseTrack) {
        val base = baseTrack ?: return@LaunchedEffect
        val refreshed = withContext(Dispatchers.IO) { davLoadTrack(store, lang, base) }
        if (refreshed !== base && refreshed != null) {
            index = refreshed.index; layers = refreshed.layers; downloaded = refreshed.downloaded
        }
    }
    Column(modifier = Modifier.fillMaxSize().background(screenBackdrop())) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            DavBackButton(onClick = onBack)
            Spacer(Modifier.width(12.dp))
            Text(store.track.title(lang), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = brandInk())
        }
        when {
            failed -> DavRetryBlock(strings.loadFailedIndex, strings.retry) { reloadTick++ }
            index == null -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = brandInk())
            }
            else -> DavTrackContent(
                model = DavTrackModel(store, lang, strings, onNavigate, onOpenPdf),
                data = DavTrackData(
                    index = index!!,
                    layers = layers,
                    downloading = downloading,
                    downloaded = downloaded,
                    onDownload = { startDavTrackDownload(store, lang) },
                    downloadDone = if (dlState.lang == lang && dlState.trackId == store.track.id) dlState.done else 0,
                    downloadTotal = if (dlState.lang == lang && dlState.trackId == store.track.id) dlState.total else 0,
                    downloadFailed = downloadFailed
                )
            )
        }
    }
}

/** Loads everything the course map renders (index + the
 * three layers). With no [base] this is the cache-first load
 * the map renders from — the map never waits on the network.
 * With a [base] it first runs the whole-track silent
 * revalidation behind the already-rendered map and, only
 * when something actually changed, re-reads the display
 * copies under the 1.2.58 swap rules: the index copy is
 * swapped only for a pure metadata refresh (same unit ids —
 * e.g. a corrected title); a structural change applies from
 * the next open instead of swapping content under the
 * student. Returns [base] itself when nothing changed. */
private suspend fun davLoadTrack(store: DavidsonStore, lang: String, base: DavLoadedTrack? = null): DavLoadedTrack? {
    val displayIndex = davDisplayIndex(store, lang, base)
    return when {
        base != null && displayIndex == null -> base
        displayIndex == null -> null
        else -> {
            val map = mutableMapOf<String, DavidsonLayerDto>()
            // 1.2.73: a track without layers (Wadih) has no
            // layer files — loading them would 404 three times
            // per map open. The map renders from the index alone.
            if (store.track.hasLayers) {
                for (f in DavidsonAccess.LAYER_FILES) {
                    store.loadLayer(lang, f)?.let { map[f] = it }
                }
            }
            val ids = DavidsonAccess.unitsOf(displayIndex).mapNotNull { it.id?.takeIf { id -> id.isNotBlank() } }
            // 1.2.70 M12: one manifest read + existence/size only.
            val downloaded = store.isDownloaded(lang, ids)
            DavLoadedTrack(displayIndex, map, downloaded)
        }
    }
}

/** The index copy the map should display: with no [base],
 * the cache-first load; with a [base], null when the silent
 * revalidation changed nothing (the caller keeps [base]),
 * else the fresh copy only for a pure metadata refresh
 * (same unit ids) — a structural change keeps the base copy
 * until the next open. */
private suspend fun davDisplayIndex(
    store: DavidsonStore,
    lang: String,
    base: DavLoadedTrack?
): DavidsonIndexDto? = when {
    base == null -> store.loadIndex(lang)
    !store.revalidateTrack(lang) -> null
    else -> {
        val fresh = store.loadIndex(lang)
        val sameIds = fresh != null &&
            DavidsonAccess.unitsOf(fresh).map { it.id } == DavidsonAccess.unitsOf(base.index).map { it.id }
        if (sameIds) fresh else base.index
    }
}

/** The map's groups: (section title, its chapters) in book
 * order. A v1 index yields one unheaded group. */
private fun davMapSections(index: DavidsonIndexDto): List<Pair<String?, List<DavidsonChapterDto>>> {
    val sections = index.sections.orEmpty().filter { !it.chapters.isNullOrEmpty() }
    return if (sections.isNotEmpty()) {
        sections.map { it.title to it.chapters.orEmpty() }
    } else {
        listOf(null to DavidsonAccess.chaptersOf(index))
    }
}

@Composable
private fun DavTrackContent(model: DavTrackModel, data: DavTrackData) {
    val strings = model.strings
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            DavDownloadRow(
                downloading = data.downloading,
                downloaded = data.downloaded,
                strings = strings,
                onDownload = data.onDownload,
                progressText = if (data.downloading && data.downloadTotal > 0) {
                    davDownloadProgressText(strings.ar, data.downloadDone, data.downloadTotal)
                } else null,
                failureText = if (data.downloadFailed) strings.downloadFailed else null
            )
        }
        item { DavSectionHeader(strings.courseMapTitle, strings.courseMapSub) }
        // Proposal 11 (build 1.2.58): the cumulative test
        // appears once at least one chapter is completed.
        // 1.2.73: only on tracks that carry it (not Wadih —
        // the cumulative test was not ordered for Wadih).
        val doneCount = model.store.doneUnits(model.lang).size
        if (doneCount > 0 && model.store.track.hasCumulative) {
            item {
                DavCumulativeCard(strings = strings, doneCount = doneCount) {
                    model.onNavigate(DavDest.Cumulative(model.lang))
                }
            }
        }
        for ((sectionTitle, chapters) in davMapSections(data.index)) {
            if (sectionTitle != null) {
                item { DavMapSectionTitle(sectionTitle) }
            }
            items(chapters) { chapterDto ->
                val cardData = davChapterCardData(model.store, model.lang, strings, chapterDto, data.layers)
                DavChapterCard(data = cardData, strings = strings) {
                    cardData.chapter?.let { model.onNavigate(DavDest.Chapter(model.lang, it)) }
                }
            }
        }
        item { Spacer(Modifier.height(20.dp)) }
    }
}

@Composable
private fun DavMapSectionTitle(title: String) {
    Text(
        title,
        fontSize = 17.sp,
        fontWeight = FontWeight.Bold,
        color = brandInk(),
        modifier = Modifier.padding(top = 6.dp)
    )
}

/** One chapter card's display data, computed from the loaded
 * layers and the student's recorded progress — every number
 * real: the chapter's own filtered layer counts, its units'
 * completions, and the four-component segment summary. */
private fun davChapterCardData(
    store: DavidsonStore,
    lang: String,
    strings: DavStrings,
    chapterDto: DavidsonChapterDto,
    layers: Map<String, DavidsonLayerDto>
): DavChapterCardData {
    val chapter = chapterDto.chapter
    val problems = davSeenComponent(store, lang, DavidsonAccess.PROBLEMS_FILE, layers, chapter)
    val skills = davSeenComponent(store, lang, DavidsonAccess.SKILLS_FILE, layers, chapter)
    val drills = davDrillComponent(store, lang, layers, chapter)
    val ids = chapterDto.units.orEmpty().mapNotNull { it.id?.takeIf { id -> id.isNotBlank() } }
    val doneUnits = store.doneUnits(lang)
    val unitsDone = ids.count { it in doneUnits }
    // 1.2.73: only the components the track actually has
    // count — a layer-less track's card is a single units
    // segment, and it can complete on units alone.
    val components = if (store.track.hasLayers) {
        listOf(problems, skills, unitsDone to ids.size, drills)
    } else {
        listOf(unitsDone to ids.size)
    }
    val filled = components.count { davComponentDone(it) }
    val sub = listOfNotNull(
        chapterDto.bookPages?.takeIf { it.isNotBlank() }?.let { strings.bookPagesWord + " " + it },
        strings.unitsCountLabel(ids.size)
    ).joinToString(" · ")
    return DavChapterCardData(
        chapter = chapter,
        title = chapterDto.chapterTitle ?: chapter?.let { strings.chapterLabel(it) }.orEmpty(),
        sub = sub,
        filled = filled,
        segmentsTotal = components.size,
        unitsDone = unitsDone,
        unitsTotal = ids.size,
        complete = filled == components.size
    )
}

@Composable
private fun DavChapterCard(data: DavChapterCardData, strings: DavStrings, onClick: () -> Unit) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth().clickable(enabled = data.chapter != null) { onClick() }
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(
                    modifier = Modifier
                        .width(4.dp)
                        .height(44.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(GoldAccent)
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(data.title, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = davInk())
                    if (data.sub.isNotBlank()) {
                        Spacer(Modifier.height(3.dp))
                        Text(data.sub, fontSize = 12.5.sp, color = davMuted())
                    }
                }
                if (data.complete) {
                    Box(
                        modifier = Modifier.size(30.dp).clip(CircleShape)
                            .background(SuccessGreen),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.Check, contentDescription = null, tint = RoseSurface, modifier = Modifier.size(18.dp))
                    }
                } else if (data.unitsTotal > 0) {
                    DavPill(
                        strings.doneChip(data.unitsDone, data.unitsTotal),
                        MaterialTheme.colorScheme.surfaceVariant,
                        davMuted()
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            DavSegments(filled = data.filled, total = data.segmentsTotal)
        }
    }
}

/** Starts the manager's whole-track round for [lang] of this
 * store's track. */
private fun startDavTrackDownload(store: DavidsonStore, lang: String) {
    DavidsonTrackDownloadManager.shared.start(store.track.id, lang) { onProgress ->
        store.downloadTrack(lang, onProgress)
    }
}

/**
 * 1.2.72 D2: collects the download manager's state and fires
 * [onRoundCompleted] once when a round for [lang] finishes
 * successfully while the collecting screen is alive. Extracted
 * from DavidsonTrackScreen so the screen stays within its
 * length/complexity budget; the behaviour is the wiring that
 * used to sit inline there.
 */
@Composable
private fun rememberDavDownloadState(
    trackId: String,
    lang: String,
    onRoundCompleted: () -> Unit
): DavidsonTrackDownloadManager.State {
    val state by DavidsonTrackDownloadManager.shared.state.collectAsState()
    var seenCompletedRuns by remember(trackId, lang) { mutableStateOf(state.completedRuns) }
    LaunchedEffect(state.completedRuns) {
        if (state.completedRuns != seenCompletedRuns) {
            seenCompletedRuns = state.completedRuns
            if (state.lang == lang && state.trackId == trackId) onRoundCompleted()
        }
    }
    return state
}

// 1.2.72 D2: deliberate Compose state/callback threading — the
// row's whole contract is the round's published state (the
// ConceptsImagesIncompleteCard LongParameterList precedent).
@Suppress("LongParameterList")
@Composable
internal fun DavDownloadRow(
    downloading: Boolean,
    downloaded: Boolean,
    strings: DavStrings,
    onDownload: () -> Unit,
    // 1.2.72 D2: the running round's file counter («جارٍ التحميل
    // 3/25») and the decided failure text of a finished round.
    progressText: String? = null,
    failureText: String? = null
) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Button(enabled = !downloading, onClick = onDownload) {
                Text(if (downloaded) strings.downloaded else strings.downloadTrack)
            }
            if (downloading) {
                Spacer(Modifier.width(10.dp))
                CircularProgressIndicator(color = brandInk(), modifier = Modifier.size(20.dp))
                if (progressText != null) {
                    Spacer(Modifier.width(10.dp))
                    Text(progressText, fontSize = 13.sp, color = davMuted())
                }
            }
        }
        if (failureText != null) {
            Spacer(Modifier.height(6.dp))
            Text(
                failureText,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}
