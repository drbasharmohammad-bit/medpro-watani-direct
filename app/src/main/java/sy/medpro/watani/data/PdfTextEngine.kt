package sy.medpro.watani.data

import android.content.Context
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.interactive.action.PDActionGoTo
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageDestination
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineNode
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.StringWriter
import java.security.MessageDigest

/**
 * PDF text layer for the internal reader (build 1.2.37).
 *
 * This engine is TEXT ONLY. (Build 1.2.52: rendering moved to
 * PDFium and the primary text layer with it — see
 * [PdfiumTextEngine]; this PDFBox engine remains as the text
 * layer's fallback, under the policy pinned there.) PDFBox
 * Android extracts, per page, every word with its
 * bounding box as page fractions (0..1, y measured from the TOP of the
 * page — the same normalized space the reader's freehand strokes use),
 * plus the document outline. The result is cached on disk as Moshi
 * JSON under filesDir/pdf_text_index/, keyed by a SHA-1 of the file's
 * absolute path + length + lastModified, so a replaced book file
 * re-extracts and an untouched one never does.
 *
 * Graceful degradation is the contract: ANY failure (corrupt file,
 * encrypted file, a PDFBox quirk on an odd producer) returns null and
 * the reader simply runs without its text features — search, text
 * highlighting and the outline stay silently absent.
 */

/** One extracted word and its box as page fractions, y from the top. */
@JsonClass(generateAdapter = true)
data class WordBox(
    @Json(name = "text") val text: String,
    @Json(name = "x0") val x0: Float,
    @Json(name = "y0") val y0: Float,
    @Json(name = "x1") val x1: Float,
    @Json(name = "y1") val y1: Float
)

/** All words of one page, in reading order (stripper position sort). */
@JsonClass(generateAdapter = true)
data class PageText(
    @Json(name = "page") val page: Int,
    @Json(name = "words") val words: List<WordBox>
)

/** One outline (bookmarks) entry of the PDF itself. */
@JsonClass(generateAdapter = true)
data class OutlineItem(
    @Json(name = "title") val title: String,
    @Json(name = "page") val page: Int,
    @Json(name = "level") val level: Int
)

/** The whole text index of one book: pages + outline. */
@JsonClass(generateAdapter = true)
data class BookTextIndex(
    @Json(name = "pages") val pages: List<PageText>,
    @Json(name = "outline") val outline: List<OutlineItem>
)

/**
 * One search hit: the words [wordStart]..[wordEnd] (inclusive) of
 * [page] cover the matched phrase — and, when the phrase crosses a
 * page break (1.2.75, P1-6), [endPage]/[endWord] cover its tail:
 * the words 0..[endWord] of [endPage]. For a same-page hit
 * [endPage] == [page] and [endWord] == [wordEnd], so every
 * pre-1.2.75 construction keeps meaning exactly what it meant.
 */
data class SearchHit(
    val page: Int,
    val wordStart: Int,
    val wordEnd: Int,
    val endPage: Int = page,
    val endWord: Int = wordEnd
) {
    /** True when the matched phrase straddles a page break. */
    val crossesPages: Boolean get() = endPage != page
}

/** One clickable PDF link (1.2.75, P2-6): a link annotation's rect
 * as page fractions (the reader's normalized space), with either an
 * internal destination page or an external URI — never both, and
 * never neither (a link with no usable target is dropped at
 * extraction, not carried around). */
@JsonClass(generateAdapter = true)
data class PdfLink(
    @Json(name = "page") val page: Int,
    @Json(name = "x0") val x0: Float,
    @Json(name = "y0") val y0: Float,
    @Json(name = "x1") val x1: Float,
    @Json(name = "y1") val y1: Float,
    @Json(name = "destPage") val destPage: Int? = null,
    @Json(name = "uri") val uri: String? = null
)

// 1.2.75: the 14 functions ARE the text engine (normalize,
// search, snippets, links, reflow, outline) - one engine, one
// object; splitting it would scatter one pipeline.
@Suppress("TooManyFunctions")
object PdfTextEngine {

    private const val ARABIC_DIACRITIC_RANGE_START = 0x064B
    private const val ARABIC_DIACRITIC_RANGE_END = 0x0652
    private const val ARABIC_SUPERSCRIPT_ALEF = 0x0670
    private const val ARABIC_TATWEEL = 0x0640
    private const val ARABIC_INDIC_DIGIT_ZERO = 0x0660

    // PDFBoxResourceLoader.init must run exactly once per process.
    @Volatile
    private var resourceLoaderReady = false

    private fun ensureResourceLoader(context: Context) {
        if (resourceLoaderReady) return
        synchronized(PdfTextEngine::class.java) {
            if (!resourceLoaderReady) {
                PDFBoxResourceLoader.init(context.applicationContext)
                resourceLoaderReady = true
            }
        }
    }

    private val moshi: Moshi by lazy {
        sy.medpro.watani.security.NetworkFactory.moshi
    }

    private fun cacheFile(context: Context, file: File): File {
        val raw = "${file.absolutePath}|${file.length()}|${file.lastModified()}"
        val digest = MessageDigest.getInstance("SHA-1")
            .digest(raw.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return File(File(context.filesDir, "pdf_text_index"), "$digest.json")
    }

    /**
     * Loads the book's text index: disk cache when present, PDFBox
     * extraction (then cached) otherwise. Null on ANY failure — the
     * caller treats null as "this book has no text layer features".
     *
     * Audit fix (21 Nov 2026, SEC-S1): the index is the book's FULL
     * text (every word, with positions) and was cached as PLAINTEXT
     * JSON in filesDir/pdf_text_index — for library books that had
     * been decrypted only in memory, the index silently undid the
     * encryption at rest, survived temp cleanup, and was missing
     * from the revocation wipe. The cache now goes through
     * [SectionCacheCrypto] (the app's central encrypted store:
     * AES-GCM via ContentEncryption): writes are ciphertext, reads
     * decrypt, and a legacy plaintext index is migrated to
     * ciphertext on its first read. The directory is also in the
     * revocation wipe (RestrictedInventory).
     */
    suspend fun load(context: Context, file: File): BookTextIndex? =
        withContext(Dispatchers.IO) {
            try {
                val adapter = moshi.adapter(BookTextIndex::class.java)
                val cached = cacheFile(context, file)
                if (cached.isFile) {
                    try {
                        val text = SectionCacheCrypto.readText(context, cached)
                        if (text != null) {
                            adapter.fromJson(text)?.let { return@withContext it }
                        }
                    } catch (_: Exception) {
                        // Corrupt cache entry: fall through and re-extract.
                    }
                }
                ensureResourceLoader(context)
                val extracted = extract(file) ?: return@withContext null
                try {
                    cached.parentFile?.mkdirs()
                    SectionCacheCrypto.writeText(cached, adapter.toJson(extracted))
                } catch (_: Exception) {
                    // An unwritable cache must not lose the extraction.
                }
                extracted
            } catch (_: Exception) {
                null
            }
        }

    private fun extract(file: File): BookTextIndex? {
        var document: PDDocument? = null
        return try {
            document = PDDocument.load(file)
            val stripper = WordCollectingStripper()
            stripper.setSortByPosition(true)
            val pages = ArrayList<PageText>(document.numberOfPages)
            for (i in 0 until document.numberOfPages) {
                val page = document.getPage(i)
                val crop = page.cropBox
                stripper.beginPage(crop.width, crop.height)
                stripper.startPage = i + 1
                stripper.endPage = i + 1
                // writeText drives the writeString callbacks for this
                // one page; the produced string itself is discarded.
                stripper.writeText(document, StringWriter())
                pages += PageText(page = i, words = stripper.drainPageWords())
            }
            BookTextIndex(pages = pages, outline = collectOutline(document))
        } catch (_: Exception) {
            null
        } finally {
            try {
                document?.close()
            } catch (_: Exception) {
            }
        }
    }

    /**
     * Recursive walk of the document outline. Every element is guarded
     * on its own: one broken entry (no destination, a destination that
     * resolves to no page, a producer's malformed node) is skipped —
     * with its subtree still walked — instead of losing the outline.
     */
    private fun collectOutline(document: PDDocument): List<OutlineItem> {
        val out = ArrayList<OutlineItem>()
        try {
            document.documentCatalog.documentOutline?.let { collectOutlineInto(it, 0, out) }
        } catch (_: Exception) {
            // A partial outline is kept — the collected items stand.
        }
        return out
    }

    private fun collectOutlineInto(node: PDOutlineNode, level: Int, out: MutableList<OutlineItem>) {
        val children = try {
            node.children().toList()
        } catch (_: Exception) {
            emptyList()
        }
        for (child in children) {
            try {
                val page = resolveOutlinePage(child)
                val title = child.title?.trim().orEmpty()
                if (page != null && page >= 0 && title.isNotEmpty()) {
                    out += OutlineItem(title = title, page = page, level = level)
                }
            } catch (_: Exception) {
                // Skip this element only; siblings and children remain.
            }
            collectOutlineInto(child, level + 1, out)
        }
    }

    private fun resolveOutlinePage(item: PDOutlineItem): Int? {
        val destination = try {
            item.destination ?: (item.action as? PDActionGoTo)?.destination
        } catch (_: Exception) {
            null
        }
        val pageDestination = destination as? PDPageDestination ?: return null
        return try {
            pageDestination.retrievePageNumber()
        } catch (_: Exception) {
            null
        }
    }

    /**
     * A PDFTextStripper that never builds the output string: it
     * captures every glyph's TextPosition via writeString and groups
     * glyphs into words at whitespace. A word's box is the union of
     * its glyphs' boxes, divided by the page's cropBox size so the
     * result is in page fractions with y from the top (the DirAdj
     * coordinates PDFBox reports once sortByPosition is on are
     * already top-origin display coordinates).
     */
    private class WordCollectingStripper : PDFTextStripper() {
        private var pageWidth = 0f
        private var pageHeight = 0f
        private val words = ArrayList<WordBox>()
        private val current = StringBuilder()
        private var ux0 = 0f
        private var uy0 = 0f
        private var ux1 = 0f
        private var uy1 = 0f
        private var hasGlyph = false

        fun beginPage(width: Float, height: Float) {
            pageWidth = width
            pageHeight = height
            words.clear()
            current.setLength(0)
            hasGlyph = false
        }

        fun drainPageWords(): List<WordBox> {
            flushWord()
            return ArrayList(words)
        }

        override fun writeString(text: String?, textPositions: MutableList<TextPosition>?) {
            if (textPositions == null) return
            for (position in textPositions) {
                val unicode = try {
                    position.unicode
                } catch (_: Exception) {
                    null
                } ?: continue
                for (ch in unicode) {
                    if (ch.isWhitespace()) {
                        flushWord()
                    } else {
                        appendGlyph(ch, position)
                    }
                }
            }
        }

        private fun appendGlyph(ch: Char, position: TextPosition) {
            if (pageWidth <= 0f || pageHeight <= 0f) return
            val x0 = position.xDirAdj / pageWidth
            val x1 = (position.xDirAdj + position.widthDirAdj) / pageWidth
            val y0 = position.yDirAdj / pageHeight
            val y1 = (position.yDirAdj + position.heightDir) / pageHeight
            if (!hasGlyph) {
                ux0 = x0; uy0 = y0; ux1 = x1; uy1 = y1
                hasGlyph = true
            } else {
                ux0 = minOf(ux0, x0); uy0 = minOf(uy0, y0)
                ux1 = maxOf(ux1, x1); uy1 = maxOf(uy1, y1)
            }
            current.append(ch)
        }

        private fun flushWord() {
            if (hasGlyph && current.isNotEmpty()) {
                words += WordBox(
                    text = current.toString(),
                    x0 = ux0.coerceIn(0f, 1f),
                    y0 = uy0.coerceIn(0f, 1f),
                    x1 = ux1.coerceIn(0f, 1f),
                    y1 = uy1.coerceIn(0f, 1f)
                )
            }
            current.setLength(0)
            hasGlyph = false
        }
    }

    /**
     * Search normalization (pure): strips Arabic diacritics
     * (U+064B..U+0652 and U+0670) and the tatweel (U+0640), folds
     * آ/أ/إ to ا, ة to ه, ى and ئ to ي, ؤ to و, maps Eastern Arabic
     * digits ٠-٩ to 0-9, lowercases Latin letters and collapses every
     * whitespace run to a single space (trimmed). The same folding is
     * applied to the query and to the indexed words, so a student
     * finds text regardless of how either side was vocalized.
     */
    fun normalize(s: String): String {
        val out = StringBuilder(s.length)
        var pendingSpace = false
        for (raw in s) {
            val code = raw.code
            if (code in ARABIC_DIACRITIC_RANGE_START..ARABIC_DIACRITIC_RANGE_END ||
                code == ARABIC_SUPERSCRIPT_ALEF || code == ARABIC_TATWEEL
            ) {
                continue // diacritic or tatweel: dropped entirely
            }
            val ch = when (raw) {
                'آ', 'أ', 'إ' -> 'ا'
                'ة' -> 'ه'
                'ى', 'ئ' -> 'ي'
                'ؤ' -> 'و'
                in '٠'..'٩' -> '0' + (code - ARABIC_INDIC_DIGIT_ZERO)
                else -> raw.lowercaseChar()
            }
            if (ch.isWhitespace()) {
                pendingSpace = out.isNotEmpty()
            } else {
                if (pendingSpace) {
                    out.append(' ')
                    pendingSpace = false
                }
                out.append(ch)
            }
        }
        return out.toString()
    }

    /**
     * Phrase search over the index (pure). The normalized words of
     * the WHOLE book are joined into one stream (pages in order,
     * single spaces between words — the same folding as the query),
     * so a phrase split across a page break matches (1.2.75, P1-6:
     * the pre-1.2.75 contract searched pages independently and a
     * split phrase never hit). Every occurrence of the normalized
     * query as a substring (overlaps included) becomes one
     * [SearchHit] whose word range covers the whole match, even
     * when the match starts or ends inside a word; a cross-page
     * match carries its tail in [SearchHit.endPage]/[SearchHit.endWord].
     * A query that normalizes to empty yields no hits.
     */
    fun search(index: BookTextIndex, query: String): List<SearchHit> {
        val needle = normalize(query)
        val stream = if (needle.isEmpty()) null else buildSearchStream(index)
        return if (stream == null || stream.first.isEmpty()) {
            emptyList()
        } else {
            findOccurrences(stream.first, stream.second, needle)
        }
    }

    /** One word's place in the global search stream (see [search]). */
    private data class WordSpan(val page: Int, val wordIndex: Int, val start: Int, val end: Int)

    /** The global search stream: every word's page, its index inside
     * that page, and its char span in the joined normalized text. */
    private fun buildSearchStream(index: BookTextIndex): Pair<List<WordSpan>, String> {
        val spans = ArrayList<WordSpan>()
        val joined = StringBuilder()
        for (page in index.pages) {
            for ((wi, w) in page.words.withIndex()) {
                if (spans.isNotEmpty()) joined.append(' ')
                val start = joined.length
                joined.append(normalize(w.text))
                spans += WordSpan(page.page, wi, start, joined.length)
            }
        }
        return spans to joined.toString()
    }

    /** Every occurrence of [needle] in the stream as a [SearchHit]
     * (overlaps included; a cross-page match carries its tail in
     * [SearchHit.endPage]/[SearchHit.endWord]). The scan stops at
     * the first span it cannot place - in practice never, since the
     * stream covers the whole text; the flag keeps the loop free of
     * jumps instead of three breaks. */
    private fun findOccurrences(spans: List<WordSpan>, text: String, needle: String): List<SearchHit> {
        val hits = ArrayList<SearchHit>()
        var from = 0
        var done = false
        while (!done && from <= text.length - needle.length) {
            val at = text.indexOf(needle, from)
            if (at < 0) {
                done = true
            } else {
                val matchEnd = at + needle.length // exclusive
                val first = spans.firstOrNull { it.end > at }
                val last = spans.lastOrNull { it.start < matchEnd }
                if (first == null || last == null) {
                    done = true
                } else if (first.page == last.page) {
                    hits += SearchHit(
                        page = first.page,
                        wordStart = first.wordIndex,
                        wordEnd = last.wordIndex
                    )
                    from = at + 1
                } else {
                    // Cross-page: the head page contributes its tail
                    // words (wordStart..last word of that page) and the
                    // tail page its head words (0..endWord).
                    val headLast = spans.filter { it.page == first.page }.maxOf { it.wordIndex }
                    hits += SearchHit(
                        page = first.page,
                        wordStart = first.wordIndex,
                        wordEnd = headLast,
                        endPage = last.page,
                        endWord = last.wordIndex
                    )
                    from = at + 1
                }
            }
        }
        return hits
    }

    /**
     * A context snippet for one [SearchHit] (pure, 1.2.75 P1-6):
     * up to [contextWords] words on each side of the match, with
     * «…» marking where the page's text continues. A cross-page hit
     * shows the tail of the head page, then the head of the tail
     * page, joined the same way — the student reads the phrase in
     * its sentence, not as a bare page number.
     */
    fun snippetFor(index: BookTextIndex, hit: SearchHit, contextWords: Int = 6): String {
        val head = index.pages.firstOrNull { it.page == hit.page }?.words.orEmpty()
        if (head.isEmpty()) return ""
        val from = (hit.wordStart - contextWords).coerceAtLeast(0)
        val to = (hit.wordEnd + contextWords).coerceAtMost(head.size - 1)
        val parts = ArrayList<String>()
        if (from > 0) parts += "…"
        parts += head.subList(from, to + 1).joinToString(" ") { it.text }
        if (hit.crossesPages) {
            val tail = index.pages.firstOrNull { it.page == hit.endPage }?.words.orEmpty()
            if (tail.isNotEmpty()) {
                val tailTo = hit.endWord.coerceAtMost(tail.size - 1)
                parts += tail.subList(0, tailTo + 1).joinToString(" ") { it.text }
                if (tailTo < tail.size - 1) parts += "…"
            }
        } else if (to < head.size - 1) {
            parts += "…"
        }
        return parts.joinToString(" ")
    }

    /**
     * Clickable links of the book (pure PDFBox walk, 1.2.75 P2-6):
     * every link annotation with a usable target — an internal
     * destination page or an external URI. Rects are page fractions
     * in the reader's normalized space (cropBox-relative, y from
     * the top). Any failure (encrypted file, an odd producer)
     * yields an empty list: links are a convenience, never a reason
     * to fail the book. Runs on IO — the caller invokes it once,
     * after the text index is ready, off the main thread.
     */
    suspend fun extractLinks(context: Context, file: File): List<PdfLink> =
        withContext(Dispatchers.IO) {
            try {
                ensureResourceLoader(context)
                extractLinksSync(file)
            } catch (_: Exception) {
                emptyList()
            }
        }

    private fun extractLinksSync(file: File): List<PdfLink> {
        var document: PDDocument? = null
        return try {
            document = PDDocument.load(file)
            val out = ArrayList<PdfLink>()
            for (i in 0 until document.numberOfPages) {
                out += linksOnPage(document, i)
            }
            out
        } catch (_: Exception) {
            emptyList()
        } finally {
            try {
                document?.close()
            } catch (_: Exception) {
            }
        }
    }

    /** The links of one page (empty when the page has no usable
     * crop box - a degenerate page contributes nothing). */
    private fun linksOnPage(document: PDDocument, pageIndex: Int): List<PdfLink> {
        val page = document.getPage(pageIndex)
        val crop = page.cropBox
        if (crop.width <= 0f || crop.height <= 0f) return emptyList()
        val annotations = try {
            page.annotations
        } catch (_: Exception) {
            emptyList()
        }
        val out = ArrayList<PdfLink>()
        for (ann in annotations) {
            linkFromAnnotation(ann, pageIndex, crop, document)?.let { out += it }
        }
        return out
    }

    /** One annotation as a [PdfLink], or null when it is not a link,
     * has no usable rectangle, or points nowhere. The coordinates
     * are fractions of the crop box (0..1), as [PdfLink] documents. */
    private fun linkFromAnnotation(
        ann: com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotation,
        pageIndex: Int,
        crop: com.tom_roush.pdfbox.pdmodel.common.PDRectangle,
        document: PDDocument
    ): PdfLink? {
        val link = ann as? com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink
        val rect = link?.let {
            try {
                it.rectangle
            } catch (_: Exception) {
                null
            }
        }
        val destPage = if (link == null) null else resolveLinkPage(link)
        val uri = if (link == null) {
            null
        } else {
            try {
                (link.action as? com.tom_roush.pdfbox.pdmodel.interactive.action.PDActionURI)?.getURI()
                    ?.trim()?.takeIf { it.isNotEmpty() }
            } catch (_: Exception) {
                null
            }
        }
        val unusable = link == null || rect == null
        val noTarget = destPage == null && uri == null
        return if (unusable || noTarget) {
            null
        } else {
            PdfLink(
                page = pageIndex,
                x0 = ((rect!!.lowerLeftX - crop.lowerLeftX) / crop.width).coerceIn(0f, 1f),
                y0 = ((crop.upperRightY - rect.upperRightY) / crop.height).coerceIn(0f, 1f),
                x1 = ((rect.upperRightX - crop.lowerLeftX) / crop.width).coerceIn(0f, 1f),
                y1 = ((crop.upperRightY - rect.lowerLeftY) / crop.height).coerceIn(0f, 1f),
                destPage = destPage?.takeIf { it in 0 until document.numberOfPages },
                uri = uri
            )
        }
    }

    private fun resolveLinkPage(
        link: com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink
    ): Int? {
        return try {
            val dest = link.destination
                ?: (link.action as? PDActionGoTo)?.destination
            val pageDest = dest as? PDPageDestination
            val page = pageDest?.retrievePageNumber()
            if (page != null && page >= 0) page else null
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Text reflow (pure, 1.2.75 P2-3): the words of one page as
     * reading paragraphs. Words are grouped into lines by their
     * vertical centre (a line is one row of glyphs); a new
     * paragraph starts where the gap between two lines exceeds
     * 1.6x the page's median line height (a blank line in the
     * layout) — the same signal a human eye uses. Degenerate input
     * (no words, one line) yields one paragraph per line at most,
     * never an empty list for non-empty input.
     */
    /** A degenerate word (zero height) still counts as a line:
     * the floor keeps the median from collapsing to zero. */
    private const val MIN_LINE_HEIGHT: Float = 0.001f

    /** A line break where the vertical centre jumps by more than
     * this fraction of the median line height. */
    private const val LINE_BREAK_CENTRE_FACTOR: Float = 0.6f

    /** A paragraph break where the gap between two line tops exceeds
     * this multiple of the median line gap. */
    private const val PARAGRAPH_BREAK_FACTOR: Float = 1.6f

    /** The words of one page grouped into lines: sort by vertical
     * centre, then cut where the centre jumps by more than
     * [LINE_BREAK_CENTRE_FACTOR] of the median line height. */
    private fun groupIntoLines(words: List<WordBox>): List<List<WordBox>> {
        if (words.isEmpty()) return emptyList()
        val sorted = words.sortedWith(compareBy({ (it.y0 + it.y1) / 2f }, { it.x0 }))
        val lineHeight = sorted.map { (it.y1 - it.y0).coerceAtLeast(MIN_LINE_HEIGHT) }
            .sorted()[sorted.size / 2]
        val lines = ArrayList<List<WordBox>>()
        var current = ArrayList<WordBox>()
        var lastCentre = Float.NaN
        for (w in sorted) {
            val centre = (w.y0 + w.y1) / 2f
            if (current.isNotEmpty() && !lastCentre.isNaN() &&
                kotlin.math.abs(centre - lastCentre) > lineHeight * LINE_BREAK_CENTRE_FACTOR
            ) {
                lines += current.sortedBy { it.x0 }
                current = ArrayList()
            }
            current += w
            lastCentre = centre
        }
        if (current.isNotEmpty()) lines += current.sortedBy { it.x0 }
        return lines
    }

    fun reflowParagraphs(words: List<WordBox>): List<String> {
        val lines = groupIntoLines(words)
        if (lines.isEmpty()) return emptyList()
        // Paragraphs: a gap between consecutive line tops larger
        // than 1.6x the median line height is a paragraph break.
        val gaps = lines.zipWithNext { a, b -> b.first().y0 - a.first().y0 }
        val medianGap = gaps.sorted().let { if (it.isEmpty()) 0f else it[it.size / 2] }
        val breakAfter = medianGap * PARAGRAPH_BREAK_FACTOR
        val paragraphs = ArrayList<String>()
        val currentLines = StringBuilder(lines[0].joinToString(" ") { it.text })
        for (i in 1 until lines.size) {
            val gap = lines[i].first().y0 - lines[i - 1].first().y0
            if (breakAfter > 0f && gap > breakAfter) {
                paragraphs += currentLines.toString()
                currentLines.clear()
            } else {
                currentLines.append(' ')
            }
            currentLines.append(lines[i].joinToString(" ") { it.text })
        }
        paragraphs += currentLines.toString()
        return paragraphs.filter { it.isNotBlank() }
    }
}
