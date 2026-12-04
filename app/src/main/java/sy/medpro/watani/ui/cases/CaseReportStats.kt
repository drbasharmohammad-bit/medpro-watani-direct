package sy.medpro.watani.ui.cases

internal class CaseReportStats(state: CasePlayerState) {
    val caseItem = state.caseItem
    val revealedHistory = state.revealedHistory
    val revealedExams = state.revealedExams
    val revealedTests = state.revealedTests
    val totalHistoryKey = caseItem.history.orEmpty().count { it.isKey == true }
    val revealedHistoryKey = revealedHistory.count { idx -> caseItem.history.orEmpty().getOrNull(idx)?.isKey == true }
    val historyPct = if (totalHistoryKey > 0) (revealedHistoryKey * PERCENT_FACTOR) / totalHistoryKey else PERCENT_FACTOR

    val totalExamsKey = caseItem.examinations.orEmpty().count { it.isKey == true }
    val revealedExamsKey = revealedExams.count { idx -> caseItem.examinations.orEmpty().getOrNull(idx)?.isKey == true }
    val examsPct = if (totalExamsKey > 0) (revealedExamsKey * PERCENT_FACTOR) / totalExamsKey else PERCENT_FACTOR

    val totalTestsKey = caseItem.tests.orEmpty().count { it.isKey == true }
    val revealedTestsKey = revealedTests.count { idx -> caseItem.tests.orEmpty().getOrNull(idx)?.isKey == true }
    val testsPct = if (totalTestsKey > 0) (revealedTestsKey * PERCENT_FACTOR) / totalTestsKey else PERCENT_FACTOR

    val totalKeyAll = totalHistoryKey + totalExamsKey + totalTestsKey
    val revealedKeyAll = revealedHistoryKey + revealedExamsKey + revealedTestsKey
    val overallPct = if (totalKeyAll > 0) (revealedKeyAll * PERCENT_FACTOR) / totalKeyAll else PERCENT_FACTOR

    // Id to display text for every possible revealer of a
    // critical fact (history question, examination, test).
    val revealerTexts = HashMap<String, String>()

    init {
        caseItem.historyBank.orEmpty().forEach { q -> q.id?.let { revealerTexts[it] = q.text ?: it } }
        caseItem.examinations.orEmpty().forEach { e -> e.id?.let { revealerTexts[it] = e.text ?: it } }
        caseItem.tests.orEmpty().forEach { t -> t.id?.let { revealerTexts[it] = t.text ?: it } }
    }

}
