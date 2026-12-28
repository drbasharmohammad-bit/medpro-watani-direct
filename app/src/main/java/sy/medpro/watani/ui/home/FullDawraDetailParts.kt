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

/** The detail screen's whole lazy column: header, start button,
 * the standalone-file block, the missing-subjects machinery and
 * the per-subject counts. */
@Suppress("LongMethod", "LongParameterList", "CyclomaticComplexMethod", "ComplexCondition") // one cohesive lazy column
internal fun androidx.compose.foundation.lazy.LazyListScope.dawraDetailItems(
    coverage: DawraCoverage,
    downloads: DawraDownloadMaps,
    files: Map<String, ManifestFileEntry>,
    dawraName: String,
    callbacks: DawraDetailCallbacks,
    // 1.2.93 auto-download state: failure text (retry card) —
    // the download itself starts on open, no manual card.
    autoDownloadError: String? = null
) {
    item {
        DawraDetailHeader(coverage = coverage, dawraName = dawraName)
    }

    item {
        DawraStartButton(totalForDawra = coverage.totalForDawra, onStart = callbacks.onStart)
    }

    // 1.2.32: the standalone dawra file — one download makes
    // the whole dawra work offline from its own file alone.
    // 1.2.93: that download starts BY ITSELF when the dawra is
    // opened (the screen's auto effect) — here it only shows:
    // animated progress while running, explicit retry on failure.
    if (coverage.fromStandaloneFile) {
        item {
            DawraStandaloneNote()
        }
    } else if (coverage.session.sessionEntry != null && !coverage.session.sessionDownloaded) {
        val sessionPath = coverage.session.sessionPath
        if (downloads.downloadingPaths.contains(sessionPath)) {
            item {
                DawraAutoDownloadCard(
                    dawraName = dawraName,
                    progress = downloads.downloadingProgress[sessionPath],
                    bundleProgressText = downloads.bundleProgressByPath[sessionPath]?.let {
                        sy.medpro.watani.data.bundlePhaseText(it)
                    }
                )
            }
        } else if (autoDownloadError != null) {
            item {
                DawraAutoDownloadFailedCard(
                    dawraName = dawraName,
                    error = autoDownloadError,
                    onRetry = callbacks.onRetryDownload
                )
            }
        } else {
            // The auto effect fires on open; this covers the first
            // frame (and a gate that has not answered yet).
            item {
                DawraAutoDownloadCard(
                    dawraName = dawraName,
                    progress = null,
                    bundleProgressText = null
                )
            }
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
    } else if (
        !coverage.fromStandaloneFile && coverage.totalForDawra > 0 &&
        (coverage.session.sessionEntry == null ||
            coverage.session.sessionDownloaded)
    ) {
        // Never claim «complete» while the auto-download above is
        // still running (screenshot: complete with 0 questions).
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
        Text(sy.medpro.watani.data.tr("بدء الدورة كاملة ($totalForDawra سؤال)"), fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
internal fun DawraStandaloneNote() {
    LibCard(modifier = Modifier.fillMaxWidth()) {
        Text(sy.medpro.watani.data.tr("هذه الدورة عندك بملفها المستقل — كاملة وتعمل أوفلاين من ملفها وحده، بلا حاجة لأي مادة أخرى."),
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            color = libAccentText(),
            modifier = Modifier.padding(16.dp)
        )
    }
}

@Composable
internal fun DawraMissingHeader(totalForDawra: Int) {
    LibCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(sy.medpro.watani.data.tr("الدورة مجمّعة عندك بـ$totalForDawra سؤالًا — حمّل المواد الناقصة لتكملها:"),
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = libAccentText()
            )
            Text(sy.medpro.watani.data.tr("المواد التالية غير منزّلة على جهازك، وقد تحوي أسئلة إضافية من هذه الدورة."),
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
