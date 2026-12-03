package sy.medpro.watani.data

import org.json.JSONObject

/** The app's verdict on one POST /v1/activate/refresh answer. */
sealed interface RefreshVerdict {
    /** HTTP success + `ok:true` + a non-blank fresh token. */
    data class Success(val token: String, val expiresAtMillis: Long) : RefreshVerdict

    /** HTTP 401/403: the server PROVED the activation is gone. */
    object Revoked : RefreshVerdict

    /**
     * HTTP 428 + `error: "identity_required"` (D-01 protocol v2):
     * the presented activation token is expired and the gateway
     * demands a fresh Firebase ID token before it will re-issue.
     * This is NOT a revocation — the local activation must be kept.
     */
    object IdentityRequired : RefreshVerdict

    /** Anything else: no usable answer — keep the old state. */
    object Unavailable : RefreshVerdict
}

/**
 * Pure classification of the refresh endpoint's answer (D-01 app
 * side, Wave 1), extracted so the EXACT decision
 * [WorkerActivationApi.refreshInternal] makes is unit-testable
 * off-device — the same pattern as [RestoreResponse].
 *
 * The contract that protects students: `identity_required` is a
 * DISTINCT verdict that maps to [RefreshOutcome.UNAVAILABLE],
 * never to REVOKED, so no caller can clear/wipe a valid
 * activation on this path. It earns exactly ONE retry carrying a
 * fresh Firebase ID token, and only when the failed attempt
 * carried none; a token-carrying attempt that still draws 428
 * settles as UNAVAILABLE.
 */
object RefreshResponse {

    const val HTTP_IDENTITY_REQUIRED = 428
    const val ERROR_IDENTITY_REQUIRED = "identity_required"

    fun classify(httpCode: Int, httpSuccessful: Boolean, bodyText: String): RefreshVerdict {
        val json = try {
            JSONObject(bodyText)
        } catch (_: Exception) {
            JSONObject()
        }
        if (httpCode == HTTP_IDENTITY_REQUIRED &&
            json.optString("error", "") == ERROR_IDENTITY_REQUIRED
        ) {
            return RefreshVerdict.IdentityRequired
        }
        if (!httpSuccessful || !json.optBoolean("ok", false)) {
            return if (httpCode == 401 || httpCode == 403) {
                RefreshVerdict.Revoked
            } else {
                RefreshVerdict.Unavailable
            }
        }
        val token = json.optString("token", "")
        if (token.isBlank()) return RefreshVerdict.Unavailable
        return RefreshVerdict.Success(token, RestoreResponse.parseExpiresAt(json))
    }

    /** The single-retry rule for the identity-required path. */
    fun shouldRetryWithIdentity(
        verdict: RefreshVerdict,
        idTokenWasIncluded: Boolean,
        alreadyRetried: Boolean
    ): Boolean =
        verdict is RefreshVerdict.IdentityRequired && !idTokenWasIncluded && !alreadyRetried

    /** The [RefreshOutcome] a verdict surfaces as to callers. */
    fun outcomeFor(verdict: RefreshVerdict): RefreshOutcome = when (verdict) {
        is RefreshVerdict.Success -> RefreshOutcome.REFRESHED
        RefreshVerdict.Revoked -> RefreshOutcome.REVOKED
        RefreshVerdict.IdentityRequired -> RefreshOutcome.UNAVAILABLE
        RefreshVerdict.Unavailable -> RefreshOutcome.UNAVAILABLE
    }

    /**
     * The full refresh drive: mint an ID token when possible,
     * attempt, and — only on [RefreshVerdict.IdentityRequired]
     * after a tokenless attempt — mint again and retry ONCE.
     * [store] runs exactly once, on success. Returns the final
     * verdict; the caller maps it via [outcomeFor] / its revoked
     * flag. Pure apart from the three injected effects, so the
     * retry behaviour itself is unit-testable off-device.
     */
    fun driveRefresh(
        fetchIdToken: () -> String?,
        attempt: (idToken: String?) -> RefreshVerdict,
        store: (RefreshVerdict.Success) -> Unit
    ): RefreshVerdict {
        var idToken = fetchIdToken()
        var alreadyRetried = false
        while (true) {
            val included = !idToken.isNullOrBlank()
            when (val verdict = attempt(idToken)) {
                is RefreshVerdict.Success -> {
                    store(verdict)
                    return verdict
                }
                RefreshVerdict.Revoked -> return verdict
                else -> {
                    if (!shouldRetryWithIdentity(verdict, included, alreadyRetried)) {
                        return verdict
                    }
                    alreadyRetried = true
                    idToken = fetchIdToken()
                    if (idToken.isNullOrBlank()) return RefreshVerdict.Unavailable
                }
            }
        }
    }
}
