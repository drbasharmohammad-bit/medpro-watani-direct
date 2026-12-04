package sy.medpro.watani.ui.firstaid

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Text on [faChipCodeBg] (unit-code chips): maroon on the light tint,
 * gold-soft on the dark tint. */
@Composable
fun faCodeText(): Color =
    if (sy.medpro.watani.ui.theme.wataniDarkTheme()) FaColors.GoldSoft else FaColors.Maroon

@Suppress("MagicNumber") // the literal IS the design token this helper names
@Composable
fun faGreenTint(): Color =
    if (sy.medpro.watani.ui.theme.wataniDarkTheme()) Color(0xFF143327) else FaColors.GreenTint

@Suppress("MagicNumber") // the literal IS the design token this helper names
@Composable
fun faGreenText(): Color =
    if (sy.medpro.watani.ui.theme.wataniDarkTheme()) Color(0xFF8FD0AB) else FaColors.Green

@Suppress("MagicNumber") // the literal IS the design token this helper names
@Composable
fun faRedTint(): Color =
    if (sy.medpro.watani.ui.theme.wataniDarkTheme()) Color(0xFF3D1D16) else FaColors.RedTint

@Suppress("MagicNumber") // the literal IS the design token this helper names
@Composable
fun faRedText(): Color =
    if (sy.medpro.watani.ui.theme.wataniDarkTheme()) Color(0xFFF2A794) else FaColors.Red

@Composable
fun faLine(): Color = when {
    sy.medpro.watani.ui.theme.wataniGirlTheme() -> sy.medpro.watani.ui.theme.GirlOutline
    sy.medpro.watani.ui.theme.wataniDarkTheme() -> sy.medpro.watani.ui.theme.DarkMaroonOutline
    else -> FaColors.Line
}

/** Progress-bar track: warm ivory in light mode, dark surface-variant
 * in dark mode. */
// D1 (Wave-5 cluster 4): the track fallback colour below is a
// design-definition value of this design file (same ruling as
// FaColors above).
@Suppress("MagicNumber")
@Composable
fun faTrack(): Color =
    if (sy.medpro.watani.ui.theme.wataniDarkTheme()) sy.medpro.watani.ui.theme.DarkMaroonSurfaceVariant else Color(0xFFF0E7DB)

/** Emphasis text in the maroon family (labels, values, bold spans on
 * cards): the design's maroon in light mode; a light dusty rose in
 * dark mode — #5E1224 itself is unreadable on the dark surfaces. */
@Suppress("MagicNumber") // the literal IS the design token this helper names
@Composable
fun faAccentText(): Color =
    if (sy.medpro.watani.ui.theme.wataniDarkTheme()) Color(0xFFE3B7C2) else FaColors.Maroon

/** Neutral quiz-option face: near-white in light mode, the dark
 * surface-variant in dark mode. */
@Suppress("MagicNumber") // the literal IS the design token this helper names
@Composable
fun faNeutralOptionBg(): Color =
    if (sy.medpro.watani.ui.theme.wataniDarkTheme()) sy.medpro.watani.ui.theme.DarkMaroonSurfaceVariant else Color(0xFFFBF8F3)
