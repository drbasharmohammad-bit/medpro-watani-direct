package sy.medpro.watani.ui.newtools

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle

/**
 * Lesson body parsing (1.2.83 radiology lessons).
 *
 * The first lesson content shipped with headings (###), bullets
 * (- ) and numbered items (1. 2. ...) embedded INLINE inside
 * paragraphs, separated by spaces instead of newlines, while the
 * old parser only recognised markers at line start — so ### showed
 * literally and the whole lesson collapsed into packed paragraphs.
 *
 * This parser therefore accepts markers ANYWHERE in the text:
 *  - `### title` headings, even mid-paragraph; a long inline
 *    heading with prose attached is cut at its first sentence end.
 *  - `- item` bullets, even mid-paragraph. Lesson prose uses the
 *    em dash (—) for punctuation, so " - " is always a bullet;
 *    a hyphen after a digit on the same line (60 - 70) is a range.
 *  - `1. item` numbered items, sequence-checked (1, 2, 3, ...)
 *    so measurements and decimals never split a paragraph.
 * Paragraphs are split into short blocks of at most two sentences.
 * Normalized content (one marker per line, blank lines around
 * headings) parses to exactly the same blocks.
 *
 * Mirror implementation: tools-convert/normalize_radiology_lessons.py
 * (content normalizer) — keep the two marker rules in agreement.
 */

internal enum class LessonBlockKind { HEADING, BULLET, NUMBERED, PARAGRAPH }

internal data class LessonBlock(
    val kind: LessonBlockKind,
    val text: String,
    val number: Int = 0
)

private data class LessonMarker(
    val start: Int,
    val end: Int,
    val kind: LessonBlockKind,
    val number: Int
)

private const val BOLD_MARKER = "**"
private const val HEADING_MAX_CHARS = 90
private const val HEADING_MIN_CUT = 15
private const val PARAGRAPH_MAX_SENTENCES = 2

private val MARKER_REGEX = Regex("""(#{1,6}[ \t]+)|([-•][ \t]+)|(\d{1,2})[.)][ \t]+""")
private val WHITESPACE_REGEX = Regex("""\s+""")
private val BLANK_LINE_REGEX = Regex("""\n\s*\n""")
private val SENTENCE_REGEX = Regex("""(?<=[.؟!])\s+""")
private val HEADING_CUT_REGEX = Regex("""[.؟!:]\s""")
private val STRAY_HEADING_REGEX = Regex("""#{2,6}\s*""")

/** Split a lesson body into renderable blocks (see file doc). */
internal fun parseLessonBody(body: String): List<LessonBlock> {
    val text = body.replace("\r\n", "\n")
    val markers = findLessonMarkers(text)
    val blocks = mutableListOf<LessonBlock>()
    val firstStart = markers.firstOrNull()?.start ?: text.length
    blocks += paragraphBlocks(text.substring(0, firstStart))
    markers.forEachIndexed { index, marker ->
        val stop = markers.getOrNull(index + 1)?.start ?: text.length
        val segment = text.substring(marker.end, stop)
        blocks += markerBlocks(marker, segment)
    }
    return blocks.filter { it.text.isNotEmpty() }
}

/** Accepted markers in order, with the numbered-sequence guard. */
private fun findLessonMarkers(text: String): List<LessonMarker> {
    val markers = mutableListOf<LessonMarker>()
    var expectedNumber = 1
    for (match in MARKER_REGEX.findAll(text)) {
        val marker = acceptedMarker(text, match, expectedNumber)
        if (marker != null) {
            markers.add(marker)
            expectedNumber = when (marker.kind) {
                LessonBlockKind.HEADING -> 1
                LessonBlockKind.NUMBERED -> marker.number + 1
                else -> expectedNumber
            }
        }
    }
    return markers
}

/** One regex match -> marker, or null when a guard rejects it. */
private fun acceptedMarker(
    text: String,
    match: MatchResult,
    expectedNumber: Int
): LessonMarker? {
    val start = match.range.first
    val precededOk = start == 0 || text[start - 1].isWhitespace()
    val heading = match.groups[1]
    val bullet = match.groups[2]
    val numbered = match.groups[3]
    return when {
        !precededOk -> null
        heading != null -> LessonMarker(
            start, match.range.last + 1, LessonBlockKind.HEADING, 0
        )
        bullet != null && !isRangeHyphen(text, start) -> LessonMarker(
            start, match.range.last + 1, LessonBlockKind.BULLET, 0
        )
        numbered != null && numbered.value.toInt() == expectedNumber ->
            LessonMarker(
                start, match.range.last + 1,
                LessonBlockKind.NUMBERED, expectedNumber
            )
        else -> null
    }
}

/** "60 - 70" is a range; a bullet after a line break is not. */
private fun isRangeHyphen(text: String, start: Int): Boolean {
    val before = text.substring(0, start)
    val prevNonSpace = before.trimEnd().lastOrNull()
    val sameLine = start > 0 && text[start - 1] != '\n'
    return sameLine && prevNonSpace?.isDigit() == true
}

/** Blocks for one marker's segment (heading may carry prose). */
private fun markerBlocks(marker: LessonMarker, segment: String): List<LessonBlock> =
    when (marker.kind) {
        LessonBlockKind.HEADING -> headingBlocks(segment)
        LessonBlockKind.BULLET -> listOf(
            LessonBlock(LessonBlockKind.BULLET, collapseWhitespace(segment))
        )
        LessonBlockKind.NUMBERED -> listOf(
            LessonBlock(
                LessonBlockKind.NUMBERED,
                collapseWhitespace(segment),
                marker.number
            )
        )
        LessonBlockKind.PARAGRAPH -> paragraphBlocks(segment)
    }

/** Heading segment -> heading block (+ paragraph if prose ran in). */
private fun headingBlocks(segment: String): List<LessonBlock> {
    val trimmed = segment.trim()
    val newline = trimmed.indexOf('\n')
    return if (newline >= 0) {
        val title = collapseWhitespace(trimmed.substring(0, newline))
        listOf(LessonBlock(LessonBlockKind.HEADING, title)) +
            paragraphBlocks(trimmed.substring(newline + 1))
    } else {
        inlineHeadingBlocks(collapseWhitespace(trimmed))
    }
}

/** Inline heading: cut an over-long title at its first sentence end. */
private fun inlineHeadingBlocks(title: String): List<LessonBlock> {
    val cut = HEADING_CUT_REGEX.findAll(title)
        .map { it.range.first + 1 }
        .firstOrNull { it in HEADING_MIN_CUT..HEADING_MAX_CHARS }
    return if (title.length <= HEADING_MAX_CHARS || cut == null) {
        listOf(LessonBlock(LessonBlockKind.HEADING, title))
    } else {
        listOf(LessonBlock(LessonBlockKind.HEADING, title.substring(0, cut).trim())) +
            paragraphBlocks(title.substring(cut).trim())
    }
}

/** Short paragraphs: at most two sentences per block. */
private fun paragraphBlocks(text: String): List<LessonBlock> =
    text.split(BLANK_LINE_REGEX).flatMap { chunk ->
        val collapsed = collapseWhitespace(chunk)
        val sentences = collapsed.split(SENTENCE_REGEX)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        sentences.chunked(PARAGRAPH_MAX_SENTENCES).map { group ->
            LessonBlock(LessonBlockKind.PARAGRAPH, group.joinToString(" "))
        }
    }

private fun collapseWhitespace(text: String): String =
    text.trim().split(WHITESPACE_REGEX).joinToString(" ")

/**
 * Inline `**bold**` spans rendered bold; unmatched markers and any
 * stray heading hashes are stripped so no markdown ever shows.
 */
internal fun lessonAnnotatedText(text: String): AnnotatedString =
    buildAnnotatedString {
        var rest = text.replace(STRAY_HEADING_REGEX, "")
        while (true) {
            val open = rest.indexOf(BOLD_MARKER)
            val close = if (open >= 0) {
                rest.indexOf(BOLD_MARKER, open + BOLD_MARKER.length)
            } else {
                -1
            }
            if (open < 0 || close < 0) {
                append(rest.replace(BOLD_MARKER, ""))
                break
            }
            append(rest.substring(0, open))
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                append(rest.substring(open + BOLD_MARKER.length, close))
            }
            rest = rest.substring(close + BOLD_MARKER.length)
        }
    }
