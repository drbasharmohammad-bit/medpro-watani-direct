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
 */
enum class LauncherIconChoice { DEFAULT, SEASONAL }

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

    /** Re-decides from the STORED pack (post-config-refresh
     * state) and applies it. Called from
     * [AppVersionGate.refreshFromServer] right after the pack
     * is learned, so a window that opened or closed since the
     * last fetch flips the icon on this launch. */
    fun applyFromStoredPack(context: Context) {
        val choice = LauncherIconPolicy.choiceFor(
            SeasonalPackStore.currentPack(context),
            System.currentTimeMillis()
        )
        apply(context, choice)
    }

    fun apply(context: Context, choice: LauncherIconChoice) {
        try {
            val pm = context.packageManager
            val pkg = context.packageName
            val seasonalState = if (choice == LauncherIconChoice.SEASONAL) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }
            val defaultState = if (choice == LauncherIconChoice.SEASONAL) {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            }
            pm.setComponentEnabledSetting(
                ComponentName(pkg, ALIAS_SEASONAL),
                seasonalState,
                PackageManager.DONT_KILL_APP
            )
            pm.setComponentEnabledSetting(
                ComponentName(pkg, ALIAS_DEFAULT),
                defaultState,
                PackageManager.DONT_KILL_APP
            )
        } catch (_: Exception) {
            // Appearance only — a refused swap changes nothing.
        }
    }
}
