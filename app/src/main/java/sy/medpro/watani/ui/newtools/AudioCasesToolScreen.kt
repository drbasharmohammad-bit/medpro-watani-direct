package sy.medpro.watani.ui.newtools

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import sy.medpro.watani.data.NewToolKind
import sy.medpro.watani.data.ToolCaseDto
import sy.medpro.watani.data.ToolsContentRepository
import sy.medpro.watani.data.ToolsProgressStore
import sy.medpro.watani.ui.CenteredContent
import sy.medpro.watani.ui.WidthBreakpoints
import sy.medpro.watani.ui.theme.MaroonInk

/**
 * حالات سريرية صوتية (audioCasesTool) — English listening
 * cases: narration + transcript, requestable investigations
 * (−5 points each), one scored question (100 points), instant
 * feedback and explanation. Gated like forensic/outbreak/
 * poison: 10 free completions, then activated students.
 *
 * Scale (200 cases): the sync downloads only the cases bundle;
 * each narration MP3 downloads on its case's first open and is
 * kept for offline use (audioDownloadOnFirstOpen — see
 * [ToolsContentRepository]). The list is a LazyColumn (two
 * columns on tablet ≥840dp) with search and specialty/solved
 * filters, so 200 cases stay smooth. Sessions are cached per
 * case while the tool is open: leaving an unfinished case and
 * returning resumes it; leaving the tool releases every player.
 */
@Composable
// One cohesive Compose layout; splitting it would scatter one visual unit.
@Suppress("LongMethod")
fun AudioCasesToolScreen(onBack: () -> Unit, onOpenMistakes: () -> Unit) {
    val context = LocalContext.current
    val theme = appToolTheme()
    val repository = remember { ToolsContentRepository(context) }
    // 1.2.93 flicker fix: seed from the process cache so a
    // repeat entry shows the cases on the first frame; the
    // sync banner only appears when there is nothing to show
    // yet (a background refresh over a shown list never
    // shifts the layout).
    var cases by remember {
        // First frame seeds ONLY from the process cache (warmed
        // on IO when the drawer opened). The local bundle parse
        // never runs on the main thread during composition; on a
        // cold cache the IO load in refresh() fills the list.
        mutableStateOf(
            repository.peekLocalCases(NewToolKind.AUDIO_CASES).orEmpty()
        )
    }
    var syncing by remember { mutableStateOf(cases.isEmpty()) }
    var syncError by remember { mutableStateOf<String?>(null) }
    var progressDone by remember { mutableIntStateOf(0) }
    var progressTotal by remember { mutableIntStateOf(0) }
    var downloadComplete by remember { mutableStateOf(false) }
    var selectedId by remember { mutableStateOf<String?>(null) }
    var listVersion by remember { mutableIntStateOf(0) }
    val sessions = remember { mutableMapOf<String, AudioCaseGame>() }
    val scope = rememberCoroutineScope()

    fun refresh() {
        scope.launch {
            if (cases.isEmpty()) syncing = true
            downloadComplete = false
            // Cold cache: local parse on IO first, shown at once;
            // the network sync then only replaces the list when
            // its ids actually changed (no blink, no scroll reset).
            if (cases.isEmpty()) {
                val local = kotlinx.coroutines.withContext(
                    kotlinx.coroutines.Dispatchers.IO
                ) { repository.listLocalCases(NewToolKind.AUDIO_CASES) }
                if (local.isNotEmpty()) {
                    cases = local
                    syncing = false
                }
            }
            val result = repository.sync(NewToolKind.AUDIO_CASES) { done, total ->
                progressDone = done
                progressTotal = total
            }
            val fresh = kotlinx.coroutines.withContext(
                kotlinx.coroutines.Dispatchers.IO
            ) { repository.listLocalCases(NewToolKind.AUDIO_CASES) }
            if (!sy.medpro.watani.data.sameToolCaseIds(cases, fresh)) {
                cases = fresh
            }
            syncing = false
            syncError = result.error
            downloadComplete = result.failed.isEmpty() && result.error == null
            // Owner rule 2026-12-13: entering the section
            // starts ONE background download of all 200
            // narrations (8 packs, ~70 MB, resumable); every
            // case then plays offline. Idempotent.
            sy.medpro.watani.data.SectionAudioDownloads.start(
                context, sy.medpro.watani.data.AudioSection.ENGLISH
            )
        }
    }

    LaunchedEffect(Unit) { refresh() }
    // Leaving the tool releases every cached player.
    DisposableEffect(Unit) {
        onDispose { sessions.values.forEach { it.onExitCase() } }
    }

    val selected = cases.firstOrNull { it.id == selectedId }
    if (selected == null) {
        AudioCaseListScreen(
            theme = theme,
            context = context,
            repository = repository,
            cases = cases,
            syncing = syncing,
            syncError = syncError,
            progressDone = progressDone,
            progressTotal = progressTotal,
            downloadComplete = downloadComplete,
            listVersion = listVersion,
            onBack = onBack,
            onOpen = { selectedId = it.id },
            onRetrySync = { refresh() }
        )
        return
    }
    val game = sessions.getOrPut(selected.id ?: "") {
        AudioCaseGame(context, repository, selected)
    }
    AudioCasePlayScreen(
        theme = theme,
        game = game,
        onExitToList = {
            game.onExitCase()
            selectedId = null
            listVersion++
        },
        onOpenMistakes = onOpenMistakes
    )
}

/** The case library: hero, search, filters, and the lazy case list/grid. */
@Composable
// One cohesive Compose layout; splitting it would scatter one visual unit.
@Suppress("LongParameterList", "LongMethod")
private fun AudioCaseListScreen(
    theme: NewToolTheme,
    context: Context,
    repository: ToolsContentRepository,
    cases: List<ToolCaseDto>,
    syncing: Boolean,
    syncError: String?,
    progressDone: Int,
    progressTotal: Int,
    downloadComplete: Boolean,
    listVersion: Int,
    onBack: () -> Unit,
    onOpen: (ToolCaseDto) -> Unit,
    onRetrySync: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    var specialty by remember { mutableStateOf<String?>(null) }
    var solvedFilter by remember { mutableStateOf(AudioSolvedFilter.ALL) }
    // Solved state is read once per list entry (not per card
    // recomposition) — 200 cases stay cheap.
    val bestPoints = remember(cases, listVersion) {
        cases.mapNotNull { case ->
            case.id?.takeIf {
                ToolsProgressStore.isSolved(context, NewToolKind.AUDIO_CASES, it)
            }?.let {
                it to ToolsProgressStore.bestPoints(context, NewToolKind.AUDIO_CASES, it)
            }
        }.toMap()
    }
    val filtered = remember(cases, query, specialty, solvedFilter, bestPoints) {
        AudioCaseLogic.filterCases(
            cases, query, specialty, solvedFilter, bestPoints.keys
        )
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(theme.background)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        CenteredContent(maxWidth = WidthBreakpoints.CONTENT_MAX) {
            AudioHeader(
                theme = theme,
                title = sy.medpro.watani.data.tr("حالات سريرية صوتية"),
                backLabel = "رجوع",
                points = bestPoints.values.sum(),
                onBack = onBack
            )
        }
        Spacer(modifier = Modifier.height(14.dp))
        CenteredContent(
            maxWidth = WidthBreakpoints.CONTENT_MAX,
            modifier = Modifier.weight(1f)
        ) {
            AudioCaseCards(
                    theme = theme,
                    repository = repository,
                    cases = cases,
                    filtered = filtered,
                    bestPoints = bestPoints,
                    syncing = syncing,
                    syncError = syncError,
                    onOpen = onOpen,
                    onRetrySync = onRetrySync,
                    onClearFilters = {
                        query = ""
                        specialty = null
                        solvedFilter = AudioSolvedFilter.ALL
                    },
                    header = {
                        Column {
                            AudioListHero(
                                theme = theme,
                                solved = bestPoints.size,
                                total = cases.size
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            ToolDownloadStatus(
                                theme = theme, syncing = syncing, syncError = syncError,
                                progressDone = progressDone, progressTotal = progressTotal,
                                downloadComplete = downloadComplete, onRetrySync = onRetrySync
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            SectionAudioDownloadBanner(
                                theme = theme,
                                section = sy.medpro.watani.data.AudioSection.ENGLISH
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                        }
                    },
                    stickyBar = {
                        if (cases.isNotEmpty()) {
                            Column {
                                AudioSearchField(theme = theme, query = query) { query = it }
                                Spacer(modifier = Modifier.height(10.dp))
                                AudioFilterChips(
                                    theme = theme,
                                    specialties = AudioCaseLogic.specialties(cases),
                                    specialty = specialty,
                                    solvedFilter = solvedFilter,
                                    onSpecialty = { specialty = it },
                                    onSolvedFilter = { solvedFilter = it }
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(text = sy.medpro.watani.data.tr("${filtered.size} من ${cases.size} حالة"),
                                    color = theme.mutedOnDark,
                                    fontSize = 12.sp
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                            }
                        }
                    }
                )
        }
    }
}

/** Maroon hero: what the tool is, listening progress, level badge. */
@Composable
// One cohesive Compose layout; splitting it would scatter one visual unit.
@Suppress("LongMethod")
private fun AudioListHero(theme: NewToolTheme, solved: Int, total: Int) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(10.dp, RoundedCornerShape(24.dp), clip = false)
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.linearGradient(
                    listOf(theme.accent, theme.accent.copy(alpha = 0.78f))
                )
            )
            .border(1.dp, theme.gold.copy(alpha = 0.55f), RoundedCornerShape(24.dp))
            .padding(horizontal = 20.dp, vertical = 18.dp)
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(theme.gold),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Headphones,
                        contentDescription = null,
                        tint = MaroonInk,
                        modifier = Modifier.size(28.dp)
                    )
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = sy.medpro.watani.data.tr("استمع، استقصِ، شخّص"),
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 19.sp
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(text = sy.medpro.watani.data.tr("حالات بالإنجليزية صوتاً ونصاً — كل استقصاء يخصم 5 نقاط، " +
                            "والإجابة الصحيحة 100 نقطة. أصوات القسم كلها تتحمّل " +
                            "مرة واحدة وبعدها تعمل دون اتصال."),
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 13.sp,
                        lineHeight = 19.sp
                    )
                }
            }
            if (total > 0) {
                Spacer(modifier = Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(text = sy.medpro.watani.data.tr("$solved من $total محلولة"),
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White.copy(alpha = 0.18f))
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = AudioCaseLogic.badgeLabel(solved),
                            color = theme.gold,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                CompositionLocalProvider(
                    LocalLayoutDirection provides LayoutDirection.Ltr
                ) {
                    LinearProgressIndicator(
                        progress = { solved.toFloat() / total.toFloat() },
                        modifier = Modifier.fillMaxWidth().height(7.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = theme.gold,
                        trackColor = Color.White.copy(alpha = 0.25f)
                    )
                }
            }
        }
    }
}

@Composable
private fun AudioSearchField(
    theme: NewToolTheme,
    query: String,
    onQueryChange: (String) -> Unit
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        placeholder = {
            Text(text = sy.medpro.watani.data.tr("ابحث برقم الحالة أو عنوانها أو اختصاصها…"),
                color = theme.mutedOnDark,
                fontSize = 14.sp
            )
        },
        leadingIcon = {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = null,
                tint = theme.accent
            )
        },
        trailingIcon = if (query.isNotEmpty()) {
            {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = sy.medpro.watani.data.tr("مسح البحث"),
                    tint = theme.mutedOnDark,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable { onQueryChange("") }
                        .padding(6.dp)
                )
            }
        } else {
            null
        },
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = theme.gold,
            unfocusedBorderColor = theme.outline.copy(alpha = 0.5f),
            focusedContainerColor = theme.paper,
            unfocusedContainerColor = theme.paper,
            focusedTextColor = theme.paperText,
            unfocusedTextColor = theme.paperText
        )
    )
}

/** Solved-state chips + one chip per primary specialty (horizontal scroll). */
@Composable
@Suppress("LongParameterList")
private fun AudioFilterChips(
    theme: NewToolTheme,
    specialties: List<String>,
    specialty: String?,
    solvedFilter: AudioSolvedFilter,
    onSpecialty: (String?) -> Unit,
    onSolvedFilter: (AudioSolvedFilter) -> Unit
) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            FilterChip(
                theme, "الكل", solvedFilter == AudioSolvedFilter.ALL
            ) { onSolvedFilter(AudioSolvedFilter.ALL) }
        }
        item {
            FilterChip(
                theme, "غير محلولة", solvedFilter == AudioSolvedFilter.UNSOLVED
            ) { onSolvedFilter(AudioSolvedFilter.UNSOLVED) }
        }
        item {
            FilterChip(
                theme, "محلولة ✓", solvedFilter == AudioSolvedFilter.SOLVED
            ) { onSolvedFilter(AudioSolvedFilter.SOLVED) }
        }
        item {
            FilterChip(theme, "كل الاختصاصات", specialty == null) {
                onSpecialty(null)
            }
        }
        items(specialties) { name ->
            FilterChip(theme, name, specialty == name) {
                onSpecialty(if (specialty == name) null else name)
            }
        }
    }
}

@Composable
private fun FilterChip(
    theme: NewToolTheme,
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) theme.accent else theme.surfaceVariant)
            .border(
                1.dp,
                if (selected) theme.gold else theme.outline.copy(alpha = 0.35f),
                RoundedCornerShape(16.dp)
            )
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Text(text = sy.medpro.watani.data.tr(label),
            color = if (selected) Color.White else theme.paperText,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            fontSize = 13.sp
        )
    }
}

