package sy.medpro.watani.ui.clinical

import kotlin.math.pow

// Integrated compute layer for the descriptive calc specs (set1/set2).
// Computes only the closed-form arithmetic specs from set1.kt / set2.kt.
// Every formula below is the one named in its spec's formula string, and
// every branch was verified against that spec's own workedExample
// (see the task report). Point-based clinical scores have no arithmetic
// compute: they need a score UI, not this layer.
// No Android imports, no side effects.
//
// عقد النتيجة: evaluateCalcSpec هي نقطة الحساب الوحيدة. النجاح Value بنص
// جاهز للعرض، والفشل Rejected بسبب عربي واضح يظهر للمستخدم — لا فراغ صامت.
// computeCalcSpec غلاف توافق قديم: Value ← النص، Rejected ← null.
//
// قاعدة التصنيف والعرض الموحّدة (ملزمة لكل فرع له تصنيف band وقيمة معروضة):
// التصنيف يُشتق من القيمة المقرّبة بنفس دقة العرض، لا من القيمة الخام.
// أي: rv = roundTo(القيمة الخام، عدد أرقام العرض)، والـband يُشتق من rv،
// والمعروض هو fmt(rv). بهذا لا يعرض التطبيق «12» مصنّفة «مرتفعة» أبداً.

sealed interface CalcOutcome {
    data class Value(val text: String) : CalcOutcome
    data class Rejected(val reason: String) : CalcOutcome
}

internal fun fmt(v: Double, digits: Int): String =
    String.format(java.util.Locale.US, "%.${digits}f", v)

// Rounds to the given number of decimal digits (same precision fmt shows)
// and normalizes -0.0 to 0.0. Uses HALF_UP (away from zero at .5) so the
// result always matches what String.format in fmt() prints — Kotlin's
// roundToInt ties toward +infinity instead, which disagreed with fmt on
// exact negative halves (e.g. -12.5 displayed -13 but rounded to -12).
// floor/abs also avoids roundToInt's Int saturation on huge values.
internal fun roundTo(v: Double, digits: Int): Double {
    val factor = ROUNDING_POWER_BASE.pow(digits)
    val scaled = v * factor
    val magnitude = kotlin.math.floor(kotlin.math.abs(scaled) + ROUNDING_HALF)
    val r = (if (scaled < 0) -magnitude else magnitude) / factor
    return if (r == 0.0) 0.0 else r
}

internal fun missingInputs(): CalcOutcome =
    CalcOutcome.Rejected("أدخل جميع القيم")

// Wave5-C4: named constants for every calculator (values byte-identical to
// the literals they replaced; grouped per calculator).
private const val ROUNDING_POWER_BASE = 10.0
private const val ROUNDING_HALF = 0.5
internal const val FLAG_TRUE_THRESHOLD = 0.5

fun evaluateCalcSpec(specId: String, inputs: Map<String, Double>): CalcOutcome {
    // Any non-finite entered value invalidates the whole computation.
    if (inputs.values.any { !it.isFinite() }) {
        return CalcOutcome.Rejected("قيمة غير صالحة (NaN أو ما لا نهاية)")
    }
    // The 19 point-based clinical scores (child_pugh, qsofa,
    // sirs_criteria, sofa_score, nihss, spesi_simplified, perc_rule,
    // hasbled, padua_vte, timi_ua_nstemi, ranson_pancreatitis,
    // bisap_pancreatitis, glasgow_blatchford, rockall_bleeding,
    // alvarado_appendicitis, air_appendicitis, centor_modified,
    // mews_score, news2_score) are no longer descriptive-only: they are
    // computed by the dedicated score engine in scoreCompute.kt, and the
    // UI routes them to evaluateScoreSpec with per-item option
    // selections, never to this numeric layer. Reaching evaluateCalcSpec
    // with one of them (or with any unknown id) is therefore an error,
    // rejected explicitly below instead of returning a silent blank.
    return CalcRenalSpecs.eval(specId, inputs)
        ?: CalcLiverCardioSpecs.eval(specId, inputs)
        ?: CalcBodySpecs.eval(specId, inputs)
        ?: CalcMetabolicSpecs.eval(specId, inputs)
        ?: CalcCriticalSpecs.eval(specId, inputs)
        ?: CalcOutcome.Rejected("هذه الحاسبة وصفية بلا حساب")
}

// Backwards-compatible wrapper: Value ← its text, Rejected ← null.
fun computeCalcSpec(specId: String, inputs: Map<String, Double>): String? =
    when (val outcome = evaluateCalcSpec(specId, inputs)) {
        is CalcOutcome.Value -> outcome.text
        is CalcOutcome.Rejected -> null
    }
