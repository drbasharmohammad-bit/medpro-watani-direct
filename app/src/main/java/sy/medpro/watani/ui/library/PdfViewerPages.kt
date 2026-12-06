package sy.medpro.watani.ui.library

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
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
        PdfHorizontalPages()
        return
    }
    if (spreadMode) {
        PdfSpreadPages()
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

internal fun PdfReaderScope.pageTapModifier(page: Int, bitmap: Bitmap, itemSize: IntSize): Modifier {
    return Modifier.pointerInput(Unit) {
        detectTapGestures(
            onTap = { tapOff ->
                val followedLink = followLinkTap(tapOff, page, bitmap, itemSize)
                if (!followedLink && textHighlightMode) {
                    handleHighlightTap(tapOff, page, bitmap, itemSize)
                } else if (!followedLink) {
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
        PdfReflowHeader(page)
        androidx.compose.foundation.layout.Spacer(Modifier.height(8.dp))
        PdfReflowContent(paragraphs)
    }
}
