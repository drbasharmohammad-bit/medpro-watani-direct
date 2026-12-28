@file:Suppress("LongMethod") // 1.2.106 download system
package sy.medpro.watani.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.ManifestFileEntry
import sy.medpro.watani.ui.theme.brandInk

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
    // 1.2.75: a university with no subjects in the manifest yet
    // (the private university, until its first files are uploaded
    // to dawrat_jami3at/private/) shows a coming-soon state
    // instead of an empty list.
    if (univFiles.isEmpty() && yearsOnlyFiles.isEmpty()) {
        item { UniversitySubjectsEmptyState() }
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

/** The coming-soon state for a university with no subjects yet
 * (1.2.75): the same centred icon + title + message shape as
 * AnkiEmptyState, as a lazy-list item under the screen header. */
@Composable
private fun UniversitySubjectsEmptyState() {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 64.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            Icons.Default.School,
            contentDescription = null,
            tint = brandInk(),
            modifier = Modifier.size(64.dp)
        )
        Text(sy.medpro.watani.data.tr("تظهر قريباً"),
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
            textAlign = TextAlign.Center
        )
        Text(sy.medpro.watani.data.tr("لا توجد مواد لهذه الجامعة بعد — ستظهر موادها هنا فور رفعها."),
            fontSize = 13.sp,
            textAlign = TextAlign.Center
        )
    }
}
