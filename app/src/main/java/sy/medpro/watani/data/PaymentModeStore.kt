package sy.medpro.watani.data

import android.content.Context
import org.json.JSONObject

/**
 * The payment mode (build 1.2.79): the last value the gateway
 * served in GET /v1/config (`paymentMode`, from app_config
 * `payment_mode` — the doctor flips it in the admin panel with no
 * app update). Persisted locally and read synchronously at every
 * gate decision, so a cold start offline decides by the stored
 * copy and by 'paid' when nothing was ever stored (the safe
 * default — a phone that cannot fetch config stays paid, exactly
 * the industry rule the doctor verified). Refreshed by the same
 * config fetch as the section switches
 * ([AppVersionGate.refreshFromServer]); a failed refresh or a
 * config without the field leaves the stored value untouched.
 *
 * The gateway enforces the mode server-side (live since
 * 2026-12-08 09:12 UTC): when it is 'free', /v1/content serves
 * ANY restricted path to a signed-in student with a verified
 * Firebase ID token. This store is the app half — without it the
 * app would keep prompting for activation even while the gateway
 * would allow the fetch.
 */
object PaymentModeStore {
    private const val PREFS_NAME = "payment_mode"
    private const val KEY_MODE = "mode"

    const val MODE_PAID = "paid"
    const val MODE_FREE = "free"

    fun current(context: Context): String {
        val stored = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_MODE, null)
        return if (stored == MODE_FREE) MODE_FREE else MODE_PAID
    }

    fun isFree(context: Context): Boolean = current(context) == MODE_FREE

    fun updateFromConfig(context: Context, config: JSONObject?) {
        if (config == null || !config.has("paymentMode")) return
        val value = config.optString("paymentMode", "")
        if (value != MODE_PAID && value != MODE_FREE) return
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_MODE, value).apply()
    }

    /** Test support. */
    fun clear(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().clear().commit()
    }
}
