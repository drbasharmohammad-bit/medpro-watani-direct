package sy.medpro.watani.ui.reverse

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import sy.medpro.watani.data.PackDownloadManager
import sy.medpro.watani.data.ReverseEnvelope
import sy.medpro.watani.data.ReverseRoundDto
import sy.medpro.watani.data.WataniRepository

// Wave 5 cluster 5 batch 5.2 detekt cure: ReverseTrainerState
// moved out of ReverseTrainerScreen.kt into the file of its
// own name. Verbatim move; behaviour unchanged.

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
    // Catch convention: a reload failure keeps the shown envelope
    // (or the empty state's retry); it never crashes the screen.
    @Suppress("TooGenericExceptionCaught")
    fun reloadPack() {
        scope.launch {
            // Skeleton only when nothing is shown yet (GermanCases pattern).
            if (reverseEnvelope?.rounds.isNullOrEmpty()) isLoading = true
            try {
                val repo = WataniRepository(context)
                var env = repo.getReverseEnvelope()
                // 1.2.6: silently refresh a stale local pack (see
                // WataniRepository.refreshSectionIfStale).
                if (env != null && repo.refreshSectionIfStale("reverse.json")) {
                    env = repo.getReverseEnvelope() ?: env
                }
                // An empty reload never blanks shown rounds.
                if (!env?.rounds.isNullOrEmpty() ||
                    reverseEnvelope?.rounds.isNullOrEmpty()
                ) {
                    reverseEnvelope = env
                }
                val rounds = reverseEnvelope?.rounds.orEmpty()
                bestScores = loadBestScores(context, rounds)
                val prefs = context.getSharedPreferences(REVERSE_PREFS, Context.MODE_PRIVATE)
                intruderStreak = prefs.getInt(KEY_STREAK, 0)
                intruderBestStreak = prefs.getInt(KEY_BEST_STREAK, 0)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.w("ReverseTrainer", "reverse pack reload failed", e)
            } finally {
                isLoading = false
            }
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
                if (reverseEnvelope?.rounds.isNullOrEmpty()) isLoading = true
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
