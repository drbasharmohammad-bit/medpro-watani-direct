package sy.medpro.watani.ui.features

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.clinical.CalcInputSpec
import sy.medpro.watani.ui.clinical.CalcOutcome
import sy.medpro.watani.ui.clinical.CalcSpec
import sy.medpro.watani.ui.theme.brandInk

// Wave 5 cluster 5 batch 5.2: moved verbatim from
// NewClinicalFeaturesScreens.kt (same package) — the spec-block
// family split out for the host file's TooManyFunctions cure;
// behaviour unchanged.

// Display label for an input: the sex input is keyed "female" and is always
// shown as «الجنس», whatever label the spec itself carries.
// C11: range intent in one place — below the minimum or above the maximum.
internal fun isOutOfRange(number: Double, input: CalcInputSpec): Boolean =
    (input.min != null && number < input.min) || (input.max != null && number > input.max)

internal fun calcInputDisplayLabel(input: CalcInputSpec): String =
    if (input.key == "female") "الجنس" else input.labelAr

// Bounds are printed via Double.toString: no thousands separators and the
// same rendering the spec header above uses for min/max.
internal fun formatCalcBound(value: Double): String = value.toString()

@Composable
internal fun ScoreItemsList(
    def: sy.medpro.watani.ui.clinical.ClinicalScoreDef,
    values: SnapshotStateMap<String, String>,
    selections: Map<String, Int>
) {
    val stages = def.stages.orEmpty()
    val stageLabels = def.stageLabels.orEmpty()
    if (stages.isEmpty()) {
        def.items.forEach { item ->
            ScoreItemChips(item = item, allItems = def.items, values = values)
        }
    } else {
        stages.forEach { stage ->
            val stageItems = def.items.filter { it.stage == stage }
            if (stageItems.isNotEmpty()) {
                ScoreStageGroup(
                    stageItems = stageItems,
                    allItems = def.items,
                    stageLabel = stageLabels[stage] ?: stage,
                    values = values,
                    selections = selections
                )
            }
        }
        // Items without a stage (or with an unlisted stage) still render,
        // after the staged groups, so no item can silently disappear.
        val stagedKeys = stages.toSet()
        def.items.filter { it.stage == null || it.stage !in stagedKeys }.forEach { item ->
            ScoreItemChips(item = item, allItems = def.items, values = values)
        }
    }
}

// One stage group of ScoreItemsList: its label, its item chip
// rows and — once the stage is fully answered — its running
// total. Extracted verbatim so ScoreItemsList stays flat.
@Composable
internal fun ScoreStageGroup(
    stageItems: List<sy.medpro.watani.ui.clinical.ScoreItem>,
    allItems: List<sy.medpro.watani.ui.clinical.ScoreItem>,
    stageLabel: String,
    values: SnapshotStateMap<String, String>,
    selections: Map<String, Int>
) {
    Text(sy.medpro.watani.data.tr(stageLabel), fontWeight = FontWeight.Bold, fontSize = 14.sp, color = brandInk())
    stageItems.forEach { item ->
        ScoreItemChips(item = item, allItems = allItems, values = values)
    }
    if (scoreAnsweredUnits(stageItems, selections.keys) >= scoreRequiredUnits(stageItems)) {
        val stageTotal = stageItems.sumOf { stageItem ->
            selections[stageItem.key]?.let { idx -> stageItem.options.getOrNull(idx)?.points ?: 0 } ?: 0
        }
        Text(sy.medpro.watani.data.tr("مجموع $stageLabel حتى الآن: $stageTotal"),
            fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = brandInk()
        )
    }
}

@Composable
internal fun ScoreOutcomeSurface(
    outcome: CalcOutcome,
    answered: Int,
    required: Int,
    remaining: Int,
    partialHint: String?
) {
    // Live result: exactly one of the three surfaces is always visible —
    // nothing ever disappears silently. A Value (including the engine's
    // partial-stage Value for staged scores) goes on the result surface;
    // a Rejected whose cause is incompleteness — distinguished by the
    // answered-units comparison below, per the engine's completeness
    // rule (every plain item plus exactly one per exclusive group) —
    // goes on a neutral surface, never the red error surface; any other
    // Rejected goes on the error surface. The engine already appends
    // extraNote and any UN documentation to its Value text, so the UI
    // does not render them separately.
    if (outcome is CalcOutcome.Value) {
        Surface(color = brandInk().copy(alpha = 0.08f), shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
            Text(sy.medpro.watani.data.tr("النتيجة: ${outcome.text}"), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(12.dp))
        }
    } else if (outcome is CalcOutcome.Rejected && answered < required) {
        ScoreIncompleteSurface(
            outcome = outcome,
            remaining = remaining,
            required = required,
            partialHint = partialHint
        )
    } else if (outcome is CalcOutcome.Rejected) {
        Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
            Text(sy.medpro.watani.data.tr("لا يمكن الحساب: ${outcome.reason}"),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.padding(12.dp)
            )
        }
    }
}

@Composable
private fun ScoreIncompleteSurface(
    outcome: CalcOutcome.Rejected,
    remaining: Int,
    required: Int,
    partialHint: String?
) {
    Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(sy.medpro.watani.data.tr("لم يكتمل التقييم بعد — أكمل كل البنود لعرض الدرجة (بقي $remaining من $required)"),
                fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
            if (outcome.reason.contains("مرحلة لاحقة")) {
                // The engine's stage-order rejection is specific and
                // actionable; surface it instead of only the generic
                // incompleteness text above.
                Text(outcome.reason, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSecondaryContainer)
            }
            partialHint?.takeIf { it.isNotBlank() }?.let { hint ->
                Text(hint, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSecondaryContainer)
            }
        }
    }
}


/** CHA2DS2-VASc point total of [ChaCalculator]'s factors. */
internal class ChaComorbidities(
    val chf: Boolean,
    val htn: Boolean,
    val dm: Boolean,
    val stroke: Boolean,
    val vascular: Boolean
)

internal class ChaFactors(
    val comorbidities: ChaComorbidities,
    val female: Boolean,
    val ageGroup: Int
)

internal fun chaScore(factors: ChaFactors): Int =
    (if (factors.comorbidities.chf) 1 else 0) + (if (factors.comorbidities.htn) 1 else 0) +
        (if (factors.ageGroup == 2) 2 else 0) +
        (if (factors.comorbidities.dm) 1 else 0) + (if (factors.comorbidities.stroke) 2 else 0) +
        (if (factors.comorbidities.vascular) 1 else 0) +
        (if (factors.ageGroup == 1) 1 else 0) + (if (factors.female) 1 else 0)

/** CHA2DS2-VASc anticoagulation recommendation for [score]. */
internal fun chaRecommendation(female: Boolean, score: Int): String = when {
    !female && score == 0 -> "لا يُستطب مضاد التخثر."
    !female && score == 1 -> "يُنظر في مضاد التخثر الفموي حسب تفضيل المريض وخطر النزف."
    !female && score >= 2 -> "يُستطب مضاد التخثر الفموي (NOAC)."
    female && score <= 1 -> "لا يُستطب مضاد التخثر (نقطة الجنس وحدها لا تستدعي علاجًا)."
    female && score == 2 -> "يُنظر في مضاد التخثر الفموي حسب تفضيل المريض وخطر النزف."
    else -> "يُستطب مضاد التخثر الفموي (NOAC)."
}

// The outcome of validateCalcInputs (CalcNumericParts.kt):
// the first validation error in spec order, or null, and the
// values that parsed cleanly before it.
internal class CalcInputValidation(val error: String?, val parsed: Map<String, Double>)
