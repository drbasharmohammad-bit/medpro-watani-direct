package sy.medpro.watani.ui.clinical

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.content.Context
import android.media.MediaPlayer
import android.util.Log
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.VolumeUp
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
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import sy.medpro.watani.data.AuscultationArClipDto
import sy.medpro.watani.data.AuscultationClipDto
import sy.medpro.watani.data.AuscultationEnvelope
import sy.medpro.watani.data.OfflineStudyVault
import sy.medpro.watani.data.PackDownloadManager
import sy.medpro.watani.data.WataniRepository
import sy.medpro.watani.ui.SlimSubBar
import sy.medpro.watani.ui.SlimBarTitle
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.brandInk
import java.io.File

private const val DISTRACTOR_COUNT = 3

/**
 * Fix 1.2.2: per-clip waveform (published with the pack on 9 Nov but
 * never displayed — the trainer looked "undeveloped" on device).
 * Downloaded once into the same clips cache as the audio
 * (downloadAuscultationClip is path-generic), decoded off the main
 * thread, shown full-width under the clip's heading. A missing or
 * failed waveform renders nothing — the audio is the feature.
 */
@Composable
private fun WaveformImage(waveformPath: String?, repo: WataniRepository) {
    var bitmap by remember(waveformPath) { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(waveformPath) {
        val path = waveformPath ?: return@LaunchedEffect
        val res = repo.downloadAuscultationClip(path)
        if (res.isSuccess) {
            val file = res.getOrThrow()
            bitmap = withContext(Dispatchers.IO) {
                // Decode at display size (1.2.48, item 6): the strip
                // is drawn 54dp tall, so the decode subsamples
                // toward that instead of the full source bitmap.
                sy.medpro.watani.ui.ImageDecode.decodeFileDownsampled(
                    file.absolutePath,
                    sy.medpro.watani.ui.ImageDecode.WAVEFORM_TARGET_WIDTH_PX,
                    sy.medpro.watani.ui.ImageDecode.WAVEFORM_TARGET_HEIGHT_PX
                )
            }
        }
    }
    val bmp = bitmap
    if (bmp != null) {
        Spacer(modifier = Modifier.height(8.dp))
        Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = "المخطط الموجي للصوت",
            modifier = Modifier.fillMaxWidth().height(54.dp),
            contentScale = ContentScale.FillWidth
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuscultationTrainerScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember { WataniRepository(context) }
    var auscultationEnvelope by remember { mutableStateOf<AuscultationEnvelope?>(null) }
    var arabicClips by remember { mutableStateOf<Map<String, AuscultationArClipDto>>(emptyMap()) }
    var isLoading by remember { mutableStateOf(true) }
    var downloadProgress by remember { mutableStateOf(0f) }
    var statusText by remember { mutableStateOf("جاري تحميل حزمة الأصوات الطبيعية والسريرية...") }
    var selectedTab by remember { mutableIntStateOf(0) } // 0: Library, 1: Quiz

    // MediaPlayer state
    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var playingClipId by remember { mutableStateOf<String?>(null) }
    var playbackError by remember { mutableStateOf<String?>(null) }

    // Quiz state
    var quizClip by remember { mutableStateOf<AuscultationClipDto?>(null) }
    var quizOptions by remember { mutableStateOf<List<String>>(emptyList()) }
    var selectedOption by remember { mutableStateOf<String?>(null) }
    var isSubmitted by remember { mutableStateOf(false) }

    val setupQuiz: (List<AuscultationClipDto>) -> Unit = { clips ->
        if (clips.isNotEmpty()) {
            val randomClip = clips.random()
            val displayTitle: (AuscultationClipDto) -> String? = { clip ->
                arabicClips[clip.id ?: ""]?.arTitle ?: clip.label
            }
            quizClip = randomClip
            val correct = displayTitle(randomClip) ?: "صوت طبيعي"
            val distractors = clips.mapNotNull { displayTitle(it) }.filter { it != correct }.distinct().shuffled().take(DISTRACTOR_COUNT)
            quizOptions = (listOf(correct) + distractors).shuffled()
            selectedOption = null
            isSubmitted = false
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
    val reloadPack: () -> Unit = {
        scope.launch {
            isLoading = true
            val repo = WataniRepository(context)
            var env = repo.getAuscultationEnvelope()
            // 1.2.6: silently refresh a stale local pack (see
            // WataniRepository.refreshSectionIfStale).
            if (env != null && repo.refreshSectionIfStale("auscultation.json")) {
                env = repo.getAuscultationEnvelope() ?: env
            }
            auscultationEnvelope = env
            if (env?.clips != null && env.clips.isNotEmpty()) {
                var arEnv = repo.getAuscultationArEnvelope()
                if (arEnv?.clips.isNullOrEmpty()) {
                    if (repo.downloadAuscultationAr().isSuccess) {
                        arEnv = repo.getAuscultationArEnvelope()
                    }
                }
                arabicClips = arEnv?.clips.orEmpty()
                    .mapNotNull { clip -> clip.id?.let { it to clip } }
                    .toMap()
                setupQuiz(env.clips)
            } else {
                arabicClips = emptyMap()
            }
            isLoading = false
        }
    }

    val loadPack: () -> Unit = {
        scope.launch {
            val repo = WataniRepository(context)
            if (repo.getAuscultationEnvelope() == null) {
                // F6: hand the first download to the process-level
                // manager and stay in the loading state — the
                // observers below reload from disk the moment it
                // lands (or settle the failure state), and leaving
                // this screen no longer kills the transfer.
                isLoading = true
                PackDownloadManager.startDownload(context, "auscultation.json")
            } else {
                reloadPack()
            }
        }
    }

    LaunchedEffect(Unit) {
        loadPack()
    }

    // F6: the manager announces the pack's fate — a finished
    // download reloads the screen from disk, a failed one settles
    // the loading state, and the live progress feeds the bar.
    val packState by PackDownloadManager.state.collectAsStateWithLifecycle()
    LaunchedEffect(packState.completedRuns["auscultation.json"]) {
        if (auscultationEnvelope == null &&
            (packState.completedRuns["auscultation.json"] ?: 0) > 0
        ) {
            reloadPack()
        }
    }
    LaunchedEffect(packState.failed, packState.downloading) {
        if ("auscultation.json" in packState.failed &&
            "auscultation.json" !in packState.downloading && auscultationEnvelope == null
        ) {
            isLoading = false
        }
    }
    LaunchedEffect(packState.progress["auscultation.json"]) {
        packState.progress["auscultation.json"]?.let { downloadProgress = it }
    }

    DisposableEffect(Unit) {
        onDispose {
            try {
                mediaPlayer?.stop()
                mediaPlayer?.release()
            } catch (_: Exception) {}
        }
    }

    @Suppress("TooGenericExceptionCaught")
    fun playAudio(clip: AuscultationClipDto) {
        val fileName = clip.file ?: return
        scope.launch {
            try {
                mediaPlayer?.stop()
                mediaPlayer?.release()
                mediaPlayer = null

                playbackError = null
                statusText = "جاري تجهيز الملف الصوتي..."
                val repo = WataniRepository(context)
                val res = repo.downloadAuscultationClip(fileName) { prog ->
                    downloadProgress = prog
                }
                if (res.isSuccess) {
                    val file = res.getOrThrow()
                    val mp = MediaPlayer().apply {
                        setDataSource(file.absolutePath)
                        prepare()
                        start()
                        setOnCompletionListener {
                            playingClipId = null
                        }
                    }
                    mediaPlayer = mp
                    playingClipId = clip.id
                }
            } catch (e: Exception) {
                // Catch convention (docs/CATCH_CONVENTION.md §1.2/1): an
                // interactive playback failure is never silent — log it,
                // clear the playing state so the button is not stuck, and
                // surface a retryable error to the student.
                Log.w("AuscultationTrainer", "auscultation play failed for ${clip.id}", e)
                playingClipId = null
                playbackError = "تعذّر تشغيل المقطع — أعد المحاولة"
            }
        }
    }

    Scaffold(
        topBar = {
            // Slim chrome (1.2.7): 48dp sub-bar instead of the 64dp block.
            SlimSubBar(onBack = onBack) {
                SlimBarTitle("مدرب الإصغاء السريري")
            }
        }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding).background(MaterialTheme.colorScheme.background)) {
            when {
                isLoading -> {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(statusText, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { downloadProgress },
                            modifier = Modifier.fillMaxWidth().height(8.dp),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                auscultationEnvelope?.clips.isNullOrEmpty() -> {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Default.CloudDownload, contentDescription = null, tint = brandInk(), modifier = Modifier.size(64.dp))
                        Spacer(modifier = Modifier.height(12.dp))
                        Text("تعذر تحميل حزمة الأصوات.", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            shape = MaterialTheme.shapes.medium,
                            onClick = { loadPack() },
                            colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary)
                        ) {
                            Text("إعادة المحاولة")
                        }
                    }
                }
                else -> {
                    val clips = auscultationEnvelope!!.clips!!
                    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                        TabRow(selectedTabIndex = selectedTab, containerColor = MaterialTheme.colorScheme.surface) {
                            Tab(
                                selected = selectedTab == 0,
                                onClick = { selectedTab = 0 },
                                text = { Text("مكتبة الأصوات الحقيقية", fontWeight = FontWeight.Bold) }
                            )
                            Tab(
                                selected = selectedTab == 1,
                                onClick = { selectedTab = 1; setupQuiz(clips) },
                                text = { Text("اختبار الإصغاء (Quiz)", fontWeight = FontWeight.Bold) }
                            )
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        playbackError?.let { err ->
                            Text(err, color = MaterialTheme.colorScheme.error, fontSize = 14.sp)
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                        if (selectedTab == 0) {
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
                                items(clips, key = { it.id ?: it.file ?: "" }) { clip ->
                                    val isPlaying = playingClipId == clip.id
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
                                                IconButton(onClick = { playAudio(clip) }) {
                                                    Icon(
                                                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                                        contentDescription = "تشغيل",
                                                        tint = brandInk()
                                                    )
                                                }
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Column {
                                                    val ar = arabicClips[clip.id ?: ""]
                                                    Text(ar?.arTitle ?: clip.label ?: "صوت إصغائي", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                                    Text(
                                                        "الفئة: ${clip.category} • المصدر: " +
                                                            "${clip.dataset ?: "CirCor/ICBHI"}",
                                                        fontSize = 12.sp,
                                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                                    )
                                                    WaveformImage(clip.waveform, repo)
                                                    if (ar != null) {
                                                        Spacer(modifier = Modifier.height(6.dp))
                                                        Text(ar.arDescription ?: "", fontSize = 14.sp, fontWeight = FontWeight.Normal)
                                                        if (clip.category == "lung") {
                                                            Spacer(modifier = Modifier.height(6.dp))
                                                            Text(
                                                                "ملاحظة: التشخيص المعروض هو تشخيص المريض المسجّل، وليس استنتاجًا من هذا الصوت.",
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
                            }
                        } else {
                            // Quiz Mode
                            val qClip = quizClip
                            if (qClip != null) {
                                val qAr = arabicClips[qClip.id ?: ""]
                                val qCorrect = qAr?.arTitle ?: qClip.label ?: ""
                                Column(
                                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(
                                        bottom = 24.dp
                                    ),
                                    verticalArrangement = Arrangement.spacedBy(16.dp)
                                ) {
                                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                        Column(
                                            modifier = Modifier.padding(20.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Text(
                                                "استمع للصوت وحدد النتيجة السريرية الأرجح:",
                                                fontWeight = FontWeight.Bold, fontSize = 16.sp, color = brandInk()
                                            )
                                            Spacer(modifier = Modifier.height(16.dp))
                                            Button(shape = MaterialTheme.shapes.medium,
                                                onClick = { playAudio(qClip) },
                                                colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary)
                                            ) {
                                                Icon(Icons.Default.VolumeUp, contentDescription = null)
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text("تشغيل مقطع الصوت للإصغاء")
                                            }
                                            WaveformImage(qClip.waveform, repo)
                                        }
                                    }
                                    quizOptions.forEach { opt ->
                                        val isSelected = selectedOption == opt
                                        val correct = qCorrect
                                        val bg = when {
                                            isSubmitted && opt == correct -> MaterialTheme.colorScheme.primaryContainer
                                            isSubmitted && isSelected && opt != correct -> MaterialTheme.colorScheme.errorContainer
                                            isSelected -> MaterialTheme.colorScheme.secondaryContainer
                                            else -> MaterialTheme.colorScheme.surface
                                        }
                                        Card(
                                            modifier = Modifier.fillMaxWidth().clickable(enabled = !isSubmitted) { selectedOption = opt },
                                            colors = CardDefaults.cardColors(containerColor = bg)
                                        ) {
                                            Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                                RadioButton(selected = isSelected, onClick = { if (!isSubmitted) selectedOption = opt })
                                                Spacer(modifier = Modifier.width(12.dp))
                                                Text(opt, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                            }
                                        }
                                    }
                                    Button(shape = MaterialTheme.shapes.medium,
                                        onClick = {
                                            if (selectedOption != null) {
                                                isSubmitted = true
                                                val isCorrect = selectedOption == qCorrect
                                                OfflineStudyVault.recordQuestionAttempt(
                                                    context = context,
                                                    subjectTitle = "مدرب الإصغاء السريري",
                                                    questionId = qClip.id ?: "ausc_${System.currentTimeMillis()}",
                                                    questionText = "ما هو التشخيص السريري للإصغاء المطابق؟",
                                                    selectedOptionText = selectedOption!!,
                                                    correctOptionText = qCorrect,
                                                    explanation = qAr?.arDescription
                                                        ?: "التسجيل الصوتي الحقيقي يعكس: ${qClip.label ?: ""} (${qClip.category})",
                                                    isCorrect = isCorrect
                                                )
                                            }
                                        },
                                        enabled = selectedOption != null && !isSubmitted,
                                        modifier = Modifier.fillMaxWidth().height(50.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary)
                                    ) {
                                        Text("تأكيد الإجابة", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                    }
                                    if (isSubmitted) {
                                        Button(shape = MaterialTheme.shapes.medium,
                                            onClick = { setupQuiz(clips) },
                                            modifier = Modifier.fillMaxWidth().height(48.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary)
                                        ) {
                                            Text("السؤال التالي ➔", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
