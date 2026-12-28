package sy.medpro.watani.ui.firstaid

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.FirstAidBranchingCaseDto
import sy.medpro.watani.data.FirstAidComparisonTableDto
import sy.medpro.watani.data.FirstAidInteractiveDto
import sy.medpro.watani.data.FirstAidOrderingDto
import sy.medpro.watani.ui.theme.NotoKufiFontFamily
import sy.medpro.watani.ui.theme.NotoSansArabicFontFamily

/**
 * Step-2 interactives player (merge phase 5): the three exercise
 * kinds of interactive.json — branching cases, ordering exercises and
 * comparison tables — rendered with the section design. Branching
 * options whose text was completed at packaging render in full (the
 * FA2-CARD-01 case: 3 text options at every step); a still-null text
 * is skipped rather than crashing (DTO contract).
 */
@Composable
fun FirstAidInteractivePlayer(
    interactive: FirstAidInteractiveDto,
    // 1.2.75: the unit hosting these exercises — branching
    // cases resume at their step, keyed by this unit. Null
    // (no host) keeps the old start-at-zero behaviour.
    unitId: String? = null,
    onClose: () -> Unit
) {
    val branching = interactive.branchingCases.orEmpty()
    val ordering = interactive.orderingExercises.orEmpty()
    val comparisons = interactive.comparisonTables.orEmpty()
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(faReadingBackground()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            FaScreenHeader(
                title = sy.medpro.watani.data.tr("التفاعليات"),
                subtitle = sy.medpro.watani.data.tr("حالات متفرعة وتمارين ترتيب وجداول مقارنة من نص الوحدة"),
                onBack = onClose
            )
        }
        branching.forEach { case ->
            item { FaBranchingCase(case, unitId) }
        }
        ordering.forEach { exercise ->
            item { FaOrderingExercise(exercise) }
        }
        comparisons.forEach { table ->
            item { FaComparisonTable(table) }
        }
        if (branching.isEmpty() && ordering.isEmpty() && comparisons.isEmpty()) {
            item {
                Text(sy.medpro.watani.data.tr("لا تفاعليات في هذه الوحدة."),
                    fontFamily = NotoSansArabicFontFamily, fontSize = 13.sp, color = faMuted()
                )
            }
        }
    }
}

/** Branching case: one step at a time; a wrong pick shows its own
 * feedback and lets the student retry, the correct pick shows the
 * step's feedback_correct and advances. */
@Composable
private fun FaBranchingCase(case: FirstAidBranchingCaseDto, unitId: String?) {
    val context = LocalContext.current
    val steps = case.steps.orEmpty()
    // 1.2.75: the case resumes at its step (keyed by unit + case
    // id); a finished case clears its saved step and starts over.
    val resumeKey = unitId?.let { "$it:${case.id}" }
    val savedStep = remember(resumeKey) {
        resumeKey?.let { FirstAidExerciseResume.branchingStep(context, it) } ?: 0
    }
    // Keyed on the resume key (unit + case), not the case id
    // alone: two units could carry a case of the same id, and
    // the step belongs to THIS unit's case.
    var stepIndex by remember(resumeKey) {
        mutableIntStateOf(savedStep.coerceIn(0, (steps.size - 1).coerceAtLeast(0)))
    }
    var picked by remember(resumeKey) { mutableStateOf<Int?>(null) }
    var done by remember(resumeKey) { mutableStateOf(false) }
    FaCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FaBranchingHeader(case)
            if (done || steps.isEmpty()) {
                Text(sy.medpro.watani.data.tr("أكملت الحالة — كل الخطوات صحيحة."),
                    fontFamily = NotoSansArabicFontFamily, fontWeight = FontWeight.Bold,
                    fontSize = 13.sp, color = faGreenText()
                )
            } else {
                FaBranchingStep(
                    ui = FaBranchingStepUi(steps[stepIndex], stepIndex, steps.size),
                    picked = picked,
                    onPick = { picked = it },
                    onAdvance = {
                        if (stepIndex < steps.lastIndex) {
                            val next = stepIndex + 1
                            stepIndex = next
                            picked = null
                            if (resumeKey != null) {
                                FirstAidExerciseResume.recordBranchingStep(context, resumeKey, next)
                            }
                        } else {
                            done = true
                            if (resumeKey != null) {
                                FirstAidExerciseResume.clearBranchingStep(context, resumeKey)
                            }
                        }
                    }
                )
            }
        }
    }
}

/** The branching case's header: its chip, title and setting. */
@Composable
private fun FaBranchingHeader(case: FirstAidBranchingCaseDto) {
    FaChip("حالة متفرعة", faGoldTint(), faGoldText())
    Text(
        case.title ?: "حالة سريرية",
        fontFamily = NotoKufiFontFamily, fontWeight = FontWeight.Bold,
        fontSize = 15.5.sp, color = faHeading()
    )
    if (!case.setting.isNullOrBlank()) {
        Text(
            case.setting, fontFamily = NotoSansArabicFontFamily,
            fontSize = 12.5.sp, lineHeight = 21.sp, color = faMuted()
        )
    }
}

/** Ordering exercise: tap shuffled steps in the right order, tap a
 * chosen step to remove it, then check against correct_order. */
@Composable
private fun FaOrderingExercise(exercise: FirstAidOrderingDto) {
    val shuffled = remember(exercise.id) { exercise.shuffledSteps.orEmpty() }
    val correct = exercise.correctOrder.orEmpty()
    var chosen by remember(exercise.id) { mutableStateOf<List<String>>(emptyList()) }
    var verdict by remember(exercise.id) { mutableStateOf<Boolean?>(null) }
    FaCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FaChip("تمرين ترتيب", faGoldTint(), faGoldText())
            Text(
                exercise.title ?: "رتّب الخطوات",
                fontFamily = NotoKufiFontFamily, fontWeight = FontWeight.Bold,
                fontSize = 15.5.sp, color = faHeading()
            )
            if (!exercise.instruction.isNullOrBlank()) {
                Text(
                    exercise.instruction, fontFamily = NotoSansArabicFontFamily,
                    fontSize = 12.5.sp, lineHeight = 21.sp, color = faMuted()
                )
            }
            if (chosen.isNotEmpty()) {
                FaOrderingChosen(chosen) { stepText ->
                    chosen = chosen - stepText
                    verdict = null
                }
            }
            val remaining = shuffled.filter { it !in chosen }
            if (remaining.isNotEmpty()) {
                FaOrderingRemaining(remaining) { stepText ->
                    chosen = chosen + stepText
                    verdict = null
                }
            }
            FaOrderingVerdict(
                verdict = verdict,
                canCheck = chosen.size == correct.size && correct.isNotEmpty(),
                onCheck = { verdict = chosen == correct }
            )
        }
    }
}

@Composable
internal fun Box2StepOption(text: String, onClick: () -> Unit) {
    Text(sy.medpro.watani.data.tr(text),
        fontFamily = NotoSansArabicFontFamily, fontSize = 13.sp, lineHeight = 21.sp,
        color = faInk(),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(faNeutralOptionBg())
            .border(1.5.dp, faLine(), RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 9.dp)
    )
}

/** Comparison table from interactive.json, rendered with the same
 * RTL table as the reference renderer. */
@Composable
private fun FaComparisonTable(table: FirstAidComparisonTableDto) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FaChip("جدول مقارنة", faGoldTint(), faGoldText())
            Text(
                table.title.orEmpty(),
                fontFamily = NotoKufiFontFamily, fontWeight = FontWeight.Bold,
                fontSize = 14.5.sp, color = faHeading()
            )
        }
        val header = table.columns.orEmpty().map { listOf(FaInlineSpan(it)) }
        val rows = table.rows.orEmpty().map { row ->
            row.cells.orEmpty().map { listOf(FaInlineSpan(it)) }
        }
        if (header.isNotEmpty()) {
            FaMdTable(header = header, rows = rows)
        }
        if (!table.note.isNullOrBlank()) {
            Text(
                table.note, fontFamily = NotoSansArabicFontFamily,
                fontSize = 11.5.sp, lineHeight = 18.sp, color = faMuted()
            )
        }
    }
}
