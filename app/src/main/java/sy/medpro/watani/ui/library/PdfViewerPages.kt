package sy.medpro.watani.ui.library

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.filled.List
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.PdfPagePoints
import sy.medpro.watani.ui.WidthBreakpoints

// D16-G: the vertical page stack moved verbatim from
// PdfViewerScreen (Wave 5 / D-16); see PdfViewerBundles.kt.

// The reading viewport (1.2.52): measures itself into
// boxSize (the zoom math's frame), carries the zoom
// layer, and hosts the vertical stack. The zoom/pan
// graphicsLayer wraps the WHOLE stack now — read in
// the draw phase, so a pinch/pan state change only
// re-records this layer (the 1.2.46 discipline) — and
// the pinch/pan handler lives on the same box: its
// pointer coordinates are layer-local (pre-transform),
// exactly as they were inside the old per-page layer,
// so the anchored-zoom math is unchanged.
//
// (1.2.75, tablet 5) The page column is CAPPED — 880dp
// (READING_MAX) for a single page, 1120dp (CONTENT_MAX) for a
// two-page spread — and centred, with the black canvas as dark
// side margins. The cap holds in fullscreen too: a tablet page
// never stretches to 1280dp of giant type again. columnWidthPx
// and boxSize are measured from the CAPPED box, so page heights,
// touch normalization and render targets all derive from the
// width the student actually reads at.
@Composable
internal fun PdfReaderScope.PdfPagesViewport() {
    val cap = if (spreadMode) WidthBreakpoints.CONTENT_MAX else WidthBreakpoints.READING_MAX
    Box(
        Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth()
                .widthIn(max = cap)
                .onSizeChanged { boxSize = it }
        ) {
            PdfZoomLayer()
        }
    }
}

@Composable
internal fun PdfReaderScope.PdfZoomLayer() {
Box(
    Modifier
        .fillMaxSize()
        .graphicsLayer {
            scaleX = zoom
            scaleY = zoom
            translationX = pan.x
            translationY = pan.y
        }
        .pointerInput(Unit) {
            // Pinch/pan that never steals
            // single-finger scrolls at 1x: only
            // multi-touch (pinch) and drags while
            // zoomed are consumed; a single finger
            // at 1x passes straight through to the
            // column. In text-highlight mode the
            // handler mutates nothing — drags
            // belong to the pages' selection layer
            // (the 1.2.37/1.2.38 discipline, when
            // this handler simply was not installed
            // in the mode). Gesture ACTIVITY is
            // tracked by the column's own observer
            // below (pinchActive / multiTouch).
            var prev = mapOf<Long, Offset>()
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent()
                    val down = event.changes.filter { it.pressed }
                    prev = handlePointerFrame(prev, down)
                }
            }
        }
) {
        PdfPagesColumn()
    }
}

internal fun PdfReaderScope.handlePointerFrame(
    prevIn: Map<Long, Offset>,
    down: List<androidx.compose.ui.input.pointer.PointerInputChange>
): Map<Long, Offset> {
    var prev = prevIn
if (!textHighlightMode && down.size >= 2) {
    val cur = down.associate { it.id.value to it.position }
    val ids = cur.keys.intersect(prev.keys).take(2)
    if (ids.size == 2) {
        val a = ids[0]; val b = ids[1]
        val oldDist = (prev[a]!! - prev[b]!!).getDistance()
        val newDist = (cur[a]!! - cur[b]!!).getDistance()
        val oldC = (prev[a]!! + prev[b]!!) / 2f
        val newC = (cur[a]!! + cur[b]!!) / 2f
        applyPinchZoom(oldDist, newDist, oldC, newC, down)
    }
    prev = cur
} else if (!textHighlightMode && down.size == 1 && zoom > ZOOM_PAN_THRESHOLD) {
    val c = down[0]
    val p = prev[c.id.value]
    if (p != null && c.position != p) {
        pan = clampViewPan(pan + (c.position - p), zoom)
        c.consume()
    }
    prev = mapOf(c.id.value to c.position)
} else {
    // Single finger at 1x (or the
    // highlight mode): consume
    // nothing — the column scrolls
    // / the pages select.
    prev = down.associate { it.id.value to it.position }
}
if (down.isEmpty()) prev = emptyMap()
    return prev
}

internal fun PdfReaderScope.applyPinchZoom(
    oldDist: Float,
    newDist: Float,
    oldC: Offset,
    newC: Offset,
    down: List<androidx.compose.ui.input.pointer.PointerInputChange>
) {
    if (oldDist > 0f && newDist > 0f) {
        val scale = newDist / oldDist
        if (scale != 1f || newC != oldC) {
            val oldZoom = zoom
            val newZoom =
                (zoom * scale).coerceIn(1f, MAX_ZOOM)
            zoom = newZoom
            pan = if (newZoom <= ZOOM_PAN_THRESHOLD) {
                Offset.Zero
            } else {
                // Anchored zoom
                // (1.2.50 — see
                // ReaderZoomMath):
                // the pan
                // compensates the
                // scale around
                // the box centre
                // in the SAME
                // event, so the
                // content under
                // the fingers no
                // longer swims a
                // frame behind
                // them (الرجفان).
                val anchored =
                    ReaderZoomMath.anchoredPan(
                        ReaderZoomMath.Pan(oldC.x, oldC.y),
                        ReaderZoomMath.Pan(newC.x, newC.y),
                        ReaderZoomMath.BoxSize(
                            boxSize.width,
                            boxSize.height
                        ),
                        ReaderZoomMath.ZoomChange(
                            oldZoom, newZoom
                        ),
                        ReaderZoomMath.Pan(pan.x, pan.y)
                    )
                clampViewPan(
                    Offset(anchored.x, anchored.y),
                    newZoom
                )
            }
            down.forEach { it.consume() }
        }
    }
}

@Composable
internal fun PdfReaderScope.PdfPagesColumn() {
    // (1.2.75, P2-1) Three layouts, one list state:
    // - spread: rows of two pages (tablet landscape);
    // - horizontal: one page per item in a LazyRow;
    // - vertical: the historic page-under-page stack.
    // Spread and horizontal are mutually exclusive (the toggles
    // enforce it): a spread row in a horizontal list would need
    // two scroll axes at once.
    if (horizontalScroll && !spreadMode) {
        LazyRow(
            state = listState,
            userScrollEnabled = zoom <= ZOOM_PAN_THRESHOLD && !textHighlightMode && !multiTouch,
            horizontalArrangement = Arrangement.spacedBy(READER_PAGE_GAP_DP.dp),
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { columnWidthPx = it.width }
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val observed = awaitPointerEvent(
                                androidx.compose.ui.input.pointer.PointerEventPass.Initial
                            )
                            val downCount = observed.changes.count { it.pressed }
                            pinchActive = downCount > 0
                            multiTouch = downCount >= 2
                        }
                    }
                }
        ) {
            items(count = totalPages, key = { it }) { page ->
                androidx.compose.foundation.layout.Box(
                    Modifier.fillParentMaxWidth()
                ) {
                    PdfPageItem(page)
                }
            }
        }
        return
    }
    if (spreadMode) {
        LazyColumn(
            state = listState,
            userScrollEnabled = zoom <= ZOOM_PAN_THRESHOLD && !textHighlightMode && !multiTouch,
            verticalArrangement = Arrangement.spacedBy(READER_PAGE_GAP_DP.dp),
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { columnWidthPx = it.width }
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val observed = awaitPointerEvent(
                                androidx.compose.ui.input.pointer.PointerEventPass.Initial
                            )
                            val downCount = observed.changes.count { it.pressed }
                            pinchActive = downCount > 0
                            multiTouch = downCount >= 2
                        }
                    }
                }
        ) {
            items(
                count = ReaderScrollMath.spreadRowCount(totalPages),
                key = { it }
            ) { row ->
                val pages = ReaderScrollMath.spreadPagesForRow(row, totalPages)
                androidx.compose.foundation.layout.Row(
                    horizontalArrangement = Arrangement.spacedBy(READER_PAGE_GAP_DP.dp)
                ) {
                    for (page in pages) {
                        androidx.compose.foundation.layout.Box(
                            Modifier.weight(1f)
                        ) {
                            // Each page of the pair is half the
                            // capped column (minus the seam): its
                            // touch normalization must use that
                            // half width, not the full column.
                            PdfPageItem(page, widthPx = columnWidthPx / 2)
                        }
                    }
                    // A lone last page keeps its half — the pair's
                    // empty slot is left blank, never stretched.
                    if (pages.size == 1) {
                        androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
        return
    }
    LazyColumn(
    state = listState,
    // Neighbours are composed (and so start
    // rendering) BEFORE they scroll in
    // (1.2.46 discipline, kept from the
    // pager). The pinned Compose Foundation
    // (BOM 2024.09.00 / foundation 1.7.2) has
    // NO beyondBoundsItemCount parameter on
    // LazyColumn at all (verified against the
    // AAR's own LazyDslKt signature): 1.7
    // folds neighbour prefetch into the list
    // state's built-in prefetch strategy,
    // which composes the next page ahead of
    // the scroll on its own — the discipline
    // survives, the knob does not exist.
    // While zoomed, drags pan the stack
    // instead of scrolling it; in
    // text-highlight mode they select instead
    // of scrolling; while a second finger is
    // down the pinch owns the gesture; at 1x
    // a single finger always scrolls.
    userScrollEnabled = zoom <= ZOOM_PAN_THRESHOLD && !textHighlightMode && !multiTouch,
    verticalArrangement = Arrangement.spacedBy(READER_PAGE_GAP_DP.dp),
    modifier = Modifier
        .fillMaxSize()
        .onSizeChanged { columnWidthPx = it.width }
        // The pointer observer (1.2.52):
        // watches every pointer in the
        // INITIAL pass and consumes NOTHING —
        // it only records gesture activity
        // (pinchActive gates the hi-res
        // re-render, 1.2.50) and the second
        // finger (multiTouch stops the
        // column's own scrolling so the pinch
        // can own the gesture).
        .pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val observed = awaitPointerEvent(
                        androidx.compose.ui.input.pointer.PointerEventPass.Initial
                    )
                    val downCount = observed.changes.count { it.pressed }
                    pinchActive = downCount > 0
                    multiTouch = downCount >= 2
                }
            }
        }
) {
    items(count = totalPages, key = { it }) { page ->
                            PdfPageItem(page)
                        }
                    }
}

@Composable
internal fun PdfReaderScope.PdfPageItem(page: Int, widthPx: Int? = null) {
    val bitmap = bitmapCache[page]
    val renderAttempt = pageRenderAttempts[page] ?: 0
    PdfPageRenderEffect(page, renderAttempt)
    val showPreparing = PdfPagePreparingState(page, bitmap)
    // The page's slot in the stack (1.2.52): the
    // full column width, with the height following
    // the page's own aspect ratio — this slot IS the
    // fitted page rect that the touch normalization
    // and the markings canvas work in (the pager's
    // full-screen letterbox is gone; pages are the
    // layout now). itemSize is the same rect in
    // pixels, from the column's measured width.
    // (1.2.75, P2-1) In a spread pair the slot is HALF the column:
    // [widthPx] carries that half width, and the touch rect follows
    // it — a tap on the right-hand page must not normalize against
    // the full column.
    val slotWidthPx = widthPx ?: columnWidthPx
    val sizePt = pageSizesPt.getOrNull(page)
        ?: pageSizesPt.firstOrNull()
        ?: PdfPagePoints(DEFAULT_PAGE_WIDTH_PT, DEFAULT_PAGE_HEIGHT_PT)
    val itemSize = IntSize(
        slotWidthPx,
        ReaderScrollMath.pageHeightPx(sizePt, slotWidthPx)
    )
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(
                if (sizePt.heightPt > 0) {
                    sizePt.widthPt.toFloat() / sizePt.heightPt.toFloat()
                } else {
                    1f
                }
            )
    ) {
        if (bitmap != null) {
            PdfPageContent(page, bitmap, itemSize)
        } else {
            PdfPagePlaceholder(page, showPreparing)
        }
    }
}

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
                srcOffset = androidx.compose.ui.geometry.Offset.Zero,
                srcSize = androidx.compose.ui.geometry.Size(bmp.width.toFloat(), bmp.height.toFloat()),
                dstOffset = androidx.compose.ui.geometry.Offset(dstLeft, dstTop),
                dstSize = androidx.compose.ui.geometry.Size(dstW, dstH),
                // The display-mode filter applies to tiles exactly
                // as to the base image (night inversion, warm sepia).
                colorFilter = pageColorFilter,
                filterQuality = FilterQuality.High
            )
        }
    }
}

internal fun PdfReaderScope.pageTapModifier(page: Int, bitmap: Bitmap, itemSize: IntSize): Modifier {
    return Modifier.pointerInput(Unit) {
        detectTapGestures(
            onTap = { tapOff ->
                // (1.2.75, P2-6) Clickable links: a tap on a link
                // rect follows it — internal destination jumps in
                // the reader, an external URI opens the browser —
                // and never toggles the bars. Links never hijack
                // the highlight session: inside it, taps keep
                // their tap-to-delete meaning.
                val n = if (!textHighlightMode) toNormalized(tapOff, bitmap, itemSize) else null
                val link = n?.let {
                    pdfLinks.firstOrNull { l ->
                        l.page == page && it.x >= l.x0 && it.x <= l.x1 &&
                            it.y >= l.y0 && it.y <= l.y1
                    }
                }
                if (link != null) {
                    val dest = link.destPage
                    if (dest != null) {
                        scrollToPage(dest, animate = true)
                    } else if (link.uri != null) {
                        runCatching {
                            val intent = android.content.Intent(
                                android.content.Intent.ACTION_VIEW,
                                android.net.Uri.parse(link.uri)
                            )
                            context.startActivity(intent)
                        }
                    }
                } else if (textHighlightMode) {
                    // Tap-to-delete (1.2.38): a tap
                    // ON an existing highlight of
                    // this page deletes just that
                    // one and saves at once. A tap
                    // anywhere else never kills
                    // the mode — but if the bars
                    // were somehow hidden it
                    // brings them (and the exit)
                    // back.
                    val n = toNormalized(tapOff, bitmap, itemSize)
                    val hitIdx = textHighlights.indexOfLast { th ->
                        th.page == page && th.rects.any { r ->
                            n.x >= r.x0 && n.x <= r.x1 &&
                                n.y >= r.y0 && n.y <= r.y1
                        }
                    }
                    if (hitIdx >= 0) {
                        textHighlights = textHighlights.toMutableList()
                            .also { it.removeAt(hitIdx) }
                        saveTextHighlights()
                    } else if (!showBars) {
                        showBars = true
                    }
                } else {
                    if (!showBars) {
                        showBars = true
                        resetHideBarTimer()
                    } else {
                        showBars = false
                    }
                }
            },
            onDoubleTap = { toggleZoom() }
        )
    }
}

internal fun PdfReaderScope.selectionDragModifier(page: Int, bitmap: Bitmap, itemSize: IntSize): Modifier {
    return Modifier.then(
        if (textHighlightMode) {
            // Keyed on the mode (1.2.38): the
            // layer installs on entry and
            // DISPOSES on exit, so no stuck
            // interception can outlive the
            // session.
            Modifier.pointerInput(textHighlightMode) {
                // Text selection drag. 1.2.38:
                // active at EVERY zoom level —
                // the 1.2.37 code gated it to
                // zoom <= 1.01f, which left a
                // dead touch zone while zoomed
                // (neither selection nor pan
                // was installed). Pointer
                // coordinates inside the
                // graphicsLayer are layer-local
                // (pre-transform), so the
                // normalized-rect math stays
                // exact at any zoom.
                detectDragGestures(
                    onDragStart = { off ->
                        val n = toNormalized(off, bitmap, itemSize)
                        selectionPage = page
                        selectionStart = n
                        selectionEnd = n
                    },
                    onDrag = { change, _ ->
                        selectionEnd = toNormalized(change.position, bitmap, itemSize)
                    },
                    onDragEnd = { finishTextSelection(page) },
                    onDragCancel = {
                        selectionStart = null
                        selectionEnd = null
                        selectionPage = -1
                    }
                )
            }
        } else Modifier
    )
}

// ── Text reflow (1.2.75, P2-3) ──

/**
 * The reflow reading view: the current page's words as flowing
 * text, in a centred reading column — no horizontal scrolling at
 * any zoom, because there is no page image to pan. Navigation
 * moves [reflowPage] only: the page stack is not composed in this
 * mode, so its list state is re-landed on the reflow page when
 * reflow turns off (see the tools-panel toggle in
 * PdfViewerChrome.kt). While the text layer loads, or for a
 * scanned book with no text layer at all, the view says so
 * instead of showing an empty page.
 */
@Composable
internal fun PdfReaderScope.PdfReflowView() {
    val page = reflowPage.coerceIn(0, (totalPages - 1).coerceAtLeast(0))
    val words = textIndex?.pages?.firstOrNull { it.page == page }?.words.orEmpty()
    val paragraphs = remember(words) {
        if (words.isEmpty()) emptyList()
        else sy.medpro.watani.data.PdfTextEngine.reflowParagraphs(words)
    }
    androidx.compose.foundation.layout.Column(
        Modifier
            .fillMaxSize()
            .background(
                when {
                    nightMode -> Color.Black
                    warmMode -> sy.medpro.watani.ui.theme.ReaderWarmPaper
                    girlPaperMode -> sy.medpro.watani.ui.theme.GirlPaper
                    else -> Color.White
                }
            )
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        androidx.compose.foundation.layout.Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            androidx.compose.material3.TextButton(
                onClick = { reflowPage = (page - 1).coerceAtLeast(0) },
                enabled = page > 0
            ) {
                androidx.compose.material3.Text("‹ السابقة")
            }
            androidx.compose.material3.Text(
                "صفحة ${page + 1} من $totalPages — نص منساب",
                fontSize = 12.sp,
                color = if (nightMode) Color.White else Color.Black
            )
            androidx.compose.material3.TextButton(
                onClick = { reflowPage = (page + 1).coerceAtMost(totalPages - 1) },
                enabled = page < totalPages - 1
            ) {
                androidx.compose.material3.Text("التالية ›")
            }
        }
        androidx.compose.foundation.layout.Spacer(Modifier.height(8.dp))
        when {
            textLayerState == TextLayerState.LOADING -> {
                androidx.compose.foundation.layout.Box(
                    Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    androidx.compose.material3.Text(
                        "جارٍ تجهيز نص الكتاب…",
                        color = if (nightMode) Color.White else Color.Black
                    )
                }
            }
            textLayerState == TextLayerState.UNAVAILABLE || paragraphs.isEmpty() -> {
                androidx.compose.foundation.layout.Box(
                    Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    androidx.compose.material3.Text(
                        "هذا الكتاب ممسوح ضوئياً — البحث والتظليل غير متاحين",
                        color = if (nightMode) Color.White else Color.Black,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }
            else -> {
                androidx.compose.foundation.lazy.LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = WidthBreakpoints.READING_MAX)
                        .align(Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(paragraphs.size) { i ->
                        androidx.compose.material3.Text(
                            paragraphs[i],
                            fontSize = 17.sp,
                            lineHeight = 26.sp,
                            color = if (nightMode) Color.White else Color.Black
                        )
                    }
                }
            }
        }
    }
}
