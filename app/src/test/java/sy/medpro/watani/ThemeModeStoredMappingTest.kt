package sy.medpro.watani

import org.junit.Assert.assertEquals
import org.junit.Test
import sy.medpro.watani.ui.theme.ThemeMode
import sy.medpro.watani.ui.theme.storedValue
import sy.medpro.watani.ui.theme.themeModeFromStored

/**
 * Unit — the appearance-mode persistence mapping (build 1.2.66).
 * The stored «theme_mode» value wins; the legacy «dark» boolean is
 * the fallback for installs that predate the key, so an upgrading
 * dark-mode student lands in DARK (never silently in light), and
 * every mode round-trips through its stored value.
 */
class ThemeModeStoredMappingTest {

    @Test
    fun explicitStoredValuesWin() {
        assertEquals(ThemeMode.GIRL, themeModeFromStored("girl", legacyDark = false))
        assertEquals(ThemeMode.GIRL, themeModeFromStored("girl", legacyDark = true))
        assertEquals(ThemeMode.DARK, themeModeFromStored("dark", legacyDark = false))
        assertEquals(ThemeMode.LIGHT, themeModeFromStored("light", legacyDark = true))
    }

    @Test
    fun legacyBooleanIsTheFallback() {
        assertEquals(ThemeMode.DARK, themeModeFromStored(null, legacyDark = true))
        assertEquals(ThemeMode.LIGHT, themeModeFromStored(null, legacyDark = false))
        assertEquals(ThemeMode.DARK, themeModeFromStored("bogus", legacyDark = true))
        assertEquals(ThemeMode.LIGHT, themeModeFromStored("", legacyDark = false))
    }

    @Test
    fun everyModeRoundTripsThroughItsStoredValue() {
        for (mode in ThemeMode.values()) {
            assertEquals(mode, themeModeFromStored(mode.storedValue(), legacyDark = false))
            assertEquals(mode, themeModeFromStored(mode.storedValue(), legacyDark = true))
        }
    }
}
