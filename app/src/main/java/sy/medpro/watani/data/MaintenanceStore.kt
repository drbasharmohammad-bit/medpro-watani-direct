package sy.medpro.watani.data

import android.content.Context
import org.json.JSONObject

/**
 * The maintenance mode (build 1.2.79): the last value the
 * gateway served in GET /v1/config (`maintenance`, from
 * app_config `maintenance` — the doctor flips it in the admin
 * panel with no app update). Persisted locally and read
 * synchronously at cold start, so a phone that cannot fetch
 * config decides by the stored copy and by "not in maintenance"
 * when nothing was ever stored (same offline semantics as
 * `minVersion`: never learned → never blocked). Refreshed by
 * the same config fetch as the section switches
 * ([AppVersionGate.refreshFromServer]); a failed refresh or a
 * config without the field leaves the stored value untouched.
 * Flipping back to '0' restores entry at the next connected
 * open.
 */
object MaintenanceStore {
    private const val PREFS_NAME = "maintenance"
    private const val KEY_ACTIVE = "active"

    fun isActive(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_ACTIVE, false)

    fun updateFromConfig(context: Context, config: JSONObject?) {
        if (config == null || !config.has("maintenance")) return
        val value = config.optBoolean("maintenance", false)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_ACTIVE, value).apply()
    }

    /** Test support. */
    fun clear(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().clear().commit()
    }
}
