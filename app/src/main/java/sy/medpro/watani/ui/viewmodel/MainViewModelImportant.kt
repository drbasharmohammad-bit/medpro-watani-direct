package sy.medpro.watani.ui.viewmodel

import android.app.Application
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import sy.medpro.watani.data.ImportantPacks
import sy.medpro.watani.data.importantPackSubject
import sy.medpro.watani.data.doctorQuestionsFor
import sy.medpro.watani.data.importantQuestionsFor
import sy.medpro.watani.data.toImportantQuestionDto

/**
 * «دمشق هامة» / «أسئلة هامة جداً من دمشق» (1.2.104) — opening
 * the bundled Damascus pack as an ordinary quiz on the existing
 * quiz screen, from inside a subject (its third classification,
 * beside «حسب المواضيع» / «حسب السنوات») and from the national
 * section's own entry. The gate is the same quiz-entry gate as
 * every bank quiz: the subject's own path inside a subject, the
 * national representative path from the national section — so
 * the free-national window opens it to signed-in students and
 * the paid window keeps it activated-only, exactly like opening
 * any national quiz. Nothing is downloaded: the pack is bundled
 * (see ImportantPacks).
 */

/** The national section's «أسئلة هامة جداً من دمشق» list. */
fun MainViewModel.openDamascusImportant() {
    navigateTo(ScreenState.DamascusImportant)
}

/**
 * Opens one subject's Damascus questions as a quiz — the whole
 * subject when [topic] is null, one topic's questions otherwise
 * (pack order: most similar to past national questions first).
 */
fun MainViewModel.openDamascusQuiz(
    subjectName: String,
    topic: String?,
    gatePath: String = ImportantPacks.GATE_PATH
) {
    viewModelScope.launch {
        if (!quizEntryAllowed(gatePath)) return@launch
        val context = getApplication<Application>().applicationContext
        val questions = withContext(Dispatchers.IO) {
            importantQuestionsFor(ImportantPacks.damascus(context), subjectName, topic)
                .map { it.toImportantQuestionDto() }
        }
        val subject = importantPackSubject(subjectName)
        navigateTo(
            ScreenState.Quiz(
                title = topic ?: "دمشق هامة: $subject",
                questions = questions,
                sourcePath = ImportantPacks.DAMASCUS_ASSET,
                subjectName = subject
            )
        )
    }
}

/**
 * «حسب الدكاترة» (1.2.108, DOCTORS_CLASSIFICATION_1_2_108):
 * opens one doctor's questions inside one Damascus subject as
 * an ordinary quiz — pack order (course newest first, file
 * order inside a course), each question carrying its
 * explanation, its zubda and its course tag. The gate is the
 * subject's own path, exactly like «دمشق هامة» from inside a
 * subject: the subject's payment state decides, nothing is
 * downloaded (the pack is bundled, see ImportantPacks).
 */
fun MainViewModel.openDoctorQuiz(
    subjectName: String,
    doctor: String,
    gatePath: String
) {
    viewModelScope.launch {
        if (!quizEntryAllowed(gatePath)) return@launch
        val context = getApplication<Application>().applicationContext
        val questions = withContext(Dispatchers.IO) {
            doctorQuestionsFor(ImportantPacks.doctors(context), subjectName, doctor)
                .map { it.toImportantQuestionDto() }
        }
        navigateTo(
            ScreenState.Quiz(
                title = doctor,
                questions = questions,
                sourcePath = ImportantPacks.DOCTORS_ASSET,
                subjectName = subjectName
            )
        )
    }
}
