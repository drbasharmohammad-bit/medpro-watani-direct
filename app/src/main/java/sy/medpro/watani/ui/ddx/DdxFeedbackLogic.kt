@file:Suppress("ReturnCount")

package sy.medpro.watani.ui.ddx

import sy.medpro.watani.data.DdxCaseDto
import sy.medpro.watani.data.DdxListEntry

/**
 * Pure feedback helpers of the DDx audit fixes (owner audit
 * 2026-12-13). The reveal used to report the student's extra
 * diagnoses and false danger flags only as counts (or not at
 * all), so a reduced breadth / danger component arrived with no
 * named cause. These helpers name them; the decisive-test
 * options power the post-commit discriminating-test step.
 */

/** Labels of the student's entries that match no reference
 * diagnosis (free text included), in list order. */
internal fun ddxExtraLabels(
    case: DdxCaseDto,
    working: List<DdxListEntry>
): List<String> {
    val referenceKeys = case.differentialReference.orEmpty()
        .map { ddxMatchKey(it.diagnosisEn) }
        .filter { it.isNotEmpty() }
        .toSet()
    return working
        .filter { ddxMatchKey(it.keyEn) !in referenceKeys }
        .map { it.labelAr }
}

/** Labels of the danger flags that match no reference
 * must-not-miss diagnosis — the false positives that dilute
 * component B's precision — in flag order, de-duplicated. */
internal fun ddxFalseDangerLabels(
    case: DdxCaseDto,
    flagged: List<DdxListEntry>
): List<String> {
    val dangerKeys = ddxReferenceMustNotMiss(case)
        .map { ddxMatchKey(it.diagnosisEn) }
        .filter { it.isNotEmpty() }
        .toSet()
    return flagged
        .filter { ddxMatchKey(it.keyEn) !in dangerKeys }
        .map { it.labelAr }
        .distinct()
}

/** The decisive test of the reference top diagnosis, or null
 * when the case carries none. */
internal fun ddxCorrectDecisiveTest(case: DdxCaseDto): String? =
    ddxTopReference(case)?.decisiveTestAr?.trim()?.takeIf { it.isNotEmpty() }

private const val DECISIVE_OPTION_LIMIT = 4

/**
 * Options of the post-commit discriminating-test step: the
 * decisive tests of the case's own reference diagnoses
 * (distinct, non-blank), capped at four and always including
 * the top diagnosis's test, in a deterministic order seeded by
 * the case id so a replay shows the same arrangement. Empty
 * when the case cannot support the step (no top test, or fewer
 * than two distinct tests) — the play then goes straight to
 * the reveal, exactly as before.
 */
internal fun ddxDecisiveTestOptions(case: DdxCaseDto): List<String> {
    val correct = ddxCorrectDecisiveTest(case) ?: return emptyList()
    val all = case.differentialReference.orEmpty()
        .sortedBy { it.rank ?: Int.MAX_VALUE }
        .mapNotNull { it.decisiveTestAr?.trim()?.takeIf { test -> test.isNotEmpty() } }
        .distinct()
    if (all.size < 2) return emptyList()
    val distractors = (all - correct)
        .sortedBy { (case.id.orEmpty() + it).hashCode() }
        .take(DECISIVE_OPTION_LIMIT - 1)
    return (distractors + correct)
        .sortedBy { (it + case.id.orEmpty()).hashCode() }
}
