package sy.medpro.watani.ui.cases

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.theme.ErrorRed
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.MaroonDeep
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.errorInk
import sy.medpro.watani.ui.theme.goldInk
import sy.medpro.watani.ui.theme.successInk

/** Batch 5.6 extraction from CasesScreen.kt: the case player's
 * state holder and its LazyColumn section builders, verbatim. */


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

/** Score formatting from the v2 report (verbatim lambda as a fun). */

internal fun caseFmtScore(v: Double): String = if (v % 1.0 == 0.0) v.toInt().toString() else v.toString()

@Composable
internal fun CaseV2ScoreCard(state: CasePlayerState, score: CaseScore) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaroonDeep),
        shape = MaterialTheme.shapes.large
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            CaseScoreHeaderLines(state, score)
            CaseScoreHistoryCoverage(state, score)
            CaseScoreHistoryTotals(state, score)
            CaseScoreExamLines(state, score)
            CaseScoreClosingLines(state, score)
        }
    }
}

@Composable
internal fun CaseScoreHeaderLines(state: CasePlayerState, score: CaseScore) {
    val de = state.de
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            localized(de, "تقرير أداء الحالة السريرية", "Leistungsbericht zum Fall"),
            color = GoldAccent,
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp
        )
        Surface(
            color = GoldAccent,
            shape = MaterialTheme.shapes.small
        ) {
            Text(
                text = "+${score.xpEarned} XP",
                color = MaroonDeep,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
    Spacer(modifier = Modifier.height(10.dp))
    Text(
        localized(
            de,
            "الدرجة المركّبة: ${caseFmtScore(score.total)} / 100",
            "Gesamtpunktzahl: ${caseFmtScore(score.total)} / 100"
        ),
        color = GoldAccent,
        fontWeight = FontWeight.Bold,
        fontSize = 15.sp
    )
    Spacer(modifier = Modifier.height(6.dp))
}

@Composable
internal fun CaseScoreHistoryCoverage(state: CasePlayerState, score: CaseScore) {
    val de = state.de
    if (score.historyMerged) {
        Text(
            localized(
                de,
                "• القصة — تغطية الجوهري (لا أسئلة أعلام حمراء موثّقة في هذه " +
                    "الحالة): ${caseFmtScore(score.historyEssentialPoints)} / 40 " +
                    "(${score.essentialAsked}/${score.essentialTotal})",
                "• Anamnese — Wesentliches abgedeckt (keine dokumentierten " +
                    "Red-Flag-Fragen in diesem Fall): " +
                    "${caseFmtScore(score.historyEssentialPoints)} / 40 " +
                    "(${score.essentialAsked}/${score.essentialTotal})"
            ),
            color = Color.White.copy(alpha = 0.9f),
            fontSize = 12.sp
        )
    } else {
        Text(
            localized(
                de,
                "• القصة — تغطية الجوهري: ${caseFmtScore(score.historyEssentialPoints)} " +
                    "/ 25 (${score.essentialAsked}/${score.essentialTotal})",
                "• Anamnese — Wesentliches: " +
                    "${caseFmtScore(score.historyEssentialPoints)} / 25 " +
                    "(${score.essentialAsked}/${score.essentialTotal})"
            ),
            color = Color.White.copy(alpha = 0.9f),
            fontSize = 12.sp
        )
        Text(
            localized(
                de,
                "• القصة — الأعلام الحمراء: ${caseFmtScore(score.historyRedFlagPoints)} " +
                    "/ 15 (${score.redFlagAsked}/${score.redFlagTotal})",
                "• Anamnese — Red Flags: ${caseFmtScore(score.historyRedFlagPoints)} / " +
                    "15 (${score.redFlagAsked}/${score.redFlagTotal})"
            ),
            color = Color.White.copy(alpha = 0.9f),
            fontSize = 12.sp
        )
    }
}

@Composable
internal fun CaseScoreHistoryTotals(state: CasePlayerState, score: CaseScore) {
    val de = state.de
    if (score.distractorsAsked > 0) {
        Text(
            localized(
                de,
                "• كفاءة القصة: سألت ${score.distractorsAsked} سؤالًا مشتّتًا " +
                    "(المجاني منها: ${score.freeDistractors}) — الخصم من مكوّن " +
                    "القصة: ${caseFmtScore(score.distractorPenalty)} نقطة",
                "• Anamnese-Effizienz: ${score.distractorsAsked} ablenkende Fragen " +
                    "gestellt (davon frei: ${score.freeDistractors}) — Abzug von der " +
                    "Anamnese-Komponente: ${caseFmtScore(score.distractorPenalty)} Punkte"
            ),
            color = Color.White.copy(alpha = 0.9f),
            fontSize = 12.sp
        )
    }
    Text(
        localized(
            de,
            "• مكوّن القصة الإجمالي: ${caseFmtScore(score.historyTotal)} / 40",
            "• Anamnese gesamt: ${caseFmtScore(score.historyTotal)} / 40"
        ),
        color = Color.White.copy(alpha = 0.9f),
        fontSize = 12.sp
    )
}

@Composable
internal fun CaseScoreExamLines(state: CasePlayerState, score: CaseScore) {
    val de = state.de
    Text(
        localized(
            de,
            "• الفحص والاستقصاءات — تغطية العناصر الأساسية: " +
                "${caseFmtScore(score.examCoveragePoints)} / 15 " +
                "(${score.examKeyRevealed}/${score.examKeyTotal})",
            "• Untersuchung und Tests — Kernelemente abgedeckt: " +
                "${caseFmtScore(score.examCoveragePoints)} / 15 " +
                "(${score.examKeyRevealed}/${score.examKeyTotal})"
        ),
        color = Color.White.copy(alpha = 0.9f),
        fontSize = 12.sp
    )
    Text(
        localized(
            de,
            "• الفحص والاستقصاءات — الكفاءة: ${caseFmtScore(score.examEfficiencyPoints)} " +
                "/ 5",
            "• Untersuchung und Tests — Effizienz: " +
                "${caseFmtScore(score.examEfficiencyPoints)} / 5"
        ) +
            if (score.examEfficiencyPenalty > 0) localized(
                de,
                " (طُلب ${score.examDistractorsRequested} عنصرًا مشتّتًا — الخصم: " +
                    "${caseFmtScore(score.examEfficiencyPenalty)})",
                " (${score.examDistractorsRequested} ablenkende Elemente angefordert " +
                    "— Abzug: ${caseFmtScore(score.examEfficiencyPenalty)})"
            )
                else "",
        color = Color.White.copy(alpha = 0.9f), fontSize = 12.sp
    )
    Text(
        localized(
            de,
            "• التشخيص: ${caseFmtScore(score.diagnosisPoints)} / 40 " +
                "(${if (score.diagnosisCorrect) "صحيح" else "غير صحيح"})",
            "• Diagnose: ${caseFmtScore(score.diagnosisPoints)} / 40 " +
                "(${if (score.diagnosisCorrect) "Richtig" else "Falsch"})"
        ),
        color = Color.White.copy(alpha = 0.9f),
        fontSize = 12.sp
    )
}

@Composable
internal fun CaseScoreClosingLines(state: CasePlayerState, score: CaseScore) {
    val de = state.de
    val earlyDiagnosis = state.earlyDiagnosis
            if (earlyDiagnosis) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    localized(
                        de,
                        "⚠ تشخيص مبكر: شخّصت قبل سؤال سؤال واحد على الأقل في 3 مجالات مختلفة " +
                            "من القصة.",
                        "⚠ Frühe Diagnose: Sie haben diagnostiziert, bevor Sie in mindestens " +
                            "3 Anamnese-Bereichen je mindestens eine Frage gestellt hatten."
                    ),
                    color = GoldAccent,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                )
            }
            if (score.missedFacts.isEmpty()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    localized(
                        de,
                        "كشفتَ كل الوقائع الحاسمة في هذه الحالة. أحسنت.",
                        "Sie haben alle entscheidenden Fakten dieses Falls aufgedeckt. Gut " +
                            "gemacht."
                    ),
                    color = successInk(),
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                )
            }
}

@Composable
internal fun CaseSafetyAlertCard(state: CasePlayerState, score: CaseScore) {
    val de = state.de
    if (score.redFlagTotal > 0 && score.redFlagAsked == 0) {
        Card(
            colors = CardDefaults.cardColors(containerColor = ErrorRed),
            shape = MaterialTheme.shapes.large
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    localized(de, "⚠ تنبيه سلامة", "⚠ Sicherheitshinweis"),
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    localized(
                        de,
                        "لم تسأل أيًّا من أسئلة الأعلام الحمراء في هذه الحالة " +
                            "(${score.redFlagTotal} سؤالًا متاحًا). استبعاد التشاخيص " +
                            "المهدِّدة للحياة بسؤال المريض جزء أساسي من التقييم الآمن.",
                        "Sie haben keine der Red-Flag-Fragen in diesem Fall gestellt " +
                            "(${score.redFlagTotal} Fragen verfügbar). Lebensbedrohliche " +
                            "Diagnosen durch gezielte Befragung auszuschließen, ist ein " +
                            "wesentlicher Teil der sicheren Beurteilung."
                    ),
                    color = Color.White, fontSize = 13.sp, lineHeight = 20.sp
                )
            }
        }
    }

}

@Composable
internal fun CaseMissedFactsCard(state: CasePlayerState, score: CaseScore, revealerTexts: Map<String, String>) {
    val de = state.de
    if (score.missedFacts.isNotEmpty()) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.dp, errorInk().copy(alpha = 0.6f))
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    localized(
                        de,
                        "وقائع حاسمة لم تُكشف (${score.missedFacts.size}):",
                        "Nicht aufgedeckte entscheidende Fakten (${score.missedFacts.size}):"
                    ),
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = brandInk()
                )
                score.missedFacts.forEach { fact ->
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        "• " +
                    "${fact.label ?: localized(de, "واقعة حاسمة", "Entscheidender Fakt")}",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (!fact.whyCritical.isNullOrEmpty()) {
                        Text(
                            localized(
                                de,
                                "لماذا هي حاسمة: ${fact.whyCritical}",
                                "Warum entscheidend: ${fact.whyCritical}"
                            ),
                            fontSize = 12.sp
                        )
                    }
                    if (fact.revealerIds.isNotEmpty()) {
                        val revealerNames = fact.revealerIds.joinToString(localized(de, "، ", ", ")) { revealerTexts[it] ?: it }
                        Text(
                            localized(de, "كان يكشفها: $revealerNames", "Aufzudecken durch: $revealerNames"),
                            fontSize = 12.sp, color = goldInk(), fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}
