package sy.medpro.watani.ui.newtools

import androidx.compose.ui.graphics.Color
import sy.medpro.watani.data.NewToolKind

/**
 * 1.2.83 — the four tools' visual worlds (DESIGN.md §7).
 * Every colour literal lives in [ToolPalette] under a name;
 * the themes below only reference those names.
 */

// 1.2.83 detekt cleanup: the hex literals ARE the palette —
// each sits in a named `val <Name> = Color(0x…)` where the
// property name already names the value (same pattern as
// EcgStripView's grid pair).
@Suppress("MagicNumber")
internal object ToolPalette {
    // Shared accents
    val Gold = Color(0xFFC9A227)
    val OnDark = Color(0xFFF5F5F5)
    val PaperCream = Color(0xFFF5EFE0)
    val GoodGreen = Color(0xFF2E7D32)
    val GoodGreenLight = Color(0xFF43A047)
    val DangerRed = Color(0xFFD32F2F)

    // Forensic
    val ForensicBackground = Color(0xFF1A1A22)
    val ForensicPaperText = Color(0xFF2A2118)
    val ForensicAccent = Color(0xFF7A1F2B)
    val ForensicDanger = Color(0xFFB3261E)
    val ForensicMuted = Color(0xFFB0AFA8)

    // Outbreak
    val OutbreakBackground = Color(0xFF1E2A33)
    val OutbreakPaper = Color(0xFFF2F5F7)
    val OutbreakPaperText = Color(0xFF1B2A33)
    val OutbreakAccent = Color(0xFF0E7C7B)
    val OutbreakDanger = Color(0xFFC62828)
    val OutbreakMuted = Color(0xFF9FB2BD)

    // Poison
    val PoisonBackground = Color(0xFF0E1B2E)
    val PoisonPaper = Color(0xFFEAF1F8)
    val PoisonPaperText = Color(0xFF12233A)
    val PoisonAccent = Color(0xFF1565C0)
    val PoisonMuted = Color(0xFF93A7BC)

    // Radiology
    val RadiologyBackground = Color(0xFF0B0E11)
    val RadiologyPaperText = Color(0xFF1C1C1C)
    val RadiologyMuted = Color(0xFF9AA0A6)

    // Shared dark surfaces + muted text used by the player screens
    val ChipInk = Color(0xFF1A1A1A)
    val TrackInactive = Color(0xFF555555)
    val DarkSurface = Color(0xFF23232E)
    val DarkSurfaceRaised = Color(0xFF2E2E3A)
    val IntroMuted = Color(0xFF666666)
    val AttributionMuted = Color(0xFF777777)
    val OptionOnPaper = Color(0xFFE8E0CC)

    /** Case-intro preview length in the case list. */
    const val IntroPreviewChars = 120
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
    val mutedOnDark: Color
)

val FORENSIC_THEME = NewToolTheme(
    background = ToolPalette.ForensicBackground,
    paper = ToolPalette.PaperCream,
    paperText = ToolPalette.ForensicPaperText,
    accent = ToolPalette.ForensicAccent,
    gold = ToolPalette.Gold,
    danger = ToolPalette.ForensicDanger,
    good = ToolPalette.GoodGreen,
    onDark = ToolPalette.OnDark,
    mutedOnDark = ToolPalette.ForensicMuted
)

val OUTBREAK_THEME = NewToolTheme(
    background = ToolPalette.OutbreakBackground,
    paper = ToolPalette.OutbreakPaper,
    paperText = ToolPalette.OutbreakPaperText,
    accent = ToolPalette.OutbreakAccent,
    gold = ToolPalette.Gold,
    danger = ToolPalette.OutbreakDanger,
    good = ToolPalette.GoodGreen,
    onDark = ToolPalette.OnDark,
    mutedOnDark = ToolPalette.OutbreakMuted
)

val POISON_THEME = NewToolTheme(
    background = ToolPalette.PoisonBackground,
    paper = ToolPalette.PoisonPaper,
    paperText = ToolPalette.PoisonPaperText,
    accent = ToolPalette.PoisonAccent,
    gold = ToolPalette.Gold,
    danger = ToolPalette.DangerRed,
    good = ToolPalette.GoodGreenLight,
    onDark = ToolPalette.OnDark,
    mutedOnDark = ToolPalette.PoisonMuted
)

val RADIOLOGY_THEME = NewToolTheme(
    background = ToolPalette.RadiologyBackground,
    paper = ToolPalette.PaperCream,
    paperText = ToolPalette.RadiologyPaperText,
    accent = ToolPalette.Gold,
    gold = ToolPalette.Gold,
    danger = ToolPalette.DangerRed,
    good = ToolPalette.GoodGreenLight,
    onDark = ToolPalette.OnDark,
    mutedOnDark = ToolPalette.RadiologyMuted
)

fun themeFor(kind: NewToolKind): NewToolTheme = when (kind) {
    NewToolKind.FORENSIC -> FORENSIC_THEME
    NewToolKind.OUTBREAK -> OUTBREAK_THEME
    NewToolKind.POISON -> POISON_THEME
    NewToolKind.RADIOLOGY -> RADIOLOGY_THEME
}
