package sy.medpro.watani.ui.viewmodel

import android.app.Application
import kotlinx.coroutines.flow.update

/** Publishes one section's live bundle counter (1.2.72 D1). */
private fun MainViewModel.publishBundleProgress(path: String, label: String, done: Int, total: Int) {
    uiStateFlow.update { st ->
        st.copy(
            bundleProgressByPath = st.bundleProgressByPath +
                (path to sy.medpro.watani.data.BundleCounter(label, done, total))
        )
    }
}

/** Drops a section's bundle counter when its phase ends. */
private fun MainViewModel.clearBundleProgress(path: String) {
    if (!uiStateFlow.value.bundleProgressByPath.containsKey(path)) return
    uiStateFlow.update { st ->
        st.copy(bundleProgressByPath = st.bundleProgressByPath - path)
    }
}

/** Prefetches the explanation shards for a downloaded section's questions.
 * Returns null when explanations are complete (or the section has no
 * questions / no layer), else the Arabic incomplete message for the banner. */
@Suppress("TooGenericExceptionCaught")
internal suspend fun MainViewModel.prefetchExplanations(path: String): String? {
    var result: String? = null
    try {
        val envelope = repository.getSubjectEnvelope(path)
        if (envelope != null) {
            // Unified explanation rule (Nov 2026, doctor's order — a
            // section download is complete in ONE step, never partial):
            // a question whose EMBEDDED explanation is non-blank never
            // enters the separate-layer prefetch and never counts as
            // missing. Only questions with a blank embedded explanation
            // (legacy sections that genuinely rely on the layer) may
            // prefetch, keyed by id.
            val ids = (envelope.topics.orEmpty().flatMap { it.questions.orEmpty() } +
                envelope.sessions.orEmpty().flatMap { it.questions.orEmpty() })
                .filter { it.explanation.isNullOrBlank() }
                // id-or-qid, normalized (Damascus readiness, 1.2.67):
                // a university-bank question whose layer key is its
                // numeric qid prefetches exactly like an id question.
                .mapNotNull { sy.medpro.watani.ui.explanation.explanationKeyOf(it.id, it.qid) }
            if (ids.isNotEmpty()) {
                result = prefetchExplanationLayer(path, ids)
            }
        }
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        // D-31.3 / catch convention §1.2/3: log the real cause; the
        // returned message stays the existing incomplete notice and
        // no new counter is fabricated here.
        android.util.Log.w("MainViewModel", "explanation prefetch failed for $path", e)
        result = sy.medpro.watani.data.explanationsIncompleteMessage(0, 0)
    } finally {
        clearBundleProgress(path)
    }
    return result
}

/** The layer-prefetch body of [prefetchExplanations] for a
 * non-empty id set, verbatim: warms the shared process-lifetime
 * explanation repository and returns the incomplete message
 * when shards remain, else null. */
private suspend fun MainViewModel.prefetchExplanationLayer(path: String, ids: List<String>): String? {
    // Shared process-lifetime repository (not a fresh instance):
    // its in-memory index + shard cache are the same ones the
    // question screens read, so a background prefetch on section
    // open warms them and repeat opens do not re-download the
    // layer index network-first every time.
    val repo = sy.medpro.watani.ui.explanation.explanationRepository(
        getApplication<Application>().applicationContext
    )
    // 1.2.72 D1: the bundle phase publishes its counter
    // while it runs, tolerates failed shards (they are
    // collected, the rest completes), and its incomplete
    // message names exactly how many shards remain.
    val report = repo.prefetchForQuestionIdsWithProgress(ids) { done, total ->
        publishBundleProgress(
            path, sy.medpro.watani.data.BUNDLE_LABEL_EXPLANATIONS, done, total
        )
    }
    return if (!report.complete) {
        sy.medpro.watani.data.explanationsIncompleteMessage(
            report.remaining, report.totalShards
        )
    } else {
        null
    }
}

/**
 * 1.2.70 O3: downloads every enrichment figure the uworld
 * section's enrichment payload lists (records' images, all
 * positions — a figure needed at the stem must be on the
 * device before the first offline open, not fetched on
 * demand). Returns null when complete (or the section is not
 * a uworld one / carries no figures), else the Arabic
 * incomplete message for the banner. Already-present figures
 * are no-op successes inside downloadUworldMedia, so a retry
 * only fetches what is missing.
 */
@Suppress("TooGenericExceptionCaught")
internal suspend fun MainViewModel.prefetchUworldMedia(path: String): String? {
    var result: String? = null
    try {
        val envelope = if (path.startsWith("uworld/")) repository.getSubjectEnvelope(path) else null
        val subject = envelope?.subjectName
        val enrich = if (subject != null) repository.getUworldEnrichment(subject) else null
        if (enrich != null) {
            val files = enrich.records.orEmpty().values
                .flatMap { it.images.orEmpty() }
                .mapNotNull { it.file?.takeIf { f -> f.isNotBlank() } }
                .distinct()
            if (files.isNotEmpty()) {
                result = prefetchUworldFiles(path, files)
            }
        }
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        android.util.Log.w("MainViewModel", "uworld media prefetch failed for $path", e)
        result = sy.medpro.watani.data.uworldMediaIncompleteMessage(0, 0)
    } finally {
        clearBundleProgress(path)
    }
    return result
}

/** The figure-gather body of [prefetchUworldMedia] for a
 * non-empty file set, verbatim: returns the incomplete message
 * when figures remain, else null. */
private suspend fun MainViewModel.prefetchUworldFiles(path: String, files: List<String>): String? {
    // 1.2.72 D1: was a sequential loop that aborted the
    // whole bundle on the FIRST failed figure, silently.
    // Now the resilient gather: failures are collected,
    // the rest completes, the counter is published while
    // the phase runs, and the incomplete message names
    // the remainder (the retry fetches only the missing —
    // downloadUworldMedia is a no-op success when present).
    val outcome = sy.medpro.watani.data.prefetchConceptImagesResilient(
        paths = files,
        fetch = { file -> repository.downloadUworldMedia(file).isSuccess },
        onProgress = { done, total ->
            publishBundleProgress(
                path, sy.medpro.watani.data.BUNDLE_LABEL_UWORLD_MEDIA, done, total
            )
        }
    )
    return if (!outcome.complete) {
        sy.medpro.watani.data.uworldMediaIncompleteMessage(
            outcome.remaining, outcome.total
        )
    } else {
        null
    }
}
