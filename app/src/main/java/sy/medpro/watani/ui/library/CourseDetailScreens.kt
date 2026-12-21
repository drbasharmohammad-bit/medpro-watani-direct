package sy.medpro.watani.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import sy.medpro.watani.ui.CenteredContent
import sy.medpro.watani.ui.WidthBreakpoints
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.CourseLogic
import sy.medpro.watani.data.LibraryItem
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.brandInk

/**
 * Build 1.2.53 — the course detail page's body (split out of
 * CoursesScreens.kt: detekt length/complexity ceilings, same
 * split pattern as the 1.2.52 reader probe). Rendering only —
 * all state lives in CourseDetailScreen / LibraryViewModel.
 */

@Composable
fun CourseDetailContent(
    state: CourseDetailUiState,
    viewModel: LibraryViewModel,
    onBack: () -> Unit,
    onOpenLesson: (LibraryItem, Boolean) -> Unit,
    onRequireActivation: () -> Unit = {}
) {
    CenteredContent(maxWidth = WidthBreakpoints.CONTENT_MAX) {
    Column(modifier = Modifier.fillMaxSize()) {
        CoursesTopBar(title = state.course.title ?: "كورس", onBack = onBack)
        CourseLessonsList(
            state = state,
            viewModel = viewModel,
            onRequireActivation = onRequireActivation,
            onDownloadAll = {
                state.items.forEach { item ->
                    if (!viewModel.isItemDownloaded(item) && (item.id ?: "") !in state.downloadingIds) {
                        viewModel.downloadItem(item)
                    }
                }
            },
            onDeleteAll = { state.items.forEach { viewModel.deleteItem(it) } },
            onOpenLesson = onOpenLesson
        )
        if (state.anyDownloading && !state.fullyDownloaded && state.items.isNotEmpty()) {
            LinearProgressIndicator(
                progress = { state.downloadedCount.toFloat() / state.items.size },
                modifier = Modifier.fillMaxWidth(),
                color = GoldAccent
            )
        }
    }
    }
}

// LongParameterList: the list threads the section state plus
// every row action verbatim (1.2.71 detekt pass; see the
// LessonRow note in CoursesScreens.kt).
@Suppress("LongParameterList")
@Composable
private fun CourseLessonsList(
    state: CourseDetailUiState,
    viewModel: LibraryViewModel,
    onDownloadAll: () -> Unit,
    onDeleteAll: () -> Unit,
    onOpenLesson: (LibraryItem, Boolean) -> Unit,
    onRequireActivation: () -> Unit = {}
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (!state.course.description.isNullOrBlank()) {
            item {
                Text(state.course.description ?: "", fontSize = 13.sp, lineHeight = 19.sp, color = brandInk())
            }
        }
        item {
            CourseAccessHeader(
                state = state,
                onDownloadAll = onDownloadAll,
                onDeleteAll = onDeleteAll,
                onRequireActivation = onRequireActivation
            )
        }
        itemsIndexed(
            state.lessons,
            key = { index, lesson ->
                "${lesson.id ?: lesson.path ?: lesson.title ?: "lesson"}-$index"
            }
        ) { _, lesson ->
            LessonRow(
                lesson = lesson,
                item = CourseLogic.lessonItem(state.course, lesson),
                viewModel = viewModel,
                canAccess = state.canAccess,
                onOpen = onOpenLesson,
                onRequireActivation = onRequireActivation
            )
        }
        if (state.openError != null) {
            item {
                Text(state.openError ?: "", fontSize = 12.sp, color = brandInk())
            }
        }
    }
}
