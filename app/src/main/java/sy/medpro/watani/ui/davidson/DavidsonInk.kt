package sy.medpro.watani.ui.davidson

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import sy.medpro.watani.ui.theme.MutedOnDarkSurface
import sy.medpro.watani.ui.theme.TextOnDark
import sy.medpro.watani.ui.theme.TextPrimary
import sy.medpro.watani.ui.theme.TextSecondary
import sy.medpro.watani.ui.theme.wataniDarkTheme

/** Davidson ink on theme surfaces (1.2.62 night-mode repair):
 *  TextPrimary/TextSecondary are light-mode values — on the dark maroon
 *  surfaces they measured ~1.4:1 / ~4.3:1. davInk/davMuted follow the
 *  app's own dark state (LocalWataniDarkTheme via wataniDarkTheme()).
 *  Kept in their own file: DavidsonUi.kt sits at detekt's
 *  TooManyFunctions threshold. */

/** Muted ink on dark Davidson surfaces (warm ivory-grey, ~7:1). */
val DavMutedDark: Color = MutedOnDarkSurface

@Composable
fun davInk(): Color = when {
    sy.medpro.watani.ui.theme.wataniGirlTheme() -> sy.medpro.watani.ui.theme.MaroonPrimary
    wataniDarkTheme() -> TextOnDark
    else -> TextPrimary
}

@Composable
fun davMuted(): Color = when {
    sy.medpro.watani.ui.theme.wataniGirlTheme() -> sy.medpro.watani.ui.theme.GirlSoftText
    wataniDarkTheme() -> DavMutedDark
    else -> TextSecondary
}
