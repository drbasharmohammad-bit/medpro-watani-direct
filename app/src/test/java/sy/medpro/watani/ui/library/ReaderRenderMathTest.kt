package sy.medpro.watani.ui.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Layer 2 — the reader's render-resolution plan (build 1.2.46).
 *
 * The pre-1.2.46 reader rendered at a fixed x2 of the page's point
 * size and capped the zoom re-render at x4 points, which is what
 * made pages hazy on wide screens and permanently soft at 3-4x
 * zoom. These tests pin the replacement contract: base targets
 * follow the real box width, zoom targets follow the zoom itself,
 * per-bitmap pixel budgets always bind, and degenerate inputs fall
 * back to the legacy scale instead of producing a broken bitmap.
 * A4 (595x842 pt) is the page size of every shipped booklet.
 */
class ReaderRenderMathTest {

    private val a4WidthPt = 595
    private val a4HeightPt = 842

    @Test
    fun baseTargetFollowsBoxWidth() {
        assertEquals(1620, ReaderRenderMath.baseTargetWidthPx(1080))
        assertEquals(2160, ReaderRenderMath.baseTargetWidthPx(1440))
        assertEquals(0, ReaderRenderMath.baseTargetWidthPx(0))
        assertEquals(0, ReaderRenderMath.baseTargetWidthPx(-320))
    }

    @Test
    fun baseScaleMatchesTheDisplayedWidth() {
        // A 1080px-wide phone: the base render must come out at
        // the oversampled target width (1620px), NOT at the old
        // fixed x2 of the point size (1190px).
        val scale = ReaderRenderMath.scaleForTargetWidth(
            a4WidthPt, a4HeightPt,
            ReaderRenderMath.baseTargetWidthPx(1080),
            ReaderRenderMath.BASE_MAX_PIXELS
        )
        assertEquals(1620f, a4WidthPt * scale, 2f)
        assertTrue(scale > ReaderRenderMath.FALLBACK_SCALE)
    }

    @Test
    fun basePixelBudgetBindsOnVeryWideScreens() {
        // A 2560px-wide tablet asks for 3840px; the budget must
        // shrink the render to fit it instead of allocating it.
        val scale = ReaderRenderMath.scaleForTargetWidth(
            a4WidthPt, a4HeightPt,
            ReaderRenderMath.baseTargetWidthPx(2560),
            ReaderRenderMath.BASE_MAX_PIXELS
        )
        val pixels = (a4WidthPt * scale) * (a4HeightPt * scale)
        assertTrue(pixels <= ReaderRenderMath.BASE_MAX_PIXELS * 1.01f)
        // ... while still covering the real display width.
        assertTrue(a4WidthPt * scale >= 1440f)
    }

    @Test
    fun hiResTargetFollowsTheZoomItself() {
        assertEquals(2808f, ReaderRenderMath.hiResTargetWidthPx(1080, 2f).toFloat(), 1f)
        assertEquals(5616f, ReaderRenderMath.hiResTargetWidthPx(1080, 4f).toFloat(), 1f)
        // Near-1x zoom earns no re-render at all.
        assertEquals(0, ReaderRenderMath.hiResTargetWidthPx(1080, 1f))
        assertEquals(0, ReaderRenderMath.hiResTargetWidthPx(1080, ReaderRenderMath.HIRES_MIN_ZOOM))
        assertEquals(0, ReaderRenderMath.hiResTargetWidthPx(0, 3f))
    }

    @Test
    fun hiResRenderIsSharperThanTheOldFixedCap() {
        // The old zoom re-render stopped at x4 points = a 2380px
        // wide bitmap whatever the zoom. At a settled 2x zoom on a
        // 1080px screen the new plan must beat that width while
        // respecting its own budget.
        val scale = ReaderRenderMath.scaleForTargetWidth(
            a4WidthPt, a4HeightPt,
            ReaderRenderMath.hiResTargetWidthPx(1080, 2f),
            ReaderRenderMath.HIRES_MAX_PIXELS
        )
        assertTrue(a4WidthPt * scale > 2380f)
        val pixels = (a4WidthPt * scale) * (a4HeightPt * scale)
        assertTrue(pixels <= ReaderRenderMath.HIRES_MAX_PIXELS * 1.01f)
    }

    @Test
    fun degenerateInputsFallBackToTheLegacyScale() {
        assertEquals(
            ReaderRenderMath.FALLBACK_SCALE,
            ReaderRenderMath.scaleForTargetWidth(0, a4HeightPt, 1620, ReaderRenderMath.BASE_MAX_PIXELS),
            0.001f
        )
        assertEquals(
            ReaderRenderMath.FALLBACK_SCALE,
            ReaderRenderMath.scaleForTargetWidth(a4WidthPt, 0, 1620, ReaderRenderMath.BASE_MAX_PIXELS),
            0.001f
        )
        assertEquals(
            ReaderRenderMath.FALLBACK_SCALE,
            ReaderRenderMath.scaleForTargetWidth(a4WidthPt, a4HeightPt, 0, ReaderRenderMath.BASE_MAX_PIXELS),
            0.001f
        )
    }

    // ---- Tiling for sharp deep zoom (1.2.75, P2-2) ----

    @Test
    fun smallRenderIsOneTile() {
        // 1200x1600 is under one tile's budget: no tiling at all,
        // the caller renders exactly as before.
        val grid = ReaderRenderMath.tileGrid(1200, 1600)
        assertEquals(1, grid.tileCount)
        assertEquals(1, grid.cols)
        assertEquals(1, grid.rows)
        val tile = grid.tile(0, 0)
        assertEquals(0, tile.x)
        assertEquals(0, tile.y)
        assertEquals(1200, tile.width)
        assertEquals(1600, tile.height)
    }

    @Test
    fun largeRenderSplitsIntoBoundedTiles() {
        // 3000x4000 = 12M px: six tiles of exactly the 2M px
        // budget each, 3 columns x 2 rows.
        val grid = ReaderRenderMath.tileGrid(3000, 4000)
        assertEquals(6, grid.tileCount)
        assertEquals(3, grid.cols)
        assertEquals(2, grid.rows)
        for (tile in grid.allTiles()) {
            assertTrue(tile.width * tile.height <= ReaderRenderMath.TILE_MAX_PIXELS)
        }
        // The tiles cover the render exactly, with no seam: every
        // row sums to the full width, every column to the full height.
        for (row in 0 until grid.rows) {
            val rowWidth = (0 until grid.cols).sumOf { grid.tile(it, row).width }
            assertEquals(3000, rowWidth)
        }
        for (col in 0 until grid.cols) {
            val colHeight = (0 until grid.rows).sumOf { grid.tile(col, it).height }
            assertEquals(4000, colHeight)
        }
    }

    @Test
    fun tileCountNeverExceedsTheCap() {
        // An absurd 12000x16000 render must coarsen to the cap
        // instead of spawning a flood of native renders.
        val grid = ReaderRenderMath.tileGrid(12000, 16000)
        assertTrue(grid.tileCount <= ReaderRenderMath.TILE_MAX_COUNT)
    }

    @Test
    fun tileGridShapeChangesWithZoomSoTileKeysMustNotIgnoreSize() {
        // (1.2.76) A tile cache keyed only by (page, col, row)
        // is unsound: the grid's shape changes with the zoom.
        // A 720px-wide phone at 2.5x tiles 2x2, at 3x it tiles
        // 3x2 — so tile (1, 0) is a different pixel rect at
        // each zoom (x=1170 w=1170 at 2.5x, x=936 w=936 at 3x),
        // and a tile cached at one zoom drawn at the other's
        // rect shows shifted, wrong content (the zoom-in tile
        // jump). Tiles must be evicted when the grid changes.
        val low = ReaderRenderMath.tileGrid(
            ReaderRenderMath.hiResTargetWidthPx(720, 2.5f),
            (ReaderRenderMath.hiResTargetWidthPx(720, 2.5f).toLong() * a4HeightPt / a4WidthPt).toInt()
        )
        val high = ReaderRenderMath.tileGrid(
            ReaderRenderMath.hiResTargetWidthPx(720, 3.0f),
            (ReaderRenderMath.hiResTargetWidthPx(720, 3.0f).toLong() * a4HeightPt / a4WidthPt).toInt()
        )
        assertEquals(2, low.cols)
        assertEquals(2, low.rows)
        assertEquals(3, high.cols)
        assertEquals(2, high.rows)
        assertEquals(1170, low.tile(1, 0).x)
        assertEquals(1170, low.tile(1, 0).width)
        assertEquals(936, high.tile(1, 0).x)
        assertEquals(936, high.tile(1, 0).width)
    }

    @Test
    fun degenerateRenderIsOneTile() {
        val grid = ReaderRenderMath.tileGrid(0, 100)
        assertEquals(1, grid.tileCount)
    }

    @Test
    fun visibleTilesIntersectTheViewportOnly() {
        val grid = ReaderRenderMath.tileGrid(3000, 4000)
        // Top-left quarter of the page: only the first tile.
        val topLeft = ReaderRenderMath.visibleTiles(grid, 0, 0, 1000, 2000)
        assertEquals(listOf(grid.tile(0, 0)), topLeft)
        // Bottom-right corner: only the last tile.
        val bottomRight = ReaderRenderMath.visibleTiles(grid, 2500, 3500, 500, 500)
        assertEquals(listOf(grid.tile(2, 1)), bottomRight)
        // A degenerate viewport renders everything (the caller
        // cannot know what is visible yet).
        assertEquals(6, ReaderRenderMath.visibleTiles(grid, 0, 0, 0, 0).size)
    }
}
