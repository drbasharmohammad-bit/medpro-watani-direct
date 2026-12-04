package sy.medpro.watani.ui.firstaid
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.theme.NotoKufiFontFamily
import sy.medpro.watani.ui.theme.NotoSansArabicFontFamily
import java.io.File

// Wave5-C4: named constants (values byte-identical).
private const val HEADING_LEVEL_3 = 3
private const val TABLE_MAX_FLEX_COLUMNS = 4
private const val TABLE_COLUMN_WIDTH_DP = 150



// =====================================================================
// Custom Compose Markdown renderer for the First Aid references
// (merge phase 5) — built EXACTLY to the phase-4 decision spec
// (firstaid-markdown-decision.md), over the measured subset of the
// 154 published referenceMd texts:
//   headings #..##### (H5+ folds to H4), **bold**, *italic* / _italic_,
//   unordered + ordered lists (2-space nesting), pipe tables up to 9
//   columns INCLUDING the 6 files whose tables have NO separator row
//   (first row = header either way), `inline code`, --- dividers, and
//   blockquotes — which in this corpus are ONLY the 843 «اشرحها
//   ببساطة» boxes, one literal shape: a quote paragraph starting with
//   **اشرحها ببساطة (…):**. No links, no images, no code blocks, no
//   HTML exist in the corpus; the parser has no branches for them.
// Step-1 references carry in-text figure markers as their own
// paragraph: [شكل: F1 — caption…]; the parser emits a Figure block
// and the unit player resolves the id to a downloaded local file.
// The parser is pure Kotlin (no Compose/Android) so JVM tests pin it.
// =====================================================================

/** One inline span of reference text. */
data class FaInlineSpan(
    val text: String,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val code: Boolean = false
)

/** One block of a parsed reference document. */
sealed interface FaMdBlock {
    data class Heading(val level: Int, val spans: List<FaInlineSpan>) : FaMdBlock
    data class Paragraph(val spans: List<FaInlineSpan>) : FaMdBlock
    data class ListBlock(val items: List<FaMdListItem>) : FaMdBlock
    data class Table(val header: List<List<FaInlineSpan>>, val rows: List<List<List<FaInlineSpan>>>) : FaMdBlock

    /** A «اشرحها ببساطة» box: [title] is the bold lead (e.g.
     * «اشرحها ببساطة (…):»), [body] the explanation after it. */
    data class SimpleBox(val title: List<FaInlineSpan>, val body: List<FaInlineSpan>) : FaMdBlock
    data class Quote(val spans: List<FaInlineSpan>) : FaMdBlock
    data class Figure(val mediaId: String, val caption: String) : FaMdBlock
    data object Divider : FaMdBlock
}

data class FaMdListItem(
    val level: Int,
    val ordered: Boolean,
    val number: Int?,
    val spans: List<FaInlineSpan>
)

object FirstAidMarkdownParser {
    // Wave5-C4: named constants (values byte-identical).
    private const val MAX_HEADING_LEVEL = 4
    private const val CODE_FENCE_GROUP_INDEX = 3


    private val HEADING = Regex("^(#{1,6})\\s+(.*)$")
    private val LIST_ITEM = Regex("^(\\s*)([-*]|\\d+[.)])\\s+(.*)$")

    // C5: a line that ends a paragraph — blank, divider, heading, table,
    // quote, or list item (checked against both the raw and trimmed line).
    private fun isSpecialLine(raw: String, trimmed: String): Boolean =
        trimmed.isEmpty() || trimmed == "---" || trimmed.startsWith("#") ||
            trimmed.startsWith("|") || trimmed.startsWith(">") ||
            LIST_ITEM.matches(raw) || LIST_ITEM.matches(trimmed)
    private val SEPARATOR_CELL = Regex("^:?-{1,}:?$")
    private val FIGURE = Regex("^\\[شكل:\\s*(\\S+)\\s*[—-]\\s*(.*)\\]$")

    /** Parses the inline subset: `code`, **bold**, *italic*, _italic_. */
    fun parseInline(text: String): List<FaInlineSpan> {
        val out = mutableListOf<FaInlineSpan>()
        val buf = StringBuilder()
        fun flush(bold: Boolean = false, italic: Boolean = false, code: Boolean = false) {
            if (buf.isNotEmpty()) {
                out += FaInlineSpan(buf.toString(), bold, italic, code)
                buf.clear()
            }
        }
        var i = 0
        while (i < text.length) {
            when {
                text[i] == '`' -> {
                    val end = text.indexOf('`', i + 1)
                    if (end > i) {
                        flush()
                        out += FaInlineSpan(text.substring(i + 1, end), code = true)
                        i = end + 1
                    } else { buf.append(text[i]); i++ }
                }
                text.startsWith("**", i) -> {
                    val end = text.indexOf("**", i + 2)
                    if (end > i + 1) {
                        flush()
                        out += FaInlineSpan(text.substring(i + 2, end), bold = true)
                        i = end + 2
                    } else { buf.append(text[i]); i++ }
                }
                text[i] == '*' || text[i] == '_' -> {
                    val mark = text[i]
                    val end = text.indexOf(mark, i + 1)
                    if (end > i + 1) {
                        flush()
                        out += FaInlineSpan(text.substring(i + 1, end), italic = true)
                        i = end + 1
                    } else { buf.append(text[i]); i++ }
                }
                else -> { buf.append(text[i]); i++ }
            }
        }
        flush()
        return out
    }

    private fun splitRow(line: String): List<String> =
        line.trim().removePrefix("|").removeSuffix("|")
            .split("|").map { it.trim() }

    private fun isSeparatorRow(cells: List<String>): Boolean =
        cells.isNotEmpty() && cells.all { SEPARATOR_CELL.matches(it) }

    private fun isSimpleBoxText(merged: String): Boolean =
        merged.startsWith("**اشرحها ببساطة")

    /** Splits a simple-box quote into its bold title and body spans:
     * the leading **…** run is the title, the rest the body. */
    private fun simpleBox(merged: String): FaMdBlock.SimpleBox {
        val end = merged.indexOf("**", 2)
        return if (end > 2) {
            FaMdBlock.SimpleBox(
                title = listOf(FaInlineSpan(merged.substring(2, end), bold = true)),
                body = parseInline(merged.substring(end + 2).trim())
            )
        } else {
            FaMdBlock.SimpleBox(title = parseInline(merged), body = emptyList())
        }
    }

    fun parse(markdown: String): List<FaMdBlock> {
        val blocks = mutableListOf<FaMdBlock>()
        val lines = markdown.replace("\r\n", "\n").split("\n")
        var i = 0
        while (i < lines.size) {
            val raw = lines[i]
            val line = raw.trim()
            when {
                line.isEmpty() -> i++

                line == "---" || line == "***" -> { blocks += FaMdBlock.Divider; i++ }

                HEADING.matches(line) -> {
                    val m = HEADING.matchEntire(line)!!
                    val level = minOf(m.groupValues[1].length, MAX_HEADING_LEVEL)
                    blocks += FaMdBlock.Heading(level, parseInline(m.groupValues[2].trim()))
                    i++
                }

                line.startsWith("|") -> {
                    val (block, next) = consumeTable(lines, i)
                    blocks += block
                    i = next
                }

                line.startsWith(">") -> {
                    val (block, next) = consumeQuote(lines, i)
                    blocks += block
                    i = next
                }

                LIST_ITEM.matches(raw) || LIST_ITEM.matches(line) -> {
                    val (block, next) = consumeList(lines, i)
                    blocks += block
                    i = next
                }

                else -> {
                    val (block, next) = consumeParagraph(lines, i)
                    if (block != null) blocks += block
                    i = next
                }
            }
        }
        return blocks
    }

    /** Consumes one table block starting at [start]; returns the
     * block and the first unconsumed line index (batch 5.7 extraction
     * of [parse]'s table branch, verbatim). */
    private fun consumeTable(lines: List<String>, start: Int): Pair<FaMdBlock, Int> {
        val tableLines = mutableListOf<String>()
        var i = start
        while (i < lines.size && lines[i].trim().startsWith("|")) {
            tableLines += lines[i].trim()
            i++
        }
        val allRows = tableLines.map { splitRow(it) }
        val bodyRows = allRows.drop(1).filterNot { isSeparatorRow(it) }
        val block = FaMdBlock.Table(
            header = allRows.first().map { parseInline(it) },
            rows = bodyRows.map { row -> row.map { parseInline(it) } }
        )
        return block to i
    }

    /** Consumes one quote block starting at [start]; returns the
     * block and the first unconsumed line index (batch 5.7 extraction
     * of [parse]'s quote branch, verbatim). */
    private fun consumeQuote(lines: List<String>, start: Int): Pair<FaMdBlock, Int> {
        val parts = mutableListOf<String>()
        var i = start
        while (i < lines.size && lines[i].trim().startsWith(">")) {
            parts += lines[i].trim().removePrefix(">").trim()
            i++
        }
        val merged = parts.joinToString(" ").trim()
        val block = if (isSimpleBoxText(merged)) simpleBox(merged)
        else FaMdBlock.Quote(parseInline(merged))
        return block to i
    }

    /** N6: consumes one list block starting at [start]; returns the
     * block and the first unconsumed line index. */
    private fun consumeList(lines: List<String>, start: Int): Pair<FaMdBlock, Int> {
        val items = mutableListOf<FaMdListItem>()
        var i = start
        while (i < lines.size) {
            val candidate = lines[i]
            val m = LIST_ITEM.matchEntire(candidate) ?: LIST_ITEM.matchEntire(candidate.trim())
            if (m == null) break
            val indent = m.groupValues[1].length
            val marker = m.groupValues[2]
            val ordered = marker.first().isDigit()
            items += FaMdListItem(
                level = indent / 2,
                ordered = ordered,
                number = if (ordered) marker.trim('.', ')').toIntOrNull() else null,
                spans = parseInline(m.groupValues[CODE_FENCE_GROUP_INDEX].trim())
            )
            i++
        }
        return FaMdBlock.ListBlock(items) to i
    }

    /** N6: consumes one paragraph (consecutive non-blank, non-special
     * lines) starting at [start]; returns its block (a figure when the
     * merged text is a figure line, null when empty) and the first
     * unconsumed line index. */
    private fun consumeParagraph(lines: List<String>, start: Int): Pair<FaMdBlock?, Int> {
        val parts = mutableListOf<String>()
        var i = start
        while (i < lines.size) {
            val l = lines[i].trim()
            if (isSpecialLine(lines[i], l)) break
            parts += l
            i++
        }
        val merged = parts.joinToString(" ").trim()
        val fig = FIGURE.matchEntire(merged)
        val block = when {
            fig != null -> FaMdBlock.Figure(fig.groupValues[1], fig.groupValues[2].trim())
            merged.isNotEmpty() -> FaMdBlock.Paragraph(parseInline(merged))
            else -> null
        }
        return block to i
    }
}

// ---------------------------------------------------------------------
// Compose renderer (05-reference model): lesson cards with Kufi
// headings, the gold «اشرحها ببساطة» box, maroon-header RTL tables.
// ---------------------------------------------------------------------

@Composable
private fun List<FaInlineSpan>.toAnnotated(
    boldColor: Color? = null,
    baseFamily: FontFamily = NotoSansArabicFontFamily
): AnnotatedString = buildAnnotatedString {
    for (span in this@toAnnotated) {
        val style = SpanStyle(
            fontWeight = if (span.bold) FontWeight.Bold else null,
            fontStyle = if (span.italic) FontStyle.Italic else null,
            fontFamily = if (span.code) FontFamily.Monospace else baseFamily,
            color = if (span.bold && boldColor != null) boldColor else Color.Unspecified,
            background = if (span.code) faGoldTint() else Color.Unspecified
        )
        withStyle(style) { append(span.text) }
    }
}

@Composable
fun FirstAidReferenceView(
    markdown: String,
    modifier: Modifier = Modifier,
    figureFile: (String) -> File? = { null },
    figureCaption: (String) -> String? = { null }
) {
    val blocks = remember(markdown) { FirstAidMarkdownParser.parse(markdown) }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(11.dp)) {
        for (block in blocks) {
            when (block) {
                is FaMdBlock.Heading -> FaMdHeading(block)
                is FaMdBlock.Paragraph -> Text(
                    block.spans.toAnnotated(boldColor = faAccentText()),
                    fontFamily = NotoSansArabicFontFamily,
                    fontSize = 13.5.sp, lineHeight = 24.sp, color = faInk()
                )
                is FaMdBlock.ListBlock -> FaMdList(block)
                is FaMdBlock.Table -> FaMdTable(block.header, block.rows)
                is FaMdBlock.SimpleBox -> FaSimpleBox(block)
                is FaMdBlock.Quote -> Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(faChipCodeBg())
                        .padding(12.dp)
                ) {
                    Text(
                        block.spans.toAnnotated(),
                        fontFamily = NotoSansArabicFontFamily,
                        fontSize = 13.sp, lineHeight = 23.sp, color = faInk()
                    )
                }
                is FaMdBlock.Figure -> FaFigure(block, figureFile, figureCaption)
                FaMdBlock.Divider -> HorizontalDivider(color = faLine())
            }
        }
    }
}

@Composable
private fun FaMdHeading(block: FaMdBlock.Heading) {
    val (size, color) = when (block.level) {
        1 -> 19.5.sp to faHeading()
        2 -> 16.5.sp to faHeading()
        HEADING_LEVEL_3 -> 14.5.sp to FaColors.Maroon
        else -> 13.5.sp to FaColors.Maroon
    }
    Text(
        block.spans.toAnnotated(baseFamily = NotoKufiFontFamily),
        fontFamily = NotoKufiFontFamily, fontWeight = FontWeight.Bold,
        fontSize = size, lineHeight = size * 1.5f, color = color,
        modifier = Modifier.padding(top = 4.dp)
    )
}

@Composable
private fun FaMdList(block: FaMdBlock.ListBlock) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        for (item in block.items) {
            Row(modifier = Modifier.padding(start = (item.level * 18).dp)) {
                Text(
                    if (item.ordered) "${item.number ?: ""}. " else "•  ",
                    fontFamily = NotoSansArabicFontFamily, fontWeight = FontWeight.Bold,
                    fontSize = 13.5.sp, color = faAccentText()
                )
                Text(
                    item.spans.toAnnotated(boldColor = faAccentText()),
                    fontFamily = NotoSansArabicFontFamily,
                    fontSize = 13.5.sp, lineHeight = 23.sp, color = faInk()
                )
            }
        }
    }
}

/** The «اشرحها ببساطة» box of the 05-reference model: warm gold
 * gradient card, white icon tile, gold-deep title, warm-brown body.
 * 1.2.62: dark variant (dark maroon gradient + surface-variant tile +
 * faInk body) — the light gradient stayed a bright patch with
 * low-contrast text in dark mode. */
@Composable
private fun FaSimpleBox(block: FaMdBlock.SimpleBox) {
    val dark = sy.medpro.watani.ui.theme.wataniDarkTheme()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(17.dp))
            .background(
                androidx.compose.ui.graphics.Brush.linearGradient(
                    if (dark) listOf(
                        sy.medpro.watani.ui.theme.DarkMaroonSurfaceVariant,
                        sy.medpro.watani.ui.theme.DarkMaroonSurface
                    ) else listOf(sy.medpro.watani.ui.theme.IvoryGradientStart, sy.medpro.watani.ui.theme.IvoryGradientEnd)
                )
            )
            .padding(13.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(if (dark) sy.medpro.watani.ui.theme.DarkMaroonSurface else Color.White),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Filled.Lightbulb, contentDescription = null,
                tint = faGoldText(), modifier = Modifier.size(19.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                block.title.toAnnotated(baseFamily = NotoKufiFontFamily),
                fontFamily = NotoKufiFontFamily, fontWeight = FontWeight.ExtraBold,
                fontSize = 12.8.sp, color = faGoldDeepText()
            )
            if (block.body.isNotEmpty()) {
                Text(
                    block.body.toAnnotated(),
                    fontFamily = NotoSansArabicFontFamily,
                    fontSize = 12.3.sp, lineHeight = 21.5.sp, color = if (dark) faInk() else sy.medpro.watani.ui.theme.MarkdownCodeInk,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
    }
}

/** RTL table (05-reference model): maroon header row, zebra body rows,
 * first column bold maroon. ≤4 columns flex by weight; wider tables
 * scroll horizontally with a per-column minimum width. */
@Composable
fun FaMdTable(
    header: List<List<FaInlineSpan>>,
    rows: List<List<List<FaInlineSpan>>>,
    modifier: Modifier = Modifier
) {
    val colCount = maxOf(header.size, rows.maxOfOrNull { it.size } ?: 0)
    if (colCount == 0) return
    val wide = colCount > TABLE_MAX_FLEX_COLUMNS
    val table: @Composable () -> Unit = {
        Column(
            modifier = if (wide) Modifier.width((colCount * TABLE_COLUMN_WIDTH_DP).dp) else Modifier.fillMaxWidth()
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 11.dp, topEnd = 11.dp))
                    .background(FaColors.Maroon)
            ) {
                for (c in 0 until colCount) {
                    val cell = header.getOrNull(c)
                    Text(
                        cell?.toAnnotated() ?: AnnotatedString(""),
                        fontFamily = NotoSansArabicFontFamily, fontWeight = FontWeight.Bold,
                        fontSize = 11.6.sp, color = sy.medpro.watani.ui.theme.MarkdownChipPaper,
                        modifier = (if (wide) Modifier.width(150.dp) else Modifier.weight(1f))
                            .padding(horizontal = 9.dp, vertical = 7.dp)
                    )
                }
            }
            rows.forEachIndexed { r, row ->
                FaMdBodyRow(row = row, colCount = colCount, wide = wide, zebra = r % 2 == 1)
                if (r < rows.lastIndex) HorizontalDivider(color = faLine(), thickness = 1.dp)
            }
        }
    }
    FaCard(modifier = modifier.fillMaxWidth()) {
        Box(modifier = Modifier.padding(12.dp)) {
            if (wide) {
                Box(modifier = Modifier.horizontalScroll(rememberScrollState())) { table() }
            } else {
                table()
            }
        }
    }
}

/** One body row of [FaMdTable] (extracted 1.2.62 — LongMethod budget).
 *  Zebra striping follows the theme: dark surface variant at night,
 *  ivory tint by day; the first column is the bold accent label. */
@Composable
private fun FaMdBodyRow(
    row: List<List<FaInlineSpan>>,
    colCount: Int,
    wide: Boolean,
    zebra: Boolean
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (zebra) {
                    if (sy.medpro.watani.ui.theme.wataniDarkTheme()) {
                        sy.medpro.watani.ui.theme.DarkMaroonSurfaceVariant
                    } else {
                        sy.medpro.watani.ui.theme.MarkdownQuotePaper
                    }
                } else {
                    Color.Transparent
                }
            )
    ) {
        for (c in 0 until colCount) {
            val cell = row.getOrNull(c)
            Text(
                cell?.toAnnotated() ?: AnnotatedString(""),
                fontFamily = NotoSansArabicFontFamily,
                fontWeight = if (c == 0) FontWeight.Bold else FontWeight.Normal,
                fontSize = 11.sp, lineHeight = 17.sp,
                color = if (c == 0) faAccentText() else faInk(),
                modifier = (if (wide) Modifier.width(150.dp) else Modifier.weight(1f))
                    .padding(horizontal = 9.dp, vertical = 6.dp)
            )
        }
    }
}

/** A Step-1 figure at its in-text marker: the downloaded image when
 * present, otherwise a captioned placeholder (never a broken box). */
@Composable
private fun FaFigure(
    block: FaMdBlock.Figure,
    figureFile: (String) -> File?,
    figureCaption: (String) -> String?
) {
    val file = figureFile(block.mediaId)
    val bitmap = remember(file?.absolutePath, file?.length()) {
        file?.takeIf { it.exists() && it.length() > 0 }?.let {
            // Decode at display size (1.2.48, item 6): the figure
            // renders at slot width, so the decode subsamples to
            // that width instead of holding the full source bitmap.
            sy.medpro.watani.ui.ImageDecode.decodeFileDownsampled(
                it.absolutePath, sy.medpro.watani.ui.ImageDecode.FIGURE_TARGET_WIDTH_PX
            )
        }
    }
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = block.caption,
                contentScale = ContentScale.FillWidth,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(faChipCodeBg())
                    .padding(14.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "شكل ${block.mediaId} — يُنزَّل مع الوحدة ويظهر هنا عند توفره",
                    fontFamily = NotoSansArabicFontFamily, fontSize = 12.sp, color = faMuted()
                )
            }
        }
        val caption = figureCaption(block.mediaId) ?: block.caption
        if (caption.isNotBlank()) {
            Text(
                caption, fontFamily = NotoSansArabicFontFamily,
                fontSize = 11.5.sp, lineHeight = 18.sp, color = faMuted()
            )
        }
    }
    Spacer(modifier = Modifier.height(2.dp))
}
