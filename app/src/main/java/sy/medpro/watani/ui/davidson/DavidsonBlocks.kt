package sy.medpro.watani.ui.davidson

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.ClickableText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import sy.medpro.watani.data.DavidsonAccess
import sy.medpro.watani.data.DavidsonBlockDto
import sy.medpro.watani.data.DavidsonStore
import sy.medpro.watani.data.DavidsonTermDto
import sy.medpro.watani.ui.ImageDecode
import sy.medpro.watani.ui.theme.ErrorRed
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.GoldAccentDark
import sy.medpro.watani.ui.theme.MaroonContainer
import sy.medpro.watani.ui.theme.MaroonInk
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.RoseOutline
import sy.medpro.watani.ui.theme.RoseSurface
import sy.medpro.watani.ui.theme.RoseSurfaceVariant
import sy.medpro.watani.ui.theme.TextPrimary
import sy.medpro.watani.ui.theme.TextSecondary

private const val TERM_TAG = "davterm"
private const val TERM_BG_ALPHA = 0.22f
private const val PILL_BG_ALPHA = 0.10f
private const val LINE_HEIGHT_FACTOR = 1.55f
private const val MIN_TERM_LENGTH = 3

/**
 * Build 1.2.57 — the unit player's block renderers, following
 * the approved unit-player mockup: book boxes as gold-framed
 * «صندوق الكتاب» cards, comparison tables with a gold header,
 * examination maps as check-yourself checklists, figure
 * references as captioned figure cards, and body text whose
 * glossary terms are highlighted and tappable. A block's
 * internal `source` anchor is never rendered.
 */
@Composable
fun DavidsonBlockView(
    block: DavidsonBlockDto,
    strings: DavStrings,
    terms: List<DavidsonTermDto>,
    store: DavidsonStore,
    onTerm: (DavidsonTermDto) -> Unit
) {
    when (block.type) {
        "heading" -> DavHeading(block, terms, onTerm)
        "box" -> if (block.rows.isNullOrEmpty()) {
            DavBookBoxCard(block, strings, terms, onTerm)
        } else {
            DavTableCard(block, strings)
        }
        "figure_ref" -> DavFigureCard(block, strings, terms, store, onTerm)
        "exam_mirror" -> DavExamMapCard(block, strings, terms, onTerm)
        else -> DavParagraph(block, terms, onTerm)
    }
}

@Composable
private fun DavHeading(
    block: DavidsonBlockDto,
    terms: List<DavidsonTermDto>,
    onTerm: (DavidsonTermDto) -> Unit
) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(22.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(GoldAccent)
            )
            Spacer(Modifier.width(10.dp))
            Text(
                block.title ?: block.text.orEmpty(),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = MaroonPrimary
            )
        }
        if (!block.title.isNullOrBlank() && !block.text.isNullOrBlank()) {
            Spacer(Modifier.height(6.dp))
            DavTermText(block.text, terms, 15.sp, TextPrimary, onTerm)
        }
    }
}

@Composable
private fun DavParagraph(
    block: DavidsonBlockDto,
    terms: List<DavidsonTermDto>,
    onTerm: (DavidsonTermDto) -> Unit
) {
    Column {
        val title = block.title
        if (!title.isNullOrBlank()) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = MaroonInk)
            Spacer(Modifier.height(4.dp))
        }
        val text = block.text
        if (!text.isNullOrBlank()) DavTermText(text, terms, 15.sp, TextPrimary, onTerm)
    }
}

/** The mockup's book box: ivory card, gold frame, the box
 * number as a gold label, its kind as a small pill. */
@Composable
private fun DavBookBoxCard(
    block: DavidsonBlockDto,
    strings: DavStrings,
    terms: List<DavidsonTermDto>,
    onTerm: (DavidsonTermDto) -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaroonContainer),
        border = BorderStroke(1.5.dp, GoldAccent),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                DavPill(
                    strings.fromTheChapter,
                    MaroonPrimary.copy(alpha = PILL_BG_ALPHA),
                    MaroonPrimary
                )
                Spacer(Modifier.weight(1f))
                val number = DavidsonAccess.boxNumber(block.title)
                Text(
                    strings.bookBox + (number?.let { " " + it } ?: ""),
                    color = GoldAccentDark,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                DavidsonAccess.boxTitle(block.title),
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = MaroonInk
            )
            val kindLabel = when (block.boxKind) {
                "emergency" -> strings.boxKindEmergency
                "evidence" -> strings.boxKindEvidence
                else -> null
            }
            if (kindLabel != null) {
                Spacer(Modifier.height(8.dp))
                DavPill(kindLabel, RoseSurface, if (block.boxKind == "emergency") ErrorRed else MaroonPrimary)
            }
            val text = block.text
            if (!text.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                DavTermText(text, terms, 15.sp, TextPrimary, onTerm)
            }
        }
    }
}

/** A comparison/investigation table box: gold header row from
 * the block's columns, first column as the row header. */
@Composable
private fun DavTableCard(block: DavidsonBlockDto, strings: DavStrings) {
    val allRows = block.rows.orEmpty()
    val header = block.columns ?: allRows.firstOrNull().orEmpty()
    val body = if (block.columns != null) allRows else allRows.drop(1)
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = RoseSurface),
        border = BorderStroke(1.dp, RoseOutline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            val number = DavidsonAccess.boxNumber(block.title)
            Text(
                strings.bookBox + (number?.let { " " + it } ?: ""),
                color = GoldAccentDark,
                fontWeight = FontWeight.Bold,
                fontSize = 12.5.sp
            )
            Text(
                DavidsonAccess.boxTitle(block.title),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = MaroonInk
            )
            Spacer(Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth().background(MaroonContainer)) {
                for (cell in header) {
                    Text(
                        cell,
                        modifier = Modifier.weight(1f).padding(10.dp),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = GoldAccentDark
                    )
                }
            }
            for (row in body) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    row.forEachIndexed { ci, cell ->
                        Text(
                            cell,
                            modifier = Modifier.weight(1f).padding(10.dp),
                            fontSize = 13.sp,
                            fontWeight = if (ci == 0) FontWeight.Bold else FontWeight.Normal,
                            color = TextPrimary
                        )
                    }
                }
                HorizontalDivider(color = RoseOutline)
            }
        }
    }
}

@Composable
private fun DavFigureCard(
    block: DavidsonBlockDto,
    strings: DavStrings,
    terms: List<DavidsonTermDto>,
    store: DavidsonStore,
    onTerm: (DavidsonTermDto) -> Unit
) {
    // Build 1.2.59 — the card renders the LOCAL cached file
    // only, decoded downsampled toward display width through
    // the shared ImageDecode helper; no image loader is ever
    // handed the server URL, so there is no double fetch, no
    // model flip and no second decode (the 1.2.58 jank). The
    // single fetch path is the store's own cache fill, warmed
    // ahead of the scroll by the unit-open prefetch. Until
    // the bitmap lands, the card holds the figure's place at
    // the published aspect ratio (the block's w/h), so the
    // list never jumps. Without an image the card keeps its
    // caption-only form.
    val image = block.image?.trim().orEmpty()
    var bitmap by remember(image) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(image) {
        if (image.isNotBlank() && bitmap == null) {
            val file = withContext(Dispatchers.IO) { store.loadFigure(image) }
            if (file != null) {
                bitmap = withContext(Dispatchers.IO) {
                    ImageDecode.decodeFileDownsampled(file.absolutePath, ImageDecode.FIGURE_TARGET_WIDTH_PX)
                }
            }
        }
    }
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = RoseSurfaceVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row {
                Icon(
                    Icons.Filled.Image,
                    contentDescription = null,
                    tint = GoldAccentDark,
                    modifier = Modifier.size(28.dp)
                )
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        strings.figureLabel,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = GoldAccentDark
                    )
                    val title = block.title
                    if (!title.isNullOrBlank()) {
                        Text(title, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = MaroonInk)
                    }
                }
            }
            if (image.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(davFigureRatio(block))
                        .clip(RoundedCornerShape(12.dp))
                        .background(RoseSurface),
                    contentAlignment = Alignment.Center
                ) {
                    val ready = bitmap
                    if (ready != null) {
                        Image(
                            bitmap = ready.asImageBitmap(),
                            contentDescription = block.title,
                            contentScale = ContentScale.FillWidth,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        Icon(
                            Icons.Filled.Image,
                            contentDescription = null,
                            tint = GoldAccentDark,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }
            }
            val caption = block.caption
            if (!caption.isNullOrBlank()) {
                Spacer(Modifier.height(6.dp))
                DavTermText(caption, terms, 13.5.sp, TextSecondary, onTerm)
            }
        }
    }
}

private const val FIGURE_FALLBACK_RATIO = 4f / 3f

/** The figure card's reserved aspect ratio: the published
 * source dimensions (the block's w/h) when the content
 * carries them, a neutral 4:3 until it does. */
private fun davFigureRatio(block: DavidsonBlockDto): Float {
    val w = block.w ?: 0
    val h = block.h ?: 0
    return if (w > 0 && h > 0) w.toFloat() / h.toFloat() else FIGURE_FALLBACK_RATIO
}

/** An examination map as the mockup's check-yourself card: a
 * checklist of examination points with tappable terms. */
@Composable
private fun DavExamMapCard(
    block: DavidsonBlockDto,
    strings: DavStrings,
    terms: List<DavidsonTermDto>,
    onTerm: (DavidsonTermDto) -> Unit
) {
    val points = block.text.orEmpty()
        .split('؛', ';')
        .map { it.trim() }
        .filter { it.isNotBlank() }
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = RoseSurface),
        border = BorderStroke(1.dp, GoldAccent),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                strings.examMapLabel,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
                color = GoldAccentDark
            )
            val title = block.title
            if (!title.isNullOrBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = MaroonInk)
            }
            Spacer(Modifier.height(10.dp))
            for (point in points) {
                Row(modifier = Modifier.padding(vertical = 3.dp)) {
                    Icon(
                        Icons.Filled.Check,
                        contentDescription = null,
                        tint = GoldAccentDark,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    DavTermText(point, terms, 14.sp, TextPrimary, onTerm)
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(strings.termHint, fontSize = 12.sp, color = TextSecondary)
        }
    }
}

/** Body text with glossary terms highlighted gold and
 * tappable — a tap opens the term's card. */
@Composable
fun DavTermText(
    text: String,
    terms: List<DavidsonTermDto>,
    fontSize: TextUnit,
    color: Color,
    onTerm: (DavidsonTermDto) -> Unit
) {
    val annotated = remember(text, terms) { buildTermAnnotated(text, terms) }
    ClickableText(
        text = annotated,
        style = TextStyle(
            fontSize = fontSize,
            color = color,
            lineHeight = fontSize * LINE_HEIGHT_FACTOR
        ),
        onClick = { offset ->
            annotated.getStringAnnotations(TERM_TAG, offset, offset)
                .firstOrNull()?.item?.toIntOrNull()
                ?.let { terms.getOrNull(it) }
                ?.let(onTerm)
        }
    )
}

private fun buildTermAnnotated(text: String, terms: List<DavidsonTermDto>): AnnotatedString {
    data class Match(val start: Int, val end: Int, val termIndex: Int)
    val found = mutableListOf<Match>()
    terms.forEachIndexed { ti, term ->
        for (needle in listOf(term.en, term.ar)) {
            val n = needle?.trim().orEmpty()
            if (n.length < MIN_TERM_LENGTH) continue
            var from = 0
            while (true) {
                val idx = text.indexOf(n, from, ignoreCase = true)
                if (idx < 0) break
                found += Match(idx, idx + n.length, ti)
                from = idx + n.length
            }
        }
    }
    val kept = mutableListOf<Match>()
    var lastEnd = -1
    for (m in found.sortedBy { it.start }) {
        if (m.start >= lastEnd) {
            kept += m
            lastEnd = m.end
        }
    }
    return buildAnnotatedString {
        append(text)
        for (m in kept) {
            addStyle(
                SpanStyle(
                    color = GoldAccentDark,
                    background = GoldAccent.copy(alpha = TERM_BG_ALPHA),
                    textDecoration = TextDecoration.Underline,
                    fontWeight = FontWeight.SemiBold
                ),
                m.start,
                m.end
            )
            addStringAnnotation(TERM_TAG, m.termIndex.toString(), m.start, m.end)
        }
    }
}

/** The term card a highlighted term opens. */
@Composable
fun DavTermDialog(term: DavidsonTermDto, strings: DavStrings, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(strings.back) }
        },
        title = { Text(strings.termCardTitle) },
        text = {
            Column {
                Text(
                    term.en.orEmpty() + " — " + term.ar.orEmpty(),
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = MaroonPrimary
                )
                val note = term.note
                if (!note.isNullOrBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(note, fontSize = 14.sp, color = TextPrimary)
                }
            }
        }
    )
}
