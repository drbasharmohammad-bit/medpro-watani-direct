package sy.medpro.watani.ui.explanation

import java.io.File
import java.security.MessageDigest
import kotlin.text.Charsets

/**
 * Cache-file family of [ExplanationRepository] (Wave 5 cluster 5
 * batch 5.3: extracted verbatim for the TooManyFunctions cure —
 * the shard load/download family lives in ExplanationShards.kt).
 * Extension functions on the repository: the cache state stays
 * owned by the class; the members they touch are widened
 * private → internal for exactly this seam (the batch-5.1
 * precedent). File-name and fingerprint rules are unchanged.
 */

internal fun ExplanationRepository.explanationDir(): File {
    val dir = File(context.filesDir, "explanation_layers")
    if (!dir.exists()) dir.mkdirs()
    return dir
}

internal fun ExplanationRepository.indexCacheFile(): File = File(explanationDir(), "index.json")

/**
 * Hash-based cache names: the old sanitization replaced every Arabic
 * letter with '_' so two different subjects could collide onto one
 * cache file (e.g. two 5-letter names → the same "_____.json").
 */
internal fun ExplanationRepository.shardHash(shardName: String): String =
    MessageDigest.getInstance("SHA-256")
        .digest(shardName.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }
        .take(ExplanationRepository.SHA256_HEX_PREFIX_LENGTH)

internal fun ExplanationRepository.shardCacheFile(shardName: String): File =
    File(explanationDir(), "${shardHash(shardName)}.json")

internal fun ExplanationRepository.shardTempFile(shardName: String): File =
    File(explanationDir(), "${shardHash(shardName)}.tmp")

internal fun ExplanationRepository.shardFingerprintFile(shardName: String): File =
    File(explanationDir(), "${shardHash(shardName)}.fp")

/** The fingerprint stored next to a shard's disk cache at persist
 * time; null for a legacy cache written before the G1 fix. */
@Suppress("TooGenericExceptionCaught")
// T10 documented keep (docs/CATCH_CONVENTION.md): a stored-fingerprint read failure reads as "no fingerprint
// on record" — the G1 caller then treats the cache as legacy and re-downloads.
internal fun ExplanationRepository.readStoredShardFingerprint(shardName: String): String? =
    try {
        val file = shardFingerprintFile(shardName)
        if (!file.exists()) null
        else file.readText(Charsets.UTF_8).trim().takeIf { it.isNotEmpty() }
    } catch (_: Exception) {
        null
    }

@Suppress("TooGenericExceptionCaught")
// T10 documented keep (docs/CATCH_CONVENTION.md): fingerprint persistence is best-effort metadata — a failed
// write only means the next load re-downloads.
internal fun ExplanationRepository.storeShardFingerprint(shardName: String, fingerprint: String?) {
    try {
        val file = shardFingerprintFile(shardName)
        if (fingerprint == null) {
            if (file.exists()) file.delete()
        } else {
            file.writeText(fingerprint, Charsets.UTF_8)
        }
    } catch (_: Exception) {
    }
}

/** One-time legacy-cache sweep — the sweep itself lives in
 * [LegacyExplanationCacheCleanup] (Wave 5, D-16 seam extraction);
 * only the once-only guard stays here. */
internal fun ExplanationRepository.cleanupLegacyCache() {
    if (legacyCleaned) return
    legacyCleaned = true
    LegacyExplanationCacheCleanup.sweep(explanationDir())
}

/**
 * G1: the fingerprint the current layer index declares for
 * [shardName] — its entry's `hash` and `size` in
 * `explanations/index.json` — or null when there is no index in
 * memory yet, no entry for the shard, or the entry carries neither
 * field (nothing to match a cache against). Callers always fetch
 * the index before loading shards, so the in-memory index is the
 * current one. (Batch 5.3: ReturnCount cure — the two guard
 * returns are folded into the single result expression; the
 * verdicts are identical.)
 */
internal fun ExplanationRepository.indexFingerprintOf(shardName: String): String? {
    val entry = cachedIndex?.files?.get(shardName)
    val hash = entry?.hash?.trim()?.takeIf { it.isNotEmpty() }
    val size = entry?.size
    return if (entry == null || (hash == null && size == null)) {
        null
    } else {
        "${hash.orEmpty()}|${size ?: -1L}"
    }
}
