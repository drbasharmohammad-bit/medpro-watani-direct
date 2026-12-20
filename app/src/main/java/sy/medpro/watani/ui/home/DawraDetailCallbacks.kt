package sy.medpro.watani.ui.home

import sy.medpro.watani.data.ManifestFileEntry

/** The callbacks of [dawraDetailItems], bundled so the items
 * builder keeps its data inputs separate. */
internal class DawraDetailCallbacks(
    val onDownloadSection: (String, ManifestFileEntry) -> Unit,
    val onStart: () -> Unit,
    // 1.2.93: explicit retry of the auto-download after failure.
    val onRetryDownload: () -> Unit = {}
)
