package sy.medpro.watani.ui.library

// Page-column + tap + reflow helpers, split out of
// PdfViewerPages.kt (1.2.75): the horizontal/spread layouts, the
// link/highlight tap handlers and the reflow header/body live here
// so the pages file stays under detekt's TooManyFunctions cap.
// Same package, same behaviour - only the file changed.

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.filled.List
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.WidthBreakpoints

/** The horizontal page strip: one page per item in a LazyRow. */
@Composable
internal fun PdfReaderScope.PdfHorizontalPages() {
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
}

/** The spread layout (tablet landscape): rows of two pages. */
@Composable
internal fun PdfReaderScope.PdfSpreadPages() {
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
}

/** Follows a tap on a clickable link (1.2.75, P2-6): a tap on a
 * link rect follows it — an internal destination jumps in the
 * reader, an external URI opens the browser — and never toggles
 * the bars. Links never hijack the highlight session: inside it,
 * taps keep their tap-to-delete meaning. Returns true when a link
 * was followed. */
internal fun PdfReaderScope.followLinkTap(
    tapOff: Offset,
    page: Int,
    bitmap: Bitmap,
    itemSize: IntSize
): Boolean {
    val n = if (!textHighlightMode) toNormalized(tapOff, bitmap, itemSize) else null
    val link = n?.let { point ->
        pdfLinks.firstOrNull { l ->
            l.page == page && point.x >= l.x0 && point.x <= l.x1 &&
                point.y >= l.y0 && point.y <= l.y1
        }
    }
    return if (link == null) {
        false
    } else {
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
        true
    }
}

/** Tap-to-delete (1.2.38): a tap ON an existing highlight of this
 * page deletes just that one and saves at once. A tap anywhere
 * else never kills the mode — but if the bars were somehow hidden
 * it brings them (and the exit) back. */
internal fun PdfReaderScope.handleHighlightTap(
    tapOff: Offset,
    page: Int,
    bitmap: Bitmap,
    itemSize: IntSize
) {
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
}

/** The reflow header: previous / page x of y / next. */
@Composable
internal fun PdfReaderScope.PdfReflowHeader(page: Int) {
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
}

/** The reflow body: a loading notice while the text layer
 * extracts, a scanned-book notice when there is no text
 * layer at all, or the page's paragraphs as flowing text. */
@Composable
internal fun PdfReaderScope.PdfReflowContent(paragraphs: List<String>) {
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
            androidx.compose.foundation.layout.Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                androidx.compose.foundation.lazy.LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = WidthBreakpoints.READING_MAX),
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
