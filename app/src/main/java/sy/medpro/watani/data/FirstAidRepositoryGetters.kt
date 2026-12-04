package sy.medpro.watani.data

import kotlinx.coroutines.launch
/**
 * Section getters of [FirstAidRepository], moved verbatim out of
 * the class (batch 5.7 TooManyFunctions cure) as same-package
 * extension functions — every call site keeps its receiver shape.
 */
/** Step index (1 or 2): systems in book order + per-unit summaries
 * + booklet catalog. Path: "firstaid/index_step<step>.json". */
suspend fun FirstAidRepository.getFirstAidIndex(step: Int): FirstAidIndexDto? =
    getFirstAidSection("firstaid/index_step$step.json", FirstAidIndexDto::class.java)
/** One unified unit package. Path: "firstaid/units<step>/<id>.json". */
suspend fun FirstAidRepository.getFirstAidUnit(step: Int, id: String): FirstAidUnitPackageDto? =
    getFirstAidSection("firstaid/units$step/$id.json", FirstAidUnitPackageDto::class.java)
/** True when the unit package already sits in the section cache —
 * its getter then returns with no network wait at all. */
fun FirstAidRepository.isFirstAidUnitCached(step: Int, id: String): Boolean =
    host.getSectionFile("firstaid/units$step/$id.json").exists()
/** Background warm-up of a step's unit packages (1.2.45, the
 * doctor's professional-cache standard): the moment the section's
 * indexes resolve, every not-yet-cached package of the step is
 * pulled silently on the refresh scope (bounded-parallel since
 * 1.2.48), so the first open of a unit is a cache hit instead of
 * a network fetch behind a spinner. Best-effort and silent by
 * contract: a failed package is simply planned again on the next
 * section entry, and the unit's own open remains the fallback fetch. */
fun FirstAidRepository.prefetchFirstAidUnits(step: Int, ids: List<String>) {
    val missing = FirstAidPrefetchRules.missing(ids) { isFirstAidUnitCached(step, it) }
    if (missing.isEmpty()) return
    FirstAidRepository.firstAidRefreshScope.launch {
        // Bounded parallelism (1.2.48, performance item 9): the
        // packages are independent files, so the warm-up pulls a
        // few at a time instead of one by one — the first open of
        // a unit becomes a cache hit sooner on slow networks.
        ParallelFetch.mapBounded(missing, ParallelFetch.DOWNLOAD_CONCURRENCY) { id ->
            try {
                getFirstAidUnit(step, id)
            } catch (_: Exception) {
                // Silent: the open-path fetch stays the fallback.
            }
        }
    }
}

/** The integration layer: 157 topic links + integration sessions. */
suspend fun FirstAidRepository.getFirstAidIntegration(): FirstAidIntegrationDto? =
    getFirstAidSection("firstaid/integration.json", FirstAidIntegrationDto::class.java)
/** The five printed Step-2 practice tests (499 questions as printed). */
suspend fun FirstAidRepository.getFirstAidBanks(): FirstAidBanksDto? =
    getFirstAidSection("firstaid/banks_step2.json", FirstAidBanksDto::class.java)
