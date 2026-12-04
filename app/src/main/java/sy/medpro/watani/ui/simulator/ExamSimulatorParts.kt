package sy.medpro.watani.ui.simulator

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import sy.medpro.watani.data.MistakesBank
import sy.medpro.watani.data.OfflineStudyVault
import sy.medpro.watani.data.QuestionAttempt
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.MaroonDeep
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.brandInk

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

/** The mode effects of [ExamSimulatorScreen]: the RUNNING
 * countdown (auto-submit at zero) and the REPORT recording. */
@Composable
internal fun ExamModeEffects(state: ExamSessionState) {
    LaunchedEffect(state.mode) {
        if (state.mode == "RUNNING") {
            state.remainingSeconds = state.timerMinutes * SECONDS_PER_MINUTE
            while (state.remainingSeconds > 0 && state.mode == "RUNNING") {
                delay(TICK_MILLIS)
                state.remainingSeconds--
            }
            if (state.remainingSeconds == 0 && state.mode == "RUNNING") {
                state.mode = "REPORT"
            }
        } else if (state.mode == "REPORT") {
            state.recordReport()
        }
    }
}

/** The scaffold body of [ExamSimulatorScreen]: the mode
 * dispatch (the top bar, with its timer line, stays in the
 * screen itself). */
@Composable
internal fun ExamModeContent(state: ExamSessionState, padding: PaddingValues) {
    when (state.mode) {
        "SETUP" -> ExamSetupColumn(
            state = state,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(MaterialTheme.colorScheme.background)
                .padding(20.dp)
        )
        "RUNNING" -> ExamRunningColumn(
            state = state,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(MaterialTheme.colorScheme.background)
                .padding(16.dp)
        )
        "REPORT" -> ExamReportColumn(state = state, padding = padding)
    }
}

@Composable
internal fun ExamSetupColumn(state: ExamSessionState, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        ExamSetupHero()
        ExamSetupCard(state = state)
    }
}

@Composable
internal fun ExamSetupHero() {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaroonDeep),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.WorkspacePremium, contentDescription = null, tint = GoldAccent, modifier = Modifier.size(36.dp))
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text("بيئة محاكاة الامتحان الطبي الموحد", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text(
                        "توقيت معياري • شطب الخيارات • القيم المخبرية • تقرير تحليلي",
                        color = Color.White.copy(alpha = 0.8f),
                        fontSize = 12.sp
                    )
                }
            }
        }
    }
}

@Composable
internal fun ExamSetupCard(state: ExamSessionState) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("تخصيص جلسة المحاكاة", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = brandInk())
            ExamSpecialtyChips(state = state)
            ExamTimerChips(state = state)
            Spacer(modifier = Modifier.height(8.dp))
            ExamStartButton(state = state, onStart = { state.startExam(scope) })
        }
    }
}

@Composable
internal fun ExamSpecialtyChips(state: ExamSessionState) {
    Text("نطاق الاختصاصات:", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    val specs = listOf("شامل - جميع الاختصاصات", "الباطنة والجراحة", "الأطفال والنسائية")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        specs.forEach { sp ->
            FilterChip(
                selected = state.selectedSpecialty == sp,
                onClick = { state.selectedSpecialty = sp },
                label = { Text(sp, fontSize = 11.sp) }
            )
        }
    }
}

@Composable
internal fun ExamTimerChips(state: ExamSessionState) {
    Text("الزمن المخصص للجلسة:", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf(TIMER_OPTION_MINUTES_SHORT, DEFAULT_TIMER_MINUTES, TIMER_OPTION_MINUTES_LONG).forEach { mins ->
            FilterChip(
                selected = state.timerMinutes == mins,
                onClick = { state.timerMinutes = mins },
                label = { Text("$mins دقيقة", fontSize = 12.sp) }
            )
        }
    }
}

@Composable
internal fun ExamStartButton(state: ExamSessionState, onStart: () -> Unit) {
    Button(
        onClick = onStart,
        enabled = !state.buildingExam,
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp),
        colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
        shape = MaterialTheme.shapes.medium) {
        if (state.buildingExam) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.dp,
                color = Color.White
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("جارٍ تجهيز الأسئلة…", fontSize = 16.sp, fontWeight = FontWeight.Bold)
        } else {
            Icon(Icons.Default.PlayArrow, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("بدء الامتحان التجريبي الآن", fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
    }
}
