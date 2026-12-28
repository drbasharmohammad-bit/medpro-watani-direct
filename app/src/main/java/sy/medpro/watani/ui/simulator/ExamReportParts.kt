package sy.medpro.watani.ui.simulator

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.explanation.ExplanationUiState
import sy.medpro.watani.ui.explanation.GatedExplanationSection
import sy.medpro.watani.ui.explanation.normalizeExplanationKey
import sy.medpro.watani.ui.explanation.rememberExplanationState
import sy.medpro.watani.ui.theme.GirlCelebrationPetals
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.MaroonDeep
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.errorInk
import sy.medpro.watani.ui.theme.successInk
import sy.medpro.watani.ui.theme.systemReduceMotion
import sy.medpro.watani.ui.theme.wataniGirlTheme

@Composable
internal fun ExamReportColumn(state: ExamSessionState, padding: PaddingValues) {
    val correctCount = state.activeQuestions.indices.count { idx ->
        state.answers[idx] == state.activeQuestions[idx].correctIndex
    }
    val percent = if (state.activeQuestions.isEmpty()) 0 else (correctCount * PERCENT_FACTOR) / state.activeQuestions.size
    // 1.2.78: per-block scores — the real pass rule is 60% in
    // EACH block, so the report grades every block the sitting
    // actually contained (a block with no questions is omitted).
    val blockStats = listOf(1, 2).mapNotNull { block ->
        val indices = state.activeQuestions.indices.filter { idx ->
            ExamPoolBuilder.blockOfSubject(state.activeQuestions[idx].specialty) == block
        }
        if (indices.isEmpty()) null else {
            val correct = indices.count { idx ->
                state.answers[idx] == state.activeQuestions[idx].correctIndex
            }
            ExamBlockStat(
                block = block,
                correct = correct,
                total = indices.size,
                percent = ExamPoolBuilder.blockPercent(correct, indices.size),
                passed = ExamPoolBuilder.isPass(correct, indices.size)
            )
        }
    }
    val overallPassed = blockStats.isNotEmpty() && blockStats.all { it.passed }

    // 1.2.67 Girl celebration: the report is a RESULT
    // surface (the session is finished) — in Girl mode
    // one bounded burst of petals marks the completion.
    // It never appears during solving (RUNNING branch).
    Box(modifier = Modifier.fillMaxSize()) {
        ExamReportList(
            state = state,
            padding = padding,
            correctCount = correctCount,
            percent = percent,
            blockStats = blockStats,
            overallPassed = overallPassed
        )
        if (wataniGirlTheme()) {
            GirlCelebrationPetals(
                trigger = !systemReduceMotion(LocalContext.current),
                modifier = Modifier.matchParentSize()
            )
        }
    }
}

/** One block's result in the report (1.2.78). */
internal data class ExamBlockStat(
    val block: Int,
    val correct: Int,
    val total: Int,
    val percent: Int,
    val passed: Boolean
)

@Suppress("LongParameterList")
@Composable
internal fun ExamReportList(
    state: ExamSessionState,
    padding: PaddingValues,
    correctCount: Int,
    percent: Int,
    blockStats: List<ExamBlockStat>,
    overallPassed: Boolean
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding)
            .background(MaterialTheme.colorScheme.background)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            ExamReportSummaryCard(
                correctCount = correctCount,
                totalCount = state.activeQuestions.size,
                percent = percent,
                blockStats = blockStats,
                overallPassed = overallPassed,
                isSampleExam = state.isSampleExam,
                servedShort = state.activeQuestions.size < state.examTarget,
                examTarget = state.examTarget
            )
        }

        // 1.2.71 B-5: keyed items + saveable open state —
        // the report's explanation used to collapse when
        // its card scrolled off and back (the same
        // keyless-remember defect as the quiz cards).
        itemsIndexed(
            state.activeQuestions,
            key = { idx, q -> q.id ?: "exam-$idx" }
        ) { idx, q ->
            ExamReportQuestionCard(idx = idx, q = q, userAns = state.answers[idx])
        }

        item {
            ExamNewSessionButton(onClick = { state.mode = "SETUP" })
        }
    }
}

@Suppress("LongParameterList")
@Composable
internal fun ExamReportSummaryCard(
    correctCount: Int,
    totalCount: Int,
    percent: Int,
    blockStats: List<ExamBlockStat>,
    overallPassed: Boolean,
    isSampleExam: Boolean,
    servedShort: Boolean,
    examTarget: Int
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaroonDeep),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(sy.medpro.watani.data.tr("تقرير نتيجة المحاكاة"), color = GoldAccent, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Spacer(modifier = Modifier.height(8.dp))
            Text(sy.medpro.watani.data.tr("$percent%"), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 38.sp)
            Text(sy.medpro.watani.data.tr("الإجابات الصحيحة: $correctCount من $totalCount"),
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 14.sp
            )
            // 1.2.78: the real verdict — 60% in EACH block.
            // Shown only when the sitting's questions map to
            // real blocks (the sample fallback has no blocks).
            if (blockStats.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(sy.medpro.watani.data.tr(if (overallPassed) "ناجح ✓ — تجاوزت 60% في كل كتلة" else "راسب ✗ — إحدى الكتل دون 60%"),
                    color = if (overallPassed) Color.White else GoldAccent,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
                Spacer(modifier = Modifier.height(6.dp))
                blockStats.forEach { stat ->
                    val blockLabel = if (stat.block == 1) "الأولى" else "الثانية"
                    val resultLabel = if (stat.passed) "ناجح ✓" else "راسب ✗"
                    Text(sy.medpro.watani.data.tr("الكتلة $blockLabel: ${stat.correct} من ${stat.total} (${stat.percent}%) — $resultLabel"),
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 13.sp
                    )
                }
            }
            if (isSampleExam) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(sy.medpro.watani.data.tr("هذه أسئلة عينة فقط — نزّل البنوك لتحصل على امتحان حقيقي كامل."),
                    color = GoldAccent,
                    fontSize = 12.sp
                )
            } else if (servedShort) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(sy.medpro.watani.data.tr("الامتحان غير مكتمل: $totalCount من $examTarget سؤالاً — نزّل باقي البنوك."),
                    color = GoldAccent,
                    fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
internal fun ExamReportQuestionCard(idx: Int, q: ExamPoolQuestion, userAns: Int?) {
    val isCorrect = userAns == q.correctIndex
    // Unified explanation rule (Nov 2026): the embedded
    // explanation is already rendered above — the layer
    // lookup runs only when it is blank.
    // «إظهار الشرح» (build 1.2.3): the embedded
    // explanation in the review list is gated by
    // the same button as everywhere else.
    var simShowExplanation by androidx.compose.runtime.saveable.rememberSaveable(
        q.id ?: idx.toString()
    ) { mutableStateOf(false) }
    // 1.2.93 (owner's phone: «تعذر تحميل الشرح» in the
    // report): the layer lookup runs ONLY when the student
    // taps «إظهار الشرح» on THIS card. Before, every visible
    // report card with a blank embedded explanation fetched
    // its shard at once — a burst of competing downloads that
    // timed out and painted failures the student never asked
    // for.
    val simExplanationState = rememberExplanationState(
        normalizeExplanationKey(q.id),
        enabled = q.explanation.isBlank() && simShowExplanation
    )
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, if (isCorrect) successInk() else errorInk()),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(sy.medpro.watani.data.tr("سؤال ${idx + 1} (${q.specialty}) — ${if (isCorrect) "إجابة صحيحة ✓" else "إجابة خاطئة ✗"}"),
                fontWeight = FontWeight.Bold,
                color = if (isCorrect) successInk() else errorInk(),
                fontSize = 13.sp
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(sy.medpro.watani.data.tr("الجواب المعتمد: ${q.options[q.correctIndex]}"), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            if (q.explanation.isNotBlank()) {
                ExamEmbeddedExplanation(
                    explanation = q.explanation,
                    showExplanation = simShowExplanation,
                    onShow = { simShowExplanation = true }
                )
            } else if (!simShowExplanation) {
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedButton(
                    onClick = { simShowExplanation = true },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, brandInk()),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = brandInk()
                    )
                ) {
                    Text(sy.medpro.watani.data.tr("إظهار الشرح"),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        ExamExplanationLayer(state = simExplanationState)
    }
}

@Composable
internal fun ExamEmbeddedExplanation(explanation: String, showExplanation: Boolean, onShow: () -> Unit) {
    Spacer(modifier = Modifier.height(6.dp))
    if (!showExplanation) {
        OutlinedButton(
            onClick = onShow,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, brandInk()),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = brandInk())
        ) {
            Text(sy.medpro.watani.data.tr("إظهار الشرح"), fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
    } else {
        Text(explanation, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f))
    }
}

@Composable
internal fun ExamExplanationLayer(state: ExplanationUiState) {
    when (val ex = state) {
        is ExplanationUiState.Present -> GatedExplanationSection(content = ex.content, modifier = Modifier.padding(horizontal = 14.dp))
        ExplanationUiState.Loading -> Box(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.dp,
                color = brandInk()
            )
        }
        is ExplanationUiState.Failed -> Column(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(sy.medpro.watani.data.tr("تعذر تحميل الشرح — تحقق من الاتصال وحاول مجددًا."),
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.error
            )
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedButton(border = BorderStroke(1.dp, brandInk()), shape = MaterialTheme.shapes.medium, onClick = ex.retry) {
                Text(sy.medpro.watani.data.tr("إعادة تحميل الشرح"), fontSize = 13.sp)
            }
        }
        ExplanationUiState.Absent, ExplanationUiState.Idle -> Unit
    }
}

@Composable
internal fun ExamNewSessionButton(onClick: () -> Unit) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
        modifier = Modifier.fillMaxWidth().height(50.dp),
        shape = MaterialTheme.shapes.medium) {
        Text(sy.medpro.watani.data.tr("بدء جلسة محاكاة جديدة"))
    }
}
