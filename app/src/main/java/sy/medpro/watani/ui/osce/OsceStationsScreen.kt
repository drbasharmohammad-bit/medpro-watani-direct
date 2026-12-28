package sy.medpro.watani.ui.osce
import sy.medpro.watani.data.tr

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import sy.medpro.watani.data.OsceStation
import sy.medpro.watani.ui.CenteredContent
import sy.medpro.watani.ui.WidthBreakpoints
import sy.medpro.watani.ui.drawer.DrawerScreenScaffold

internal const val DEFAULT_STATION_SECONDS = 300
internal const val SECONDS_PER_MINUTE = 60
internal const val TICK_MILLIS = 1000L
internal const val MILLIS_PER_SECOND = 1000L
internal const val PERCENT_FACTOR = 100

@Composable
fun OsceStationsScreen(onBack: () -> Unit) {
    val context = LocalContext.current

    val loadState = remember { OsceLoadState(context) }
    val nav = remember { OsceNavState() }

    // بوابة الأدوات (1.2.54): بدء محطة OSCE (فتحها) = استخدام واحد.
    LaunchedEffect(nav.selectedStation) {
        if (nav.selectedStation != null) {
            sy.medpro.watani.data.ToolUsageStore.recordUse(context, "osce")
        }
    }

    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        loadState.load()
    }

    OscePackEffects(loadState)

    // Back-navigation fix (1.2.22): ONE stepping lambda for both
    // back paths. The scaffold's top-bar back already stepped
    // (exam mode → station detail → list → exit), but the system
    // BackHandler exited the whole section in one press — the two
    // buttons disagreed. The procedures wing composes its own
    // BackHandler later and keeps precedence while it is shown.
    val stepBack: () -> Unit = {
        if (nav.activeExamMode) {
            nav.activeExamMode = false
        } else if (nav.selectedStation != null) {
            nav.selectedStation = null
        } else {
            onBack()
        }
    }
    BackHandler { stepBack() }

    // Build 1.2.6: the procedures wing (osce_procedures.json checklists
    // + ordering trainer) lives inside this section behind its own
    // entry card — it has its own scaffold and loading flow.
    if (nav.showProcedures) {
        ProceduresWingScreen(onBack = { nav.showProcedures = false })
        return
    }

    DrawerScreenScaffold(
        title = tr("محطات الامتحان السريري المنهجي (OSCE Stations)"),
        onBack = stepBack
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(padding)
        ) {
            OsceScreenBody(
                loadState = loadState,
                nav = nav,
                onRetry = { coroutineScope.launch { loadState.load() } }
            )
        }
    }
}

@Composable
internal fun OsceStationDetailScreen(
    station: OsceStation,
    onStartExam: () -> Unit,
    onBack: () -> Unit
) {
    // Tablet 1.2.75: the station detail reads at READING_MAX
    // (880 dp), centred — scenario and instructions no longer
    // stretch to ~1088 dp lines.
    CenteredContent(maxWidth = WidthBreakpoints.READING_MAX) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item {
            OsceDetailHeader(station = station, onBack = onBack)
        }

        item {
            OsceScenarioCard(station)
        }

        item {
            OsceInstructionsCard(station)
        }

        osceTaskItems(station)

        item {
            OsceStartExamButton(onStartExam)
        }
    }
    }
}

@Composable
internal fun OsceExamRunnerScreen(
    station: OsceStation,
    onFinish: () -> Unit,
    onExit: () -> Unit
) {
    val runner = remember { OsceRunnerState(station) }
    OsceRunnerColumn(runner = runner, onExit = onExit)
}
