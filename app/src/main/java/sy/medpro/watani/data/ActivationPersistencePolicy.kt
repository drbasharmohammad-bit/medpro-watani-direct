package sy.medpro.watani.data

/**
 * Owner order 2026-12-13 (activationStaysUntilCodeExpiry): once a code
 * is bound to this device, activation stays bound for the code's whole
 * life. The short-lived server token's expiry must NEVER switch the
 * student off locally — it only means a silent online refresh is due
 * before the next restricted download. No periodic re-verification,
 * no code re-entry, no network requirement to keep studying offline.
 *
 * The only local end is the code's own expiry, once the server has
 * told us it ([codeExpiresAtMs] > 0). Until then (installs activated
 * before the server reported it) the bound activation is trusted
 * locally; the gateway still enforces ban / device release / code
 * expiry live on every content request and refresh, so a manual
 * owner revocation bites at the first connection.
 */
object ActivationPersistencePolicy {

    fun isActivatedLocally(
        activatedFlag: Boolean,
        token: String?,
        codeExpiresAtMs: Long,
        nowMs: Long
    ): Boolean =
        activatedFlag &&
            !token.isNullOrBlank() &&
            (codeExpiresAtMs == 0L || codeExpiresAtMs > nowMs)
}
