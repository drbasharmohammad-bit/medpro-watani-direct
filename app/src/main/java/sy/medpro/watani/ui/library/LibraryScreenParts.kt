package sy.medpro.watani.ui.library

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import sy.medpro.watani.data.BookletCatalog
import sy.medpro.watani.data.BookletDownloadManager
import sy.medpro.watani.data.BookletProgress
import sy.medpro.watani.data.ConceptsPackDownloadState
import sy.medpro.watani.data.LibrarySubject
import sy.medpro.watani.data.CourseCatalog
import sy.medpro.watani.data.CoursesRepository
import sy.medpro.watani.data.WataniRepository
import sy.medpro.watani.ui.concepts.ConceptUnitsState

// Wave 5 cluster 5 batch 5.2: LibraryScreen's local state, its
// lifecycle/download effects and its back handlers, split out
// of LibraryScreen.kt (same package); the route branches live
// in LibraryRoutes.kt. Verbatim moves; behaviour unchanged
// (the two courses effects below now also run while a concepts
// route is open — they only warm the booklet catalog and
// refresh the courses catalog cache, neither of which is
// visible on the concepts routes).

internal class LibraryScreenState(
    val context: Context,
    val viewModel: LibraryViewModel,
    val coursesRepo: CoursesRepository
) {
    var conceptsRefreshKey by mutableIntStateOf(0)
    var conceptsImagesComplete by mutableStateOf<Boolean?>(null)
    var conceptsImagesCheckKey by mutableStateOf("")
    var isRefreshing by mutableStateOf(false)
    // Reader state, declared up-front so it survives moving between
    // the entries screen and the video routes.
    var currentReader by mutableStateOf<LibraryReaderState?>(null)
    // Booklet state (1.2.37): the open booklet reader and the open
    // booklet bottom sheet, hoisted beside the video reader so the
    // back chain can order them (booklet closes first).
    var currentBooklet by mutableStateOf<BookletReaderState?>(null)
    var bookletSheet by mutableStateOf<BookletSheetRequest?>(null)
    var openError by mutableStateOf<String?>(null)
    var coursesCatalog by mutableStateOf<CourseCatalog?>(null)

    val courses get() = coursesCatalog?.courses.orEmpty().filter { !it.id.isNullOrBlank() }
}

@Composable
internal fun rememberLibraryScreenState(viewModel: LibraryViewModel): LibraryScreenState {
    val context = LocalContext.current
    val coursesRepo = remember { CoursesRepository(context) }
    val state = remember {
        LibraryScreenState(context, viewModel, coursesRepo).also {
            it.coursesCatalog = coursesRepo.cachedCatalog()
        }
    }
    return state
}

// The screen's callbacks, bundled so the route children stay
// under the parameter threshold.
internal class LibraryScreenCallbacks(
    val onOpenQuestionById: (String) -> Unit,
    val onOpenDavidson: () -> Unit,
    val onOpenWadih: () -> Unit,
    val onRequireActivation: () -> Unit,
    val onReaderFullscreenChange: ((Boolean) -> Unit)?
)

// The concepts-pack values the entries/error branches render,
// bundled for the same reason.
internal class ConceptsImagesState(
    val done: Int,
    val total: Int,
    val remaining: Int
)

internal class ConceptsPanelState(
    val downloading: Boolean,
    val progress: Float,
    val failed: Boolean,
    val images: ConceptsImagesState,
    val onDownloadClick: () -> Unit
) {
    val imagesDone: Int get() = images.done
    val imagesTotal: Int get() = images.total
    val imagesRemaining: Int get() = images.remaining
}

internal fun conceptsPanelOf(
    state: ConceptsPackDownloadState,
    context: Context
): ConceptsPanelState = ConceptsPanelState(
    downloading = state.downloading,
    progress = state.progress,
    failed = state.failed && !state.downloading,
    images = ConceptsImagesState(
        done = state.imagesDone,
        total = state.imagesTotal,
        remaining = state.imagesRemaining
    ),
    onDownloadClick = { sy.medpro.watani.data.ConceptsPackManager.startDownload(context) }
)

@Composable
internal fun LibraryScreenEffects(
    holder: LibraryScreenState,
    vmState: LibraryUiState,
    conceptsDownloadState: ConceptsPackDownloadState
) {
    // «ادرس مع ميد برو» pack check (1.2.14 fix): the refresh key
    // bumps on every lifecycle resume while this screen is
    // composed and on every pull-to-refresh, and
    // rememberConceptUnits re-runs its cache-first check for each
    // bump. Build 1.2.21: a bump re-reads the local cache and
    // re-runs ONLY the light manifest status check — it starts,
    // restarts and cancels NOTHING.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        // The observer receives a synthetic ON_RESUME the moment it
        // is added to an already-resumed lifecycle — swallow that
        // first one (the initial load is already running) so a real
        // download is never cancelled by its own re-trigger.
        var resumedOnce = false
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                if (resumedOnce) holder.conceptsRefreshKey++ else resumedOnce = true
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    // A finished pack download bumps the refresh key so the pack
    // state reloads from disk.
    LaunchedEffect(conceptsDownloadState.completedRuns) {
        if (conceptsDownloadState.completedRuns > 0) holder.conceptsRefreshKey++
    }
    LaunchedEffect(vmState.isLoading) {
        if (!vmState.isLoading) holder.isRefreshing = false
    }
    // Booklet plumbing (1.2.37): seed the reading-progress store
    // and refresh the download states for every booklet the loaded
    // envelope links, so strips and sheets render their true state
    // on first paint.
    LaunchedEffect(vmState.library) {
        val envelope = vmState.library ?: return@LaunchedEffect
        BookletProgress.seed(holder.context)
        val paths = envelope.subjects.orEmpty()
            .flatMap { it.videos.orEmpty() }
            .bookletPaths()
        if (paths.isNotEmpty()) BookletDownloadManager.refresh(holder.context, paths)
    }
    LibraryCoursesEffects(holder)
}

// Build 1.2.53: the courses catalog (cache-first from
// CoursesRepository) — 1.2.70 M14 also warms the booklet
// catalog on IO at the first entry into the library section.
@Composable
internal fun LibraryCoursesEffects(holder: LibraryScreenState) {
    LaunchedEffect(Unit) {
        BookletCatalog.warmUp(holder.context)
    }
    LaunchedEffect(Unit) {
        holder.coursesRepo.refreshCatalog()?.let { holder.coursesCatalog = it }
    }
}

// Build 1.2.71 (doctor's-device fix): are the installed pack's
// clinical images actually ALL on the device? Computed ONCE per
// distinct pack state per Library visit — never per
// recomposition. Until it has run, the card decision treats
// images as complete, so the completion card can only appear on
// a proven `false`.
@Composable
internal fun LibraryImagesEffect(
    holder: LibraryScreenState,
    conceptState: ConceptUnitsState,
    completedRuns: Int
) {
    LaunchedEffect(conceptState.units, completedRuns) {
        val units = conceptState.units
        if (units.isNotEmpty()) {
            val key = "${units.size}|${units.first().id}|${units.last().id}|" +
                completedRuns
            if (key != holder.conceptsImagesCheckKey) {
                holder.conceptsImagesCheckKey = key
                holder.conceptsImagesComplete =
                    withContext(Dispatchers.IO) {
                        WataniRepository(holder.context)
                            .conceptImagesComplete(units)
                    }
            }
        }
    }
}

@Composable
internal fun LibraryBackHandlers(
    libraryRoute: LibraryRoute,
    holder: LibraryScreenState,
    onNavigate: (LibraryRoute) -> Unit,
    onReaderFullscreenChange: ((Boolean) -> Unit)?
) {
    // System back from the subjects grid returns to the section
    // entries (the concepts sub-screens register their own back
    // handlers while composed and take precedence then).
    BackHandler(enabled = libraryRoute == LibraryRoute.Videos) {
        onNavigate(LibraryRoute.Entries)
    }
    // System back from a subject page returns to the subjects grid.
    BackHandler(enabled = libraryRoute is LibraryRoute.Subject) {
        onNavigate(LibraryRoute.Videos)
    }
    // Build 1.2.53: courses back chain — detail → list → entries.
    BackHandler(enabled = libraryRoute == LibraryRoute.Courses) {
        onNavigate(LibraryRoute.Entries)
    }
    BackHandler(enabled = libraryRoute is LibraryRoute.CourseDetail) {
        onNavigate(LibraryRoute.Courses)
    }
    // Back-navigation fix (1.2.22): system back while a video is
    // playing closes the READER first (one step — the same as the
    // player's own top-bar back). Composed after the Videos
    // handler so it takes precedence while a reader is open; the
    // player's own fullscreen handler is composed later still and
    // keeps winning in fullscreen.
    BackHandler(enabled = holder.currentReader != null) {
        val reader = holder.currentReader
        if (reader != null) {
            holder.viewModel.closeItem(reader.item)
            holder.currentReader = null
            onReaderFullscreenChange?.invoke(false)
        }
    }
    // Booklet reader back (1.2.37): composed after the video-reader
    // handler, so an open booklet closes before anything else.
    BackHandler(enabled = holder.currentBooklet != null) {
        holder.currentBooklet = null
        onReaderFullscreenChange?.invoke(false)
    }
}

// Route-kind predicates of the host dispatch: the branch
// conditions of LibraryRouteContent, named so the dispatch
// itself stays a flat priority list.
internal fun LibraryRoute.isConceptsRoute(): Boolean =
    this is LibraryRoute.ConceptsSubjects ||
        this is LibraryRoute.ConceptsTopics ||
        this is LibraryRoute.ConceptsUnit

internal fun LibraryRoute.isCoursesRoute(): Boolean =
    this is LibraryRoute.Courses || this is LibraryRoute.CourseDetail

/** Stable route key of a subject: its catalog id, else its name. */
internal fun LibrarySubject.routeKey(): String =
    id?.takeIf { it.isNotBlank() } ?: name?.takeIf { it.isNotBlank() } ?: ""

// Everything the route dispatch reads, bundled so the host
// stays a slim caller (the concepts pair travels together).
internal class LibraryConceptsInput(
    val conceptState: ConceptUnitsState,
    val conceptsDownloadState: ConceptsPackDownloadState
)

internal class LibraryRouteInput(
    val holder: LibraryScreenState,
    val vmState: LibraryUiState,
    val concepts: LibraryConceptsInput,
    val subjectsWithVideos: List<LibrarySubject>,
    val activeSubject: LibrarySubject?,
    val callbacks: LibraryScreenCallbacks
)

// The entries list's content inputs, bundled so both the
// entries content and its items builder stay under the
// parameter threshold.
internal class LibraryEntriesInput(
    val subjectsWithVideos: List<LibrarySubject>,
    val conceptState: ConceptUnitsState,
    val panel: ConceptsPanelState
)

// Build 1.2.53: the videos section switch (defaults to ACTIVATED
// == today's behaviour inside the activation-gated library).
internal fun onVideosEntryClick(
    context: android.content.Context,
    holder: LibraryScreenState,
    callbacks: LibraryScreenCallbacks,
    onNavigate: (LibraryRoute) -> Unit
) {
    when (sy.medpro.watani.data.SectionSwitchStore.decision(
        context,
        sy.medpro.watani.data.SectionKey.VIDEOS,
        sy.medpro.watani.data.WorkerActivationApi.isActivated(context)
    )) {
        sy.medpro.watani.data.SectionSwitches.EntryDecision.ALLOW ->
            onNavigate(LibraryRoute.Videos)
        sy.medpro.watani.data.SectionSwitches.EntryDecision.LOCKED ->
            holder.openError = sy.medpro.watani.data.SectionSwitches.LOCKED_MESSAGE
        // 1.2.71 paywall package: NEEDS_ACTIVATION
        // opens the payment page (the Library
        // model — this very section's tab gate),
        // never a message-only dead end.
        sy.medpro.watani.data.SectionSwitches.EntryDecision.NEEDS_ACTIVATION ->
            callbacks.onRequireActivation()
    }
}
