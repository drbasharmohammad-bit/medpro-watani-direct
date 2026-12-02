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
 * the gateway before storage). The pack is a SERIES OF DATED
 * ENTRIES (the doctor's Liberation Day ruling: 5–8 Dec 2026,
 * one entry per day — الوفاء / الذكرى / النصر / اليوم الوطني —
 * each with its own animation, banner and greeting):
 *
 *   { "enabled": true,
 *     "entries": [
 *       { "animationUrl": "https://…/day1.json",
 *         "imageUrl": "https://…/day1.png",
 *         "greetingText": "…",
 *         "durationMs": 4500,
 *         "startAt": 1796446800000, "endAt": 1796533199999 },
 *       … ] }
 *
 * `durationMs` is optional (1.2.69): the owner-set stay of the
 * entry screen while this entry is in force — see
 * [BrandIntroTiming] for the fallback chain when it is absent.
 *
 * The entry whose window contains «now» is the look of the
 * moment; outside every window the appearance is the default,
 * automatically. (A legacy single-entry shape — flat
 * animationUrl/imageUrl/greetingText/startAt/endAt fields — is
 * still parsed as a one-entry pack.)
 *
 * Appearance ONLY — no behaviour, no data, no gating, and the
 * ENTRY SCREEN ONLY (the doctor's explicit correction: nothing
 * inside the app changes): inside an entry's window the intro
 * plays its animation over the default brand intro; when the
 * pack is absent, disabled, malformed, or its animation failed
 * to download, the app is pixel-for-pixel the default. Windows are
 * inclusive at both ends, in epoch milliseconds, exactly as
 * the panel sends them.
 */
data class SeasonalEntry(
    val animationUrl: String,
    val imageUrl: String,
    val greetingText: String,
    val startMs: Long,
    val endMs: Long,
    /** Owner-set intro stay for this entry, in milliseconds
     * (1.2.69 amendment: the duration is FLEXIBLE, read from
     * the entry itself — not fixed in code). 0 = absent; the
     * intro then falls back to the animation's measured
     * duration, then to the default stay (BrandIntroTiming).
     * Deliberately NOT part of [fingerprint]: it changes no
     * asset, so a duration-only edit must not refetch files. */
    val durationMs: Long = 0L,
    /** Seasonal launcher icon opt-in (1.2.70, package A3): only
     * an entry that EXPLICITLY carries `iconSeasonal: true`
     * may switch the launcher icon to the seasonal alias while
     * its window is in force (see [LauncherIconPolicy]). Absent
     * or false = the icon NEVER switches for this entry. Also
     * deliberately NOT part of [fingerprint]: it changes no
     * entry-screen asset. */
    val iconSeasonal: Boolean = false,
    /** Hero icon variant (1.2.71, the doctor's approved «icon
     * heroes» shelf): the in-force entry may NAME one of the
     * built-in M-character icon variants (see [HeroIcons]) —
     * e.g. "winter". A known variant wins over the [iconSeasonal]
     * frame; an unknown name is ignored (falls back to the
     * frame/default), never a crash and never a blank icon. Also
     * deliberately NOT part of [fingerprint]: it changes no
     * entry-screen asset. */
    val iconVariant: String? = null
) {
    fun isActiveAt(nowMs: Long): Boolean =
        startMs > 0L && endMs >= startMs && nowMs in startMs..endMs

    /** Identity of this entry's asset set: any field change
     * means cached files belong to another entry version and
     * are refetched. Also names the entry's cache directory. */
    fun fingerprint(): String =
        listOf(animationUrl, imageUrl, greetingText, startMs, endMs)
            .joinToString("|")

    fun cacheKey(): String =
        Integer.toHexString(fingerprint().hashCode())

    fun toJson(): JSONObject = JSONObject()
        .put("animationUrl", animationUrl)
        .put("imageUrl", imageUrl)
        .put("greetingText", greetingText)
        .put("startAt", startMs)
        .put("endAt", endMs)
        .put("durationMs", durationMs)
        .put("iconSeasonal", iconSeasonal)
        .put("iconVariant", iconVariant ?: JSONObject.NULL)

    companion object {
        private const val MAX_GREETING = 300
        private const val MAX_URL = 1000

        /** Parses one entry object; null when malformed in any
         * way — a bad entry reads as NO entry, never a crash.
         * Validation guard clauses are the readable shape here. */
        @Suppress("ReturnCount")
        fun fromJson(obj: JSONObject?): SeasonalEntry? {
            if (obj == null) return null
            val animationUrl = obj.optString("animationUrl", "").trim()
            val imageUrl = obj.optString("imageUrl", "").trim()
            val greeting = obj.optString("greetingText", "").trim()
            if (animationUrl.length > MAX_URL || imageUrl.length > MAX_URL) return null
            if (animationUrl.isNotEmpty() && !animationUrl.startsWith("https://")) {
                return null
            }
            if (imageUrl.isNotEmpty() && !imageUrl.startsWith("https://")) return null
            if (greeting.length > MAX_GREETING) return null
            val startMs = obj.optLong("startAt", 0L)
            val endMs = obj.optLong("endAt", 0L)
            if (startMs <= 0L || endMs < startMs) return null
            // Optional owner-set intro stay: only a positive
            // value is a setting; anything else reads as absent
            // (it never invalidates the entry itself).
            val durationMs = obj.optLong("durationMs", 0L).takeIf { it > 0L } ?: 0L
            // Seasonal icon opt-in (1.2.70, A3): only an explicit
            // JSON true counts — anything else is "not requested".
            val iconSeasonal = obj.optBoolean("iconSeasonal", false)
            // Hero icon variant (1.2.71): a plain name string;
            // blank/absent/non-string reads as "not requested".
            // Whether the name is a KNOWN variant is the icon
            // policy's call (LauncherIconPolicy), not the parser's.
            val iconVariant = obj.optString("iconVariant", "")
                .trim().takeIf { it.isNotEmpty() }
            // Entry-screen-only scope (the doctor's correction,
            // 1.2.68): an entry without an entry animation can
            // never show anything — image/greeting fields are
            // carried as inert metadata only.
            if (animationUrl.isEmpty()) return null
            return SeasonalEntry(
                animationUrl, imageUrl, greeting, startMs, endMs, durationMs, iconSeasonal,
                iconVariant
            )
        }
    }
}

/** The whole pack: an on/off switch plus its dated entries. */
data class SeasonalPack(
    val enabled: Boolean,
    val entries: List<SeasonalEntry>
) {
    /** The entry in force at [nowMs] (first matching window),
     * or null outside every window / when the pack is off. */
    fun activeEntry(nowMs: Long): SeasonalEntry? {
        if (!enabled) return null
        return entries.firstOrNull { it.isActiveAt(nowMs) }
    }

    fun toJson(): JSONObject {
        val arr = org.json.JSONArray()
        for (entry in entries) arr.put(entry.toJson())
        return JSONObject().put("enabled", enabled).put("entries", arr)
    }

    companion object {
        private const val MAX_ENTRIES = 12

        /** Parses the `seasonalPack` object out of a GET
         * /v1/config body (or the stored-prefs shape). Null when
         * the field is absent, the pack holds no valid entry, or
         * it is disabled with nothing to keep — a bad pack reads
         * as NO pack. A disabled-but-valid pack still parses (its
         * entries stay stored for the owner's next switch-on). */
        fun parse(config: JSONObject?): SeasonalPack? {
            val obj = config?.optJSONObject("seasonalPack") ?: return null
            return fromJson(obj)
        }

        fun fromJson(obj: JSONObject?): SeasonalPack? {
            if (obj == null) return null
            val enabled = obj.optBoolean("enabled", false)
            val entries = mutableListOf<SeasonalEntry>()
            val arr = obj.optJSONArray("entries")
            if (arr != null) {
                for (i in 0 until minOf(arr.length(), MAX_ENTRIES)) {
                    SeasonalEntry.fromJson(arr.optJSONObject(i))?.let { entries += it }
                }
            } else {
                // Legacy flat shape: one entry spanning the window.
                SeasonalEntry.fromJson(obj)?.let { entries += it }
            }
            return if (entries.isEmpty()) null else SeasonalPack(enabled = enabled, entries = entries)
        }
    }
}

/** What the entry screen renders: the default intro, or the
 * active entry with its animation file on disk. (The seasonal
 * pack touches the ENTRY screen only — nothing inside the app
 * changes, per the doctor's explicit correction.) */
sealed interface SeasonalAppearance {
    object Default : SeasonalAppearance
    class Active(
        val entry: SeasonalEntry,
        val animationFile: File,
        /** 1.2.70 S2: the animation's duration as stored beside
         * the cached file at cache time (SeasonalAssetCache) —
         * the intro's stay chain reads this instead of parsing
         * the whole Lottie file on the main thread. Null = not
         * stored; the chain falls back exactly as before. */
        val animationDurationMs: Long? = null
    ) : SeasonalAppearance
}

/**
 * The pure appearance decision (Layer-3 tested): ACTIVE only
 * inside an entry's window and only when at least one visible
 * element exists (a downloaded animation, a downloaded image,
 * or a greeting text). An entry whose downloads failed resolves
 * to Default — entry is never blocked and never half-themed.
 */
object SeasonalAppearancePolicy {

    fun resolve(
        pack: SeasonalPack?,
        nowMs: Long,
        animationFile: File?,
        storedAnimationDurationMs: Long? = null
    ): SeasonalAppearance {
        val entry = pack?.activeEntry(nowMs)
        val anim = animationFile?.takeIf { it.exists() && it.length() > 0L }
        return if (entry == null || anim == null) {
            SeasonalAppearance.Default
        } else {
            SeasonalAppearance.Active(entry, anim, storedAnimationDurationMs)
        }
    }
}
