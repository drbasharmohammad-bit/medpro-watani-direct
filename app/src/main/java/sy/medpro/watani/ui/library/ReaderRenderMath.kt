package sy.medpro.watani.ui.library

import kotlin.math.sqrt

/**
 * Render-resolution plan for the unified PDF reader (build 1.2.46).
 *
 * The pre-1.2.46 reader rendered every page at a FIXED x2 of its
 * point size (A4 -> 1190x1684 px) whatever the screen: on wide or
 * high-density screens the fitted page was upscaled past its own
 * resolution (the «غباش» the doctor reported), and the zoom
 * re-render capped out at x4 points, so 3-4x zooms stayed soft
 * forever. The plan now follows the DISPLAYED size instead:
 *
 *  - base render: target width = pager box width in px x
 *    [BASE_OVERSAMPLE], so the fitted page is always rendered a
 *    notch above the pixels it will occupy;
 *  - zoom render: target width = box width x settled zoom x
 *    [HIRES_OVERSAMPLE], so sharpness follows the zoom itself;
 *  - both are bounded by a per-bitmap PIXEL budget: a full-page
 *    render grows quadratically, so past the budget the scale is
 *    reduced to fit it (that is the honest ceiling of full-page
 *    rendering — true tiling would be needed beyond it).
 *
 * Pure math, no Android types: unit-tested directly.
 */
object ReaderRenderMath {

    /** Scale (page points -> px) used when the box size is not
     * known yet — the pre-1.2.46 behaviour, kept as the floor. */
    const val FALLBACK_SCALE = 2f

    /** Base renders oversample the on-screen width by this much,
     * so a fitted page downscales slightly (crisp) instead of
     * upscaling (soft). */
    const val BASE_OVERSAMPLE = 1.5f

    /** Zoom renders follow the settled zoom with this headroom. */
    const val HIRES_OVERSAMPLE = 1.3f

    /** Below this zoom the base render already covers the view;
     * no zoom re-render is requested. */
    const val HIRES_MIN_ZOOM = 1.15f

    /** Per-bitmap pixel budgets (ARGB_8888 = 4 bytes per pixel):
     * ~17 MB for a base page, ~36 MB for the one zoom render. */
    const val BASE_MAX_PIXELS = 4_200_000
    const val HIRES_MAX_PIXELS = 9_000_000

    /** (1.2.75, P2-2 tiling) Deep zoom starts tiling here: below
     * this zoom the single hi-res bitmap is sharp enough; at and
     * above it the page is rendered in tiles so detail stays crisp
     * instead of being capped by [HIRES_MAX_PIXELS]. */
    const val TILE_MIN_ZOOM = 2.5f

    /** Pixel budget of ONE tile (~8 MB): a tile never allocates
     * more than this, however deep the zoom. */
    const val TILE_MAX_PIXELS = 2_000_000

    /** Hard cap on tiles per page: past it the grid coarsens
     * (bigger tiles) instead of spawning more renders — a page
     * render must stay a handful of bounded attempts, never a
     * flood of native calls. */
    const val TILE_MAX_COUNT = 6

    /** One tile of a tiled page render: its cell in the [TileGrid]
     * and its pixel rect inside the full render. */
    data class TileRect(
        val col: Int,
        val row: Int,
        val x: Int,
        val y: Int,
        val width: Int,
        val height: Int
    )

    /** The tile grid of one page at one render size: [cols] x [rows]
     * cells covering a [renderWidthPx] x [renderHeightPx] render. */
    data class TileGrid(
        val cols: Int,
        val rows: Int,
        val renderWidthPx: Int,
        val renderHeightPx: Int
    ) {
        val tileCount: Int get() = cols * rows
        fun tile(col: Int, row: Int): TileRect {
            val w = renderWidthPx / cols
            val h = renderHeightPx / rows
            // The last column/row absorbs the rounding remainder so
            // the tiles cover the render exactly, with no seam.
            val tw = if (col == cols - 1) renderWidthPx - w * col else w
            val th = if (row == rows - 1) renderHeightPx - h * row else h
            return TileRect(col, row, w * col, h * row, tw, th)
        }
        fun allTiles(): List<TileRect> =
            (0 until rows).flatMap { r -> (0 until cols).map { c -> tile(c, r) } }
    }

    /**
     * The tile grid for a page rendered [renderWidthPx] x
     * [renderHeightPx]: the smallest roughly-square grid whose every
     * tile fits [TILE_MAX_PIXELS], coarsened to [TILE_MAX_COUNT]
     * tiles at most. Degenerate inputs yield a single tile (the
     * whole page — the caller then renders exactly as before).
     */
    fun tileGrid(renderWidthPx: Int, renderHeightPx: Int): TileGrid {
        if (renderWidthPx <= 0 || renderHeightPx <= 0) {
            return TileGrid(1, 1, renderWidthPx.coerceAtLeast(1), renderHeightPx.coerceAtLeast(1))
        }
        val total = renderWidthPx.toDouble() * renderHeightPx.toDouble()
        var needed = kotlin.math.ceil(total / TILE_MAX_PIXELS).toInt().coerceAtLeast(1)
        if (needed > TILE_MAX_COUNT) needed = TILE_MAX_COUNT
        val aspect = renderWidthPx.toDouble() / renderHeightPx.toDouble()
        var cols = kotlin.math.ceil(kotlin.math.sqrt(needed * aspect)).toInt().coerceAtLeast(1)
        var rows = kotlin.math.ceil(needed.toDouble() / cols).toInt().coerceAtLeast(1)
        // Coarsening to the count cap can leave cols*rows above the
        // cap when the aspect is extreme — shrink the long side.
        while (cols * rows > TILE_MAX_COUNT && (cols > 1 || rows > 1)) {
            if (cols >= rows && cols > 1) cols-- else rows--
        }
        // Rebalance: a grid of 1 x N (or N x 1) is only right for a
        // truly strip-shaped render; otherwise prefer squarer cells.
        return TileGrid(cols, rows, renderWidthPx, renderHeightPx)
    }

    /** The tiles intersecting the viewport rect ([viewX], [viewY],
     * [viewWidthPx] x [viewHeightPx], in render pixels) of [grid]:
     * only these need rendering for what the student can see. */
    fun visibleTiles(
        grid: TileGrid,
        viewX: Int,
        viewY: Int,
        viewWidthPx: Int,
        viewHeightPx: Int
    ): List<TileRect> {
        if (viewWidthPx <= 0 || viewHeightPx <= 0) return grid.allTiles()
        val x0 = viewX.coerceIn(0, grid.renderWidthPx - 1)
        val y0 = viewY.coerceIn(0, grid.renderHeightPx - 1)
        val x1 = (viewX + viewWidthPx - 1).coerceIn(0, grid.renderWidthPx - 1)
        val y1 = (viewY + viewHeightPx - 1).coerceIn(0, grid.renderHeightPx - 1)
        return grid.allTiles().filter { t ->
            t.x < x1 + 1 && t.x + t.width > x0 && t.y < y1 + 1 && t.y + t.height > y0
        }
    }

    /** Target pixel width for a BASE render of a page shown in a
     * box [boxWidthPx] wide; 0 when the box is not measured yet
     * (the caller then falls back to [FALLBACK_SCALE]). */
    fun baseTargetWidthPx(boxWidthPx: Int): Int =
        if (boxWidthPx > 0) (boxWidthPx * BASE_OVERSAMPLE).toInt() else 0

    /** Target pixel width for the ZOOM render at [zoom]; 0 when
     * no zoom render is wanted (unmeasured box or near-1x zoom). */
    fun hiResTargetWidthPx(boxWidthPx: Int, zoom: Float): Int =
        if (boxWidthPx > 0 && zoom > HIRES_MIN_ZOOM) {
            (boxWidthPx * zoom * HIRES_OVERSAMPLE).toInt()
        } else {
            0
        }

    /**
     * The render scale (page points -> px) that makes a
     * [pageWidthPt] x [pageHeightPt] page come out about
     * [targetWidthPx] wide, shrunk when needed so the bitmap
     * stays within [maxPixels]. Degenerate inputs (unopened page,
     * unmeasured box) return [FALLBACK_SCALE].
     */
    fun scaleForTargetWidth(
        pageWidthPt: Int,
        pageHeightPt: Int,
        targetWidthPx: Int,
        maxPixels: Int
    ): Float {
        if (pageWidthPt <= 0 || pageHeightPt <= 0 || targetWidthPx <= 0) {
            return FALLBACK_SCALE
        }
        var scale = targetWidthPx.toFloat() / pageWidthPt.toFloat()
        val pointArea = pageWidthPt.toDouble() * pageHeightPt.toDouble()
        val pixels = pointArea * scale.toDouble() * scale.toDouble()
        if (pixels > maxPixels) {
            scale = (scale * sqrt(maxPixels.toDouble() / pixels)).toFloat()
        }
        return scale
    }
}
