package sy.medpro.watani.ui.simulator

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.StrikethroughS
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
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
                    Text(
                        text = "${idx + 1}",
                        fontWeight = FontWeight.Bold,
                        color = if (isCurrent || isFlag) Color.White else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
internal fun androidx.compose.foundation.layout.ColumnScope.ExamQuestionCard(state: ExamSessionState, q: ExamPoolQuestion) {
    val selectedOpt = state.answers[state.currentIndex]
    val ruledOutSet = state.ruledOut[state.currentIndex] ?: emptySet()
    val isFlagged = state.flaggedQuestions.contains(state.currentIndex)
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                ExamQuestionHeader(
                    q = q,
                    isFlagged = isFlagged,
                    onToggleFlag = {
                        state.flaggedQuestions =
                            if (isFlagged) state.flaggedQuestions - state.currentIndex
                            else state.flaggedQuestions + state.currentIndex
                    }
                )
            }

            itemsIndexed(q.options) { optIdx, optText ->
                ExamOptionSurface(
                    optText = optText,
                    isSel = selectedOpt == optIdx,
                    isRule = ruledOutSet.contains(optIdx),
                    onSelect = {
                        state.answers = state.answers.toMutableMap().apply { put(state.currentIndex, optIdx) }
                    },
                    onToggleRule = {
                        val isRule = ruledOutSet.contains(optIdx)
                        val nextSet = if (isRule) ruledOutSet - optIdx else ruledOutSet + optIdx
                        state.ruledOut = state.ruledOut.toMutableMap().apply { put(state.currentIndex, nextSet) }
                    }
                )
            }
        }
    }
}

@Composable
internal fun ExamQuestionHeader(q: ExamPoolQuestion, isFlagged: Boolean, onToggleFlag: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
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
            onClick = onToggleFlag,
            label = { Text(if (isFlagged) "مُعلّم للمراجعة ★" else "تعليم السؤال", fontSize = 11.sp) }
        )
    }
    Spacer(modifier = Modifier.height(8.dp))
    Text(q.stem, fontSize = 16.sp, lineHeight = 26.sp, fontWeight = FontWeight.Medium)
    Spacer(modifier = Modifier.height(8.dp))
}

@Composable
internal fun ExamOptionSurface(
    optText: String,
    isSel: Boolean,
    isRule: Boolean,
    onSelect: () -> Unit,
    onToggleRule: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (isSel) brandInk().copy(alpha = 0.12f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.5.dp, if (isSel) brandInk() else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (isRule) RULED_OUT_ALPHA else 1f)
            .clickable { onSelect() }
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(selected = isSel, onClick = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = optText,
                modifier = Modifier.weight(1f),
                fontSize = 14.sp,
                style = LocalTextStyle.current.copy(
                    textDecoration = if (isRule) TextDecoration.LineThrough else TextDecoration.None
                )
            )
            IconButton(
                onClick = onToggleRule,
                modifier = Modifier.size(30.dp)
            ) {
                Icon(
                    imageVector = if (isRule) Icons.Default.Undo else Icons.Default.StrikethroughS,
                    contentDescription = "شطب",
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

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
            Text("السؤال السابق")
        }
        if (state.currentIndex < state.activeQuestions.lastIndex) {
            Button(shape = MaterialTheme.shapes.medium,
                onClick = { state.currentIndex++ },
                colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                modifier = Modifier.weight(1f)
            ) {
                Text("السؤال التالي")
            }
        } else {
            Button(shape = MaterialTheme.shapes.medium,
                onClick = { state.mode = "REPORT" },
                colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
                modifier = Modifier.weight(1f)
            ) {
                Text("إنهاء والتصحيح")
            }
        }
    }
}
