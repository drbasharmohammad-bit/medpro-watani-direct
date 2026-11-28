package sy.medpro.watani.ui.davidson

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.GoldAccentDark
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.RoseOutline
import sy.medpro.watani.ui.theme.RoseSurface
import sy.medpro.watani.ui.theme.TextOnDark
import sy.medpro.watani.ui.theme.TextPrimary

private const val ARC_START = -90f
private const val ARC_FULL = 360f
private const val ALPHA_TRACK_DARK = 0.25f
private const val ALPHA_RING_TRACK = 0.35f
private const val PERCENT_MAX = 100

/** The mockups' back control: a small ivory rounded square
 * with a chevron that mirrors with the layout direction. */
@Composable
fun DavBackButton(onClick: () -> Unit, dark: Boolean = false) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (dark) Color.White.copy(alpha = ALPHA_TRACK_DARK) else RoseSurface)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = null,
            tint = if (dark) TextOnDark else MaroonPrimary,
            modifier = Modifier.size(20.dp)
        )
    }
}

/** A small rounded pill (hero chips, status chips). */
@Composable
fun DavPill(text: String, background: Color, content: Color, onClick: (() -> Unit)? = null) {
    var modifier = Modifier
        .clip(RoundedCornerShape(50.dp))
        .background(background)
    if (onClick != null) modifier = modifier.clickable { onClick() }
    Box(modifier = modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
        Text(text, color = content, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** A section title with its small gold subtitle (mockups 1–2). */
@Composable
fun DavSectionHeader(title: String, subtitle: String) {
    Column {
        Text(title, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
        Text(subtitle, fontSize = 12.5.sp, color = GoldAccentDark)
    }
}

/**
 * The mockups' segmented progress bar: [filled] segments in
 * gold, the current segment in maroon (white on dark), the
 * rest as a faint track.
 */
@Composable
fun DavSegments(filled: Int, total: Int, dark: Boolean = false) {
    if (total <= 0) return
    Row(modifier = Modifier.fillMaxWidth()) {
        for (i in 0 until total) {
            val color = when {
                i < filled -> GoldAccent
                i == filled && dark -> Color.White
                i == filled -> MaroonPrimary
                dark -> Color.White.copy(alpha = ALPHA_TRACK_DARK)
                else -> RoseOutline
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(color)
            )
            if (i < total - 1) Spacer(Modifier.width(6.dp))
        }
    }
}

/** The hero progress ring: a gold arc over a faint track with
 * the percent at its centre. */
@Composable
fun DavProgressRing(percent: Int, ringSize: Dp = 84.dp) {
    val clamped = percent.coerceIn(0, PERCENT_MAX)
    Box(modifier = Modifier.size(ringSize), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(ringSize)) {
            val stroke = 8.dp.toPx()
            val inset = stroke / 2
            val arcSize = Size(size.width - stroke, size.height - stroke)
            val topLeft = Offset(inset, inset)
            drawArc(
                color = Color.White.copy(alpha = ALPHA_RING_TRACK),
                startAngle = ARC_START,
                sweepAngle = ARC_FULL,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke)
            )
            drawArc(
                color = GoldAccent,
                startAngle = ARC_START,
                sweepAngle = ARC_FULL * clamped / PERCENT_MAX,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke)
            )
        }
        Text(
            clamped.toString() + "%",
            color = TextOnDark,
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold
        )
    }
}
