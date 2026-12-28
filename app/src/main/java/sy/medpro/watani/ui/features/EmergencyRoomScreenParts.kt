@file:Suppress("MaxLineLength") // نصوص عربية طويلة

package sy.medpro.watani.ui.features

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.MaroonDeep
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.brandInk

internal fun erStartCase(state: ErScreenState, visibleCases: List<ErCase>, index: Int) {
    state.caseIndex = index
    state.nodeId = visibleCases[index].startNodeId
    state.caseScore = 0
    state.pendingFeedback = null
    state.pendingNextNode = null
    state.pendingOutcome = null
    state.caseEnded = false
}

// Back-navigation fix (1.2.22): back steps ONE level — shift
// report / open case → case list → exit — for both the system
// button and the scaffold's top-bar back; previously both left
// the whole section mid-case or mid-report.
internal fun erGoBack(state: ErScreenState, onBack: () -> Unit) {
    when {
        state.shiftDone -> {
            state.shiftDone = false
            state.caseIndex = -1
            state.nodeId = null
            state.caseEnded = false
        }
        state.caseIndex >= 0 -> {
            state.caseIndex = -1
            state.nodeId = null
            state.pendingFeedback = null
            state.pendingNextNode = null
            state.pendingOutcome = null
            state.caseEnded = false
        }
        else -> onBack()
    }
}

/** The shift-report branch's lazy items (batch 5.7 extraction,
 * verbatim). */
internal fun LazyListScope.erShiftReportItems(state: ErScreenState, visibleCount: Int) {
    item {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaroonDeep),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(sy.medpro.watani.data.tr("تقرير المناوبة"), color = GoldAccent, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Text(sy.medpro.watani.data.tr("مجموع نقاط المناوبة: ${state.totalScore}"), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(sy.medpro.watani.data.tr("الحالات المنجزة: ${state.caseScores.size} من $visibleCount"), color = Color.White, fontSize = 13.sp)
            }
        }
    }
    item { Text(sy.medpro.watani.data.tr("نتائج الحالات:"), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk()) }
    items(state.caseScores) { (title, score) ->
        Card(shape = RoundedCornerShape(12.dp)) {
            Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(sy.medpro.watani.data.tr(title), fontSize = 13.sp, modifier = Modifier.weight(1f))
                Text(sy.medpro.watani.data.tr("$score نقطة"), fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
        }
    }
    if (state.mistakes.isNotEmpty()) {
        item { Text(sy.medpro.watani.data.tr("مراجعة الأخطاء:"), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk()) }
        items(state.mistakes) { m ->
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer
                )
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(sy.medpro.watani.data.tr(m.caseTitle), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Text(sy.medpro.watani.data.tr("اخترت: ${m.actionLabel}"), fontSize = 12.sp)
                    Text(m.feedback, fontSize = 12.sp)
                }
            }
        }
    } else {
        item { Text(sy.medpro.watani.data.tr("بلا أخطاء — مناوبة نظيفة تمامًا."), fontSize = 13.sp, color = brandInk(), fontWeight = FontWeight.Bold) }
    }
    item {
        Button(shape = MaterialTheme.shapes.medium,
            onClick = {
                state.caseIndex = -1; state.totalScore = 0; state.caseScores = emptyList()
                state.mistakes = emptyList(); state.shiftDone = false
            },
            colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
            modifier = Modifier.fillMaxWidth()
        ) { Text(sy.medpro.watani.data.tr("إعادة المناوبة")) }
    }
}

/** The case-list branch's lazy items (batch 5.7 extraction,
 * verbatim). */
internal fun LazyListScope.erCaseListItems(
    state: ErScreenState,
    erCases: List<ErCase>,
    visibleCases: List<ErCase>,
    specialtyOrder: List<String>,
    onOpenNightShift: () -> Unit
) {
    item {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaroonDeep),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(sy.medpro.watani.data.tr("غرفة الطوارئ — مناوبة فردية أوفلاين"), color = GoldAccent, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text(sy.medpro.watani.data.tr("189 حالة طارئة مقسمة حسب الاختصاص. كل حالة: عرض وعلامات حيوية، ثم اختر إجراءً من " +
                        "3-4 إجراءات. العلامات تتغير فقط مع قرارك، والتغذية الراجعة تشرح لماذا الصح " +
                        "صحيح ولماذا الخطأ خطأ، مع مرجع إرشادي. بلا اتصال أثناء اللعب."),
                    color = Color.White,
                    fontSize = 13.sp
                )
            }
        }
    }
    item {
        OutlinedButton(
            onClick = onOpenNightShift,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth()
        ) { Text(sy.medpro.watani.data.tr("محاكاة المناوبة الليلية الإسعافية"), fontWeight = FontWeight.Bold) }
    }
    erSpecialtyFilterItem(state, erCases, specialtyOrder)
    itemsIndexed(visibleCases) { index, c ->
        Card(shape = RoundedCornerShape(12.dp)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(sy.medpro.watani.data.tr("${index + 1}. ${sy.medpro.watani.data.safeText(c.title)}"), fontWeight = FontWeight.Bold, fontSize = 14.sp, color = brandInk())
                Text(sy.medpro.watani.data.tr("الاختصاص: ${c.specialty}"), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                Text(sy.medpro.watani.data.safeText(c.presentation), fontSize = 12.sp)
                Button(shape = MaterialTheme.shapes.medium,
                    onClick = { erStartCase(state, visibleCases, index) },
                    colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary)
                ) { Text(sy.medpro.watani.data.tr("ابدأ هذه الحالة")) }
            }
        }
    }
    item {
        Button(shape = MaterialTheme.shapes.medium,
            onClick = { erStartCase(state, visibleCases, 0) },
            colors = ButtonDefaults.buttonColors(containerColor = GoldAccent),
            modifier = Modifier.fillMaxWidth()
        ) { Text(sy.medpro.watani.data.tr("ابدأ المناوبة كاملة (${visibleCases.size} حالة)"), color = Color.Black, fontWeight = FontWeight.Bold) }
    }
}

/** The case-list branch's specialty filter row (batch 5.7
 * detekt cure: extracted verbatim from [erCaseListItems]). */
internal fun LazyListScope.erSpecialtyFilterItem(
    state: ErScreenState,
    erCases: List<ErCase>,
    specialtyOrder: List<String>
) {
    item {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(specialtyOrder) { spec ->
                val count = if (spec == "الكل") erCases.size else erCases.count { it.specialty == spec }
                FilterChip(
                    selected = state.selectedSpecialty == spec,
                    onClick = { state.selectedSpecialty = spec },
                    label = { Text(sy.medpro.watani.data.tr("$spec ($count)"), fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaroonPrimary,
                        selectedLabelColor = Color.White
                    )
                )
            }
        }
    }
}

/** The active-case branch's single lazy item (batch 5.7
 * extraction, verbatim). */
internal fun LazyListScope.erActiveCaseItem(state: ErScreenState, visibleCases: List<ErCase>) {
    item { Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        val c = visibleCases[state.caseIndex]
        // Crash fix 1.2.75 (Bug 2): node() is nullable now — a
        // case whose file carries no nodes, or a stale node id,
        // renders this fallback instead of crashing the screen.
        val node = c.node(state.nodeId ?: c.startNodeId)
        if (node == null) {
            erMissingNodeFallback(state, visibleCases)
            return@Column
        }
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = brandInk().copy(alpha = 0.1f))
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(sy.medpro.watani.data.tr("الحالة ${state.caseIndex + 1} من ${visibleCases.size}: ${sy.medpro.watani.data.safeText(c.title)}"),
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = brandInk()
                )
                Text(sy.medpro.watani.data.safeText(c.presentation), fontSize = 13.sp)
                Text(sy.medpro.watani.data.tr("المرجع: ${sy.medpro.watani.data.safeText(c.guidelineRef)}"),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }
        }
        VitalsCard(node.vitals)
        Text(sy.medpro.watani.data.tr("نقاط هذه الحالة: ${state.caseScore} | مجموع المناوبة: ${state.totalScore}"), fontWeight = FontWeight.Bold, fontSize = 13.sp, color = brandInk())

        if (state.caseEnded) {
            ErCaseEndedBlock(state, visibleCases, c)
        } else if (state.pendingFeedback != null) {
            ErFeedbackBlock(state)
        } else {
            Text(sy.medpro.watani.data.safeText(node.text), fontWeight = FontWeight.Bold, fontSize = 14.sp)
            // `orEmpty()`: the same null-injection class as Bug 2 —
            // a null `actions` list from a bad case file renders no
            // actions instead of crashing; valid files are untouched.
            node.actions.orEmpty().forEach { action ->
                Button(shape = MaterialTheme.shapes.medium,
                    onClick = {
                        state.caseScore += action.points
                        state.totalScore += action.points
                        if (action.points < 0) {
                            state.mistakes = state.mistakes + ErMistake(c.title, action.label, action.feedback)
                        }
                        state.pendingFeedback = action
                        state.pendingNextNode = action.nextNodeId
                        state.pendingOutcome = action.endOutcome
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                    modifier = Modifier.fillMaxWidth()
                ) { Text(sy.medpro.watani.data.safeText(action.label), fontSize = 13.sp) }
            }
        }
    } }
}

/** Crash fix 1.2.75 (Bug 2): the safe fallback for a case whose
 * node cannot be found — the student is told the case is broken
 * and moves on (next case, or back to the list on the last one)
 * instead of the screen force-closing. */
@Composable
private fun erMissingNodeFallback(state: ErScreenState, visibleCases: List<ErCase>) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(sy.medpro.watani.data.tr("تعذّر تحميل هذه الحالة — محتواها غير مكتمل."), fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(sy.medpro.watani.data.tr("يمكنك المتابعة إلى الحالة التالية دون أن يتأثر تقدّمك."), fontSize = 13.sp)
        }
    }
    Button(shape = MaterialTheme.shapes.medium,
        onClick = {
            if (state.caseIndex + 1 < visibleCases.size) erStartCase(state, visibleCases, state.caseIndex + 1)
            else state.caseIndex = -1
        },
        colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
        modifier = Modifier.fillMaxWidth()
    ) { Text(sy.medpro.watani.data.tr(if (state.caseIndex + 1 < visibleCases.size) "الحالة التالية" else "العودة إلى قائمة الحالات")) }
}

/** The ended-case card + next button (batch 5.7 extraction,
 * verbatim). */
@Composable
private fun ErCaseEndedBlock(state: ErScreenState, visibleCases: List<ErCase>, c: ErCase) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaroonDeep)
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(sy.medpro.watani.data.safeText(state.pendingOutcome ?: c.endSummary), color = Color.White, fontSize = 13.sp)
            Text(sy.medpro.watani.data.safeText(c.endSummary), color = GoldAccent, fontSize = 12.sp)
            Text(sy.medpro.watani.data.tr("نقاط هذه الحالة: ${state.caseScore}"), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
    }
    Button(shape = MaterialTheme.shapes.medium,
        onClick = {
            state.caseScores = state.caseScores + (c.title to state.caseScore)
            if (state.caseIndex + 1 < visibleCases.size) erStartCase(state, visibleCases, state.caseIndex + 1) else state.shiftDone = true
        },
        colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
        modifier = Modifier.fillMaxWidth()
    ) { Text(sy.medpro.watani.data.tr(if (state.caseIndex + 1 < visibleCases.size) "الحالة التالية" else "تقرير المناوبة")) }
}

/** The action-feedback card + continue button (batch 5.7
 * extraction, verbatim). */
@Composable
private fun ErFeedbackBlock(state: ErScreenState) {
    val fb = state.pendingFeedback!!
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (fb.points >= 0) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer
        )
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(sy.medpro.watani.data.tr(if (fb.points >= 0) "إجراء صحيح (+${fb.points})" else "إجراء خاطئ (${fb.points})"),
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
            )
            Text(sy.medpro.watani.data.safeText(fb.feedback), fontSize = 13.sp)
        }
    }
    Button(shape = MaterialTheme.shapes.medium,
        onClick = {
            if (state.pendingNextNode == null) {
                state.caseEnded = true
            } else {
                state.nodeId = state.pendingNextNode
                state.pendingFeedback = null
                state.pendingNextNode = null
                state.pendingOutcome = null
            }
        },
        colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
        modifier = Modifier.fillMaxWidth()
    ) { Text(sy.medpro.watani.data.tr(if (state.pendingNextNode == null) "إنهاء الحالة" else "متابعة")) }
}
