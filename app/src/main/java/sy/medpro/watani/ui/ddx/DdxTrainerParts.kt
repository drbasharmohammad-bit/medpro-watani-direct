package sy.medpro.watani.ui.ddx

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import sy.medpro.watani.ui.CenteredContent
import sy.medpro.watani.ui.WidthBreakpoints
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import sy.medpro.watani.data.DdxCaseDto
import sy.medpro.watani.data.DdxDictionaryEntry
import sy.medpro.watani.data.DdxEnvelope
import sy.medpro.watani.data.PackDownloadManager
import sy.medpro.watani.data.WataniRepository
import sy.medpro.watani.ui.SlimBarTitle
import sy.medpro.watani.ui.SlimSubBar
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.brandInk

/**
 * Trainer-shell family of the DDx trainer (Wave 5 cluster 5
 * batch 5.3: extracted from DdxTrainerScreen.kt for its
 * Cyclomatic/LongMethod cures). The pack state lives in
 * [DdxPackState]; the screen root keeps the selection and the
 * filters. Bodies verbatim.
 */

/** Filter snapshot of the case list. */
data class DdxListFilters(
    val searchQuery: String,
    val systemFilter: String?,
    val difficultyFilter: String?
)

/** Callbacks of the trainer content / case list. */
data class DdxListCallbacks(
    val onSearchChange: (String) -> Unit,
    val onSystemFilterChange: (String?) -> Unit,
    val onDifficultyFilterChange: (String?) -> Unit,
    val onSelectCase: (String?) -> Unit
)

/** Screen-level actions of the trainer content. */
data class DdxContentCallbacks(
    val onBack: () -> Unit,
    val onExitCase: () -> Unit,
    val onRetry: () -> Unit,
    val onFirstAttemptSaved: () -> Unit
)

/**
 * The pack-loading state of the trainer (batch 5.3 state
 * holder): the installed envelope, the loading flag, the live
 * download progress, the status line and the saved first-attempt
 * records. The load/reload bodies are verbatim from
 * DdxTrainerScreen.
 */
class DdxPackState {
    var envelope by mutableStateOf<DdxEnvelope?>(null)
    var isLoading by mutableStateOf(true)
    var downloadProgress by mutableStateOf(0f)
    var statusText by mutableStateOf("جاري تحميل حزمة حالات التشخيص التفريقي...")
    var attemptRecords by mutableStateOf<Map<String, DdxAttemptRecord>>(emptyMap())

    /** Disk-only reload (cache audit fix F6, 1.2.45): reads the
     * installed pack, silently refreshes it if stale, and settles
     * the screen state. NEVER starts a download — the first
     * download belongs to PackDownloadManager, so it survives
     * leaving this screen; a reload that itself started downloads
     * would loop on the manager's completion signal. */
    // Catch convention: a reload failure keeps the shown envelope
    // (or the empty state's retry); it never crashes the screen.
    @Suppress("TooGenericExceptionCaught")
    fun reload(context: Context, scope: CoroutineScope) {
        scope.launch {
            // Skeleton only when nothing is shown yet (GermanCases pattern).
            if (envelope?.cases.isNullOrEmpty()) isLoading = true
            try {
                val repo = WataniRepository(context)
                var env = repo.getDdxEnvelope()
                // 1.2.6: silently refresh a stale local pack (see
                // WataniRepository.refreshSectionIfStale).
                if (env != null && repo.refreshSectionIfStale("ddx.json")) {
                    env = repo.getDdxEnvelope() ?: env
                }
                // An empty reload never blanks shown cases.
                if (!env?.cases.isNullOrEmpty() ||
                    envelope?.cases.isNullOrEmpty()
                ) {
                    envelope = env
                }
                attemptRecords = readDdxAttemptRecords(context)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.w("DdxTrainer", "ddx pack reload failed", e)
            } finally {
                isLoading = false
            }
        }
    }

    fun load(context: Context, scope: CoroutineScope) {
        scope.launch {
            val repo = WataniRepository(context)
            if (repo.getDdxEnvelope() == null) {
                // F6: hand the first download to the process-level
                // manager and stay in the loading state — the
                // observers in DdxPackEffects reload from disk the
                // moment it lands (or settle the failure state),
                // and leaving this screen no longer kills the
                // transfer.
                if (envelope?.cases.isNullOrEmpty()) isLoading = true
                PackDownloadManager.startDownload(context, "ddx.json")
            } else {
                reload(context, scope)
            }
        }
    }

    /** F6 observer: a finished download reloads from disk. */
    fun onCompletedRuns(context: Context, scope: CoroutineScope, completedRuns: Int) {
        if (envelope == null && completedRuns > 0) {
            reload(context, scope)
        }
    }

    /** F6 observer: a failed download settles the loading state
     * (the empty state offers the retry). */
    fun onFailedOrDownloading(failed: Set<String>, downloading: Set<String>) {
        if ("ddx.json" in failed && "ddx.json" !in downloading && envelope == null) {
            isLoading = false
        }
    }

    /** F6 observer: the live progress feeds the download bar. */
    fun onProgress(progress: Float?) {
        progress?.let { downloadProgress = it }
    }
}

/** The pack effects of the trainer: the initial load and the
 * F6 manager observers, verbatim wiring. */
@Composable
internal fun DdxPackEffects(pack: DdxPackState, context: Context, scope: CoroutineScope) {
    LaunchedEffect(Unit) {
        pack.load(context, scope)
    }
    val packState by PackDownloadManager.state.collectAsStateWithLifecycle()
    LaunchedEffect(packState.completedRuns["ddx.json"]) {
        pack.onCompletedRuns(context, scope, packState.completedRuns["ddx.json"] ?: 0)
    }
    LaunchedEffect(packState.failed, packState.downloading) {
        pack.onFailedOrDownloading(packState.failed, packState.downloading)
    }
    LaunchedEffect(packState.progress["ddx.json"]) {
        pack.onProgress(packState.progress["ddx.json"])
    }
}

/** The trainer content under the slim bar: loading / case play
 * / empty / case list dispatch, verbatim. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DdxTrainerContent(
    pack: DdxPackState,
    selectedCase: DdxCaseDto?,
    filters: DdxListFilters,
    listCallbacks: DdxListCallbacks,
    callbacks: DdxContentCallbacks
) {
    val cases = pack.envelope?.cases.orEmpty()
    val dictionary = remember(cases) { ddxDictionaryOf(cases) }
    Scaffold(
        topBar = {
            // Slim chrome (1.2.7): 48dp sub-bar instead of the 64dp block.
            SlimSubBar(onBack = { if (selectedCase != null) callbacks.onExitCase() else callbacks.onBack() }) {
                // Chief complaint, never the case title: a title
                // may name the final diagnosis before answering.
                SlimBarTitle(selectedCase?.chiefComplaintAr ?: "مدرّب التشخيص التفريقي")
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier.fillMaxSize().padding(padding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            CenteredContent(maxWidth = WidthBreakpoints.READING_MAX) {
            when {
                pack.isLoading -> DdxLoadingState(pack)
                selectedCase != null -> {
                    DdxCasePlay(
                        case = selectedCase,
                        dictionary = dictionary,
                        hasFirstAttempt = pack.attemptRecords.containsKey(selectedCase.id),
                        onFirstAttemptSaved = callbacks.onFirstAttemptSaved,
                        onExitToList = callbacks.onExitCase
                    )
                }
                cases.isEmpty() -> DdxEmptyPackState(onRetry = callbacks.onRetry)
                else -> DdxCaseList(
                    cases = cases,
                    attemptRecords = pack.attemptRecords,
                    filters = filters,
                    callbacks = listCallbacks
                )
            }
            }
        }
    }
}

/** The loading state of the trainer, verbatim. */
@Composable
internal fun DdxLoadingState(pack: DdxPackState) {
Column(
    modifier = Modifier.fillMaxSize().padding(24.dp),
    verticalArrangement = Arrangement.Center,
    horizontalAlignment = Alignment.CenterHorizontally
) {
    CircularProgressIndicator(color = brandInk())
    Spacer(modifier = Modifier.height(16.dp))
    Text(sy.medpro.watani.data.tr(pack.statusText), fontWeight = FontWeight.Bold)
    Spacer(modifier = Modifier.height(8.dp))
    LinearProgressIndicator(
        progress = { pack.downloadProgress },
        modifier = Modifier.fillMaxWidth().height(8.dp),
        color = brandInk()
    )
}
}

/** The empty-pack state of the trainer, verbatim. */
@Composable
internal fun DdxEmptyPackState(onRetry: () -> Unit) {
Column(
    modifier = Modifier.fillMaxSize().padding(24.dp),
    verticalArrangement = Arrangement.Center,
    horizontalAlignment = Alignment.CenterHorizontally
) {
    Icon(
        Icons.Default.CloudDownload,
        contentDescription = null,
        tint = brandInk(),
        modifier = Modifier.size(64.dp)
    )
    Spacer(modifier = Modifier.height(12.dp))
    Text(sy.medpro.watani.data.tr("تعذر تحميل حزمة الحالات."), fontWeight = FontWeight.Bold, fontSize = 16.sp)
    Spacer(modifier = Modifier.height(8.dp))
    Button(
        shape = MaterialTheme.shapes.medium,
        onClick = onRetry,
        colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary)
    ) {
        Text(sy.medpro.watani.data.tr("إعادة المحاولة"))
    }
}
}

/** Diagnosis dictionary of the whole bank: every reference
 * diagnosis, de-duplicated on the diagnosis_en identity key,
 * verbatim from DdxTrainerScreen. */
internal fun ddxDictionaryOf(cases: List<DdxCaseDto>): List<DdxDictionaryEntry> {
    val byKey = linkedMapOf<String, DdxDictionaryEntry>()
    cases.forEach { c ->
        c.differentialReference.orEmpty().forEach { ref ->
            val en = ref.diagnosisEn?.trim().orEmpty()
            if (en.isNotEmpty() && !byKey.containsKey(en.lowercase())) {
                byKey[en.lowercase()] = DdxDictionaryEntry(
                    diagnosisAr = ref.diagnosisAr ?: en,
                    diagnosisEn = en
                )
            }
        }
    }
    return byKey.values.toList()
}

/** The case-list filter. Search is spelling-insensitive
 * (ddxTypingPicksInstantly): the same normalization as the
 * diagnosis picker, so «الم صدر» finds «ألم صدر» instead of
 * silently filtering the list to nothing. */
internal fun ddxFilteredCases(
    cases: List<DdxCaseDto>,
    filters: DdxListFilters
): List<DdxCaseDto> {
    val query = ddxNormalizeSearchText(filters.searchQuery)
    return cases.filter { c ->
        (filters.systemFilter == null || c.systemAr == filters.systemFilter) &&
            (filters.difficultyFilter == null || c.difficulty == filters.difficultyFilter) &&
            // Search matches complaint/specialty only — matching
            // the title would let a diagnosis name fish out its
            // case from the list.
            (query.isEmpty() ||
                ddxNormalizeSearchText(c.chiefComplaintAr ?: "").contains(query) ||
                ddxNormalizeSearchText(c.specialtyAr ?: "").contains(query))
    }
}

/** The case list: search field, filter chips and the case
 * cards, verbatim. */
@Composable
internal fun DdxCaseList(
    cases: List<DdxCaseDto>,
    attemptRecords: Map<String, DdxAttemptRecord>,
    filters: DdxListFilters,
    callbacks: DdxListCallbacks
) {
    val systems = remember(cases) {
        cases.mapNotNull { it.systemAr }.filter { it.isNotBlank() }.distinct()
    }
    val filtered = ddxFilteredCases(cases, filters)
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        OutlinedTextField(
            value = filters.searchQuery,
            onValueChange = callbacks.onSearchChange,
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(sy.medpro.watani.data.tr("بحث بالشكاية أو الاختصاص")) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true
        )
        Spacer(modifier = Modifier.height(10.dp))
        DdxSystemFilterRow(systems, filters, callbacks)
        Spacer(modifier = Modifier.height(6.dp))
        DdxDifficultyFilterRow(filters, callbacks)
        Spacer(modifier = Modifier.height(12.dp))
        if (filtered.isEmpty()) {
            Text(sy.medpro.watani.data.tr("لا حالات مطابقة للتصفية الحالية."),
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            )
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
            items(filtered, key = { it.id ?: (it.chiefComplaintAr ?: "") }) { c ->
                DdxCaseCard(case = c, record = attemptRecords[c.id], onClick = { callbacks.onSelectCase(c.id) })
            }
            }
        }
    }
}

/** One case card of the list, verbatim. */
@Composable
internal fun DdxCaseCard(case: DdxCaseDto, record: DdxAttemptRecord?, onClick: () -> Unit) {
    val c = case
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        modifier = Modifier.fillMaxWidth()
            .clickable { onClick() }
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Complaint + system/specialty only — no case title
            // in the list (it may name the final diagnosis).
            Text(
                c.chiefComplaintAr ?: "حالة تفريقية",
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
            )
            Spacer(modifier = Modifier.height(6.dp))
            DdxCaseCardMetaRows(c)
            DdxCaseRecordRow(record)
        }
    }
}
