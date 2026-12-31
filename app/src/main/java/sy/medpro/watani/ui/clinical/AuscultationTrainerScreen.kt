package sy.medpro.watani.ui.clinical

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.content.Context
import android.media.MediaPlayer
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import sy.medpro.watani.data.AuscultationArClipDto
import sy.medpro.watani.data.AuscultationClipDto
import sy.medpro.watani.data.AuscultationEnvelope
import sy.medpro.watani.data.PackDownloadManager
import sy.medpro.watani.data.WataniRepository
import sy.medpro.watani.ui.SlimSubBar
import sy.medpro.watani.ui.SlimBarTitle
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.CenteredContent
import sy.medpro.watani.ui.WidthBreakpoints
import sy.medpro.watani.ui.isMediumWidth
import sy.medpro.watani.ui.theme.brandInk
import java.io.File

private const val DISTRACTOR_COUNT = 3


/** The trainer screen's snapshot state (batch 5.7 extraction: the
 * screen's remembered load/playback/quiz state, grouped so the
 * content children stay within the parameter budget; initial values
 * and mutation sites are the screen's own, verbatim). */
internal class AuscTrainerState {
    var envelope by mutableStateOf<AuscultationEnvelope?>(null)
    var arabicClips by mutableStateOf<Map<String, AuscultationArClipDto>>(emptyMap())
    var isLoading by mutableStateOf(true)
    var downloadProgress by mutableStateOf(0f)
    var statusText by mutableStateOf("جاري تحميل حزمة الأصوات الطبيعية والسريرية...")
    var selectedTab by mutableIntStateOf(0) // 0: Library, 1: Quiz

    // MediaPlayer state
    var mediaPlayer by mutableStateOf<MediaPlayer?>(null)
    var playingClipId by mutableStateOf<String?>(null)
    var playbackError by mutableStateOf<String?>(null)

    // Quiz state
    var quizClip by mutableStateOf<AuscultationClipDto?>(null)
    var quizOptions by mutableStateOf<List<String>>(emptyList())
    var selectedOption by mutableStateOf<String?>(null)
    var isSubmitted by mutableStateOf(false)
}

internal fun setupAuscQuiz(state: AuscTrainerState, clips: List<AuscultationClipDto>) {
    if (clips.isNotEmpty()) {
        val randomClip = clips.random()
        val displayTitle: (AuscultationClipDto) -> String? = { clip ->
            state.arabicClips[clip.id ?: ""]?.arTitle ?: clip.label
        }
        state.quizClip = randomClip
        val correct = displayTitle(randomClip) ?: "صوت طبيعي"
        val distractors = clips.mapNotNull { displayTitle(it) }.filter { it != correct }.distinct().shuffled().take(DISTRACTOR_COUNT)
        state.quizOptions = (listOf(correct) + distractors).shuffled()
        state.selectedOption = null
        state.isSubmitted = false
    }
}

// Disk-only reload (cache audit fix F6, 1.2.45): reads the
// installed pack, silently refreshes it if stale, and settles
// the screen state. NEVER starts the pack download — the first
// download belongs to PackDownloadManager (below), so it
// survives leaving this screen; a reload that itself started
// downloads would loop on the manager's completion signal.
// (The optional Arabic layer below keeps its own direct,
// silent download exactly as before — audit F6 leaves it.)
// Catch convention: a reload failure keeps the shown clips (or
// the empty state's retry); it never crashes the screen.
@Suppress("TooGenericExceptionCaught")
private fun reloadAuscPack(state: AuscTrainerState, scope: kotlinx.coroutines.CoroutineScope, context: Context) {
    scope.launch {
        // Skeleton only when nothing is shown yet (GermanCases pattern).
        if (state.envelope?.clips.isNullOrEmpty()) state.isLoading = true
        try {
            val repo = WataniRepository(context)
            var env = repo.getAuscultationEnvelope()
            // 1.2.6: silently refresh a stale local pack (see
            // WataniRepository.refreshSectionIfStale).
            if (env != null && repo.refreshSectionIfStale("auscultation.json")) {
                env = repo.getAuscultationEnvelope() ?: env
            }
            if (env?.clips != null && env.clips.isNotEmpty()) {
                state.envelope = env
                var arEnv = repo.getAuscultationArEnvelope()
                if (arEnv?.clips.isNullOrEmpty() &&
                    repo.downloadAuscultationAr().isSuccess
                ) {
                    arEnv = repo.getAuscultationArEnvelope()
                }
                state.arabicClips = arEnv?.clips.orEmpty()
                    .mapNotNull { clip -> clip.id?.let { it to clip } }
                    .toMap()
                // A reload over shown clips keeps the running quiz.
                if (state.quizClip == null) setupAuscQuiz(state, env.clips)
            } else if (state.envelope?.clips.isNullOrEmpty()) {
                // An empty reload never blanks shown clips.
                state.envelope = env
                state.arabicClips = emptyMap()
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("AuscultationTrainer", "auscultation pack reload failed", e)
        } finally {
            state.isLoading = false
        }
    }
}

private fun loadAuscPack(state: AuscTrainerState, scope: kotlinx.coroutines.CoroutineScope, context: Context) {
    scope.launch {
        val repo = WataniRepository(context)
        if (repo.getAuscultationEnvelope() == null) {
            // F6: hand the first download to the process-level
            // manager and stay in the loading state — the
            // observers below reload from disk the moment it
            // lands (or settle the failure state), and leaving
            // this screen no longer kills the transfer.
            if (state.envelope?.clips.isNullOrEmpty()) state.isLoading = true
            PackDownloadManager.startDownload(context, "auscultation.json")
        } else {
            reloadAuscPack(state, scope, context)
        }
    }
}

@Suppress("TooGenericExceptionCaught")
private fun playAuscClip(state: AuscTrainerState, scope: kotlinx.coroutines.CoroutineScope, context: Context, clip: AuscultationClipDto) {
    val fileName = clip.file ?: return
    scope.launch {
        try {
            state.mediaPlayer?.stop()
            state.mediaPlayer?.release()
            state.mediaPlayer = null

            state.playbackError = null
            state.statusText = "جاري تجهيز الملف الصوتي..."
            val repo = WataniRepository(context)
            val res = repo.downloadAuscultationClip(fileName) { prog ->
                state.downloadProgress = prog
            }
            if (res.isSuccess) {
                val file = res.getOrThrow()
                val mp = MediaPlayer().apply {
                    setDataSource(file.absolutePath)
                    prepare()
                    start()
                    setOnCompletionListener {
                        state.playingClipId = null
                    }
                }
                state.mediaPlayer = mp
                state.playingClipId = clip.id
            }
        } catch (e: Exception) {
            // Catch convention (docs/CATCH_CONVENTION.md §1.2/1): an
            // interactive playback failure is never silent — log it,
            // clear the playing state so the button is not stuck, and
            // surface a retryable error to the student.
            Log.w("AuscultationTrainer", "auscultation play failed for ${clip.id}", e)
            state.playingClipId = null
            state.playbackError = "تعذّر تشغيل المقطع — أعد المحاولة"
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
@Suppress("LongMethod", "CyclomaticComplexMethod") // 1.2.115: back-step history added to this screen
fun AuscultationTrainerScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember { WataniRepository(context) }
    val state = remember { AuscTrainerState() }

    LaunchedEffect(Unit) {
        loadAuscPack(state, scope, context)
    }

    // F6: the manager announces the pack's fate — a finished
    // download reloads the screen from disk, a failed one settles
    // the loading state, and the live progress feeds the bar.
    val packState by PackDownloadManager.state.collectAsStateWithLifecycle()
    LaunchedEffect(packState.completedRuns["auscultation.json"]) {
        if (state.envelope == null &&
            (packState.completedRuns["auscultation.json"] ?: 0) > 0
        ) {
            reloadAuscPack(state, scope, context)
        }
    }
    LaunchedEffect(packState.failed, packState.downloading) {
        if ("auscultation.json" in packState.failed &&
            "auscultation.json" !in packState.downloading && state.envelope == null
        ) {
            state.isLoading = false
        }
    }
    LaunchedEffect(packState.progress["auscultation.json"]) {
        packState.progress["auscultation.json"]?.let { state.downloadProgress = it }
    }

    DisposableEffect(Unit) {
        onDispose {
            try {
                state.mediaPlayer?.stop()
                state.mediaPlayer?.release()
            } catch (_: Exception) {}
        }
    }

    // 1.2.115: تاريخ تبويب الإصغاء (مكتبة/اختبار) — الرجوع
    // من الاختبار يعود للمكتبة قبل الخروج من المدرب.
    var tabHistory by remember { mutableStateOf<List<Int>>(emptyList()) }
    var previousTab by remember { mutableIntStateOf(state.selectedTab) }
    var suppressTabPush by remember { mutableStateOf(false) }
    LaunchedEffect(state.selectedTab) {
        if (state.selectedTab != previousTab) {
            if (!suppressTabPush) {
                tabHistory = sy.medpro.watani.ui.host
                    .backStackPush(tabHistory, previousTab)
            }
            suppressTabPush = false
            previousTab = state.selectedTab
        }
    }
    val stepBack: () -> Unit = {
        if (tabHistory.isNotEmpty()) {
            suppressTabPush = true
            state.selectedTab = tabHistory.last()
            tabHistory = tabHistory.dropLast(1)
        } else {
            onBack()
        }
    }
    androidx.activity.compose.BackHandler(enabled = tabHistory.isNotEmpty()) {
        stepBack()
    }

    Scaffold(
        topBar = {
            // Slim chrome (1.2.7): 48dp sub-bar instead of the 64dp block.
            SlimSubBar(onBack = stepBack) {
                SlimBarTitle("مدرب الإصغاء السريري")
            }
        }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding).background(MaterialTheme.colorScheme.background)) {
            // Tablet 1.2.75: the trainer content is centred under
            // CONTENT_MAX instead of stretching across a tablet.
            CenteredContent(maxWidth = WidthBreakpoints.CONTENT_MAX) {
            when {
                state.isLoading -> AuscLoadingState(state)
                state.envelope?.clips.isNullOrEmpty() -> AuscEmptyState(onRetry = { loadAuscPack(state, scope, context) })
                else -> AuscContent(
                    state = state,
                    repo = repo,
                    clips = state.envelope!!.clips!!,
                    onPlay = { playAuscClip(state, scope, context, it) }
                )
            }
            }
        }
    }
}

/** The loading branch (batch 5.7 extraction, verbatim). */
@Composable
private fun AuscLoadingState(state: AuscTrainerState) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
        Spacer(modifier = Modifier.height(16.dp))
        Text(sy.medpro.watani.data.tr(state.statusText), fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(8.dp))
        LinearProgressIndicator(
            progress = { state.downloadProgress },
            modifier = Modifier.fillMaxWidth().height(8.dp),
            color = MaterialTheme.colorScheme.primary
        )
    }
}

/** The empty/failed branch (batch 5.7 extraction, verbatim). */
@Composable
private fun AuscEmptyState(onRetry: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Default.CloudDownload, contentDescription = null, tint = brandInk(), modifier = Modifier.size(64.dp))
        Spacer(modifier = Modifier.height(12.dp))
        Text(sy.medpro.watani.data.tr("تعذر تحميل حزمة الأصوات."), fontWeight = FontWeight.Bold, fontSize = 16.sp)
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


/** The library tab's clip list (batch 5.7 extraction, verbatim). */
@Composable
internal fun AuscLibraryTab(
    state: AuscTrainerState,
    repo: WataniRepository,
    clips: List<AuscultationClipDto>,
    onPlay: (AuscultationClipDto) -> Unit
) {
    // Tablet 1.2.75: two clip cards per row at ≥600 dp.
    if (isMediumWidth()) {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
            val rows = clips.chunked(2)
            items(rows, key = { it.first().id ?: it.first().file ?: "" }) { row ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    row.forEach { clip ->
                        Box(modifier = Modifier.weight(1f)) {
                            AuscClipCard(state = state, repo = repo, clip = clip, onPlay = onPlay)
                        }
                    }
                    if (row.size == 1) Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
        return
    }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
        items(clips, key = { it.id ?: it.file ?: "" }) { clip ->
            AuscClipCard(state = state, repo = repo, clip = clip, onPlay = onPlay)
        }
    }
}

@Composable
private fun AuscClipCard(
    state: AuscTrainerState,
    repo: WataniRepository,
    clip: AuscultationClipDto,
    onPlay: (AuscultationClipDto) -> Unit
) {
            val isPlaying = state.playingClipId == clip.id
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (isPlaying) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surface
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        IconButton(onClick = { onPlay(clip) }) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = sy.medpro.watani.data.tr("تشغيل"),
                                tint = brandInk()
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            val ar = state.arabicClips[clip.id ?: ""]
                            Text(ar?.arTitle ?: clip.label ?: "صوت إصغائي", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text(sy.medpro.watani.data.tr("الفئة: ${clip.category} • المصدر: " +
                                    "${clip.dataset ?: "CirCor/ICBHI"}"),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                            )
                            WaveformImage(clip.waveform, repo)
                            if (ar != null) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(ar.arDescription ?: "", fontSize = 14.sp, fontWeight = FontWeight.Normal)
                                if (clip.category == "lung") {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(sy.medpro.watani.data.tr("ملاحظة: التشخيص المعروض هو تشخيص المريض المسجّل، وليس استنتاجًا من هذا الصوت."),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = brandInk()
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

/** The quiz tab (batch 5.7 extraction, verbatim). */
@Composable
internal fun AuscQuizTab(
    state: AuscTrainerState,
    context: Context,
    repo: WataniRepository,
    clips: List<AuscultationClipDto>,
    onPlay: (AuscultationClipDto) -> Unit
) {
    // Quiz Mode
    val qClip = state.quizClip
    if (qClip != null) {
        val qAr = state.arabicClips[qClip.id ?: ""]
        val qCorrect = qAr?.arTitle ?: qClip.label ?: ""
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(
                bottom = 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            AuscQuizListenCard(qClip, repo, onPlay)
            AuscQuizOptions(state, qCorrect)
            AuscQuizSubmitButton(state, context, qClip, qAr, qCorrect)
            if (state.isSubmitted) {
                Button(shape = MaterialTheme.shapes.medium,
                    onClick = { setupAuscQuiz(state, clips) },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary)
                ) {
                    Text(sy.medpro.watani.data.tr("السؤال التالي ➔"), fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
