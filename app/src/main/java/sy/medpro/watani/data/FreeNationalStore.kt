package sy.medpro.watani.data

import android.content.Context
import org.json.JSONObject

/**
 * The free-national-month window (build 1.2.79): the end of the
 * window as epoch milliseconds, served in GET /v1/config
 * (`freeNationalUntil`, from app_config `free_national_until` —
 * the doctor sets it in the admin panel with no app update; the
 * panel's date field writes 00:00 Damascus of the picked date,
 * empty means 0 = no window). Persisted locally and read
 * synchronously at every gate decision, so a cold start offline
 * decides by the stored copy and by "no window" when nothing was
 * ever stored. Refreshed by the same config fetch as the section
 * switches ([AppVersionGate.refreshFromServer]); a failed refresh
 * or a config without the field leaves the stored value
 * untouched.
 *
 * Auto-close: once the date passes, both sides close by
 * themselves — no second release, no manual step. Downloaded
 * files are NEVER confiscated by the close (standing rule); new
 * downloads and streaming re-lock when the window ends.
 */
object FreeNationalStore {
    private const val PREFS_NAME = "free_national"
    private const val KEY_UNTIL_MS = "until_ms"

    /** The stored window end (epoch ms), or 0 when no window. */
    fun currentUntilMs(context: Context): Long =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getLong(KEY_UNTIL_MS, 0L)

    fun isActive(context: Context): Boolean =
        FreeNationalWindow.isActive(currentUntilMs(context))

    fun updateFromConfig(context: Context, config: JSONObject?) {
        if (config == null || !config.has("freeNationalUntil")) return
        val value = config.optLong("freeNationalUntil", -1L)
        if (value < 0L) return
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putLong(KEY_UNTIL_MS, value).apply()
    }

    /** Test support. */
    fun clear(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().clear().commit()
    }
}
