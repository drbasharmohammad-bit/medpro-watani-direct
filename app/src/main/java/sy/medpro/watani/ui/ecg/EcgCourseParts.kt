package sy.medpro.watani.ui.ecg

// Shared ECG course pieces, split out of EcgCourseScreen.kt
// (1.2.75): the sub-scaffold + unit card live here so the course
// screen stays under detekt's TooManyFunctions cap. Same package,
// same behaviour - only the file changed.

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.SlimSubBar
import sy.medpro.watani.ui.SlimBarTitle
import sy.medpro.watani.ui.WidthBreakpoints
import sy.medpro.watani.ui.theme.brandInk

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import sy.medpro.watani.data.EcgEnvelope
import sy.medpro.watani.data.PackDownloadManager
import sy.medpro.watani.data.WataniRepository

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EcgSubScaffold(
    title: String,
    onBack: () -> Unit,
    content: @Composable () -> Unit
) {
    Scaffold(
        topBar = {
            // Slim chrome (1.2.7): 48dp sub-bar instead of the 64dp block.
            SlimSubBar(onBack = onBack) {
                SlimBarTitle(title)
            }
        }
    ) { padding ->
        // Tablet pass (1.2.5): every ECG sub-screen centers its content
        // under a governed max width instead of stretching blindly on
        // wide windows; below the cap (all phones) nothing changes.
        Box(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentAlignment = Alignment.TopCenter
        ) {
            Box(modifier = Modifier.widthIn(max = WidthBreakpoints.CONTENT_MAX).fillMaxSize()) {
                content()
            }
        }
    }
}

@Composable
internal fun EcgUnitCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    done: Boolean = false,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = brandInk())
            Column(modifier = Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(sy.medpro.watani.data.tr(title), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text(sy.medpro.watani.data.tr(subtitle), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (done) {
                Icon(Icons.Default.CheckCircle, contentDescription = sy.medpro.watani.data.tr("مكتمل"), tint = brandInk())
            }
        }
    }
}


/** Load state of the ECG course (batch 5.4 holder seam): the loaded
 * envelope, the loading flag and the sample-fallback flag, with the
 * disk-only reload that used to be a local function of the screen. */
internal class EcgLoadState {
    var envelope by mutableStateOf<EcgEnvelope?>(null)
    var isLoading by mutableStateOf(true)
    var usedSample by mutableStateOf(false)

    // Disk-only reload (cache audit fix F6, 1.2.45): reads the
    // installed pack, silently refreshes it if stale, falls back
    // to the bundled sample, and settles the screen state. NEVER
    // starts a download — the first download belongs to
    // PackDownloadManager (below), so it survives leaving this
    // screen; a reload that itself started downloads would loop
    // on the manager's completion signal.
    suspend fun reload(repo: WataniRepository) {
        var env = repo.getEcgEnvelope()
        // 1.2.6: a local pack is no longer the end of the story — if
        // the server republished ecg.json, silently swap in the new
        // file before first paint (any failure keeps the local copy).
        if (env != null && repo.refreshSectionIfStale("ecg.json")) {
            env = repo.getEcgEnvelope() ?: env
        }
        if (env == null) {
            env = repo.getBundledEcgEnvelope()
            usedSample = env != null
        }
        envelope = env
        isLoading = false
    }
}

/** Navigation state of the ECG course (batch 5.4 holder seam): the
 * internal (dest, patternId, stripId) stack of 1.2.22 plus the
 * progress tick that refreshes the home figures on every pop. */
internal class EcgNavState {
    var stack by mutableStateOf(listOf(EcgNavEntry(EcgDest.HOME)))
    var progressTick by mutableStateOf(0)

    val top: EcgNavEntry get() = stack.last()

    fun push(
        d: EcgDest,
        patternId: String? = top.patternId,
        stripId: String? = top.stripId
    ) {
        stack = stack + EcgNavEntry(d, patternId, stripId)
    }

    // One step back (1.2.22): shared by every sub-screen's top-bar
    // back and the system back button; exits the course only from
    // the course HOME.
    fun stepBack(onBack: () -> Unit) {
        if (stack.size > 1) {
            stack = stack.dropLast(1)
        } else {
            onBack()
        }
        progressTick++
    }
}

/** The load effects of the ECG course (batch 5.4): the first-open
 * download hand-off and the PackDownloadManager observers. */
@Composable
internal fun EcgLoadEffects(
    loadState: EcgLoadState,
    repo: WataniRepository,
    context: android.content.Context
) {
    LaunchedEffect(Unit) {
        if (repo.getEcgEnvelope() == null) {
            // F6: hand the first download to the process-level
            // manager and stay in the loading state — the observers
            // below reload from disk the moment it lands (or settle
            // through the bundled sample on failure).
            PackDownloadManager.startDownload(context, "ecg.json")
        } else {
            loadState.reload(repo)
        }
    }

    // F6: the manager announces the pack's fate.
    val packState by PackDownloadManager.state.collectAsStateWithLifecycle()
    LaunchedEffect(packState.completedRuns["ecg.json"]) {
        if (loadState.envelope == null && (packState.completedRuns["ecg.json"] ?: 0) > 0) {
            loadState.reload(repo)
        }
    }
    LaunchedEffect(packState.failed, packState.downloading) {
        if ("ecg.json" in packState.failed && "ecg.json" !in packState.downloading &&
            loadState.envelope == null
        ) {
            loadState.reload(repo)
        }
    }
}

@Composable
internal fun EcgStripUsageEffect(stripId: String?, context: android.content.Context) {
    // بوابة الأدوات (1.2.54): فتح شريط/وحدة تدريب = استخدام واحد
    // لأداة «القلب والإصغاء».
    LaunchedEffect(stripId) {
        if (stripId != null) {
            sy.medpro.watani.data.ToolUsageStore.recordUse(context, "ecg_course")
        }
    }
}
