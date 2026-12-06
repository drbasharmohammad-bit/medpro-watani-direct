package sy.medpro.watani.ui.girls

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import sy.medpro.watani.R

/**
 * Girls-cards fonts (1.2.75). The woff2 sources live in
 * `~/workspace/medpro-watani/girls-cards/fonts/`; woff2 is not an
 * Android font-resource format, so they were converted losslessly
 * with fontTools (decompressed sfnt, no re-outlining) to res/font:
 * Thmanyah Serif Display is CFF-flavoured → .otf (like the existing
 * thmanyahsans_*.otf), Playfair Display is TrueType-flavoured → .ttf.
 * Coverage was verified for every character of all 100 phrases.
 *
 * Note: the two Playfair sources (700-latin / 900-latin) were
 * byte-identical duplicates of the same Regular cut, so only one
 * Playfair file is bundled and the English phrases are set in
 * Regular — a display serif reads bold enough at card sizes without
 * fake-bold synthesis.
 */
val ThmanyahSerifDisplayFamily = FontFamily(
    Font(R.font.thmanyahserifdisplay_regular, FontWeight.Normal),
    Font(R.font.thmanyahserifdisplay_black, FontWeight.Black)
)

val PlayfairDisplayFamily = FontFamily(
    Font(R.font.playfairdisplay_regular, FontWeight.Normal)
)
