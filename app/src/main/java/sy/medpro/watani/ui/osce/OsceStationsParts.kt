package sy.medpro.watani.ui.osce

import android.content.Context
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.PendingActions
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.OsceChecklistItem
import sy.medpro.watani.data.OsceStation
import sy.medpro.watani.data.PackDownloadManager
import sy.medpro.watani.data.WataniRepository
import sy.medpro.watani.ui.isMediumWidth
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.MaroonDeep
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.goldInk
import sy.medpro.watani.ui.theme.lineColor

/**
 * The OSCE pack load state, held in one remembered object (the
 * DosingLoadState pattern): the disk reload + first-download entry
 * point live here so the screen body stays a flat dispatch.
 */
// Catch convention: T17 documented keep — same visible-error reload pattern as T9
// (carried from OsceStationsScreen: its @Suppress scoped this catch while the
// reload lived inside that composable).
@Suppress("TooGenericExceptionCaught")
internal class OsceLoadState(private val context: Context) {
    var stations by mutableStateOf<List<OsceStation>>(emptyList())
    var isLoading by mutableStateOf(true)
    var errorMessage by mutableStateOf<String?>(null)

    // Disk-only reload (F6): reads the installed pack, silently
    // refreshes it if stale, and settles the screen state. NEVER
    // starts a download — a reload that did would loop on the
    // manager's completion signal.
    suspend fun reload() {
        // Skeleton only when nothing is shown yet (GermanCases pattern).
        if (stations.isEmpty()) isLoading = true
        errorMessage = null
        try {
            val repo = WataniRepository(context)
            var env = repo.getOsceEnvelope()
            // 1.2.6: silently refresh a stale local pack (see
            // WataniRepository.refreshSectionIfStale).
            if (env != null && repo.refreshSectionIfStale("osce.json")) {
                env = repo.getOsceEnvelope() ?: env
            }
            if (env != null && !env.stations.isNullOrEmpty()) {
                stations = env.stations!!
            } else if (stations.isEmpty()) {
                errorMessage = "تعذر تحميل محطات الـ OSCE. يرجى التحقق من اتصال الإنترنت وإعادة المحاولة."
            }
        } catch (e: Exception) {
            if (stations.isEmpty()) errorMessage = "خطأ في الاتصال: ${e.localizedMessage ?: "تأكد من اتصالك بالإنترنت"}"
        } finally {
            isLoading = false
        }
    }

    // Entry point (cache audit fix F6, 1.2.45): with no pack on
    // disk, the first download is handed to the process-level
    // PackDownloadManager and the screen stays in its loading
    // state — leaving the screen no longer kills the transfer,
    // and the observers below reload from disk when it lands.
    suspend fun load() {
        val repo = WataniRepository(context)
        if (repo.getOsceEnvelope() == null) {
            if (stations.isEmpty()) isLoading = true
            errorMessage = null
            PackDownloadManager.startDownload(context, "osce.json")
        } else {
            reload()
        }
    }
}

/** The navigation state of [OsceStationsScreen]: which station
 * is open, whether the exam runner is up, and whether the
 * procedures wing replaced the screen. */
internal class OsceNavState {
    var selectedStation by mutableStateOf<OsceStation?>(null)
    var activeExamMode by mutableStateOf(false)
    var showProcedures by mutableStateOf(false)
}

/** The run state of the OSCE exam runner: countdown, checklist
 * ticks and submission, with the score derived from them. */
internal class OsceRunnerState(val station: OsceStation) {
    var timeLeft by mutableIntStateOf(station.durationSec ?: DEFAULT_STATION_SECONDS)
    var checkedItems by mutableStateOf(setOf<Int>())
    var submitted by mutableStateOf(false)

    val checklist: List<OsceChecklistItem>
        get() = station.checklist ?: emptyList()
    val totalPoints: Int
        get() = checklist.sumOf { it.points ?: 1 }
    val earnedPoints: Int
        get() = checklist.indices.filter { checkedItems.contains(it) }.sumOf { checklist[it].points ?: 1 }
    val scorePercent: Int
        get() = if (totalPoints > 0) (earnedPoints * PERCENT_FACTOR) / totalPoints else 0

    fun toggle(idx: Int) {
        checkedItems = if (checkedItems.contains(idx)) checkedItems - idx else checkedItems + idx
    }
}

/** The pack-manager observers of [OsceStationsScreen] (F6): the
 * manager announces the pack's fate — completion reloads from
 * disk; failure also reloads, which settles the screen with its
 * error text (the retry calls load again). */
@Composable
internal fun OscePackEffects(loadState: OsceLoadState) {
    val packState by PackDownloadManager.state.collectAsStateWithLifecycle()
    LaunchedEffect(packState.completedRuns["osce.json"]) {
        if (loadState.stations.isEmpty() && (packState.completedRuns["osce.json"] ?: 0) > 0) {
            loadState.reload()
        }
    }
    LaunchedEffect(packState.failed, packState.downloading) {
        if ("osce.json" in packState.failed && "osce.json" !in packState.downloading &&
            loadState.stations.isEmpty()
        ) {
            loadState.reload()
        }
    }
}

/** The scaffold body of [OsceStationsScreen]: loading / error /
 * runner / detail / station-list dispatch. */
@Composable
internal fun OsceScreenBody(
    loadState: OsceLoadState,
    nav: OsceNavState,
    onRetry: () -> Unit
) {
    if (loadState.isLoading) {
        OsceLoadingState()
    } else if (loadState.errorMessage != null || loadState.stations.isEmpty()) {
        OsceErrorState(
            errorMessage = loadState.errorMessage,
            onRetry = onRetry
        )
    } else {
        val currentStation = nav.selectedStation
        if (nav.activeExamMode && currentStation != null) {
            OsceExamRunnerScreen(
                station = currentStation,
                onFinish = { nav.activeExamMode = false },
                onExit = { nav.activeExamMode = false; nav.selectedStation = null }
            )
        } else if (currentStation != null) {
            OsceStationDetailScreen(
                station = currentStation,
                onStartExam = { nav.activeExamMode = true },
                onBack = { nav.selectedStation = null }
            )
        } else {
            OsceStationList(loadState = loadState, nav = nav)
        }
    }
}

@Composable
internal fun OsceStationList(loadState: OsceLoadState, nav: OsceNavState) {
    // Tablet 1.2.75: hoisted — LazyColumn's scope is not @Composable.
    val mediumWidth = isMediumWidth()
    androidx.compose.foundation.lazy.LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp)
    ) {
        item {
            OsceProceduresEntryCard(onOpen = { nav.showProcedures = true })
        }

        item {
            OsceIntroCard()
        }

        // Tablet 1.2.75: two station cards per row at ≥600 dp
        // (chunked rows); one per row on phones, unchanged.
        if (mediumWidth) {
            val rows = loadState.stations.withIndex().chunked(2)
            itemsIndexed(
                rows,
                key = { _, row ->
                    val first = row.first()
                    "${first.value.id ?: first.value.title ?: "station"}-${first.index}"
                }
            ) { _, row ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    row.forEach { indexed ->
                        Box(modifier = Modifier.weight(1f)) {
                            OsceStationRow(
                                station = indexed.value,
                                onClick = { nav.selectedStation = indexed.value }
                            )
                        }
                    }
                    if (row.size == 1) Spacer(modifier = Modifier.weight(1f))
                }
            }
        } else {
            itemsIndexed(
                loadState.stations,
                key = { index, station ->
                    "${station.id ?: station.title ?: "station"}-$index"
                }
            ) { _, station ->
                OsceStationRow(
                    station = station,
                    onClick = { nav.selectedStation = station }
                )
            }
        }
    }
}

@Composable
internal fun OsceLoadingState() {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        CircularProgressIndicator(color = brandInk())
        Spacer(modifier = Modifier.height(12.dp))
        Text(sy.medpro.watani.data.tr("جاري تحميل محطات الـ OSCE..."), fontWeight = FontWeight.Bold, color = brandInk())
    }
}

@Composable
internal fun OsceErrorState(errorMessage: String?, onRetry: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Default.PendingActions, contentDescription = null, tint = goldInk(), modifier = Modifier.size(56.dp))
        Spacer(modifier = Modifier.height(14.dp))
        Text(sy.medpro.watani.data.tr("تعذر تحميل محطات الامتحان السريري"), fontWeight = FontWeight.Bold, fontSize = 18.sp, color = brandInk())
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = errorMessage ?: "حدث خطأ أثناء تحميل محطات الـ OSCE. يرجى إعادة المحاولة.",
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        Spacer(modifier = Modifier.height(20.dp))
        Button(shape = MaterialTheme.shapes.medium,
            onClick = onRetry,
            colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary)
        ) {
            Icon(Icons.Default.Refresh, contentDescription = null)
            Spacer(modifier = Modifier.width(6.dp))
            Text(sy.medpro.watani.data.tr("إعادة المحاولة"), fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
internal fun OsceProceduresEntryCard(onOpen: () -> Unit) {
    // Build 1.2.6: «الإجراءات» entry — opens the
    // procedures wing (sourced checklists +
    // step-ordering trainer).
    Card(
        colors = CardDefaults.cardColors(containerColor = MaroonPrimary),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpen() }
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color.White.copy(alpha = 0.15f),
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Checklist, contentDescription = null, tint = Color.White)
                }
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(sy.medpro.watani.data.tr("الإجراءات"), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Spacer(modifier = Modifier.height(2.dp))
                Text(sy.medpro.watani.data.tr("إجراءات عملية بقوائم فحص موثّقة المصدر + تدرّب على ترتيب الخطوات"),
                    color = Color.White.copy(alpha = 0.9f), fontSize = 12.sp
                )
            }
            Icon(Icons.Default.ChevronLeft, contentDescription = null, tint = Color.White)
        }
    }
}

@Composable
internal fun OsceIntroCard() {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaroonDeep),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(sy.medpro.watani.data.tr("محطات الامتحان السريري العملي (OSCE)"), color = GoldAccent, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Spacer(modifier = Modifier.height(4.dp))
            Text(sy.medpro.watani.data.tr("محطات تقييم سريري معيارية تغطي مهارات الفحص، التواصل، قراءة الاستقصاءات، " +
                    "وإعطاء خطة التدبير الإسعافي."),
                color = Color.White.copy(alpha = 0.9f),
                fontSize = 12.sp
            )
        }
    }
}

@Composable
internal fun OsceStationRow(station: OsceStation, onClick: () -> Unit) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = BorderStroke(1.dp, lineColor()),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = brandInk().copy(alpha = 0.1f),
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.MedicalServices, contentDescription = null, tint = brandInk())
                }
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(station.title ?: "", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
                Spacer(modifier = Modifier.height(2.dp))
                Text(sy.medpro.watani.data.tr("التخصص: ${station.specialty ?: "عام"} • المدة: " +
                        "${(station.durationSec ?: DEFAULT_STATION_SECONDS) / SECONDS_PER_MINUTE} دقائق"),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
            }
            Icon(Icons.Default.ChevronLeft, contentDescription = null, tint = brandInk())
        }
    }
}
