@file:Suppress("TooManyFunctions") // one cohesive unit-screen parts file

package sy.medpro.watani.ui.concepts

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.text.ClickableText
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.ConceptDiffTableDto
import sy.medpro.watani.data.ConceptHighlightDto
import sy.medpro.watani.data.ConceptSelfTestDto
import sy.medpro.watani.data.conceptHighlightBadge
import sy.medpro.watani.data.conceptHighlightSpans
import sy.medpro.watani.data.resolveSelfTestCorrectIndex
import sy.medpro.watani.data.safeOptionTexts
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.successInk


/** Guide highlight paints: phrase yellow + badge pale yellow. */
@Suppress("MagicNumber") // the literal IS the highlight colour
private val HighlightYellow = androidx.compose.ui.graphics.Color(0xFFFFEB3B)
@Suppress("MagicNumber") // the literal IS the highlight colour
private val HighlightInk = androidx.compose.ui.graphics.Color(0xFF3E2723)
@Suppress("MagicNumber") // the literal IS the highlight colour
private val HighlightBadgeYellow = androidx.compose.ui.graphics.Color(0xFFFFF59D)
@Suppress("MagicNumber") // the literal IS the highlight colour
private val HighlightBadgeInk = androidx.compose.ui.graphics.Color(0xFF6D1B2E)

/**
 * Self-test / diff-table / rich-text family of the concepts unit
 * page (Wave 5 cluster 5 batch 5.3: extracted from
 * ConceptsScreens.kt for its TooManyFunctions cure). The card is
 * a slim host; its chip, option row and revealed footer are
 * children below, verbatim.
 */

@Composable
internal fun ConceptSelfTestCard(
    test: ConceptSelfTestDto,
    bankAvailable: Boolean,
    onOpenQuestionById: (String) -> Unit
) {
    // Crash fix 1.2.75 (Bug 1): null option elements injected
    // by Moshi crash the option row's Text() — null -> "".
    val options = safeOptionTexts(test.options)
    val correctIndex = remember(test.correctIndex, options.size) {
        resolveSelfTestCorrectIndex(test.correctIndex, options.size)
    }
    // 1.2.31: saveable — a revealed answer stays revealed across
    // the trip to the bank question and back (was plain remember,
    // so the whole card reset on return).
    var revealed by rememberSaveable(test.qid ?: "", test.text ?: "") { mutableStateOf(false) }

    // Items 4+5 migration: LibCard surface (white, soft shadow, no
    // border). Option rows keep a thin functional line border —
    // libLine() normally, the semantic green only once the
    // correct answer is revealed.
    sy.medpro.watani.ui.library.LibCard(
        modifier = Modifier.fillMaxWidth(),
        radius = 20.dp
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            ConceptSelfTestBankChip(test.bank)
            ConceptRichText(test.text ?: "", fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
            Spacer(modifier = Modifier.height(10.dp))
            options.forEachIndexed { idx, option ->
                ConceptSelfTestOptionRow(option = option, isCorrect = revealed && idx == correctIndex)
            }
            Spacer(modifier = Modifier.height(10.dp))
            if (!revealed) {
                OutlinedButton(
                    onClick = { revealed = true },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, sy.medpro.watani.ui.library.libLine()),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = brandInk())
                ) {
                    Text(sy.medpro.watani.data.tr("إظهار الجواب"), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            } else {
                ConceptSelfTestRevealedFooter(
                    test = test,
                    correctIndex = correctIndex,
                    options = options,
                    bankAvailable = bankAvailable,
                    onOpenQuestionById = onOpenQuestionById
                )
            }
        }
    }
}


/** The bank-source chip of the self-test card («من البنك» /
 * «من بنك دمشق»), verbatim from ConceptSelfTestCard. */
@Composable
internal fun ConceptSelfTestBankChip(bank: String?) {
    if (!bank.isNullOrBlank()) {
        Surface(
            color = brandInk().copy(alpha = 0.1f),
            shape = RoundedCornerShape(8.dp)
        ) {
            Text(sy.medpro.watani.data.tr(if (bank == "watani") "من البنك" else "من بنك دمشق"),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = brandInk(),
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
    }
}

/** One option row of the self-test card, verbatim from
 * ConceptSelfTestCard (the semantic green appears only once the
 * correct answer is revealed). */
@Composable
internal fun ConceptSelfTestOptionRow(option: String, isCorrect: Boolean) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (isCorrect) {
            successInk().copy(alpha = 0.10f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(
            1.dp,
            if (isCorrect) successInk()
            else sy.medpro.watani.ui.library.libLine()
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                option,
                fontSize = 13.5.sp,
                modifier = Modifier.weight(1f)
            )
            if (isCorrect) {
                Icon(
                    Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = successInk(),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

/** The revealed state of the self-test card: the correct
 * answer line, the note, and the open-in-bank button — verbatim
 * from ConceptSelfTestCard. */
@Composable
internal fun ConceptSelfTestRevealedFooter(
    test: ConceptSelfTestDto,
    correctIndex: Int?,
    options: List<String>,
    bankAvailable: Boolean,
    onOpenQuestionById: (String) -> Unit
) {
    if (correctIndex != null) {
        Text(sy.medpro.watani.data.tr("الإجابة الصحيحة: ${options.getOrNull(correctIndex) ?: ""}"),
            fontWeight = FontWeight.Bold,
            fontSize = 13.5.sp,
            color = successInk()
        )
    }
    if (!test.note.isNullOrBlank()) {
        Spacer(modifier = Modifier.height(6.dp))
        ConceptRichText(test.note, fontSize = 13.sp)
    }
    val qid = test.qid?.trim().orEmpty()
    if (bankAvailable && qid.isNotEmpty()) {
        Spacer(modifier = Modifier.height(10.dp))
        Button(
            onClick = { onOpenQuestionById(qid) },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
            shape = RoundedCornerShape(10.dp)
        ) {
            Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(sy.medpro.watani.data.tr("افتح السؤال في البنك"), fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
    }
}

@Composable
internal fun ConceptDiffTable(table: ConceptDiffTableDto) {
    val columns = table.columns.orEmpty()
    val rows = table.rows.orEmpty()
    val scrollState = rememberScrollState()
    Surface(
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, sy.medpro.watani.ui.library.libLine()),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.horizontalScroll(scrollState)) {
            ConceptDiffTableHeader(columns)
            rows.forEachIndexed { rowIndex, row ->
                ConceptDiffTableRow(columns, row, rowIndex, rowIndex == rows.lastIndex)
            }
        }
    }
}

@Composable
internal fun ConceptBlockTitle(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = brandInk(), modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text(sy.medpro.watani.data.tr(title), fontWeight = FontWeight.Bold, fontSize = 16.sp, color = brandInk())
    }
}

@Suppress("LongParameterList") // text style + highlight wiring, one call shape
@Composable
internal fun ConceptRichText(
    text: String,
    modifier: Modifier = Modifier,
    fontSize: androidx.compose.ui.unit.TextUnit = 14.sp,
    fontWeight: FontWeight = FontWeight.Normal,
    highlights: List<ConceptHighlightDto> = emptyList(),
    bankQids: Set<String> = emptySet(),
    onOpenQuestionById: (String) -> Unit = {}
) {
    val lines = remember(text) { text.split('\n') }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        lines.forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty()) {
                Spacer(modifier = Modifier.height(4.dp))
            } else if (line.startsWith("- ")) {
                Row {
                    Text(sy.medpro.watani.data.tr("• "),
                        fontSize = fontSize,
                        fontWeight = FontWeight.Bold,
                        color = brandInk()
                    )
                    ConceptLineText(
                        line = line.removePrefix("- "),
                        fontSize = fontSize,
                        fontWeight = fontWeight,
                        highlights = highlights,
                        bankQids = bankQids,
                        onOpenQuestionById = onOpenQuestionById,
                        modifier = Modifier.weight(1f)
                    )
                }
            } else {
                ConceptLineText(
                    line = line,
                    fontSize = fontSize,
                    fontWeight = fontWeight,
                    highlights = highlights,
                    bankQids = bankQids,
                    onOpenQuestionById = onOpenQuestionById
                )
            }
        }
    }
}

/**
 * One explanation line. Without a located highlight it is the
 * plain [Text] it always was; with one, the phrase is painted
 * yellow, its «وطني ×N — آخر دورة …» badge follows inline, and
 * tapping the badge opens the first of its questions that is
 * actually in a downloaded bank (no dead tap otherwise).
 */
@Suppress("LongParameterList") // mirrors ConceptRichText wiring
@Composable
private fun ConceptLineText(
    line: String,
    fontSize: androidx.compose.ui.unit.TextUnit,
    fontWeight: FontWeight,
    highlights: List<ConceptHighlightDto>,
    bankQids: Set<String>,
    onOpenQuestionById: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val spans = remember(line, highlights) { conceptHighlightSpans(line, highlights) }
    if (spans.isEmpty()) {
        Text(
            text = conceptAnnotated(line),
            fontSize = fontSize,
            lineHeight = 22.sp,
            fontWeight = fontWeight,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = modifier
        )
        return
    }
    val annotated = remember(line, spans, bankQids) {
        conceptAnnotated(line, spans, bankQids)
    }
    ClickableText(
        text = annotated,
        style = androidx.compose.ui.text.TextStyle(
            fontSize = fontSize,
            lineHeight = 22.sp,
            fontWeight = fontWeight,
            color = MaterialTheme.colorScheme.onSurface
        ),
        modifier = modifier,
        onClick = { offset ->
            annotated.getStringAnnotations("conceptQid", offset, offset)
                .firstOrNull()?.item?.takeIf { it.isNotEmpty() }
                ?.let(onOpenQuestionById)
        }
    )
}

/** [conceptAnnotated] plus yellow guide highlights and badges. */
internal fun conceptAnnotated(
    line: String,
    spans: List<sy.medpro.watani.data.ConceptHighlightSpan>,
    bankQids: Set<String>
): AnnotatedString = buildAnnotatedString {
    var cursor = 0
    for (span in spans) {
        if (span.start > cursor) appendConceptSpans(line.substring(cursor, span.start), 0)
        withStyle(
            SpanStyle(
                background = HighlightYellow,
                color = HighlightInk,
                fontWeight = FontWeight.Bold
            )
        ) { append(line.substring(span.start, span.end)) }
        val qid = span.highlight.qids.orEmpty()
            .map { it.trim() }.firstOrNull { it in bankQids }.orEmpty()
        pushStringAnnotation("conceptQid", qid)
        withStyle(
            SpanStyle(
                background = HighlightBadgeYellow,
                color = HighlightBadgeInk,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp
            )
        ) { append(" ${conceptHighlightBadge(span.highlight)} ") }
        pop()
        cursor = span.end
    }
    if (cursor < line.length) appendConceptSpans(line.substring(cursor), 0)
}

/** The **bold** span scanner of [ConceptRichText] (batch 5.3:
 * the original while loop carried the file's
 * LoopWithTooManyJumpStatements entry — the scan is now a
 * tail-recursive walk with identical append order: plain text
 * before a span, the bold span, then the rest; an unterminated
 * span appends the remainder verbatim). */
internal fun conceptAnnotated(line: String): AnnotatedString {
    if (!line.contains("**")) return AnnotatedString(line)
    return buildAnnotatedString { appendConceptSpans(line, 0) }
}

private fun AnnotatedString.Builder.appendConceptSpans(line: String, from: Int) {
    val start = line.indexOf("**", from)
    val end = if (start >= 0) line.indexOf("**", start + 2) else -1
    when {
        start < 0 -> append(line.substring(from))
        end < 0 -> {
            if (start > from) append(line.substring(from, start))
            append(line.substring(start))
        }
        else -> {
            if (start > from) append(line.substring(from, start))
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                append(line.substring(start + 2, end))
            }
            appendConceptSpans(line, end + 2)
        }
    }
}
