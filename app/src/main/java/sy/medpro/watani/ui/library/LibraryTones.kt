package sy.medpro.watani.ui.library

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Green TEXT ink on Library surfaces (mirrors faGreenText): the
 *  design's green in light/Girl mode; a lifted green in dark mode.
 *  Never on green/maroon containers. */
@Suppress("MagicNumber") // the literal IS the design token this helper names
@Composable
fun libGreenText(): Color =
    if (sy.medpro.watani.ui.theme.wataniDarkTheme()) Color(0xFF8FD0AB) else LibColors.Green

/** Small secondary text ink (1.2.80, contrast): the library
 *  muted tone (#8A7A6E) measures ~3.7:1 at 12sp on the light
 *  paper background — below a readable level — so small
 *  secondary lines use this darker same-family brown instead.
 *  Girl keeps its designed soft rose; dark mode uses the
 *  scheme's onSurfaceVariant. */
@Suppress("MagicNumber") // the literal IS the darkened muted token
@Composable
fun libMutedStrong(): Color = when {
    sy.medpro.watani.ui.theme.wataniGirlTheme() -> sy.medpro.watani.ui.theme.GirlSoftText
    sy.medpro.watani.ui.theme.wataniDarkTheme() -> MaterialTheme.colorScheme.onSurfaceVariant
    else -> Color(0xFF6E5C50)
}

@Composable
fun libPlayTint(): Color = when {
    sy.medpro.watani.ui.theme.wataniGirlTheme() -> sy.medpro.watani.ui.theme.GirlSurfaceVariant
    sy.medpro.watani.ui.theme.wataniDarkTheme() -> sy.medpro.watani.ui.theme.DarkMaroonSurfaceVariant
    else -> LibColors.PlayTint
}

@Composable
fun libVidLinkBg(): Color = when {
    sy.medpro.watani.ui.theme.wataniGirlTheme() -> Color.White
    sy.medpro.watani.ui.theme.wataniDarkTheme() -> sy.medpro.watani.ui.theme.DarkMaroonSurface
    else -> LibColors.VidLinkBg
}

@Suppress("MagicNumber") // the literal IS the design token this helper names
@Composable
fun libBarLabel(): Color = when {
    sy.medpro.watani.ui.theme.wataniGirlTheme() -> sy.medpro.watani.ui.theme.GirlSoftText
    sy.medpro.watani.ui.theme.wataniDarkTheme() -> Color(0xFFCBBBA6)
    else -> LibColors.BarLabel
}

/** Reading-surface background (research spec): Concepts are long
 *  reading — in Girl mode they sit on the flat paper pink, never
 *  on the browsing gradient. Other modes = libBackground(). */
@Composable
fun libReadingBackground(): Color =
    if (sy.medpro.watani.ui.theme.wataniGirlTheme()) {
        sy.medpro.watani.ui.theme.GirlPaper
    } else {
        libBackground()
    }
