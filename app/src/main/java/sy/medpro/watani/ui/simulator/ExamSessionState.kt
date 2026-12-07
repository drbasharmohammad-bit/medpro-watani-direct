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
 * The real exam kinds (1.2.78 — see the format note in
 * [ExamPoolBuilder]): one block (120 questions, 2 hours), the
 * full exam (240 questions, 4 hours), or a replay of one
 * downloaded past session (240 in its real order, or one of
 * its blocks alone).
 */
enum class ExamKind { BLOCK_1, BLOCK_2, FULL_EXAM, PAST_SESSION }

/**
 * The session state of [ExamSimulatorScreen], held in one
 * remembered object (the DosingLoadState pattern): setup choices,
 * the live run and the report inputs live here; starting the exam
 * and recording its report are its operations.
 */
internal class ExamSessionState(private val context: Context) {
    var mode by mutableStateOf("SETUP") // SETUP, RUNNING, REPORT
    var examKind by mutableStateOf(ExamKind.BLOCK_1)
    // PAST_SESSION only: the chosen downloaded session, and
    // which part of it to sit (0 = the whole session, 1 / 2 =
    // one block alone).
    var selectedSession by mutableStateOf<String?>(null)
    var pastSessionBlock by mutableStateOf(0)
    var downloadedSessions by mutableStateOf(listOf<DownloadedSession>())
    var sessionsLoading by mutableStateOf(false)
    var timerMinutes by mutableStateOf(ExamPoolBuilder.BLOCK_MINUTES)
    var remainingSeconds by mutableStateOf(ExamPoolBuilder.BLOCK_MINUTES * SECONDS_PER_MINUTE)
    var currentIndex by mutableStateOf(0)
    var answers by mutableStateOf(mapOf<Int, Int>())
    var ruledOut by mutableStateOf(mapOf<Int, Set<Int>>())
    var flaggedQuestions by mutableStateOf(setOf<Int>())
    var showLabModal by mutableStateOf(false)
    var activeQuestions by mutableStateOf(ExamPoolBuilder.sampleQuestions())
    /** The real target of the sitting just started (120 for one
     * block, 240 for the full exam): the report tells the student
     * when the served exam fell short of it (banks missing). */
    var examTarget by mutableStateOf(ExamPoolBuilder.BLOCK_QUESTIONS)
    /** True only when nothing was downloaded and the five
     * built-in samples were served: the report labels the
     * sitting a sample, never a real exam. */
    var isSampleExam by mutableStateOf(false)
    // 1.2.71 B-1: the pool build moved off the main thread; while
    // it runs the Start button shows its loading state instead of
    // freezing on the tap.
    var buildingExam by mutableStateOf(false)

    /** The real duration of the chosen kind, in minutes. */
    fun kindMinutes(): Int = when (examKind) {
        ExamKind.BLOCK_1, ExamKind.BLOCK_2 -> ExamPoolBuilder.BLOCK_MINUTES
        ExamKind.FULL_EXAM -> ExamPoolBuilder.FULL_EXAM_MINUTES
        ExamKind.PAST_SESSION ->
            if (pastSessionBlock == 0) ExamPoolBuilder.FULL_EXAM_MINUTES
            else ExamPoolBuilder.BLOCK_MINUTES
    }

    /** The real question count of the chosen kind. */
    fun kindTarget(): Int = when (examKind) {
        ExamKind.BLOCK_1, ExamKind.BLOCK_2 -> ExamPoolBuilder.BLOCK_QUESTIONS
        ExamKind.FULL_EXAM -> ExamPoolBuilder.FULL_EXAM_QUESTIONS
        ExamKind.PAST_SESSION ->
            if (pastSessionBlock == 0) ExamPoolBuilder.FULL_EXAM_QUESTIONS
            else ExamPoolBuilder.BLOCK_QUESTIONS
    }

    /** Refreshes the replayable-session list off the main
     * thread (the setup screen calls this on entry). */
    fun loadSessions(scope: CoroutineScope) {
        scope.launch {
            sessionsLoading = true
            val loaded = kotlinx.coroutines.withContext(
                kotlinx.coroutines.Dispatchers.IO
            ) {
                listDownloadedSessions(context)
            }
            downloadedSessions = loaded
            if (selectedSession != null && loaded.none { it.name == selectedSession }) {
                selectedSession = null
            }
            sessionsLoading = false
        }
    }

    fun startExam(scope: CoroutineScope) {
        if (buildingExam) return
        if (examKind == ExamKind.PAST_SESSION && selectedSession == null) return
        buildingExam = true
        val kind = examKind
        val session = selectedSession
        val sessionBlock = if (pastSessionBlock == 0) null else pastSessionBlock
        // 1.2.71 B-1: the pool is built on
        // IO; the exam starts when it is
        // ready (the button shows the
        // loading state meanwhile).
        scope.launch {
            val built = kotlinx.coroutines.withContext(
                kotlinx.coroutines.Dispatchers.IO
            ) {
                buildSitting(kind, session, sessionBlock)
            }
            activeQuestions = built
            answers = emptyMap()
            ruledOut = emptyMap()
            flaggedQuestions = emptySet()
            currentIndex = 0
            buildingExam = false
            timerMinutes = kindMinutes()
            examTarget = kindTarget()
            isSampleExam = built.firstOrNull()?.id?.startsWith("SAMPLE") == true
            mode = "RUNNING"
            // بوابة الأدوات (1.2.54): بدء امتحان
            // محاكاة مولّد = استخدام واحد للأداة.
            sy.medpro.watani.data.ToolUsageStore.recordUse(context, "exam_simulator")
        }
    }

    /**
     * Builds one sitting in the real format (1.2.78, IO thread):
     * a past session serves its own questions in file order;
     * a block serves a random 120 from that block's subjects;
     * the full exam serves 120 block-1 + 120 block-2, so the
     * two real blocks keep their real weights instead of one
     * mixed 240 draw. When nothing is downloaded the five
     * built-in samples are served (the caller labels them).
     */
    private fun buildSitting(
        kind: ExamKind,
        session: String?,
        sessionBlock: Int?
    ): List<ExamPoolQuestion> {
        return when (kind) {
            ExamKind.PAST_SESSION -> {
                val name = session ?: return emptyList()
                val served = buildSessionExam(context, name, sessionBlock)
                if (served.isNotEmpty()) served
                else ExamPoolBuilder.fallbackExam(kotlin.random.Random.Default)
            }
            ExamKind.BLOCK_1 -> buildExamQuestions(
                context, ExamScope.BLOCK_1, ExamPoolBuilder.BLOCK_QUESTIONS
            )
            ExamKind.BLOCK_2 -> buildExamQuestions(
                context, ExamScope.BLOCK_2, ExamPoolBuilder.BLOCK_QUESTIONS
            )
            ExamKind.FULL_EXAM -> buildFullExamQuestions(context)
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
