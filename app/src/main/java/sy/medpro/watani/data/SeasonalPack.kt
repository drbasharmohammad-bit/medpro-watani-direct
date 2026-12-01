package sy.medpro.watani.data

import org.json.JSONObject
import java.io.File

/**
 * Server-driven seasonal appearance pack (build 1.2.68, the
 * doctor's order: built ONCE into the app, afterwards switched
 * entirely from the gateway — no app update per season).
 *
 * The gateway serves the pack as the `seasonalPack` object of
 * GET /v1/config (app_config key `seasonal_pack`, owner-edited
 * from the admin panel's «المظهر الموسمي» card and validated by
 * the gateway before storage). Shape:
 *
 *   { "enabled": true,
 *     "animationUrl": "https://…/intro.json",   (Lottie, optional)
 *     "imageUrl": "https://…/banner.png",       (optional)
 *     "greetingText": "…",                      (optional)
 *     "startAt": 1735689600000, "endAt": 1736294400000 }
 *
 * Appearance ONLY — no behaviour, no data, no gating: inside the
 * window the intro plays the pack's animation over the default
 * brand intro and Home carries its banner/greeting; outside the
 * window (or when the pack is absent, disabled, malformed, or
 * its assets failed to download) the app is pixel-for-pixel the
 * default. The window is inclusive at both ends, in epoch
 * milliseconds, exactly as the panel sends it.
 */
data class SeasonalPack(
    val enabled: Boolean,
    val animationUrl: String,
    val imageUrl: String,
    val greetingText: String,
    val startMs: Long,
    val endMs: Long
) {
    fun isActiveAt(nowMs: Long): Boolean =
        enabled && startMs > 0L && endMs >= startMs && nowMs in startMs..endMs

    /** Identity of the pack's asset set: any field change means
     * the cached files belong to another pack and are refetched. */
    fun fingerprint(): String =
        listOf(animationUrl, imageUrl, greetingText, startMs, endMs, enabled)
            .joinToString("|")

    fun toJson(): JSONObject = JSONObject()
        .put("enabled", enabled)
        .put("animationUrl", animationUrl)
        .put("imageUrl", imageUrl)
        .put("greetingText", greetingText)
        .put("startAt", startMs)
        .put("endAt", endMs)

    companion object {
        private const val MAX_GREETING = 300
        private const val MAX_URL = 1000

        /** Parses the `seasonalPack` object out of a GET
         * /v1/config body. Null when the field is absent or the
         * object is malformed in any way — a bad pack must read
         * as NO pack, never as a crash or a half-applied look. */
        fun parse(config: JSONObject?): SeasonalPack? {
            val obj = config?.optJSONObject("seasonalPack") ?: return null
            return fromJson(obj)
        }

        /** Parses one pack object (also the stored-prefs shape). */
        fun fromJson(obj: JSONObject?): SeasonalPack? {
            if (obj == null) return null
            val animationUrl = obj.optString("animationUrl", "").trim()
            val imageUrl = obj.optString("imageUrl", "").trim()
            val greeting = obj.optString("greetingText", "").trim()
            if (animationUrl.length > MAX_URL || imageUrl.length > MAX_URL) return null
            if (animationUrl.isNotEmpty() && !animationUrl.startsWith("https://")) return null
            if (imageUrl.isNotEmpty() && !imageUrl.startsWith("https://")) return null
            if (greeting.length > MAX_GREETING) return null
            val startMs = obj.optLong("startAt", 0L)
            val endMs = obj.optLong("endAt", 0L)
            if (startMs <= 0L || endMs < startMs) return null
            val enabled = obj.optBoolean("enabled", false)
            // An enabled pack with nothing to show is no pack.
            if (enabled && animationUrl.isEmpty() && imageUrl.isEmpty() &&
                greeting.isEmpty()
            ) {
                return null
            }
            return SeasonalPack(
                enabled = enabled,
                animationUrl = animationUrl,
                imageUrl = imageUrl,
                greetingText = greeting,
                startMs = startMs,
                endMs = endMs
            )
        }
    }
}

/** What the UI layers render: the default look, or the active
 * pack with whichever of its assets are actually on disk. */
sealed interface SeasonalAppearance {
    object Default : SeasonalAppearance
    class Active(
        val pack: SeasonalPack,
        val animationFile: File?,
        val imageFile: File?
    ) : SeasonalAppearance
}

/**
 * The pure appearance decision (Layer-3 tested): ACTIVE only
 * inside the pack's window and only when at least one visible
 * element exists (a downloaded animation, a downloaded image,
 * or a greeting text). A pack whose downloads failed resolves
 * to Default — entry is never blocked and never half-themed.
 */
object SeasonalAppearancePolicy {

    fun resolve(
        pack: SeasonalPack?,
        nowMs: Long,
        animationFile: File?,
        imageFile: File?
    ): SeasonalAppearance {
        if (pack == null || !pack.isActiveAt(nowMs)) return SeasonalAppearance.Default
        val anim = animationFile?.takeIf {
            pack.animationUrl.isNotEmpty() && it.exists() && it.length() > 0L
        }
        val img = imageFile?.takeIf {
            pack.imageUrl.isNotEmpty() && it.exists() && it.length() > 0L
        }
        if (anim == null && img == null && pack.greetingText.isEmpty()) {
            return SeasonalAppearance.Default
        }
        return SeasonalAppearance.Active(pack, anim, img)
    }
}
