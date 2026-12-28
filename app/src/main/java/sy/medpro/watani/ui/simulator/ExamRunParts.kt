package sy.medpro.watani.ui.simulator

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.SuccessGreen
import sy.medpro.watani.ui.theme.WarningAmber
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.lineColor
import sy.medpro.watani.ui.theme.successInk

@Composable
internal fun ExamRunningColumn(state: ExamSessionState, modifier: Modifier = Modifier) {
    val q = state.activeQuestions[state.currentIndex]
    Column(modifier = modifier) {
        ExamQuestionNavRow(state = state)
        Spacer(modifier = Modifier.height(12.dp))
        ExamQuestionCard(state = state, q = q)
        Spacer(modifier = Modifier.height(12.dp))
        ExamNavButtons(state = state)
    }
}

@Composable
internal fun ExamQuestionNavRow(state: ExamSessionState) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        itemsIndexed(state.activeQuestions) { idx, _ ->
            val isCurrent = idx == state.currentIndex
            val isAns = state.answers.containsKey(idx)
            val isFlag = state.flaggedQuestions.contains(idx)
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = when {
                    isCurrent -> MaroonPrimary
                    isFlag -> WarningAmber
                    isAns -> successInk().copy(alpha = 0.2f)
                    else -> MaterialTheme.colorScheme.surface
                },
                border = BorderStroke(1.dp, lineColor()),
                modifier = Modifier
                    .size(38.dp)
                    .clickable { state.currentIndex = idx }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(text = sy.medpro.watani.data.tr("${idx + 1}"),
                        fontWeight = FontWeight.Bold,
                        color = if (isCurrent || isFlag) Color.White else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

/**
 * The question inside the sitting (1.2.93, owner's order):
 * the SAME normal question card the student sees everywhere
 * else ([sy.medpro.watani.ui.quiz.QuestionCard]) — no parallel
 * exam-only question UI. The solution stays hidden for the
 * whole sitting (solutionHidden) and the answer may be changed
 * before submitting (allowChangeAnswer); the flag chip and the
 * question navigator are session chrome around the card.
 */
@Composable
@Suppress("LongMethod") // flag row + the normal card, one unit
internal fun androidx.compose.foundation.layout.ColumnScope.ExamQuestionCard(state: ExamSessionState, q: ExamPoolQuestion) {
    val selectedOpt = state.answers[state.currentIndex]
    val ruledOutSet = state.ruledOut[state.currentIndex] ?: emptySet()
    val isFlagged = state.flaggedQuestions.contains(state.currentIndex)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Session chrome only: the question's subject, as the
        // sitting always showed it; the card itself is normal.
        Surface(color = brandInk().copy(alpha = 0.12f), shape = RoundedCornerShape(6.dp)) {
            Text(
                q.specialty,
                color = brandInk(),
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
        AssistChip(
            onClick = {
                state.flaggedQuestions =
                    if (isFlagged) state.flaggedQuestions - state.currentIndex
                    else state.flaggedQuestions + state.currentIndex
            },
            label = { Text(sy.medpro.watani.data.tr(if (isFlagged) "مُعلّم للمراجعة ★" else "تعليم السؤال"), fontSize = 11.sp) }
        )
    }
    Spacer(modifier = Modifier.height(8.dp))
    LazyColumn(
        modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
    ) {
        item {
            sy.medpro.watani.ui.quiz.QuestionCard(
                questionNumber = state.currentIndex + 1,
                question = examPoolQuestionDto(q),
                options = q.options,
                selectedOption = selectedOpt,
                correctIndices = listOf(q.correctIndex),
                isAnswered = selectedOpt != null,
                ruledOutIndices = ruledOutSet,
                subjectLabel = q.specialty,
                solutionHidden = true,
                allowChangeAnswer = true,
                onToggleRuleOut = { optIdx ->
                    val nextSet = if (ruledOutSet.contains(optIdx)) {
                        ruledOutSet - optIdx
                    } else {
                        ruledOutSet + optIdx
                    }
                    state.ruledOut = state.ruledOut.toMutableMap().apply {
                        put(state.currentIndex, nextSet)
                    }
                },
                onOptionSelected = { optIdx ->
                    state.answers = state.answers.toMutableMap().apply {
                        put(state.currentIndex, optIdx)
                    }
                }
            )
        }
    }
}

/** The pool question as the normal card's DTO — stem, options
 * and explanation verbatim; nothing is reworded for the exam. */
internal fun examPoolQuestionDto(q: ExamPoolQuestion): sy.medpro.watani.data.QuestionDto =
    sy.medpro.watani.data.QuestionDto(
        id = q.id,
        text = q.stem,
        options = q.options,
        optionLabels = null,
        correct = q.correctIndex,
        correctIndices = null,
        explanation = q.explanation.ifBlank { null },
        years = null,
        source = null,
        session = null,
        topics = null,
        free = null
    )

@Composable
internal fun ExamNavButtons(state: ExamSessionState) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        OutlinedButton(border = BorderStroke(1.dp, brandInk()), shape = MaterialTheme.shapes.medium,
            onClick = { if (state.currentIndex > 0) state.currentIndex-- },
            enabled = state.currentIndex > 0,
            modifier = Modifier.weight(1f)
        ) {
            Text(sy.medpro.watani.data.tr("السؤال السابق"))
        }
        if (state.currentIndex < state.activeQuestions.lastIndex) {
            Button(shape = MaterialTheme.shapes.medium,
                onClick = { state.currentIndex++ },
                colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                modifier = Modifier.weight(1f)
            ) {
                Text(sy.medpro.watani.data.tr("السؤال التالي"))
            }
        } else {
            Button(shape = MaterialTheme.shapes.medium,
                onClick = { state.mode = "REPORT" },
                colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
                modifier = Modifier.weight(1f)
            ) {
                Text(sy.medpro.watani.data.tr("إنهاء والتصحيح"))
            }
        }
    }
}
