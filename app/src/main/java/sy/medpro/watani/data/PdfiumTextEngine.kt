package sy.medpro.watani.data

import android.content.Context
import com.squareup.moshi.Moshi
import io.legere.pdfiumandroid.PdfDocument
import io.legere.pdfiumandroid.PdfTextPage
import io.legere.pdfiumandroid.api.Bookmark
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

/** One page's size in PDF points (1/72 inch), as the reader's
 * engines report it. Shared by the PDFium text engine (which
 * needs page sizes to convert FPDFText rects into fractions)
 * and the reader screen (which needs them for layout). */
data class PdfPagePoints(
    val widthPt: Int,
    val heightPt: Int
)

/**
 * PDF text layer on the PDFium engine (build 1.2.52).
 *
 * Since 1.2.52 the unified reader renders with PDFium
 * (PdfiumAndroidKt, Apache 2.0), and its text layer comes from
 * the SAME engine (FPDFText via PdfTextPage): the word geometry
 * the yellow highlighter draws is produced by the very engine
 * that rasterizes the page, so highlight coordinates can no
 * longer drift from the rendering the way the old split
 * (PdfRenderer for pixels, PDFBox for words) allowed.
 *
 * The output model is the existing [BookTextIndex] — words as
 * page fractions (y from the top) plus the document outline —
 * so search, highlighting and the outline UI consume it
 * unchanged, and the PDFBox engine ([PdfTextEngine]) remains a
 * drop-in fallback: [shouldFallbackToPdfBox] pins when the
 * reader falls back (PDFium produced nothing usable), and the
 * fallback's result wins whenever it has words.
 *
 * The disk cache mirrors [PdfTextEngine]'s contract — Moshi
 * JSON through [SectionCacheCrypto] (ciphertext at rest, in
 * the revocation wipe) — under its own directory
 * (pdf_text_index_pdfium), keyed by SHA-1 of the file's
 * absolute path + length + lastModified, so the two engines'
 * caches never alias and a replaced book re-extracts.
 *
 * Graceful degradation is the contract, exactly as with the
 * PDFBox engine: ANY failure (native library unavailable,
 * corrupt file, an odd producer) returns null and the reader
 * simply runs without its text features for this book.
 */
// 1.2.75: the 12 functions ARE the PDFium text engine (cache,
// load, progressive load, per-page extraction, outline) - one
// engine, one object; splitting it would scatter the pipeline.
@Suppress("TooManyFunctions")
object PdfiumTextEngine {

    /**
     * Whether the reader must fall back to the PDFBox text
     * engine: the PDFium pass produced no index at all, or an
     * index without a single word (a scanned book legitimately
     * lands here too — the fallback then also finds no words
     * and the book honestly has no text layer).
     */
    fun shouldFallbackToPdfBox(index: BookTextIndex?): Boolean =
        index == null || index.pages.all { it.words.isEmpty() }

    private val moshi: Moshi by lazy {
        sy.medpro.watani.security.NetworkFactory.moshi
    }

    private fun cacheFile(context: Context, file: File): File {
        val raw = "${file.absolutePath}|${file.length()}|${file.lastModified()}"
        val digest = MessageDigest.getInstance("SHA-1")
            .digest(raw.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return File(File(context.filesDir, CACHE_DIR), "$digest.json")
    }

    /**
     * Loads the book's text index from the PDFium engine: the
     * encrypted disk cache when present, FPDFText extraction
     * from the already-open [document] (then cached) otherwise.
     * [pageSizes] are the document's page sizes in points, in
     * page order. Null on ANY failure — see the class contract.
     *
     * Threading: extraction walks the document page by page;
     * the caller runs this off the main thread (the library's
     * own global lock serializes its native calls against the
     * reader's renders).
     */
    suspend fun load(
        context: Context,
        file: File,
        document: PdfDocument,
        pageSizes: List<PdfPagePoints>
    ): BookTextIndex? =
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
                // بوابة PDFium العالمية (1.2.54): المشي النصي
                // على الوثيقة نفسها التي يرسمها القارئ — بلا
                // البوابة يتصادم النداءان الأصليان وتفسد الكومة
                // (كراش Scudo/FT_Load_Glyph الموثق بـPdfiumGate).
                val extracted = PdfiumGate.run { extract(document, pageSizes) }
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

    /**
     * The FPDFText walk: every page's words via [extractPageWords]
     * plus the document outline. A page that fails on its own
     * contributes an empty word list (the book keeps its other
     * pages' text); the walk itself only fails wholesale when
     * the document is unusable, which the caller reads as
     * "fall back".
     */
    private fun extract(
        document: PdfDocument,
        pageSizes: List<PdfPagePoints>
    ): BookTextIndex {
        val pages = ArrayList<PageText>(pageSizes.size)
        for ((index, size) in pageSizes.withIndex()) {
            pages += PageText(
                page = index,
                words = extractPageWords(document, index, size)
            )
        }
        return BookTextIndex(pages = pages, outline = extractOutlineSync(document))
    }

    /**
     * The words of ONE page (1.2.75, P1-4 lazy extraction): the same
     * FPDFText read [extractPageWords] does, but as a single
     * PdfiumGate acquisition — so a render queued behind it waits
     * for one page, never for the whole book. The caller drives the
     * order (visible page first) and the progress reporting.
     */
    suspend fun extractPage(
        document: PdfDocument,
        pageIndex: Int,
        size: PdfPagePoints
    ): List<WordBox> = PdfiumGate.run {
        extractPageWords(document, pageIndex, size)
    }

    /** The document outline on its own (1.2.75, P1-4): cheap, so
     * the lazy loader reports it before any page text — the outline
     * button stops waiting on the whole book. */
    suspend fun extractOutline(document: PdfDocument): List<OutlineItem> =
        PdfiumGate.run { extractOutlineSync(document) }

    /**
     * Lazy, progressive load (1.2.75, P1-4): the replacement for
     * the whole-book [load] inside the reader. The encrypted disk
     * cache is still the fast path when present (reported whole at
     * once); otherwise pages extract one gate acquisition at a
     * time — [startPage] first, then the rest in order — and each
     * finished page is reported through [onProgress] as a growing
     * [BookTextIndex] (unextracted pages carry empty word lists,
     * so search/highlight work on the pages that exist already).
     * Between two page acquisitions the gate is free, so a visible
     * page's render — which also takes the gate — interleaves
     * instead of queueing behind a whole-book walk: the visible
     * page always renders first, extraction never freezes it.
     * The cache is written only once the walk completes, exactly
     * as [load] wrote it. Null on ANY failure of the outline or
     * the cache read (the caller then falls back to PDFBox, same
     * policy as before); a single failed page contributes no words
     * instead of failing the book.
     */
    // 1.2.75: the 6 params ARE the load (the source file + the
    // open document + the page sizes + where to start + the
    // progress callback); bundling them would hide the load
    // contract for no gain.
    @Suppress("LongParameterList")
    suspend fun loadProgressive(
        context: Context,
        file: File,
        document: PdfDocument,
        pageSizes: List<PdfPagePoints>,
        startPage: Int,
        onProgress: (BookTextIndex, Int, Int) -> Unit
    ): BookTextIndex? =
        withContext(Dispatchers.IO) {
            try {
                val adapter = moshi.adapter(BookTextIndex::class.java)
                val cached = cacheFile(context, file)
                if (cached.isFile) {
                    try {
                        val text = SectionCacheCrypto.readText(context, cached)
                        if (text != null) {
                            adapter.fromJson(text)?.let {
                                onProgress(it, pageSizes.size, pageSizes.size)
                                return@withContext it
                            }
                        }
                    } catch (_: Exception) {
                        // Corrupt cache entry: fall through and re-extract.
                    }
                }
                val total = pageSizes.size
                if (total <= 0) return@withContext null
                val outline = extractOutline(document)
                val filled = arrayOfNulls<List<WordBox>>(total)
                val order = ArrayList<Int>(total)
                val start = startPage.coerceIn(0, total - 1)
                order += start
                for (i in 0 until total) if (i != start) order += i
                var done = 0
                for (page in order) {
                    filled[page] = extractPage(document, page, pageSizes[page])
                    done++
                    val snapshot = BookTextIndex(
                        pages = (0 until total).map { p ->
                            PageText(page = p, words = filled[p].orEmpty())
                        },
                        outline = outline
                    )
                    onProgress(snapshot, done, total)
                }
                val extracted = BookTextIndex(
                    pages = (0 until total).map { p ->
                        PageText(page = p, words = filled[p].orEmpty())
                    },
                    outline = outline
                )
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

    /**
     * One page's words: open the page and its text page, read
     * the page string once, ask FPDFText for the rects of all
     * word ranges in ONE call (the per-character alternative is
     * a JNI call per glyph — a whole book of them), and fold
     * them into [WordBox]es with [PdfiumWordGrouper]. Every
     * handle is closed on every path, and ANY failure (a page
     * the engine chokes on, a native error) yields no words for
     * this page instead of failing the book.
     */
    private fun extractPageWords(
        document: PdfDocument,
        pageIndex: Int,
        size: PdfPagePoints
    ): List<WordBox> {
        if (size.widthPt <= 0 || size.heightPt <= 0) return emptyList()
        return runCatching { readPageWords(document, pageIndex, size) }
            .getOrDefault(emptyList())
    }

    /** Opens the page and its text page, reads the words, and
     * closes both handles on every path. */
    private fun readPageWords(
        document: PdfDocument,
        pageIndex: Int,
        size: PdfPagePoints
    ): List<WordBox> {
        val page = document.openPage(pageIndex) ?: return emptyList()
        try {
            val textPage = page.openTextPage()
            try {
                return wordsFromTextPage(textPage, size)
            } finally {
                runCatching { textPage.close() }
            }
        } finally {
            runCatching { page.close() }
        }
    }

    /** The words of one open text page: its string, its word
     * ranges, their rects, folded into page fractions. A page
     * with no characters or no word ranges has no words. */
    private fun wordsFromTextPage(
        textPage: PdfTextPage,
        size: PdfPagePoints
    ): List<WordBox> {
        val charCount = textPage.textPageCountChars()
        val text = if (charCount > 0) {
            textPage.textPageGetText(0, charCount).orEmpty()
        } else {
            ""
        }
        val ranges = PdfiumWordGrouper.wordRanges(text)
        return if (ranges.isEmpty()) {
            emptyList()
        } else {
            val flatRanges = IntArray(ranges.size * RANGE_FIELDS)
            ranges.forEachIndexed { i, range ->
                flatRanges[i * RANGE_FIELDS] = range.first
                flatRanges[i * RANGE_FIELDS + 1] = range.last - range.first + 1
            }
            val rects = textPage.textPageGetRectsForRanges(flatRanges)
                .orEmpty()
                .map { rangeRect ->
                    PdfiumWordGrouper.RangeRect(
                        start = rangeRect.rangeStart,
                        length = rangeRect.rangeLength,
                        left = rangeRect.rect.left,
                        top = rangeRect.rect.top,
                        right = rangeRect.rect.right,
                        bottom = rangeRect.rect.bottom
                    )
                }
            PdfiumWordGrouper.groupWords(
                text = text,
                rects = rects,
                pageWidthPt = size.widthPt.toFloat(),
                pageHeightPt = size.heightPt.toFloat()
            )
        }
    }

    /**
     * The document outline, flattened depth-first with levels —
     * the same shape the PDFBox engine produces. PDFium hands
     * back a bookmark tree; entries with a blank title are
     * skipped but their children are still walked, and a
     * broken outline yields whatever was collected (usually
     * the empty list) instead of failing the index.
     */
    private fun extractOutlineSync(document: PdfDocument): List<OutlineItem> {
        val out = ArrayList<OutlineItem>()
        runCatching {
            flattenBookmarks(document.getTableOfContents(), 0, out)
        }
        return out
    }

    private fun flattenBookmarks(
        bookmarks: List<Bookmark>,
        level: Int,
        out: MutableList<OutlineItem>
    ) {
        for (bookmark in bookmarks) {
            // Bookmark.title is String? in the pdfiumandroid API
            // (a bookmark may carry no title at all) — a missing
            // title flattens to empty and is skipped below, exactly
            // like a blank one.
            val title = bookmark.title?.trim().orEmpty()
            if (title.isNotEmpty()) {
                out += OutlineItem(
                    title = title,
                    page = bookmark.pageIdx.toInt().coerceAtLeast(0),
                    level = level
                )
            }
            if (bookmark.children.isNotEmpty()) {
                flattenBookmarks(bookmark.children, level + 1, out)
            }
        }
    }

    /** This engine's own encrypted-cache directory (see the
     * class contract): never shared with the PDFBox engine's,
     * so the two engines' indexes cannot alias. It is
     * registered in RestrictedInventory's revocation wipe
     * beside the PDFBox directory (same content class: the
     * full text of restricted books). */
    private const val CACHE_DIR = "pdf_text_index_pdfium"

    /** (start, length) pairs in the flat range array FPDFText
     * consumes. */
    private const val RANGE_FIELDS = 2
}
