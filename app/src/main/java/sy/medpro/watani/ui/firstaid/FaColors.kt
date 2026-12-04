package sy.medpro.watani.ui.firstaid

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// D1 (Wave-5 cluster 4, coordinator ruling): FaColors IS the
// First Aid palette — every literal sits inside `val <Name> =
// Color(0x…)`, where the property name already names the value;
// the literal is the design token's own definition (the
// SeasonalCream pattern in Color.kt, applied at the palette's
// definition site).
@Suppress("MagicNumber")
object FaColors {
    val Maroon = Color(0xFF5E1224)
    val MaroonDeep = Color(0xFF42091A)
    // 1.2.70 C9: alias of the theme's single definition
    // (MaroonLight, #7A2233) — see LibColors.
    val MaroonMid = sy.medpro.watani.ui.theme.MaroonLight
    val Gold = Color(0xFFC2A059)
    val GoldSoft = Color(0xFFE9D9B4)
    val GoldTint = Color(0xFFF7EFDC)
    val GoldText = Color(0xFF8A6D2F)
    val GoldDeepText = Color(0xFF6E5518)
    val Bg = Color(0xFFFAF6F0)
    val Ink = Color(0xFF2B2320)
    val Muted = Color(0xFF8A7A6E)
    val Line = Color(0xFFEFE6DA)
    val Green = Color(0xFF2E7D5B)
    val GreenTint = Color(0xFFEAF4EE)
    val Red = Color(0xFFB3402E)
    val RedTint = Color(0xFFFAEEEA)
    val ChipCodeBg = Color(0xFFF3E9E4)
    val HeroTextSoft = Color(0xFFEBD9C8)

    /** Maroon gradient of the hero / primary buttons (150deg in CSS). */
    val MaroonBrush = Brush.linearGradient(listOf(Maroon, MaroonDeep))
    val MaroonMidBrush = Brush.linearGradient(listOf(MaroonMid, Maroon))
    val GoldBrush = Brush.linearGradient(listOf(Color(0xFFD8BC7E), Gold))
}

/**
 * The approved First Aid design system (build 1.2.36, merge phase 5),
 * transcribed 1:1 from ~/workspace/firstaid-design/style.css — the five
 * approved models (01-home … 05-reference) are the visual contract:
 *
 *   --maroon #5E1224 · --maroon-deep #42091A · --maroon-mid #7A2233
 *   --gold #C2A059 · --gold-soft #E9D9B4 · --gold-tint #F7EFDC
 *   --bg #FAF6F0 · --surface #FFFFFF · --ink #2B2320 · --muted #8A7A6E
 *   --line #EFE6DA · --green #2E7D5B / --green-tint #EAF4EE
 *   --red #B3402E / --red-tint #FAEEEA
 *   cards: radius 22, soft shadow (no thick coloured frames, ever)
 *   headings: Noto Kufi Arabic · body: Noto Sans Arabic
 *
 * Dark mode keeps the same maroon/gold accents (they read on dark);
 * only the page background and card surface follow the app theme so
 * the section never glares against a dark app.
 */
/** Page background: the design's warm ivory in light mode, the app's
 * own background in dark mode. */
@Composable
fun faBackground(): Color = when {
    sy.medpro.watani.ui.theme.wataniGirlTheme() -> sy.medpro.watani.ui.theme.GirlBackground
    sy.medpro.watani.ui.theme.wataniDarkTheme() -> MaterialTheme.colorScheme.background
    else -> FaColors.Bg
}

/** Root fill for full First Aid screens: transparent in Girl mode so
 *  the root pink gradient shows; identical to [faBackground] otherwise. */
@Composable
fun faScreenBackground(): Color =
    if (sy.medpro.watani.ui.theme.wataniGirlTheme()) Color.Transparent else faBackground()

/** Card surface: white per the design in light mode; theme surface in dark. */
@Composable
fun faSurface(): Color =
    if (sy.medpro.watani.ui.theme.wataniDarkTheme()) MaterialTheme.colorScheme.surface else Color.White

/** Primary ink for headings: maroon-deep in light mode per the design,
 * theme onSurface in dark mode (maroon-deep is unreadable on dark). */
@Composable
fun faHeading(): Color = when {
    sy.medpro.watani.ui.theme.wataniGirlTheme() -> FaColors.Maroon
    sy.medpro.watani.ui.theme.wataniDarkTheme() -> MaterialTheme.colorScheme.onSurface
    else -> FaColors.MaroonDeep
}

/** Body ink. */
@Composable
fun faInk(): Color = when {
    sy.medpro.watani.ui.theme.wataniGirlTheme() -> FaColors.Maroon
    sy.medpro.watani.ui.theme.wataniDarkTheme() -> MaterialTheme.colorScheme.onSurface
    else -> FaColors.Ink
}

/** Secondary text: the design's warm muted in light mode. */
@Composable
fun faMuted(): Color = when {
    sy.medpro.watani.ui.theme.wataniGirlTheme() -> sy.medpro.watani.ui.theme.GirlSoftText
    sy.medpro.watani.ui.theme.wataniDarkTheme() -> MaterialTheme.colorScheme.onSurfaceVariant
    else -> FaColors.Muted
}

@Composable
fun faGoldTint(): Color = when {
    sy.medpro.watani.ui.theme.wataniGirlTheme() -> sy.medpro.watani.ui.theme.GirlCardSurface
    sy.medpro.watani.ui.theme.wataniDarkTheme() -> sy.medpro.watani.ui.theme.DarkFeaturedContainer
    else -> FaColors.GoldTint
}

@Composable
fun faGoldText(): Color =
    if (sy.medpro.watani.ui.theme.wataniDarkTheme()) FaColors.Gold else FaColors.GoldText

@Composable
fun faGoldDeepText(): Color =
    if (sy.medpro.watani.ui.theme.wataniDarkTheme()) FaColors.GoldSoft else FaColors.GoldDeepText

@Composable
fun faChipCodeBg(): Color = when {
    sy.medpro.watani.ui.theme.wataniGirlTheme() -> sy.medpro.watani.ui.theme.GirlSurfaceVariant
    sy.medpro.watani.ui.theme.wataniDarkTheme() -> sy.medpro.watani.ui.theme.DarkMaroonSurfaceVariant
    else -> FaColors.ChipCodeBg
}
