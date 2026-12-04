package sy.medpro.watani.ui.features

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.snapshots.SnapshotStateMap
import sy.medpro.watani.ui.clinical.CalcInputSpec
import sy.medpro.watani.ui.clinical.CalcSpec

// Wave 5 cluster 5 batch 5.2 detekt cure: the numeric spec
// block's validation family and input rows, split out of
// CalcSpecHelpers.kt / CalcSpecBlocks.kt (same package) so no
// file crosses the function-count threshold and the nested
// validation loop flattens into early returns. The first-error
// semantics are unchanged: the first failing input in spec
// order wins and the compute layer is not called at all.

internal fun validateCalcInputs(spec: CalcSpec, values: Map<String, String>): CalcInputValidation {
    var inputError: String? = null
    val parsed = mutableMapOf<String, Double>()
    var index = 0
    while (index < spec.inputs.size && inputError == null) {
        val input = spec.inputs[index]
        inputError = validateCalcInput(input, values[input.key].orEmpty(), parsed)
        index++
    }
    return CalcInputValidation(inputError, parsed)
}

// One input's strict validation: blank, non-numeric and
// non-finite values are rejected (a pasted "NaN"/"Infinity"
// parses as a Double, so isFinite() is checked explicitly),
// and so is any value outside the spec's min/max (a null bound
// means no bound on that side). A valid value lands in [parsed]
// and the result is null.
internal fun validateCalcInput(
    input: CalcInputSpec,
    raw: String,
    parsed: MutableMap<String, Double>
): String? {
    val label = calcInputDisplayLabel(input)
    val number = raw.toDoubleOrNull()?.takeIf { it.isFinite() }
    return when {
        raw.isBlank() -> "حقل «$label» فارغ — أدخل قيمة رقمية"
        number == null -> "قيمة «$label» غير صالحة — أدخل رقمًا صحيحًا"
        isOutOfRange(number, input) ->
            "قيمة «$label» خارج المجال المسموح ${calcRangeText(input)}"
        else -> {
            parsed[input.key] = number
            null
        }
    }
}

// The allowed-range rendering of one input: both bounds, the
// minimum only, or the maximum only.
internal fun calcRangeText(input: CalcInputSpec): String = when {
    input.min != null && input.max != null ->
        "(${formatCalcBound(input.min)} – ${formatCalcBound(input.max)})"
    input.min != null -> "(الحد الأدنى ${formatCalcBound(input.min)})"
    else -> "(الحد الأقصى ${formatCalcBound(input.max!!)})"
}

// The initial value map of NumericSpecBlock: binary inputs
// start on their "0.0" option when the spec gives no default,
// so the choice row and validation agree.
internal fun numericSpecInitialValues(spec: CalcSpec): SnapshotStateMap<String, String> =
    mutableStateMapOf<String, String>().apply {
        spec.inputs.forEach { input ->
            // Binary inputs start on their "0.0" option when the spec
            // gives no default, so the choice row and validation agree.
            val initial = input.default?.toString()
                ?: if (input.key == "female" || input.key == "dialysis") "0.0" else ""
            put(input.key, initial)
        }
    }

// The input rows of NumericSpecBlock: a binary (female /
// dialysis) input renders as a choice row, every other input
// as a decimal text field.
@Composable
internal fun NumericSpecInputRows(spec: CalcSpec, values: SnapshotStateMap<String, String>) {
    spec.inputs.forEach { input ->
        if (input.key == "female" || input.key == "dialysis") {
            NumericBinaryInputRow(
                input = input,
                selectedValue = values[input.key],
                onSelect = { values[input.key] = it }
            )
        } else {
            NumericTextInput(
                input = input,
                value = values[input.key] ?: "",
                onValueChange = { values[input.key] = it }
            )
        }
    }
}
