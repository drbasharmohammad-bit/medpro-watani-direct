package sy.medpro.watani.data

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/**
 * Seasonal launcher icon (build 1.2.70, package A3).
 *
 * The launcher entry exists TWICE in the manifest as
 * activity-aliases of MainActivity:
 *  - [ALIAS_DEFAULT] (enabled by default): the official icon,
 *    untouched — `@mipmap/ic_launcher`, the exact asset the app
 *    has always shipped.
 *  - [ALIAS_SEASONAL] (DISABLED by default): the SAME official
 *    artwork (`@drawable/ic_launcher_artwork`, byte-for-byte the
 *    official logo file) framed by a gold border with a corner
 *    badge — the logo itself is never redrawn or edited.
 *
 * Switching is bound to the seasonal pack's windows: while an
 * entry is in force AND that entry explicitly opted in with
 * `iconSeasonal: true`, the seasonal alias is the enabled one;
 * in every other state (no pack, pack off, outside every
 * window, an in-force entry WITHOUT the flag) the default
 * alias is enabled. The moment the window ends, the next
 * config refresh restores the original icon.
 *
 * Heroes extension (1.2.71): twelve more aliases carry the
 * «icon heroes» variants (see [HeroIcons]); an in-force entry
 * naming a known `iconVariant` enables that hero instead. The
 * default alias and the official logo resources are untouched
 * by all of this — heroes are additional aliases, never edits.
 */
enum class LauncherIconChoice { DEFAULT, SEASONAL }

/**
 * The «icon heroes» shelf (build 1.2.71, the doctor's approved
 * seasonal-icons exception): twelve M-character launcher icons
 * (the M alone, WITHOUT the gold plus — the official logo itself
 * is never modified and stays the default everywhere else). Each
 * variant is a real adaptive icon (resources generated from the
 * approved masters by scripts/generate_hero_icons.py) behind its
 * own activity-alias, disabled by default. The variant NAMES are
 * the contract the seasonal pack's `iconVariant` field speaks.
 */
object HeroIcons {

    /** Variant name → activity-alias class name (suffix). */
    val VARIANTS: Map<String, String> = linkedMapOf(
        "newyear" to "MainActivityHeroNewyear",
        "liberation" to "MainActivityHeroLiberation",
        "winter" to "MainActivityHeroWinter",
        "summer" to "MainActivityHeroSummer",
        "ramadan" to "MainActivityHeroRamadan",
        "eidfitr" to "MainActivityHeroEidfitr",
        "exam" to "MainActivityHeroExam",
        "nightstudy" to "MainActivityHeroNightstudy",
        "streak" to "MainActivityHeroStreak",
        "results" to "MainActivityHeroResults",
        "backtostudy" to "MainActivityHeroBacktostudy",
        "girl" to "MainActivityHeroGirl"
    )

    private const val PACKAGE = "sy.medpro.watani."

    fun isKnown(variant: String): Boolean = variant in VARIANTS

    fun aliasFor(variant: String): String = PACKAGE + VARIANTS.getValue(variant)

    fun allAliases(): List<String> = VARIANTS.values.map { PACKAGE + it }
}

/** The pure decision (unit-tested): which alias must be enabled
 * for a given pack state at a given moment. */
object LauncherIconPolicy {

    fun choiceFor(pack: SeasonalPack?, nowMs: Long): LauncherIconChoice {
        val entry = pack?.activeEntry(nowMs) ?: return LauncherIconChoice.DEFAULT
        return if (entry.iconSeasonal) {
            LauncherIconChoice.SEASONAL
        } else {
            LauncherIconChoice.DEFAULT
        }
    }

    /**
     * The exact alias to enable (1.2.71): a KNOWN hero variant
     * named by the in-force entry wins over the seasonal frame;
     * an unknown/absent name falls back to [choiceFor] (frame
     * when `iconSeasonal` is set, the official default
     * otherwise). Outside every window the answer is always the
     * default alias, so the official icon returns the moment a
     * window ends.
     */
    fun aliasFor(pack: SeasonalPack?, nowMs: Long): String {
        val entry = pack?.activeEntry(nowMs)
            ?: return LauncherIconSwitcher.ALIAS_DEFAULT
        val variant = entry.iconVariant?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
        if (variant != null && HeroIcons.isKnown(variant)) {
            return HeroIcons.aliasFor(variant)
        }
        return if (choiceFor(pack, nowMs) == LauncherIconChoice.SEASONAL) {
            LauncherIconSwitcher.ALIAS_SEASONAL
        } else {
            LauncherIconSwitcher.ALIAS_DEFAULT
        }
    }
}

/**
 * Applies [LauncherIconPolicy] to the system: enables the
 * chosen alias and disables the other, with DONT_KILL_APP so
 * the running process is never restarted by an icon swap.
 * Best-effort by design — an icon is appearance only, so any
 * platform refusal leaves the current icon as it is and never
 * surfaces an error.
 */
object LauncherIconSwitcher {

    const val ALIAS_DEFAULT = "sy.medpro.watani.MainActivityDefault"
    const val ALIAS_SEASONAL = "sy.medpro.watani.MainActivitySeasonal"

    /** Every launcher alias the switcher owns: exactly one of
     * them is enabled at any time. */
    fun allAliases(): List<String> =
        listOf(ALIAS_DEFAULT, ALIAS_SEASONAL) + HeroIcons.allAliases()

    /** Re-decides from the STORED pack (post-config-refresh
     * state) and applies it. Called from
     * [AppVersionGate.refreshFromServer] right after the pack
     * is learned, so a window that opened or closed since the
     * last fetch flips the icon on this launch. */
    fun applyFromStoredPack(context: Context) {
        val alias = LauncherIconPolicy.aliasFor(
            SeasonalPackStore.currentPack(context),
            System.currentTimeMillis()
        )
        apply(context, alias)
    }

    /** Enables exactly [aliasToEnable] and disables every other
     * alias, with DONT_KILL_APP so the running process is never
     * restarted by an icon swap. */
    fun apply(context: Context, aliasToEnable: String) {
        try {
            val pm = context.packageManager
            val pkg = context.packageName
            for (alias in allAliases()) {
                val state = if (alias == aliasToEnable) {
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                } else {
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                }
                pm.setComponentEnabledSetting(
                    ComponentName(pkg, alias),
                    state,
                    PackageManager.DONT_KILL_APP
                )
            }
        } catch (_: Exception) {
            // Appearance only — a refused swap changes nothing.
        }
    }
}
