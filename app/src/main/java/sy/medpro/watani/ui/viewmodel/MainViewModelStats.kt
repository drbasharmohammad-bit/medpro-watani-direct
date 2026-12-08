package sy.medpro.watani.ui.viewmodel

import android.app.Application
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import sy.medpro.watani.data.QuestionDto
import sy.medpro.watani.data.UworldStatsDto
import sy.medpro.watani.data.WorkerActivationApi

/**
 * 1.2.77 (lag fix 2/3) — quiz stats + quiz-entry gate, split out of
 * MainViewModel.kt for the C1 file-length gate. Same-package part
 * file in the MainViewModelDownloads / MainViewModelPrefetch
 * pattern: loadQuestionStats / applyQuestionStats are file-private
 * extensions (used only by fetchStatsInBackground below), while
 * gateDecision is internal — dawraGateBlocks in MainViewModel.kt
 * still calls it directly. No behaviour change: the code below is
 * verbatim from MainViewModel.kt except for the two new shared
 * helpers (fetchStatsInBackground, quizEntryAllowed), which inline
 * the exact blocks they replace in openTopicQuiz / openSessionQuiz /
 * openYearQuiz.
 */

/**
 * Solve-rate stats (DESIGN.md §3.3 B2): live gateway aggregates for
 * this quiz's questions — national + university + UWorld alike.
 * Cached per question set in memory; a failed fetch keeps the previous
 * cache (or empty on first open — the block simply stays hidden),
 * never a crash. Empty when there is no signed-in user or no live
 * activation. The cache key must identify the question set, not just
 * the file path: one subject path serves many sessions/years.
 */
private suspend fun MainViewModel.loadQuestionStats(
    cacheKey: String,
    questions: List<QuestionDto>,
): Map<String, UworldStatsDto> {
    statsCache[cacheKey]?.let { return it }
    val user = FirebaseAuth.getInstance().currentUser
    val loaded =
        if (user != null && WorkerActivationApi.isActivated(getApplication<Application>().applicationContext)) {
            WorkerActivationApi.getQuestionStats(user, questions.mapNotNull { it.id }.distinct())
        } else emptyMap()
    statsCache[cacheKey] = loaded
    return loaded
}

/**
 * 1.2.77 (lag fix 2): lands background solve-rate stats on the
 * quiz they were fetched for — the current screen and any copy
 * of it in the back stack — and nowhere else. Matching is by
 * title + source path, not full equality: the UWorld language
 * toggle remaps the questions, and full equality would drop
 * the update after a toggle. A quiz the student already left
 * (no match) simply never receives them.
 */
private fun MainViewModel.applyQuestionStats(quiz: ScreenState.Quiz, stats: Map<String, UworldStatsDto>) {
    fun updated(screen: ScreenState): ScreenState {
        val current = screen as? ScreenState.Quiz
        return if (current != null && current.title == quiz.title && current.sourcePath == quiz.sourcePath) {
            current.copy(questionStats = stats)
        } else {
            screen
        }
    }
    uiStateFlow.update { current ->
        current.copy(
            screenState = updated(current.screenState),
            backStack = current.backStack.map { updated(it) }
        )
    }
}

/**
 * 1.2.77 (lag fix 3): the cached device-gate verdict (evaluated
 * once on IO at app start, re-evaluated only when the build
 * changes) — the quiz taps below read this, never the
 * synchronous RestrictedContentGate.check on Main.
 */
internal suspend fun MainViewModel.gateDecision(): sy.medpro.watani.ui.security.RestrictedContentGate.GateDecision =
    sy.medpro.watani.ui.security.RestrictedContentGate.checkCached(
        getApplication<Application>().applicationContext
    )

/**
 * 1.2.77 (lag fix 2): the background half of the stats load — a
 * cache miss never holds the navigation hostage; the stats land
 * on the open quiz when they arrive (applyQuestionStats).
 */
internal fun MainViewModel.fetchStatsInBackground(
    cacheKey: String,
    questions: List<QuestionDto>,
    quiz: ScreenState.Quiz
) {
    viewModelScope.launch {
        val stats = loadQuestionStats(cacheKey, questions)
        if (stats.isNotEmpty()) applyQuestionStats(quiz, stats)
    }
}

/**
 * 1.2.77 (lag fix 3): the shared quiz-entry gate — the cached
 * device-gate verdict (gateDecision) then the activation re-check
 * (M4) — for restricted paths only. Returns false when the quiz
 * must not open; the caller returns from its launch. Identical
 * logic to the inline blocks it replaces in openTopicQuiz,
 * openSessionQuiz and openYearQuiz.
 */
internal suspend fun MainViewModel.quizEntryAllowed(path: String): Boolean {
    // M8: the device gate applies at quiz entry — 1.2.77 reads the
    // verdict cached at app start (gateDecision), not a fresh
    // Main-thread evaluation per tap; a debugger attached
    // mid-session is caught at the next app start. The quiz only
    // opens restricted bank content, so the gate applies whenever
    // the path is restricted. A null gate means the path needs no
    // activation at all, so the gate is never evaluated for it.
    val gate = if (WorkerActivationApi.requiresActivation(getApplication<Application>().applicationContext, path)) gateDecision() else null
    return when {
        gate == null -> true
        !gate.allowed -> {
            uiStateFlow.update { it.copy(gateMessage = gate.userMessage) }
            false
        }
        // M4: re-check activation too — an expired token with no
        // network fetch yet must not keep opening quizzes offline
        // from files downloaded under the old activation.
        !WorkerActivationApi.isActivated(getApplication<Application>().applicationContext) -> {
            activationPromptRequestsFlow.tryEmit(Unit)
            false
        }
        else -> true
    }
}
