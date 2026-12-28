@file:Suppress("MaxLineLength") // نصوص عربية طويلة

package sy.medpro.watani.ui.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import sy.medpro.watani.ui.CenteredContent
import sy.medpro.watani.ui.WidthBreakpoints
import androidx.compose.ui.unit.sp
import java.io.File
import kotlinx.coroutines.launch
import sy.medpro.watani.data.Course
import sy.medpro.watani.data.CourseLesson
import sy.medpro.watani.data.CourseLogic
import sy.medpro.watani.data.LibraryItem
import sy.medpro.watani.data.WorkerActivationApi
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.MaroonDeep
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.brandInk

/**
 * Build 1.2.53 — library courses UI. The catalog is server data
 * (courses.json); these screens render whatever it carries, so a
 * course published tomorrow appears here with no app update.
 * Downloads and playback reuse the library machinery end to end
 * (LibraryViewModel → WataniRepository): a lesson downloads once
 * and then opens fully offline — PDFs in the unified reader,
 * videos in the existing player.
 */

/** The «الكورسات» entry card on the Library entries list —
 * visual twin of the videos entry card. */
@Composable
fun CoursesEntryCard(
    coursesCount: Int,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable { onClick() },
        colors = CardDefaults.cardColors(containerColor = MaroonDeep),
        elevation = CardDefaults.cardElevation(2.dp),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.School, contentDescription = null, tint = GoldAccent, modifier = Modifier.size(30.dp))
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(sy.medpro.watani.data.tr("الكورسات"), fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color.White)
                Spacer(modifier = Modifier.height(2.dp))
                Text(sy.medpro.watani.data.tr("$coursesCount كورس — حمّل الكورس وادرسه بلا إنترنت"),
                    fontSize = 12.sp, color = Color.White.copy(alpha = 0.85f), lineHeight = 23.sp
                )
            }
            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = GoldAccent, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
fun CoursesListScreen(
    courses: List<Course>,
    onCourseClick: (Course) -> Unit,
    onBack: () -> Unit
) {
    CenteredContent(maxWidth = WidthBreakpoints.CONTENT_MAX) {
    Column(modifier = Modifier.fillMaxSize()) {
        CoursesTopBar(title = sy.medpro.watani.data.tr("الكورسات"), onBack = onBack)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            itemsIndexed(
                courses,
                key = { index, course -> "${course.id ?: course.title ?: "course"}-$index" }
            ) { _, course ->
                CourseCard(course = course, onClick = { onCourseClick(course) })
            }
        }
    }
    }
}

@Composable
private fun CourseCard(course: Course, onClick: () -> Unit) {
    val context = LocalContext.current
    val locked = !CourseLogic.canAccess(course, WorkerActivationApi.isActivated(context))
    Card(
        modifier = Modifier.fillMaxWidth().clickable { onClick() },
        colors = CardDefaults.cardColors(containerColor = MaroonDeep),
        elevation = CardDefaults.cardElevation(2.dp),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.School, contentDescription = null, tint = GoldAccent, modifier = Modifier.size(30.dp))
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(course.title ?: "", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color.White)
                if (!course.description.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(course.description ?: "", fontSize = 12.sp, color = Color.White.copy(alpha = 0.85f), lineHeight = 23.sp)
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(sy.medpro.watani.data.tr("${course.lessons?.size ?: 0} درس" + if (locked) " — للمفعّلين" else ""),
                    fontSize = 12.sp, color = GoldAccent, lineHeight = 23.sp
                )
            }
            if (locked) {
                Icon(Icons.Default.Lock, contentDescription = null, tint = GoldAccent, modifier = Modifier.size(20.dp))
            } else {
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = GoldAccent, modifier = Modifier.size(22.dp))
            }
        }
    }
}

@Composable
fun CoursesTopBar(title: String, onBack: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = sy.medpro.watani.data.tr("رجوع"), tint = brandInk())
        }
        Text(sy.medpro.watani.data.tr(title), fontWeight = FontWeight.Bold, fontSize = 17.sp, color = brandInk())
    }
}

/** An open lesson inside the course page: the local file the
 * existing machinery decrypted/built a playback session for. */
private data class OpenLesson(val file: File, val title: String, val isPdf: Boolean, val item: LibraryItem)

/** Everything the course detail body renders from, bundled as
 * one value object (detekt LongParameterList — the same pattern
 * as WidgetSizeBounds in the 1.2.52 detekt round). */
data class CourseDetailUiState(
    val course: Course,
    val lessons: List<CourseLesson>,
    val items: List<LibraryItem>,
    val canAccess: Boolean,
    val fullyDownloaded: Boolean,
    val anyDownloading: Boolean,
    val downloadedCount: Int,
    val downloadingIds: Set<String>,
    val openError: String?
)

@Composable
fun CourseDetailScreen(
    course: Course,
    viewModel: LibraryViewModel,
    onBack: () -> Unit,
    onReaderFullscreenChange: ((Boolean) -> Unit)? = null,
    onRequireActivation: () -> Unit = {}
) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var openLesson by remember { mutableStateOf<OpenLesson?>(null) }
    var openError by remember { mutableStateOf<String?>(null) }
    val isActivated = WorkerActivationApi.isActivated(context)
    val canAccess = CourseLogic.canAccess(course, isActivated)
    val lessons = course.lessons.orEmpty()
    val items = lessons.map { CourseLogic.lessonItem(course, it) }
    val downloadedCount = items.count { viewModel.isItemDownloaded(it) }
    val fullyDownloaded = CourseLogic.isCourseDownloaded(course) { viewModel.isItemDownloaded(it) }
    val anyDownloading = items.any { (it.id ?: "") in state.downloadingIds }

    val opened = openLesson
    if (opened != null) {
        OpenLessonView(
            opened = opened,
            viewModel = viewModel,
            onClose = { openLesson = null },
            onReaderFullscreenChange = onReaderFullscreenChange,
            onOpenLesson = { openLesson = it }
        )
        return
    }

    CourseDetailContent(
        state = CourseDetailUiState(
            course = course,
            lessons = lessons,
            items = items,
            canAccess = canAccess,
            fullyDownloaded = fullyDownloaded,
            anyDownloading = anyDownloading,
            downloadedCount = downloadedCount,
            downloadingIds = state.downloadingIds,
            openError = openError
        ),
        viewModel = viewModel,
        onBack = onBack,
        onRequireActivation = onRequireActivation,
        onOpenLesson = { item, isPdf ->
            scope.launch {
                viewModel.openItem(item).fold(
                    onSuccess = { file -> openLesson = OpenLesson(file, item.title ?: "", isPdf, item) },
                    onFailure = { e -> openError = e.localizedMessage ?: "تعذر فتح الدرس" }
                )
            }
        }
    )
}

// 1.2.71 detekt pass: six inputs are the row's complete state
// (lesson + item + shared view model + the two access outcomes);
// the parameter list is the deliberate Compose threading of the
// paywall callback, accepted as debt in RELEASE_1_2_71.md.
@Suppress("LongParameterList")
@Composable
fun LessonRow(
    lesson: CourseLesson,
    item: LibraryItem,
    viewModel: LibraryViewModel,
    canAccess: Boolean,
    onOpen: (LibraryItem, Boolean) -> Unit,
    onRequireActivation: () -> Unit = {}
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val isPdf = CourseLogic.isPdfLesson(lesson)
    val downloaded = viewModel.isItemDownloaded(item)
    val downloading = (item.id ?: "") in state.downloadingIds
    val progress = state.downloadingProgress[item.id ?: ""]
    val error = state.downloadErrors[item.id ?: ""]
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = libSurface()),
        elevation = CardDefaults.cardElevation(1.dp),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (isPdf) Icons.Default.MenuBook else Icons.Default.PlayCircle,
                contentDescription = null, tint = brandInk(), modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(lesson.title ?: "", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = brandInk())
                Text(sy.medpro.watani.data.tr(when {
                        downloaded -> "محمّل — يفتح بلا إنترنت"
                        downloading -> "جارٍ التحميل…"
                        else -> "غير محمّل"
                    }),
                    fontSize = 11.sp, color = brandInk().copy(alpha = 0.7f)
                )
                if (error != null) {
                    Text(error, fontSize = 11.sp, color = brandInk())
                }
                if (downloading && progress != null) {
                    Spacer(modifier = Modifier.height(4.dp))
                    LinearProgressIndicator(progress = { progress }, color = GoldAccent, modifier = Modifier.fillMaxWidth())
                }
            }
            LessonActionButton(
                canAccess = canAccess,
                downloading = downloading,
                downloaded = downloaded,
                onOpenClick = { onOpen(item, isPdf) },
                onDownloadClick = { viewModel.downloadItem(item) },
                onRequireActivation = onRequireActivation
            )
        }
    }
}

/** Full-screen view of one opened lesson — the unified PDF
 * reader for PDFs, the existing video player for videos.
 * (Extracted from CourseDetailScreen: detekt length/complexity.) */
@Composable
private fun OpenLessonView(
    opened: OpenLesson,
    viewModel: LibraryViewModel,
    onClose: () -> Unit,
    onReaderFullscreenChange: ((Boolean) -> Unit)?,
    onOpenLesson: (OpenLesson) -> Unit = {}
) {
    val context = LocalContext.current
    if (opened.isPdf) {
        PdfViewerScreen(
            PdfViewerArgs(
            pdfFile = opened.file,
            title = opened.title,
            onBack = {
                viewModel.closeItem(opened.item)
                onClose()
                onReaderFullscreenChange?.invoke(false)
            },
            onDeleteCorrupt = {
                viewModel.deleteItem(opened.item)
                onClose()
                onReaderFullscreenChange?.invoke(false)
            },
            onFullscreenChange = onReaderFullscreenChange,
            // (1.2.75, P0-5) Course-lesson progress, like the
            // booklet host (LibraryRoutes.kt): every page turn
            // records under the lesson's catalog id, so the
            // course card and the reading stats share one
            // progress key for this lesson.
            onProgress = { page, total ->
                sy.medpro.watani.data.BookletProgress.record(
                    context, opened.item.id ?: opened.file.absolutePath, page, total
                )
            },
            // A recent entry names only a file, never its lesson
            // — so a recent from ANOTHER lesson cannot be
            // reopened here: opening it with this lesson's item
            // would record its progress under the wrong id and
            // make «delete corrupt» delete the wrong file. Only
            // this lesson's own file reopens with its own item
            // (the recents dialog already jumps inside the
            // current book itself, so this fires only if a future
            // dialog change routes a same-book tap through here);
            // other recents stay ignored rather than opening
            // with the wrong item.
            onOpenRecent = { file, title ->
                if (file.exists() && file.absolutePath == opened.file.absolutePath) {
                    onOpenLesson(
                        OpenLesson(
                            file, title,
                            file.name.endsWith(".pdf", ignoreCase = true),
                            opened.item
                        )
                    )
                }
            }
            )
        )
    } else {
        VideoPlayerScreen(
            VideoPlayerRequest(videoFile = opened.file, title = opened.title),
            onBack = {
                viewModel.closeItem(opened.item)
                onClose()
                onReaderFullscreenChange?.invoke(false)
            },
            onFullscreenChange = onReaderFullscreenChange
        )
    }
}

/** The course page's access/download header: a locked note for
 * non-activated students, the download-all button while anything
 * is missing, or the fully-downloaded row with delete.
 * (Extracted from CourseDetailScreen: detekt length/complexity.) */
@Composable
fun CourseAccessHeader(
    state: CourseDetailUiState,
    onDownloadAll: () -> Unit,
    onDeleteAll: () -> Unit,
    onRequireActivation: () -> Unit = {}
) {
    when {
        // 1.2.71 paywall package: the locked note is no longer a
        // dead end — it offers the payment page directly (the
        // Library model), one tap from the locked course.
        !state.canAccess -> Column {
            Text(sy.medpro.watani.data.tr("هذا الكورس للمفعّلين — فعّل حسابك بكود التفعيل لتحميله ودراسته."),
                fontSize = 13.sp, lineHeight = 19.sp, color = brandInk()
            )
            TextButton(onClick = onRequireActivation) {
                Text(sy.medpro.watani.data.tr("فتح صفحة التفعيل"), fontWeight = FontWeight.Bold, color = brandInk())
            }
        }
        !state.fullyDownloaded -> Button(
            onClick = onDownloadAll,
            enabled = !state.anyDownloading,
            colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
            modifier = Modifier.fillMaxWidth()
        ) {
            if (state.anyDownloading) {
                CircularProgressIndicator(color = Color.White, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(sy.medpro.watani.data.tr("جارٍ تحميل الكورس… (${state.downloadedCount} من ${state.items.size})"))
            } else {
                Text(sy.medpro.watani.data.tr(if (state.downloadedCount > 0) "إكمال تحميل الكورس (${state.downloadedCount} من ${state.items.size})" else "تحميل الكورس كاملًا"))
            }
        }
        else -> Row(verticalAlignment = Alignment.CenterVertically) {
            Text(sy.medpro.watani.data.tr("الكورس محمّل بالكامل — يعمل بلا إنترنت"), fontSize = 13.sp, color = brandInk(), modifier = Modifier.weight(1f))
            TextButton(onClick = onDeleteAll) {
                Text(sy.medpro.watani.data.tr("حذف الكورس"), color = brandInk())
            }
        }
    }
}

/** A lesson row's trailing action: lock, spinner, open, or
 * download. (Extracted from LessonRow: detekt complexity.) */
// LongParameterList: see the LessonRow note above (1.2.71).
@Suppress("LongParameterList")
@Composable
private fun LessonActionButton(
    canAccess: Boolean,
    downloading: Boolean,
    downloaded: Boolean,
    onOpenClick: () -> Unit,
    onDownloadClick: () -> Unit,
    onRequireActivation: () -> Unit = {}
) {
    when {
        // 1.2.71 paywall package: the lock is a button — tapping
        // it opens the payment page instead of doing nothing.
        !canAccess -> IconButton(onClick = onRequireActivation) {
            Icon(Icons.Default.Lock, contentDescription = sy.medpro.watani.data.tr("مقفل — فتح صفحة التفعيل"), tint = brandInk(), modifier = Modifier.size(18.dp))
        }
        downloading -> CircularProgressIndicator(color = brandInk(), modifier = Modifier.size(20.dp))
        downloaded -> Button(
            onClick = onOpenClick,
            colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary)
        ) { Text(sy.medpro.watani.data.tr("فتح")) }
        else -> Button(
            onClick = onDownloadClick,
            colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary)
        ) { Text(sy.medpro.watani.data.tr("تحميل")) }
    }
}
