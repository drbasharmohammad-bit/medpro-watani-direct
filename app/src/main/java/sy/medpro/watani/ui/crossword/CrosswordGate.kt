package sy.medpro.watani.ui.crossword

import android.content.Context
import org.json.JSONObject
import sy.medpro.watani.data.WorkerAppConfig
import sy.medpro.watani.data.fetchAppConfig

/**
 * مفتاح الإطفاء من السيرفر: the game rides the app's existing
 * public config channel (GET /v1/config, the same payload that
 * carries minVersion / payment mode). The server stops the game
 * for everyone — no app update — by publishing either
 * `"crosswordEnabled": false` or `"crossword": {"enabled": false}`.
 *
 * Semantics, mirroring the other config values: an explicit
 * false disables; a missing field (the server has not published
 * the key yet) or an unreachable server keeps the last known
 * state, and a never-learned install starts enabled so the
 * owner's private test works before the key exists server-side.
 * The learned value is cached, so a disabled game stays disabled
 * offline until the server re-enables it.
 */
object CrosswordGate {

    private const val PREFS = "crossword_gate"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_LEARNED = "learned"

    /** Last known state; enabled when never learned. */
    fun cachedEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return if (prefs.getBoolean(KEY_LEARNED, false)) {
            prefs.getBoolean(KEY_ENABLED, true)
        } else {
            true
        }
    }

    /**
     * The config's verdict: false only on an explicit disable,
     * true on an explicit enable, null when the payload says
     * nothing about the game (keep the last known state).
     */
    fun parseEnabled(config: JSONObject?): Boolean? {
        val nested = config?.optJSONObject("crossword")
        return when {
            config == null -> null
            config.has("crosswordEnabled") -> config.optBoolean("crosswordEnabled", true)
            nested != null && nested.has("enabled") -> nested.optBoolean("enabled", true)
            else -> null
        }
    }

    /** Refreshes from the server and returns the state to show. */
    suspend fun refresh(context: Context): Boolean {
        val verdict = parseEnabled(WorkerAppConfig.fetchAppConfig())
        if (verdict != null) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putBoolean(KEY_LEARNED, true)
                .putBoolean(KEY_ENABLED, verdict)
                .apply()
            return verdict
        }
        return cachedEnabled(context)
    }
}
