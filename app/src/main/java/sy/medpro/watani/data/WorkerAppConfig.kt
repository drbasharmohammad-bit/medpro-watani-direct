package sy.medpro.watani.data

import android.content.Context

/**
 * D-16 (wave 5) split of [WorkerActivationApi]: the app-config state
 * family — the values learned from GET /v1/config (min version, update
 * APK URLs, activation price) plus the server-verification stamp. The
 * values still live in WorkerActivationApi’s (encrypted) prefs files;
 * only the accessors moved, verbatim. WorkerActivationApi keeps
 * one-line delegates, so every existing caller is unchanged. The
 * fetchers for the same endpoints live in WorkerAppConfigFetch.kt as
 * extensions on this object.
 */
object WorkerAppConfig {

    /** Records a successful server verification (a restricted fetch
     * that the gateway accepted). Called by the repository on download
     * success; activation paths stamp via [storeActivation]. */
    fun noteServerVerified(context: Context) {
        try {
            WorkerActivationApi.activationPrefs(context, WorkerActivationApi.currentUid()).edit()
                .putLong(WorkerActivationApi.KEY_LAST_VERIFIED_AT, System.currentTimeMillis())
                .apply()
        } catch (_: Exception) {
        }
    }

    /** Last minVersion learned from GET /v1/config; 0 = never learned
     * (an offline user who never learned a value is never blocked). */
    fun knownMinVersion(context: Context): Int =
        WorkerActivationApi.activationPrefs(context, null).getInt(WorkerActivationApi.KEY_KNOWN_MIN_VERSION, 0)

    fun saveKnownMinVersion(context: Context, minVersion: Int) {
        if (minVersion <= 0) return
        WorkerActivationApi.activationPrefs(context, null).edit()
            .putInt(WorkerActivationApi.KEY_KNOWN_MIN_VERSION, minVersion)
            .apply()
    }

    /** Last update-APK URL learned from GET /v1/config (`apkUrl`,
     * build 1.2.28), resolved through [AppUpdate]'s host allow-list:
     * anything untrustworthy — and the never-learned case — resolves
     * to the one fixed content-site URL. */
    fun knownApkUrl(context: Context): String =
        AppUpdate.resolveApkUrl(
            WorkerActivationApi.activationPrefs(context, null).getString(WorkerActivationApi.KEY_KNOWN_APK_URL, null)
        )

    /** Ordered update-APK candidates (build 1.2.32): the learned
     * config URL first when trustworthy, then the built-in mirror
     * addresses — the update screen tries them in order until one
     * completes, so a network that throttles one host can still
     * update through another. */
    fun knownApkUrls(context: Context): List<String> =
        AppUpdate.candidateUrls(
            WorkerActivationApi.activationPrefs(context, null).getString(WorkerActivationApi.KEY_KNOWN_APK_URL, null)
        )

    fun saveKnownApkUrl(context: Context, apkUrl: String) {
        if (!AppUpdate.isApkUrlAllowed(apkUrl)) return
        WorkerActivationApi.activationPrefs(context, null).edit()
            .putString(WorkerActivationApi.KEY_KNOWN_APK_URL, apkUrl.trim())
            .apply()
    }

    /** Last activation price learned from GET /v1/config
     * (`activationPrice`, build 1.2.61) — the admin panel's single
     * source of truth for the subscription card. The built-in
     * defaults (the card's long-standing 1500 / 18 display) when
     * nothing valid was ever learned, so an offline first run shows
     * exactly what the card always showed. */
    fun knownActivationPrice(context: Context): ActivationPrice {
        val prefs = WorkerActivationApi.activationPrefs(context, null)
        val price = prefs.getInt(WorkerActivationApi.KEY_KNOWN_ACTIVATION_PRICE, 0)
        val months = prefs.getInt(WorkerActivationApi.KEY_KNOWN_ACTIVATION_MONTHS, 0)
        return if (ActivationPrices.isValid(price, months)) {
            ActivationPrice(price, months)
        } else {
            ActivationPrices.DEFAULT
        }
    }

    fun saveKnownActivationPrice(context: Context, value: ActivationPrice) {
        if (!ActivationPrices.isValid(value.price, value.months)) return
        WorkerActivationApi.activationPrefs(context, null).edit()
            .putInt(WorkerActivationApi.KEY_KNOWN_ACTIVATION_PRICE, value.price)
            .putInt(WorkerActivationApi.KEY_KNOWN_ACTIVATION_MONTHS, value.months)
            .apply()
    }

}
