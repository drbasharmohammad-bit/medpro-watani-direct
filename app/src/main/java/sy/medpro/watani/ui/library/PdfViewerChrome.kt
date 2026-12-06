package sy.medpro.watani.ui.library

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BorderColor
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.FormatAlignJustify
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.GoldAccent

// D16-G: reader chrome moved verbatim from PdfViewerScreen
// (Wave 5 / D-16); see PdfViewerBundles.kt.

@Composable
internal fun BoxScope.PdfViewerChrome(scope: PdfReaderScope) {
    with(scope) {
    // Brightness: a real overlay above the page (the old version
    // painted it BEHIND the opaque bitmap, so it did nothing).
    if (brightness < 1f) {
        Box(
            Modifier.fillMaxSize()
                .background(Color.Black.copy(alpha = (1f - brightness) * 0.7f))
        )
    }

        if (showBars) {
        // Slim reader chrome (1.2.38, item هـ — the doctor's
        // reader diet): ONE slim top bar (48dp: back, title,
        // tools) and ONE slim bottom bar (52dp: page
        // indicator + slider, with zoom and brightness as
        // on-demand popup overlays) replace the old 64dp
        // TopAppBar + stacked marking panels + 3-row bottom
        // stack. The only marking tool is yellow TEXT
        // highlighting, entered from the pen icon; its panel
        // is a slim overlay row that never pushes the page.
        // With the app Scaffold bars hidden for the reader's
        // whole lifetime, total visible chrome is 100dp —
        // the page keeps ~88% of an 800dp screen with bars
        // shown and 100% in the default auto-hidden reading
        // state (1.2.37: ~52% with bars shown, ~33% with a
        // marking panel open — the doctor's screenshot).
        // Premium chrome (this build): the top bar is now a
        // FLOATING semi-transparent strip over the page (the
        // pager always laid out full-size behind it) holding
        // only back, title, the highlight pen, search and ONE
        // overflow button; every secondary tool (bookmark
        // toggle + list, display-mode cycle, recents,
        // outline, fullscreen) moved into the on-demand
        // tools panel behind that button — no other
            PdfTopBar(scope)
            PdfToolsPanel(scope)
            PdfHighlightPanel(scope)
            // (1.2.75, P1-5) The scanned-book notice, outside the
            // highlight panel so it shows in normal reading too.
            PdfNoTextLayerBanner(scope)
            PdfBottomBar(scope)
            // (1.2.75, P0-2) The thumbnail strip, above the bar.
            PdfThumbnailStrip(scope)
            PdfZoomPopup(scope)
            PdfBrightnessPopup(scope)
            PdfBookmarksPanel(scope)
            PdfSearchPanel(scope)
        }
        PdfFullscreenExit()
    }
}

@Composable
internal fun BoxScope.PdfTopBar(scope: PdfReaderScope) {
    with(scope) {
    Row(
        Modifier
            .fillMaxWidth()
            .align(Alignment.TopCenter)
            .background(MaroonPrimary.copy(alpha = 0.88f))
            .height(48.dp)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = Color.White, modifier = Modifier.size(20.dp))
        }
        Text(
            title, maxLines = 1, color = Color.White, fontSize = 13.5.sp,
            modifier = Modifier.weight(1f),
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
        )
            PdfTopBarActions()
    }
    }
}

@Composable
internal fun PdfReaderScope.PdfTopBarActions() {
        // Bookmark toggle + bookmarks list moved into
        // the tools panel below (Premium chrome) — the
        // toggleBookmark/showBookmarks logic is unchanged.
        // The pen: the reader's ONLY marking system —
        // yellow text highlighting (the freehand mode is
        // deleted, 1.2.38). Always present (1.2.50): it
        // used to exist only once the text index had
        // loaded, so on large books — whose extraction
        // takes a while — the highlighter silently did
        // not exist; the panel now explains the text
        // layer's state instead (see TextLayerState).
        IconButton(
            onClick = {
                showToolsPanel = false
                if (textHighlightMode) exitTextHighlightMode()
                else textHighlightMode = true
            },
            modifier = Modifier.size(40.dp)
        ) {
            Icon(Icons.Default.BorderColor, null, tint = if (textHighlightMode) GoldAccent else Color.White, modifier = Modifier.size(20.dp))
        }
        IconButton(
            onClick = {
                showToolsPanel = false
                if (!showSearch) exitTextHighlightMode()
                showSearch = !showSearch
            },
            modifier = Modifier.size(40.dp)
        ) {
            Icon(Icons.Default.Search, null, tint = if (showSearch) GoldAccent else Color.White, modifier = Modifier.size(20.dp))
        }
        // ONE overflow button for every secondary tool
        // (Premium chrome): bookmark, display mode,
        // recents, outline and fullscreen live in the
        // tools panel it toggles — never as permanent
        // top-bar icons.
        IconButton(
            onClick = { showToolsPanel = !showToolsPanel },
            modifier = Modifier.size(40.dp)
        ) {
            Icon(
                Icons.Default.MoreVert, null,
                tint = if (showToolsPanel) GoldAccent else Color.White,
                modifier = Modifier.size(20.dp)
            )
        }
}

@Composable
internal fun BoxScope.PdfToolsPanel(scope: PdfReaderScope) {
    with(scope) {
    // Secondary tools panel (Premium chrome): composed
    // ONLY while the overflow button has it open — a
    // floating card under the top bar that never pushes
    // the page. Every row calls the exact handler its
    // old top-bar icon called; state-feedback rows
    // (bookmark toggle, display cycle) keep the panel
    // open, navigation rows close it first.
    if (showToolsPanel) {
        Column(
            Modifier
                .align(Alignment.TopEnd)
                .padding(top = 52.dp, end = 8.dp)
                .width(248.dp)
                .background(
                    MaroonPrimary.copy(alpha = 0.97f),
                    RoundedCornerShape(14.dp)
                )
                .padding(vertical = 6.dp)
        ) {
            PdfToolsBookmarkToggleRow()
            PdfToolsBookmarksListRow()
            PdfToolsDisplayRow()
            PdfToolsRecentsRow()
            PdfToolsOutlineRow()
            // (1.2.75) Reading-layout rows: thumbnails, spread,
            // horizontal scroll, reflow, reading stats, print and
            // share of the current page.
            PdfToolsThumbnailsRow()
            PdfToolsSpreadRow()
            PdfToolsHorizontalRow()
            PdfToolsReflowRow()
            PdfToolsReadingStatsRow()
            PdfToolsPrintShareRows()
            PdfToolsFullscreenRow()
        }
    }
    }
}

@Composable
internal fun PdfReaderScope.PdfToolsBookmarkToggleRow() {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { toggleBookmark(currentPage) }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Default.Bookmark, null,
            tint = if (currentPage in bookmarks) GoldAccent else Color.White,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(10.dp))
        Text(
            if (currentPage in bookmarks) "إزالة إشارة هذه الصفحة"
            else "إشارة لهذه الصفحة",
            color = Color.White, fontSize = 13.sp
        )
    }
}

@Composable
internal fun PdfReaderScope.PdfToolsBookmarksListRow() {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable {
                showToolsPanel = false
                exitTextHighlightMode()
                showBookmarks = true
            }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Default.MenuBook, null, tint = Color.White,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(10.dp))
        Text("قائمة الفهارس", color = Color.White, fontSize = 13.sp)
    }
}

@Composable
internal fun PdfReaderScope.PdfToolsDisplayRow() {
    // The three display modes stay untouched —
    // this row is the old top-bar cycle button,
    // moved behind the overflow button.
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { cycleDisplayMode() }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            when (displayMode) {
                "WARM" -> Icons.Default.WbSunny
                "NIGHT" -> Icons.Default.DarkMode
                else -> Icons.Default.LightMode
            },
            null,
            tint = if (displayMode == "NORMAL") Color.White else GoldAccent,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(10.dp))
        Text(
            "وضع العرض: " + when (displayMode) {
                "WARM" -> "دافئ"
                "NIGHT" -> "ليلي"
                else -> "عادي"
            },
            color = Color.White, fontSize = 13.sp
        )
    }
}

@Composable
internal fun PdfReaderScope.PdfToolsRecentsRow() {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable {
                showToolsPanel = false
                exitTextHighlightMode()
                showRecents = true
            }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Default.History, null, tint = Color.White,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(10.dp))
        Text("آخر الكتيّبات المفتوحة", color = Color.White, fontSize = 13.sp)
    }
}

@Composable
internal fun PdfReaderScope.PdfToolsOutlineRow() {
    if (!textIndex?.outline.isNullOrEmpty()) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable {
                    showToolsPanel = false
                    exitTextHighlightMode()
                    showOutline = true
                }
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.List, null, tint = Color.White,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(10.dp))
            Text("فهرس الكتاب", color = Color.White, fontSize = 13.sp)
        }
    }
}

@Composable
internal fun PdfReaderScope.PdfToolsFullscreenRow() {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable {
                showToolsPanel = false
                exitTextHighlightMode()
                isFullscreen = true
                setSystemBarsVisible(false)
                showBars = false
            }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Default.Fullscreen, null, tint = Color.White,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(10.dp))
        Text("ملء الشاشة", color = Color.White, fontSize = 13.sp)
    }
}

// ── 1.2.75 tools-panel rows ──

@Composable
internal fun PdfReaderScope.PdfToolsThumbnailsRow() {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { showThumbnails = !showThumbnails }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Default.GridView, null,
            tint = if (showThumbnails) GoldAccent else Color.White,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(10.dp))
        Text(
            if (showThumbnails) "إخفاء المصغرات" else "مصغرات الصفحات",
            color = Color.White, fontSize = 13.sp
        )
    }
}

@Composable
internal fun PdfReaderScope.PdfToolsSpreadRow() {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable {
                // Spread and horizontal scroll are mutually
                // exclusive: one layout axis at a time.
                spreadMode = !spreadMode
                if (spreadMode) horizontalScroll = false
            }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Default.MenuBook, null,
            tint = if (spreadMode) GoldAccent else Color.White,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(10.dp))
        Text(
            if (spreadMode) "عرض الصفحتين ✓" else "عرض صفحتين جنباً إلى جنب",
            color = Color.White, fontSize = 13.sp
        )
    }
}

@Composable
internal fun PdfReaderScope.PdfToolsHorizontalRow() {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable {
                horizontalScroll = !horizontalScroll
                if (horizontalScroll) spreadMode = false
            }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Default.SwapHoriz, null,
            tint = if (horizontalScroll) GoldAccent else Color.White,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(10.dp))
        Text(
            if (horizontalScroll) "تمرير أفقي ✓" else "تمرير أفقي",
            color = Color.White, fontSize = 13.sp
        )
    }
}

@Composable
internal fun PdfReaderScope.PdfToolsReflowRow() {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable {
                if (!reflowMode) {
                    // Entering reflow: the flowing text starts at
                    // the page the student is on.
                    reflowPage = currentPage
                    reflowMode = true
                    showToolsPanel = false
                } else {
                    // Leaving reflow: the stack re-lands on the
                    // reflow page before the column composes again.
                    val target = reflowPage
                    reflowMode = false
                    showToolsPanel = false
                    scrollToPage(target, animate = false)
                }
            }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Default.FormatAlignJustify, null,
            tint = if (reflowMode) GoldAccent else Color.White,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(10.dp))
        Text(
            if (reflowMode) "عودة لعرض الصفحات" else "نص منساب (بدون تمرير أفقي)",
            color = Color.White, fontSize = 13.sp
        )
    }
}

/**
 * Reading stats (1.2.75, P2-4): today's pages and minutes plus
 * this book's progress — a display row, not a toggle. The numbers
 * come from ReadingStats (BookletData.kt), the same API the
 * library screen will read for the per-book progress bar.
 */
@Composable
internal fun PdfReaderScope.PdfToolsReadingStatsRow() {
    val stats = sy.medpro.watani.data.ReadingStats.today(context)
    val percent = sy.medpro.watani.data.ReadingStats.bookPercent(context, pdfFile.absolutePath)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Default.Schedule, null, tint = Color.White,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(10.dp))
        Text(
            "اليوم: ${stats.pages} صفحات • ${stats.minutes} دقيقة — تقدم الكتاب $percent%",
            color = Color.White, fontSize = 13.sp
        )
    }
}

/**
 * Print / share the current page (1.2.75, P2-7): two rows over
 * the page bitmap that is already on screen — no re-render.
 * Printing uses the framework PrintManager directly (no new
 * dependency: androidx.print is not in the app); sharing writes
 * the page PNG into the FileProvider share_images/ cache dir,
 * the same route the tip-share card uses.
 */
@Composable
internal fun PdfReaderScope.PdfToolsPrintShareRows() {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable {
                val bmp = bitmapCache[currentPage]
                if (bmp == null) {
                    android.widget.Toast.makeText(
                        context, "الصفحة لم تكتمل بعد — جرّب بعد لحظة",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                } else {
                    showToolsPanel = false
                    runCatching {
                        printPageBitmap(context, bmp, "صفحة ${currentPage + 1} — $title")
                    }
                }
            }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Default.Print, null, tint = Color.White,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(10.dp))
        Text("طباعة هذه الصفحة", color = Color.White, fontSize = 13.sp)
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clickable {
                val bmp = bitmapCache[currentPage]
                if (bmp == null) {
                    android.widget.Toast.makeText(
                        context, "الصفحة لم تكتمل بعد — جرّب بعد لحظة",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                } else {
                    showToolsPanel = false
                    runCatching {
                        sharePageBitmap(context, bmp, currentPage + 1)
                    }
                }
            }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Default.Share, null, tint = Color.White,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(10.dp))
        Text("مشاركة هذه الصفحة كصورة", color = Color.White, fontSize = 13.sp)
    }
}

/**
 * Framework-only printing (no androidx.print dependency): one
 * photo page with the bitmap fitted and centred. A failed write
 * reports back through the adapter callback; the print UI itself
 * is the system's.
 */
private fun printPageBitmap(context: android.content.Context, bitmap: android.graphics.Bitmap, jobName: String) {
    val printManager =
        context.getSystemService(android.content.Context.PRINT_SERVICE) as? android.print.PrintManager
            ?: return
    var attributes: android.print.PrintAttributes? = null
    val adapter = object : android.print.PrintDocumentAdapter() {
        override fun onLayout(
            oldAttributes: android.print.PrintAttributes?,
            newAttributes: android.print.PrintAttributes?,
            cancellationSignal: android.os.CancellationSignal?,
            callback: android.print.PrintDocumentAdapter.LayoutResultCallback?,
            extras: android.os.Bundle?
        ) {
            attributes = newAttributes
            callback?.onLayoutFinished(
                android.print.PrintDocumentInfo.Builder(jobName)
                    .setContentType(android.print.PrintDocumentInfo.CONTENT_TYPE_PHOTO)
                    .setPageCount(1)
                    .build(),
                newAttributes != null
            )
        }

        override fun onWrite(
            pages: Array<out android.print.PageRange>,
            destination: android.os.ParcelFileDescriptor,
            cancellationSignal: android.os.CancellationSignal?,
            callback: android.print.PrintDocumentAdapter.WriteResultCallback?
        ) {
            val attrs = attributes
            if (attrs == null) {
                callback?.onWriteFailed(null)
                return
            }
            val pdf = android.graphics.pdf.PrintedPdfDocument(context, attrs)
            try {
                val page = pdf.startPage(1)
                val canvas = page.canvas
                val pageW = canvas.width.toFloat()
                val pageH = canvas.height.toFloat()
                val scale = minOf(pageW / bitmap.width, pageH / bitmap.height)
                val w = bitmap.width * scale
                val h = bitmap.height * scale
                canvas.drawBitmap(
                    bitmap, null,
                    android.graphics.RectF(
                        (pageW - w) / 2f, (pageH - h) / 2f,
                        (pageW + w) / 2f, (pageH + h) / 2f
                    ),
                    null
                )
                pdf.finishPage(page)
                pdf.writeTo(java.io.FileOutputStream(destination.fileDescriptor))
                callback?.onWriteFinished(arrayOf(android.print.PageRange.ALL_PAGES))
            } catch (_: Exception) {
                callback?.onWriteFailed(null)
            } finally {
                pdf.close()
            }
        }
    }
    printManager.print(jobName, adapter, null)
}

/** Shares one page bitmap as a PNG through the FileProvider
 * share_images/ cache dir (same route as the tip-share card). */
private fun sharePageBitmap(context: android.content.Context, bitmap: android.graphics.Bitmap, pageNumber: Int) {
    val dir = java.io.File(context.cacheDir, "share_images").apply { mkdirs() }
    val file = java.io.File(dir, "page_$pageNumber.png")
    java.io.FileOutputStream(file).use {
        bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
    }
    val uri = androidx.core.content.FileProvider.getUriForFile(
        context, "${context.packageName}.fileprovider", file
    )
    val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(android.content.Intent.EXTRA_STREAM, uri)
        addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(
        android.content.Intent.createChooser(intent, "مشاركة الصفحة").apply {
            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    )
}
