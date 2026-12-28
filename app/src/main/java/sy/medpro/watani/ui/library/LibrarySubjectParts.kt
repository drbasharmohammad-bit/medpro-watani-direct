package sy.medpro.watani.ui.library

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.BookletDlState
import sy.medpro.watani.data.BookletDownloadManager
import sy.medpro.watani.data.BookletMeta
import sy.medpro.watani.data.LibraryItem
import sy.medpro.watani.data.LibrarySubject
import sy.medpro.watani.ui.CenteredContent
import sy.medpro.watani.ui.WidthBreakpoints
import sy.medpro.watani.ui.isExpandedWidth
import sy.medpro.watani.ui.theme.NotoKufiFontFamily
import sy.medpro.watani.ui.theme.NotoSansArabicFontFamily

// Wave 5 cluster 5 batch 5.2: SubjectVideosScreen's filter chip,
// group label, header, filter row and its two video groups,
// split out of LibraryScreen.kt (same package). The screen's
// nine parameters are grouped per plan §3.1 (P): the four value
// parameters travel in SubjectVideosState. Verbatim moves;
// behaviour unchanged.

internal class SubjectVideosState(
    val subject: LibrarySubject,
    val downloadingIds: Set<String>,
    val downloadingProgress: Map<String, Float>,
    val downloadErrors: Map<String, String>
)

internal class SubjectDownloadMaps(
    val downloadingIds: Set<String>,
    val downloadingProgress: Map<String, Float>,
    val downloadErrors: Map<String, String>
)

internal class SubjectBookletMaps(
    val bookletMetas: Map<String, BookletMeta?>,
    val bookletStates: Map<String, BookletDlState>,
    val readingFractions: Map<String, Float>
)

internal class SubjectVideosRowState(
    val viewModel: LibraryViewModel,
    val downloads: SubjectDownloadMaps,
    val booklets: SubjectBookletMaps,
    val context: Context,
    val subjectName: String?
) {
    val downloadingIds: Set<String> get() = downloads.downloadingIds
    val downloadingProgress: Map<String, Float> get() = downloads.downloadingProgress
    val downloadErrors: Map<String, String> get() = downloads.downloadErrors
    val bookletMetas: Map<String, BookletMeta?> get() = booklets.bookletMetas
    val bookletStates: Map<String, BookletDlState> get() = booklets.bookletStates
    val readingFractions: Map<String, Float> get() = booklets.readingFractions
}

internal class SubjectVideosCallbacks(
    val onOpenReader: (LibraryItem, java.io.File?, String?) -> Unit,
    val onOpenError: (String) -> Unit,
    val onBookletClick: (BookletSheetRequest) -> Unit,
    val onBack: () -> Unit
)

@Composable
internal fun LibFilterChip(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .then(
                if (selected) Modifier
                else Modifier.shadow(4.dp, RoundedCornerShape(999.dp), clip = false)
            )
            .clip(RoundedCornerShape(999.dp))
            .background(if (selected) LibColors.Maroon else libSurface())
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 7.dp)
    ) {
        Text(sy.medpro.watani.data.tr(text),
            maxLines = 1,
            fontFamily = NotoSansArabicFontFamily, fontWeight = FontWeight.Bold,
            fontSize = 12.5.sp,
            color = if (selected) Color.White else libMuted()
        )
    }
}

/** Group divider label of the subject page (.grouplbl). */
@Composable
internal fun LibraryGroupLabel(text: String, countText: String? = null) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(sy.medpro.watani.data.tr(text),
            fontFamily = NotoSansArabicFontFamily, fontWeight = FontWeight.Bold,
            fontSize = 12.5.sp, color = libGoldText()
        )
        Box(
            Modifier
                .weight(1f).height(1.dp)
                .background(libLine())
        )
        if (countText != null) {
            Text(sy.medpro.watani.data.tr(countText),
                fontFamily = NotoSansArabicFontFamily,
                fontSize = 11.5.sp, color = libMuted()
            )
        }
    }
}

@Composable
internal fun SubjectVideosHeader(
    subject: LibrarySubject,
    videosCount: Int,
    bookletCount: Int,
    onBack: () -> Unit,
    onToggleSearch: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.padding(top = 4.dp)
    ) {
        LibIconButton(
            Icons.AutoMirrored.Filled.ArrowBack, "رجوع إلى المواد",
            onClick = onBack
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                subject.name ?: "موضوع",
                fontFamily = NotoKufiFontFamily, fontWeight = FontWeight.Bold,
                fontSize = 21.sp, color = libHeading(), lineHeight = 31.sp
            )
            Text(sy.medpro.watani.data.tr(if (bookletCount > 0) {
                    "$videosCount فيديو · $bookletCount ${libBookletCountWord(bookletCount)} من كتاب ${subject.name ?: ""}"
                } else {
                    "$videosCount فيديو"
                }),
                fontFamily = NotoSansArabicFontFamily,
                fontSize = 12.5.sp, color = libMuted()
            )
        }
        LibIconButton(
            Icons.Default.Search, "بحث في المادة",
            onClick = onToggleSearch
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SubjectFilterRow(filter: SubjectFilter, bookletCount: Int, onFilterChange: (SubjectFilter) -> Unit) {
    // 1.2.87: FlowRow — شرائح التصفية تلتف بدل الانضغاط.
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        LibFilterChip("الكل", filter == SubjectFilter.ALL) { onFilterChange(SubjectFilter.ALL) }
        LibFilterChip("المحمّلة فقط", filter == SubjectFilter.DOWNLOADED) { onFilterChange(SubjectFilter.DOWNLOADED) }
        if (bookletCount > 0) {
            LibFilterChip("لها كتيّب", filter == SubjectFilter.WITH_BOOKLET) { onFilterChange(SubjectFilter.WITH_BOOKLET) }
        }
    }
}

internal class SubjectVideoGroups(
    val linked: List<IndexedValue<LibraryItem>>,
    val unlinked: List<IndexedValue<LibraryItem>>
) {
    val isEmpty: Boolean get() = linked.isEmpty() && unlinked.isEmpty()
}

// The subject page's filtering + chapter grouping: linked videos
// first, ordered by book chapter then by their original library
// order; unlinked videos after, in their original order (the
// 1.2.17 topic grouping is superseded by this chapter grouping
// per the approved design). Verbatim from SubjectVideosScreen.
internal fun subjectVideoGroups(
    videos: List<LibraryItem>,
    filter: SubjectFilter,
    trimmedQuery: String,
    viewModel: LibraryViewModel,
    chapters: Map<String, Int?>
): SubjectVideoGroups {
    val filteredIndexed = videos.withIndex().filter { (_, item) ->
        val byFilter = when (filter) {
            SubjectFilter.ALL -> true
            SubjectFilter.DOWNLOADED -> viewModel.isItemDownloaded(item)
            SubjectFilter.WITH_BOOKLET -> !item.booklet.isNullOrBlank()
        }
        val byQuery = trimmedQuery.isEmpty() ||
            item.title?.contains(trimmedQuery, ignoreCase = true) == true
        byFilter && byQuery
    }
    val linked = filteredIndexed
        .filter { !it.value.booklet.isNullOrBlank() }
        .sortedWith(
            compareBy<IndexedValue<LibraryItem>> {
                chapters[it.value.id ?: ""] ?: Int.MAX_VALUE
            }.thenBy { it.index }
        )
    val unlinked = filteredIndexed.filter { it.value.booklet.isNullOrBlank() }
    return SubjectVideoGroups(linked, unlinked)
}

internal fun LazyListScope.subjectLinkedGroupItems(
    linked: List<IndexedValue<LibraryItem>>,
    rowState: SubjectVideosRowState,
    callbacks: SubjectVideosCallbacks,
    expandedWidth: Boolean
) {
    if (linked.isNotEmpty()) {
        item { LibraryGroupLabel("بترتيب فصول الكتاب") }
        subjectVideoRowItems(linked, rowState, callbacks, linked = true, expandedWidth = expandedWidth)
    }
}

internal fun LazyListScope.subjectUnlinkedGroupItems(
    unlinked: List<IndexedValue<LibraryItem>>,
    rowState: SubjectVideosRowState,
    callbacks: SubjectVideosCallbacks,
    expandedWidth: Boolean
) {
    if (unlinked.isNotEmpty()) {
        item {
            LibraryGroupLabel(
                "فيديوهات تأسيسية",
                countText = "بلا كتيّب مقابل في الكتاب"
            )
        }
        subjectVideoRowItems(unlinked, rowState, callbacks, linked = false, expandedWidth = expandedWidth)
    }
}

/** One video row of the subject page, extracted so the tablet grid
 * can lay rows out two per row without duplicating the row body. */
@Composable
private fun SubjectVideoRowCard(
    indexed: IndexedValue<LibraryItem>,
    rowState: SubjectVideosRowState,
    callbacks: SubjectVideosCallbacks,
    linked: Boolean
) {
    val item = indexed.value
    val path = if (linked) item.booklet?.takeIf { it.isNotBlank() } else null
    LibraryVideoRow(
        state = LibraryVideoRowState(
            item = item,
            downloadingIds = rowState.downloadingIds,
            downloadProgress = rowState.downloadingProgress[item.id ?: item.fileUrl ?: ""],
            downloadError = rowState.downloadErrors[item.id ?: item.fileUrl ?: ""],
            booklet = LibraryVideoRowBookletState(
                bookletMeta = path?.let { rowState.bookletMetas[it] },
                bookletDlState = path?.let { rowState.bookletStates[it] },
                bookletDownloaded = path != null &&
                    (rowState.bookletStates[path] is BookletDlState.Downloaded ||
                        BookletDownloadManager.isDownloaded(rowState.context, path)),
                bookletReadingFraction = path?.let { rowState.readingFractions[it] } ?: 0f
            )
        ),
        viewModel = rowState.viewModel,
        onOpenReader = { file, url -> callbacks.onOpenReader(item, file, url) },
        onOpenError = callbacks.onOpenError,
        onBookletClick = {
            if (path != null) {
                callbacks.onBookletClick(BookletSheetRequest(item, rowState.subjectName, path))
            }
        }
    )
}

/**
 * Tablet 1.2.75: the subject's video rows pair up two per row at
 * ≥840 dp (chunked rows); one per row on narrower windows. A full
 * embedded list+player split is out of scope here — tapping a row
 * still opens the player screen.
 */
private fun LazyListScope.subjectVideoRowItems(
    rows: List<IndexedValue<LibraryItem>>,
    rowState: SubjectVideosRowState,
    callbacks: SubjectVideosCallbacks,
    linked: Boolean,
    expandedWidth: Boolean
) {
    if (expandedWidth) {
        val chunks = rows.chunked(2)
        items(chunks, key = { it.first().value.id ?: it.first().value.fileUrl ?: "" }) { chunk ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(11.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                chunk.forEach { indexed ->
                    Box(modifier = Modifier.weight(1f)) {
                        SubjectVideoRowCard(indexed, rowState, callbacks, linked)
                    }
                }
                if (chunk.size == 1) Spacer(modifier = Modifier.weight(1f))
            }
        }
    } else {
        items(rows, key = { it.value.id ?: it.value.fileUrl ?: "" }) { indexed ->
            SubjectVideoRowCard(indexed, rowState, callbacks, linked)
        }
    }
}

internal class SubjectVideosUiState {
    var filter by mutableStateOf(SubjectFilter.ALL)
    var searchOpen by mutableStateOf(false)
    var query by mutableStateOf("")
}

@Composable
internal fun SubjectVideosList(
    ui: SubjectVideosUiState,
    subject: LibrarySubject,
    groups: SubjectVideoGroups,
    rowState: SubjectVideosRowState,
    callbacks: SubjectVideosCallbacks
) {
    val videos = subject.videos.orEmpty()
    val bookletCount = videos.bookletPaths().size
    // Tablet 1.2.75: hoisted — LazyColumn's scope is not @Composable.
    val expandedWidth = isExpandedWidth()
    // Tablet 1.2.75: the subject page is centred under CONTENT_MAX;
    // the video rows pair up at ≥840 dp (see the group items).
    CenteredContent(maxWidth = WidthBreakpoints.CONTENT_MAX) {
    LazyColumn(
        Modifier.fillMaxSize().background(libScreenBackground()),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        item {
            SubjectVideosHeader(
                subject = subject,
                videosCount = videos.size,
                bookletCount = bookletCount,
                onBack = callbacks.onBack,
                onToggleSearch = {
                    ui.searchOpen = !ui.searchOpen
                    if (!ui.searchOpen) ui.query = ""
                }
            )
        }
        if (ui.searchOpen) {
            item {
                LibrarySearchField(
                    query = ui.query,
                    onQueryChange = { ui.query = it },
                    placeholder = sy.medpro.watani.data.tr("ابحث باسم الفيديو في هذه المادة…")
                )
            }
        }
        item {
            SubjectFilterRow(filter = ui.filter, bookletCount = bookletCount) { ui.filter = it }
        }
        if (groups.isEmpty) {
            item {
                Text(sy.medpro.watani.data.tr("لا فيديوهات مطابقة"),
                    fontFamily = NotoSansArabicFontFamily,
                    fontSize = 13.sp, color = libMuted(),
                    modifier = Modifier.padding(vertical = 24.dp)
                )
            }
        }
        subjectLinkedGroupItems(groups.linked, rowState, callbacks, expandedWidth)
        subjectUnlinkedGroupItems(groups.unlinked, rowState, callbacks, expandedWidth)
        item { Spacer(Modifier.height(4.dp)) }
    }
    }
}
