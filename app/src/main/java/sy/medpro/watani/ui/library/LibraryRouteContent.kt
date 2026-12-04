package sy.medpro.watani.ui.library

import androidx.compose.runtime.Composable
import sy.medpro.watani.ui.PremiumListSkeleton

// Wave 5 cluster 5 batch 5.2 detekt cure: LibraryScreen's route
// dispatch, extracted from the host (same package) in the
// original priority order — concepts routes, courses routes,
// envelope loading, envelope error, booklet reader, video
// reader, entries, video routes. The branch bodies are the
// route children of LibraryRoutes.kt, verbatim.

@Composable
internal fun LibraryRouteContent(
    route: LibraryRoute,
    input: LibraryRouteInput,
    onNavigate: (LibraryRoute) -> Unit,
    onReaderFullscreenChange: ((Boolean) -> Unit)?
) {
    if (!libraryPriorityRoute(route, input, onNavigate)) {
        libraryMainRoute(route, input, onNavigate, onReaderFullscreenChange)
    }
}

// The routes that outrank the envelope: concepts, courses, and
// the envelope's own loading/error states. Returns true when
// the route was resolved here.
@Composable
internal fun libraryPriorityRoute(
    route: LibraryRoute,
    input: LibraryRouteInput,
    onNavigate: (LibraryRoute) -> Unit
): Boolean {
    val holder = input.holder
    val state = input.vmState
    val conceptState = input.concepts.conceptState
    when {
        route.isConceptsRoute() ->
            LibraryConceptsRoute(
                route = route,
                conceptState = conceptState,
                onNavigate = onNavigate,
                onOpenQuestionById = input.callbacks.onOpenQuestionById
            )
        route.isCoursesRoute() ->
            LibraryCoursesRoute(
                route = route,
                courses = holder.courses,
                holder = holder,
                callbacks = input.callbacks,
                onNavigate = onNavigate
            )
        state.isLoading && state.library == null -> {
            // Premium skeleton (1.2.48, item 10a): only while the
            // envelope is genuinely absent (library == null); an
            // installed library renders from cache with no skeleton.
            PremiumListSkeleton(caption = "جاري تحميل المكتبة...")
        }
        state.error != null && state.library == null ->
            LibraryErrorContent(
                error = state.error,
                conceptState = conceptState,
                panel = conceptsPanelOf(
                    input.concepts.conceptsDownloadState, holder.context
                ),
                onNavigate = onNavigate,
                onRetry = { holder.viewModel.loadLibrary() }
            )
        else -> return false
    }
    return true
}

// The content routes under an envelope that loaded: booklet
// reader, video reader, entries, video routes.
@Composable
internal fun libraryMainRoute(
    route: LibraryRoute,
    input: LibraryRouteInput,
    onNavigate: (LibraryRoute) -> Unit,
    onReaderFullscreenChange: ((Boolean) -> Unit)?
) {
    val holder = input.holder
    when {
        holder.currentBooklet != null ->
            LibraryBookletReader(
                booklet = holder.currentBooklet!!,
                holder = holder,
                onReaderFullscreenChange = onReaderFullscreenChange
            )
        holder.currentReader != null ->
            LibraryVideoReader(
                reader = holder.currentReader!!,
                onBack = {
                    val reader = holder.currentReader
                    if (reader != null) {
                        holder.viewModel.closeItem(reader.item)
                        holder.currentReader = null
                        onReaderFullscreenChange?.invoke(false)
                    }
                },
                onReaderFullscreenChange = onReaderFullscreenChange
            )
        route == LibraryRoute.Entries ->
            LibraryEntriesContent(
                holder = holder,
                input = LibraryEntriesInput(
                    subjectsWithVideos = input.subjectsWithVideos,
                    conceptState = input.concepts.conceptState,
                    panel = conceptsPanelOf(
                        input.concepts.conceptsDownloadState, holder.context
                    )
                ),
                callbacks = input.callbacks,
                onNavigate = onNavigate
            )
        else ->
            LibraryVideosContent(
                holder = holder,
                vmState = input.vmState,
                subjectsWithVideos = input.subjectsWithVideos,
                activeSubject = input.activeSubject,
                onNavigate = onNavigate
            )
    }
}
