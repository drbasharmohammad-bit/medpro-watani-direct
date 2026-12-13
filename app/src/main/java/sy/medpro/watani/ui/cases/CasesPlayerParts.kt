package sy.medpro.watani.ui.cases

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.safeOptionTexts
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.goldInk

/** Batch 5.6 extraction from CasesScreen.kt: the case player's
 * state holder and its LazyColumn section builders, verbatim. */


internal fun LazyListScope.caseHeaderItem(state: CasePlayerState, hidePresentationText: Boolean = false) {
    with(state) {
    item {
    CaseHeaderCard(state, hidePresentationText)
    }
    }
}

internal fun LazyListScope.caseHistoryBankItems(state: CasePlayerState) {
    with(state) {
    // History bank (v2): the student interviews the patient.
    // Questions are grouped by the six history domains; question
    // titles are visible, answers stay hidden until the question
    // is asked (recorded in askedQuestions). The tier and the
    // red-flag flag are never shown to the student.
    if (isV2) {
        val bank = caseItem.historyBank.orEmpty()
        val domainOrder = listOf("hpi", "associated", "red_flags", "past_medical", "meds_allergy", "social")
        val domainTitles = mapOf(
            "hpi" to localized(de, "الشكاية الحالية وتطوّرها", "Aktuelle Beschwerden und Verlauf"),
            "associated" to localized(de, "أعراض مرافقة ومراجعة أجهزة", "Begleitsymptome und Organsysteme"),
            "red_flags" to localized(de, "أعلام حمراء", "Red Flags (Warnzeichen)"),
            "past_medical" to localized(de, "سوابق مرضية وجراحية", "Vorerkrankungen und Operationen"),
            "meds_allergy" to localized(de, "أدوية وحساسية", "Medikamente und Allergien"),
            "social" to localized(de, "اجتماعي وعادات", "Soziales und Gewohnheiten")
        )
        val grouped = bank.groupBy { it.domain ?: "" }
        val orderedDomains = domainOrder.filter { grouped.containsKey(it) } +
            grouped.keys.filter { it !in domainOrder }

        item {
            Text(
                localized(
                    de,
                    "القصة المرضية — اسأل المريض بنفسك (History):",
                    "Anamnese — Befragen Sie den Patienten selbst (History):"
                ),
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = brandInk()
            )
        }
        orderedDomains.forEach { domain ->
            item {
                Spacer(modifier = Modifier.height(4.dp))
                Text(domainTitles[domain] ?: domain, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = goldInk())
            }
            items(grouped[domain].orEmpty(), key = { it.id ?: it.text ?: "" }) { question ->
                val qid = question.id ?: ""
                val isAsked = qid.isNotEmpty() && askedQuestions.contains(qid)
                        CaseHistoryQuestionCard(state, question, qid, isAsked)
                }
            }
        }
    }
}

internal fun LazyListScope.caseLegacyHistoryItems(state: CasePlayerState) {
    with(state) {
    // History (القصة المرضية والسوابق) — legacy cases only
    if (!isV2 && !caseItem.history.isNullOrEmpty()) {
        item {
            Text(
                localized(
                    de,
                    "القصة السريرية والسوابق الموجهة (History):",
                    "Krankengeschichte und Vorgeschichte (History):"
                ),
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = brandInk()
            )
        }
        items(caseItem.history.size) { idx ->
                    CaseLegacyHistoryCard(state, idx)
        }
    }
    }
}

internal fun LazyListScope.caseExaminationItems(state: CasePlayerState) {
    with(state) {
    // Examinations (الفحص السريري) - C1: Two lines (line 1 = text, line 2 = finding)
    if (!caseItem.examinations.isNullOrEmpty()) {
        item {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                localized(
                    de,
                    "الفحص السريري العضوي (Physical Examinations):",
                    "Körperliche Untersuchung (Physical Examinations):"
                ),
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = brandInk()
            )
        }
        items(caseItem.examinations.size) { idx ->
                    CaseExaminationCard(state, idx)
        }
    }
    }
}

internal fun LazyListScope.caseTestItems(state: CasePlayerState) {
    with(state) {
    // Tests (الاستقصاءات والتحاليل)
    if (!caseItem.tests.isNullOrEmpty()) {
        item {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                localized(
                    de,
                    "الاستقصاءات المخبرية والشعاعية (Diagnostic Tests):",
                    "Labor und Bildgebung (Diagnostic Tests):"
                ),
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = brandInk()
            )
        }
        items(caseItem.tests.size) { idx ->
                    CaseTestCard(state, idx)
        }
    }
    }
}

internal fun LazyListScope.caseDiagnosisItems(state: CasePlayerState) {
    with(state) {
    // Diagnosis Options
    if (!caseItem.diagnosisOptions.isNullOrEmpty()) {
        item {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                localized(
                    de,
                    "التشخيص التفريقي والتشخيص النهائي (Diagnosis):",
                    "Differenzialdiagnose und Enddiagnose (Diagnosis):"
                ),
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = brandInk()
            )
        }
        // Crash fix 1.2.75 (Bug 1): a null diagnosis option
        // injected by Moshi would crash CaseDiagnosisOption
        // (option.trim() / Text(option)) — null -> "".
        items(safeOptionTexts(caseItem.diagnosisOptions)) { option ->
                    CaseDiagnosisOption(state, option)
        }
    }
    }
}

internal fun LazyListScope.caseReportItem(state: CasePlayerState) {
    with(state) {
    // C2: End-of-case Performance Report Card after Diagnosis answered
    if (showExplanation) {
        item {
            val stats = CaseReportStats(state)
            val revealerTexts = stats.revealerTexts
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (isV2 && v2Score != null) {
                    val score = v2Score
                    if (score != null) {
                        CaseV2ScoreCard(state, score)
                        // Safety alert: red-flag questions exist but none was asked.
                        // Documented interpretation: design section 5 ties this
                        // alert to cases whose options include a life-threatening
                        // diagnosis, but the data carries no such field; the
                        // adopted trigger is the broader factual one (red flags
                        // present and none asked), as specified for this build.
                        if (score.redFlagTotal > 0 && score.redFlagAsked == 0) {
                            CaseSafetyAlertCard(state, score)
                        }
                        // Missed critical facts — the core lesson of the report
                        if (score.missedFacts.isNotEmpty()) {
                            CaseMissedFactsCard(state, score, revealerTexts)
                        }
                    }
                } else {
                    CaseLegacyReportCard(state, stats)
                }
                CaseExplanationCard(state)
                CaseLearningPointsCard(state)
                // Full original story (v2 only): after finishing, the
                // student compares what they uncovered against the
                // complete record. Converted cases carry the text in
                // legacyPresentation when presentation is absent.
                CaseFullStoryCard(state)
            }
        }
    }
    }
}

/** Report computations (key-item coverage + revealer texts). */
