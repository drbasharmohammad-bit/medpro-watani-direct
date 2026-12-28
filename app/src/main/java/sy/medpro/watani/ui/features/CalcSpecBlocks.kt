@file:Suppress("MaxLineLength") // نصوص عربية طويلة

package sy.medpro.watani.ui.features

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import sy.medpro.watani.ui.clinical.CalcInputSpec
import sy.medpro.watani.ui.clinical.CalcOutcome
import sy.medpro.watani.ui.clinical.CalcSpec
import sy.medpro.watani.ui.clinical.ScoreItem
import sy.medpro.watani.ui.clinical.clinicalScoreDefinitions
import sy.medpro.watani.ui.clinical.evaluateCalcSpec
import sy.medpro.watani.ui.clinical.evaluateScoreSpec
import sy.medpro.watani.ui.clinical.scoreSpecIds
import sy.medpro.watani.ui.isWideWindow
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.brandInk

// Wave 5 cluster 5 batch 5.2: moved verbatim from
// NewClinicalFeaturesScreens.kt (same package) — the spec-block
// family split out for the host file's TooManyFunctions cure;
// behaviour unchanged.

// Specs whose result is closed-form arithmetic (verified against each spec's
// worked example). Point-based clinical scores are intentionally absent:
// their inputs are findings, not numbers, so no dead input fields are shown.
private val computableSpecIds = setOf(
    "egfr_ckd_epi_2021", "corrected_calcium", "anion_gap", "anion_gap_albumin_corrected",
    "serum_osmolality", "osmolar_gap", "winters_formula", "delta_ratio",
    "corrected_sodium_hyperglycemia", "fena", "feurea", "meld", "meld_na",
    "fib4", "apri", "qtc_bazett", "qtc_fridericia", "map", "bmi",
    "bsa_mosteller", "ibw_devine", "adjbw", "ca_phos_product", "free_water_deficit",
    "sodium_correction_limits", "adrogue_madias", "transferrin_saturation", "homa_ir",
    "ldl_friedewald", "pao2_fio2_ratio", "alveolar_gas_pao2", "aa_gradient",
    "oxygenation_index", "maintenance_fluids_421", "estimated_blood_volume",
    "shock_index", "reverse_shock_index"
)

// Saver for the per-spec input values: flattens the map to (key, value)
// pairs so rememberSaveable can persist it across category switches,
// scrolling (LazyColumn disposal) and configuration changes.
private val calcInputValuesSaver = listSaver<SnapshotStateMap<String, String>, String>(
    save = { map -> map.entries.flatMap { (key, value) -> listOf(key, value) } },
    restore = { flat ->
        mutableStateMapOf<String, String>().apply {
            var index = 0
            while (index + 1 < flat.size) {
                put(flat[index], flat[index + 1])
                index += 2
            }
        }
    }
)

// Dispatcher: the 19 point-based clinical scores go to the interactive
// score engine (scoreCompute.kt), the closed-form arithmetic specs keep
// the numeric block below, and anything else renders nothing here.
@Composable
internal fun SpecComputeBlock(spec: CalcSpec) {
    when {
        spec.id in scoreSpecIds -> ScoreSpecBlock(spec)
        spec.id in computableSpecIds -> NumericSpecBlock(spec)
        else -> Unit
    }
}

// Counting units for a score definition: every plain item is one unit,
// while all items sharing an exclusiveGroup together form a single unit
// (answering any one of them answers the group).
internal fun scoreRequiredUnits(items: List<ScoreItem>): Int {
    val groupCount = items.mapNotNull { it.exclusiveGroup }.distinct().size
    val plainCount = items.count { it.exclusiveGroup == null }
    return plainCount + groupCount
}

internal fun scoreAnsweredUnits(items: List<ScoreItem>, answeredKeys: Set<String>): Int {
    val plainAnswered = items.count { it.exclusiveGroup == null && it.key in answeredKeys }
    val groupsAnswered = items.mapNotNull { it.exclusiveGroup }.distinct()
        .count { group -> items.any { it.exclusiveGroup == group && it.key in answeredKeys } }
    return plainAnswered + groupsAnswered
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ScoreItemChips(
    item: ScoreItem,
    allItems: List<ScoreItem>,
    values: SnapshotStateMap<String, String>
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(item.labelAr, fontWeight = FontWeight.Bold, color = brandInk(), fontSize = 12.sp)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item.options.forEachIndexed { optionIndex, option ->
                val suffix = when {
                    option.points > 0 -> " (+${option.points})"
                    option.points < 0 -> " (${option.points})"
                    else -> ""
                }
                FilterChip(
                    selected = values[item.key] == optionIndex.toString(),
                    onClick = {
                        if (values[item.key] == optionIndex.toString()) {
                            // Tapping the chosen chip again clears the item,
                            // back to the honest "not assessed yet" state.
                            values.remove(item.key)
                        } else {
                            // Exclusive groups keep a single answer: picking
                            // an item clears every other item of its group.
                            val group = item.exclusiveGroup
                            if (group != null) {
                                allItems.forEach { other ->
                                    if (other.key != item.key && other.exclusiveGroup == group) {
                                        values.remove(other.key)
                                    }
                                }
                            }
                            values[item.key] = optionIndex.toString()
                        }
                    },
                    label = { Text(option.labelAr + suffix, fontWeight = FontWeight.Bold) },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MaroonPrimary, selectedLabelColor = Color.White)
                )
            }
        }
    }
}

@Composable
private fun ScoreSpecBlock(spec: CalcSpec) {
    val def = clinicalScoreDefinitions[spec.id] ?: return
    // Values are selected option indices as text ("2"); a missing key means
    // the item has not been assessed yet. The map starts completely empty —
    // no defaults — so an untouched score never presents a fake result.
    val values = rememberSaveable(inputs = arrayOf(spec.id), key = spec.id, saver = calcInputValuesSaver) {
        mutableStateMapOf<String, String>()
    }

    // Only selections that are valid indices of a known item count; a
    // corrupt restored value (non-numeric, unknown key, or out of range)
    // is dropped here exactly as the engine would reject it, so the
    // answered counter below never overstates completeness.
    val selections = values.entries.mapNotNull { (key, raw) ->
        val idx = raw.toIntOrNull() ?: return@mapNotNull null
        val item = def.items.firstOrNull { it.key == key } ?: return@mapNotNull null
        if (idx in item.options.indices) key to idx else null
    }.toMap()
    val outcome = evaluateScoreSpec(spec.id, selections)
    val required = scoreRequiredUnits(def.items)
    // Only valid numeric selections count as answered; a corrupt restored
    // value is ignored here exactly as it is ignored in selections above.
    val answered = scoreAnsweredUnits(def.items, selections.keys)
    val remaining = (required - answered).coerceAtLeast(0)

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(sy.medpro.watani.data.tr("قيّم البنود — اختر واحدًا لكل بند:"), fontWeight = FontWeight.Bold, color = brandInk(), fontSize = 12.sp)
        // Tablet 1.2.75: on expanded windows the items sit left and
        // the live result right, instead of one ~1088 dp column.
        if (isWideWindow()) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ScoreItemsList(def = def, values = values, selections = selections)
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ScoreOutcomeSurface(
                        outcome = outcome,
                        answered = answered,
                        required = required,
                        remaining = remaining,
                        partialHint = def.partialHint
                    )
                }
            }
        } else {
            ScoreItemsList(def = def, values = values, selections = selections)
            ScoreOutcomeSurface(
                outcome = outcome,
                answered = answered,
                required = required,
                remaining = remaining,
                partialHint = def.partialHint
            )
        }
    }
}

/** The fill-missing-keys restore effect of [NumericSpecBlock]:
 * a restored map may miss keys (saved under a different spec
 * shape), so any missing input is filled with its spec default —
 * no field or choice row starts blank after a restore. */
@Composable
private fun NumericSpecBlockRestoreEffect(spec: CalcSpec, values: SnapshotStateMap<String, String>) {
    LaunchedEffect(spec.id) {
        spec.inputs.forEach { input ->
            if (values[input.key] == null) {
                values[input.key] = input.default?.toString()
                    ?: if (input.key == "female" || input.key == "dialysis") "0.0" else ""
            }
        }
    }
}

@Composable
private fun NumericSpecBlock(spec: CalcSpec) {
    if (spec.id !in computableSpecIds) return
    val values = rememberSaveable(inputs = arrayOf(spec.id), key = spec.id, saver = calcInputValuesSaver) {
        numericSpecInitialValues(spec)
    }

    NumericSpecBlockRestoreEffect(spec = spec, values = values)

    val validation = validateCalcInputs(spec, values)
    val inputError = validation.error
    val outcome = if (inputError == null) evaluateCalcSpec(spec.id, validation.parsed) else null
    // بوابة الأدوات (1.2.54): كل مجموعة قيم مكتملة تُظهر نتيجة =
    // استخدام واحد للحاسبات (الحساب حي بلا زر، فالاكتمال هو ظهور
    // النتيجة لقيم بعينها — التأثير يعمل مرة لكل تركيبة قيم).
    val calcContext = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(spec.id, outcome) {
        if (outcome is CalcOutcome.Value) {
            sy.medpro.watani.data.ToolUsageStore.recordUse(calcContext, "calculators")
        }
    }
    val errorText = when {
        inputError != null -> inputError
        outcome is CalcOutcome.Rejected -> "لا يمكن الحساب: ${outcome.reason}"
        else -> null
    }

    // Tablet 1.2.75: on expanded windows the inputs sit left and
    // the result right, instead of one ~1088 dp column.
    if (isWideWindow()) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(sy.medpro.watani.data.tr("جرّب بنفسك — أدخل القيم:"), fontWeight = FontWeight.Bold, color = brandInk(), fontSize = 12.sp)
                NumericSpecInputRows(spec = spec, values = values)
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                NumericOutcomeSurfaces(outcome = outcome, errorText = errorText)
            }
        }
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(sy.medpro.watani.data.tr("جرّب بنفسك — أدخل القيم:"), fontWeight = FontWeight.Bold, color = brandInk(), fontSize = 12.sp)
        NumericSpecInputRows(spec = spec, values = values)
        NumericOutcomeSurfaces(outcome = outcome, errorText = errorText)
    }
}
/** A binary (0.0/1.0) spec input rendered as a choice row, not
 * a numeric field; the value still lives in the same map as
 * "0.0"/"1.0", so parsing and the 0–1 range check apply
 * unchanged. */
@Composable
internal fun NumericBinaryInputRow(
    input: CalcInputSpec,
    selectedValue: String?,
    onSelect: (String) -> Unit
) {
    val options: List<Pair<String, String>> = if (input.key == "female") {
        listOf("ذكر" to "0.0", "أنثى" to "1.0")
    } else {
        listOf("لا" to "0.0", "نعم" to "1.0")
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(calcInputDisplayLabel(input), fontWeight = FontWeight.Bold, color = brandInk(), fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { (optionLabel, optionValue) ->
                FilterChip(
                    selected = selectedValue == optionValue,
                    onClick = { onSelect(optionValue) },
                    label = { Text(sy.medpro.watani.data.tr(optionLabel), fontWeight = FontWeight.Bold) },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MaroonPrimary, selectedLabelColor = Color.White)
                )
            }
        }
    }
}

/** A numeric spec input rendered as a decimal text field. */
@Composable
internal fun NumericTextInput(
    input: CalcInputSpec,
    value: String,
    onValueChange: (String) -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(sy.medpro.watani.data.tr("${input.labelAr} (${input.unit})")) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        // Tablet 1.2.75: a single-number field never needs ~1088 dp;
        // cap it at 520 dp (the review's accepted alternative to
        // two-fields-per-row, which lives in CalcNumericParts).
        modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        singleLine = true
    )
}

/** The result/error surfaces at the foot of [NumericSpecBlock]. */
@Composable
private fun NumericOutcomeSurfaces(outcome: CalcOutcome?, errorText: String?) {
        if (outcome is CalcOutcome.Value) {
            Surface(color = brandInk().copy(alpha = 0.08f), shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                Text(sy.medpro.watani.data.tr("النتيجة: ${outcome.text}"), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(12.dp))
            }
        }
        if (errorText != null) {
            Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                Text(sy.medpro.watani.data.tr(errorText),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
}
