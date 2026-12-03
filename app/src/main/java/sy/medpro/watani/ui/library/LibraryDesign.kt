package sy.medpro.watani.ui.library

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.theme.NotoKufiFontFamily
import sy.medpro.watani.ui.theme.NotoSansArabicFontFamily

private const val ICON_RASTER_SIZE_PX = 240
private const val BYTES_PER_MEGABYTE = 1024.0 * 1024.0
private const val BOOKLET_COUNT_FEW_MIN = 3
private const val BOOKLET_COUNT_FEW_MAX = 10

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

// ---- Dark-adapted tints (1.2.43, mirroring the Fa* helpers) ----------
// Light tokens return EXACTLY in light mode; dark mode gets the deep
// same-family tint so tiles/dividers stop glaring on dark surfaces.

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

/** Green TEXT ink on Library surfaces (mirrors faGreenText): the
 *  design's green in light/Girl mode; a lifted green in dark mode.
 *  Never on green/maroon containers. */
@Suppress("MagicNumber") // the literal IS the design token this helper names
@Composable
fun libGreenText(): Color =
    if (sy.medpro.watani.ui.theme.wataniDarkTheme()) Color(0xFF8FD0AB) else LibColors.Green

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

/** The design's clean card (.card/.subj/.vrow): white surface, one
 * soft shadow, no border. Box-based like FaCard (the pinned BOM's
 * clickable Card is experimental). */
@Composable
fun LibCard(
    modifier: Modifier = Modifier,
    radius: Dp = 20.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(radius)
    var m = modifier
        .shadow(4.dp, shape, clip = false)
        .clip(shape)
        .background(libSurface())
    if (onClick != null) m = m.clickable { onClick() }
    Box(modifier = m) {
        // Dark mode only (proof round 1.2.68): LibCard is a plain
        // Box, so it provides no content colour — a Text without an
        // explicit colour inside it fell back to the LocalContentColor
        // default (black) and vanished on the dark surface (the tool
        // tiles' titles). Provide the scheme's onSurface in dark mode;
        // light and Girl keep the ambient colour untouched, so their
        // rendering is unchanged byte-for-byte.
        if (sy.medpro.watani.ui.theme.wataniDarkTheme()) {
            CompositionLocalProvider(
                LocalContentColor provides MaterialTheme.colorScheme.onSurface
            ) { content() }
        } else {
            content()
        }
    }
}

/** The design's progress bar (.bar): warm track, gold gradient fill
 * anchored to the start side (right in RTL, as in the models). */
// D1 (Wave-5 cluster 4): the track fallback colour below is a
// design-definition value of this design file (same ruling as
// LibColors above).
@Suppress("MagicNumber")
@Composable
fun LibGoldBar(fraction: Float, modifier: Modifier = Modifier, height: Dp = 6.dp) {
    // Girl (models): track = translucent white, fill = the pink→gold
    // gradient (#E58AA5 → #C2A059). Other modes unchanged.
    val girl = sy.medpro.watani.ui.theme.wataniGirlTheme()
    val dark = sy.medpro.watani.ui.theme.wataniDarkTheme()
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(99.dp))
            .background(
                when {
                    girl -> Color.White.copy(alpha = 0.65f)
                    dark -> sy.medpro.watani.ui.theme.DarkMaroonSurfaceVariant
                    else -> Color(0xFFF0E7DB)
                }
            )
    ) {
        val f = fraction.coerceIn(0f, 1f)
        if (f > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(f)
                    .height(height)
                    .clip(RoundedCornerShape(99.dp))
                    .background(
                        if (girl) {
                            // Research spec: progress carries
                            // meaning, so it takes the single
                            // interactive accent — gold is
                            // decoration only (1.95–2.30:1).
                            androidx.compose.ui.graphics.SolidColor(
                                sy.medpro.watani.ui.theme.GirlAccent
                            )
                        } else {
                            LibColors.GoldBrush
                        }
                    )
            )
        }
    }
}

/** Pill chip of the design (.chip): [pdfStyle] = gold tint (.chip-pdf),
 * otherwise the rose code tint (.chip-num). */
@Composable
fun LibChip(text: String, pdfStyle: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (pdfStyle) libGoldTint() else libPlayTint())
            .padding(horizontal = 11.dp, vertical = 4.dp)
    ) {
        Text(
            text,
            fontFamily = NotoSansArabicFontFamily, fontWeight = FontWeight.Bold,
            fontSize = 11.5.sp,
            color = if (pdfStyle) libGoldText() else sy.medpro.watani.ui.theme.brandInk()
        )
    }
}

/** The design's white header button (.iconbtn): 42dp, radius 14,
 * soft shadow, maroon icon. */
@Composable
fun LibIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(42.dp)
            .shadow(4.dp, RoundedCornerShape(14.dp), clip = false)
            .clip(RoundedCornerShape(14.dp))
            .background(libSurface())
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription, tint = libAccentText(), modifier = Modifier.size(20.dp))
    }
}

/**
 * The official app logo for the library header (.apphead .logo,
 * 46dp, radius 14): the launcher icon itself (white M + gold plus
 * on maroon), rasterized from the application icon exactly as the
 * drawer header (MainActivity, 1.2.17) and the sign-in gate do —
 * painterResource on the adaptive-icon mipmap can resolve to the
 * anydpi XML, so the bitmap route is the proven one.
 */
@Composable
// Catch convention (docs/CATCH_CONVENTION.md §1.1): documented keep — see CLUSTER2 disposition plan. S7/T15: decorative logo decode, same pattern as S1.
@Suppress("SwallowedException", "TooGenericExceptionCaught")
fun LibAppLogo(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val bitmap = remember(context) {
        try {
            val drawable = context.packageManager.getApplicationIcon(context.packageName)
            val bmp = android.graphics.Bitmap.createBitmap(
                ICON_RASTER_SIZE_PX, ICON_RASTER_SIZE_PX, android.graphics.Bitmap.Config.ARGB_8888
            )
            val canvas = android.graphics.Canvas(bmp)
            drawable.setBounds(0, 0, ICON_RASTER_SIZE_PX, ICON_RASTER_SIZE_PX)
            drawable.draw(canvas)
            bmp.asImageBitmap()
        } catch (e: Exception) {
            null
        }
    }
    Box(
        modifier = modifier
            .size(46.dp)
            .shadow(4.dp, RoundedCornerShape(14.dp), clip = false)
            .clip(RoundedCornerShape(14.dp))
            .background(LibColors.MaroonDeep),
        contentAlignment = Alignment.Center
    ) {
        if (bitmap != null) {
            Image(bitmap = bitmap, contentDescription = "شعار Med Pro", modifier = Modifier.size(46.dp))
        }
    }
}

/** The booklet sheet's primary action (.btn.primary): maroon fill,
 * 52dp, radius 16, Kufi bold. [enabled] = false renders the design's
 * disabled state (the «فتح الكتيّب» button while downloading). */
@Composable
fun LibPrimaryButton(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit = {}
) {
    Box(
        modifier = modifier
            .height(52.dp)
            .shadow(if (enabled) 4.dp else 0.dp, RoundedCornerShape(16.dp), clip = false)
            .clip(RoundedCornerShape(16.dp))
            .background(
                when {
                    !enabled -> LibColors.Maroon.copy(alpha = 0.45f)
                    // Research spec: the primary button is maroon
                    // in EVERY mode (Girl text turns ivory below).
                    else -> LibColors.Maroon
                }
            )
            .then(if (enabled) Modifier.clickable { onClick() } else Modifier),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text, fontFamily = NotoKufiFontFamily, fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            color = if (sy.medpro.watani.ui.theme.wataniGirlTheme()) {
                sy.medpro.watani.ui.theme.GirlIvory
            } else {
                Color.White
            }
        )
    }
}

/** The booklet sheet's ghost action (.btn.ghost): surface fill,
 * 1.5dp line border, maroon Kufi text. */
@Composable
fun LibGhostButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .height(52.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(libSurface())
            .border(
                1.5.dp, libLine(), RoundedCornerShape(16.dp)
            )
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text, fontFamily = NotoKufiFontFamily, fontWeight = FontWeight.Bold,
            fontSize = 15.sp, color = libAccentText()
        )
    }
}

/** Video/booklet size label, same formatting the old list used. */
fun libSizeText(sizeBytes: Long?): String {
    val mb = (sizeBytes ?: 0L) / BYTES_PER_MEGABYTE
    return if (mb > 0) "%.1f MB".format(mb) else "حجم غير محدد"
}

/** Arabic count word for booklets, per the models: 9 → «كتيّبات»,
 * 19 → «كتيّبًا». Zero is rendered by callers as «بلا كتيّبات». */
fun libBookletCountWord(count: Int): String = when {
    count == 1 -> "كتيّب واحد"
    count == 2 -> "كتيّبان"
    count in BOOKLET_COUNT_FEW_MIN..BOOKLET_COUNT_FEW_MAX -> "كتيّبات"
    else -> "كتيّبًا"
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
