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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.BookletDlState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import sy.medpro.watani.data.BookletCatalog
import sy.medpro.watani.data.BookletDownloadManager
import sy.medpro.watani.data.BookletMeta
import sy.medpro.watani.data.BookletProgress
import sy.medpro.watani.ui.theme.NotoKufiFontFamily
import sy.medpro.watani.ui.theme.NotoSansArabicFontFamily

/** Batch 5.6 extraction from BookletSheet.kt: the header, the
 * linked-video row and the download-state block, verbatim. */

@Composable
internal fun BookletSheetHeader(chapterTitle: String, pages: Int?, subjectName: String?) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(
            modifier = Modifier
                .size(58.dp)
                .clip(RoundedCornerShape(17.dp))
                .background(libGoldTint()),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Default.MenuBook, contentDescription = null,
                tint = libGoldText(), modifier = Modifier.size(28.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                "كتيّب القسم",
                fontFamily = NotoSansArabicFontFamily, fontWeight = FontWeight.Bold,
                fontSize = 12.sp, color = libGoldText()
            )
            Text(
                chapterTitle,
                fontFamily = NotoKufiFontFamily, fontWeight = FontWeight.Bold,
                fontSize = 18.5.sp, color = libHeading(), lineHeight = 26.sp
            )
            Row(
                modifier = Modifier.padding(top = 9.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                if (pages != null && pages > 0) {
                    LibChip("$pages صفحة", pdfStyle = true)
                }
                if (subjectName != null) {
                    LibChip("من كتاب $subjectName", pdfStyle = false)
                }
                LibChip("PDF", pdfStyle = false)
            }
        }
    }
}

@Composable
internal fun BookletVideoRow(videoTitle: String?, chapter: Int?, subjectName: String?) {
    Row(
        modifier = Modifier
            .padding(top = 16.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(15.dp))
            .background(
                if (sy.medpro.watani.ui.theme.wataniDarkTheme()) {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                } else {
                    libVidLinkBg()
                }
            )
            .padding(horizontal = 13.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(LibColors.Maroon),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Default.PlayArrow, contentDescription = null,
                tint = Color.White, modifier = Modifier.size(15.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                "الفيديو المرتبط: ${videoTitle ?: "بدون عنوان"}",
                fontFamily = NotoSansArabicFontFamily,
                fontSize = 13.sp, color = libInk()
            )
            if (chapter != null) {
                Text(
                    if (subjectName != null) {
                        "الفصل $chapter من كتاب $subjectName"
                    } else {
                        "الفصل $chapter"
                    },
                    fontFamily = NotoSansArabicFontFamily,
                    fontSize = 12.sp, color = libMuted()
                )
            }
        }
    }
}

/** The sheet's action callbacks (bundled). */
internal data class BookletSheetActions(
    val onCancelDownload: () -> Unit,
    val onOpen: () -> Unit,
    val onDelete: () -> Unit,
    val onRetry: () -> Unit,
    val onDownload: () -> Unit
)

@Composable
internal fun BookletStateBlock(
    dlState: BookletDlState,
    readingSnapshot: Pair<Int, Int>?,
    readingFraction: Float,
    actions: BookletSheetActions
) {
    when (val s = dlState) {
        is BookletDlState.Downloading -> BookletDownloadingBlock(s, actions)
        BookletDlState.Downloaded -> BookletDownloadedBlock(readingSnapshot, readingFraction, actions)
        is BookletDlState.Failed -> BookletFailedBlock(s, actions)
        BookletDlState.NotDownloaded -> BookletNotDownloadedBlock(actions)
    }
    // Keep the sheet content clear of the navigation bar.
    Spacer(Modifier.height(8.dp))
}

@Composable
internal fun BookletDownloadingBlock(s: BookletDlState.Downloading, actions: BookletSheetActions) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                color = LibColors.Gold, strokeWidth = 2.5.dp
            )
            Text(
                "جارٍ التنزيل…",
                fontFamily = NotoSansArabicFontFamily, fontWeight = FontWeight.Bold,
                fontSize = 13.5.sp, color = libAccentText()
            )
        }
        Text(
            "يُفتح فور اكتمال التنزيل",
            fontFamily = NotoSansArabicFontFamily,
            fontSize = 12.sp, color = libMuted()
        )
    }
    LibGoldBar(
        s.progress, height = 8.dp,
        modifier = Modifier.padding(top = 9.dp)
    )
    Text(
        "${(s.progress.coerceIn(0f, 1f) * PERCENT_FACTOR).toInt()}٪",
        fontFamily = NotoSansArabicFontFamily,
        fontSize = 12.sp, color = libMuted(),
        modifier = Modifier.padding(top = 6.dp)
    )
    BookletOfflineNote()
    Row(
        modifier = Modifier.padding(top = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        LibPrimaryButton(
            "فتح الكتيّب", enabled = false,
            modifier = Modifier.weight(1f)
        )
        LibGhostButton(
            "إلغاء التنزيل",
            modifier = Modifier.weight(1f)
        ) {
            actions.onCancelDownload()
        }
    }
}

@Composable
internal fun BookletDownloadedBlock(
    readingSnapshot: Pair<Int, Int>?,
    readingFraction: Float,
    actions: BookletSheetActions
) {
    if (readingSnapshot != null) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "تقدّم القراءة",
                fontFamily = NotoSansArabicFontFamily, fontWeight = FontWeight.Bold,
                fontSize = 13.5.sp, color = libAccentText()
            )
            Text(
                "صفحة ${readingSnapshot.first} من ${readingSnapshot.second}",
                fontFamily = NotoSansArabicFontFamily,
                fontSize = 12.sp, color = libMuted()
            )
        }
        LibGoldBar(
            readingFraction, height = 8.dp,
            modifier = Modifier.padding(top = 9.dp)
        )
    } else {
        BookletOfflineNote()
    }
    Row(
        modifier = Modifier.padding(top = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        LibPrimaryButton("فتح الكتيّب", modifier = Modifier.weight(1f)) {
            actions.onOpen()
        }
        LibGhostButton("حذف من الجهاز", modifier = Modifier.weight(1f)) {
            actions.onDelete()
        }
    }
}

@Composable
internal fun BookletFailedBlock(s: BookletDlState.Failed, actions: BookletSheetActions) {
    Text(
        s.message,
        fontFamily = NotoSansArabicFontFamily,
        fontSize = 13.sp, color = MaterialTheme.colorScheme.error
    )
    Row(modifier = Modifier.padding(top = 20.dp)) {
        LibPrimaryButton("إعادة المحاولة", modifier = Modifier.weight(1f)) {
            actions.onRetry()
        }
    }
}

@Composable
internal fun BookletNotDownloadedBlock(actions: BookletSheetActions) {
    BookletOfflineNote()
    Row(modifier = Modifier.padding(top = 20.dp)) {
        LibPrimaryButton("تنزيل الكتيّب", modifier = Modifier.weight(1f)) {
            actions.onDownload()
        }
    }
}


/** The design's offline note (.prog .note), verbatim from model 03. */
@Composable
internal fun BookletOfflineNote() {
    Text(
        "بعد التنزيل يُحفظ الكتيّب على جهازك ويعمل بلا إنترنت، مثل الفيديوهات تمامًا.",
        fontFamily = NotoSansArabicFontFamily,
        fontSize = 12.sp, color = libMuted(),
        modifier = Modifier.padding(top = 9.dp)
    )
}

/** The sheet's derived state (batch 5.6 holder, verbatim logic).
 * Stable across compositions: the derived fields are re-assigned
 * by rememberBookletSheetState on every composition, while
 * [startedHere] persists for the sheet's lifetime. */
internal class BookletSheetState(val path: String) {
    var meta: BookletMeta? = null
    var chapterTitle: String = ""
    var chapter: Int? = null
    var subjectName: String? = null
    var dlState: BookletDlState = BookletDlState.NotDownloaded
    var readingSnapshot: Pair<Int, Int>? = null
    var readingFraction: Float = 0f
    var startedHere by androidx.compose.runtime.mutableStateOf(false)
}

@Composable
internal fun rememberBookletSheetState(
    request: BookletSheetRequest,
    onOpenBooklet: (file: java.io.File, title: String, path: String) -> Unit
): BookletSheetState {
    val context = androidx.compose.ui.platform.LocalContext.current
    val path = request.bookletPath
    // 1.2.70 M14: warm on IO (idempotent) and read via the IfWarmed
    // accessor — the sheet never parses the asset during
    // composition; warmState re-triggers the lookup when it lands.
    androidx.compose.runtime.LaunchedEffect(Unit) { BookletCatalog.warmUp(context) }
    val catalogWarm by BookletCatalog.warmState.collectAsStateWithLifecycle()
    val meta = androidx.compose.runtime.remember(path, catalogWarm) { BookletCatalog.metaIfWarmed(path) }
    val chapterTitle = meta?.title?.takeIf { it.isNotBlank() }
        ?: request.video.title?.takeIf { it.isNotBlank() }
        ?: "كتيّب القسم"
    val chapter = meta?.chapter ?: BookletCatalog.chapterForVideoIfWarmed(request.video.id)
    val subjectName = request.subjectName?.takeIf { it.isNotBlank() }

    val dlStates by BookletDownloadManager.states.collectAsStateWithLifecycle()
    val dlState = dlStates[path]
        ?: if (BookletDownloadManager.isDownloaded(context, path)) {
            BookletDlState.Downloaded
        } else {
            BookletDlState.NotDownloaded
        }
    val readingFractions by BookletProgress.flow.collectAsStateWithLifecycle()
    val readingSnapshot = androidx.compose.runtime.remember(path, dlState, readingFractions) {
        if (dlState is BookletDlState.Downloaded) {
            BookletProgress.snapshot(context, path)
        } else {
            null
        }
    }
    val readingFraction = readingFractions[path]
        ?: if (dlState is BookletDlState.Downloaded) {
            BookletProgress.fraction(context, path)
        } else {
            0f
        }
    val state = androidx.compose.runtime.remember(path) { BookletSheetState(path) }
    state.meta = meta
    state.chapterTitle = chapterTitle
    state.chapter = chapter
    state.subjectName = subjectName
    state.dlState = dlState
    state.readingSnapshot = readingSnapshot
    state.readingFraction = readingFraction
    // Auto-open on completion of a download started from this sheet.
    androidx.compose.runtime.LaunchedEffect(dlState) {
        if (state.startedHere && dlState is BookletDlState.Downloaded) {
            state.startedHere = false
            val file = BookletDownloadManager.localFile(context, path)
            if (file.exists()) onOpenBooklet(file, chapterTitle, path)
        }
    }
    return state
}

@Composable
internal fun BookletSheetDragHandle() {
    Box(
        modifier = Modifier
            .padding(top = 10.dp, bottom = 4.dp)
            .size(width = 44.dp, height = 5.dp)
            .clip(RoundedCornerShape(99.dp))
            .background(libLine())
    )
}

/** The sheet's actions, wired to the download manager (verbatim). */
internal fun bookletSheetActions(
    context: android.content.Context,
    state: BookletSheetState,
    onOpenBooklet: (file: java.io.File, title: String, path: String) -> Unit
): BookletSheetActions {
    val path = state.path
    return BookletSheetActions(
        onCancelDownload = {
            state.startedHere = false
            BookletDownloadManager.cancel(path)
        },
        onOpen = {
            val file = BookletDownloadManager.localFile(context, path)
            if (file.exists()) {
                onOpenBooklet(file, state.chapterTitle, path)
            } else {
                BookletDownloadManager.refresh(context, listOf(path))
            }
        },
        onDelete = { BookletDownloadManager.delete(context, path) },
        onRetry = {
            state.startedHere = true
            BookletDownloadManager.startDownload(context, path)
        },
        onDownload = {
            state.startedHere = true
            BookletDownloadManager.startDownload(context, path)
        }
    )
}
