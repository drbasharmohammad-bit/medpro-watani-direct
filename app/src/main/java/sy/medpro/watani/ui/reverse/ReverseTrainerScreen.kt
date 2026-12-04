package sy.medpro.watani.ui.reverse

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import sy.medpro.watani.data.PackDownloadManager
import sy.medpro.watani.data.ReverseEnvelope
import sy.medpro.watani.data.ReverseRoundDto
import sy.medpro.watani.data.WataniRepository
import sy.medpro.watani.ui.SlimBarTitle
import sy.medpro.watani.ui.SlimSubBar
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.brandInk

// Wave 5 cluster 5 batch 5.2: ReverseTrainerScreen's remembered
// state and its pack operations are grouped in
// ReverseTrainerState below; the round list, the three plays
// and the loading/empty branches live in sibling files of this
// package (ReverseRoundList.kt, ReversePlayScreens.kt,
// ReversePlayParts.kt, ReverseTrainerChrome.kt,
// ReverseBestScores.kt). Verbatim moves; behaviour unchanged.

// The screen's remembered state plus the pack operations that
// used to be local lambdas of the screen (reloadPack / loadPack
// / onRoundFinished bodies, verbatim).
internal class ReverseTrainerState(
    private val context: Context,
    private val scope: CoroutineScope
) {
    var reverseEnvelope by mutableStateOf<ReverseEnvelope?>(null)
    var isLoading by mutableStateOf(true)
    var downloadProgress by mutableStateOf(0f)
    var statusText by mutableStateOf("جاري تحميل حزمة «اقلبها»...")

    // Navigation: null = round list, otherwise the round being played.
    var currentRound by mutableStateOf<ReverseRoundDto?>(null)
    var roundAttempt by mutableIntStateOf(0)

    // Filters
    var systemFilter by mutableStateOf<String?>(null)
    var patternFilter by mutableStateOf<String?>(null)
    var difficultyFilter by mutableStateOf<Int?>(null)

    // Local progress
    var bestScores by mutableStateOf<Map<String, Pair<Int, Int>>>(emptyMap())
    var intruderStreak by mutableIntStateOf(0)
    var intruderBestStreak by mutableIntStateOf(0)

    // Disk-only reload (cache audit fix F6, 1.2.45): reads the
    // installed pack, silently refreshes it if stale, and settles
    // the screen state. NEVER starts a download — the first
    // download belongs to PackDownloadManager (below), so it
    // survives leaving this screen; a reload that itself started
    // downloads would loop on the manager's completion signal.
    fun reloadPack() {
        scope.launch {
            isLoading = true
            val repo = WataniRepository(context)
            var env = repo.getReverseEnvelope()
            // 1.2.6: silently refresh a stale local pack (see
            // WataniRepository.refreshSectionIfStale).
            if (env != null && repo.refreshSectionIfStale("reverse.json")) {
                env = repo.getReverseEnvelope() ?: env
            }
            reverseEnvelope = env
            val rounds = env?.rounds.orEmpty()
            bestScores = loadBestScores(context, rounds)
            val prefs = context.getSharedPreferences(REVERSE_PREFS, Context.MODE_PRIVATE)
            intruderStreak = prefs.getInt(KEY_STREAK, 0)
            intruderBestStreak = prefs.getInt(KEY_BEST_STREAK, 0)
            isLoading = false
        }
    }

    fun loadPack() {
        scope.launch {
            val repo = WataniRepository(context)
            if (repo.getReverseEnvelope() == null) {
                // F6: hand the first download to the process-level
                // manager and stay in the loading state — the
                // observers below reload from disk the moment it
                // lands (or settle the failure state), and leaving
                // this screen no longer kills the transfer.
                isLoading = true
                PackDownloadManager.startDownload(context, "reverse.json")
            } else {
                reloadPack()
            }
        }
    }

    fun onRoundFinished(round: ReverseRoundDto, score: Int, max: Int) {
        // بوابة الأدوات (1.2.54): إنهاء جولة «اقلبها» = استخدام واحد.
        sy.medpro.watani.data.ToolUsageStore.recordUse(context, "flip_it")
        val id = round.id
        if (id != null) {
            saveBestScore(context, id, score, max)
            bestScores = bestScores + (id to ((bestScores[id]?.let { maxOf(it.first, score) } ?: score) to max))
        }
        if (round.pattern == ReversePatterns.INTRUDER) {
            val prefs = context.getSharedPreferences(REVERSE_PREFS, Context.MODE_PRIVATE)
            intruderStreak = if (score >= INTRUDER_HIT_POINTS) intruderStreak + 1 else 0
            if (intruderStreak > intruderBestStreak) intruderBestStreak = intruderStreak
            prefs.edit()
                .putInt(KEY_STREAK, intruderStreak)
                .putInt(KEY_BEST_STREAK, intruderBestStreak)
                .apply()
        }
    }

    fun pickRound(picked: ReverseRoundDto) {
        currentRound = picked
        roundAttempt++
    }

    fun pickMixed(rounds: List<ReverseRoundDto>) {
        val pool = rounds.filter { r ->
            (systemFilter == null || r.systemAr == systemFilter) &&
                (difficultyFilter == null || r.difficulty == difficultyFilter)
        }
        val picked = (pool.ifEmpty { rounds }).random()
        currentRound = picked
        roundAttempt++
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReverseTrainerScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state = remember { ReverseTrainerState(context, scope) }

    LaunchedEffect(Unit) {
        state.loadPack()
    }

    ReverseTrainerPackObservers(state)

    // Back-navigation fix (1.2.22): the system back button steps
    // exactly like the top-bar back (open round → round list →
    // exit); it used to exit the whole trainer in one press.
    BackHandler {
        if (state.currentRound != null) state.currentRound = null else onBack()
    }

    Scaffold(
        topBar = {
            // Slim chrome (1.2.7): 48dp sub-bar instead of the 64dp block.
            SlimSubBar(onBack = { if (state.currentRound != null) state.currentRound = null else onBack() }) {
                SlimBarTitle(state.currentRound?.let { patternLabel(it.pattern) } ?: "اقلبها — التدرّب العكسي")
            }
        }
    ) { padding ->
        ReverseTrainerContent(state = state, modifier = Modifier.fillMaxSize().padding(padding))
    }
}

@Composable
internal fun ReverseRoundPlay(
    round: ReverseRoundDto,
    onFinished: (ReverseRoundDto, Int, Int) -> Unit,
    onExit: () -> Unit,
    onReplay: () -> Unit
) {
    when (round.pattern) {
        ReversePatterns.INTRUDER -> IntruderPlay(round, onFinished, onExit, onReplay)
        ReversePatterns.COMPLETE -> CompletePlay(round, onFinished, onExit, onReplay)
        else -> BuildPlay(round, onFinished, onExit, onReplay)
    }
}

@Composable
internal fun DiagnosisHeader(round: ReverseRoundDto, instruction: String) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("التشخيص", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
            Text(round.diagnosis ?: "", fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 30.sp, color = brandInk())
            round.diagnosisEn?.let {
                Text(it, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
            }
            round.context?.let {
                Spacer(modifier = Modifier.height(8.dp))
                Text(it, fontSize = 14.sp)
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                "الشبيه المستهدف: ${round.pairRival ?: "—"} • ${difficultyLabel(round.difficulty)}",
                fontSize = 12.sp, fontWeight = FontWeight.Medium
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(instruction, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
internal fun ResultCard(score: Int, max: Int, rating: String?, round: ReverseRoundDto) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("نتيجتك: $score / $max", fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 30.sp, color = brandInk())
            if (rating != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(rating, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
            round.completePicture?.let {
                Spacer(modifier = Modifier.height(12.dp))
                Text("الصورة المرجعية الكاملة", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
                Spacer(modifier = Modifier.height(4.dp))
                Text(it, fontSize = 14.sp)
            }
            round.keyRule?.let {
                Spacer(modifier = Modifier.height(12.dp))
                Text("قاعدة التمييز", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
                Spacer(modifier = Modifier.height(4.dp))
                Text(it, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
internal fun RoundEndButtons(onExit: () -> Unit, onReplay: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        Button(
            shape = MaterialTheme.shapes.medium,
            onClick = onReplay,
            modifier = Modifier.weight(1f).height(48.dp),
            colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary)
        ) { Text("إعادة الجولة", fontWeight = FontWeight.Bold) }
        OutlinedButton(
            shape = MaterialTheme.shapes.medium,
            onClick = onExit,
            modifier = Modifier.weight(1f).height(48.dp)
        ) { Text("جولة أخرى", fontWeight = FontWeight.Bold) }
    }
}
