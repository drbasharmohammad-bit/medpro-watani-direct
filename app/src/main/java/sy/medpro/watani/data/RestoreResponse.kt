package sy.medpro.watani.data

import org.json.JSONObject

/** A successfully restored activation, as answered by POST /v1/activate/restore. */
data class RestoredActivation(
    val token: String, val code: String, val expiresAtMillis: Long,
    val codeExpiresAtMillis: Long = 0L
)

/**
 * Pure parsing of the restore endpoint's answer (activation restore,
 * Nov 2026), extracted so the EXACT decision the app makes is
 * unit-testable off-device:
 * - success requires HTTP success AND `ok == true` AND a non-blank
 *   token AND a non-blank code — anything else is a rejection, and the
 *   caller keeps the manual code-entry path untouched.
 * - `expiresAt` accepts epoch millis, epoch seconds, or an ISO-8601
 *   string (the same shapes the activation/refresh answers use);
 *   absent/unparseable means 0 (no known expiry).
 */
object RestoreResponse {
    // Wave5-C4: named constants (values byte-identical).
    private const val EPOCH_MILLIS_THRESHOLD = 1_000_000_000_000L
    private const val EPOCH_SECONDS_THRESHOLD = 1_000_000_000L
    private const val MILLIS_PER_SECOND_L = 1000L


    fun parse(httpSuccessful: Boolean, bodyText: String): RestoredActivation? {
        val json = if (httpSuccessful) {
            try {
                JSONObject(bodyText)
            } catch (_: Exception) {
                null
            }
        } else {
            null
        }
        val token = json?.optString("token", "") ?: ""
        val code = json?.optString("code", "") ?: ""
        val okFlag = json?.optBoolean("ok", false) == true
        val credentialsPresent = token.isNotBlank() && code.isNotBlank()
        val success = json != null && okFlag && credentialsPresent
        return if (success) {
            RestoredActivation(token, code, parseExpiresAt(json), parseCodeExpiresAt(json))
        } else {
            null
        }
    }

    /** The code's own expiry, when the gateway reports it. */
    fun parseCodeExpiresAt(json: JSONObject): Long {
        if (!json.has("codeExpiresAt") || json.isNull("codeExpiresAt")) return 0L
        return try {
            parseRawExpiry(json.opt("codeExpiresAt"))
        } catch (_: Exception) {
            0L
        }
    }

    fun parseExpiresAt(json: JSONObject): Long {
        if (!json.has("expiresAt") || json.isNull("expiresAt")) return 0L
        return try {
            parseRawExpiry(json.opt("expiresAt"))
        } catch (_: Exception) {
            0L
        }
    }

    /** N11 dispatch: numeric values take the epoch rule, strings the ISO rule. */
    private fun parseRawExpiry(raw: Any?): Long = when (raw) {
        is Number -> parseEpoch(raw.toLong())
        is String -> parseIso(raw)
        else -> 0L
    }

    /** N11: epoch branch — millis pass through, seconds are scaled, smaller values pass as-is. */
    private fun parseEpoch(v: Long): Long = when {
        v > EPOCH_MILLIS_THRESHOLD -> v
        v > EPOCH_SECONDS_THRESHOLD -> v * MILLIS_PER_SECOND_L
        else -> v
    }

    /** N11: string branch — numeric strings reuse the epoch rule, the rest is ISO-8601. */
    private fun parseIso(raw: String): Long {
        val s = raw.trim()
        return s.toLongOrNull()?.let { parseEpoch(it) } ?: parseIso8601(s)
    }
}

/**
 * ISO-8601 parsing WITHOUT java.time (minSdk is 24 and core library
 * desugaring is not enabled, so java.time would be a NewApi hazard in
 * this new file): SimpleDateFormat patterns cover the shapes the
 * worker emits ("...Z", fractional seconds, numeric offsets).
 */
private fun parseIso8601(s: String): Long {
    val patterns = arrayOf(
        "yyyy-MM-dd'T'HH:mm:ss.SSSX",
        "yyyy-MM-dd'T'HH:mm:ssX",
        "yyyy-MM-dd'T'HH:mm:ss.SSS",
        "yyyy-MM-dd'T'HH:mm:ss"
    )
    for (pattern in patterns) {
        try {
            val fmt = java.text.SimpleDateFormat(pattern, java.util.Locale.US)
            fmt.timeZone = java.util.TimeZone.getTimeZone("UTC")
            fmt.isLenient = false
            return fmt.parse(s)?.time ?: continue
        } catch (_: Exception) {
            // try the next pattern
        }
    }
    return 0L
}
