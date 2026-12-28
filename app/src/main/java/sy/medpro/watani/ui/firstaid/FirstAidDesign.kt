package sy.medpro.watani.ui.firstaid

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.theme.NotoKufiFontFamily
import sy.medpro.watani.ui.theme.NotoSansArabicFontFamily


// ---- Dark-adapted tints (1.2.43) -------------------------------------
// The design's tint pills (gold/green/red) and hairlines are light-only
// values in FaColors; used raw they glare on dark cards and their
// paired text colours lose contrast. These helpers return the EXACT
// light token in light mode (the approved design is untouched) and a
// deep, same-family tint in dark mode, paired with a lightened text
// colour so every pill keeps its bg/fg contrast in both modes.




/** The design's clean card: radius 22, one soft shadow, no border.
 * Built on Box (not Material3's clickable Card, experimental in the
 * pinned BOM) — visually identical to the models' .card. */
@Composable
fun FaCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(22.dp)
    var m = modifier
        .shadow(6.dp, shape, clip = false)
        .clip(shape)
        .background(faSurface())
    if (onClick != null) m = m.clickable { onClick() }
    Box(modifier = m) { content() }
}

/** Small pill chip of the design (.chip): tinted bg + bold 11sp text. */
@Composable
fun FaChip(text: String, bg: Color, fg: Color, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(sy.medpro.watani.data.tr(text), fontFamily = NotoSansArabicFontFamily, fontWeight = FontWeight.Bold,
            fontSize = 11.sp, color = fg
        )
    }
}

/** The design's 7dp progress bar (.bar): warm track, maroon or gold fill. */
@Composable
fun FaProgressBar(fraction: Float, gold: Boolean = false, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(7.dp)
            .clip(RoundedCornerShape(99.dp))
            .background(faTrack())
    ) {
        val f = fraction.coerceIn(0f, 1f)
        if (f > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(f)
                    .height(7.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(if (gold) FaColors.GoldBrush else FaColors.MaroonMidBrush)
            )
        }
    }
}

/** Section screen header (.apphead): white back button with soft
 * shadow, Kufi title in maroon-deep, muted subtitle. */
@Composable
fun FaScreenHeader(title: String, subtitle: String? = null, onBack: (() -> Unit)? = null) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (onBack != null) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .shadow(4.dp, RoundedCornerShape(13.dp), clip = false)
                    .clip(RoundedCornerShape(13.dp))
                    .background(faSurface())
                    .clickable { onBack() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = sy.medpro.watani.data.tr("رجوع"),
                    tint = faAccentText(),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(sy.medpro.watani.data.tr(title), fontFamily = NotoKufiFontFamily, fontWeight = FontWeight.Bold,
                fontSize = 18.5.sp, color = faHeading(), lineHeight = 25.sp
            )
            if (!subtitle.isNullOrBlank()) {
                Text(sy.medpro.watani.data.tr(subtitle), fontFamily = NotoSansArabicFontFamily,
                    fontSize = 12.sp, color = faMuted()
                )
            }
        }
    }
}

/** The design's full-width maroon gradient action button (.next). */
@Composable
fun FaPrimaryButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .shadow(10.dp, RoundedCornerShape(16.dp), clip = false)
            .clip(RoundedCornerShape(16.dp))
            .background(FaColors.MaroonMidBrush)
            .clickable { onClick() }
            .padding(vertical = 13.5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(sy.medpro.watani.data.tr(text), fontFamily = NotoKufiFontFamily, fontWeight = FontWeight.Bold,
            fontSize = 15.sp, color = Color.White
        )
    }
}

/** Centered, width-governed content column (WideLayout contract:
 * reading content caps at READING_MAX and centers on wide windows). */
@Composable
fun FaReadingColumn(
    modifier: Modifier = Modifier,
    // Tablet 1.2.75: the cap is a parameter now — READING_MAX (880 dp)
    // for reading, CONTENT_MAX (1120 dp) for the Path destination,
    // whose system cards want the wider grid.
    maxWidth: androidx.compose.ui.unit.Dp = sy.medpro.watani.ui.WidthBreakpoints.READING_MAX,
    content: @Composable () -> Unit
) {
    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Column(modifier = Modifier.widthIn(max = maxWidth)) {
            content()
        }
    }
}

/** Option letters of the design's quiz model: أ ب ج د هـ و ز ح ط ي. */
val FA_OPTION_LETTERS = listOf("أ", "ب", "ج", "د", "هـ", "و", "ز", "ح", "ط", "ي")

fun faOptionLetter(index: Int): String = FA_OPTION_LETTERS.getOrElse(index) { "${index + 1}" }

/** Body ink of the feedback panel: the design's warm brown on the
 * pale gold panel in light mode, gold-soft on the dark tint. */
@Suppress("MagicNumber") // the literal IS the design token this helper names
@Composable
fun faFeedbackInk(): Color =
    if (sy.medpro.watani.ui.theme.wataniDarkTheme()) FaColors.GoldSoft else Color(0xFF5C4A33)

/** The feedback panel's verdict line (extracted 1.2.43 — the panel
 * itself sat exactly at the LongMethod gate after the dark-mode
 * background expressions landed). */
@Composable
fun FaFeedbackVerdict(item: FaQuizItem, selected: Int) {
    val ci = item.correctIndex
    Text(sy.medpro.watani.data.tr(when {
            ci == null -> "سؤال بلا مفتاح مطبوع"
            selected == ci -> "إجابة صحيحة"
            else -> "إجابة غير صحيحة"
        }),
        fontFamily = NotoKufiFontFamily, fontWeight = FontWeight.ExtraBold,
        fontSize = 12.8.sp,
        color = when {
            ci == null -> faGoldDeepText()
            selected == ci -> faGreenText()
            else -> faRedText()
        }
    )
}


/** Reading-surface background (research spec): First Aid study
 *  surfaces (unit player, flashcards, quiz, interactive) sit on
 *  the flat paper pink in Girl mode. Other modes = faBackground(). */
@Composable
fun faReadingBackground(): Color =
    if (sy.medpro.watani.ui.theme.wataniGirlTheme()) {
        sy.medpro.watani.ui.theme.GirlPaper
    } else {
        faBackground()
    }
