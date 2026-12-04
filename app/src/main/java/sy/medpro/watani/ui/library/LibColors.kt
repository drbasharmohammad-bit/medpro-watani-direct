package sy.medpro.watani.ui.library

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// D1 (Wave-5 cluster 4, coordinator ruling): LibColors IS the
// Library palette — every literal sits inside `val <Name> =
// Color(0x…)`, where the property name already names the value;
// the literal is the design token's own definition (the
// SeasonalCream pattern in Color.kt, applied at the palette's
// definition site).
@Suppress("MagicNumber")
object LibColors {
    val Maroon = Color(0xFF5E1224)
    val MaroonDeep = Color(0xFF42091A)
    // 1.2.70 C9: ONE definition of this colour — the theme's
    // MaroonLight (#7A2233). The LibColors/FaColors copies are
    // aliases of it now, never a second literal to drift.
    val MaroonMid = sy.medpro.watani.ui.theme.MaroonLight
    val Gold = Color(0xFFC2A059)
    val GoldSoft = Color(0xFFE9D9B4)
    val GoldTint = Color(0xFFF7EFDC)
    /** Gold-family text colour on light tints (the CSS chip text). */
    val GoldText = Color(0xFF8A6D2F)
    val Bg = Color(0xFFFAF6F0)
    val Ink = Color(0xFF2B2320)
    val Muted = Color(0xFF8A7A6E)
    val Line = Color(0xFFEFE6DA)
    val Green = Color(0xFF2E7D5B)
    /** Play-circle background for a not-yet-downloaded video (.play). */
    val PlayTint = Color(0xFFF3E9E4)
    /** Chevron tint of the booklet strip (.chev). */
    val Chevron = Color(0xFFC9B894)
    /** Progress-bar label grey of the subject cards (.barlbl). */
    val BarLabel = Color(0xFFB4A696)
    /** Video-link box background of the booklet sheet (.vidlink). */
    val VidLinkBg = Color(0xFFFBF7F1)

    val MaroonBrush = Brush.linearGradient(listOf(MaroonDeep, Maroon))
    val GoldBrush = Brush.linearGradient(listOf(Color(0xFFD8BC7E), Gold))
}

/**
 * Design tokens + shared components for the enhanced Library UI
 * (build 1.2.37), transcribed from the approved models in
 * ~/workspace/library-ui-design/ (01-subjects / 02-subject /
 * 03-booklet-sheet + style.css). The values are IDENTICAL to the
 * First Aid tokens (ui/firstaid FaColors — same CSS), duplicated
 * here so the Library carries its own design file per the build
 * plan; if one side ever changes, change both.
 *
 *   --maroon #5E1224 · --maroon-deep #42091A · --gold #C2A059
 *   --gold-soft #E9D9B4 · --gold-tint #F7EFDC · --bg #FAF6F0
 *   --muted #8A7A6E · --line #EFE6DA · green #2E7D5B
 *   cards: clean, one soft shadow, no coloured frames
 *   headings: Noto Kufi Arabic · body: Noto Sans Arabic
 *
 * Dark mode follows the Fa* convention: maroon/gold accents stay,
 * page background and card surface follow the app theme.
 */
@Composable
fun libBackground(): Color = when {
    sy.medpro.watani.ui.theme.wataniGirlTheme() -> sy.medpro.watani.ui.theme.GirlBackground
    sy.medpro.watani.ui.theme.wataniDarkTheme() -> MaterialTheme.colorScheme.background
    else -> LibColors.Bg
}

/** Root fill for full Library-family screens: transparent in Girl
 *  mode so the root pink gradient shows (the approved models' page
 *  backdrop); identical to [libBackground] in the other modes. */
@Composable
fun libScreenBackground(): Color =
    if (sy.medpro.watani.ui.theme.wataniGirlTheme()) Color.Transparent else libBackground()

@Composable
fun libSurface(): Color =
    if (sy.medpro.watani.ui.theme.wataniDarkTheme()) MaterialTheme.colorScheme.surface else Color.White

@Composable
fun libHeading(): Color = when {
    sy.medpro.watani.ui.theme.wataniGirlTheme() -> LibColors.Maroon
    sy.medpro.watani.ui.theme.wataniDarkTheme() -> MaterialTheme.colorScheme.onSurface
    else -> LibColors.MaroonDeep
}

@Composable
fun libInk(): Color = when {
    sy.medpro.watani.ui.theme.wataniGirlTheme() -> LibColors.Maroon
    sy.medpro.watani.ui.theme.wataniDarkTheme() -> MaterialTheme.colorScheme.onSurface
    else -> LibColors.Ink
}

@Composable
fun libMuted(): Color = when {
    sy.medpro.watani.ui.theme.wataniGirlTheme() -> sy.medpro.watani.ui.theme.GirlSoftText
    sy.medpro.watani.ui.theme.wataniDarkTheme() -> MaterialTheme.colorScheme.onSurfaceVariant
    else -> LibColors.Muted
}

@Composable
fun libGoldTint(): Color = when {
    // Girl: the research-spec card colour #FDF3F5.
    sy.medpro.watani.ui.theme.wataniGirlTheme() -> sy.medpro.watani.ui.theme.GirlCardSurface
    sy.medpro.watani.ui.theme.wataniDarkTheme() -> sy.medpro.watani.ui.theme.DarkFeaturedContainer
    else -> LibColors.GoldTint
}

@Composable
fun libLine(): Color = when {
    sy.medpro.watani.ui.theme.wataniGirlTheme() -> sy.medpro.watani.ui.theme.GirlOutline
    sy.medpro.watani.ui.theme.wataniDarkTheme() -> sy.medpro.watani.ui.theme.DarkMaroonOutline
    else -> LibColors.Line
}

/** Gold-family TEXT ink on Library surfaces (mirrors faGoldText):
 *  the design's gold text in light/Girl mode; the lifted gold in
 *  dark mode — raw GoldText (#8A6D2F) measures ~2.9:1 on the dark
 *  charcoal surfaces. Never on gold/maroon containers. */
@Composable
fun libGoldText(): Color =
    if (sy.medpro.watani.ui.theme.wataniDarkTheme()) LibColors.Gold else LibColors.GoldText

/** Maroon-family emphasis ink on Library surfaces (mirrors
 *  faAccentText): the design's maroon in light/Girl mode; a light
 *  dusty rose in dark mode — #5E1224 itself is unreadable on the
 *  dark surfaces. Never on gold/maroon containers. */
@Suppress("MagicNumber") // the literal IS the design token this helper names
@Composable
fun libAccentText(): Color = when {
    sy.medpro.watani.ui.theme.wataniDarkTheme() -> Color(0xFFE3B7C2)
    else -> LibColors.Maroon
}
