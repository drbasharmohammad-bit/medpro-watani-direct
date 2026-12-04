package sy.medpro.watani.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Concepts-pack status/download family of [WataniPackRepository], moved
 * verbatim out of the class (D16-A TooManyFunctions cure, CI run 47375187208)
 * as same-package extension functions — every call site keeps its receiver shape.
 */

/**
 * «ادرس مع ميد برو» server status (build 1.2.17, doctor's order):
 * what the manifest currently offers for concepts.json vs what is
 * on the device — (server unit count, updateAvailable). Downloads
 * NOTHING; the Library uses it to show the explicit download card
 * (pack absent) and the «new topics» badge (pack stale) so content
 * additions stay a server-only publish the student pulls on
 * demand, never a new APK. Any failure (offline, no manifest
 * entry) returns (null, false) and the UI falls back to the
 * on-device pack alone.
 */
suspend fun WataniPackRepository.conceptsServerStatus(): Pair<Int?, Boolean> =
    conceptsServerStatusDetailed().let { it.serverCount to it.updateAvailable }

/**
 * Detailed variant of [conceptsServerStatus] (concepts fix,
 * build 1.2.21): the old Pair could not distinguish «the server
 * was checked and offers a pack» from «the check itself failed»
 * (offline with no cached manifest, fetch error) — both came
 * back (null, false), and the Library hid the whole section in
 * the second case. [ConceptsServerStatus.known] is true ONLY
 * when a manifest (live or the cached fallback inside
 * [fetchManifest]) was actually read AND carries a concepts.json
 * entry; the UI shows the explicit «تعذّر التحقق» card whenever
 * it is false, so the section never disappears silently again.
 */
// Catch convention (docs/CATCH_CONVENTION.md §1.1): documented keep — the
// status-read catch is the S14/T24 host-class family cover, lost when
// this function left the class; the read is fail-closed — any failure
// returns ConceptsServerStatus(known = false), the fallback of the same
// failure kind, which the UI renders as its «تعذّر التحقق» card.
@Suppress("SwallowedException", "TooGenericExceptionCaught")
suspend fun WataniPackRepository.conceptsServerStatusDetailed(): ConceptsServerStatus =
    withContext(Dispatchers.IO) {
        try {
            val manifest = host.fetchManifest().getOrNull()
                ?: return@withContext ConceptsServerStatus(known = false)
            val entry = manifest.files?.get("concepts.json")
                ?: return@withContext ConceptsServerStatus(known = false)
            val entity = host.downloadedSectionsState.value
                .firstOrNull { it.sectionPath == "concepts.json" }
            ConceptsServerStatus(
                known = true,
                serverCount = entry.count,
                updateAvailable = sectionNeedsRefresh(entity, entry)
            )
        } catch (e: Exception) {
            ConceptsServerStatus(known = false)
        }
    }

/**
 * Explicit concepts-pack download/update for the Library card
 * button (build 1.2.17): resolves the current manifest entry and
 * runs the standard section download (verification included).
 * Complete only when the new pack is installed with its images.
 *
 * 1.2.70 IMG — the O3 bundle rule applied to this pack: the
 * download is NOT complete until the clinical images the pack's
 * units reference are on the device too (see
 * [prefetchConceptImages]). An image failure therefore ends
 * the result incomplete, which ConceptsPackManager publishes
 * as its decided end state and the Library card answers with
 * its retry — never silence. The section half is skipped when
 * the installed pack already matches the manifest entry
 * ([sectionNeedsRefresh]), so that retry fetches only the
 * missing images, exactly like O3's «إعادة محاولة الأشكال»
 * fetches only missing figures.
 * Progress: the section transfer owns 0..0.9, the image bundle
 * the remaining stretch.
 *
 * 1.2.72: the result is a [ConceptsPackDownloadResult], not a
 * Boolean — a partially-landed image bundle reports its exact
 * remaining count instead of collapsing into the same «false»
 * as a dead manifest. The image phase also reports (done,
 * total) per image through [onImagesProgress] and drives the
 * bar through [conceptsPackProgress], so neither the bar nor
 * the counter ever freezes for the length of the phase.
 * Cancellation propagates: the manager's cancel is real, and
 * this function never converts it into a failure result.
 */
// Catch convention (docs/CATCH_CONVENTION.md §1.1): documented keep — the
// download catch is the S14/T24 host-class family cover, lost when this
// function left the class; the read/download is fail-closed — any
// failure returns ConceptsPackDownloadResult(false, 0), the fallback of
// the same failure kind, and CancellationException is rethrown by its
// own catch before the generic one (§1.1-4), never swallowed.
@Suppress("SwallowedException", "TooGenericExceptionCaught")
suspend fun WataniPackRepository.downloadConceptsPack(
    onProgress: (Float) -> Unit = {},
    onImagesProgress: (done: Int, total: Int) -> Unit = { _, _ -> }
): ConceptsPackDownloadResult =
    withContext(Dispatchers.IO) {
        try {
            val manifest = host.fetchManifest().getOrNull()
                ?: return@withContext ConceptsPackDownloadResult(false, 0)
            val entry = manifest.files?.get("concepts.json")
                ?: return@withContext ConceptsPackDownloadResult(false, 0)
            val installed = host.downloadedSectionsState.value
                .firstOrNull { it.sectionPath == "concepts.json" }
            val sectionOk = if (installed != null && !sectionNeedsRefresh(installed, entry)) {
                onProgress(WataniRepository.CONCEPTS_SECTION_PROGRESS_SHARE)
                true
            } else {
                host.downloadSection("concepts.json", entry) { p ->
                    onProgress(p * WataniRepository.CONCEPTS_SECTION_PROGRESS_SHARE)
                }.isSuccess
            }
            if (!sectionOk) return@withContext ConceptsPackDownloadResult(false, 0)
            // Item Z: warm the process-wide parse cache and
            // persist the renderable summary NOW, so the card
            // the student returns to is already instant.
            val envelope = try { getConcepts() } catch (_: Exception) { null }
                ?: return@withContext ConceptsPackDownloadResult(false, 0)
            val outcome = host.mediaDownloads.prefetchConceptImages(envelope.units.orEmpty()) { done, total ->
                onImagesProgress(done, total)
                onProgress(
                    conceptsPackProgress(WataniRepository.CONCEPTS_SECTION_PROGRESS_SHARE, done, total)
                )
            }
            if (outcome.complete) onProgress(1f)
            ConceptsPackDownloadResult(outcome.complete, outcome.remaining)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ConceptsPackDownloadResult(false, 0)
        }
    }
