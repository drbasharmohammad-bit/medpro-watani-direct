package sy.medpro.watani.ui.host

import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import sy.medpro.watani.ui.theme.ThemeMode
import sy.medpro.watani.ui.theme.storedValue
import sy.medpro.watani.ui.theme.themeModeFromStored

/** The appearance-mode state of MainActivity (1.2.66): the mode
 * itself plus its persisting apply lambda. */
internal class ThemeModeState(
    initial: ThemeMode,
    val apply: (ThemeMode) -> Unit
) {
    var mode: ThemeMode by mutableStateOf(initial)
}

/** Appearance mode (1.2.66): light / dark / «Girl». The stored
 * «theme_mode» wins; the legacy «dark» boolean is the fallback
 * and is kept in sync on every change (the home-screen widget
 * reads it too). Switching is instant and fully reversible from
 * the drawer's picker — the mode is an appearance layer only. */
@Composable
internal fun rememberThemeModeState(prefs: SharedPreferences): ThemeModeState {
    val state = remember {
        ThemeModeState(
            initial = themeModeFromStored(
                prefs.getString("theme_mode", null),
                prefs.getBoolean("dark", false)
            ),
            apply = { mode ->
                prefs.edit()
                    .putString("theme_mode", mode.storedValue())
                    .putBoolean("dark", mode == ThemeMode.DARK)
                    .apply()
            }
        )
    }
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { sharedPreferences, key ->
            if (key == "dark" || key == "theme_mode") {
                state.mode = themeModeFromStored(
                    sharedPreferences.getString("theme_mode", null),
                    sharedPreferences.getBoolean("dark", false)
                )
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose {
            prefs.unregisterOnSharedPreferenceChangeListener(listener)
        }
    }
    return state
}
