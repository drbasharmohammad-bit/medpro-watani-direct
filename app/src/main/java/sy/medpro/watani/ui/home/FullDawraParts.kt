package sy.medpro.watani.ui.home

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.BundleCounter
import sy.medpro.watani.data.DawraInfo
import sy.medpro.watani.data.DawraSubjectSessions
import sy.medpro.watani.data.DownloadedSectionEntity
import sy.medpro.watani.data.ManifestFileEntry
import sy.medpro.watani.data.dawraSessionPath
import sy.medpro.watani.data.officialSubjectRank
import sy.medpro.watani.data.resolveDawraInputs
import sy.medpro.watani.ui.library.LibCard
import sy.medpro.watani.ui.library.LibColors
import sy.medpro.watani.ui.library.libGoldText
import sy.medpro.watani.ui.library.libGoldTint
import sy.medpro.watani.ui.library.libHeading
import sy.medpro.watani.ui.library.libMuted
import sy.medpro.watani.ui.theme.NotoKufiFontFamily

/**
 * The inputs of [FullDawraListScreen], bundled so the screen keeps
 * its two callbacks separate (the defaults mirror the pre-bundle
 * parameter defaults exactly).
 */
data class FullDawraListState(
    val inputs: List<DawraSubjectSessions>,
    val loading: Boolean,
    // 1.2.32: the standalone-file source — per-subject tables of the
    // downloaded dawrat_sessions files plus the manifest's counts, so
    // a dawra is listed (and complete) from its own file alone, and
    // even before anything is downloaded its file shows as available.
    val fileInputs: List<DawraSubjectSessions> = emptyList(),
    val files: Map<String, ManifestFileEntry> = emptyMap(),
    // 1.2.93: pull-to-refresh indicator (manifest refetch).
    val refreshing: Boolean = false
)

/**
 * The inputs of [FullDawraDetailScreen], bundled so the screen
 * keeps its three callbacks separate (the defaults mirror the
 * pre-bundle parameter defaults exactly).
 */
data class FullDawraDetailState(
    val dawraName: String,
    val inputs: List<DawraSubjectSessions>,
    val files: Map<String, ManifestFileEntry>,
    val downloadedSections: List<DownloadedSectionEntity>,
    val downloadingPaths: Set<String>,
    val downloadingProgress: Map<String, Float> = emptyMap(),
    val bundleProgressByPath: Map<String, BundleCounter> = emptyMap(),
    // 1.2.32: per-subject tables of the downloaded standalone dawra
    // files. When this dawra's own file is among them it is the
    // coverage source — the dawra is complete from that file alone
    // and the missing-subjects machinery below steps aside.
    val fileInputs: List<DawraSubjectSessions> = emptyList(),
    // 1.2.93: the auto-download's failure text (explicit retry
    // card) and the pull-to-refresh indicator.
    val downloadError: String? = null,
    val refreshing: Boolean = false
)

/** The live download maps the detail cards read, bundled. */
internal class DawraDownloadMaps(
    val downloadingPaths: Set<String>,
    val downloadingProgress: Map<String, Float>,
    val bundleProgressByPath: Map<String, BundleCounter>
)

/** The path facts of [DawraCoverage]: every question shard in
 * the manifest, which of them are on the device, and which are
 * missing. */
internal class DawraPathFacts(
    val allPaths: List<String>,
    val downloadedPathSet: Set<String>,
    val missingPaths: List<String>
)

/** The standalone-session facts of [DawraCoverage]: the dawra's
 * own session file path, its manifest entry and whether it is
 * on the device. */
internal class DawraSessionFacts(
    val sessionPath: String,
    val sessionEntry: ManifestFileEntry?,
    val sessionDownloaded: Boolean
)

/** The coverage facts of [FullDawraDetailScreen], computed by
 * [rememberDawraCoverage] in one pass. */
internal class DawraCoverage(
    val paths: DawraPathFacts,
    val effectiveInputs: List<DawraSubjectSessions>,
    val fromStandaloneFile: Boolean,
    val session: DawraSessionFacts,
    val totalForDawra: Int,
    val perSubject: List<Pair<String, Int>>
)

@Composable
internal fun rememberDawraCoverage(state: FullDawraDetailState): DawraCoverage {
    val files = state.files
    val allPaths = remember(files) {
        files.keys
            .filter { it.startsWith("questions/") && it.endsWith(".json") }
            .sortedWith(
                compareBy(
                    { officialSubjectRank(it.removePrefix("questions/").removeSuffix(".json")) },
                    { it }
                )
            )
    }
    val downloadedPathSet = remember(state.downloadedSections) {
        state.downloadedSections.map { it.sectionPath }.toSet()
    }
    val missingPaths = allPaths.filter { it !in downloadedPathSet }
    // 1.2.32: coverage source — the standalone file's tables when
    // the file is downloaded, the shard tables otherwise.
    val effectiveInputs = remember(state.inputs, state.fileInputs, state.dawraName) {
        resolveDawraInputs(state.inputs, state.fileInputs, state.dawraName)
    }
    val fromStandaloneFile = remember(effectiveInputs) {
        effectiveInputs.any { it.path.startsWith("dawrat_sessions/") }
    }
    val sessionPath = remember(state.dawraName) { dawraSessionPath(state.dawraName) }
    val sessionEntry = files[sessionPath]
    val sessionDownloaded = sessionPath in downloadedPathSet
    val totalForDawra = remember(effectiveInputs, state.dawraName) {
        effectiveInputs.sumOf { it.sessionCounts[state.dawraName] ?: 0 }
    }
    val perSubject = remember(effectiveInputs, state.dawraName) {
        effectiveInputs.mapNotNull { input ->
            val count = input.sessionCounts[state.dawraName] ?: 0
            if (count > 0) input.subjectName to count else null
        }
    }
    return DawraCoverage(
        paths = DawraPathFacts(
            allPaths = allPaths,
            downloadedPathSet = downloadedPathSet,
            missingPaths = missingPaths
        ),
        effectiveInputs = effectiveInputs,
        fromStandaloneFile = fromStandaloneFile,
        session = DawraSessionFacts(
            sessionPath = sessionPath,
            sessionEntry = sessionEntry,
            sessionDownloaded = sessionDownloaded
        ),
        totalForDawra = totalForDawra,
        perSubject = perSubject
    )
}

@Composable
internal fun androidx.compose.foundation.layout.RowScope.DawraRowText(dawra: DawraInfo) {
    Column(modifier = Modifier.weight(1f)) {
        Text(sy.medpro.watani.data.tr(dawra.name),
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Text(sy.medpro.watani.data.tr("${dawra.totalQuestions} سؤالًا • " + when {
                dawra.standaloneFile -> "كاملة عندك بملفها المستقل"
                dawra.subjectsPresent > 0 -> "من ${dawra.subjectsPresent} مادة منزّلة"
                else -> "متاحة كملف دورة كامل"
            }),
            fontSize = 12.sp,
            color = libMuted()
        )
    }
}

@Composable
internal fun androidx.compose.foundation.layout.RowScope.DawraHeaderText(coverage: DawraCoverage, dawraName: String) {
    Column(modifier = Modifier.weight(1f)) {
        Text(sy.medpro.watani.data.tr("دورة $dawraName — كاملة"),
            fontFamily = NotoKufiFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 17.sp,
            color = libHeading()
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(sy.medpro.watani.data.tr(if (coverage.fromStandaloneFile) {
                "من ملف الدورة المستقل عندك"
            } else {
                "مجمّعة من ${coverage.effectiveInputs.size} مادة منزّلة عندك"
            }),
            fontSize = 13.sp,
            color = libMuted()
        )
        Text(sy.medpro.watani.data.tr("${coverage.totalForDawra} سؤالًا"),
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            color = libGoldText()
        )
    }
}

@Composable
internal fun DawraListLoading() {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
internal fun DawraListEmpty(inputsEmpty: Boolean) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(sy.medpro.watani.data.tr(if (inputsEmpty) {
                "لا توجد مواد منزّلة بعد — حمّل مواد البنك أولًا لتظهر دوراتها الكاملة هنا."
            } else {
                "المواد المنزّلة عندك لا تحوي دورات مسمّاة بعد."
            }),
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.75f)
        )
    }
}

@Composable
internal fun DawraListHero(totalQuestions: Int) {
    // Bank hero of the approved section model
    // (02): white card, ivory tile, gold count.
    LibCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(62.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(libGoldTint()),
                contentAlignment = Alignment.Center
            ) {
                Text(sy.medpro.watani.data.tr("و"),
                    fontFamily = NotoKufiFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 26.sp, lineHeight = 39.sp,
                    color = libHeading()
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(sy.medpro.watani.data.tr("البنك"),
                    fontFamily = NotoKufiFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 21.sp, lineHeight = 32.sp,
                    color = libHeading()
                )
                Text(sy.medpro.watani.data.tr("أسئلة الدورات كاملة… بشروحاتها"),
                    fontSize = 13.sp,
                    color = libMuted()
                )
                Text(sy.medpro.watani.data.tr("$totalQuestions سؤالًا"),
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = libGoldText()
                )
            }
        }
    }
}

@Composable
internal fun DawraListHeader() {
    Text(sy.medpro.watani.data.tr("اختر الدورة لدراستها كاملة:"),
        fontWeight = FontWeight.Bold,
        fontSize = 16.sp,
        color = MaterialTheme.colorScheme.primary
    )
    Spacer(modifier = Modifier.height(4.dp))
    Text(sy.medpro.watani.data.tr("كل دورة إما كاملة عندك بملفها المستقل، أو تُجمَّع من موادها المنزّلة عندك."),
        fontSize = 12.sp,
        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f)
    )
    Spacer(modifier = Modifier.height(4.dp))
}

@Composable
internal fun DawraListRow(dawra: DawraInfo, onClick: () -> Unit) {
    LibCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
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
                    dawra.name.firstOrNull()?.toString() ?: "د",
                    fontFamily = NotoKufiFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                    color = libHeading()
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            DawraRowText(dawra)
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = null,
                tint = LibColors.Chevron,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
