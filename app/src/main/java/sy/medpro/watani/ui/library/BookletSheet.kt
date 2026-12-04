package sy.medpro.watani.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import sy.medpro.watani.data.BookletDownloadManager
import sy.medpro.watani.data.BookletProgress
import java.io.File

/**
 * The booklet bottom sheet (approved model 03-booklet-sheet,
 * build 1.2.37): chapter title + chips, the linked video, and a
 * state block driven by [BookletDownloadManager.states] —
 * not downloaded (download button + the offline note), downloading
 * (spinner, % bar, cancel; «فتح الكتيّب» disabled), downloaded
 * (open + delete; reading progress from [BookletProgress] when it
 * exists), failed (reason + retry).
 *
 * Auto-open rule: a download STARTED FROM THIS SHEET opens the
 * reader by itself the moment it completes (the design's «يُفتح
 * فور اكتمال التنزيل»); a download that was already running when
 * the sheet opened does not hijack the sheet on completion.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookletSheet(
    request: BookletSheetRequest,
    onDismiss: () -> Unit,
    onOpenBooklet: (file: File, title: String, path: String) -> Unit
) {
    val context = LocalContext.current
    val state = rememberBookletSheetState(request, onOpenBooklet)

    val sheetState = rememberModalBottomSheetState()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = libSurface(),
        shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
        dragHandle = { BookletSheetDragHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 30.dp)
        ) {
            // Header: 58dp book tile + «كتيّب القسم» + chapter title + chips.
            BookletSheetHeader(state.chapterTitle, state.meta?.pages, state.subjectName)

            // Linked video row (.vidlink).
            BookletVideoRow(request.video.title, state.chapter, state.subjectName)

            Spacer(Modifier.height(18.dp))

            BookletStateBlock(
                dlState = state.dlState,
                readingSnapshot = state.readingSnapshot,
                readingFraction = state.readingFraction,
                actions = bookletSheetActions(context, state, onOpenBooklet)
            )
        }
    }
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
