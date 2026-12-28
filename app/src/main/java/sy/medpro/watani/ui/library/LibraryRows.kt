package sy.medpro.watani.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import sy.medpro.watani.data.BookletDlState
import sy.medpro.watani.data.downloadPercent
import sy.medpro.watani.data.BookletMeta
import sy.medpro.watani.data.LibraryItem
import sy.medpro.watani.ui.theme.NotoSansArabicFontFamily

// Wave 5 cluster 5 batch 5.2: LibraryVideoRow and SubjectGridCard
// split out of LibraryScreen.kt per plan §3.2 (same package).
// LibraryVideoRow's thirteen parameters are grouped per plan
// §3.1 (P): the eight value parameters travel in
// LibraryVideoRowState. The row's play button, texts, action
// block and booklet strip are child composables here — verbatim
// moves; behaviour unchanged.

internal class LibraryVideoRowBookletState(
    val bookletMeta: BookletMeta?,
    val bookletDlState: BookletDlState?,
    val bookletDownloaded: Boolean,
    val bookletReadingFraction: Float
)

internal class LibraryVideoRowState(
    val item: LibraryItem,
    val downloadingIds: Set<String>,
    val downloadProgress: Float?,
    val downloadError: String?,
    val booklet: LibraryVideoRowBookletState
) {
    val bookletMeta: BookletMeta? get() = booklet.bookletMeta
    val bookletDlState: BookletDlState? get() = booklet.bookletDlState
    val bookletDownloaded: Boolean get() = booklet.bookletDownloaded
    val bookletReadingFraction: Float get() = booklet.bookletReadingFraction
}

/**
 * One video row of the subject page (design .vrow), carrying ALL
 * the behaviours the pre-1.2.37 row had: play a downloaded video,
 * stream via «مشاهدة مباشرة» (folded into the play circle — the
 * design's only play affordance), download with live progress,
 * download error text, and delete with confirmation. Under a
 * linked video, the booklet strip (design .booklet) opens the
 * booklet sheet.
 */
@Composable
internal fun LibraryVideoRow(
    state: LibraryVideoRowState,
    viewModel: LibraryViewModel,
    onOpenReader: (java.io.File?, String?) -> Unit,
    onOpenError: (String) -> Unit,
    onBookletClick: () -> Unit
) {
    val item = state.item
    val id = item.id ?: item.fileUrl ?: ""
    val isDownloading = id in state.downloadingIds
    val isDownloaded = viewModel.isItemDownloaded(item)
    val coroutineScope = rememberCoroutineScope()
    var showDeleteConfirm by remember { mutableStateOf(false) }

    fun openDownloaded() {
        openDownloadedVideo(coroutineScope, viewModel, item, onOpenReader, onOpenError)
    }

    LibraryVideoRowCard(
        state = state,
        isDownloaded = isDownloaded,
        isDownloading = isDownloading,
        callbacks = LibraryVideoRowCallbacks(
            onPlay = {
                when {
                    isDownloaded -> openDownloaded()
                    !item.fileUrl.isNullOrEmpty() -> onOpenReader(null, item.fileUrl)
                }
            },
            onDeleteClick = { showDeleteConfirm = true },
            onDownloadClick = { viewModel.downloadItem(item) },
            onBookletClick = onBookletClick
        )
    )

    if (showDeleteConfirm) {
        LibraryVideoRowDeleteDialog(
            onDismiss = { showDeleteConfirm = false },
            onConfirm = {
                showDeleteConfirm = false
                viewModel.deleteItem(item)
            }
        )
    }
}

internal fun openDownloadedVideo(
    scope: kotlinx.coroutines.CoroutineScope,
    viewModel: LibraryViewModel,
    item: LibraryItem,
    onOpenReader: (java.io.File?, String?) -> Unit,
    onOpenError: (String) -> Unit
) {
    scope.launch {
        viewModel.openItem(item).fold(
            onSuccess = { file -> onOpenReader(file, null) },
            onFailure = { onOpenError(it.message ?: "تعذر فتح الملف المحمّل — أعد تحميله") }
        )
    }
}

internal class LibraryVideoRowCallbacks(
    val onPlay: () -> Unit,
    val onDeleteClick: () -> Unit,
    val onDownloadClick: () -> Unit,
    val onBookletClick: () -> Unit
)

@Composable
internal fun LibraryVideoRowCard(
    state: LibraryVideoRowState,
    isDownloaded: Boolean,
    isDownloading: Boolean,
    callbacks: LibraryVideoRowCallbacks
) {
    LibCard(radius = 20.dp) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LibraryVideoRowPlayButton(isDownloaded = isDownloaded, onPlay = callbacks.onPlay)
                LibraryVideoRowTexts(item = state.item, isDownloaded = isDownloaded, modifier = Modifier.weight(1f))
                LibraryVideoRowAction(
                    isDownloading = isDownloading,
                    downloadProgress = state.downloadProgress,
                    isDownloaded = isDownloaded,
                    onDeleteClick = callbacks.onDeleteClick,
                    onDownloadClick = callbacks.onDownloadClick
                )
            }
            if (state.downloadError != null) {
                Text(
                    state.downloadError,
                    fontFamily = NotoSansArabicFontFamily,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
            // Booklet strip (.booklet): only under a linked video.
            val bookletPath = state.item.booklet?.takeIf { it.isNotBlank() }
            if (bookletPath != null) {
                LibraryVideoRowBookletStrip(state = state, onBookletClick = callbacks.onBookletClick)
            }
        }
    }
}

@Composable
internal fun LibraryVideoRowPlayButton(isDownloaded: Boolean, onPlay: () -> Unit) {
    // Play circle (.play): filled maroon once downloaded.
    Box(
        modifier = Modifier
            .size(46.dp)
            .clip(CircleShape)
            .background(if (isDownloaded) LibColors.Maroon else libPlayTint())
            .clickable { onPlay() },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            Icons.Default.PlayArrow, contentDescription = sy.medpro.watani.data.tr("تشغيل"),
            tint = if (isDownloaded) Color.White else libAccentText(),
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
internal fun LibraryVideoRowTexts(item: LibraryItem, isDownloaded: Boolean, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(start = 12.dp)
    ) {
        Text(
            item.title ?: "بدون عنوان",
            fontFamily = NotoSansArabicFontFamily, fontWeight = FontWeight.Bold,
            fontSize = 15.sp, color = libInk(), lineHeight = 21.sp
        )
        if (!item.description.isNullOrBlank()) {
            Text(
                item.description!!,
                fontFamily = NotoSansArabicFontFamily,
                fontSize = 12.sp, color = libMutedStrong(), maxLines = 2
            )
        }
        Row(
            modifier = Modifier.padding(top = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                libSizeText(item.size),
                fontFamily = NotoSansArabicFontFamily,
                fontSize = 12.sp, color = libMutedStrong()
            )
            Text(sy.medpro.watani.data.tr("·"), fontSize = 12.sp, color = libMutedStrong())
            if (isDownloaded) {
                Text(sy.medpro.watani.data.tr("محمّل على الجهاز"),
                    fontFamily = NotoSansArabicFontFamily, fontWeight = FontWeight.Bold,
                    fontSize = 12.sp, color = libGreenText()
                )
            } else {
                Text(sy.medpro.watani.data.tr("مشاهدة مباشرة أو تنزيل"),
                    fontFamily = NotoSansArabicFontFamily,
                    fontSize = 12.sp, color = libMutedStrong()
                )
            }
        }
    }
}

@Composable
internal fun LibraryVideoRowAction(
    isDownloading: Boolean,
    downloadProgress: Float?,
    isDownloaded: Boolean,
    onDeleteClick: () -> Unit,
    onDownloadClick: () -> Unit
) {
    when {
        isDownloading -> Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (downloadProgress != null && downloadProgress > 0f) {
                LinearProgressIndicator(
                    progress = { downloadProgress.coerceIn(0f, 1f) },
                    modifier = Modifier.width(56.dp),
                    color = MaterialTheme.colorScheme.primary
                )
                Text(sy.medpro.watani.data.tr("${downloadPercent(downloadProgress)}٪"),
                    fontFamily = NotoSansArabicFontFamily,
                    fontSize = 11.sp, color = libMutedStrong()
                )
            } else {
                CircularProgressIndicator(
                    Modifier.size(36.dp),
                    color = MaterialTheme.colorScheme.primary, strokeWidth = 3.dp
                )
            }
        }
        isDownloaded -> IconButton(
            onClick = onDeleteClick,
            modifier = Modifier.size(40.dp)
        ) {
            Icon(
                Icons.Default.Delete, "حذف",
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(20.dp)
            )
        }
        else -> Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(libGoldTint())
                .clickable { onDownloadClick() },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Default.Download, "تحميل",
                tint = libGoldText(), modifier = Modifier.size(19.dp)
            )
        }
    }
}

@Composable
internal fun LibraryVideoRowBookletStrip(state: LibraryVideoRowState, onBookletClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth().padding(top = 10.dp)
            .height(1.dp)
            .background(libLine())
    )
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onBookletClick() }
            .padding(top = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        LibraryBookletStripBadge(bookletDownloaded = state.bookletDownloaded)
        Column(modifier = Modifier.weight(1f)) {
            Text(sy.medpro.watani.data.tr("كتيّب القسم"),
                fontFamily = NotoSansArabicFontFamily, fontWeight = FontWeight.Bold,
                fontSize = 13.sp, color = libAccentText()
            )
            Text(
                state.bookletMeta?.title?.takeIf { it.isNotBlank() }
                    ?: state.item.title ?: "",
                fontFamily = NotoSansArabicFontFamily,
                fontSize = 11.5.sp, color = libMutedStrong(), maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
        val pages = state.bookletMeta?.pages
        if (pages != null && pages > 0) {
            LibChip("$pages صفحة", pdfStyle = true)
        }
        Icon(
            Icons.Default.ChevronLeft, contentDescription = null,
            tint = LibColors.Chevron, modifier = Modifier.size(18.dp)
        )
    }
    LibraryBookletStripProgress(state = state)
}

@Composable
internal fun LibraryBookletStripBadge(bookletDownloaded: Boolean) {
    Box {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(libGoldTint()),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Default.MenuBook, contentDescription = null,
                tint = libGoldText(), modifier = Modifier.size(19.dp)
            )
        }
        if (bookletDownloaded) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 3.dp, y = (-3).dp)
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(LibColors.Gold),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.Check, contentDescription = null,
                    tint = Color.White, modifier = Modifier.size(9.dp)
                )
            }
        }
    }
}

// Slim state line under the strip: a running booklet
// download (% bar) or the reading progress (> 0).
@Composable
internal fun LibraryBookletStripProgress(state: LibraryVideoRowState) {
    val dlProgress = (state.bookletDlState as? BookletDlState.Downloading)?.progress
    if (dlProgress != null) {
        Row(
            Modifier.fillMaxWidth().padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LibGoldBar(dlProgress, height = 4.dp, modifier = Modifier.weight(1f))
            Text(sy.medpro.watani.data.tr("${downloadPercent(dlProgress)}٪"),
                fontFamily = NotoSansArabicFontFamily,
                fontSize = 11.sp, color = libMutedStrong()
            )
        }
    } else if (state.bookletReadingFraction > 0f) {
        Row(
            Modifier.fillMaxWidth().padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LibGoldBar(state.bookletReadingFraction, height = 4.dp, modifier = Modifier.weight(1f))
            Text(sy.medpro.watani.data.tr("قرأت ${(state.bookletReadingFraction.coerceIn(0f, 1f) * PERCENT_FACTOR).toInt()}٪"),
                fontFamily = NotoSansArabicFontFamily,
                fontSize = 11.sp, color = libGoldText()
            )
        }
    }
}

@Composable
internal fun LibraryVideoRowDeleteDialog(onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(sy.medpro.watani.data.tr("حذف الملف المحمّل"), fontWeight = FontWeight.Bold) },
        text = { Text(sy.medpro.watani.data.tr("سيُحذف الملف من جهازك نهائيًا، ويمكنك تحميله مجددًا من المكتبة لاحقًا.")) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(sy.medpro.watani.data.tr("حذف"), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(sy.medpro.watani.data.tr("إلغاء"))
            }
        }
    )
}

