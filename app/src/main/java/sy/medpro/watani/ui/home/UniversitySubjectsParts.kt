package sy.medpro.watani.ui.home

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import sy.medpro.watani.data.ManifestFileEntry

/** The subject rows of [UniversitySubjectsScreen] (detekt cure,
 * batch 5.3 follow-up): the per-entry pair verdict and the
 * section card, verbatim from the host. */
internal fun LazyListScope.universitySubjectItems(
    state: UniversitySubjectsState,
    univFiles: Map<String, ManifestFileEntry>,
    onDownloadSection: (String, ManifestFileEntry) -> Unit,
    onOpenSubject: (String, String) -> Unit
) {
    val files = state.files
    val downloadedSections = state.downloads.downloadedSections
    val downloadingPaths = state.downloads.downloadingPaths
    val downloadingProgress = state.downloads.downloadingProgress
    val bundleProgressByPath = state.downloads.bundleProgressByPath
    items(univFiles.entries.toList()) { (path, entry) ->
        // Unified pair verdict (doctor's spec 23 Nov 2026):
        // a subject with a years twin in the manifest counts
        // as downloaded only when BOTH files are present and
        // current — never on the subject file alone.
        val isDownloaded = sy.medpro.watani.data.isSectionPairUpToDate(
            path, files, downloadedSections
        )
        val isDownloading = downloadingPaths.contains(path)
        val subjectName = path.substringAfterLast("/").substringBeforeLast(".json")

        SectionCardContent(
            state = SectionCardState(
                path = path,
                displayName = subjectName,
                entry = entry,
                download = SectionDownloadState(
                    isDownloaded = isDownloaded,
                    isDownloading = isDownloading,
                    downloadProgress = downloadingProgress[path],
                    bundleProgressText = bundleProgressByPath[path]?.let {
                        sy.medpro.watani.data.bundlePhaseText(it)
                    }
                )
            ),
            onDownloadClick = { onDownloadSection(path, entry) },
            onOpenClick = { onOpenSubject(path, subjectName) }
        )
    }
}
