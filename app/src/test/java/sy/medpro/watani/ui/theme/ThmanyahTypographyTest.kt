package sy.medpro.watani.ui.theme

import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
import org.junit.Test

/** 1.2.113: interface typography is Thmanyah with zero letter
 * spacing (spacing breaks Arabic letter joining); the question
 * font family stays Noto Sans Arabic. */
class ThmanyahTypographyTest {
    @Test
    fun interfaceStylesAreThmanyahUnspaced() {
        val styles = listOf(
            Typography.displayLarge, Typography.headlineMedium,
            Typography.titleLarge, Typography.titleMedium,
            Typography.bodyLarge, Typography.bodyMedium,
            Typography.labelLarge, Typography.labelSmall
        )
        styles.forEach { style ->
            assertEquals(ThmanyahFontFamily, style.fontFamily)
            assertEquals(0.sp, style.letterSpacing)
        }
        assertEquals(ThmanyahFontFamily, NotoKufiFontFamily)
    }
}
