package sy.medpro.watani.data

import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * Build 1.2.72 — the «استكمال الصور» fix (doctor's device,
 * 2 Dec 2026 evening): on 1.2.71 the concepts image phase fetched
 * its 236 images strictly one by one with NO progress callback
 * (the bar sat at the section share 0.9 for the whole phase by
 * design), the FIRST failure aborted the whole batch, there was
 * no overall escape and taps during the run were silently
 * ignored — on a slow connection the card showed «جارٍ استكمال
 * الصور...» for over an hour, indistinguishable from a hang.
 * Server data is clean (236/236 verified) — the defect is code
 * only. This suite pins the four fix items at their pure seams:
 *
 *  1. Real per-image progress: a (done, total) callback after
 *     EVERY image, and the bar mapping 0.9 + 0.1 × done/total.
 *  2. Failure tolerance: one bad image never aborts the rest —
 *     failures are collected and reported as the remaining set.
 *  3. Real cancellation: cancelling the run throws
 *     CancellationException out of the prefetch (never swallowed)
 *     and starts no further fetches.
 *  4. Bounded parallelism: at most [CONCEPT_IMAGE_PREFETCH_CONCURRENCY]
 *     fetches in flight, and parallelism actually happens.
 */
class ConceptsFix1272Test {

    // ── Item 1: progress mapping ─────────────────────────────

    @Test
    fun packProgress_imagePhaseOwnsTheLastTenth() {
        val share = 0.9f
        assertEquals(0.9f, conceptsPackProgress(share, 0, 236), 0.0001f)
        assertEquals(0.925f, conceptsPackProgress(share, 59, 236), 0.0001f)
        assertEquals(0.95f, conceptsPackProgress(share, 118, 236), 0.0001f)
        // آخر صورة ليست اكتمالاً مؤكداً: السقف 99٪، والـ100
        // يرسلها المستدعي بعد تأكد اكتمال الحزمة كلها.
        assertEquals(0.99f, conceptsPackProgress(share, 236, 236), 0.0001f)
        assertEquals(0.99f, conceptsPackProgress(share, 0, 0), 0.0001f)
        // Monotonic across the whole phase.
        var prev = 0f
        for (done in 0..236) {
            val p = conceptsPackProgress(share, done, 236)
            assertTrue("progress must never go backwards at $done", p >= prev)
            prev = p
        }
    }

    @Test
    fun prefetch_reportsProgressAfterEveryImage() = runBlocking {
        val paths = (1..10).map { "concept-images/p$it.png" }
        val seen = Collections.synchronizedList(mutableListOf<Pair<Int, Int>>())
        val outcome = prefetchConceptImagesResilient(
            paths = paths,
            fetch = { true },
            onProgress = { done, total -> seen.add(done to total) }
        )
        assertTrue(outcome.complete)
        assertEquals(10, outcome.total)
        assertEquals(10, outcome.landed)
        assertEquals(0, outcome.remaining)
        // One callback per image, done values exactly 1..total.
        assertEquals(10, seen.size)
        assertEquals((1..10).toSet(), seen.map { it.first }.toSet())
        assertTrue(seen.all { it.second == 10 })
        assertEquals(10, seen.maxOf { it.first })
    }

    // ── Item 2: failure tolerance ────────────────────────────

    @Test
    fun prefetch_oneFailureNeverAbortsTheRest() = runBlocking {
        val paths = (1..10).map { "concept-images/p$it.png" }
        val attempted = AtomicInteger(0)
        val outcome = prefetchConceptImagesResilient(
            paths = paths,
            fetch = { path ->
                attempted.incrementAndGet()
                when (path) {
                    "concept-images/p3.png" -> false
                    "concept-images/p5.png" ->
                        throw java.io.IOException("simulated network failure")
                    "concept-images/p7.png" -> false
                    else -> true
                }
            }
        )
        // Every image was attempted despite the failures.
        assertEquals(10, attempted.get())
        assertFalse(outcome.complete)
        assertEquals(7, outcome.landed)
        assertEquals(3, outcome.remaining)
        assertEquals(
            setOf(
                "concept-images/p3.png",
                "concept-images/p5.png",
                "concept-images/p7.png"
            ),
            outcome.failedPaths.toSet()
        )
    }

    @Test
    fun prefetch_emptyPackIsTriviallyComplete() = runBlocking {
        val outcome = prefetchConceptImagesResilient(
            paths = emptyList(),
            fetch = { fail("no fetch may run for an empty pack"); true }
        )
        assertTrue(outcome.complete)
        assertEquals(0, outcome.total)
        assertEquals(0, outcome.remaining)
    }

    // ── Item 4: bounded parallelism ──────────────────────────

    @Test
    fun prefetch_parallelismIsBoundedAtFourAndReal() = runBlocking {
        assertEquals(4, CONCEPT_IMAGE_PREFETCH_CONCURRENCY)
        val inFlight = AtomicInteger(0)
        val maxInFlight = AtomicInteger(0)
        val paths = (1..12).map { "concept-images/c$it.png" }
        val outcome = prefetchConceptImagesResilient(
            paths = paths,
            fetch = {
                val now = inFlight.incrementAndGet()
                maxInFlight.accumulateAndGet(now) { a, b -> maxOf(a, b) }
                delay(40)
                inFlight.decrementAndGet()
                true
            }
        )
        assertTrue(outcome.complete)
        assertTrue(
            "never more than the cap in flight, saw ${maxInFlight.get()}",
            maxInFlight.get() <= CONCEPT_IMAGE_PREFETCH_CONCURRENCY
        )
        assertTrue(
            "parallelism must actually happen, saw max ${maxInFlight.get()}",
            maxInFlight.get() >= 2
        )
    }

    // ── Item 3: real cancellation ────────────────────────────

    @Test
    fun prefetch_cancellationPropagatesAndStartsNothingFurther() = runBlocking {
        val started = AtomicInteger(0)
        val paths = (1..20).map { "concept-images/x$it.png" }
        val deferred = async {
            prefetchConceptImagesResilient(
                paths = paths,
                fetch = {
                    started.incrementAndGet()
                    delay(5_000)
                    true
                }
            )
        }
        // Let the first wave (cap = 4) get going, then cancel.
        delay(150)
        val startedAtCancel = started.get()
        assertTrue("some fetches must have started", startedAtCancel >= 1)
        deferred.cancel()
        try {
            deferred.await()
            fail("a cancelled prefetch must throw CancellationException")
        } catch (expected: CancellationException) {
            // The contract: cancellation is never swallowed into a
            // «false» outcome the way the pre-1.2.72 catch-all did.
        }
        delay(200)
        assertEquals(
            "no new fetch may start after cancellation",
            startedAtCancel, started.get()
        )
    }

    // ── Manager seam: state fields + idle cancel is a no-op ──

    @Test
    fun manager_exposesImageCountsAndIdleCancelIsHarmless() {
        val state = ConceptsPackManager.state.value
        assertEquals(0, state.imagesDone)
        assertEquals(0, state.imagesTotal)
        assertEquals(0, state.imagesRemaining)
        assertFalse(state.downloading)
        // Cancelling with nothing running must change nothing and
        // never throw — the card's button is wired straight here.
        ConceptsPackManager.cancelDownload()
        val after = ConceptsPackManager.state.value
        assertFalse(after.downloading)
        assertFalse(after.failed)
    }
}
