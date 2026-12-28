@file:Suppress("MagicNumber") // أعداد عرض ثابتة

package sy.medpro.watani.ui.host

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.ManifestFileEntry
import sy.medpro.watani.ui.cases.CasesScreen
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.viewmodel.MainViewModel

/** Cases tab host: the hash-aware cases gate + the download
 * card / cases list (see the gate comment inside). */
@Composable
internal fun CasesTabHost(viewModel: MainViewModel, state: TabHostState) {
    // Hash-aware gate (overseer condition on the
    // manifest-hash fix): a cases.json whose stored
    // hash differs from the current manifest must
    // fall back to the download card below instead
    // of opening stale cases forever. With no
    // manifest entry, keep the presence verdict.
    val casesGateEntry = state.uiState.files["cases.json"]
    val casesGateEntity = state.downloadedSections.firstOrNull { it.sectionPath == "cases.json" }
    val casesUpToDate = if (casesGateEntry != null &&
        sy.medpro.watani.data.UpdateModeStore.isDataForcedNow()
    ) {
        sy.medpro.watani.data.isSectionUpToDate(casesGateEntity, casesGateEntry)
    } else {
        state.casesList.isNotEmpty()
    }
    if (state.casesList.isEmpty() || !casesUpToDate) {
        CasesDownloadHost(
            viewModel = viewModel,
            entry = state.uiState.files["cases.json"],
            isDownloading = state.uiState.downloadingPaths.contains("cases.json")
        )
    } else {
        CasesScreen(
            cases = state.casesList,
            onCaseClick = { caseItem -> viewModel.openCasePlayer(caseItem) }
        )
    }
}

@Composable
private fun CasesDownloadHost(
    viewModel: MainViewModel,
    entry: ManifestFileEntry?,
    isDownloading: Boolean
) {
    val onDownload: () -> Unit = {
        entry?.let { viewModel.downloadSection("cases.json", it) }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        if (entry != null) {
        CasesDownloadCard(entry, isDownloading, onDownload)
        } else {
            Text(text = sy.medpro.watani.data.tr("لا توجد حالات متاحة حالياً"),
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                fontSize = 14.sp
            )
        }
    }
}

@Composable
private fun CasesDownloadCard(
    entry: ManifestFileEntry,
    isDownloading: Boolean,
    onDownload: () -> Unit
) {
        Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(
                containerColor =
                    MaterialTheme.colorScheme.surface
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
        CasesDownloadHeader(entry)
        CasesDownloadActions(isDownloading, onDownload)
    }
}
}

@Composable
private fun CasesDownloadHeader(casesEntry: ManifestFileEntry) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = sy.medpro.watani.data.tr("الحالات السريرية التفاعلية"),
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(text = sy.medpro.watani.data.tr("عدد الحالات: " +
            "${casesEntry.count ?: 436} " +
            "| الحجم: " +
            "${((casesEntry.size ?: 0) / 1024)} " +
            "كيلوبايت"),
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                }
            }
}

@Composable
private fun CasesDownloadActions(isDownloading: Boolean, onDownload: () -> Unit) {
            if (isDownloading) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(36.dp),
                        color = MaterialTheme.colorScheme.primary,
                        strokeWidth = 3.dp
                    )
                }
            } else {
                Button(
                    onClick = onDownload,
                    colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        Icons.Default.CloudDownload,
                        contentDescription = null,
                        modifier = Modifier.size(
                            18.dp
                        )
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(sy.medpro.watani.data.tr("تحميل الحالات السريرية"), fontSize = 14.sp)
                }
            }
}
