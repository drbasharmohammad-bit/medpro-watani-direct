package sy.medpro.watani.ui.home

import sy.medpro.watani.data.ManifestFileEntry

/** The callbacks of [dawraDetailItems], bundled so the items
 * builder keeps its data inputs separate. */
internal class DawraDetailCallbacks(
    val onDownloadSection: (String, ManifestFileEntry) -> Unit,
    val onStart: () -> Unit
)
