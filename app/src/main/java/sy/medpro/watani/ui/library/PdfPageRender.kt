package sy.medpro.watani.ui.library

import android.graphics.Bitmap
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import io.legere.pdfiumandroid.PdfDocument
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

// D16-G: page-render pipeline + zoom/pan math moved verbatim from
// PdfViewerScreen (Wave 5 / D-16); see PdfViewerBundles.kt.

// Catch convention (docs/CATCH_CONVENTION.md §1.1): documented keep — this body moved out of
// PdfViewerScreen, whose function-level §1.1 cover no longer reaches it; render failures
// degrade to a null bitmap (the page slot shows its explicit failure state).
@Suppress("SwallowedException", "TooGenericExceptionCaught")
/** Renders one page on the render dispatcher; null on
 * any failure. The caller owns the returned bitmap
 * (cache it or recycle it). With [targetWidthPx] > 0 the
 * render scale is derived from it via [ReaderRenderMath]
 * (display-matched resolution, 1.2.46) under the
 * [maxPixels] budget; otherwise the page renders at
 * [scaleFactor] x its point size (the legacy path).
 * (1.2.52: the render itself is PDFium's — it fills
 * the page background opaque white itself, so the old
 * explicit white erase the PdfRenderer path needed
 * for transparent-background pages is built in.) */
internal suspend fun PdfRenderScope.renderPageBitmap(
    page: Int,
    scaleFactor: Float,
    targetWidthPx: Int = 0,
    maxPixels: Int = 0
): Bitmap? {
    val doc = pdfiumDoc as? PdfDocument ?: return null
    // بوابة PDFium العالمية (1.2.54): الرسم متسلسل
    // أصلًا على خيط الرسم + renderLock، لكن محرّك
    // النص يمشي على الوثيقة نفسها من خيوط أخرى —
    // البوابة هي القفل المشترك الوحيد بينهما (كراش
    // فساد الكومة الموثق بـPdfiumGate).
    return sy.medpro.watani.data.PdfiumGate.run {
        withContext(renderDispatcher) {
            synchronized(renderLock) {
            try {
                val pg = doc.openPage(page)
                if (pg == null) {
                    null
                } else {
                    try {
                        val pixelBudget =
                            if (maxPixels > 0) maxPixels else ReaderRenderMath.BASE_MAX_PIXELS
                        val pageWidthPt = pg.getPageWidthPoint()
                        val pageHeightPt = pg.getPageHeightPoint()
                        val renderScale = if (targetWidthPx > 0) {
                            ReaderRenderMath.scaleForTargetWidth(
                                pageWidthPt, pageHeightPt, targetWidthPx, pixelBudget
                            )
                        } else {
                            scaleFactor
                        }
                        val bmp = Bitmap.createBitmap(
                            (pageWidthPt * renderScale).toInt().coerceAtLeast(1),
                            (pageHeightPt * renderScale).toInt().coerceAtLeast(1),
                            Bitmap.Config.ARGB_8888
                        )
                        pg.renderPageBitmap(bmp, 0, 0, bmp.width, bmp.height)
                        bmp
                    } finally {
                        try { pg.close() } catch (_: Exception) {}
                    }
                }
            } catch (_: Exception) {
                null
            }
            }
        }
    }
}

/** One bounded render attempt of [stage] for [page]
 * (1.2.50 — see ReaderPagePipeline): the attempt dies
 * at the pipeline timeout instead of hanging the page
 * state, and the caller walks the stage chain
 * (FAST → FULL → failure state). */
internal suspend fun PdfRenderScope.renderStage(
    page: Int,
    stage: ReaderPagePipeline.Stage
): Bitmap? {
    val target = when (stage) {
        ReaderPagePipeline.Stage.FAST ->
            ReaderPagePipeline.fastTargetWidthPx(boxSize.width)
        ReaderPagePipeline.Stage.FULL ->
            ReaderRenderMath.baseTargetWidthPx(boxSize.width)
        // (1.2.75, P0-2) Thumbnails are one fixed small size,
        // independent of the box.
        ReaderPagePipeline.Stage.THUMB ->
            ReaderPagePipeline.thumbTargetWidthPx()
    }
    val budget = when (stage) {
        ReaderPagePipeline.Stage.FAST -> ReaderPagePipeline.FAST_MAX_PIXELS
        ReaderPagePipeline.Stage.FULL -> ReaderRenderMath.BASE_MAX_PIXELS
        ReaderPagePipeline.Stage.THUMB -> ReaderPagePipeline.THUMB_MAX_PIXELS
    }
    return withTimeoutOrNull(ReaderPagePipeline.RENDER_TIMEOUT_MS) {
        renderPageBitmap(
            page,
            ReaderRenderMath.FALLBACK_SCALE,
            targetWidthPx = target,
            maxPixels = budget
        )
    }
}

/**
 * One tile of a deep-zoom tiled render (1.2.75, P2-2): renders
 * [tile] of a [fullWidthPx] x [fullHeightPx] render of [page]
 * into a tile-sized bitmap. The trick is the NEGATIVE destination
 * offset: the page is drawn at full-render size, shifted so only
 * this tile's region lands inside the small bitmap — the native
 * rasterizer clips to the bitmap, so memory stays at tile size
 * however deep the zoom. Null on any failure (the caller keeps
 * the base bitmap for that region — a missing tile degrades to
 * base sharpness, never to a blank page).
 */
internal suspend fun PdfRenderScope.renderPageTile(
    page: Int,
    tile: ReaderRenderMath.TileRect,
    fullWidthPx: Int,
    fullHeightPx: Int
): Bitmap? {
    val doc = pdfiumDoc as? PdfDocument ?: return null
    return sy.medpro.watani.data.PdfiumGate.run {
        withContext(renderDispatcher) {
            synchronized(renderLock) {
                try {
                    val pg = doc.openPage(page)
                    if (pg == null) {
                        null
                    } else {
                        try {
                            val pageWidthPt = pg.getPageWidthPoint()
                            val pageHeightPt = pg.getPageHeightPoint()
                            if (pageWidthPt <= 0 || pageHeightPt <= 0) {
                                null
                            } else {
                                val bmp = Bitmap.createBitmap(
                                    tile.width.coerceAtLeast(1),
                                    tile.height.coerceAtLeast(1),
                                    Bitmap.Config.ARGB_8888
                                )
                                pg.renderPageBitmap(
                                    bmp, -tile.x, -tile.y, fullWidthPx, fullHeightPx
                                )
                                bmp
                            }
                        } finally {
                            try { pg.close() } catch (_: Exception) {}
                        }
                    }
                } catch (_: Exception) {
                    null
                }
            }
        }
    }
}

// Catch convention (docs/CATCH_CONVENTION.md §1.1): documented keep — this body moved out of
// PdfViewerScreen, whose function-level §1.1 cover no longer reaches it; a failed recycle
// is ignored (the cache eviction path recycles on its own schedule).
@Suppress("SwallowedException", "TooGenericExceptionCaught")
/** Recycles a replaced page bitmap only after its
 * replacement has had a frame on screen (1.2.50):
 * recycling the old bitmap in the same instant as
 * the swap could blank the page for a frame — one
 * of the visible zoom flicker sources. (1.2.76) Two
 * frames, not one: the swap lands on a background
 * thread and composition is async, so a single frame
 * can pass before the new bitmap is actually drawn —
 * recycling the old one then blanks the page for a
 * frame. The extra frame costs ~16ms of retention
 * and nothing else. If the slot has moved on by then,
 * the bitmap is left to the cache's own
 * eviction/dispose recycling. */
internal fun PdfRenderScope.recycleAfterFrame(replaced: Bitmap?, page: Int, current: Bitmap) {
    if (replaced == null || replaced === current) return
    coroutineScope.launch {
        withFrameNanos { }
        withFrameNanos { }
        if (bitmapCache[page] === current) {
            try { replaced.recycle() } catch (_: Exception) {}
        }
    }
}

// Touch point -> page-normalized point (0..1 across the fitted
// page rect), so strokes survive zoom and screen sizes.
// (1.2.52: the fitted rect is the page's own slot in the
// vertical stack — the caller passes that slot's size, and
// the bitmap fitted into it; the math is unchanged.)
internal fun PdfReaderScope.toNormalized(px: Offset, bmp: Bitmap, container: IntSize): Offset {
    val fit = minOf(container.width.toFloat() / bmp.width, container.height.toFloat() / bmp.height)
    val fittedW = bmp.width * fit
    val fittedH = bmp.height * fit
    val offX = (container.width - fittedW) / 2f
    val offY = (container.height - fittedH) / 2f
    return Offset(
        ((px.x - offX) / fittedW).coerceIn(0f, 1f),
        ((px.y - offY) / fittedH).coerceIn(0f, 1f)
    )
}

// The pan clamp for the zoom layer (1.2.52): the
// layer wraps the whole stack viewport, so the
// "fitted page" of ReaderZoomMath's clamp is the
// viewport itself — the zoomed viewport may drift
// by at most half its overflow per axis, exactly
// the discipline the per-page clamp enforced when
// the fitted page filled the box.
internal fun PdfReaderScope.clampViewPan(p: Offset, z: Float): Offset {
    if (boxSize.width <= 0 || boxSize.height <= 0) return p
    val clamped = ReaderZoomMath.clampPan(
        ReaderZoomMath.Pan(p.x, p.y),
        ReaderZoomMath.SizeF(
            boxSize.width.toFloat(), boxSize.height.toFloat()
        ),
        ReaderZoomMath.BoxSize(boxSize.width, boxSize.height),
        z
    )
    return Offset(clamped.x, clamped.y)
}

internal fun PdfReaderScope.toggleZoom() {
    if (zoom > ZOOM_PAN_THRESHOLD) {
        zoom = 1f
    } else {
        zoom = 2f
    }
    pan = Offset.Zero
}
