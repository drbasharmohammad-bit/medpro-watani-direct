@file:Suppress("LongMethod") // 1.2.106 download system
package sy.medpro.watani.ui.home

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import sy.medpro.watani.data.ManifestFileEntry

/** The subject rows of [UniversitySubjectsScreen] (detekt cure,
 * batch 5.3 follow-up): the per-entry pair verdict and the
 * section card, verbatim from the host. */
@Suppress("LongParameterList")
internal fun LazyListScope.universitySubjectItems(
    state: UniversitySubjectsState,
    univFiles: Map<String, ManifestFileEntry>,
    yearsOnlyFiles: Map<String, ManifestFileEntry>,
    onDownloadSection: (String, ManifestFileEntry) -> Unit,
    onOpenSubject: (String, String) -> Unit,
    onOpenYearsSubject: (String, String) -> Unit,
    onPauseSection: (String) -> Unit = {},
    onCancelSection: (String) -> Unit = {}
) {
    // 1.2.120: no subjects = nothing shown. A university with
    // no published files never reaches this screen at all
    // (universitiesFromManifest hides it), and an empty list
    // here renders no coming-soon placeholder.
    if (univFiles.isEmpty() && yearsOnlyFiles.isEmpty()) {
        return
    }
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
        val isDownloaded = sy.medpro.watani.data.isSectionPresentForOpen(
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
                    isPaused = state.downloads.pausedPaths.contains(path),
                    bundleProgressText = bundleProgressByPath[path]?.let {
                        sy.medpro.watani.data.bundlePhaseText(it)
                    }
                )
            ),
            onDownloadClick = { onDownloadSection(path, entry) },
            onOpenClick = { onOpenSubject(path, subjectName) },
            onPauseClick = { onPauseSection(path) },
            onCancelClick = { onCancelSection(path) }
        )
    }
    // 1.2.78: years-only subjects — no parent shard, so no pair
    // verdict and no pair download: the row IS the years file
    // (yearsPathFor returns null for it, so both the download and
    // the downloaded verdict are single-file, exactly as before).
    // Tapping one opens the years view directly.
    items(yearsOnlyFiles.entries.toList()) { (path, entry) ->
        val isDownloaded = sy.medpro.watani.data.isSectionPresentForOpen(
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
                    isPaused = state.downloads.pausedPaths.contains(path),
                    bundleProgressText = bundleProgressByPath[path]?.let {
                        sy.medpro.watani.data.bundlePhaseText(it)
                    }
                )
            ),
            onDownloadClick = { onDownloadSection(path, entry) },
            onOpenClick = { onOpenYearsSubject(path, subjectName) },
            onPauseClick = { onPauseSection(path) },
            onCancelClick = { onCancelSection(path) }
        )
    }
}
