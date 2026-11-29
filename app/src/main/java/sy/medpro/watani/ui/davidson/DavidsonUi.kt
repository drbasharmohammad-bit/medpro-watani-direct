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
import sy.medpro.watani.data.DavidsonAccess
import sy.medpro.watani.data.DavidsonLayerDto
import sy.medpro.watani.data.DavidsonStore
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
private const val STOP_TITLE_PART = 3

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

/** The study screens' header: back button + a bold maroon
 * title (the layer screen's title comes from the layer file
 * itself, never hardcoded). */
@Composable
fun DavStudyHeader(title: String, onBack: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        DavBackButton(onClick = onBack)
        Spacer(Modifier.width(12.dp))
        Text(
            title,
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold,
            color = MaroonPrimary,
            maxLines = 2,
            modifier = Modifier.weight(1f)
        )
    }
}

/** A journey row's progress chip for the seen-style layers:
 * done x/y once complete, x/y while in progress, nothing when
 * the layer does not exist. */
fun davSeenChip(strings: DavStrings, done: Boolean, seen: Int, total: Int): String? = when {
    total <= 0 -> null
    done -> strings.doneChip(seen, total)
    else -> strings.seenChip(seen, total)
}

/** The human label of a recorded last-stop record (the part
 * the student recognises: a block title or a layer title). */
fun davStopLabel(stop: String): String? {
    if (stop.isBlank()) return null
    val parts = stop.split("|")
    return when (parts[0]) {
        "unit" -> parts.getOrNull(STOP_TITLE_PART)?.takeIf { it.isNotBlank() }
        "emergency", "layer" -> parts.getOrNull(2)?.takeIf { it.isNotBlank() }
        else -> null
    }
}

/** Where «أكمل من حيث توقفت» goes for a recorded last stop. */
fun davResumeDest(stop: String, lang: String, fallbackUnitId: String): DavDest {
    val parts = stop.split("|")
    return when (parts[0]) {
        "unit" -> DavDest.Unit(
            lang,
            parts.getOrNull(1)?.takeIf { it.isNotBlank() } ?: fallbackUnitId,
            parts.getOrNull(2)?.toIntOrNull() ?: 0
        )
        "emergency" -> DavDest.Emergency(lang)
        "layer" -> DavDest.Layer(lang, parts.getOrNull(1) ?: DavidsonAccess.PROBLEMS_FILE)
        else -> DavDest.Unit(lang, fallbackUnitId, 0)
    }
}

/** One seen-style layer's (done, total) pair for ONE chapter
 * (build 1.2.60): the file's items are filtered to the
 * chapter, and the seen set is matched by global index. */
fun davSeenComponent(
    store: DavidsonStore,
    lang: String,
    file: String,
    layers: Map<String, DavidsonLayerDto>,
    chapter: Int?
): Pair<Int, Int> {
    val layer = layers[file] ?: return 0 to 0
    val items = DavidsonAccess.layerItemsForChapter(layer, chapter)
    val seen = store.seenLayerItems(lang, file)
    return items.count { it.index in seen } to items.size
}

/** The emergency layer's (assessed, total) pair for ONE
 * chapter (build 1.2.60), same filtering rule. */
fun davDrillComponent(
    store: DavidsonStore,
    lang: String,
    layers: Map<String, DavidsonLayerDto>,
    chapter: Int?
): Pair<Int, Int> {
    val layer = layers[DavidsonAccess.EMERGENCY_FILE] ?: return 0 to 0
    val items = DavidsonAccess.layerItemsForChapter(layer, chapter)
    val assessed = store.drillKnown(lang) + store.drillReview(lang)
    return items.count { it.index in assessed } to items.size
}

/** A (done, total) component counts as complete only when it
 * exists and everything in it is done. */
fun davComponentDone(component: Pair<Int, Int>): Boolean =
    component.second > 0 && component.first >= component.second
