package sy.medpro.watani.ui.features

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** The emergency-room screen's snapshot state (batch 5.7
 * extraction: the screen's remembered shift state, grouped so the
 * branch children stay within the parameter budget; initial values
 * and mutation sites are the screen's own, verbatim). */
internal class ErScreenState {
    var caseIndex by mutableIntStateOf(-1)
    var nodeId by mutableStateOf<String?>(null)
    var totalScore by mutableIntStateOf(0)
    var caseScore by mutableIntStateOf(0)
    var pendingFeedback by mutableStateOf<ErAction?>(null)
    var pendingNextNode by mutableStateOf<String?>(null)
    var pendingOutcome by mutableStateOf<String?>(null)
    var caseEnded by mutableStateOf(false)
    var shiftDone by mutableStateOf(false)
    var mistakes by mutableStateOf<List<ErMistake>>(emptyList())
    var caseScores by mutableStateOf<List<Pair<String, Int>>>(emptyList())
    var selectedSpecialty by mutableStateOf("الكل")
}
