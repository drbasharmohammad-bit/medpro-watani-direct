@file:Suppress("CyclomaticComplexMethod") // 1.2.106 download system
package sy.medpro.watani.ui.explanation

import sy.medpro.watani.data.RefreshOutcome

import android.content.Context
import com.squareup.moshi.Types
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import sy.medpro.watani.data.SectionCacheCrypto
import sy.medpro.watani.data.WorkerActivationApi
import java.io.File

/**
 * Loads an explanation layer from the content network using the same pattern as other
 * downloaded content: index → per-shard downloads → cached on device, offline after
 * download. The layer base path is configurable (default: `explanations/` under v1/,
 * the live layer) so a future layer plugs in by changing the path, not code.
 *
 * Explanation fix (Oct 2026 — explanations never appeared on slow connections):
 * the old version re-downloaded the 530KB index on EVERY question, downloaded
 * shards up to 8.5MB from zero on every attempt, deleted partial downloads on
 * failure, and collapsed every failure into silent "absent" — so on a slow
 * connection a shard never finished before the user moved to the next
 * question, and the explanation simply never appeared. Now:
 * - the index is cached in memory per process and on disk, so it is
 *   fetched once, not per question (1.2.70 O1: CACHE-FIRST since
 *   this build — the disk copy answers immediately and the network
 *   is a throttled background refresh; the original Oct 2026 order
 *   was network-first with disk fallback);
 * - shard downloads resume via Range (the Worker gateway now serves ranges
 *   from its cache) and partial files are KEPT on failure, so a slow
 *   download completes across attempts instead of restarting;
 * - shard cache files are named by SHA-256 of the shard name: the old
 *   sanitization turned every Arabic shard name into underscores and
 *   could collide two different subjects onto one cache file;
 * - network/index/shard failures are returned as Result.failure (the UI
 *   shows a retry button) instead of silent "absent" — success(null) now
 *   strictly means "the layer loaded and this question has no record".
 *
 * Phase-2b hardening (Nov 2026 — cache completion): the on-disk cache in
 * `filesDir/explanation_layers` (index.json + hashed shard files) is
 * RESTRICTED content and is now stored AES-GCM encrypted through the
 * same central point as sections_cache ([SectionCacheCrypto] over
 * security/ContentEncryption, same Keystore key and byte format), under
 * the UNCHANGED file names — so the revocation wipe in
 * data/RestrictedInventory (whole-directory delete) works exactly as
 * before. Writes happen only after the existing parse validation
 * (index parsed / shard records non-empty), reads go through the
 * central decrypting read, and a legacy plaintext cache file is
 * migrated to encrypted form on first read (shard JSON starts with
 * '[', index JSON with '{' — both pass SectionCacheCrypto's legacy
 * check). The only plaintext left in the directory is the resumable
 * download temp (`<hash>.tmp`): Range resume appends raw bytes, so it
 * cannot be ciphertext — the exact same discipline as the
 * sections_cache download temp. It is deleted the moment the full
 * shard is persisted encrypted, and the whole directory (temps
 * included) is wiped on activation revocation.
 *
 * G1 fix (build 1.2.21 — shard cache never invalidated): a cached shard
 * used to be served forever once it parsed, because the index entry's
 * hash/size were never read. Now the fingerprint the CURRENT index
 * declares for a shard (`files[shard].hash` + `.size`) is stored next
 * to its cache (a small `<hash>.fp` sidecar, metadata only — no
 * content) at persist time, and a cached shard — in memory or on
 * disk — is served ONLY when its stored fingerprint still matches
 * the current index entry. A mismatch, or a legacy cache with no
 * stored fingerprint while the index declares one, drops the cache
 * and re-downloads through the same resumable path. When the index
 * entry itself carries no hash/size there is nothing to match
 * against, so the previous serve-from-cache behaviour is kept for
 * that shard. The absent-layer contract is untouched: a 404 index
 * still reads as silent "no explanation".
 */
/**
 * F-09: carries the HTTP status of a failed explanation-index fetch so
 * callers can distinguish a permanently absent layer (404 — the layer
 * was retired server-side and creates no obligation) from a transient
 * failure (network error / 5xx / parse error — a real incompleteness
 * that must surface, never be swallowed as success).
 */
class ExplanationIndexException(val httpCode: Int?, message: String) : Exception(message)

// Catch convention: T10 documented keep — catches convert to Result.failure(e) with the cause preserved, or fall back to the disk cache first.
@Suppress("TooGenericExceptionCaught")
class ExplanationRepository(
    internal val context: Context,
    layerBasePath: String = "explanations/"
) {
    val layerBasePath: String = if (layerBasePath.endsWith("/")) layerBasePath else "$layerBasePath/"

    private val moshi = sy.medpro.watani.security.NetworkFactory.moshi

    internal val recordListAdapter =
        moshi.adapter<List<ExplanationRecordDto>>(
            Types.newParameterizedType(List::class.java, ExplanationRecordDto::class.java)
        )

    private val indexAdapter = moshi.adapter(ExplanationIndex::class.java)

    // D12/C7: the factory DOWNLOAD profile (connect 60 s -> 30 s
    // by design; read stays 60 s, no call cap — shards are files).
    internal val client = sy.medpro.watani.security.NetworkFactory.client(
        sy.medpro.watani.security.NetworkFactory.Profile.DOWNLOAD
    )

    /** In-memory cache of parsed shards — 1.2.70 M6: a bounded,
     * synchronized LRU ([ExplanationShardCache]) instead of the old
     * unbounded plain map. The G1 index fingerprint each shard was
     * loaded under (see [indexFingerprintOf]) travels inside the
     * cache entry; a shard whose fingerprint no longer matches is
     * evicted instead of served. */
    internal val shardCache = ExplanationShardCache()

    /** In-memory index: fetched once per process, never per question. */
    internal var cachedIndex: ExplanationIndex? = null

    internal var legacyCleaned = false

    // 1.2.70 O1: background index refresh state (see
    // scheduleIndexRefresh) — process-owned scope, throttled, and
    // never on a lookup's wait path.
    private val refreshScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val indexRefreshInFlight =
        java.util.concurrent.atomic.AtomicBoolean(false)

    @Volatile
    private var lastIndexRefreshMs: Long = 0L

    internal companion object {
        // Wave5-C4: named constants (values byte-identical).
        internal const val HTTP_PARTIAL_CONTENT = 206
        internal const val HTTP_UNAUTHORIZED = 401
        internal const val HTTP_FORBIDDEN = 403
        private const val HTTP_NOT_FOUND = 404
        internal const val HTTP_RANGE_NOT_SATISFIABLE = 416
        internal const val BUFFER_SIZE_16K_BYTES = 16384
        internal const val SHA256_HEX_PREFIX_LENGTH = 16

        /** O1: the ONE total cap for a no-local-copy explanation
         * lookup; resumable shard partials survive it, so a retry
         * continues instead of restarting. */
        const val TOTAL_NETWORK_WAIT_MS = 60_000L

        /** O1: background index refreshes are at most this often. */
        const val INDEX_REFRESH_THROTTLE_MS = 5 * 60_000L
    }

    /**
     * Looks up the explanation for a question id. `questionId` must already be normalized
     * to string by the caller ([normalizeExplanationKey]). Returns `Result.success(null)`
     * ONLY for "no explanation for this question" (layer loaded, question not covered,
     * or not activated — the activation prompt handles that case). Returns
     * `Result.failure` for network/index/shard errors so the UI can offer a retry
     * instead of silently showing nothing.
     */
    suspend fun fetchExplanation(questionId: String?): Result<ExplanationContent?> =
        withContext(Dispatchers.IO) {
            if (questionId.isNullOrBlank()) return@withContext Result.success(null)
            try {
                // 1.2.70 O1 — CACHE-FIRST: an index already on disk
                // (or in memory) answers IMMEDIATELY from the local
                // shards, and the network becomes a background
                // refresh (scheduleIndexRefresh). The old order was
                // network-first with the disk as a mere fallback, so
                // on a dead connection every explanation waited out
                // the gateway's full timeouts although the whole
                // layer was already on the device.
                val localIndex = cachedIndex
                    ?: readIndexFromDisk(indexCacheFile())?.getOrNull()
                if (localIndex != null) {
                    scheduleIndexRefresh()
                    val localAnswer = resolveLocally(localIndex, questionId)
                    if (localAnswer != null) return@withContext localAnswer
                }
                // Nothing local can decide this question: the
                // network path runs under ONE total cap, after which
                // the caller gets a failure (its retry state) —
                // never an unbounded wait.
                val netAnswer = withTimeoutOrNull(TOTAL_NETWORK_WAIT_MS) {
                    resolveViaNetwork(questionId)
                }
                netAnswer ?: Result.failure(
                    Exception("انتهت مهلة تحميل الشرح — تحقق من الاتصال وأعد المحاولة")
                )
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    /**
     * O1: answers from the LOCAL index + shards only, or returns
     * null when the local layer cannot decide (the needed shard is
     * not on disk). A shard that IS on disk decides fully: a match
     * returns its content, and a decided scan with no match is a
     * genuine "no explanation for this question".
     */
    private fun resolveLocally(
        index: ExplanationIndex,
        questionId: String
    ): Result<ExplanationContent?>? {
        val fastShard = index.qidIndex?.get(questionId)
        val fastRecords = if (fastShard != null) loadShardLocal(fastShard) else null
        return when {
            fastShard != null && fastRecords != null -> Result.success(
                fastRecords.firstOrNull { it.lookupKey() == questionId }?.toContent()
            )
            fastShard != null -> null
            else -> resolveLocallyByScan(index, questionId)
        }
    }

    /** The scan half of [resolveLocally] (no qid_index entry):
     * every shard must be local to decide "no explanation"; one
     * missing shard makes the question undecidable locally. */
    private fun resolveLocallyByScan(
        index: ExplanationIndex,
        questionId: String
    ): Result<ExplanationContent?>? {
        var allLocal = true
        var match: ExplanationContent? = null
        val shardNames = index.files?.keys.orEmpty().toList()
        var shardIndex = 0
        while (shardIndex < shardNames.size && match == null) {
            val records = loadShardLocal(shardNames[shardIndex])
            if (records == null) {
                allLocal = false
            } else {
                match = records.firstOrNull { it.lookupKey() == questionId }?.toContent()
            }
            shardIndex++
        }
        return when {
            match != null -> Result.success(match)
            allLocal -> Result.success(null)
            else -> null
        }
    }

    /** The pre-O1 network path, unchanged: index (network-first
     * semantics live in [fetchLayerIndex] callers that need them)
     * then shards, failures as Result.failure for the retry UI. */
    private suspend fun resolveViaNetwork(questionId: String): Result<ExplanationContent?> =
        withContext(Dispatchers.IO) {
            try {
                val indexResult = fetchLayerIndex()
                if (indexResult.isFailure) {
                    return@withContext Result.failure(indexResult.exceptionOrNull()!!)
                }
                val index = indexResult.getOrNull()
                    ?: return@withContext Result.success(null)
                // Fast path: qid_index maps the question key straight to its shard, so only
                // that one shard is downloaded instead of every shard in the layer.
                val fastShard = index.qidIndex?.get(questionId)
                if (fastShard != null) {
                    val shardResult = loadShard(fastShard)
                    if (shardResult.isFailure) {
                        return@withContext Result.failure(shardResult.exceptionOrNull()!!)
                    }
                    val match = shardResult.getOrNull().orEmpty()
                        .firstOrNull { it.lookupKey() == questionId }
                    return@withContext Result.success(match?.toContent())
                }
                // Fallback: no qid_index entry (or no qid_index at all) — scan the files map.
                // A failed shard does not hide matches in other shards, but if
                // nothing matched AND some shard failed, report failure (retry)
                // rather than a false "this question has no explanation".
                var anyShardFailed = false
                for (shardName in index.files?.keys.orEmpty()) {
                    val shardResult = loadShard(shardName)
                    if (shardResult.isFailure) {
                        anyShardFailed = true
                        continue
                    }
                    val match = shardResult.getOrNull().orEmpty()
                        .firstOrNull { it.lookupKey() == questionId }
                    if (match != null) {
                        return@withContext Result.success(match.toContent())
                    }
                }
                if (anyShardFailed) {
                    Result.failure(Exception("تعذر تحميل بعض ملفات الشروحات"))
                } else {
                    Result.success(null)
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    /**
     * Bundle rule (Oct 2026): a section download is not complete until its
     * explanations are on the device too — downloading questions and leaving
     * their explanations behind is not a complete download. After a section's
     * questions land, the caller passes their normalized keys here; only the
     * shards that actually hold those questions are fetched (via the same
     * resumable, cached [loadShard] path as lazy lookup), so a section's
     * explanations work offline without re-downloading the whole layer.
     * Keys with no qid_index entry have no explanation in the layer and are
     * skipped (a content gap, not a download failure).
     *
     * Build 1.2.72 (downloads audit D1): the shard gather no longer
     * aborts on the first failed shard — every shard is attempted,
     * the failures are collected, and the outcome is reported with
     * exact counts ([ExplanationPrefetchReport]) plus a per-shard
     * progress callback, so the bundle phase is visible and its end
     * state decided. This Result-returning entry point keeps its
     * old contract (success iff the bundle is complete) on top of
     * the report.
     */
    suspend fun prefetchForQuestionIds(questionIds: List<String>): Result<Unit> {
        val report = prefetchForQuestionIdsWithProgress(questionIds)
        return if (report.complete) {
            Result.success(Unit)
        } else {
            Result.failure(
                report.indexFailure
                    ?: Exception(
                        "تعذر تحميل بعض شظايا الشروحات (${report.remaining} من ${report.totalShards})"
                    )
            )
        }
    }

    /**
     * The outcome of one explanation-bundle pass (build 1.2.72,
     * D1): [totalShards] the section actually needs,
     * [landedShards] on the device at the end of the pass,
     * [failedShards] the exact remainder (a retry fetches only
     * these — landed shards are cached), [indexFailure] the cause
     * when the layer index itself could not be read. A 404 index
     * is NOT an index failure: the retired layer creates no
     * obligation (F-09, below).
     */
    data class ExplanationPrefetchReport(
        val totalShards: Int,
        val landedShards: Int,
        val failedShards: List<String>,
        val indexFailure: Throwable?
    ) {
        val complete: Boolean get() = indexFailure == null && failedShards.isEmpty()
        val remaining: Int get() = failedShards.size
    }

    suspend fun prefetchForQuestionIdsWithProgress(
        questionIds: List<String>,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }
    ): ExplanationPrefetchReport = withContext(Dispatchers.IO) {
        try {
            val keys = questionIds.mapNotNull { normalizeExplanationKey(it) }.distinct()
            if (keys.isEmpty()) {
                return@withContext ExplanationPrefetchReport(0, 0, emptyList(), null)
            }
            val indexResult = fetchLayerIndex()
            if (indexResult.isFailure) {
                // F-09 (refines the Nov 2026 unified rule): only a
                // PERMANENTLY ABSENT layer (HTTP 404 — the old layer
                // was retired server-side) creates no prefetch
                // obligation. A transient index failure (network
                // error, 5xx, parse failure) is a genuine
                // incompleteness: the prefetch FAILS so the caller
                // keeps the "explanations incomplete" banner + retry
                // for sections that really depend on the layer. The
                // 74272 structural rule is untouched: questions with
                // a non-blank embedded explanation never reach this
                // function at all (MainViewModel filters them out),
                // so the unified bank can never show the banner.
                val cause = indexResult.exceptionOrNull()
                val httpCode = (cause as? ExplanationIndexException)?.httpCode
                return@withContext if (httpCode == HTTP_NOT_FOUND) {
                    ExplanationPrefetchReport(0, 0, emptyList(), null)
                } else {
                    ExplanationPrefetchReport(
                        0, 0, emptyList(),
                        cause ?: Exception("تعذر تحميل فهرس الشروحات")
                    )
                }
            }
            val index = indexResult.getOrNull()
                ?: return@withContext ExplanationPrefetchReport(0, 0, emptyList(), null)
            val qidIndex = index.qidIndex
                ?: return@withContext ExplanationPrefetchReport(0, 0, emptyList(), null)
            val shards = keys.mapNotNull { qidIndex[it] }.distinct()
            if (shards.isEmpty()) {
                return@withContext ExplanationPrefetchReport(0, 0, emptyList(), null)
            }
            // 1.2.72 D1: failure-tolerant gather with per-shard
            // progress — the resilient engine the concepts image
            // phase proved in this same build (bounded parallel,
            // failures collected, the rest completes).
            val outcome = sy.medpro.watani.data.prefetchConceptImagesResilient(
                paths = shards,
                fetch = { shardName -> loadShard(shardName).isSuccess },
                onProgress = onProgress
            )
            ExplanationPrefetchReport(
                totalShards = outcome.total,
                landedShards = outcome.landed,
                failedShards = outcome.failedPaths,
                indexFailure = null
            )
        } catch (e: Exception) {
            ExplanationPrefetchReport(0, 0, emptyList(), e)
        }
    }

    /**
     * O1: the index is CACHE-FIRST from this build on — memory,
     * then the disk copy (served at once, with a throttled
     * background refresh scheduled), and only a device with NO
     * local index pays the network fetch. Revocation discipline is
     * unchanged in effect: the disk layer only exists where an
     * activated download put it, RestrictedInventory still wipes
     * the whole directory on revocation, and the background
     * refresh still runs the 401/403 → notifyActivationLost path
     * the moment the device is back online.
     */
    private suspend fun fetchLayerIndex(): Result<ExplanationIndex?> {
        cachedIndex?.let { return Result.success(it) }
        val diskResult = readIndexFromDisk(indexCacheFile())
        val serveDisk = diskResult != null && diskResult.isSuccess && diskResult.getOrNull() != null
        if (serveDisk) scheduleIndexRefresh()
        return if (serveDisk) diskResult else fetchIndexFromNetwork()
    }

    /** O1: one throttled background index refresh per layer —
     * documented fire-and-forget on a process-owned scope (M11
     * pattern). Success replaces the memory + disk copies through
     * the same validated persist path as a foreground fetch. */
    private fun scheduleIndexRefresh() {
        val now = System.currentTimeMillis()
        if (now - lastIndexRefreshMs < INDEX_REFRESH_THROTTLE_MS) return
        if (!indexRefreshInFlight.compareAndSet(false, true)) return
        lastIndexRefreshMs = now
        refreshScope.launch {
            try {
                fetchIndexFromNetwork()
            } catch (_: Exception) {
                // Silent by contract: the local copy stays served.
            } finally {
                indexRefreshInFlight.set(false)
            }
        }
    }

    private suspend fun fetchIndexFromNetwork(): Result<ExplanationIndex?> = withContext(Dispatchers.IO) {
        val diskFile = indexCacheFile()
        // Network-first (fresh), disk fallback (offline / slow connection).
        try {
            // Same switch point as the question bank: explanations/ is a
            // restricted prefix, so the index goes via the Worker gateway
            // with the activation token when activated, and yields null
            // (no explanation) when not activated — never a crash.
            val request = WorkerActivationApi.contentRequest(context, "${layerBasePath}index.json")
                ?: return@withContext Result.success(null)
            client.newCall(request).execute().use { resp ->
                if (resp.code == HTTP_UNAUTHORIZED || resp.code == HTTP_FORBIDDEN) {
                    // Force one renewal; wipe only on proven revocation.
                    val needsActivation = WorkerActivationApi.requiresActivation(
                        context, "${layerBasePath}index.json"
                    ) || WorkerActivationApi.isActivated(context)
                    if (needsActivation &&
                        WorkerActivationApi.forceRefreshToken(context) ==
                        RefreshOutcome.REVOKED
                    ) {
                        WorkerActivationApi.notifyActivationLost(context)
                    }
                    return@withContext indexFallbackOrFailure(
                        diskFile,
                        ExplanationIndexException(resp.code, "تعذر تحميل فهرس الشروحات")
                    )
                }
                if (!resp.isSuccessful) {
                    return@withContext indexFallbackOrFailure(
                        diskFile,
                        ExplanationIndexException(resp.code, "تعذر تحميل فهرس الشروحات")
                    )
                }
                val text = resp.body?.string()
                    ?: return@withContext indexFallbackOrFailure(diskFile, Exception("استجابة فارغة من الخادم"))
                val parsed = try {
                    indexAdapter.fromJson(text)
                } catch (_: Exception) {
                    null
                } ?: return@withContext indexFallbackOrFailure(diskFile, Exception("تعذر قراءة فهرس الشروحات"))
                cachedIndex = parsed
                try {
                    // Phase-2b: stored ENCRYPTED via the central point,
                    // after the parse validation just above (verified
                    // plaintext only — ciphertext is never validated).
                    SectionCacheCrypto.writeText(diskFile, text)
                } catch (_: Exception) {
                }
                Result.success(parsed)
            }
        } catch (e: Exception) {
            readIndexFromDisk(diskFile) ?: Result.failure(e)
        }
    }

    internal fun readIndexFromDisk(diskFile: File): Result<ExplanationIndex?>? {
        // Phase-2b: central decrypting read — a legacy plaintext
        // index.json is migrated to encrypted form on this read.
        val text = if (diskFile.exists()) {
            try {
                SectionCacheCrypto.readText(context, diskFile)
            } catch (_: Exception) {
                null
            }
        } else {
            null
        }
        val parsed = text?.let {
            try {
                indexAdapter.fromJson(it)
            } catch (_: Exception) {
                null
            }
        }
        return parsed?.also { cachedIndex = it }?.let { Result.success(it) }
    }

}
