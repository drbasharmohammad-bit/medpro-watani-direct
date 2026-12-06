// Eviction + hi-res helpers, split out of PdfViewerEffects.kt
// (1.2.75): the keep-window / evict / cap helpers and the hi-res
// + tiling passes live here so the effects file stays under
// detekt's TooManyFunctions cap. Same package, same behaviour -
// only the file changed.
//
// 1.2.76: this file itself now holds 11 functions (the flicker
// fix added evictPageTiles) — exactly at the cap. The 11 ARE
// the reader's tile/bitmap lifecycle (keep-window, evict, cap,
// hi-res, tiling); splitting them would scatter one lifecycle
// across two files for no gain, same doctrine as VoiceNoteStore.
@file:Suppress("TooManyFunctions")

package sy.medpro.watani.ui.library

import kotlin.math.abs

/** The eviction keep window (1.2.46): the visible range ±1 — in
 * spread mode the visible items are ROWS, so the keep window is
 * the rows' pages plus their neighbours. */
internal fun PdfReaderScope.computeKeepWindow(firstVisible: Int, lastVisible: Int): Set<Int> {
    // (1.2.75, P2-1) In spread mode the visible items
    // are ROWS: the keep window is the rows' pages.
    return if (spreadMode) {
        (firstVisible..lastVisible).flatMap { row ->
            val pages = ReaderScrollMath.spreadPagesForRow(row, totalPages)
            val extra = if (row > 0) ReaderScrollMath.spreadPagesForRow(row - 1, totalPages) else emptyList()
            val extraAfter = ReaderScrollMath.spreadPagesForRow(row + 1, totalPages)
            pages + extra + extraAfter
        }.toSet()
    } else {
        (firstVisible - 1..lastVisible + 1).toSet()
    }
}

/** Evicts one page's tiles (cache + grid) without touching its
 * base bitmap. */
internal fun PdfReaderScope.evictPageTiles(page: Int) {
    tileCache.keys.filter { it.startsWith("$page:") }.forEach { tileKey ->
        tileCache.remove(tileKey)?.recycle()
    }
    tileGrids.remove(page)
}

/** Evicts one page's bitmap and everything that dies with it: the
 * full-render and hi-res marks (1.2.50) and the page's tiles
 * (1.2.75, P2-2). A page that comes back re-earns all of them. */
internal fun PdfReaderScope.evictBitmapPage(key: Int) {
    bitmapCache.remove(key)?.recycle()
    // The full-render and hi-res marks
    // die with their bitmap (1.2.50): a
    // page that comes back re-earns both
    // stages.
    fullResPages.remove(key)
    hiResApplied.remove(key)
    // (1.2.75, P2-2) A page's tiles die with it.
    evictPageTiles(key)
}

/** Thumbnail eviction (1.2.75, P0-2): keep the strip's
 * neighbourhood (current page ±[THUMBNAIL_KEEP_RADIUS]) and the
 * hard cap; a thumbnail that comes back re-renders cheaply from
 * the THUMB stage. */
internal fun PdfReaderScope.evictThumbnails() {
    val thumbKeep = (currentPage - THUMBNAIL_KEEP_RADIUS..currentPage + THUMBNAIL_KEEP_RADIUS).toSet()
    thumbCache.keys.filter { it !in thumbKeep }.forEach { key ->
        thumbCache.remove(key)?.recycle()
    }
    while (thumbCache.size > ReaderPagePipeline.THUMB_CACHE_MAX) {
        val farthest = thumbCache.keys.maxByOrNull { abs(it - currentPage) } ?: break
        thumbCache.remove(farthest)?.recycle()
    }
}

/** The explicit memory ceiling ([READER_MAX_CACHED_BITMAPS]):
 * evict the pages farthest from the current one, recycling
 * each — the same eviction a settled scroll applies. */
internal fun PdfReaderScope.enforceBitmapCap() {
    while (bitmapCache.size > READER_MAX_CACHED_BITMAPS) {
        val farthest = bitmapCache.keys.maxByOrNull { abs(it - currentPage) } ?: break
        evictBitmapPage(farthest)
    }
}

/** The hi-res re-render pass: every visible page (plus the current
 * one) whose bitmap is not yet at [target] gets a sharper render.
 * The live zoom is re-checked at execution time: a page turn
 * resets it to 1x, and a stale target must not fire zoom renders
 * at 1x. */
internal suspend fun PdfReaderScope.applyHiResToVisiblePages(target: Int) {
    if (target > 0 && zoom > ReaderRenderMath.HIRES_MIN_ZOOM) {
        val visiblePages = listState.layoutInfo.visibleItemsInfo
            .map { it.index }
        for (page in (visiblePages + currentPage).distinct()) {
            applyHiResToPage(page, target)
        }
    }
}

/** One page of the hi-res re-render pass (split out of
 * [applyHiResToVisiblePages], 1.2.75 detekt cure, so the
 * pass itself stays shallow): a visible page whose bitmap
 * is not yet at [target] gets a sharper render; the
 * replaced bitmap is recycled only after the sharper one
 * has had a frame on screen (1.2.50) — no swap flicker. */
internal suspend fun PdfReaderScope.applyHiResToPage(page: Int, target: Int) {
    val bmp = if (bitmapCache[page] != null && hiResApplied[page] != target) {
        renderPageBitmap(
            page,
            ReaderRenderMath.FALLBACK_SCALE,
            targetWidthPx = target,
            maxPixels = ReaderRenderMath.HIRES_MAX_PIXELS
        )
    } else {
        null
    }
    if (bmp != null) {
        val old = bitmapCache[page]
        bitmapCache[page] = bmp
        recycleAfterFrame(old, page, bmp)
        hiResApplied[page] = target
    }
}

/** The deep-zoom tiling pass (1.2.75, P2-2): at
 * [ReaderRenderMath.TILE_MIN_ZOOM] and above each visible page is
 * additionally rendered in tiles — one bounded native render per
 * tile, each drawn OVER the base bitmap so a missing tile never
 * blanks the page. In spread mode the visible items are rows:
 * their pages are translated before tiling, exactly like the
 * eviction window. */
internal suspend fun PdfReaderScope.renderTilesForVisiblePages(target: Int) {
    if (target > 0 && zoom >= ReaderRenderMath.TILE_MIN_ZOOM) {
        val visibleRows = listState.layoutInfo.visibleItemsInfo.map { it.index }
        val visiblePages = visibleTilePages(visibleRows)
        for (page in (visiblePages + currentPage).distinct()) {
            renderTilesForPage(page, target)
        }
    }
}

/** The visible pages in tiling terms (split out of
 * [renderTilesForVisiblePages], 1.2.75 detekt cure): in
 * spread mode the visible items are rows, so their pages
 * are translated before tiling, exactly like the eviction
 * window; otherwise the visible items already are pages. */
internal fun PdfReaderScope.visibleTilePages(visibleRows: List<Int>): List<Int> =
    if (spreadMode) {
        visibleRows.flatMap { ReaderScrollMath.spreadPagesForRow(it, totalPages) }
    } else {
        visibleRows
    }

/** One page of the deep-zoom tiling pass (split out of
 * [renderTilesForVisiblePages], 1.2.75 detekt cure): the
 * page is rendered in tiles — one bounded native render
 * per tile, each drawn OVER the base bitmap so a missing
 * tile never blanks the page. */
internal suspend fun PdfReaderScope.renderTilesForPage(page: Int, target: Int) {
    val sizePt = pageSizesPt.getOrNull(page)
    if (sizePt != null && sizePt.widthPt > 0 && sizePt.heightPt > 0) {
        val fullHeight = (target.toLong() * sizePt.heightPt / sizePt.widthPt).toInt()
        val grid = ReaderRenderMath.tileGrid(target, fullHeight)
        // (1.2.76) A tile is only valid for the grid it was
        // rendered for: the grid's shape changes with the zoom
        // (2x2 at 2.5x, 3x2 at 3x on a 720px phone), so a tile
        // cached under (page, col, row) from another zoom level
        // would be drawn at the new grid's rect — shifted, wrong
        // content — the zoom-in tile jump. Evict the page's
        // tiles when the grid changes, so the base bitmap (never
        // wrong, only less sharp) covers the page until the new
        // tiles land; an unchanged grid keeps its tiles.
        if (tileGrids[page] != null && tileGrids[page] != grid) {
            evictPageTiles(page)
        }
        tileGrids[page] = grid
        for (tile in grid.allTiles()) {
            renderTile(page, tile, grid)
        }
    }
}

/** One tile of one page's tiling pass (split out of
 * [renderTilesForPage], 1.2.75 detekt cure): a tile that
 * is not cached yet is rendered and kept; the caller
 * keeps the base bitmap for a tile that could not be
 * rendered. */
internal suspend fun PdfReaderScope.renderTile(
    page: Int,
    tile: ReaderRenderMath.TileRect,
    grid: ReaderRenderMath.TileGrid
) {
    val key = "$page:${tile.col}:${tile.row}"
    if (tileCache[key] == null) {
        val bmp = renderPageTile(page, tile, grid.renderWidthPx, grid.renderHeightPx)
        if (bmp != null) tileCache[key] = bmp
    }
}
