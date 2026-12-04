package sy.medpro.watani.ui.cases

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import sy.medpro.watani.data.ClinicalCaseDto
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.errorInk
import sy.medpro.watani.ui.theme.goldInk
import sy.medpro.watani.ui.theme.successInk

/** Batch 5.6 extraction from CasesScreen.kt: the case player's
 * state holder and its LazyColumn section builders, verbatim. */


internal class CasePlayerState(context: Context, val caseItem: ClinicalCaseDto, val de: Boolean) {
    // Account binding: favorites live per account, never in one shared store.
    val favUid: String? = FirebaseAuth.getInstance().currentUser?.uid
    private val favPrefsName = if (favUid.isNullOrBlank()) "watani_favorites" else "watani_favorites_$favUid"
    val favPrefs: SharedPreferences =
        context.getSharedPreferences(favPrefsName, Context.MODE_PRIVATE)
    var favList by mutableStateOf(favPrefs.getStringSet("fav_list", emptySet()) ?: emptySet())
    val cId: String = caseItem.id ?: caseItem.title ?: localized(de, "حالة", "Fall")
    val isFav: Boolean get() = favList.contains(cId)

    var revealedHistory by mutableStateOf(setOf<Int>())
    var revealedExams by mutableStateOf(setOf<Int>())
    var revealedTests by mutableStateOf(setOf<Int>())
    var selectedDiagnosis by mutableStateOf<String?>(null)
    var showExplanation by mutableStateOf(false)

    // ---- Virtual-patient upgrade (schema v2) state ----
    val isV2: Boolean = caseItem.isUpgradedCase()
    var askedQuestions by mutableStateOf(setOf<String>())
    var earlyDiagnosis by mutableStateOf(false)
    var pendingDiagnosis by mutableStateOf<String?>(null)

    val correctDiagnosisText: String = caseItem.correctDiagnosis?.toString() ?: ""
    val diagnosisCorrectNow: Boolean
        get() = selectedDiagnosis != null &&
            selectedDiagnosis!!.trim().equals(correctDiagnosisText.trim(), ignoreCase = true)
    val revealedExamIds: Set<String>
        get() = revealedExams.mapNotNull { caseItem.examinations.orEmpty().getOrNull(it)?.id }.toSet()
    val revealedTestIds: Set<String>
        get() = revealedTests.mapNotNull { caseItem.tests.orEmpty().getOrNull(it)?.id }.toSet()
    val v2Score: CaseScore?
        get() = if (isV2 && selectedDiagnosis != null) {
            computeCaseScore(caseItem, askedQuestions, revealedExamIds, revealedTestIds, diagnosisCorrectNow)
        } else null

    fun toggleFav() {
        val next = if (isFav) favList - cId else favList + cId
        favPrefs.edit().putStringSet("fav_list", next).apply()
        favList = next
    }

    // Soft diagnosis gate (v2 only): the diagnosis button is always
    // available, but choosing before asking at least one question in 3
    // different history domains asks for confirmation and flags the run
    // as an early diagnosis in the report. It never blocks.
    fun chooseDiagnosis(option: String) {
        val askedDomains = caseItem.historyBank.orEmpty()
            .filter { it.id != null && askedQuestions.contains(it.id) }
            .mapNotNull { it.domain }
            .toSet()
        if (isV2 && !earlyDiagnosis && askedDomains.size < EARLY_DIAGNOSIS_MIN_DOMAINS) {
            pendingDiagnosis = option
        } else {
            selectedDiagnosis = option
            showExplanation = true
        }
    }
}

internal fun LazyListScope.caseHeaderItem(state: CasePlayerState) {
    with(state) {
    item {
    CaseHeaderCard(state)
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
            val item = caseItem.history[idx]
            val isRevealed = revealedHistory.contains(idx)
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
            val item = caseItem.examinations[idx]
            val isRevealed = revealedExams.contains(idx)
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
            val item = caseItem.tests[idx]
            val isRevealed = revealedTests.contains(idx)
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
        items(caseItem.diagnosisOptions) { option ->
            val isSelected = selectedDiagnosis == option
            val correctDiag = caseItem.correctDiagnosis?.toString() ?: ""
            val isCorrect = option.trim().equals(correctDiag.trim(), ignoreCase = true)
            val borderColor = when {
                showExplanation && isCorrect -> successInk()
                showExplanation && isSelected && !isCorrect -> errorInk()
                isSelected -> brandInk()
                else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
            }
            val bg = when {
                showExplanation && isCorrect -> successInk().copy(alpha = 0.1f)
                showExplanation && isSelected && !isCorrect -> errorInk().copy(alpha = 0.1f)
                else -> MaterialTheme.colorScheme.surface
            }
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
