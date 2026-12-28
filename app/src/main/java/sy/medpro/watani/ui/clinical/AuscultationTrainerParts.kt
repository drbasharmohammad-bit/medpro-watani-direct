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
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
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
import sy.medpro.watani.data.QuestionAttempt
import sy.medpro.watani.data.PackDownloadManager
import sy.medpro.watani.data.WataniRepository
import sy.medpro.watani.ui.SlimSubBar
import sy.medpro.watani.ui.SlimBarTitle
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.brandInk
import java.io.File

/** The loaded branch: tabs + library/quiz (batch 5.7 extraction). */
@Composable
internal fun AuscContent(
    state: AuscTrainerState,
    repo: WataniRepository,
    clips: List<AuscultationClipDto>,
    onPlay: (AuscultationClipDto) -> Unit
) {
    val context = LocalContext.current
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        // 1.2.87: تبويبات قابلة للتمرير — النص الطويل لا ينضغط بنصف الشاشة.
        ScrollableTabRow(selectedTabIndex = state.selectedTab, containerColor = MaterialTheme.colorScheme.surface, edgePadding = 0.dp) {
            Tab(
                selected = state.selectedTab == 0,
                onClick = { state.selectedTab = 0 },
                text = { Text(sy.medpro.watani.data.tr("مكتبة الأصوات الحقيقية"), fontWeight = FontWeight.Bold, maxLines = 1) }
            )
            Tab(
                selected = state.selectedTab == 1,
                onClick = { state.selectedTab = 1; setupAuscQuiz(state, clips) },
                text = { Text(sy.medpro.watani.data.tr("اختبار الإصغاء (Quiz)"), fontWeight = FontWeight.Bold, maxLines = 1) }
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        state.playbackError?.let { err ->
            Text(err, color = MaterialTheme.colorScheme.error, fontSize = 14.sp)
            Spacer(modifier = Modifier.height(8.dp))
        }
        if (state.selectedTab == 0) {
            AuscLibraryTab(state, repo, clips, onPlay)
        } else {
            AuscQuizTab(state, context, repo, clips, onPlay)
        }
    }
}

/**
 * Fix 1.2.2: per-clip waveform (published with the pack on 9 Nov but
 * never displayed — the trainer looked "undeveloped" on device).
 * Downloaded once into the same clips cache as the audio
 * (downloadAuscultationClip is path-generic), decoded off the main
 * thread, shown full-width under the clip's heading. A missing or
 * failed waveform renders nothing — the audio is the feature.
 */
@Composable
internal fun WaveformImage(waveformPath: String?, repo: WataniRepository) {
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
            contentDescription = sy.medpro.watani.data.tr("المخطط الموجي للصوت"),
            modifier = Modifier.fillMaxWidth().height(54.dp),
            contentScale = ContentScale.FillWidth
        )
    }
}

/** The quiz tab's listen card (batch 5.7 detekt cure: extracted
 * verbatim from [AuscQuizTab]). */
@Composable
internal fun AuscQuizListenCard(
    qClip: AuscultationClipDto,
    repo: WataniRepository,
    onPlay: (AuscultationClipDto) -> Unit
) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(sy.medpro.watani.data.tr("استمع للصوت وحدد النتيجة السريرية الأرجح:"),
                fontWeight = FontWeight.Bold, fontSize = 16.sp, color = brandInk()
            )
            Spacer(modifier = Modifier.height(16.dp))
            Button(shape = MaterialTheme.shapes.medium,
                onClick = { onPlay(qClip) },
                colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary)
            ) {
                Icon(Icons.Default.VolumeUp, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(sy.medpro.watani.data.tr("تشغيل مقطع الصوت للإصغاء"))
            }
            WaveformImage(qClip.waveform, repo)
        }
    }
}

/** The quiz tab's answer option cards (batch 5.7 detekt cure:
 * extracted verbatim from [AuscQuizTab]). */
@Composable
internal fun AuscQuizOptions(state: AuscTrainerState, qCorrect: String) {
    state.quizOptions.forEach { opt ->
        val isSelected = state.selectedOption == opt
        val correct = qCorrect
        val bg = when {
            state.isSubmitted && opt == correct -> MaterialTheme.colorScheme.primaryContainer
            state.isSubmitted && isSelected && opt != correct -> MaterialTheme.colorScheme.errorContainer
            isSelected -> MaterialTheme.colorScheme.secondaryContainer
            else -> MaterialTheme.colorScheme.surface
        }
        Card(
            modifier = Modifier.fillMaxWidth().clickable(enabled = !state.isSubmitted) { state.selectedOption = opt },
            colors = CardDefaults.cardColors(containerColor = bg)
        ) {
            Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                RadioButton(selected = isSelected, onClick = { if (!state.isSubmitted) state.selectedOption = opt })
                Spacer(modifier = Modifier.width(12.dp))
                Text(opt, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

/** The quiz tab's submit button (batch 5.7 detekt cure:
 * extracted verbatim from [AuscQuizTab]). */
@Composable
internal fun AuscQuizSubmitButton(
    state: AuscTrainerState,
    context: Context,
    qClip: AuscultationClipDto,
    qAr: AuscultationArClipDto?,
    qCorrect: String
) {
    Button(shape = MaterialTheme.shapes.medium,
        onClick = {
            if (state.selectedOption != null) {
                state.isSubmitted = true
                val isCorrect = state.selectedOption == qCorrect
                OfflineStudyVault.recordQuestionAttempt(context, QuestionAttempt(
                    subjectTitle = "مدرب الإصغاء السريري",
                    questionId = qClip.id ?: "ausc_${System.currentTimeMillis()}",
                    questionText = "ما هو التشخيص السريري للإصغاء المطابق؟",
                    selectedOptionText = state.selectedOption!!,
                    correctOptionText = qCorrect,
                    explanation = qAr?.arDescription
                        ?: "التسجيل الصوتي الحقيقي يعكس: ${qClip.label ?: ""} (${qClip.category})",
                    isCorrect = isCorrect
                ))
            }
        },
        enabled = state.selectedOption != null && !state.isSubmitted,
        modifier = Modifier.fillMaxWidth().height(50.dp),
        colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary)
    ) {
        Text(sy.medpro.watani.data.tr("تأكيد الإجابة"), fontWeight = FontWeight.Bold, fontSize = 16.sp)
    }
}
