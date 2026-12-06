package sy.medpro.watani.ui.library

import kotlin.math.roundToInt
import sy.medpro.watani.data.PdfPagePoints

/**
 * Layout math of the reader's VERTICAL page stack (build
 * 1.2.52, the doctor's order of 27 Nov 2026: «التصفح عامودي
 * وليس افقي»).
 *
 * The reader used to flip pages horizontally (a pager); it now
 * stacks them in one continuous vertical column — page under
 * page — so reading is a single downward scroll, the way the
 * doctor asked and the way long booklets are actually read.
 * Two pieces of that stack are pure arithmetic and pinned
 * here:
 *
 *  - a page's on-screen height: pages render fitted to the
 *    column's full width, so the height follows from the
 *    page's own aspect ratio (points cancel out);
 *  - the "current page" of the stack: the page occupying the
 *    largest visible slice of the viewport — the page the
 *    student is actually reading — which drives the saved
 *    reading position, the page indicator and the slider.
 *
 * Pure math, no Android types: unit-tested directly.
 */
object ReaderScrollMath {

    /** One visible page's slice of the viewport: its [page]
     * index and how many of its pixels are on screen. */
    data class VisibleSlice(
        val page: Int,
        val visiblePx: Int
    )

    /**
     * The laid-out height (px) of a page of [page] points in a
     * column [columnWidthPx] wide: the width scaled by the
     * page's aspect ratio, at least 1px. Degenerate inputs
     * (unmeasured column, a page size the engine could not
     * report) yield 0 — the caller then falls back to a
     * default aspect instead of laying out a broken stack.
     */
    fun pageHeightPx(page: PdfPagePoints, columnWidthPx: Int): Int {
        if (page.widthPt <= 0 || page.heightPt <= 0 || columnWidthPx <= 0) {
            return 0
        }
        val height = columnWidthPx.toDouble() * page.heightPt / page.widthPt
        return height.roundToInt().coerceAtLeast(1)
    }

    /**
     * The current page of the stack: the [VisibleSlice] with
     * the largest visible slice; a tie resolves to the earlier
     * page (the one being scrolled away from keeps the title
     * until the next page truly takes over). No visible page
     * (an unmeasured stack) yields 0 — the stack's start.
     */
    fun currentPageFromVisible(slices: List<VisibleSlice>): Int =
        slices.maxWithOrNull(
            compareBy<VisibleSlice> { it.visiblePx }.thenBy { -it.page }
        )?.page ?: 0

    // ── Two-page spread (1.2.75, P2-1 / tablet 15) ──
    // In spread mode the LazyColumn's items are ROWS of two pages,
    // so an item index is a row, not a page. These are the pure
    // mappings between the two numberings; the viewport translates
    // its visible rows through them, and every scrollToItem call
    // goes through scrollToPage (PdfViewerEffects.kt) instead of
    // addressing the list directly.

    /** Rows in a spread stack of [totalPages] pages (a lone last
     * page gets a row of its own). */
    fun spreadRowCount(totalPages: Int): Int =
        if (totalPages <= 0) 0 else (totalPages + 1) / 2

    /** The spread row holding [page]. */
    fun spreadRowForPage(page: Int): Int = (page / 2).coerceAtLeast(0)

    /** The pages of spread [row] (one or two, in reading order). */
    fun spreadPagesForRow(row: Int, totalPages: Int): List<Int> {
        val first = row * 2
        return if (totalPages <= 0 || row < 0 || first >= totalPages) {
            emptyList()
        } else if (first + 1 < totalPages) {
            listOf(first, first + 1)
        } else {
            listOf(first)
        }
    }

    /**
     * The current page of a spread stack from its visible ROW
     * slices ([VisibleSlice.page] is the row index here): the
     * first page of the row occupying the largest visible slice.
     */
    fun spreadCurrentPageFromVisible(
        rowSlices: List<VisibleSlice>,
        totalPages: Int
    ): Int {
        val row = currentPageFromVisible(rowSlices)
        return spreadPagesForRow(row, totalPages).firstOrNull() ?: 0
    }
}
