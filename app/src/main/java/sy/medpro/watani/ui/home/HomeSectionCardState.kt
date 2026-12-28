package sy.medpro.watani.ui.home

import sy.medpro.watani.data.DownloadedSectionEntity
import sy.medpro.watani.data.ManifestFileEntry
import sy.medpro.watani.data.isSectionUpToDate

/** One subject's section-card state, shared by the two-per-row
 * (tablet) and single-column (phone) layouts of [homeSectionItems]:
 * the display name, the entry, and the download state (up to date,
 * downloading, progress, bundle phase). */
internal fun sectionCardState(
    path: String,
    entry: ManifestFileEntry,
    downloads: HomeDownloadState,
    downloadedMap: Map<String, DownloadedSectionEntity>
): SectionCardState {
    val downloadedEntity = downloadedMap[path]
    val isDownloaded = downloadedEntity != null &&
        (!sy.medpro.watani.data.UpdateModeStore.isDataForcedNow() ||
            isSectionUpToDate(downloadedEntity, entry))
    val isDownloading = downloads.downloadingPaths.contains(path)
    val subjectDisplayName = path.substringAfterLast("/").substringBeforeLast(".json")
    return SectionCardState(
        path = path,
        displayName = subjectDisplayName,
        entry = entry,
        download = SectionDownloadState(
            isDownloaded = isDownloaded,
            isDownloading = isDownloading,
            downloadProgress = downloads.downloadingProgress[path],
            isPaused = downloads.pausedPaths.contains(path),
            bundleProgressText = downloads.bundleProgressByPath[path]?.let {
                sy.medpro.watani.data.bundlePhaseText(it)
            }
        )
    )
}
