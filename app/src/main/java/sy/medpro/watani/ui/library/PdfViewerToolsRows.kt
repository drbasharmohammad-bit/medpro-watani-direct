package sy.medpro.watani.ui.library

// Tools-panel rows, split out of PdfViewerChrome.kt (1.2.75):
// the first eight PdfTools* rows live here so the chrome file
// stays under detekt's TooManyFunctions cap. Same package, same
// behaviour - only the file changed.

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.theme.GoldAccent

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
        Text(sy.medpro.watani.data.tr(if (currentPage in bookmarks) "إزالة إشارة هذه الصفحة"
            else "إشارة لهذه الصفحة"),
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
        Text(sy.medpro.watani.data.tr("قائمة الفهارس"), color = Color.White, fontSize = 13.sp)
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
        Text(sy.medpro.watani.data.tr("وضع العرض: " + when (displayMode) {
                "WARM" -> "دافئ"
                "NIGHT" -> "ليلي"
                else -> "عادي"
            }),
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
        Text(sy.medpro.watani.data.tr("آخر الكتيّبات المفتوحة"), color = Color.White, fontSize = 13.sp)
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
            Text(sy.medpro.watani.data.tr("فهرس الكتاب"), color = Color.White, fontSize = 13.sp)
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
        Text(sy.medpro.watani.data.tr("ملء الشاشة"), color = Color.White, fontSize = 13.sp)
    }
}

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
        Text(sy.medpro.watani.data.tr(if (showThumbnails) "إخفاء المصغرات" else "مصغرات الصفحات"),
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
        Text(sy.medpro.watani.data.tr(if (spreadMode) "عرض الصفحتين ✓" else "عرض صفحتين جنباً إلى جنب"),
            color = Color.White, fontSize = 13.sp
        )
    }
}
