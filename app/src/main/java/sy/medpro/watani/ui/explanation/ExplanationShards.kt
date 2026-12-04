package sy.medpro.watani.ui.explanation

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import sy.medpro.watani.data.SectionCacheCrypto
import sy.medpro.watani.data.WorkerActivationApi
import java.io.FileOutputStream
import kotlin.text.Charsets

/**
 * Shard load/download family of [ExplanationRepository] (Wave 5
 * cluster 5 batch 5.3: extracted for the TooManyFunctions cure —
 * the cache-file family lives in ExplanationCacheFiles.kt).
 * Extension functions on the repository: the shard cache and the
 * in-memory index stay owned by the class; the members they touch
 * are widened private → internal for exactly this seam (the
 * batch-5.1 precedent). Load order, G1 fingerprint rules and the
 * resumable-download discipline are unchanged.
 */

/** The disk-fallback half of an index fetch: the disk copy when
 * one reads, else the given failure (batch 5.3 extraction — the
 * pattern repeated three times inside fetchIndexFromNetwork). */
internal fun ExplanationRepository.indexFallbackOrFailure(
    diskFile: java.io.File,
    failure: Exception
): Result<ExplanationIndex?> = readIndexFromDisk(diskFile) ?: Result.failure(failure)



/**
 * O1 seam: this shard from MEMORY OR DISK ONLY — the exact
 * cache half of [loadShard], G1 fingerprint rules included
 * (a stale or corrupt local copy is dropped, never served).
 * Null means "not decidable locally": the caller downloads.
 * (Batch 5.3: ReturnCount cure — the guard returns are folded
 * into one result expression via [loadShardFromDisk]; verdicts
 * identical.)
 */
internal fun ExplanationRepository.loadShardLocal(shardName: String): List<ExplanationRecordDto>? {
    val expectedFingerprint = indexFingerprintOf(shardName)
    val memory = memoryCachedShard(shardName, expectedFingerprint)
    return if (memory != null) memory else loadShardFromDisk(shardName, expectedFingerprint)
}

/** The disk half of [loadShardLocal]: fingerprint gate first
 * (a stale or legacy copy is dropped, never served), then the
 * decrypting read — an empty parse of a non-empty file is a
 * corrupt cache and is dropped the same way. */
@Suppress("TooGenericExceptionCaught")
// T10 documented keep (docs/CATCH_CONVENTION.md): a cache read/parse failure drops the copy and the caller
// re-downloads — the same conversion the class-level T10 cover gave this code in its old home.
private fun ExplanationRepository.loadShardFromDisk(
    shardName: String,
    expectedFingerprint: String?
): List<ExplanationRecordDto>? {
    cleanupLegacyCache()
    val cacheFile = shardCacheFile(shardName)
    val storedFingerprint = readStoredShardFingerprint(shardName)
    val result: List<ExplanationRecordDto>? = if (!cacheFile.exists()) {
        null
    } else if (expectedFingerprint != null && storedFingerprint != expectedFingerprint) {
        // Stale shard (republished under the same name) or a
        // legacy cache with no fingerprint on record: never
        // serve it — drop it and let the caller re-download.
        cacheFile.delete()
        storeShardFingerprint(shardName, null)
        null
    } else {
        // Phase-2b: central decrypting read — a legacy plaintext
        // shard is migrated to encrypted form on this read.
        val records = try {
            val cachedText = SectionCacheCrypto.readText(context, cacheFile)
            if (cachedText == null) emptyList() else parseShard(cachedText)
        } catch (_: Exception) {
            emptyList()
        }
        if (records.isNotEmpty()) {
            shardCache.put(shardName, records, storedFingerprint ?: expectedFingerprint)
            records
        } else {
            // Empty parse of a non-empty file = corrupt cache:
            // drop it; the caller re-downloads.
            cacheFile.delete()
            null
        }
    }
    return result
}



internal suspend fun ExplanationRepository.loadShard(shardName: String): Result<List<ExplanationRecordDto>> {
    // O1: local first (memory/disk) — the download below is
    // only for a shard the device does not already hold.
    val local = loadShardLocal(shardName)
    return if (local != null) {
        Result.success(local)
    } else {
        val expectedFingerprint = indexFingerprintOf(shardName)
        val downloadResult = downloadShard(shardName)
        val text = downloadResult.getOrNull()
        val records = if (text != null) parseShard(text) else emptyList()
        val mismatch = if (text != null && records.isNotEmpty()) shardBytesMismatch(shardName, text) else null
        when {
            downloadResult.isFailure -> Result.failure(downloadResult.exceptionOrNull()!!)
            records.isEmpty() ->
                // Corrupt download: do NOT persist it, so a retry re-downloads.
                Result.failure(Exception("تعذر قراءة ملف الشرح — أعد المحاولة"))
            mismatch != null -> {
                // Audit fix (21 Nov 2026, SEC-C1): verify the downloaded BYTES
                // against the index entry before anything is persisted (see
                // shardBytesMismatch). A mismatch also deletes the resume
                // temp: a corrupt partial must never be resumed into a
                // "complete" file.
                try { shardTempFile(shardName).delete() } catch (_: Exception) { }
                Result.failure(Exception(mismatch))
            }
            else -> {
                persistShardCache(shardName, text!!)
                shardCache.put(shardName, records, expectedFingerprint)
                Result.success(records)
            }
        }
    }
}



/** Audit fix (21 Nov 2026, SEC-C1): verifies the downloaded
 * shard BYTES against the index entry (size + sha256[:16] — the
 * exact contract SectionVerification enforces for section
 * downloads, and the format the explanations pipeline
 * publishes). Returns the mismatch message, or null when the
 * bytes verify or the entry declares nothing to verify against.
 * Before this fix the G1 fingerprint only ever compared the
 * index's declared values against a stored copy of those same
 * declared values — the bytes themselves were never hashed, so
 * a substituted body with a parseable shape passed. */
internal fun ExplanationRepository.shardBytesMismatch(shardName: String, text: String): String? {
    val entry = cachedIndex?.files?.get(shardName)
    return if (entry == null || (entry.hash.isNullOrBlank() && entry.size == null)) {
        null
    } else {
        sy.medpro.watani.data.SectionVerification.manifestMismatch(
            "explanations/$shardName",
            text.toByteArray(Charsets.UTF_8),
            entry.size,
            entry.hash
        )
    }
}

/** The in-memory copy of a shard, served only while its stored
 * fingerprint matches the one the current index declares; a
 * stale copy is dropped here so the caller re-downloads.
 * Extracted from loadShard (audit fix-loop, 21 Nov 2026). */
internal fun ExplanationRepository.memoryCachedShard(
    shardName: String,
    expectedFingerprint: String?
): List<ExplanationRecordDto>? {
    val entry = shardCache.get(shardName)
    val cached = entry?.records
    val fresh = cached != null &&
        (expectedFingerprint == null || entry.fingerprint == expectedFingerprint)
    if (cached != null && !fresh) {
        shardCache.remove(shardName)
    }
    return if (fresh) cached else null
}

/**


/**
 * Resumable shard download: sends Range from the kept partial file
 * (the gateway serves 206 from its cache) and KEEPS the partial file
 * on failure, so the next attempt resumes instead of restarting an
 * 8MB shard from zero on a slow connection.
 *
 * Phase-2b note: the temp is a raw-byte resume buffer and therefore
 * stays plaintext while a download is in flight / awaiting resume —
 * Range appends cannot target GCM ciphertext. This is the same
 * accepted discipline as the sections_cache download temp; the
 * PERSISTED shard is always encrypted (see [persistShardCache]),
 * the temp is deleted on persist, and RestrictedInventory wipes
 * the whole explanation_layers directory (temps included) on
 * activation revocation.
 *
 * (Batch 5.3: the byte-copy loop moved to [copyShardBodyToTemp] —
 * it carried this function's deepest nesting; the attempt loop,
 * status verdicts and retry-once discipline are unchanged.)
 */
@Suppress("TooGenericExceptionCaught")
// T10 documented keep (docs/CATCH_CONVENTION.md): download failures convert to Result.failure with the cause
// preserved — the same conversion the class-level T10 cover gave this code in its old home.
internal suspend fun ExplanationRepository.downloadShard(
    shardName: String
): Result<String> = withContext(Dispatchers.IO) {
    try {
        // Same switch point (see fetchLayerIndex). contentRequest
        // encodes path segments itself, so the raw shard name is passed.
        val baseRequest = WorkerActivationApi.contentRequest(context, "$layerBasePath$shardName")
            ?: return@withContext Result.failure(Exception("هذا المحتوى يحتاج كود تفعيل"))
        val tempFile = shardTempFile(shardName)
        var attempt = 0
        while (attempt < 2) {
            attempt++
            val existingBytes = if (tempFile.exists()) tempFile.length() else 0L
            val builder = baseRequest.newBuilder()
            if (existingBytes > 0) builder.header("Range", "bytes=$existingBytes-")
            val resp = client.newCall(builder.build()).execute()
            resp.use {
                if (it.code == ExplanationRepository.HTTP_UNAUTHORIZED ||
                    it.code == ExplanationRepository.HTTP_FORBIDDEN
                ) {
                    // M3: same revocation path as the index fetch.
                    WorkerActivationApi.notifyActivationLost(context)
                    return@withContext Result.failure(Exception("انتهى التفعيل"))
                }
                if (it.code == ExplanationRepository.HTTP_RANGE_NOT_SATISFIABLE) {
                    // Stale Range — drop the temp and retry from zero once.
                    tempFile.delete()
                    if (attempt < 2) return@use
                    return@withContext Result.failure(Exception("تعذر استئناف تحميل الشرح — أعد المحاولة"))
                }
                if (!it.isSuccessful && it.code != ExplanationRepository.HTTP_PARTIAL_CONTENT) {
                    return@withContext Result.failure(Exception("تعذر تحميل الشرح — تحقق من الاتصال"))
                }
                val isPartial = it.code == ExplanationRepository.HTTP_PARTIAL_CONTENT
                val startBytes = if (isPartial) existingBytes else {
                    if (tempFile.exists()) tempFile.delete()
                    0L
                }
                val body = it.body
                    ?: return@withContext Result.failure(Exception("استجابة فارغة من الخادم"))
                try {
                    copyShardBodyToTemp(body.byteStream(), tempFile, startBytes)
                } catch (e: Exception) {
                    // Keep the partial file for resume; retry once
                    // inside this call, then report failure (the next
                    // question still resumes from the partial file).
                    if (attempt >= 2) {
                        return@withContext Result.failure(e)
                    } else {
                        return@use
                    }
                }
                return@withContext Result.success(tempFile.readText(Charsets.UTF_8))
            }
        }
        Result.failure(Exception("تعذر تحميل الشرح"))
    } catch (e: Exception) {
        Result.failure(e)
    }
}

/** The byte copy of one shard-download attempt: streams [input]
 * into the resume temp, appending when [startBytes] > 0. Throws
 * on I/O failure — the caller keeps the partial for resume. */
private fun ExplanationRepository.copyShardBodyToTemp(
    input: java.io.InputStream,
    tempFile: java.io.File,
    startBytes: Long
) {
    input.use { stream ->
        FileOutputStream(tempFile, startBytes > 0).use { output ->
            val buf = ByteArray(ExplanationRepository.BUFFER_SIZE_16K_BYTES)
            var read: Int
            while (stream.read(buf).also { read = it } != -1) {
                output.write(buf, 0, read)
            }
            output.flush()
        }
    }
}


@Suppress("TooGenericExceptionCaught")
// T10 documented keep (docs/CATCH_CONVENTION.md): an unparseable shard reads as an empty record list — the
// caller treats it as a corrupt download and retries.
internal fun ExplanationRepository.parseShard(text: String): List<ExplanationRecordDto> =
    try {
        recordListAdapter.fromJson(text).orEmpty()
    } catch (_: Exception) {
        emptyList()
    }

@Suppress("TooGenericExceptionCaught")
// T10 documented keep (docs/CATCH_CONVENTION.md): cache persistence is best-effort — a failed write only means
// the next load re-downloads.
internal fun ExplanationRepository.persistShardCache(shardName: String, text: String) {
    try {
        val file = shardCacheFile(shardName)
        // Phase-2b: ENCRYPTED via the central point. The caller
        // (loadShard) has already validated the text — it parsed
        // to a non-empty record list — so only verified plaintext
        // is ever encrypted, exactly like sections_cache.
        SectionCacheCrypto.writeText(context, file, text)
        // G1: record the fingerprint this copy was downloaded
        // under, next to the cache — loadShard serves the cache
        // only while the current index still declares it.
        storeShardFingerprint(shardName, indexFingerprintOf(shardName))
        // The resume temp is no longer needed once the full shard is cached.
        val temp = shardTempFile(shardName)
        if (temp.exists()) temp.delete()
    } catch (_: Exception) {}
}
