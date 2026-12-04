package sy.medpro.watani.ui.library

import androidx.compose.runtime.Composable
import sy.medpro.watani.data.LibrarySubject

// Wave 5 cluster 5 batch 5.2 detekt cure: LibraryScreen's
// navigation bundle, its effects/back-handler wiring and its
// two derived values, split out of the host (same package) so
// the host stays under the method-length threshold. Verbatim
// moves; behaviour unchanged.

// The host's current route plus its two navigation callbacks.
internal class LibraryScreenNav(
    val route: LibraryRoute,
    val onNavigate: (LibraryRoute) -> Unit,
    val onReaderFullscreenChange: ((Boolean) -> Unit)?
)

// The host's effects and back handlers, wired in the original
// order (screen effects, images effect, back handlers).
@Composable
internal fun LibraryScreenBackAndEffects(
    holder: LibraryScreenState,
    vmState: LibraryUiState,
    concepts: LibraryConceptsInput,
    nav: LibraryScreenNav
) {
    LibraryScreenEffects(holder, vmState, concepts.conceptsDownloadState)
    LibraryImagesEffect(holder, concepts.conceptState, concepts.conceptsDownloadState.completedRuns)
    LibraryBackHandlers(
        libraryRoute = nav.route,
        holder = holder,
        onNavigate = nav.onNavigate,
        onReaderFullscreenChange = nav.onReaderFullscreenChange
    )
}

// The subjects that carry videos, in envelope order.
internal fun subjectsWithVideosOf(vmState: LibraryUiState): List<LibrarySubject> =
    vmState.library?.subjects.orEmpty()
        .filter { !it.videos.isNullOrEmpty() }

// Subjects grid (design 01) — also the fallback when a saved
// Subject route names a subject a refresh has since removed.
internal fun activeSubjectOf(
    route: LibraryRoute,
    subjectsWithVideos: List<LibrarySubject>
): LibrarySubject? = (route as? LibraryRoute.Subject)?.let { subjectRoute ->
    subjectsWithVideos.firstOrNull { it.routeKey() == subjectRoute.subjectId }
}
