package sy.medpro.watani.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.LibraryItem
import sy.medpro.watani.data.LibrarySubject
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import sy.medpro.watani.ui.icons.LibrarySubjectIcon
import sy.medpro.watani.ui.icons.librarySubjectIconRes
import sy.medpro.watani.ui.theme.NotoKufiFontFamily
import sy.medpro.watani.ui.theme.NotoSansArabicFontFamily

// Wave 5 cluster 5 batch 5.2: SubjectsGridScreen's header,
// search results, summary card and subject grid, split out of
// LibraryScreen.kt (same package) — verbatim moves; behaviour
// unchanged.

@Composable
internal fun SubjectsGridHeader(onBackToEntries: () -> Unit, onToggleSearch: () -> Unit) {
    // Header (design .apphead): back-to-entries iconbtn (the one
    // documented deviation — the tab needs a way back to the
    // section entries), the app logo, titles, search iconbtn.
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.padding(top = 4.dp)
    ) {
        LibIconButton(
            Icons.AutoMirrored.Filled.ArrowBack, "رجوع إلى المداخل",
            onClick = onBackToEntries
        )
        LibAppLogo()
        Column(modifier = Modifier.weight(1f)) {
            Text(
                "المكتبة",
                fontFamily = NotoKufiFontFamily, fontWeight = FontWeight.Bold,
                fontSize = 21.sp, color = libHeading(), lineHeight = 28.sp
            )
            Text(
                "فيديوهات المواد وكتيّباتها في مكان واحد",
                fontFamily = NotoSansArabicFontFamily,
                fontSize = 12.5.sp, color = libMuted()
            )
        }
        LibIconButton(
            Icons.Default.Search, "بحث",
            onClick = onToggleSearch
        )
    }
}

@Composable
internal fun SubjectsSearchResultRow(subject: LibrarySubject, video: LibraryItem, onClick: () -> Unit) {
    LibCard(radius = 20.dp, onClick = onClick) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(libPlayTint()),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.PlayArrow, contentDescription = null,
                    tint = libAccentText(), modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    video.title ?: "بدون عنوان",
                    fontFamily = NotoSansArabicFontFamily, fontWeight = FontWeight.Bold,
                    fontSize = 15.sp, color = libInk(), lineHeight = 21.sp
                )
                Text(
                    subject.name ?: "",
                    fontFamily = NotoSansArabicFontFamily,
                    fontSize = 12.sp, color = libMuted(),
                    modifier = Modifier.padding(top = 3.dp)
                )
            }
        }
    }
}

internal fun LazyListScope.subjectsSearchItems(
    results: List<Pair<LibrarySubject, LibraryItem>>,
    onOpenSubject: (String) -> Unit
) {
    if (results.isEmpty()) {
        item {
            Text(
                "لا فيديوهات مطابقة لبحثك",
                fontFamily = NotoSansArabicFontFamily,
                fontSize = 13.sp, color = libMuted(),
                modifier = Modifier.padding(vertical = 24.dp)
            )
        }
    } else {
        items(results) { (subject, video) ->
            SubjectsSearchResultRow(
                subject = subject,
                video = video,
                onClick = { onOpenSubject(subject.routeKey()) }
            )
        }
    }
}

// Summary card: maroon gradient, counts computed from the
// envelope (subjects with videos / total videos / distinct
// booklet paths).
internal fun LazyListScope.subjectsSummaryItem(
    subjectsCount: Int,
    totalVideos: Int,
    totalBooklets: Int
) {
    item {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(10.dp, RoundedCornerShape(24.dp), clip = false)
                .clip(RoundedCornerShape(24.dp))
                .background(LibColors.MaroonBrush)
        ) {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 15.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SummaryStat(subjectsCount.toString(), "مادة", Modifier.weight(1f))
                    Box(
                        Modifier
                            .width(1.dp).height(38.dp)
                            .background(Color.White.copy(alpha = 0.18f))
                    )
                    SummaryStat(totalVideos.toString(), "فيديو", Modifier.weight(1f))
                    Box(
                        Modifier
                            .width(1.dp).height(38.dp)
                            .background(Color.White.copy(alpha = 0.18f))
                    )
                    SummaryStat(totalBooklets.toString(), "كتيّبًا", Modifier.weight(1f))
                }
                Text(
                    "لكل فيديو كتيّب قسمه من كتاب المادة — تجده تحت الفيديو نفسه",
                    fontFamily = NotoSansArabicFontFamily,
                    fontSize = 12.5.sp, color = Color.White.copy(alpha = 0.82f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp)
                )
            }
        }
    }
}

internal fun LazyListScope.subjectsSectionTitleItem() {
    item {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Text(
                "المواد",
                fontFamily = NotoKufiFontFamily, fontWeight = FontWeight.Bold,
                fontSize = 16.5.sp, color = libHeading()
            )
            Text(
                "مرتّبة حسب المنهج",
                fontFamily = NotoSansArabicFontFamily,
                fontSize = 12.sp, color = libMuted()
            )
        }
    }
}

internal fun LazyListScope.subjectsGridItems(
    subjects: List<LibrarySubject>,
    subjectColumns: Int,
    viewModel: LibraryViewModel,
    onOpenSubject: (String) -> Unit
) {
    items(subjects.chunked(subjectColumns)) { pair ->
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            pair.forEach { subject ->
                SubjectGridCard(
                    subject = subject,
                    viewModel = viewModel,
                    modifier = Modifier.weight(1f),
                    onClick = { onOpenSubject(subject.routeKey()) }
                )
            }
            repeat(subjectColumns - pair.size) {
                Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
internal fun SubjectGridCard(
    subject: LibrarySubject,
    viewModel: LibraryViewModel,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val videos = subject.videos.orEmpty()
    val bookletCount = videos.bookletPaths().size
    val fraction = viewModel.subjectWatchFraction(videos)
    LibCard(modifier = modifier, radius = 20.dp, onClick = onClick) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            SubjectGridCardHeader(subject = subject)
            SubjectGridCardMeta(videosCount = videos.size, bookletCount = bookletCount, fraction = fraction)
        }
    }
}

@Composable
internal fun SubjectGridCardHeader(subject: LibrarySubject) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // The design's letter mark, replaced by the subject's
        // own icon (spec 1.2.37) inside the same 42dp gold
        // tile; a subject with no icon mapping keeps the
        // design's letter.
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(libGoldTint()),
            contentAlignment = Alignment.Center
        ) {
            if (librarySubjectIconRes(subject.id, subject.name) != null) {
                LibrarySubjectIcon(subject.id, subject.name, Modifier.size(30.dp))
            } else {
                Text(
                    subject.name?.trim()?.firstOrNull()?.toString() ?: "؟",
                    fontFamily = NotoKufiFontFamily, fontWeight = FontWeight.Bold,
                    fontSize = 17.sp, color = libAccentText()
                )
            }
        }
        Text(
            subject.name ?: "موضوع",
            fontFamily = NotoKufiFontFamily, fontWeight = FontWeight.Bold,
            fontSize = 15.sp, color = libInk(), lineHeight = 20.sp,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
internal fun SubjectGridCardMeta(videosCount: Int, bookletCount: Int, fraction: Float) {
    val metaAccent = libAccentText()
    val metaText = buildAnnotatedString {
        withStyle(SpanStyle(color = metaAccent, fontWeight = FontWeight.Bold)) {
            append(videosCount.toString())
        }
        append(" فيديو")
        append("  ·  ")
        if (bookletCount > 0) {
            withStyle(SpanStyle(color = metaAccent, fontWeight = FontWeight.Bold)) {
                append(bookletCount.toString())
            }
            append(" ")
            append(libBookletCountWord(bookletCount))
        } else {
            append("بلا كتيّبات")
        }
    }
    Text(
        metaText,
        fontFamily = NotoSansArabicFontFamily,
        fontSize = 12.sp, color = libMuted(),
        modifier = Modifier.padding(top = 8.dp)
    )
    LibGoldBar(fraction, modifier = Modifier.padding(top = 8.dp))
    Text(
        if (fraction <= 0f) "لم تبدأ بعد" else "تقدّم المشاهدة",
        fontFamily = NotoSansArabicFontFamily,
        fontSize = 10.5.sp, color = libBarLabel(),
        modifier = Modifier.padding(top = 4.dp)
    )
}

internal class SubjectsGridSearchState(
    val searchOpen: Boolean,
    val query: String,
    val searching: Boolean,
    val results: List<Pair<LibrarySubject, LibraryItem>>
)

internal class SubjectsGridData(
    val search: SubjectsGridSearchState,
    val totalVideos: Int,
    val totalBooklets: Int,
    val subjectColumns: Int
) {
    val searchOpen: Boolean get() = search.searchOpen
    val query: String get() = search.query
    val searching: Boolean get() = search.searching
    val results: List<Pair<LibrarySubject, LibraryItem>> get() = search.results
}

internal class SubjectsGridCallbacks(
    val onBackToEntries: () -> Unit,
    val onOpenSubject: (String) -> Unit,
    val onQueryChange: (String) -> Unit,
    val onToggleSearch: () -> Unit
)

@Composable
internal fun SubjectsGridList(
    subjects: List<LibrarySubject>,
    viewModel: LibraryViewModel,
    data: SubjectsGridData,
    callbacks: SubjectsGridCallbacks
) {
    LazyColumn(
        Modifier.fillMaxSize().background(libScreenBackground()),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SubjectsGridHeader(
                onBackToEntries = callbacks.onBackToEntries,
                onToggleSearch = callbacks.onToggleSearch
            )
        }
        if (data.searchOpen) {
            item {
                LibrarySearchField(
                    query = data.query,
                    onQueryChange = callbacks.onQueryChange,
                    placeholder = "ابحث باسم الفيديو في كل المواد…"
                )
            }
        }
        if (data.searching) {
            subjectsSearchItems(data.results, callbacks.onOpenSubject)
        } else {
            subjectsSummaryItem(
                subjectsCount = subjects.size,
                totalVideos = data.totalVideos,
                totalBooklets = data.totalBooklets
            )
            subjectsSectionTitleItem()
            subjectsGridItems(subjects, data.subjectColumns, viewModel, callbacks.onOpenSubject)
            item { Spacer(Modifier.height(4.dp)) }
        }
    }
}
