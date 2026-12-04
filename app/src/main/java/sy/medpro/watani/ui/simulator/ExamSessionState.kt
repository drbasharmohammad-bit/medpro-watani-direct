package sy.medpro.watani.ui.simulator

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import sy.medpro.watani.data.MistakesBank
import sy.medpro.watani.data.OfflineStudyVault
import sy.medpro.watani.data.QuestionAttempt

/**
 * The session state of [ExamSimulatorScreen], held in one
 * remembered object (the DosingLoadState pattern): setup choices,
 * the live run and the report inputs live here; starting the exam
 * and recording its report are its operations.
 */
internal class ExamSessionState(private val context: Context) {
    var mode by mutableStateOf("SETUP") // SETUP, RUNNING, REPORT
    var selectedSpecialty by mutableStateOf("شامل - جميع الاختصاصات")
    var timerMinutes by mutableStateOf(DEFAULT_TIMER_MINUTES)
    var remainingSeconds by mutableStateOf(DEFAULT_TIMER_MINUTES * SECONDS_PER_MINUTE)
    var currentIndex by mutableStateOf(0)
    var answers by mutableStateOf(mapOf<Int, Int>())
    var ruledOut by mutableStateOf(mapOf<Int, Set<Int>>())
    var flaggedQuestions by mutableStateOf(setOf<Int>())
    var showLabModal by mutableStateOf(false)
    var activeQuestions by mutableStateOf(ExamPoolBuilder.sampleQuestions())
    // 1.2.71 B-1: the pool build moved off the main thread; while
    // it runs the Start button shows its loading state instead of
    // freezing on the tap.
    var buildingExam by mutableStateOf(false)

    fun startExam(scope: CoroutineScope) {
        if (buildingExam) return
        buildingExam = true
        val requestedScope = when (selectedSpecialty) {
            "الباطنة والجراحة" -> ExamScope.INTERNAL_AND_SURGERY
            "الأطفال والنسائية" -> ExamScope.PEDS_AND_OBGYN
            else -> ExamScope.ALL
        }
        // 1.2.71 B-1: the pool is built on
        // IO; the exam starts when it is
        // ready (the button shows the
        // loading state meanwhile).
        scope.launch {
            val built = kotlinx.coroutines.withContext(
                kotlinx.coroutines.Dispatchers.IO
            ) {
                buildExamQuestions(context, requestedScope)
            }
            activeQuestions = built
            answers = emptyMap()
            ruledOut = emptyMap()
            flaggedQuestions = emptySet()
            currentIndex = 0
            buildingExam = false
            mode = "RUNNING"
            // بوابة الأدوات (1.2.54): بدء امتحان
            // محاكاة مولّد = استخدام واحد للأداة.
            sy.medpro.watani.data.ToolUsageStore.recordUse(context, "exam_simulator")
        }
    }

    /** Records the finished sitting: vault attempts for every
     * answered question + mistakes-bank entries for the wrong
     * ones (the REPORT effect's body, verbatim). */
    fun recordReport() {
        OfflineStudyVault.ensureInitialized(context)
        activeQuestions.forEachIndexed { idx, q ->
            val userAns = answers[idx]
            val isSample = q.id?.startsWith("SAMPLE") == true
            // 1.2.71 B-4: an UNANSWERED question used to be
            // recorded in the study vault as a WRONG attempt
            // (userAns null graded false with an empty
            // selection), polluting the student's statistics.
            // Only real attempts are recorded now — the same
            // guard the mistakes-bank call below always had.
            if (userAns != null) {
                OfflineStudyVault.recordQuestionAttempt(context, QuestionAttempt(
                    subjectTitle = q.specialty,
                    questionId = "sim_${q.id ?: "sample"}_$idx",
                    questionText = q.stem,
                    selectedOptionText = q.options.getOrNull(userAns) ?: "",
                    correctOptionText = q.options.getOrNull(q.correctIndex) ?: "",
                    explanation = q.explanation,
                    isCorrect = userAns == q.correctIndex
                ))
            }
            // بنك أخطائي (1.2.5): questions the student actually
            // answered wrong join the mistakes bank (unanswered
            // ones stay out — never attempted, nothing to review).
            // Real bank questions key on their bank id; the built-in
            // sample questions fall back to the stem-hash key.
            if (userAns != null && userAns != q.correctIndex) {
                MistakesBank.recordWrong(
                    context = context,
                    record = sy.medpro.watani.data.MistakeRecord(
                        bank = "simulator",
                        file = "",
                        questionId = if (isSample) null else q.id,
                        indexInFile = if (isSample) -1 else idx,
                        subject = q.specialty,
                        stem = q.stem,
                        options = q.options,
                        correctIndex = q.correctIndex,
                        explanation = q.explanation,
                        ltr = false
                    )
                )
            }
        }
    }
}
