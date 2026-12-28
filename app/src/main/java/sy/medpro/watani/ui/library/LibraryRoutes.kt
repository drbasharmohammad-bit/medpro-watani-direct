package sy.medpro.watani.ui.library

import sy.medpro.watani.GateSession
import sy.medpro.watani.LocalGateSession
import sy.medpro.watani.realGateSession

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.BookletDownloadManager
import sy.medpro.watani.data.BookletProgress
import sy.medpro.watani.data.Course
import sy.medpro.watani.data.LibraryItem
import sy.medpro.watani.data.LibrarySubject
import sy.medpro.watani.data.ReadingStats
import sy.medpro.watani.data.conceptsCardKind
import sy.medpro.watani.ui.concepts.ConceptUnitScreen
import sy.medpro.watani.ui.concepts.ConceptUnitsState
import sy.medpro.watani.ui.concepts.ConceptsEntryCard
import sy.medpro.watani.ui.concepts.ConceptsSubjectsScreen
import sy.medpro.watani.ui.concepts.ConceptsTopicsScreen
import sy.medpro.watani.ui.isMediumWidth
import sy.medpro.watani.ui.theme.MaroonPrimary

// Wave 5 cluster 5 batch 5.2: LibraryScreen's route branches,
// split out of LibraryScreen.kt (same package) and resolved by
// the parent in the original priority order (concepts → courses
// → loading → error → booklet reader → video reader → entries →
// videos) — verbatim moves; behaviour unchanged.

// «ادرس مع ميد برو» sub-screens FIRST (build 1.2.21): they depend
// ONLY on the locally installed pack (conceptState), never on
// the library envelope — so they are resolved before the
// library loading/error paths. Back from the subjects list
// lands on the Library entries (1.2.14).
@Composable
internal fun LibraryConceptsRoute(
    route: LibraryRoute,
    conceptState: ConceptUnitsState,
    onNavigate: (LibraryRoute) -> Unit,
    onOpenQuestionById: (String) -> Unit
) {
    when (route) {
        is LibraryRoute.ConceptsSubjects -> ConceptsSubjectsScreen(
            units = conceptState.units,
            onSubjectClick = { onNavigate(LibraryRoute.ConceptsTopics(it)) },
            onBack = { onNavigate(LibraryRoute.Entries) },
            loading = !conceptState.cacheLoadFinished,
            updating = conceptState.updating,
            updateProgress = conceptState.updateProgress
        )
        is LibraryRoute.ConceptsTopics -> ConceptsTopicsScreen(
            subject = route.subject,
            units = conceptState.units,
            onUnitClick = { onNavigate(LibraryRoute.ConceptsUnit(it)) },
            onBack = { onNavigate(LibraryRoute.ConceptsSubjects) }
        )
        is LibraryRoute.ConceptsUnit -> ConceptUnitScreen(
            unitId = route.unitId,
            onBack = {
                val subject = conceptState.units
                    .firstOrNull { it.id == route.unitId }?.subject?.trim()
                onNavigate(
                    if (!subject.isNullOrBlank()) {
                        LibraryRoute.ConceptsTopics(subject)
                    } else {
                        LibraryRoute.ConceptsSubjects
                    }
                )
            },
            onOpenQuestionById = onOpenQuestionById,
            // 1.2.71: the Library already holds the loaded
            // units — the unit screen renders from them
            // instead of loading the 15MB pack a second time.
            preloadedState = conceptState
        )
        else -> Unit
    }
}

// Build 1.2.53 — courses routes: like the concepts routes, they
// depend ONLY on their own catalog (cache-first from
// CoursesRepository), never on the library envelope, so they
// resolve before the envelope loading/error paths.
@Composable
internal fun LibraryCoursesRoute(
    route: LibraryRoute,
    courses: List<Course>,
    holder: LibraryScreenState,
    callbacks: LibraryScreenCallbacks,
    onNavigate: (LibraryRoute) -> Unit
) {
    when (route) {
        LibraryRoute.Courses -> CoursesListScreen(
            courses = courses,
            onCourseClick = { onNavigate(LibraryRoute.CourseDetail(it.id ?: "")) },
            onBack = { onNavigate(LibraryRoute.Entries) }
        )
        is LibraryRoute.CourseDetail -> {
            val course = courses.firstOrNull { it.id == route.courseId }
            if (course != null) {
                CourseDetailScreen(
                    course = course,
                    viewModel = holder.viewModel,
                    onBack = { onNavigate(LibraryRoute.Courses) },
                    onReaderFullscreenChange = callbacks.onReaderFullscreenChange,
                    onRequireActivation = callbacks.onRequireActivation
                )
            } else {
                CoursesListScreen(
                    courses = courses,
                    onCourseClick = { onNavigate(LibraryRoute.CourseDetail(it.id ?: "")) },
                    onBack = { onNavigate(LibraryRoute.Entries) }
                )
            }
        }
        else -> Unit
    }
}

// Hostage fix (1.2.21): the library envelope failed to load, but
// an installed concepts pack is local and free — its entry card
// stays reachable in a minimal view, alongside the library
// error and its retry.
@Composable
internal fun LibraryErrorContent(
    error: String?,
    conceptState: ConceptUnitsState,
    panel: ConceptsPanelState,
    onNavigate: (LibraryRoute) -> Unit,
    onRetry: () -> Unit
) {
    if (conceptState.hasPack) {
        Column(
            Modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ConceptsEntryCard(
                unitCount = conceptState.unitCount,
                subjectCount = conceptState.subjectCount,
                onClick = { onNavigate(LibraryRoute.ConceptsSubjects) },
                updateAvailable = conceptState.updateAvailable,
                serverCount = conceptState.serverCount,
                updating = panel.downloading,
                updateProgress = panel.progress,
                onUpdateClick = panel.onDownloadClick
            )
            Text(
                error ?: "تعذر تحميل المكتبة",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.error
            )
            LibraryErrorRetryButton(text = "إعادة محاولة تحميل المكتبة", onRetry = onRetry)
        }
    } else {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Icon(Icons.Default.Error, null, Modifier.size(64.dp), tint = MaterialTheme.colorScheme.error)
                Text(error ?: "خطأ", fontSize = 16.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.error)
                LibraryErrorRetryButton(text = "إعادة المحاولة", onRetry = onRetry)
            }
        }
    }
}

@Composable
internal fun LibraryErrorRetryButton(text: String, onRetry: () -> Unit) {
    Button(
        shape = MaterialTheme.shapes.medium,
        onClick = onRetry,
        colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary)
    ) {
        Icon(Icons.Default.Refresh, null, Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(sy.medpro.watani.data.tr(text))
    }
}

// Booklet reader FIRST (1.2.37): an open booklet outranks the
// video reader. Reading progress is recorded under the
// booklet's catalog path on every page change the reader
// reports.
@Composable
internal fun LibraryBookletReader(
    booklet: BookletReaderState,
    holder: LibraryScreenState,
    onReaderFullscreenChange: ((Boolean) -> Unit)?
) {
    val context = holder.context
    PdfViewerScreen(
        PdfViewerArgs(
        pdfFile = booklet.file,
        title = booklet.title,
        onBack = {
            holder.currentBooklet = null
            onReaderFullscreenChange?.invoke(false)
        },
        onDeleteCorrupt = {
            BookletDownloadManager.delete(context, booklet.path)
            holder.currentBooklet = null
            onReaderFullscreenChange?.invoke(false)
        },
        onFullscreenChange = onReaderFullscreenChange,
        onProgress = { page, total ->
            BookletProgress.record(context, booklet.path, page, total)
        },
        onOpenRecent = { file, title ->
            // Recents are reader-wide, so an entry can name a
            // booklet outside the subject this host was opened
            // from. Open it in this same host when the file is
            // still on disk; its state key is the absolute path
            // (the catalog path is not recoverable from a recent
            // entry alone), which only affects the progress key
            // for this one switch path.
            if (file.exists()) {
                holder.currentBooklet = BookletReaderState(file, title, file.absolutePath)
            }
        }
        )
    )
}

@Composable
internal fun LibraryVideoReader(
    reader: LibraryReaderState,
    onBack: () -> Unit,
    onReaderFullscreenChange: ((Boolean) -> Unit)?
) {
    // Videos only: books were removed from the in-app Library by the
    // doctor's order (11 Nov 2026) — the repository strips them at the
    // data layer, so no book can ever reach this reader.
    if (reader.file != null && reader.file.exists()) {
        VideoPlayerScreen(
            VideoPlayerRequest(
                videoFile = reader.file, title = reader.item.title ?: "فيديو",
                subtitleFile = reader.subtitleFile, subtitleUrl = reader.subtitleUrl
            ),
            onBack = onBack,
            onFullscreenChange = onReaderFullscreenChange
        )
    } else if (!reader.url.isNullOrEmpty()) {
        VideoPlayerScreen(
            VideoPlayerRequest(
                videoFile = null, title = reader.item.title ?: "فيديو",
                videoFileUrl = reader.url, subtitleUrl = reader.subtitleUrl
            ),
            onBack = onBack,
            onFullscreenChange = onReaderFullscreenChange
        )
    }
}

// Section entries (1.2.14): parallel entries — «الفيديوهات» when
// the library has videos, and «ادرس مع ميد برو» ALWAYS (build
// 1.2.21, doctor's order): exactly one concepts card renders in
// every state — entry (pack installed), download (no pack, the
// server check succeeded), or «تعذّر التحقق» (no pack, the
// check itself failed) — decided by conceptsCardKind.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LibraryEntriesContent(
    holder: LibraryScreenState,
    input: LibraryEntriesInput,
    callbacks: LibraryScreenCallbacks,
    onNavigate: (LibraryRoute) -> Unit
) {
    PullToRefreshBox(
        isRefreshing = holder.isRefreshing,
        onRefresh = {
            holder.isRefreshing = true
            holder.viewModel.loadLibrary()
            holder.conceptsRefreshKey++
        },
        modifier = Modifier.fillMaxSize()
    ) {
        // Tablet 1.2.75: hoisted — libraryEntriesItems runs in
        // LazyColumn's scope, which is not @Composable.
        val todayStats = remember(holder.context) { ReadingStats.today(holder.context) }
        val mediumWidth = isMediumWidth()
        val gateSession = LocalGateSession.current ?: realGateSession(holder.context)
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            libraryEntriesItems(holder, input, callbacks, onNavigate, todayStats, mediumWidth, gateSession)
        }
    }
}

// Video routes: reachable only from the «الفيديوهات» entry
// (which renders only when videos exist); if a refresh emptied
// the library underneath, fall back to the empty state.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LibraryVideosContent(
    holder: LibraryScreenState,
    vmState: LibraryUiState,
    subjectsWithVideos: List<LibrarySubject>,
    activeSubject: LibrarySubject?,
    onNavigate: (LibraryRoute) -> Unit
) {
    val viewModel = holder.viewModel
    val onPullRefresh: () -> Unit = {
        holder.isRefreshing = true
        viewModel.loadLibrary()
        holder.conceptsRefreshKey++
    }
    if (subjectsWithVideos.isEmpty()) {
        PullToRefreshBox(
            isRefreshing = holder.isRefreshing,
            onRefresh = onPullRefresh,
            modifier = Modifier.fillMaxSize()
        ) {
            LibraryEmptyState(
                onReload = { viewModel.loadLibrary(); holder.conceptsRefreshKey++ }
            )
        }
        return
    }
    val openVideoReader: (LibraryItem, java.io.File?, String?) -> Unit = { item, file, url ->
        holder.currentReader = LibraryReaderState(
            item, file, url,
            // Local SRT side-car only for downloaded videos;
            // streamed videos use the item's subtitleUrl.
            subtitleFile = if (file != null) viewModel.getSubtitleFile(item) else null,
            subtitleUrl = item.subtitleUrl
        )
    }
    if (activeSubject == null) {
        // Subjects grid (design 01) — also the fallback when a saved
        // Subject route names a subject a refresh has since removed.
        PullToRefreshBox(
            isRefreshing = holder.isRefreshing,
            onRefresh = onPullRefresh,
            modifier = Modifier.fillMaxSize()
        ) {
            SubjectsGridScreen(
                subjects = subjectsWithVideos,
                onBackToEntries = { onNavigate(LibraryRoute.Entries) },
                onOpenSubject = { onNavigate(LibraryRoute.Subject(it)) }
            )
        }
        return
    }
    LibrarySubjectPage(holder, vmState, activeSubject, onNavigate, openVideoReader)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LibrarySubjectPage(
    holder: LibraryScreenState,
    vmState: LibraryUiState,
    subject: LibrarySubject,
    onNavigate: (LibraryRoute) -> Unit,
    openVideoReader: (LibraryItem, java.io.File?, String?) -> Unit
) {
    val viewModel = holder.viewModel
    val onPullRefresh: () -> Unit = {
        holder.isRefreshing = true
        viewModel.loadLibrary()
        holder.conceptsRefreshKey++
    }
    // Subject page (design 02).
    PullToRefreshBox(
        isRefreshing = holder.isRefreshing,
        onRefresh = onPullRefresh,
        modifier = Modifier.fillMaxSize()
    ) {
        SubjectVideosScreen(
            state = SubjectVideosState(subject, vmState.downloadingIds, vmState.downloadingProgress, vmState.downloadErrors),
            viewModel = viewModel,
            callbacks = SubjectVideosCallbacks(
                onOpenReader = openVideoReader,
                onOpenError = { holder.openError = it },
                onBookletClick = { holder.bookletSheet = it },
                onBack = { onNavigate(LibraryRoute.Videos) }
            )
        )
    }

    // Booklet bottom sheet (design 03), hosted over the subject page.
    val sheetRequest = holder.bookletSheet
    if (sheetRequest != null) {
        BookletSheet(
            request = sheetRequest,
            onDismiss = { holder.bookletSheet = null },
            onOpenBooklet = { file, title, path ->
                holder.bookletSheet = null
                holder.currentBooklet = BookletReaderState(file, title, path)
            }
        )
    }

    if (holder.openError != null) {
        AlertDialog(
            onDismissRequest = { holder.openError = null },
            title = { Text(sy.medpro.watani.data.tr("تعذّر فتح الفيديو"), fontWeight = FontWeight.Bold) },
            text = { Text(holder.openError ?: "") },
            confirmButton = {
                TextButton(onClick = { holder.openError = null }) { Text(sy.medpro.watani.data.tr("حسنًا")) }
            }
        )
    }
}


