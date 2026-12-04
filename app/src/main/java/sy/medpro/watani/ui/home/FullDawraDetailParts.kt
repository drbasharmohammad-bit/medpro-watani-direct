package sy.medpro.watani.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.ManifestFileEntry
import sy.medpro.watani.ui.library.LibCard
import sy.medpro.watani.ui.library.LibColors
import sy.medpro.watani.ui.library.libAccentText
import sy.medpro.watani.ui.library.libGoldTint
import sy.medpro.watani.ui.library.libHeading
import sy.medpro.watani.ui.theme.NotoKufiFontFamily

/** The callbacks of [dawraDetailItems], bundled so the items
 * builder keeps its data inputs separate. */
internal class DawraDetailCallbacks(
    val onDownloadSection: (String, ManifestFileEntry) -> Unit,
    val onStart: () -> Unit
)

/** The detail screen's whole lazy column: header, start button,
 * the standalone-file block, the missing-subjects machinery and
 * the per-subject counts. */
internal fun androidx.compose.foundation.lazy.LazyListScope.dawraDetailItems(
    coverage: DawraCoverage,
    downloads: DawraDownloadMaps,
    files: Map<String, ManifestFileEntry>,
    dawraName: String,
    callbacks: DawraDetailCallbacks
) {
    item {
        DawraDetailHeader(coverage = coverage, dawraName = dawraName)
    }

    item {
        DawraStartButton(totalForDawra = coverage.totalForDawra, onStart = callbacks.onStart)
    }

    // 1.2.32: the standalone dawra file — one download makes
    // the whole dawra work offline from its own file alone.
    if (coverage.fromStandaloneFile) {
        item {
            DawraStandaloneNote()
        }
    } else if (coverage.session.sessionEntry != null && !coverage.session.sessionDownloaded) {
        item {
            DawraSessionTeaserCard()
        }
        item {
            DawraSessionDownloadCard(
                coverage = coverage,
                downloads = downloads,
                dawraName = dawraName,
                onDownloadSection = callbacks.onDownloadSection
            )
        }
    }

    if (!coverage.fromStandaloneFile && coverage.paths.missingPaths.isNotEmpty()) {
        item {
            DawraMissingHeader(totalForDawra = coverage.totalForDawra)
        }
        dawraMissingItems(
            coverage = coverage,
            files = files,
            downloads = downloads,
            onDownloadSection = callbacks.onDownloadSection
        )
    } else if (!coverage.fromStandaloneFile) {
        item {
            DawraCompleteNote(totalForDawra = coverage.totalForDawra)
        }
    }

    if (coverage.perSubject.isNotEmpty()) {
        item {
            DawraSubjectsHeader()
        }
        dawraSubjectItems(coverage.perSubject)
    } else if (coverage.paths.missingPaths.isEmpty()) {
        item {
            DawraNoQuestionsNote()
        }
    }
}

@Composable
internal fun DawraDetailHeader(coverage: DawraCoverage, dawraName: String) {
    LibCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(libGoldTint()),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    dawraName.firstOrNull()?.toString() ?: "د",
                    fontFamily = NotoKufiFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                    color = libHeading()
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            DawraHeaderText(coverage = coverage, dawraName = dawraName)
        }
    }
}

@Composable
internal fun DawraStartButton(totalForDawra: Int, onStart: () -> Unit) {
    Button(
        onClick = onStart,
        enabled = totalForDawra > 0,
        colors = ButtonDefaults.buttonColors(containerColor = LibColors.Maroon),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
    ) {
        Icon(Icons.Default.PlayArrow, contentDescription = null)
        Spacer(modifier = Modifier.width(8.dp))
        Text("بدء الدورة كاملة ($totalForDawra سؤال)", fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
internal fun DawraStandaloneNote() {
    LibCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            "هذه الدورة عندك بملفها المستقل — كاملة وتعمل أوفلاين من ملفها وحده، بلا حاجة لأي مادة أخرى.",
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            color = libAccentText(),
            modifier = Modifier.padding(16.dp)
        )
    }
}

@Composable
internal fun DawraSessionTeaserCard() {
    LibCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                "الأسرع: ملف الدورة المستقل",
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = libAccentText()
            )
            Text(
                "حمّل ملف هذه الدورة كاملًا بضغطة واحدة فتعمل عندك كاملة أوفلاين من ملفها وحده — بدل تحميل مواد البنك كلها.",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
            )
        }
    }
}

@Composable
internal fun DawraSessionDownloadCard(
    coverage: DawraCoverage,
    downloads: DawraDownloadMaps,
    dawraName: String,
    onDownloadSection: (String, ManifestFileEntry) -> Unit
) {
    val sessionEntry = coverage.session.sessionEntry ?: return
    SectionCardContent(
        state = SectionCardState(
            path = coverage.session.sessionPath,
            displayName = "ملف دورة $dawraName الكامل",
            entry = sessionEntry,
            download = SectionDownloadState(
                isDownloaded = false,
                isDownloading = downloads.downloadingPaths.contains(coverage.session.sessionPath),
                downloadProgress = downloads.downloadingProgress[coverage.session.sessionPath],
                bundleProgressText = downloads.bundleProgressByPath[coverage.session.sessionPath]?.let {
                    sy.medpro.watani.data.bundlePhaseText(it)
                }
            )
        ),
        onDownloadClick = { onDownloadSection(coverage.session.sessionPath, sessionEntry) },
        onOpenClick = {}
    )
}

@Composable
internal fun DawraMissingHeader(totalForDawra: Int) {
    LibCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                "الدورة مجمّعة عندك بـ$totalForDawra سؤالًا — حمّل المواد الناقصة لتكملها:",
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = libAccentText()
            )
            Text(
                "المواد التالية غير منزّلة على جهازك، وقد تحوي أسئلة إضافية من هذه الدورة.",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
            )
        }
    }
}

/** The missing-subject download cards of the detail screen. */
internal fun LazyListScope.dawraMissingItems(
    coverage: DawraCoverage,
    files: Map<String, ManifestFileEntry>,
    downloads: DawraDownloadMaps,
    onDownloadSection: (String, ManifestFileEntry) -> Unit
) {
    items(coverage.paths.missingPaths) { path ->
        val entry = files[path]
        if (entry != null) {
            SectionCardContent(
                state = SectionCardState(
                    path = path,
                    displayName = path.removePrefix("questions/").removeSuffix(".json"),
                    entry = entry,
                    download = SectionDownloadState(
                        isDownloaded = false,
                        isDownloading = downloads.downloadingPaths.contains(path),
                        downloadProgress = downloads.downloadingProgress[path],
                        bundleProgressText = downloads.bundleProgressByPath[path]?.let {
                            sy.medpro.watani.data.bundlePhaseText(it)
                        }
                    )
                ),
                onDownloadClick = { onDownloadSection(path, entry) },
                onOpenClick = {}
            )
        }
    }
}
