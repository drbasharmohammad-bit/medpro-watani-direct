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
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.MaroonDeep
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.lineColor

/** Batch 5.6 extraction from CasesScreen.kt: the case player's
 * state holder and its LazyColumn section builders, verbatim. */


@Composable
internal fun CaseLegacyReportCard(state: CasePlayerState, stats: CaseReportStats) {
    val caseItem = state.caseItem
    val de = state.de
    Card(
        colors = CardDefaults.cardColors(containerColor = MaroonDeep),
        shape = MaterialTheme.shapes.large
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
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
                    Text(text = sy.medpro.watani.data.tr("+${caseItem.xpReward ?: DEFAULT_COMPLETION_XP} XP"),
                        color = MaroonDeep,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            CaseLegacyKeyLines(state, stats)
        }
    }
}

@Composable
internal fun CaseLegacyKeyLines(state: CasePlayerState, stats: CaseReportStats) {
    val de = state.de
    Text(
        localized(
            de,
            "كشف النقاط الحرجة (Key Items):",
            "Aufdeckung der Kernelemente (Key Items):"
        ),
        color = Color.White,
        fontWeight = FontWeight.Bold,
        fontSize = 13.sp
    )
    Spacer(modifier = Modifier.height(6.dp))
    Text(
        localized(
            de,
            "• القصة السريرية: ${stats.historyPct}% (${stats.revealedHistoryKey}/${stats.totalHistoryKey})",
            "• Anamnese: ${stats.historyPct}% (${stats.revealedHistoryKey}/${stats.totalHistoryKey})"
        ),
        color = Color.White.copy(alpha = 0.9f),
        fontSize = 12.sp
    )
    Text(
        localized(
            de,
            "• الفحص العضوي: ${stats.examsPct}% (${stats.revealedExamsKey}/${stats.totalExamsKey})",
            "• Körperliche Untersuchung: ${stats.examsPct}% (${stats.revealedExamsKey}/${stats.totalExamsKey})"
        ),
        color = Color.White.copy(alpha = 0.9f),
        fontSize = 12.sp
    )
    Text(
        localized(
            de,
            "• الاستقصاءات: ${stats.testsPct}% (${stats.revealedTestsKey}/${stats.totalTestsKey})",
            "• Tests: ${stats.testsPct}% (${stats.revealedTestsKey}/${stats.totalTestsKey})"
        ),
        color = Color.White.copy(alpha = 0.9f),
        fontSize = 12.sp
    )
    Spacer(modifier = Modifier.height(4.dp))
    Text(
        localized(
            de,
            "• الكفاءة الإجمالية لكشف النقاط المفتاحية: ${stats.overallPct}%",
            "• Gesamteffizienz der Kernelemente: ${stats.overallPct}%"
        ),
        color = GoldAccent,
        fontWeight = FontWeight.Bold,
        fontSize = 13.sp
    )
}

@Composable
internal fun CaseLearningPointsCard(state: CasePlayerState) {
    val de = state.de
    val caseItem = state.caseItem
    if (!caseItem.learningPoints.isNullOrEmpty()) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.5f))
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    localized(
                        de,
                        "نقاط التعلم السريرية الأساسية (Learning Points):",
                        "Klinische Lernpunkte (Learning Points):"
                    ),
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = brandInk()
                )
                Spacer(modifier = Modifier.height(6.dp))
                caseItem.learningPoints.forEach { lp ->
                    Text(sy.medpro.watani.data.tr("• $lp"), fontSize = 13.sp, modifier = Modifier.padding(vertical = 2.dp))
                }
            }
        }
    }
}

@Composable
internal fun CaseExplanationCard(state: CasePlayerState) {
    val de = state.de
    val caseItem = state.caseItem
    if (!caseItem.explanation.isNullOrEmpty()) {
        Surface(
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f),
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    localized(
                        de,
                        "الشرح العلمي والتدبير السريري:",
                        "Wissenschaftliche Erklärung und klinisches Management:"
                    ),
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = brandInk()
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(caseItem.explanation!!, fontSize = 14.sp, lineHeight = 21.sp)
            }
        }
    }

    // Learning Points Card
    if (!caseItem.learningPoints.isNullOrEmpty()) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.5f))
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    localized(
                        de,
                        "نقاط التعلم السريرية الأساسية (Learning Points):",
                        "Klinische Lernpunkte (Learning Points):"
                    ),
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = brandInk()
                )
                Spacer(modifier = Modifier.height(6.dp))
                caseItem.learningPoints.forEach { lp ->
                    Text(sy.medpro.watani.data.tr("• $lp"), fontSize = 13.sp, modifier = Modifier.padding(vertical = 2.dp))
                }
            }
        }
    }
}

@Composable
internal fun CaseFullStoryCard(state: CasePlayerState) {
    val de = state.de
    val caseItem = state.caseItem
    val isV2 = state.isV2
    if (isV2) {
        val fullStory = caseItem.presentation ?: caseItem.legacyPresentation
        if (!fullStory.isNullOrEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, lineColor())
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        localized(
                            de,
                            "القصة الكاملة كما في السجل:",
                            "Die vollständige Geschichte laut Akte:"
                        ),
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = brandInk()
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(fullStory, fontSize = 14.sp, lineHeight = 21.sp)
                }
            }
        }
    }
}
