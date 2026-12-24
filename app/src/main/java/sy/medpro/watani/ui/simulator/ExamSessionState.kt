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

/** The question source of a generated sitting: exactly four
 * (owner's order, 1.2.104) — «وطني» the national bank,
 * «بورد هامة» and «دمشق هامة» the bundled important packs
 * (block-2 subjects), «داعمة جديدة» the supporting pack. A past
 * session ignores this — it always serves its own real
 * questions. */
enum class ExamSource { NATIONAL, BOARD, DAMASCUS, SUPPORTING }

/**
 * The session state of [ExamSimulatorScreen], held in one
 * remembered object (the DosingLoadState pattern): setup choices,
 * the live run and the report inputs live here; starting the exam
 * and recording its report are its operations.
 */
internal class ExamSessionState(private val context: Context) {
    var mode by mutableStateOf("SETUP") // SETUP, RUNNING, REPORT
    var examKind by mutableStateOf(ExamKind.BLOCK_1)
    var examSource by mutableStateOf(ExamSource.NATIONAL)
    // 1.2.93 (owner's order — a varied simulator): the student
    // picks the subject (null = all subjects of the chosen
    // kind), the question type (examSource above) and the time
    // (null = the real exam duration) before starting.
    var selectedSubject by mutableStateOf<String?>(null)
    var selectedMinutes by mutableStateOf<Int?>(null)
    /** Usable supporting questions on device; 0 until the pack
     * download lands (the setup banner shows progress/retry). */
    var supportingCount by mutableStateOf(0)
    val supportingReady: Boolean get() = supportingCount > 0
    /** Bundled important-pack counts (1.2.104); 0 until loaded
     * from assets on setup entry — no download involved. */
    var boardCount by mutableStateOf(0)
    var damascusCount by mutableStateOf(0)
    /** Subjects actually present in each bundled pack, for the
     * subject picker (a block-1 subject has no questions there). */
    var boardSubjects by mutableStateOf(listOf<String>())
    var damascusSubjects by mutableStateOf(listOf<String>())

    /** True when the chosen source can serve a sitting now. */
    val sourceReady: Boolean
        get() = when (examSource) {
            ExamSource.NATIONAL -> true
            ExamSource.BOARD -> boardCount > 0
            ExamSource.DAMASCUS -> damascusCount > 0
            ExamSource.SUPPORTING -> supportingReady
        }

    /** The subject picker's choices for the chosen source. */
    fun subjectChoices(): List<String> = when (examSource) {
        ExamSource.BOARD -> boardSubjects
        ExamSource.DAMASCUS -> damascusSubjects
        else -> sy.medpro.watani.data.OFFICIAL_SUBJECT_ORDER
    }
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
    /** Explicit start failure (timeout) shown in setup — the
     * button never stays on «جارٍ تجهيز الأسئلة» forever. */
    var startError by mutableStateOf<String?>(null)

    /** The real duration of the chosen kind, in minutes. */
    fun kindMinutes(): Int = when (examKind) {
        ExamKind.BLOCK_1, ExamKind.BLOCK_2 -> ExamPoolBuilder.BLOCK_MINUTES
        ExamKind.FULL_EXAM -> ExamPoolBuilder.FULL_EXAM_MINUTES
        ExamKind.PAST_SESSION ->
            if (pastSessionBlock == 0) ExamPoolBuilder.FULL_EXAM_MINUTES
            else ExamPoolBuilder.BLOCK_MINUTES
    }

    /** The sitting's minutes: the student's pick, else real. */
    fun sittingMinutes(): Int = selectedMinutes ?: kindMinutes()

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

    /** Checks the supporting pack on device; when the student
     * picks a supporting/mixed source and the pack is absent, its
     * first download starts (PackDownloadManager — progress and
     * retry live in the setup banner, exactly like the ECG strip
     * pack). When present, a silent refresh picks up a republish. */
    fun loadSupporting(scope: CoroutineScope) {
        scope.launch {
            // Bundled important packs (1.2.104): counts + subject
            // lists from assets, process-cached after first load.
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                val board = sy.medpro.watani.data.ImportantPacks.board(context)
                val damascus = sy.medpro.watani.data.ImportantPacks.damascus(context)
                boardCount = board.size
                damascusCount = damascus.size
                boardSubjects =
                    sy.medpro.watani.data.importantSubjects(board).map { it.first }
                damascusSubjects =
                    sy.medpro.watani.data.importantSubjects(damascus).map { it.first }
            }
            val repo = sy.medpro.watani.data.WataniRepository(context)
            val cached = repo.getParallelEnvelope()
            supportingCount = cached?.usableQuestions()?.size ?: 0
            if (cached != null) {
                if (repo.refreshSectionIfStale(
                        sy.medpro.watani.data.ParallelEnvelope.PACK_PATH
                    )
                ) {
                    supportingCount =
                        repo.getParallelEnvelope()?.usableQuestions()?.size ?: supportingCount
                }
            } else if (examSource == ExamSource.SUPPORTING) {
                sy.medpro.watani.data.PackDownloadManager.startDownload(
                    context, sy.medpro.watani.data.ParallelEnvelope.PACK_PATH
                )
            }
        }
    }

    fun chooseSource(source: ExamSource, scope: CoroutineScope) {
        examSource = source
        // «بورد هامة» / «دمشق هامة» hold block-2 subjects only:
        // the sitting becomes block 2, and a subject the pack
        // does not hold is cleared instead of serving samples.
        if (source == ExamSource.BOARD || source == ExamSource.DAMASCUS) {
            if (examKind == ExamKind.BLOCK_1 || examKind == ExamKind.FULL_EXAM) {
                examKind = ExamKind.BLOCK_2
            }
            if (selectedSubject != null && selectedSubject !in subjectChoices()) {
                selectedSubject = null
            }
        }
        if (!sourceReady) loadSupporting(scope)
    }

    fun startExam(scope: CoroutineScope) {
        // A pack sitting waits for its pack: starting on a
        // silently national-only pool would mislabel the exam.
        val blocked = buildingExam ||
            (examKind == ExamKind.PAST_SESSION && selectedSession == null) ||
            (examKind != ExamKind.PAST_SESSION &&
                examSource != ExamSource.NATIONAL && !sourceReady)
        if (blocked) return
        // «بورد هامة» / «دمشق هامة» are block-2 packs: a block-1
        // sitting from them would serve the built-in samples
        // under a real label, so it is refused with the reason.
        if (sourceKindMismatch(examSource, examKind)) {
            startError = "أسئلة هذا المصدر من مواد الكتلة الثانية — اختر الكتلة الثانية للبدء."
            return
        }
        buildingExam = true
        startError = null
        val kind = examKind
        val source = examSource
        val subject = if (kind == ExamKind.PAST_SESSION) null else selectedSubject
        val session = selectedSession
        val sessionBlock = if (pastSessionBlock == 0) null else pastSessionBlock
        // 1.2.71 B-1: the pool is built on
        // IO; the exam starts when it is
        // ready (the button shows the
        // loading state meanwhile).
        scope.launch {
            // Explicit ceiling (1.2.93): from the candidates
            // cache this is sub-second; if a cold parse ever
            // hangs, the student gets a clear retry instead of
            // a stuck «جارٍ تجهيز الأسئلة» button.
            val built = kotlinx.coroutines.withTimeoutOrNull(
                START_TIMEOUT_MS
            ) {
                kotlinx.coroutines.withContext(
                    kotlinx.coroutines.Dispatchers.IO
                ) {
                    buildSitting(kind, session, sessionBlock, source, subject)
                }
            }
            if (built == null) {
                buildingExam = false
                startError = "تأخر تجهيز الأسئلة — حاول البدء مجددًا، " +
                    "وإن تكرر فأعد فتح المحاكاة."
                return@launch
            }
            activeQuestions = built
            answers = emptyMap()
            ruledOut = emptyMap()
            flaggedQuestions = emptySet()
            currentIndex = 0
            buildingExam = false
            timerMinutes = sittingMinutes()
            // A single-subject sitting serves what that subject
            // holds — its target is the served count, never a
            // false «incomplete exam» against the full 120/240.
            examTarget = if (subject != null &&
                built.firstOrNull()?.id?.startsWith("SAMPLE") != true
            ) {
                built.size
            } else {
                kindTarget()
            }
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
    private suspend fun buildSitting(
        kind: ExamKind,
        session: String?,
        sessionBlock: Int?,
        source: ExamSource,
        subject: String?
    ): List<ExamPoolQuestion> {
        val candidates = if (kind == ExamKind.PAST_SESSION) {
            emptyList()
        } else {
            candidatesForSource(context, source)
        }
        if (subject != null) {
            // One subject only (1.2.93): the deduped usable pool
            // of that subject alone, up to the kind's real size.
            val wanted = ExamPoolBuilder.normalizeSubjectName(subject)
            val pool = ExamPoolBuilder.buildPool(
                candidates.filter {
                    ExamPoolBuilder.normalizeSubjectName(it.specialty) == wanted
                },
                ExamScope.FULL_EXAM
            )
            return if (pool.isEmpty()) {
                ExamPoolBuilder.fallbackExam(kotlin.random.Random.Default)
            } else {
                ExamPoolBuilder.takeExam(
                    pool, kindTarget(), kotlin.random.Random.Default
                )
            }
        }
        return when (kind) {
            ExamKind.BLOCK_1 -> buildExamQuestions(
                candidates, ExamScope.BLOCK_1, ExamPoolBuilder.BLOCK_QUESTIONS
            )
            ExamKind.BLOCK_2 -> buildExamQuestions(
                candidates, ExamScope.BLOCK_2, ExamPoolBuilder.BLOCK_QUESTIONS
            )
            ExamKind.FULL_EXAM -> buildFullExamQuestions(candidates)
            ExamKind.PAST_SESSION -> {
                val served = session?.let { buildSessionExam(context, it, sessionBlock) }
                    ?: emptyList()
                if (served.isNotEmpty()) served
                else ExamPoolBuilder.fallbackExam(kotlin.random.Random.Default)
            }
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

/** Ceiling for building one sitting (1.2.93). */
private const val START_TIMEOUT_MS = 30_000L

/** «بورد هامة» / «دمشق هامة» serve block 2 only. */
private fun sourceKindMismatch(source: ExamSource, kind: ExamKind): Boolean =
    (source == ExamSource.BOARD || source == ExamSource.DAMASCUS) &&
        kind != ExamKind.BLOCK_2 && kind != ExamKind.PAST_SESSION
