package sy.medpro.watani.ui.library

// Page render pieces, split out of PdfViewerPages.kt (1.2.75):
// the render effect + page content + tiles live here so the pages
// file stays under detekt's TooManyFunctions cap. Same package,
// same behaviour - only the file changed.

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt

@Composable
internal fun PdfReaderScope.PdfPageRenderEffect(page: Int, renderAttempt: Int) {
    LaunchedEffect(page, pdfiumDoc, renderAttempt) {
        if (pdfiumDoc == null) return@LaunchedEffect
        // Staged, bounded page resolution (1.2.50 —
        // see ReaderPagePipeline): the FAST paint
        // lands first so a downloaded book shows its
        // page at once, then the FULL render swaps in
        // over it. Every attempt is timeout-bounded
        // and the chain terminates — the page always
        // resolves to content or to the explicit
        // failure state below, never to an eternal
        // spinner (the pre-1.2.50 single fancy render
        // could stall and fire neither exit).
        if (bitmapCache[page] == null) {
            val fast = renderStage(page, ReaderPagePipeline.Stage.FAST)
            if (fast != null) {
                bitmapCache[page] = fast
                failedPages.remove(page)
                if (!firstPagePainted) firstPagePainted = true
            } else {
                val full = renderStage(page, ReaderPagePipeline.Stage.FULL)
                if (full != null) {
                    bitmapCache[page] = full
                    failedPages.remove(page)
                    fullResPages[page] = true
                    if (!firstPagePainted) firstPagePainted = true
                } else {
                    failedPages[page] = true
                }
            }
        }
        if (bitmapCache[page] != null && fullResPages[page] != true &&
            failedPages[page] != true
        ) {
            val full = renderStage(page, ReaderPagePipeline.Stage.FULL)
            if (full != null) {
                val replaced = bitmapCache[page]
                bitmapCache[page] = full
                recycleAfterFrame(replaced, page, full)
            }
            // Landed or not, the full stage is not
            // re-attempted for this cache lifetime:
            // the fast paint stays rather than the
            // page churning renders.
            fullResPages[page] = true
        }
    }
}

@Composable
internal fun PdfReaderScope.PdfPageContent(page: Int, bitmap: Bitmap, itemSize: IntSize) {
    val pageImageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
Box(
    Modifier
        .fillMaxSize()
        // The page area carries the display
        // mode's paper colour — black in
        // night mode, warm paper in warm
        // mode, white otherwise (1.2.52:
        // PDFium fills the rendered bitmap's
        // background white itself; this is
        // the slot behind it, visible only
        // if a fit ever letterboxes).
        .background(
            when {
                nightMode -> Color.Black
                warmMode -> sy.medpro.watani.ui.theme.ReaderWarmPaper
                girlPaperMode -> sy.medpro.watani.ui.theme.GirlPaper
                else -> Color.White
            }
        )
                .then(pageTapModifier(page, bitmap, itemSize))
                .then(selectionDragModifier(page, bitmap, itemSize))
        ) {
    Image(
        bitmap = pageImageBitmap,
        contentDescription = null,
        contentScale = ContentScale.Fit,
        // High-quality resampling (1.2.46):
        // the default FilterQuality.Low hazed
        // every fit of the page bitmap (down
        // to phone widths, up on tablets).
        filterQuality = FilterQuality.High,
        // Display-mode filters apply ONLY to
        // the page image (inversion at night,
        // sepia when warm); markings drawn over
        // it (the Canvas below) are never filtered.
        colorFilter = pageColorFilter,
        modifier = Modifier.fillMaxSize()
    )
        // (1.2.75, P2-2) Deep-zoom tiles draw OVER the base image,
        // positioned by their fraction of the full render: a tile
        // is sharper than the capped base bitmap exactly where the
        // student is zoomed in, and a missing tile simply leaves
        // that region at base sharpness.
        PdfPageTiles(page, bitmap)
        PdfPageMarkings(page, bitmap)
    }
}

@Composable
internal fun PdfReaderScope.PdfPageTiles(page: Int, baseBitmap: Bitmap) {
    val grid = tileGrids[page] ?: return
    // Snapshot the tiles of this page that have landed.
    val tiles = grid.allTiles().mapNotNull { tile ->
        tileCache["$page:${tile.col}:${tile.row}"]?.let { tile to it }
    }
    if (tiles.isEmpty()) return
    androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
        val fit = minOf(size.width / baseBitmap.width, size.height / baseBitmap.height)
        val fittedW = baseBitmap.width * fit
        val fittedH = baseBitmap.height * fit
        val offX = (size.width - fittedW) / 2f
        val offY = (size.height - fittedH) / 2f
        for ((tile, bmp) in tiles) {
            val image = bmp.asImageBitmap()
            val dstLeft = offX + tile.x.toFloat() / grid.renderWidthPx * fittedW
            val dstTop = offY + tile.y.toFloat() / grid.renderHeightPx * fittedH
            val dstW = tile.width.toFloat() / grid.renderWidthPx * fittedW
            val dstH = tile.height.toFloat() / grid.renderHeightPx * fittedH
            drawImage(
                image = image,
                srcOffset = IntOffset.Zero,
                srcSize = IntSize(bmp.width, bmp.height),
                dstOffset = IntOffset(dstLeft.roundToInt(), dstTop.roundToInt()),
                dstSize = IntSize(dstW.roundToInt(), dstH.roundToInt()),
                // The display-mode filter applies to tiles exactly
                // as to the base image (night inversion, warm sepia).
                colorFilter = pageColorFilter,
                filterQuality = FilterQuality.High
            )
        }
    }
}
