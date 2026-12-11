package sy.medpro.watani.ui.newtools

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.SuccessGreen

/**
 * 1.2.83 — the four tools use the app's own MaterialTheme
 * (maroon/gold identity, light/dark/girl modes) instead of
 * separate dark visual worlds (owner order 2026-12-11).
 * [appToolTheme] derives every colour from the current
 * colorScheme plus the app's gold/success accents, so the
 * tools always match the rest of the app.
 */

internal object ToolPalette {
    /** Case-intro preview length in the case list. */
    const val IntroPreviewChars = 120

    /** Width reserved in the scaffold header when no points chip shows (lessons). */
    val ScoreChipPlaceholder = 72.dp

    /** Fully rounded corner for the solved badge chip. */
    const val BadgeCornerPercent = 50
}

data class NewToolTheme(
    val background: Color,
    val paper: Color,
    val paperText: Color,
    val accent: Color,
    val gold: Color,
    val danger: Color,
    val good: Color,
    val onDark: Color,
    val mutedOnDark: Color,
    val surfaceVariant: Color,
    val outline: Color
)

/** The tools' theme: the app's own MaterialTheme colours. */
@Composable
fun appToolTheme(): NewToolTheme {
    val scheme = MaterialTheme.colorScheme
    return NewToolTheme(
        background = scheme.background,
        paper = scheme.surface,
        paperText = scheme.onSurface,
        accent = scheme.primary,
        gold = GoldAccent,
        danger = scheme.error,
        good = SuccessGreen,
        onDark = scheme.onBackground,
        mutedOnDark = scheme.onSurfaceVariant,
        surfaceVariant = scheme.surfaceVariant,
        outline = scheme.outline
    )
}
