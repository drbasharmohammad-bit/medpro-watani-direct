package sy.medpro.watani.ui.ecg

import android.media.MediaPlayer
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import sy.medpro.watani.data.AuscultationClipDto
import sy.medpro.watani.data.WataniRepository
import sy.medpro.watani.ui.theme.brandInk

private const val AUSC_DISTRACTOR_COUNT = 3

/** Session state of the auscultation quiz (extracted from the
 * screen's local state + local functions, verbatim logic). */
internal class AuscultationQuizState(
    private val store: EcgProgressStore,
    private val repo: WataniRepository,
    val totalRounds: Int
) {
    var clips by mutableStateOf<List<AuscultationClipDto>>(emptyList())
    var arabicTitles by mutableStateOf<Map<String, String>>(emptyMap())
    var isLoading by mutableStateOf(true)
    var loadFailed by mutableStateOf(false)

    var mediaPlayer by mutableStateOf<MediaPlayer?>(null)
    var isPlaying by mutableStateOf(false)
    var preparing by mutableStateOf(false)

    var round by mutableIntStateOf(0)
    var score by mutableIntStateOf(0)
    var currentClip by mutableStateOf<AuscultationClipDto?>(null)
    var options by mutableStateOf<List<String>>(emptyList())
    var usedIds by mutableStateOf<Set<String>>(emptySet())
    var picked by mutableStateOf<String?>(null)
    var finished by mutableStateOf(false)

    fun titleOf(clip: AuscultationClipDto): String =
        arabicTitles[clip.id ?: ""] ?: clip.label ?: "صوت قلبي"

    fun stopPlayer() {
        try {
            mediaPlayer?.stop()
        } catch (_: Exception) {
        }
        mediaPlayer?.release()
        mediaPlayer = null
        isPlaying = false
    }

    fun nextRound() {
        stopPlayer()
        val pool = clips.filter { it.id !in usedIds }.ifEmpty { clips }
        if (pool.isEmpty() || round >= totalRounds) {
            finished = true
            store.recordAuscQuizScore(score)
            return
        }
        val clip = pool.random()
        currentClip = clip
        clip.id?.let { usedIds = usedIds + it }
        val correct = titleOf(clip)
        val sameCategory = clips.filter { it.category == clip.category && it.id != clip.id }
            .map { titleOf(it) }.distinct().filter { it != correct }
        val otherCategory = clips.filter { it.category != clip.category }
            .map { titleOf(it) }.distinct().filter { it != correct }
        val distractors = (sameCategory.shuffled() + otherCategory.shuffled()).take(AUSC_DISTRACTOR_COUNT)
        options = (listOf(correct) + distractors).shuffled()
        picked = null
    }

    // Disk-only reload (cache audit fix F6, 1.2.45): reads the
    // installed pack, silently refreshes it if stale, and settles
    // the quiz state. NEVER starts a download — the first download
    // belongs to PackDownloadManager (shared with the auscultation
    // trainer, same pack), so it survives leaving this screen; a
    // reload that itself started downloads would loop on the
    // manager's completion signal.
    suspend fun reloadQuiz() {
        var env = repo.getAuscultationEnvelope()
        // 1.2.6: silently refresh a stale local pack (see
        // WataniRepository.refreshSectionIfStale).
        if (env != null && repo.refreshSectionIfStale("auscultation.json")) {
            env = repo.getAuscultationEnvelope() ?: env
        }
        val arEnv = repo.getAuscultationArEnvelope()
        arabicTitles = arEnv?.clips?.mapNotNull { clip ->
            val id = clip.id
            val title = clip.arTitle
            if (id != null && title != null) id to title else null
        }?.toMap() ?: emptyMap()
        clips = env?.clips ?: emptyList()
        isLoading = false
        if (clips.isEmpty()) {
            loadFailed = true
        } else {
            nextRound()
        }
    }

    fun playCurrent(scope: CoroutineScope) {
        val clip = currentClip
        val fileName = clip?.file
        if (clip == null || fileName == null) return
        if (isPlaying) {
            stopPlayer()
            return
        }
        scope.launch {
            preparing = true
            try {
                stopPlayer()
                val res = repo.downloadAuscultationClip(fileName)
                if (res.isSuccess) {
                    val file = res.getOrThrow()
                    val mp = MediaPlayer().apply {
                        setDataSource(file.absolutePath)
                        prepare()
                        start()
                        setOnCompletionListener { this@AuscultationQuizState.isPlaying = false }
                    }
                    mediaPlayer = mp
                    isPlaying = true
                }
            } catch (_: Exception) {
            }
            preparing = false
        }
    }

    fun pick(option: String, correct: String?) {
        picked = option
        if (option == correct) score++
    }

    fun advance() {
        round++
        if (round >= totalRounds) {
            finished = true
            store.recordAuscQuizScore(score)
        } else {
            nextRound()
        }
    }

    fun restart() {
        round = 0
        score = 0
        usedIds = emptySet()
        finished = false
        nextRound()
    }

    fun bestScore(): Int = store.auscQuizBestScore()
}

@Composable
internal fun AuscQuizFinishedPane(state: AuscultationQuizState) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(sy.medpro.watani.data.tr("انتهى الاختبار"), fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Text(sy.medpro.watani.data.tr("نتيجتك: ${state.score}/${state.totalRounds} — الأفضل حتى الآن: ${state.bestScore()}/${state.totalRounds}"),
                fontSize = 14.sp
            )
        }
    }
    Button(onClick = { state.restart() }, modifier = Modifier.fillMaxWidth()) { Text(sy.medpro.watani.data.tr("اختبار جديد")) }
}

@Composable
internal fun AuscQuizRoundPane(state: AuscultationQuizState, onPlay: () -> Unit, onBack: () -> Unit) {
    val clip = state.currentClip
    Text(sy.medpro.watani.data.tr("الصوت ${state.round + 1}/${state.totalRounds} — النقاط: ${state.score}"),
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp
    )
    Button(
        onClick = onPlay,
        modifier = Modifier.fillMaxWidth(),
        enabled = !state.preparing && clip != null
    ) {
        Text(sy.medpro.watani.data.tr(when {
                state.preparing -> "جاري تجهيز الصوت..."
                state.isPlaying -> "إيقاف الصوت"
                else -> "▶ تشغيل الصوت"
            }))
    }
    Text(sy.medpro.watani.data.tr("ما هذا الصوت؟"), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
    val correct = clip?.let { state.titleOf(it) }
    AuscQuizOptions(state, correct)
    if (state.picked != null) {
        Spacer(Modifier.height(4.dp))
        Button(onClick = { state.advance() }, modifier = Modifier.fillMaxWidth()) {
            Text(sy.medpro.watani.data.tr(if (state.round + 1 >= state.totalRounds) "النتيجة" else "الصوت التالي"))
        }
    }
    OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) {
        Text(sy.medpro.watani.data.tr("إنهاء الاختبار"))
    }
}

@Composable
internal fun AuscQuizOptions(state: AuscultationQuizState, correct: String?) {
state.options.forEach { option ->
    val answered = state.picked != null
    val isCorrect = option == correct
    val isPicked = state.picked == option
    Card(
        modifier = Modifier.fillMaxWidth().clickable(enabled = !answered) {
            state.pick(option, correct)
        },
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(
            containerColor = when {
                !answered -> MaterialTheme.colorScheme.surface
                isCorrect -> MaterialTheme.colorScheme.surfaceVariant
                isPicked -> MaterialTheme.colorScheme.errorContainer
                else -> MaterialTheme.colorScheme.surface
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Text(
            option + if (answered && isCorrect) " ✓" else if (answered && isPicked) " ✗" else "",
            modifier = Modifier.padding(13.dp),
            fontSize = 14.sp
        )
    }
}
}
