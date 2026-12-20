package sy.medpro.watani.ui.home
import sy.medpro.watani.ui.library.libGoldTint
import sy.medpro.watani.ui.library.libAccentText

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import sy.medpro.watani.ui.CenteredContent
import sy.medpro.watani.ui.WidthBreakpoints
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.ManifestFileEntry
import sy.medpro.watani.data.listDawrat
import sy.medpro.watani.data.manifestDawraCounts
import sy.medpro.watani.data.mergeDawraInfos
import sy.medpro.watani.ui.SlimSubBar
import sy.medpro.watani.ui.SlimBarTitle
import sy.medpro.watani.ui.library.LibCard
import sy.medpro.watani.ui.library.LibColors
import sy.medpro.watani.ui.library.libScreenBackground
import sy.medpro.watani.ui.library.libHeading
import sy.medpro.watani.ui.library.libMuted
import sy.medpro.watani.ui.theme.NotoKufiFontFamily
import sy.medpro.watani.ui.theme.brandInk

/**
 * «دورة كاملة» (build 1.2.26, doctor's order 16 Nov 2026): the
 * third path at the top of بنك الوطني, beside the per-subject paths
 * (which keep their own «حسب المواضيع | حسب السنوات» toggle,
 * untouched). A full dawra assembles one named session («أيار
 * 2026») from every downloaded subject shard into ONE sitting on
 * the existing quiz engine — like the real exam.
 */

/** Featured entry card at the top of the subject list —
 * white LibCard of the approved section model (02): ivory letter
 * tile, title, description, short gold underline.
 *
 * 1.2.49: while «دورة كاملة» is hard-locked (FullDawraLock) the
 * card stays in its place but wears the lock on its face — a gold
 * lock badge («مقفلة حاليًا») under the title and a lock instead
 * of the chevron — and the tap only raises the lock message (the
 * view model refuses the navigation). */
@Composable
fun FullDawraEntryCard(onClick: () -> Unit) {
    LibCard(modifier = Modifier.fillMaxWidth(), onClick = onClick) {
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
                Icon(
                    Icons.Default.WorkspacePremium,
                    contentDescription = null,
                    tint = libAccentText(),
                    modifier = Modifier.size(28.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "دورة كاملة",
                    fontFamily = NotoKufiFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = libHeading()
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "ادرس دورة كاملة مجمّعة من كل المواد بجلسة واحدة — كالامتحان الحقيقي",
                    fontSize = 13.sp,
                    color = libMuted()
                )
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .width(34.dp)
                        .height(3.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(LibColors.Gold)
                )
                if (sy.medpro.watani.data.FullDawraLock.isLocked) {
                    Spacer(modifier = Modifier.height(8.dp))
                    FullDawraLockBadge()
                }
            }
            FullDawraEntryTrailingIcon()
        }
    }
}

/** The card's trailing glyph: a gold lock while the feature is
 * hard-locked (1.2.49), the usual chevron otherwise. Extracted
 * from the card so the card itself stays within the detekt
 * method-length gate. */
@Composable
private fun FullDawraEntryTrailingIcon() {
    if (sy.medpro.watani.data.FullDawraLock.isLocked) {
        Icon(
            Icons.Default.Lock,
            contentDescription = null,
            tint = LibColors.Gold,
            modifier = Modifier.size(20.dp)
        )
    } else {
        Icon(
            Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = null,
            tint = LibColors.Chevron,
            modifier = Modifier.size(20.dp)
        )
    }
}

/** The gold lock pill on the entry card's face while the feature
 * is hard-locked (1.2.49) — extracted from the card so the card
 * itself stays within the detekt method-length gate. */
@Composable
private fun FullDawraLockBadge() {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(99.dp))
            .background(libGoldTint())
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Default.Lock,
            contentDescription = null,
            tint = LibColors.Gold,
            modifier = Modifier.size(13.dp)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            sy.medpro.watani.data.FullDawraLock.LOCK_BADGE,
            fontFamily = NotoKufiFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 11.5.sp,
            color = brandInk()
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
@Suppress("LongMethod") // one cohesive list layout
fun FullDawraListScreen(
    state: FullDawraListState,
    onDawraClick: (String) -> Unit,
    onBack: () -> Unit,
    // 1.2.93: pull-to-refresh refetches the manifest/data.
    onRefresh: () -> Unit = {}
) {
    val dawrat = remember(state.inputs, state.fileInputs, state.files) {
        mergeDawraInfos(listDawrat(state.inputs), listDawrat(state.fileInputs), manifestDawraCounts(state.files))
    }
    var isRefreshing by androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableStateOf(false)
    }
    androidx.compose.runtime.LaunchedEffect(state.refreshing) {
        if (!state.refreshing) isRefreshing = false
    }
    Scaffold(
        topBar = {
            SlimSubBar(onBack = onBack, containerColor = MaterialTheme.colorScheme.primary) {
                SlimBarTitle("دورة كاملة")
            }
        }
    ) { padding ->
        androidx.compose.material3.pulltorefresh.PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = { isRefreshing = true; onRefresh() },
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(libScreenBackground())
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
            ) {
                CenteredContent(maxWidth = 720.dp) {
                    when {
                        state.loading && dawrat.isEmpty() -> DawraListLoading()
                        dawrat.isEmpty() -> DawraListEmpty(inputsEmpty = state.inputs.isEmpty())
                        else -> {
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                item {
                                    DawraListHero(totalQuestions = dawrat.sumOf { it.totalQuestions })
                                }
                                item {
                                    DawraListHeader()
                                }
                                // «نماذج وزارية» (owner's order): ministry
                                // model exams live as standalone files
                                // dawrat_sessions/نموذج وزاري ….json and
                                // group under their own header here.
                                val wizari = dawrat.filter {
                                    (it.name.startsWith("نموذج وزاري") || it.name.startsWith("نماذج وزارية"))
                                }
                                val regular = dawrat.filter {
                                    !(it.name.startsWith("نموذج وزاري") || it.name.startsWith("نماذج وزارية"))
                                }
                                item {
                                    Text(
                                        "نماذج وزارية",
                                        fontFamily = NotoKufiFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 17.sp,
                                        color = libHeading()
                                    )
                                }
                                if (wizari.isEmpty()) {
                                    item {
                                        Text(
                                            "نماذج وزارية محلولة ومشروحة — تظهر هنا فور تجهيزها.",
                                            fontSize = 13.sp,
                                            color = libMuted()
                                        )
                                    }
                                }
                                items(wizari) { dawra ->
                                    DawraListRow(dawra = dawra, onClick = { onDawraClick(dawra.name) })
                                }
                                items(regular) { dawra ->
                                    DawraListRow(dawra = dawra, onClick = { onDawraClick(dawra.name) })
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
@Suppress("LongMethod") // one cohesive screen layout
fun FullDawraDetailScreen(
    state: FullDawraDetailState,
    onDownloadSection: (String, ManifestFileEntry) -> Unit,
    onStart: () -> Unit,
    onBack: () -> Unit,
    // 1.2.93: pull-to-refresh refetches the manifest/data.
    onRefresh: () -> Unit = {}
) {
    // Coverage is computed from the manifest vs the local registry:
    // a subject is «missing» only when its shard is not on the
    // device at all. A downloaded subject with no session for this
    // dawra contributes zero at the source — it is NOT missing and
    // is never listed as such (no hidden shortfall, no false one).
    val coverage = rememberDawraCoverage(state)
    val downloads = DawraDownloadMaps(
        downloadingPaths = state.downloadingPaths,
        downloadingProgress = state.downloadingProgress,
        bundleProgressByPath = state.bundleProgressByPath
    )

    // 1.2.93 auto-download (owner's order): opening the dawra
    // starts its complete-questions download by itself, once.
    // A failure does NOT loop — it lands on the explicit retry
    // card; the retry tap is the student's own step.
    val sessionPath = coverage.session.sessionPath
    val sessionEntry = coverage.session.sessionEntry
    val sessionDownloaded = coverage.session.sessionDownloaded
    val sessionDownloading = state.downloadingPaths.contains(sessionPath)
    var autoAttempted by androidx.compose.runtime.saveable.rememberSaveable(state.dawraName) {
        androidx.compose.runtime.mutableStateOf(false)
    }
    var autoFailed by androidx.compose.runtime.saveable.rememberSaveable(state.dawraName) {
        androidx.compose.runtime.mutableStateOf(false)
    }
    androidx.compose.runtime.LaunchedEffect(sessionPath, sessionEntry, sessionDownloaded) {
        if (sessionEntry != null && !sessionDownloaded && !autoAttempted) {
            autoAttempted = true
            onDownloadSection(sessionPath, sessionEntry)
        }
    }
    androidx.compose.runtime.LaunchedEffect(sessionDownloading, sessionDownloaded, state.downloadError, autoAttempted) {
        if (sessionDownloaded) {
            autoFailed = false
        } else if (autoAttempted && !sessionDownloading && state.downloadError != null) {
            autoFailed = true
        }
    }
    var isRefreshing by androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableStateOf(false)
    }
    androidx.compose.runtime.LaunchedEffect(state.refreshing) {
        if (!state.refreshing) isRefreshing = false
    }

    Scaffold(
        topBar = {
            SlimSubBar(onBack = onBack, containerColor = MaterialTheme.colorScheme.primary) {
                SlimBarTitle("دورة ${state.dawraName}")
            }
        }
    ) { padding ->
        androidx.compose.material3.pulltorefresh.PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = { isRefreshing = true; onRefresh() },
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(libScreenBackground())
        ) {
            CenteredContent(maxWidth = 720.dp) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    dawraDetailItems(
                        coverage = coverage,
                        downloads = downloads,
                        files = state.files,
                        dawraName = state.dawraName,
                        callbacks = DawraDetailCallbacks(
                            onDownloadSection = onDownloadSection,
                            onStart = onStart,
                            onRetryDownload = {
                                autoFailed = false
                                sessionEntry?.let { onDownloadSection(sessionPath, it) }
                            }
                        ),
                        autoDownloadError = if (autoFailed) {
                            state.downloadError ?: "تحقق من الاتصال وحاول مجددًا."
                        } else {
                            null
                        }
                    )
                }
            }
        }
    }
}
