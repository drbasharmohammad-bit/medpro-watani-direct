package sy.medpro.watani.ui.drawer

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import sy.medpro.watani.data.QuestionDto

// Wave 5 cluster 5 batch 5.2 detekt cure: DailyChallengeState
// moved out of DailyChallengeScreen.kt into the file of its
// own name. Verbatim move; behaviour unchanged.

// The screen's remembered state grouped in one holder so the
// screen body itself stays small; the values are the screen's
// own, verbatim.
internal class DailyChallengeState {
    var allQuestions by mutableStateOf<List<Pair<String, QuestionDto>>>(emptyList())
    var selectedQuestion by mutableStateOf<Pair<String, QuestionDto>?>(null)
    var loading by mutableStateOf(true)
    var selectedOptionIndex by mutableStateOf<Int?>(null)
    var submitted by mutableStateOf(false)
    // «إظهار الشرح» gate for the daily question's embedded explanation
    // (build 1.2.3) — same rule as the quiz card.
    var dailyShowExplanation by mutableStateOf(false)
}
