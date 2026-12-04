package sy.medpro.watani.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material.icons.filled.BrightnessLow
import androidx.compose.material.icons.filled.BrightnessMedium
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Error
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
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
                if (currentPage > 0) coroutineScope.launch {
                    listState.animateScrollToItem(currentPage - 1)
                }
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
                        coroutineScope.launch {
                            listState.scrollToItem(target.roundToInt().coerceIn(0, totalPages - 1))
                        }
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
                if (currentPage < totalPages - 1) coroutineScope.launch {
                    listState.animateScrollToItem(currentPage + 1)
                }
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
                                    coroutineScope.launch {
                                        listState.animateScrollToItem(page)
                                    }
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
                if (textIndex == null) {
                    Text(
                        "البحث في النصوص يدعم ملفات PDF بطبقة نصية محفوظة.",
                        color = Color.White.copy(alpha = 0.7f),
                        fontSize = 10.sp
                    )
                } else if (searchQuery.isNotBlank()) {
                                PdfSearchHitRow()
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
    if (textHighlightMode) {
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
            Text(
                // The panel narrates the text layer's
                // state (1.2.50): still extracting, no
                // text layer in this book, a selection
                // that just missed, or the normal hint.
                when (textLayerState) {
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
                },
                color = Color.White, fontSize = 12.sp,
                modifier = Modifier.weight(1f)
            )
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

