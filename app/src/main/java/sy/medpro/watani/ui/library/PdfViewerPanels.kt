package sy.medpro.watani.ui.library

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material.icons.filled.BrightnessLow
import androidx.compose.material.icons.filled.BrightnessMedium
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.GoldAccent
import kotlin.math.roundToInt

// D16-G: reader bars/popups/panels moved verbatim from
// PdfViewerScreen (Wave 5 / D-16); see PdfViewerBundles.kt.

@Composable
internal fun BoxScope.PdfBottomBar(scope: PdfReaderScope) {
    with(scope) {
    Row(
        Modifier
            .fillMaxWidth()
            .align(Alignment.BottomCenter)
            .background(MaroonPrimary.copy(alpha = 0.95f))
            .height(52.dp)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        IconButton(
            onClick = {
                if (currentPage > 0) scrollToPage(currentPage - 1, animate = true)
            },
            modifier = Modifier.size(36.dp)
        ) {
            Icon(Icons.Default.ChevronLeft, null, tint = Color.White, modifier = Modifier.size(20.dp))
        }
        TextButton(onClick = {
            exitTextHighlightMode()
            goToPageText = (currentPage + 1).toString()
            showGoToPage = true
        }) {
            Text(
                "صفحة ${currentPage + 1} من $totalPages (${((currentPage + 1).toFloat() / totalPages * PERCENT_FACTOR).toInt()}%)",
                color = Color.White, fontWeight = FontWeight.Medium, fontSize = 12.sp
            )
        }
        if (totalPages > 1) {
            Slider(
                value = sliderPos ?: currentPage.toFloat(),
                onValueChange = { sliderPos = it },
                onValueChangeFinished = {
                    sliderPos?.let { target ->
                        scrollToPage(
                            target.roundToInt().coerceIn(0, totalPages - 1),
                            animate = false
                        )
                    }
                    sliderPos = null
                },
                valueRange = 0f..(totalPages - 1).toFloat(),
                modifier = Modifier.weight(1f),
                colors = SliderDefaults.colors(
                    thumbColor = GoldAccent,
                    activeTrackColor = GoldAccent,
                    inactiveTrackColor = Color.White.copy(alpha = 0.4f)
                )
            )
        } else {
            Spacer(Modifier.weight(1f))
        }
        PdfBottomBarTail()
    }
    }
}

@Composable
internal fun PdfReaderScope.PdfBottomBarTail() {
        IconButton(
            onClick = {
                if (currentPage < totalPages - 1) scrollToPage(currentPage + 1, animate = true)
            },
            modifier = Modifier.size(36.dp)
        ) {
            Icon(Icons.Default.ChevronRight, null, tint = Color.White, modifier = Modifier.size(20.dp))
        }
        TextButton(onClick = {
            showBrightnessPopup = false
            showZoomPopup = !showZoomPopup
        }) {
            Text(
                "${(zoom * PERCENT_FACTOR).toInt()}%",
                color = if (showZoomPopup) GoldAccent else Color.White,
                fontWeight = FontWeight.Medium, fontSize = 12.sp
            )
        }
        IconButton(
            onClick = {
                showZoomPopup = false
                showBrightnessPopup = !showBrightnessPopup
            },
            modifier = Modifier.size(36.dp)
        ) {
            Icon(Icons.Default.BrightnessMedium, null, tint = if (showBrightnessPopup) GoldAccent else Color.White, modifier = Modifier.size(20.dp))
        }
}

@Composable
internal fun BoxScope.PdfZoomPopup(scope: PdfReaderScope) {
    with(scope) {
    // Zoom popup (1.2.38): an on-demand overlay above
    // the bottom bar — it never pushes the page.
    if (showZoomPopup) {
        Row(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 56.dp, start = 12.dp, end = 12.dp)
                .background(MaroonPrimary, RoundedCornerShape(14.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            IconButton(
                onClick = {
                    zoom = (zoom - 0.5f).coerceAtLeast(1f)
                    if (zoom <= ZOOM_PAN_THRESHOLD) pan = Offset.Zero
                },
                enabled = zoom > ZOOM_PAN_THRESHOLD,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(Icons.Default.ZoomOut, null, tint = Color.White, modifier = Modifier.size(20.dp))
            }
            Slider(
                value = zoom,
                onValueChange = {
                    zoom = it
                    if (zoom <= ZOOM_PAN_THRESHOLD) pan = Offset.Zero
                },
                valueRange = 1f..MAX_ZOOM,
                modifier = Modifier.width(130.dp),
                colors = SliderDefaults.colors(
                    thumbColor = GoldAccent,
                    activeTrackColor = GoldAccent,
                    inactiveTrackColor = Color.White.copy(alpha = 0.4f)
                )
            )
            IconButton(
                onClick = { zoom = (zoom + 0.5f).coerceAtMost(MAX_ZOOM) },
                enabled = zoom < MAX_ZOOM,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(Icons.Default.ZoomIn, null, tint = Color.White, modifier = Modifier.size(20.dp))
            }
            TextButton(onClick = {
                zoom = 1f
                pan = Offset.Zero
            }) {
                Text("100%", color = GoldAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
    }
}

@Composable
internal fun BoxScope.PdfBrightnessPopup(scope: PdfReaderScope) {
    with(scope) {
    // Brightness popup (1.2.38): same on-demand shape.
    if (showBrightnessPopup) {
        Row(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 56.dp, start = 12.dp, end = 12.dp)
                .background(MaroonPrimary, RoundedCornerShape(14.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(Icons.Default.BrightnessLow, null, tint = Color.White, modifier = Modifier.size(18.dp))
            Slider(
                value = brightness,
                onValueChange = { brightness = it },
                // (1.2.75, P0-6) Brightness persists like the display
                // mode: the drag only moves the live value; the
                // release writes it, so the next open of ANY book
                // starts at the student's brightness.
                onValueChangeFinished = {
                    prefs.edit().putFloat("reader_brightness", brightness).apply()
                },
                valueRange = 0.3f..1f,
                modifier = Modifier.width(150.dp),
                colors = SliderDefaults.colors(
                    thumbColor = GoldAccent,
                    activeTrackColor = GoldAccent,
                    inactiveTrackColor = Color.White.copy(alpha = 0.4f)
                )
            )
            Icon(Icons.Default.BrightnessHigh, null, tint = Color.White, modifier = Modifier.size(18.dp))
        }
    }
    }
}

@Composable
internal fun BoxScope.PdfBookmarksPanel(scope: PdfReaderScope) {
    with(scope) {
    if (showBookmarks) {
        Box(
            Modifier
                .fillMaxWidth(DIALOG_WIDTH_FRACTION)
                .align(Alignment.CenterEnd)
                .background(MaroonPrimary, RoundedCornerShape(12.dp))
                .padding(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("الفهارس", color = Color.White, fontWeight = FontWeight.Bold)
                if (bookmarks.isEmpty()) {
                    Text("لا توجد فهارس", color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp)
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        items(bookmarks.sorted()) { page ->
                            Button(shape = MaterialTheme.shapes.medium,
                                onClick = {
                                    scrollToPage(page, animate = true)
                                    showBookmarks = false
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = GoldAccent),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(32.dp)
                            ) {
                                Text("الصفحة ${page + 1}", color = Color.Black, fontSize = 12.sp)
                            }
                        }
                    }
                }
                // (1.2.75, P2-5) Named bookmarks, grouped by folder
                // with their colour dot: the organized layer above
                // the quick page-number bookmarks.
                Text(
                    "إشارات مسماة",
                    color = Color.White, fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
                if (namedBookmarks.isEmpty()) {
                    Text(
                        "لا توجد إشارات مسماة بعد — أضف واحدة لهذه الصفحة",
                        color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.heightIn(max = 220.dp)
                    ) {
                        for ((folder, items) in namedBookmarks.groupBy { it.folderOrDefault }) {
                            item(key = "folder:$folder") {
                                Text(
                                    folder,
                                    color = GoldAccent, fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            items(items, key = { "nb:${it.page}:${it.title}" }) { nb ->
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            scrollToPage(nb.page, animate = true)
                                            showBookmarks = false
                                        }
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        Modifier
                                            .size(10.dp)
                                            .background(
                                                highlightColorFor(nb.color, GoldAccent),
                                                androidx.compose.foundation.shape.CircleShape
                                            )
                                    )
                                    Column(Modifier.weight(1f)) {
                                        Text(nb.title, color = Color.White, fontSize = 13.sp)
                                        Text(
                                            "صفحة ${nb.page + 1}",
                                            color = Color.White.copy(alpha = 0.6f),
                                            fontSize = 11.sp
                                        )
                                    }
                                    IconButton(onClick = {
                                        namedBookmarks = namedBookmarks - nb
                                        saveNamedBookmarks()
                                    }) {
                                        Icon(
                                            Icons.Default.Delete, null,
                                            tint = Color.White.copy(alpha = 0.7f),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                Button(
                    onClick = {
                        showBookmarks = false
                        showNamedBookmarkDialog = true
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = GoldAccent),
                    modifier = Modifier.fillMaxWidth().height(36.dp)
                ) {
                    Text("إضافة إشارة مسماة لهذه الصفحة", color = Color.Black, fontSize = 12.sp)
                }
            }
        }
    }
    }
}

@Composable
internal fun BoxScope.PdfSearchPanel(scope: PdfReaderScope) {
    with(scope) {
    if (showSearch) {
        Box(
            Modifier
                .fillMaxWidth(SHEET_WIDTH_FRACTION)
                .align(Alignment.TopCenter)
                .padding(top = 52.dp)
                .background(MaroonPrimary, RoundedCornerShape(8.dp))
                .padding(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("البحث في الملف...") },
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp),
                        colors = TextFieldDefaults.colors(
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    )
                    IconButton(onClick = { showSearch = false }) {
                        Icon(Icons.Default.Close, null, tint = Color.White)
                    }
                }
                // (1.2.75, P1-4) While the text layer is still being
                // extracted page by page, the panel says how far it
                // got — search and highlight arrive gradually
                // instead of after one long whole-book wait.
                if (textLayerState == TextLayerState.LOADING && textExtractTotal > 0) {
                    Text(
                        "جارٍ تجهيز نص الكتاب… $textExtractDone من $textExtractTotal صفحة",
                        color = Color.White.copy(alpha = 0.7f),
                        fontSize = 11.sp
                    )
                }
                // (1.2.75, P1-5) A scanned book has no text layer at
                // all: the panel says so plainly instead of letting
                // the empty search box look broken.
                if (textLayerState == TextLayerState.UNAVAILABLE) {
                    Text(
                        "هذا الكتاب ممسوح ضوئياً — البحث والتظليل غير متاحين",
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 11.sp
                    )
                } else if (textIndex == null) {
                    Text(
                        "البحث في النصوص يدعم ملفات PDF بطبقة نصية محفوظة.",
                        color = Color.White.copy(alpha = 0.7f),
                        fontSize = 10.sp
                    )
                } else if (searchQuery.isNotBlank()) {
                                PdfSearchHitRow()
                    // (1.2.75, P1-6) The current hit's context
                    // snippet: the student sees WHY this result
                    // matched — including a match that runs across
                    // a page break — before jumping to it.
                    val hit = searchHits.getOrNull(currentHitIndex)
                    val snippet = hit?.let {
                        textIndex?.let { idx ->
                            sy.medpro.watani.data.PdfTextEngine.snippetFor(idx, it)
                        }
                    }
                    if (hit != null && snippet != null) {
                        Text(
                            "صفحة ${hit.page + 1}" +
                                (if (hit.crossesPages) " ← تمتد للصفحة ${hit.endPage + 1}" else "") +
                                ": $snippet",
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }
    }
    }
}

@Composable
internal fun PdfReaderScope.PdfSearchHitRow() {
    // Hit counter + prev/next walk (1.2.37):
    // navigation itself is the effect on
    // currentHitIndex above.
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            if (searchHits.isEmpty()) "لا نتائج"
            else "${currentHitIndex + 1} من ${searchHits.size} نتيجة",
            color = Color.White,
            fontSize = 12.sp,
            modifier = Modifier.weight(1f)
        )
        IconButton(
            onClick = {
                if (searchHits.isNotEmpty()) {
                    currentHitIndex =
                        (currentHitIndex - 1 + searchHits.size) % searchHits.size
                }
            },
            enabled = searchHits.isNotEmpty()
        ) {
            Icon(Icons.Default.KeyboardArrowUp, null, tint = Color.White)
        }
        IconButton(
            onClick = {
                if (searchHits.isNotEmpty()) {
                    currentHitIndex = (currentHitIndex + 1) % searchHits.size
                }
            },
            enabled = searchHits.isNotEmpty()
        ) {
            Icon(Icons.Default.KeyboardArrowDown, null, tint = Color.White)
        }
    }
}

@Composable
internal fun PdfReaderScope.PdfFullscreenExit() {
    if (isFullscreen) {
        Box(
            Modifier.fillMaxSize().padding(16.dp),
            contentAlignment = Alignment.TopStart
        ) {
            Button(
                onClick = {
                    isFullscreen = false
                    setSystemBarsVisible(true)
                    showBars = true
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color.Black.copy(alpha = 0.6f))
            ) {
                Text("خروج من ملء الشاشة", color = Color.White)
            }
        }
    }
}

@Composable
internal fun PdfViewerStatus(isLoading: Boolean, error: String?, onDeleteCorrupt: (() -> Unit)?) {
    if (isLoading) {
        // 1.2.47: labelled, so the black canvas never reads as a
        // dead screen while the book opens.
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(14.dp))
                Text("جارٍ فتح الكتاب…", color = Color.White, fontSize = 13.5.sp)
            }
        }
    } else if (error != null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Default.Error, null, Modifier.size(64.dp), tint = MaterialTheme.colorScheme.error)
                Spacer(Modifier.height(16.dp))
                Text(error!!, color = Color.White, fontSize = 14.sp)
                if (onDeleteCorrupt != null) {
                    Spacer(Modifier.height(24.dp))
                    Button(
                        onClick = onDeleteCorrupt,
                        colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("حذف النسخة التالفة وإعادة التحميل")
                    }
                }
            }
        }
}

}

@Composable
internal fun BoxScope.PdfHighlightPanel(scope: PdfReaderScope) {
    with(scope) {
    // Text-highlight panel (1.2.38): a slim overlay row
    // under the top bar — the hint, the saved-highlights
    // list entry, undo, and the mode's ONE exit («إنهاء ✓»
    // → exitTextHighlightMode()).
    // (1.2.75, tablet 20) On a wide window (≥840dp) the panel
    // is a small SIDE panel at the screen's edge instead of the
    // floating top bar — it never covers the page it annotates.
    // (1.2.75, P0-4) Both shapes carry the colour picker: four
    // dots; the next drag paints in the chosen colour.
    if (textHighlightMode) {
        val hint = when (textLayerState) {
            TextLayerState.LOADING ->
                "جارٍ تجهيز نص الكتاب… لحظات ويصير التظليل جاهزًا"
            TextLayerState.UNAVAILABLE ->
                "هذا الكتاب بلا طبقة نصية — التظليل غير متاح له"
            TextLayerState.READY ->
                if (selectionMissed) {
                    "اسحب فوق كلمات النص مباشرة حتى يثبت التظليل"
                } else {
                    "اسحب فوق النص لتظليله — ولمس مظللة يحذفها"
                }
        }
        if (isExpanded) {
            Column(
                Modifier
                    .width(216.dp)
                    .align(Alignment.CenterEnd)
                    .padding(end = 8.dp)
                    .background(MaroonPrimary.copy(alpha = 0.95f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(hint, color = Color.White, fontSize = 12.sp)
                PdfHighlightColorPicker()
                TextButton(onClick = { showTextHighlights = true }) {
                    Text("المظللات (${textHighlights.size})", color = Color.White, fontSize = 12.sp)
                }
                TextButton(onClick = { undoLastTextHighlight() }) {
                    Text(
                        "تراجع",
                        color = Color.White.copy(
                            alpha = if (textHighlights.any { it.page == currentPage }) 1f else 0.4f
                        ),
                        fontSize = 12.sp
                    )
                }
                TextButton(onClick = { exitTextHighlightMode() }) {
                    Text("إنهاء ✓", color = GoldAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
            return@with
        }
        Row(
            Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(top = 48.dp)
                .background(MaroonPrimary.copy(alpha = 0.92f))
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    // The panel narrates the text layer's
                    // state (1.2.50): still extracting, no
                    // text layer in this book, a selection
                    // that just missed, or the normal hint.
                    hint,
                    color = Color.White, fontSize = 12.sp
                )
                PdfHighlightColorPicker()
            }
            TextButton(onClick = { showTextHighlights = true }) {
                Text("المظللات (${textHighlights.size})", color = Color.White, fontSize = 12.sp)
            }
            TextButton(onClick = { undoLastTextHighlight() }) {
                Text(
                    "تراجع",
                    color = Color.White.copy(
                        alpha = if (textHighlights.any { it.page == currentPage }) 1f else 0.4f
                    ),
                    fontSize = 12.sp
                )
            }
            TextButton(onClick = { exitTextHighlightMode() }) {
                Text("إنهاء ✓", color = GoldAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
    }
}

/**
 * The four-colour picker (1.2.75, P0-4): a dot per colour with its
 * Arabic label; the selected dot carries a white ring. Sets the
 * colour the next drag paints with — existing highlights keep
 * theirs.
 */
@Composable
internal fun PdfReaderScope.PdfHighlightColorPicker() {
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for ((key, label) in HighlightColor.ALL) {
            val selected = pendingHighlightColor == key
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier
                        .size(24.dp)
                        .background(
                            highlightColorFor(key, Color.Yellow),
                            androidx.compose.foundation.shape.CircleShape
                        )
                        // The selected dot carries a white ring.
                        .then(
                            if (selected) Modifier.border(
                                2.dp, Color.White,
                                androidx.compose.foundation.shape.CircleShape
                            ) else Modifier
                        )
                        .clickable { pendingHighlightColor = key },
                    contentAlignment = Alignment.Center
                ) {
                    if (selected) {
                        Text(
                            "✓", color = Color.Black, fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Text(label, color = Color.White, fontSize = 9.sp)
            }
        }
    }
}


// ── 1.2.75 additions ──

/**
 * The no-text-layer banner (1.2.75, P1-5): a slim strip under the
 * top bar that says plainly — in the reader itself, not only in
 * the search panel — that this book is scanned, so search and
 * highlight are unavailable. It stays hidden while the highlight
 * panel is open, because that panel already narrates the same
 * state; it never stacks two copies of the message.
 */
@Composable
internal fun BoxScope.PdfNoTextLayerBanner(scope: PdfReaderScope) {
    with(scope) {
        if (showBars && !textHighlightMode && textLayerState == TextLayerState.UNAVAILABLE) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(top = 48.dp)
                    .background(Color.Black.copy(alpha = 0.78f))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Text(
                    "هذا الكتاب ممسوح ضوئياً — البحث والتظليل غير متاحين",
                    color = Color.White, fontSize = 12.sp
                )
            }
        }
    }
}

/**
 * One lazy thumbnail (1.2.75, P0-2): the cached thumb when it
 * exists, otherwise a placeholder box that renders the THUMB
 * pipeline stage exactly once. Shared by the strip and the grid
 * dialog, so both stay lazy — a 500-page book renders thumbs
 * only for the pages the student actually looks at.
 */
@Composable
internal fun PdfReaderScope.PdfThumbImage(page: Int, modifier: Modifier = Modifier) {
    val bmp = thumbCache[page]
    if (bmp != null) {
        Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = "صفحة ${page + 1}",
            contentScale = ContentScale.Fit,
            modifier = modifier.background(Color.White)
        )
    } else {
        val stage = renderStage
        LaunchedEffect(page) {
            stage(page, ReaderPagePipeline.Stage.THUMB)?.let { thumbCache[page] = it }
        }
        Box(modifier.background(Color.White.copy(alpha = 0.15f)))
    }
}

/**
 * The thumbnail strip (1.2.75, P0-2): a horizontal filmstrip
 * above the bottom bar, pages around the current one, tap to
 * jump; the current page carries a gold ring, and the «شبكة»
 * button opens the full grid. It renders only while
 * [showThumbnails] is on (the tools panel toggles it).
 */
@Composable
internal fun BoxScope.PdfThumbnailStrip(scope: PdfReaderScope) {
    with(scope) {
        if (showThumbnails) {
            val first = (currentPage - 8).coerceAtLeast(0)
            val last = (currentPage + 8).coerceAtMost(totalPages - 1)
            Row(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 56.dp, start = 8.dp, end = 8.dp)
                    .background(MaroonPrimary.copy(alpha = 0.95f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    items((first..last).toList(), key = { it }) { page ->
                        PdfThumbImage(
                            page,
                            Modifier
                                .width(48.dp)
                                .height(68.dp)
                                .then(
                                    if (page == currentPage) Modifier.border(
                                        2.dp, GoldAccent, RoundedCornerShape(4.dp)
                                    ) else Modifier
                                )
                                .clickable { scrollToPage(page, animate = true) }
                        )
                    }
                }
                IconButton(
                    onClick = { showThumbGrid = true },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(Icons.Default.GridView, null, tint = Color.White, modifier = Modifier.size(20.dp))
                }
                IconButton(
                    onClick = { showThumbnails = false },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(Icons.Default.Close, null, tint = Color.White, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

/**
 * The outline side panel (1.2.75, tablet 12): on a wide window
 * (≥840dp) the book's table of contents is a permanent 300dp
 * panel beside the pages — the same items as the outline dialog,
 * indented by level, tap to jump — instead of a popup that covers
 * the reading. Called from PdfViewerScreen's wide-window branch;
 * the dialog (PdfOutlineDialog) stays suppressed there.
 */
@Composable
internal fun PdfOutlineSidePanel(scope: PdfReaderScope, modifier: Modifier = Modifier) {
    with(scope) {
        val outline = textIndex?.outline.orEmpty()
        Column(
            modifier
                .background(MaroonPrimary.copy(alpha = 0.97f))
                .padding(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("فهرس الكتاب", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                IconButton(
                    onClick = { showOutline = false },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(Icons.Default.Close, null, tint = Color.White, modifier = Modifier.size(18.dp))
                }
            }
            if (outline.isEmpty()) {
                Text(
                    "لا يوجد فهرس في هذا الكتاب",
                    color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    items(outline) { item ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { scrollToPage(item.page, animate = true) }
                                .padding(
                                    start = (item.level * 16).dp,
                                    top = 8.dp, bottom = 8.dp, end = 4.dp
                                ),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(item.title, color = Color.White, fontSize = 13.sp, modifier = Modifier.weight(1f))
                            Text("${item.page + 1}", color = GoldAccent, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}
