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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BorderColor
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.FormatAlignJustify
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapHoriz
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
            .statusBarsPadding()
            .height(48.dp)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = Color.White, modifier = Modifier.size(20.dp))
        }
        Text(sy.medpro.watani.data.tr(title), maxLines = 1, color = Color.White, fontSize = 13.5.sp,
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
                .statusBarsPadding()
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
            // horizontal scroll, reflow and reading stats.
            // (1.2.76) Print / share of the current page were
            // removed entirely by the owner's order — no row,
            // no code path.
            PdfToolsThumbnailsRow()
            PdfToolsSpreadRow()
            PdfToolsHorizontalRow()
            PdfToolsReflowRow()
            PdfToolsReadingStatsRow()
            PdfToolsFullscreenRow()
        }
    }
    }
}

// ── 1.2.75 tools-panel rows ──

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
        Text(sy.medpro.watani.data.tr(if (horizontalScroll) "تمرير أفقي ✓" else "تمرير أفقي"),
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
        Text(sy.medpro.watani.data.tr(if (reflowMode) "عودة لعرض الصفحات" else "نص منساب (بدون تمرير أفقي)"),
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
        Text(sy.medpro.watani.data.tr("اليوم: ${stats.pages} صفحات • ${stats.minutes} دقيقة — تقدم الكتاب $percent%"),
            color = Color.White, fontSize = 13.sp
        )
    }
}
