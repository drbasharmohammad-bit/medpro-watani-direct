@file:Suppress("MagicNumber") // أعداد عرض ثابتة

package sy.medpro.watani.ui.cases

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import sy.medpro.watani.ui.PremiumListSkeleton
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PendingActions
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import sy.medpro.watani.data.ClinicalCaseDto
import sy.medpro.watani.data.PackDownloadManager
import sy.medpro.watani.data.WataniRepository
import sy.medpro.watani.data.WorkerActivationApi
import sy.medpro.watani.ui.activation.ActivationPromptDialog
import sy.medpro.watani.ui.drawer.DrawerScreenScaffold
import sy.medpro.watani.ui.icons.SubjectIcon
import sy.medpro.watani.ui.icons.subjectIconRes
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.goldInk
import sy.medpro.watani.ui.theme.lineColor

/**
 * الحالات الألمانية — its OWN section for `v1/cases_de.json` (436
 * German-language virtual-patient cases), per the doctor's explicit
 * order. The file has exactly the cases.json envelope/DTO shape, so
 * the list mirrors CasesScreen and the player is the shared
 * CasePlayerScreen; only the loading path and the section identity
 * are separate. Case text is German, so titles/presentations render
 * LTR inside the RTL app chrome.
 */
/** The German-cases screen's snapshot state (batch 5.7 extraction:
 * the screen's remembered list/load/selection state, grouped so the
 * content children stay within the parameter budget; initial values
 * and mutation sites are the screen's own, verbatim). */
private class GermanCasesState {
    var cases by mutableStateOf<List<ClinicalCaseDto>>(emptyList())
    var isLoading by mutableStateOf(true)
    var errorMessage by mutableStateOf<String?>(null)
    var selectedCase by mutableStateOf<ClinicalCaseDto?>(null)
    var searchQuery by mutableStateOf("")
    var activated by mutableStateOf(false)
    var showActivation by mutableStateOf(false)
}

// Disk-only reload (F6): reads the installed pack, silently
// refreshes it if stale, and settles the screen state. NEVER
// starts a download — a reload that did would loop on the
// manager's completion signal.
// Catch convention: T13 documented keep — same visible-error reload pattern as T9.
@Suppress("TooGenericExceptionCaught")
private suspend fun reloadGermanCases(state: GermanCasesState, context: android.content.Context) {
    // 1.2.93: a refresh over already-shown cases never swaps
    // the list for the skeleton (the visible blink).
    if (state.cases.isEmpty()) state.isLoading = true
    state.errorMessage = null
    try {
        val repo = WataniRepository(context)
        var env = repo.getCasesDeEnvelope()
        // 1.2.6: silently refresh a stale local pack (see
        // WataniRepository.refreshSectionIfStale).
        if (env != null && repo.refreshSectionIfStale("cases_de.json")) {
            env = repo.getCasesDeEnvelope() ?: env
        }
        if (env != null && !env.cases.isNullOrEmpty()) {
            // Keep the shown instance when ids are unchanged:
            // swapping the list is the visible blink.
            if (!sy.medpro.watani.data.sameClinicalCaseIds(state.cases, env.cases!!)) {
                state.cases = env.cases!!
            }
        } else if (state.cases.isEmpty()) {
            state.errorMessage = "تعذر تحميل الحالات الألمانية. تحقق من الاتصال وحاول مجددًا."
        }
    } catch (e: Exception) {
        state.errorMessage = "خطأ في الاتصال: ${e.localizedMessage ?: "تأكد من اتصالك بالإنترنت"}"
    } finally {
        state.isLoading = false
    }
}

// Entry point (cache audit fix F6, 1.2.45): with no pack on
// disk, the first download is handed to the process-level
// PackDownloadManager and the screen stays in its loading
// state — leaving the screen no longer kills the transfer,
// and the observers below reload from disk when it lands.
private suspend fun loadGermanCases(state: GermanCasesState, context: android.content.Context) {
    val repo = WataniRepository(context)
    if (repo.getCasesDeEnvelope() == null) {
        state.isLoading = true
        state.errorMessage = null
        PackDownloadManager.startDownload(context, "cases_de.json")
    } else {
        reloadGermanCases(state, context)
    }
}

@Composable
fun GermanCasesScreen(onBack: () -> Unit) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state = remember {
        GermanCasesState().also {
            it.activated = WorkerActivationApi.isActivated(context)
            // 1.2.93 flicker fix: seed from the process parse
            // cache so a repeat entry renders the list on the
            // first frame — no skeleton blink. The background
            // load below still validates and refreshes.
            WataniRepository.peekGermanCases()?.let { cached ->
                it.cases = cached
                it.isLoading = false
            }
        }
    }

    // ---- Unified activation gate (same pattern as FirstAidSectionScreen) ----
    // The ONLY entitlement check is WorkerActivationApi.isActivated —
    // the app's single unified activation state (stored token +
    // expiry, no network), shared with CasesScreen and First Aid.
    // The German list is ONE family: the first 10 cases in display
    // order are free, from the 11th on activation is required
    // (CaseAccessRules in CasesScreen.kt).
    LaunchedEffect(state.selectedCase) {
        // Re-read on entry and on return from the player.
        if (state.selectedCase == null) {
            state.activated = WorkerActivationApi.isActivated(context)
        }
    }
    if (state.showActivation) {
        ActivationPromptDialog(
            onDismiss = { state.showActivation = false },
            onActivated = {
                state.activated = true
                state.showActivation = false
            }
        )
    }

    LaunchedEffect(Unit) { loadGermanCases(state, context) }
    // Owner rule 2026-12-13: entering the German section
    // starts ONE background download of all 436 narrations
    // (9 bundles, ~172 MB, resumable); every case then plays
    // offline. Idempotent — a finished section costs nothing.
    LaunchedEffect(Unit) {
        sy.medpro.watani.data.SectionAudioDownloads.start(
            context, sy.medpro.watani.data.AudioSection.GERMAN
        )
    }

    // F6: the manager announces the pack's fate — completion
    // reloads from disk; failure also reloads, which settles the
    // screen with its error text (the retry calls loadGermanCases).
    val packState by PackDownloadManager.state.collectAsStateWithLifecycle()
    GermanCasesPackEffects(state, context, packState)

    if (state.selectedCase != null) {
        CasePlayerScreen(caseItem = state.selectedCase!!, onBack = { state.selectedCase = null }, german = true)
        return
    }

    DrawerScreenScaffold(title = sy.medpro.watani.data.tr("الحالات الألمانية (Deutsche Fälle)"), onBack = onBack) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(padding)
        ) {
            when {
                state.isLoading -> PremiumListSkeleton(caption = "جاري تحميل الحالات الألمانية...")
                state.errorMessage != null || state.cases.isEmpty() -> GermanCasesErrorState(
                    errorMessage = state.errorMessage,
                    onRetry = { scope.launch { loadGermanCases(state, context) } }
                )
                else -> GermanCasesList(state, context)
            }
        }
    }
}

/** The pack-download fate effects (batch 5.7 detekt cure:
 * extracted verbatim from [GermanCasesScreen]). */
@Composable
private fun GermanCasesPackEffects(
    state: GermanCasesState,
    context: android.content.Context,
    packState: sy.medpro.watani.data.PackDownloadState
) {
    LaunchedEffect(packState.completedRuns["cases_de.json"]) {
        if (state.cases.isEmpty() && (packState.completedRuns["cases_de.json"] ?: 0) > 0) {
            reloadGermanCases(state, context)
        }
    }
    LaunchedEffect(packState.failed, packState.downloading) {
        if ("cases_de.json" in packState.failed &&
            "cases_de.json" !in packState.downloading && state.cases.isEmpty()
        ) {
            reloadGermanCases(state, context)
        }
    }
}

/** The load-failure branch (batch 5.7 extraction, verbatim). */
@Composable
private fun GermanCasesErrorState(errorMessage: String?, onRetry: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Default.PendingActions, contentDescription = null, tint = goldInk(), modifier = Modifier.size(56.dp))
        Spacer(modifier = Modifier.height(14.dp))
        Text(sy.medpro.watani.data.tr("تعذر تحميل الحالات الألمانية"), fontWeight = FontWeight.Bold, fontSize = 18.sp, color = brandInk())
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = errorMessage ?: "حدث خطأ أثناء التحميل.",
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        Spacer(modifier = Modifier.height(20.dp))
        Button(
            onClick = onRetry,
            colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
            shape = MaterialTheme.shapes.medium
        ) {
            Icon(Icons.Default.Refresh, contentDescription = null)
            Spacer(modifier = Modifier.width(6.dp))
            Text(sy.medpro.watani.data.tr("إعادة المحاولة"), fontWeight = FontWeight.Bold)
        }
    }
}

/** The search field + case list (batch 5.7 extraction, verbatim). */
@Composable
private fun GermanCasesList(state: GermanCasesState, context: android.content.Context) {
    // Ranks on the FULL list (single family: all flags
    // false), so search filtering never changes a rank.
    val familyRanks = CaseAccessRules.familyRanks(List(state.cases.size) { false })
    val filtered = state.cases.withIndex().filter { (_, caseItem) ->
        state.searchQuery.isBlank() ||
            caseItem.title?.contains(state.searchQuery, ignoreCase = true) == true ||
            caseItem.specialty?.contains(state.searchQuery, ignoreCase = true) == true ||
            caseItem.presentation?.contains(state.searchQuery, ignoreCase = true) == true
    }
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        sy.medpro.watani.ui.newtools.SectionAudioDownloadBanner(
            theme = sy.medpro.watani.ui.newtools.appToolTheme(),
            section = sy.medpro.watani.data.AudioSection.GERMAN
        )
        OutlinedTextField(
            value = state.searchQuery,
            onValueChange = { state.searchQuery = it },
            label = { Text(sy.medpro.watani.data.tr("بحث في الحالات الألمانية...")) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = brandInk()) },
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            items(filtered, key = { it.value.id ?: it.value.title ?: "" }) { indexed ->
                val caseItem = indexed.value
                val rankInFamily = familyRanks.getOrElse(indexed.index) { Int.MAX_VALUE }
                val locked = CaseAccessRules.isLockedRank(rankInFamily, state.activated)
                GermanCaseCard(
                    caseItem = caseItem,
                    locked = locked,
                    onClick = {
                        // Fresh read at the click (see CasesScreen).
                        val nowActivated = WorkerActivationApi.isActivated(context)
                        state.activated = nowActivated
                        if (CaseAccessRules.isFreeRank(rankInFamily, nowActivated)) {
                            state.selectedCase = caseItem
                        } else {
                            state.showActivation = true
                        }
                    }
                )
            }
        }
    }
}

/** One case card (batch 5.7 extraction, verbatim). */
@Composable
private fun GermanCaseCard(caseItem: ClinicalCaseDto, locked: Boolean, onClick: () -> Unit) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = BorderStroke(1.dp, lineColor()),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            GermanCaseCardHeader(caseItem)
            Spacer(modifier = Modifier.height(8.dp))
            GermanCaseTitleBlock(caseItem, locked)
        }
    }
}

/** The case card's header row: specialty chip + XP badge (batch
 * 5.7 detekt cure: extracted verbatim from [GermanCaseCard]). */
@Composable
private fun GermanCaseCardHeader(caseItem: ClinicalCaseDto) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            color = brandInk().copy(alpha = 0.1f),
            shape = MaterialTheme.shapes.small
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (subjectIconRes(caseItem.specialty) != null) {
                    SubjectIcon(caseItem.specialty, Modifier.size(13.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                }
                Text(
                    text = caseItem.specialty ?: "Allgemeinmedizin",
                    color = brandInk(),
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp
                )
            }
        }
        Surface(
            color = goldInk().copy(alpha = 0.2f),
            shape = MaterialTheme.shapes.small
        ) {
            Text(text = sy.medpro.watani.data.tr("+${caseItem.xpReward ?: 50} XP"),
                color = goldInk(),
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                lineHeight = 17.sp,
                softWrap = false,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}

/** The case card's LTR title block (batch 5.7 detekt cure:
 * extracted verbatim from [GermanCaseCard]). */
@Composable
private fun GermanCaseTitleBlock(caseItem: ClinicalCaseDto, locked: Boolean) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = caseItem.title ?: "Klinischer Fall",
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    lineHeight = 25.sp,
                    color = brandInk(),
                    modifier = Modifier.weight(1f).padding(top = 2.dp)
                )
                if (locked) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = sy.medpro.watani.data.tr("Nur für aktivierte Konten"),
                        tint = GoldAccent,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = caseItem.presentation ?: "",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
