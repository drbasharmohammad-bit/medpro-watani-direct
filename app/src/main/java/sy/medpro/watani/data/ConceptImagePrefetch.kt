package sy.medpro.watani.data

import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/**
 * Bounded parallelism of the concepts image phase (build 1.2.72):
 * at most this many image fetches in flight at once — enough to
 * cut the wall-clock time of the 236-image bundle on a slow
 * connection, never a hammer on the content origin.
 */
const val CONCEPT_IMAGE_PREFETCH_CONCURRENCY = 4

/**
 * Outcome of one concepts image-bundle pass (build 1.2.72).
 * [landed] counts the images on the device at the end of the
 * pass (already-present files count — the fetch is a no-op
 * success for them); [failedPaths] is the exact remaining set,
 * so the end state is decided («اكتمل» vs «بقي N صورة») instead
 * of the pre-1.2.72 all-or-nothing Boolean that erased the
 * distinction — and with it, every image that HAD landed.
 */
data class ConceptImagesOutcome(
    val total: Int,
    val landed: Int,
    val failedPaths: List<String>
) {
    val complete: Boolean get() = failedPaths.isEmpty()
    val remaining: Int get() = failedPaths.size
}

/**
 * Outcome of a whole concepts-pack download (build 1.2.72):
 * [complete] only when the pack AND every image it references
 * are on the device; [imagesRemaining] carries the image-phase
 * remainder when the run reached that phase (0 when it never
 * did — manifest/section/envelope failure — or when complete).
 */
data class ConceptsPackDownloadResult(
    val complete: Boolean,
    val imagesRemaining: Int
)

/**
 * The pack progress bar's image-phase mapping (build 1.2.72):
 * the section transfer owns 0..[sectionShare]; the image phase
 * owns the rest, proportionally to the images landed — so the
 * bar moves after EVERY image instead of sitting pinned at the
 * section share for the whole phase (the 1.2.71 behaviour that
 * made a long fetch indistinguishable from a hang).
 */
fun conceptsPackProgress(
    sectionShare: Float,
    imagesDone: Int,
    imagesTotal: Int
): Float {
    // سقف 99٪ أثناء العمل: الـ100 يرسلها المستدعي بعد تأكد
    // اكتمال الحزمة كلها، لا عند آخر صورة ولا عند غياب الصور.
    if (imagesTotal <= 0) return DOWNLOAD_IN_PROGRESS_CAP
    val fraction = imagesDone.coerceIn(0, imagesTotal).toFloat() / imagesTotal
    return (sectionShare + (1f - sectionShare) * fraction)
        .coerceIn(0f, DOWNLOAD_IN_PROGRESS_CAP)
}

/**
 * The concepts image bundle, rebuilt for 1.2.72 (doctor's
 * device: «جارٍ استكمال الصور» for over an hour on 1.2.71).
 *
 *  - Progress: [onProgress] fires after EVERY settled image
 *    with the exact (done, total) counts.
 *  - Failure tolerance: a failed image (false return OR a
 *    thrown exception) is collected into the outcome's
 *    [ConceptImagesOutcome.failedPaths] and the rest of the
 *    bundle continues — the pre-1.2.72 loop aborted all 236
 *    images on the first failure.
 *  - Bounded parallelism: at most [concurrency] fetches in
 *    flight (see [CONCEPT_IMAGE_PREFETCH_CONCURRENCY]).
 *  - Cancellation is REAL: a [CancellationException] from the
 *    caller or from inside a fetch propagates out of this
 *    function untouched — it is never swallowed into a failure
 *    outcome the way the old catch-all turned it into «false».
 *
 * The per-item broad catch is the contract, not a swallow: a
 * thrown fetch failure becomes that item's entry in the
 * outcome's failed set — reported to the caller by name.
 */
@Suppress("TooGenericExceptionCaught", "SwallowedException")
suspend fun prefetchConceptImagesResilient(
    paths: List<String>,
    concurrency: Int = CONCEPT_IMAGE_PREFETCH_CONCURRENCY,
    fetch: suspend (String) -> Boolean,
    onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }
): ConceptImagesOutcome {
    if (paths.isEmpty()) return ConceptImagesOutcome(0, 0, emptyList())
    val semaphore = Semaphore(concurrency.coerceAtLeast(1))
    val doneCount = AtomicInteger(0)
    val results = coroutineScope {
        paths.map { path ->
            async {
                semaphore.withPermit {
                    val ok = try {
                        fetch(path)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        false
                    }
                    onProgress(doneCount.incrementAndGet(), paths.size)
                    path to ok
                }
            }
        }.awaitAll()
    }
    val failed = results.filter { !it.second }.map { it.first }
    return ConceptImagesOutcome(
        total = paths.size,
        landed = paths.size - failed.size,
        failedPaths = failed
    )
}
