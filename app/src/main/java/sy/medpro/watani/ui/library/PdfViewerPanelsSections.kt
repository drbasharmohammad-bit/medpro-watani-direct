package sy.medpro.watani.ui.library

// Panel sections, split out of PdfViewerPanels.kt (1.2.75): the
// named-bookmarks section and the search results live here so the
// panels file stays under detekt's TooManyFunctions cap. Same
// package, same behaviour - only the file changed.

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.theme.GoldAccent

/** The named-bookmarks section of the bookmarks panel (1.2.75,
 * P2-5): the organized layer above the quick page-number
 * bookmarks, grouped by folder with their colour dot, plus the
 * button that adds a named bookmark for this page. */
@Composable
internal fun PdfReaderScope.PdfNamedBookmarksSection() {
    // (1.2.75, P2-5) Named bookmarks, grouped by folder
    // with their colour dot: the organized layer above
    // the quick page-number bookmarks.
    Text(sy.medpro.watani.data.tr("إشارات مسماة"),
        color = Color.White, fontWeight = FontWeight.Bold,
        fontSize = 13.sp
    )
    if (namedBookmarks.isEmpty()) {
        Text(sy.medpro.watani.data.tr("لا توجد إشارات مسماة بعد — أضف واحدة لهذه الصفحة"),
            color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp
        )
    } else {
        PdfNamedBookmarksList()
    }
    Button(
        onClick = {
            showBookmarks = false
            showNamedBookmarkDialog = true
        },
        colors = ButtonDefaults.buttonColors(containerColor = GoldAccent),
        modifier = Modifier.fillMaxWidth().height(36.dp)
    ) {
        Text(sy.medpro.watani.data.tr("إضافة إشارة مسماة لهذه الصفحة"), color = Color.Black, fontSize = 12.sp)
    }
}

/** The grouped named-bookmarks list (split out of
 * [PdfNamedBookmarksSection], 1.2.75 detekt cure, so the
 * section itself stays under the long-method cap):
 * one folder header per group, then its bookmarks. */
@Composable
internal fun PdfReaderScope.PdfNamedBookmarksList() {
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.heightIn(max = 220.dp)
    ) {
        for ((folder, items) in namedBookmarks.groupBy { it.folderOrDefault }) {
            namedBookmarkFolderEntries(this@PdfNamedBookmarksList, folder, items)
        }
    }
}

/** One folder's entries in the grouped named-bookmarks
 * list (split out of [PdfNamedBookmarksList], 1.2.75
 * detekt cure, so the list itself stays shallow): the
 * folder header plus the folder's bookmark rows. */
internal fun LazyListScope.namedBookmarkFolderEntries(
    scope: PdfReaderScope,
    folder: String,
    items: List<NamedBookmarkDto>
) {
    item(key = "folder:$folder") {
        Text(
            folder,
            color = GoldAccent, fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
    }
    items(items, key = { "nb:${it.page}:${it.title}" }) { nb ->
        scope.PdfNamedBookmarkRow(nb)
    }
}

/** One named-bookmark row (split out of
 * [PdfNamedBookmarksSection], 1.2.75 detekt cure): the
 * colour dot, the title and page, and the delete button.
 * Tapping the row jumps to the page and closes the panel. */
@Composable
internal fun PdfReaderScope.PdfNamedBookmarkRow(nb: NamedBookmarkDto) {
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
            Text(sy.medpro.watani.data.tr(nb.title), color = Color.White, fontSize = 13.sp)
            Text(sy.medpro.watani.data.tr("صفحة ${nb.page + 1}"),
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

/** The search results: the current hit's row plus its context
 * snippet — the student sees WHY this result matched,
 * including a match that runs across a page break, before
 * jumping to it (1.2.75, P1-6). */
@Composable
internal fun PdfReaderScope.PdfSearchResults() {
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
        Text(sy.medpro.watani.data.tr("صفحة ${hit.page + 1}" +
                (if (hit.crossesPages) " ← تمتد للصفحة ${hit.endPage + 1}" else "") +
                ": $snippet"),
            color = Color.White.copy(alpha = 0.85f),
            fontSize = 11.sp
        )
    }
}


/** The search panel's status area: the text-layer progress
 * line, the scanned-book notice, the no-text-layer note, the
 * results list, and the current hit's snippet. */
@Composable
internal fun PdfSearchStatus(scope: PdfReaderScope) {
    with(scope) {
        // (1.2.75, P1-4) While the text layer is still being
        // extracted page by page, the panel says how far it
        // got — search and highlight arrive gradually
        // instead of after one long whole-book wait.
        if (textLayerState == TextLayerState.LOADING && textExtractTotal > 0) {
            Text(sy.medpro.watani.data.tr("جارٍ تجهيز نص الكتاب… $textExtractDone من $textExtractTotal صفحة"),
                color = Color.White.copy(alpha = 0.7f),
                fontSize = 11.sp
            )
        }
        // (1.2.75, P1-5) A scanned book has no text layer at
        // all: the panel says so plainly instead of letting
        // the empty search box look broken.
        if (textLayerState == TextLayerState.UNAVAILABLE) {
            Text(sy.medpro.watani.data.tr("هذا الكتاب ممسوح ضوئياً — البحث والتظليل غير متاحين"),
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 11.sp
            )
        } else if (textIndex == null) {
            Text(sy.medpro.watani.data.tr("البحث في النصوص يدعم ملفات PDF بطبقة نصية محفوظة."),
                color = Color.White.copy(alpha = 0.7f),
                fontSize = 10.sp
            )
        } else if (searchQuery.isNotBlank()) {
            PdfSearchResults()
        }
    }
}
