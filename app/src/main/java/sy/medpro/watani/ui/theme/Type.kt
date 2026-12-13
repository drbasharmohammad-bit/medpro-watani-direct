package sy.medpro.watani.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.sp
import sy.medpro.watani.R

/** Thmanyah Sans (question share card + headings): OTF files copied from
 * the brand font set. If a device cannot load the OTF, renderers fall
 * back to Noto Sans Arabic (R.font.noto_sans_arabic_regular, see
 * ShareCardRenderer). */
val ThmanyahFontFamily = FontFamily(
    Font(R.font.thmanyahsans_regular, FontWeight.Normal),
    Font(R.font.thmanyahsans_bold, FontWeight.Bold)
)

/**
 * First Aid - Med Pro design fonts (build 1.2.36, merge phase 5): the
 * approved design (~/workspace/firstaid-design/style.css) is set in
 * "Noto Kufi Arabic" for headings and "Noto Sans Arabic" for body text.
 * Neither was bundled before this build, so the official static TTFs
 * were downloaded from Google Fonts (fonts.gstatic.com, family repos
 * google/fonts: ofl/notokufiarabic v27, ofl/notosansarabic v33 —
 * Kufi weights 400/600/700/800, Sans weights 400/500/700) and bundled
 * under res/font/noto_*.ttf. Both families are SIL Open Font License
 * 1.1. Now also the app-wide Typography families (Premium theme
 * unification): headings use Noto Kufi, body uses Noto Sans Arabic.
 */
val NotoKufiFontFamily = FontFamily(
    Font(R.font.noto_kufi_arabic_regular, FontWeight.Normal),
    Font(R.font.noto_kufi_arabic_semibold, FontWeight.SemiBold),
    Font(R.font.noto_kufi_arabic_bold, FontWeight.Bold),
    Font(R.font.noto_kufi_arabic_extrabold, FontWeight.ExtraBold)
)

val NotoSansArabicFontFamily = FontFamily(
    Font(R.font.noto_sans_arabic_regular, FontWeight.Normal),
    Font(R.font.noto_sans_arabic_medium, FontWeight.Medium),
    Font(R.font.noto_sans_arabic_bold, FontWeight.Bold)
)

val TajawalFontFamily = FontFamily(
    Font(R.font.tajawal, FontWeight.Normal),
    Font(R.font.tajawal, FontWeight.Medium),
    Font(R.font.tajawal, FontWeight.SemiBold),
    Font(R.font.tajawal, FontWeight.Bold)
)

private val NoTrim = LineHeightStyle(
    alignment = LineHeightStyle.Alignment.Center,
    trim = LineHeightStyle.Trim.None
)

/**
 * Line heights are generous (≥1.45×) and never trimmed (owner
 * order 2026-12-13, text-clipping audit): Arabic diacritics and
 * Latin/German capitals were being shaved at the top of titles
 * because the default LineHeightStyle trims the first/last line.
 */
val Typography = Typography(
    displayLarge = TextStyle(
        fontFamily = ThmanyahFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 47.sp,
        lineHeightStyle = NoTrim
    ),
    headlineMedium = TextStyle(
        fontFamily = NotoKufiFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 36.sp,
        lineHeightStyle = NoTrim
    ),
    titleLarge = TextStyle(
        fontFamily = NotoKufiFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 30.sp,
        letterSpacing = 0.sp,
        lineHeightStyle = NoTrim
    ),
    titleMedium = TextStyle(
        fontFamily = NotoKufiFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 25.sp,
        lineHeightStyle = NoTrim
    ),
    bodyLarge = TextStyle(
        fontFamily = NotoSansArabicFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 26.sp,
        letterSpacing = 0.15.sp,
lineHeightStyle = NoTrim
    ),
    bodyMedium = TextStyle(
        fontFamily = NotoSansArabicFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 22.sp,
        lineHeightStyle = NoTrim
    ),
    labelLarge = TextStyle(
        fontFamily = NotoKufiFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 21.sp,
        lineHeightStyle = NoTrim
    ),
    labelSmall = TextStyle(
        fontFamily = NotoKufiFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 17.sp,
        letterSpacing = 0.2.sp,
        lineHeightStyle = NoTrim
    )
)
