package sy.medpro.watani.ui.concepts

import sy.medpro.watani.data.ConceptUnitDto

/**
 * The loaded-state snapshot of the concepts pack (Wave 5
 * cluster 5 batch 5.3: moved verbatim out of ConceptsScreens.kt —
 * a single top-level type in its own file cures the file's
 * MatchingDeclarationName entry; the class body is untouched).
 */

data class ConceptUnitsState(
    val units: List<ConceptUnitDto> = emptyList(),
    val loaded: Boolean = false,
    // Item Z (21 Nov 2026): renderable counts, seeded SYNCHRONOUSLY
    // from the persisted pack summary (see
    // WataniRepository.conceptsInstalledSummary) so the Library
    // entry card renders on the first frame; the background pack
    // load then replaces them with the parsed pack's own counts.
    val unitCount: Int = 0,
    val subjectCount: Int = 0,
    // Build 1.2.17: what the server currently offers (manifest count)
    // and whether a newer pack than the on-device one exists — the
    // Library renders the explicit download card / «new topics» badge
    // from these, so additions are a content publish the student
    // pulls on demand (doctor's order), never a new APK.
    val serverCount: Int? = null,
    val updateAvailable: Boolean = false,
    // Build 1.2.21: whether the last server check actually READ a
    // manifest carrying a concepts entry. False means «the check
    // itself failed» (offline, no cached manifest) — the Library
    // shows the explicit «تعذّر التحقق» card then, never silence.
    // A failed re-check must never clear a previously known value:
    // [rememberConceptUnits] preserves the last known status.
    val serverKnown: Boolean = false,
    // Build 1.2.71 (doctor's-device fix): true ONLY once the
    // cache-load step of [rememberConceptUnits] has actually
    // FINISHED (successfully or not). The seeded state above sets
    // [loaded] = true synchronously from the persisted summary —
    // which is right for the Library card's counts, but it made
    // ConceptUnitScreen's «unit not found» branch fire from the
    // first frame of every load, because at seed time the unit
    // list is still empty. "Not found" may only be concluded from
    // [cacheLoadFinished]; until then the screen is LOADING and
    // shows its skeleton. Deliberately separate from [loaded],
    // whose seed-time meaning other callers rely on.
    val cacheLoadFinished: Boolean = false,
    // Auto-update in flight (ConceptsPackManager): subjects screen
    // shows its progress instead of a silent stale pack.
    val updating: Boolean = false,
    val updateProgress: Float = 0f
) {
    /** A pack is installed when the parsed units are in hand OR the
     * persisted summary already proves one (item Z). */
    val hasPack: Boolean get() = units.isNotEmpty() || unitCount > 0
}
