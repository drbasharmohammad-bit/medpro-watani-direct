package sy.medpro.watani.ui.cases

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.firebase.auth.FirebaseAuth
import sy.medpro.watani.data.ClinicalCaseDto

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
