package sy.medpro.watani.ui.library

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LibraryBooks
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import sy.medpro.watani.data.BookletCatalog
import sy.medpro.watani.data.BookletDownloadManager
import sy.medpro.watani.data.BookletProgress
import sy.medpro.watani.data.ConceptsPackManager
import sy.medpro.watani.data.LibraryItem
import sy.medpro.watani.data.LibrarySubject
import sy.medpro.watani.ui.concepts.rememberConceptUnits
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.MaroonDeep
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.NotoKufiFontFamily
import sy.medpro.watani.ui.theme.NotoSansArabicFontFamily

data class LibraryReaderState(
    val item: LibraryItem,
    val file: java.io.File?,
    val url: String?,
    val subtitleFile: java.io.File? = null,
    val subtitleUrl: String? = null
)

/** An open booklet reader (build 1.2.37): the local PDF file, the
 * chapter title shown in the reader bar, and the catalog path the
 * reading progress is recorded under. */
data class BookletReaderState(
    val file: java.io.File,
    val title: String,
    val path: String
)

/** Library tab navigation (1.2.14, doctor's order): the tab opens
 * on ENTRIES — parallel section entries like the old books entry:
 * «الفيديوهات» opens the video list, «ادرس مع ميد برو» opens the
 * concepts subjects/topics/unit chain. (Build 1.2.21: the videos
 * entry still renders only when videos exist, but the concepts
 * entry ALWAYS renders one of its three cards — see
 * conceptsCardKind.)
 * Build 1.2.37: the videos path is now a two-step drill-in —
 * Videos is the subjects GRID (design 01) and Subject is one
 * subject's page (design 02); system back walks Subject → Videos
 * → Entries. */
internal sealed interface LibraryRoute {
    object Entries : LibraryRoute
    object Videos : LibraryRoute
    data class Subject(val subjectId: String) : LibraryRoute
    object ConceptsSubjects : LibraryRoute
    data class ConceptsTopics(val subject: String) : LibraryRoute
    data class ConceptsUnit(val unitId: String) : LibraryRoute
    // Build 1.2.53: server-published courses (courses.json).
    object Courses : LibraryRoute
    data class CourseDetail(val courseId: String) : LibraryRoute
}

/** Back-navigation fix (1.2.22): the library route is saveable, so
 * leaving the tab's composition (a bank question opened from a
 * concept unit, a tab switch) no longer dumps the student back on
 * the Entries start — the route they left is restored as-is. The
 * payload separator is a control character that cannot appear in
 * subject names or unit ids. */
private val LibraryRouteSaver = androidx.compose.runtime.saveable.Saver<LibraryRoute, String>(
    save = { route ->
        when (route) {
            LibraryRoute.Entries -> "entries"
            LibraryRoute.Videos -> "videos"
            is LibraryRoute.Subject -> "subject\u0001" + route.subjectId
            LibraryRoute.ConceptsSubjects -> "subjects"
            is LibraryRoute.ConceptsTopics -> "topics\u0001" + route.subject
            is LibraryRoute.ConceptsUnit -> "unit\u0001" + route.unitId
            LibraryRoute.Courses -> "courses"
            is LibraryRoute.CourseDetail -> "course\u0001" + route.courseId
        }
    },
    restore = { value ->
        when {
            value == "videos" -> LibraryRoute.Videos
            value.startsWith("subject\u0001") -> LibraryRoute.Subject(value.removePrefix("subject\u0001"))
            value == "courses" -> LibraryRoute.Courses
            value.startsWith("course\u0001") -> LibraryRoute.CourseDetail(value.removePrefix("course\u0001"))
            value == "subjects" -> LibraryRoute.ConceptsSubjects
            value.startsWith("topics\u0001") -> LibraryRoute.ConceptsTopics(value.removePrefix("topics\u0001"))
            value.startsWith("unit\u0001") -> LibraryRoute.ConceptsUnit(value.removePrefix("unit\u0001"))
            else -> LibraryRoute.Entries
        }
    }
)

/** Stable route key of a subject: its catalog id, else its name. */
internal fun LibrarySubject.routeKey(): String =
    id?.takeIf { it.isNotBlank() } ?: name?.takeIf { it.isNotBlank() } ?: ""

/** Distinct non-blank booklet paths of a video list, in order. */
internal fun List<LibraryItem>.bookletPaths(): List<String> =
    mapNotNull { it.booklet?.takeIf { p -> p.isNotBlank() } }.distinct()

// Build 1.2.66 — the onOpenDavidson parameter opens the Davidson
// course section. The course's only entry is its card in this
// screen's Entries list (the bottom-bar tab is gone); MainActivity
// routes the callback through the owner-aware requestTab gate.
@OptIn(ExperimentalMaterial3Api::class)
@Suppress("LongParameterList") // 1.2.73-private: one callback per section.
@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel = viewModel(),
    onReaderFullscreenChange: ((Boolean) -> Unit)? = null,
    onOpenQuestionById: (String) -> Unit = {},
    onOpenDavidson: () -> Unit = {},
    onOpenWadih: () -> Unit = {},
    onRequireActivation: () -> Unit = {}
) {
    // Team 1 (entry-activation): the Library is gated again per the
    // 30 Oct entry spec — Questions + Library require activation, all
    // other sections are free. Enforcement is the bottom-tab gate in
    // MainActivity (requestTab) plus the fetch-layer switch in
    // WorkerActivationApi (library.json + books/ via the Worker gateway);
    // this screen itself renders whatever the repository returns.
    // (The 28 Oct "library is free" note above is superseded.)
    val state by viewModel.state.collectAsStateWithLifecycle()
    var libraryRoute by androidx.compose.runtime.saveable.rememberSaveable(stateSaver = LibraryRouteSaver) {
        mutableStateOf<LibraryRoute>(LibraryRoute.Entries)
    }
    val holder = rememberLibraryScreenState(viewModel)
    // The pack state loads cache-first (rememberConceptUnits): an
    // installed pack is usable fully offline, and the entries list
    // ALWAYS renders one concepts card (entry / download /
    // unverified — conceptsCardKind), never silence (1.2.21 fix).
    val conceptState = rememberConceptUnits(holder.conceptsRefreshKey)
    // «ادرس مع ميد برو» explicit pack download/update: since
    // 1.2.21 the download runs in ConceptsPackManager (process
    // scope, shared StateFlow). Leaving the Library tab no longer
    // cancels it; coming back shows its progress/completion as it
    // is. A finished download bumps the refresh key so the pack
    // state reloads from disk.
    val conceptsDownloadState by ConceptsPackManager.state.collectAsStateWithLifecycle()
    val callbacks = LibraryScreenCallbacks(
        onOpenQuestionById, onOpenDavidson, onOpenWadih, onRequireActivation, onReaderFullscreenChange
    )
    val conceptsInput = LibraryConceptsInput(conceptState, conceptsDownloadState)
    LibraryScreenBackAndEffects(
        holder, state, conceptsInput,
        LibraryScreenNav(libraryRoute, { libraryRoute = it }, onReaderFullscreenChange)
    )

    val subjectsWithVideos = subjectsWithVideosOf(state)
    val activeSubject = activeSubjectOf(libraryRoute, subjectsWithVideos)

    // Route resolution in the original priority order
    // (concepts -> courses -> loading -> error -> booklet
    // reader -> video reader -> entries -> videos) lives in
    // LibraryRouteContent (LibraryRoutes.kt).
    LibraryRouteContent(
        route = libraryRoute,
        input = LibraryRouteInput(holder, state, conceptsInput, subjectsWithVideos, activeSubject, callbacks),
        onNavigate = { libraryRoute = it },
        onReaderFullscreenChange = onReaderFullscreenChange
    )
}

// =====================================================================
// Subjects grid (design 01, build 1.2.37)
// =====================================================================

/** The library search field shared by the grid and the subject
 * page: a white rounded field; matching is a plain `contains` on
 * the trimmed query, Latin-case-insensitive (documented
 * simplification of the 1.2.37 spec). */
@Composable
internal fun LibrarySearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier
) {
    // Tablet 1.2.75: the search field is capped at 560 dp and
    // centred instead of stretching across a tablet.
    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        singleLine = true,
        placeholder = {
            Text(
                placeholder, fontFamily = NotoSansArabicFontFamily,
                fontSize = 13.sp, color = libMutedStrong()
            )
        },
        leadingIcon = {
            Icon(Icons.Default.Search, contentDescription = null, tint = libAccentText(), modifier = Modifier.size(20.dp))
        },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(Icons.Default.Close, contentDescription = "مسح البحث", tint = libMuted(), modifier = Modifier.size(18.dp))
                }
            }
        },
        shape = RoundedCornerShape(16.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = libSurface(),
            unfocusedContainerColor = libSurface(),
            focusedBorderColor = LibColors.Gold,
            unfocusedBorderColor = libLine(),
            focusedTextColor = libInk(),
            unfocusedTextColor = libInk()
        ),
        modifier = Modifier.fillMaxWidth().widthIn(max = 560.dp)
    )
    }
}

@Composable
internal fun SubjectsGridScreen(
    subjects: List<LibrarySubject>,
    onBackToEntries: () -> Unit,
    onOpenSubject: (String) -> Unit
) {
    var searchOpen by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var query by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    val trimmedQuery = query.trim()
    val searching = searchOpen && trimmedQuery.isNotEmpty()

    val totalVideos = subjects.sumOf { it.videos?.size ?: 0 }
    val totalBooklets = subjects.flatMap { it.videos.orEmpty() }.bookletPaths().size
    // Flat cross-subject results: (subject, video) pairs whose title
    // matches; a tap opens the video's subject page.
    val results = if (searching) {
        subjects.flatMap { subject ->
            subject.videos.orEmpty()
                .filter { it.title?.contains(trimmedQuery, ignoreCase = true) == true }
                .map { subject to it }
        }
    } else {
        emptyList()
    }

    // Tablet pass (1.2.68): subject grid widens by columns, never
    // by stretching the two phone tiles.
    val subjectColumns = sy.medpro.watani.ui.gridColumns()

    SubjectsGridList(
        subjects = subjects,
        data = SubjectsGridData(
            search = SubjectsGridSearchState(
                searchOpen = searchOpen,
                query = query,
                searching = searching,
                results = results
            ),
            totalVideos = totalVideos,
            totalBooklets = totalBooklets,
            subjectColumns = subjectColumns
        ),
        callbacks = SubjectsGridCallbacks(
            onBackToEntries = onBackToEntries,
            onOpenSubject = onOpenSubject,
            onQueryChange = { query = it },
            onToggleSearch = {
                searchOpen = !searchOpen
                if (!searchOpen) query = ""
            }
        )
    )
}

@Composable
internal fun SummaryStat(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            value,
            fontFamily = NotoKufiFontFamily, fontWeight = FontWeight.Bold,
            fontSize = 25.sp, color = LibColors.GoldSoft, lineHeight = 30.sp
        )
        Text(
            label,
            fontFamily = NotoSansArabicFontFamily,
            fontSize = 12.sp, color = Color.White.copy(alpha = 0.85f)
        )
    }
}

// =====================================================================
// Subject page (design 02, build 1.2.37)
// =====================================================================

internal enum class SubjectFilter { ALL, DOWNLOADED, WITH_BOOKLET }

@Composable
internal fun SubjectVideosScreen(
    state: SubjectVideosState,
    viewModel: LibraryViewModel,
    callbacks: SubjectVideosCallbacks
) {
    val context = LocalContext.current
    val subject = state.subject
    val subjectKey = subject.routeKey()
    val videos = subject.videos.orEmpty()
    val ui = remember(subjectKey) { SubjectVideosUiState() }

    // Booklet catalog lookups for this subject, computed once per
    // envelope list: chapter number per video (the sort key) and
    // chapter metadata per booklet path (strip title / page chip).
    // 1.2.70 M14: IfWarmed accessors only (no asset parse during
    // composition); warmState in the remember keys re-computes the
    // lookups the moment the IO warm-up lands.
    val catalogWarm by BookletCatalog.warmState.collectAsStateWithLifecycle()
    val chapters = remember(subjectKey, videos, catalogWarm) {
        videos.associate { item ->
            val id = item.id
            (id ?: "") to (if (id.isNullOrBlank()) null else BookletCatalog.chapterForVideoIfWarmed(id))
        }
    }
    val bookletMetas = remember(subjectKey, videos, catalogWarm) {
        videos.bookletPaths().associateWith { BookletCatalog.metaIfWarmed(it) }
    }
    LaunchedEffect(subjectKey) {
        val paths = videos.bookletPaths()
        if (paths.isNotEmpty()) BookletDownloadManager.refresh(context, paths)
    }
    val bookletStates by BookletDownloadManager.states.collectAsStateWithLifecycle()
    val readingFractions by BookletProgress.flow.collectAsStateWithLifecycle()

    val groups = subjectVideoGroups(videos, ui.filter, ui.query.trim(), viewModel, chapters)
    val rowState = SubjectVideosRowState(
        viewModel = viewModel,
        downloads = SubjectDownloadMaps(
            state.downloadingIds, state.downloadingProgress, state.downloadErrors
        ),
        booklets = SubjectBookletMaps(bookletMetas, bookletStates, readingFractions),
        context = context,
        subjectName = subject.name
    )
    SubjectVideosList(
        ui = ui,
        subject = subject,
        groups = groups,
        rowState = rowState,
        callbacks = callbacks
    )
}

/**
 * Build 1.2.66 — the Davidson course entry card in the Library's
 * Entries list, in the same identity as the videos/courses entry
 * cards (deep-maroon card, gold icon and arrow). It is composed
 * ONLY when DavidsonAccess grants the signed-in account
 * visibility (owner-only while the section switch is HIDDEN);
 * the gate lives in [LibraryScreen], this card is the pure
 * visual + click surface the layer-3 test composes.
 */
@Composable
fun DavidsonEntryCard(onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        colors = CardDefaults.cardColors(containerColor = MaroonDeep),
        elevation = CardDefaults.cardElevation(2.dp),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.MenuBook,
                contentDescription = null,
                tint = GoldAccent,
                modifier = Modifier.size(30.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "كورس دافيدسون",
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = Color.White
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    "Davidson التفاعلي — وحدات بترتيب فصول الكتاب، كتيّب لكل فصل واختبار خروج، يعمل بلا إنترنت",
                    fontSize = 12.sp,
                    color = Color.White.copy(alpha = 0.85f),
                    lineHeight = 17.sp
                )
            }
            Icon(
                Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                tint = GoldAccent,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

/** Wadih Pediatrics course entry (1.2.73-private): mirrors
 * [DavidsonEntryCard] — same maroon/gold card, shown only when
 * WadihAccess grants visibility (owner-only while HIDDEN). */
@Composable
fun WadihEntryCard(onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        colors = CardDefaults.cardColors(containerColor = MaroonDeep),
        elevation = CardDefaults.cardElevation(2.dp),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.MenuBook,
                contentDescription = null,
                tint = GoldAccent,
                modifier = Modifier.size(30.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "كورس الواضح في طب الأطفال",
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = Color.White
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    "الواضح في طب الأطفال التفاعلي — وحدات بترتيب فصول الكتاب، واختبار خروج، يعمل بلا إنترنت",
                    fontSize = 12.sp,
                    color = Color.White.copy(alpha = 0.85f),
                    lineHeight = 17.sp
                )
            }
            Icon(
                Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                tint = GoldAccent,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

/** Build 1.2.80 — the LOCKED course entry card: the same
 * maroon/gold card as [DavidsonEntryCard]/[WadihEntryCard],
 * rendered when the section switch is HIDDEN for this account
 * (a non-owner student) instead of hiding the course entirely.
 * Display-only: no arrow, no content opens — the tap routes to
 * the screen's existing activation prompt ([onRequireActivation],
 * the same callback the videos entry uses for NEEDS_ACTIVATION)
 * and touches no gate. */
@Suppress("LongMethod") // the ConceptsEntryCard precedent: one
// card, one cohesive visual unit in the library design language.
@Composable
fun LockedCourseEntryCard(
    title: String,
    subtitle: String,
    onRequireActivation: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onRequireActivation() },
        colors = CardDefaults.cardColors(containerColor = MaroonDeep),
        elevation = CardDefaults.cardElevation(2.dp),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.MenuBook,
                    contentDescription = null,
                    tint = GoldAccent,
                    modifier = Modifier.size(30.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        title,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        subtitle,
                        fontSize = 12.sp,
                        color = Color.White.copy(alpha = 0.85f),
                        lineHeight = 17.sp
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(99.dp))
                    .background(GoldAccent.copy(alpha = 0.18f))
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.Lock,
                        contentDescription = null,
                        tint = GoldAccent,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        "يُفتح بالتفعيل",
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = GoldAccent
                    )
                }
            }
        }
    }
}

/** The Library empty state (unchanged from 1.2.13): shown when
 * neither section has content on the device yet. */
@Composable
internal fun LibraryEmptyState(onReload: () -> Unit) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(24.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = GoldAccent.copy(alpha = 0.18f),
                modifier = Modifier.size(96.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.LibraryBooks, null,
                        tint = if (sy.medpro.watani.ui.theme.wataniDarkTheme()) GoldAccent else sy.medpro.watani.ui.theme.brandInk(),
                        modifier = Modifier.size(48.dp)
                    )
                }
            }
            Text(
                "لا يوجد محتوى بعد",
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            Text(
                "سيظهر هنا عند إضافة فيديوهات جديدة",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.8f),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            Button(
                onClick = onReload,
                colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.height(48.dp)
            ) {
                Text("إعادة التحميل")
            }
            Text(
                "اسحب للأسفل للتحقق من جديد",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
            )
        }
    }
}
