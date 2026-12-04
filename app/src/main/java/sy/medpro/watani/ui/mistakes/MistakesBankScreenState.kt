package sy.medpro.watani.ui.mistakes

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import sy.medpro.watani.data.MistakeEntry
import sy.medpro.watani.data.MistakesBank
import sy.medpro.watani.data.MistakesSrs

internal class MistakesBankScreenState {
    var entries by mutableStateOf<List<MistakeEntry>>(emptyList())
    var subjectFilter by mutableStateOf<String?>(null)
    var showMastered by mutableStateOf(false)
    var showClearDialog by mutableStateOf(false)
    var sessionItems by mutableStateOf<List<MistakeEntry>?>(null)
    var sessionAnswers by mutableStateOf(mapOf<String, Int>())
    var autoReviewConsumed by mutableStateOf(false)

    val active: List<MistakeEntry> get() = entries.filter { !it.mastered }
    val mastered: List<MistakeEntry> get() = entries.filter { it.mastered }

    fun dueCount(now: Long): Int = active.count { MistakesSrs.isDue(it, now) }

    val subjects: List<Pair<String, Int>>
        get() = active.groupBy { it.subject }.entries
            .map { it.key to it.value.size }
            .sortedByDescending { it.second }

    val visibleDeck: List<MistakeEntry>
        get() {
            val scoped = if (subjectFilter == null) active else active.filter { it.subject == subjectFilter }
            return scoped.sortedWith(compareBy({ it.dueAt }, { -it.lastWrongAt }))
        }

    fun startSession(items: List<MistakeEntry>) {
        if (items.isEmpty()) return
        sessionItems = items
        sessionAnswers = emptyMap()
    }

    fun answer(context: android.content.Context, entry: MistakeEntry, optIdx: Int, correctIndices: List<Int>) {
        if (sessionAnswers[entry.key] == null && correctIndices.isNotEmpty()) {
            sessionAnswers = sessionAnswers + (entry.key to optIdx)
            MistakesBank.recordReviewResult(
                context = context,
                key = entry.key,
                correct = correctIndices.contains(optIdx)
            )
        }
    }
}
