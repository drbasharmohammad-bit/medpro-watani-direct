@file:Suppress("LongMethod") // 1.2.106 download system
package sy.medpro.watani.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.DownloadedSectionEntity
import sy.medpro.watani.data.downloadPercent
import sy.medpro.watani.data.ManifestFileEntry
import sy.medpro.watani.data.isSectionUpToDate
import sy.medpro.watani.ui.viewmodel.AppTab
import sy.medpro.watani.ui.cases.CasesScreen
import sy.medpro.watani.ui.PremiumListSkeleton
import sy.medpro.watani.ui.isMediumWidth
import sy.medpro.watani.ui.library.LibColors
import sy.medpro.watani.ui.library.libMuted
import sy.medpro.watani.ui.theme.DarkPrimaryLift
import sy.medpro.watani.ui.library.LibGoldBar
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.TextOnDark
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.screenBackdrop
import sy.medpro.watani.ui.theme.wataniDarkTheme

/**
 * Home-screen family (Wave 5 cluster 5 batch 5.3: extracted from
 * HomeScreen.kt for its Cyclomatic/LongMethod/LongParameterList
 * cures). The screens keep their signatures' state in the host
 * file; these are their composition children plus the parameter
 * bundles the §3.1 (P) cure groups their inputs into. Bodies
 * verbatim.
 */

/** Download/manifest inputs shared by the home children. */
data class HomeDownloadState(
    val downloadedSections: List<DownloadedSectionEntity>,
    val downloadingPaths: Set<String>,
    val downloadingProgress: Map<String, Float>,
    val bundleProgressByPath: Map<String, sy.medpro.watani.data.BundleCounter>,
    val pausedPaths: Set<String> = emptySet(),
    val groupDownloads: Map<String, sy.medpro.watani.ui.viewmodel.GroupDownloadState> = emptyMap()
)

/** Manifest inputs of the home screens. */
data class HomeManifestState(
    val files: Map<String, ManifestFileEntry>,
    val isLoadingManifest: Boolean,
    val manifestError: String?,
    val downloadError: String?,
    val downloads: HomeDownloadState
)

/** Navigation callbacks of the home screen. */
data class HomeNavCallbacks(
    val onTabSelected: (AppTab) -> Unit,
    val onOpenSubject: (String, String, AppTab) -> Unit,
    val onOpenUniversity: (String, String) -> Unit,
    val onCaseClick: (sy.medpro.watani.data.ClinicalCaseDto) -> Unit,
    val onOpenFullDawra: () -> Unit,
    val onOpenDamascusImportant: () -> Unit = {},
    val onOpenMedBoss: () -> Unit = {}
)

/** Action callbacks of the home screen. */
data class HomeActionCallbacks(
    val onRefreshManifest: () -> Unit,
    val onDownloadSection: (String, ManifestFileEntry) -> Unit,
    val onBankSectionsShown: () -> Unit,
    val onRetryExplanations: (() -> Unit)?,
    val onRetryUworldMedia: (() -> Unit)?,
    val onDownloadGroup: (String, String) -> Unit = { _, _ -> },
    val onPauseGroup: (String) -> Unit = {},
    val onCancelGroup: (String) -> Unit = {},
    val onPauseSection: (String) -> Unit = {},
    val onCancelSection: (String) -> Unit = {}
)

/** The full input bundle of the home composition children. */
data class HomeScreenState(
    val manifest: HomeManifestState,
    val nav: HomeNavCallbacks,
    val actions: HomeActionCallbacks,
    val casesList: List<sy.medpro.watani.data.ClinicalCaseDto>,
    val bankSection: BankSection
)

/** The download state of one [SectionCard]. */
data class SectionDownloadState(
    val isDownloaded: Boolean,
    val isDownloading: Boolean,
    val downloadProgress: Float? = null,
    val bundleProgressText: String? = null,
    val isPaused: Boolean = false
)

/** The input bundle of [SectionCard] (§3.1 (P) cure). */
data class SectionCardState(
    val path: String,
    val displayName: String,
    val entry: ManifestFileEntry,
    val download: SectionDownloadState
)

/** The callback bundle of [homeSectionItems] (detekt cure,
 * batch 5.3 follow-up: the two section callbacks travel together). */
internal data class HomeSectionCallbacks(
    val onDownloadSection: (String, ManifestFileEntry) -> Unit,
    val onOpenSubject: (String, String, AppTab) -> Unit,
    val onPauseSection: (String) -> Unit = {},
    val onCancelSection: (String) -> Unit = {}
)

/** The input bundle of [UniversitySubjectsScreen] (§3.1 (P)). */
data class UniversitySubjectsState(
    val universityName: String,
    val universityKey: String,
    val files: Map<String, ManifestFileEntry>,
    val downloads: HomeDownloadState
)

/** The bank-section tab row of the home screen, verbatim. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomeBankSectionTabs(
    bankSection: BankSection,
    onBankSectionChange: (BankSection) -> Unit
) {
    PrimaryScrollableTabRow(
        selectedTabIndex = bankSection.ordinal,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = brandInk(),
        edgePadding = 12.dp
    ) {
        BankSection.entries.forEach { section ->
            Tab(
                selected = bankSection == section,
                onClick = { onBankSectionChange(section) },
                text = {
                    Text(text = sy.medpro.watani.data.tr(section.title),
                        fontWeight = if (bankSection == section) FontWeight.Bold else FontWeight.Medium,
                        fontSize = 13.sp
                    )
                }
            )
        }
    }
}

/** The download-error banner of the home screen (with its two
 * retry buttons), verbatim. */
@Composable
internal fun HomeDownloadErrorBanner(
    downloadError: String?,
    onRetryExplanations: (() -> Unit)?,
    onRetryUworldMedia: (() -> Unit)?
) {
    if (downloadError != null) {
        Surface(
            color = MaterialTheme.colorScheme.errorContainer,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            shape = MaterialTheme.shapes.small
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = downloadError,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    fontSize = 13.sp
                )
                if (onRetryExplanations != null) {
                    Button(
                        onClick = onRetryExplanations,
                        colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(sy.medpro.watani.data.tr("إعادة محاولة الشروحات"), fontSize = 13.sp)
                    }
                }
                if (onRetryUworldMedia != null) {
                    Button(
                        onClick = onRetryUworldMedia,
                        colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(sy.medpro.watani.data.tr("إعادة محاولة الأشكال"), fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

/** The body of the home screen under its tab row:
 * pull-to-refresh over the loading / error / content branches,
 * verbatim. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomeScreenBody(
    state: HomeScreenState,
    onBankSectionChange: (BankSection) -> Unit
) {
    var isRefreshing by remember { mutableStateOf(false) }
    LaunchedEffect(state.manifest.isLoadingManifest) {
        if (!state.manifest.isLoadingManifest) isRefreshing = false
    }
    CompositionLocalProvider(LocalLayoutDirection provides sy.medpro.watani.data.AppLanguage.layoutDirection()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(screenBackdrop())
        ) {
            HomeBankSectionTabs(state.bankSection, onBankSectionChange)
            HomeDownloadErrorBanner(
                downloadError = state.manifest.downloadError,
                onRetryExplanations = state.actions.onRetryExplanations,
                onRetryUworldMedia = state.actions.onRetryUworldMedia
            )
            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = { isRefreshing = true; state.actions.onRefreshManifest() },
                modifier = Modifier.fillMaxSize()
            ) {
                when {
                    state.manifest.isLoadingManifest && state.manifest.files.isEmpty() -> {
                        // Premium skeleton (1.2.48, item 10a): this
                        // branch requires an EMPTY manifest, so
                        // cached content still renders instantly and
                        // the skeleton covers only a genuine first
                        // fetch — never a cache hit.
                        PremiumListSkeleton(caption = "جاري جلب الفهرس والأسئلة...")
                    }
                    state.manifest.manifestError != null && state.manifest.files.isEmpty() -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                                Text(sy.medpro.watani.data.tr("خطأ في الاتصال: ${state.manifest.manifestError}"),
                                    color = MaterialTheme.colorScheme.error
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                Button(shape = MaterialTheme.shapes.medium, onClick = state.actions.onRefreshManifest) {
                                    Text(sy.medpro.watani.data.tr("إعادة المحاولة"))
                                }
                            }
                        }
                    }
                    else -> HomeBankContent(state)
                }
            }
        }
    }
}

/** The content branch of the home body: the per-section
 * dispatch (cases / universities / bank lists), verbatim. */
@Composable
internal fun HomeBankContent(state: HomeScreenState) {
    val downloadedMap = state.manifest.downloads.downloadedSections.associateBy { it.sectionPath }
    when (state.bankSection) {
        BankSection.CASES -> HomeCasesContent(state, downloadedMap)
        BankSection.UNIVERSITIES -> UniversityTabContent(files = state.manifest.files, onOpenUniversity = state.nav.onOpenUniversity)
        BankSection.WATANI, BankSection.UWORLD -> HomeSectionList(state, state.bankSection, downloadedMap)
    }
}

/** The cases branch of the home content, verbatim. */
@Composable
internal fun HomeCasesContent(
    state: HomeScreenState,
    downloadedMap: Map<String, DownloadedSectionEntity>
) {
    val casesEntry = state.manifest.files["cases.json"]
    val casesEntity = downloadedMap["cases.json"]
    // Hash-aware verdict (see isSectionUpToDate). With no
    // manifest entry to compare against, keep the previous
    // count-only verdict (count >= 1).
    val casesDownloaded = if (casesEntry != null &&
        sy.medpro.watani.data.UpdateModeStore.isDataForcedNow()
    ) {
        isSectionUpToDate(casesEntity, casesEntry)
    } else {
        casesEntity != null && casesEntity.count >= 1
    }
    if (state.casesList.isNotEmpty() && casesDownloaded) {
        CasesScreen(cases = state.casesList, onCaseClick = state.nav.onCaseClick)
    } else {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                GroupDownloadButton(
                    groupKey = "cases",
                    label = sy.medpro.watani.data.tr("الحالات السريرية"),
                    files = state.manifest.files,
                    downloadedSections = state.manifest.downloads.downloadedSections,
                    state = state.manifest.downloads.groupDownloads["cases"],
                    onDownloadGroup = state.actions.onDownloadGroup,
                    onPauseGroup = state.actions.onPauseGroup,
                    onCancelGroup = state.actions.onCancelGroup
                )
            if (casesEntry != null) {
                SectionCardContent(
                    state = SectionCardState(
                        path = "cases.json",
                        displayName = "الحالات السريرية التفاعلية",
                        entry = casesEntry,
                        download = SectionDownloadState(
                            isDownloaded = casesDownloaded,
                            isDownloading = state.manifest.downloads.downloadingPaths.contains("cases.json")
                        )
                    ),
                    onDownloadClick = { state.actions.onDownloadSection("cases.json", casesEntry) },
                    onOpenClick = { state.nav.onTabSelected(AppTab.CASES) },
                    onPauseClick = { state.actions.onPauseSection("cases.json") },
                    onCancelClick = { state.actions.onCancelSection("cases.json") }
                )
            } else {
                CasesScreen(cases = state.casesList, onCaseClick = state.nav.onCaseClick)
            }
            }
        }
    }
}

/** The وطني/UWorld section list, verbatim. */
@Composable
internal fun HomeSectionList(
    state: HomeScreenState,
    bankSection: BankSection,
    downloadedMap: Map<String, DownloadedSectionEntity>
) {
    val prefix = if (bankSection == BankSection.WATANI) "questions/" else "uworld/"
    val targetTab = if (bankSection == BankSection.WATANI) AppTab.BANK else AppTab.UWORLD
    val tabFiles = state.manifest.files.filterKeys { it.startsWith(prefix) && it.endsWith(".json") }
    // Tablet 1.2.75: hoisted — LazyColumn's scope is not @Composable.
    val mediumWidth = isMediumWidth()
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // «دورة كاملة» (1.2.26): entry at the
        // section level, before any subject
        // is chosen — وطني only, the UWORLD
        // list is unchanged.
        if (bankSection == BankSection.WATANI) {
            item {
                FullDawraEntryCard(onClick = state.nav.onOpenFullDawra)
            }
            // «أسئلة هامة جداً من دمشق» (1.2.104): beside
            // «دورة كاملة», وطني only.
            item {
                DamascusImportantEntryCard(onClick = state.nav.onOpenDamascusImportant)
            }
            // «ادرس مع MEDBOSS» (1.2.109): beside the entries above.
            item {
                sy.medpro.watani.ui.medboss.MedBossEntryCard(
                    onClick = state.nav.onOpenMedBoss
                )
            }
        }
        item {
            Text(text = sy.medpro.watani.data.tr("${bankSection.title} (${tabFiles.size} قسم)"),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(text = sy.medpro.watani.data.tr("اضغط المادة لتفتح مباشرة، وبعد تحميلها تعمل دون اتصال بالإنترنت"),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(10.dp))
            GroupDownloadButton(
                groupKey = if (bankSection == BankSection.WATANI) "watani" else "uworld",
                label = if (bankSection == BankSection.WATANI) "دورات الوطني" else "UWorld",
                files = state.manifest.files,
                downloadedSections = state.manifest.downloads.downloadedSections,
                state = state.manifest.downloads.groupDownloads[
                    if (bankSection == BankSection.WATANI) "watani" else "uworld"
                ],
                onDownloadGroup = state.actions.onDownloadGroup,
                onPauseGroup = state.actions.onPauseGroup,
                onCancelGroup = state.actions.onCancelGroup
            )
            Spacer(modifier = Modifier.height(8.dp))
        }
    homeSectionItems(
        entries = tabFiles.entries.toList(),
        downloads = state.manifest.downloads,
        downloadedMap = downloadedMap,
        targetTab = targetTab,
        mediumWidth = mediumWidth,
        callbacks = HomeSectionCallbacks(
            onDownloadSection = state.actions.onDownloadSection,
            onOpenSubject = state.nav.onOpenSubject,
            onPauseSection = state.actions.onPauseSection,
            onCancelSection = state.actions.onCancelSection
        )
    )
    }
}

/** The per-section rows of [HomeSectionList], verbatim. */
// The section list's inputs (entries + download state + target tab
// + callbacks + layout flag) are each a distinct concern of this
// LazyListScope builder; there is no params object to group them
// into, and the layout flag is hoisted because the scope is not
// @Composable.
@Suppress("LongParameterList")
internal fun LazyListScope.homeSectionItems(
    entries: List<Map.Entry<String, ManifestFileEntry>>,
    downloads: HomeDownloadState,
    downloadedMap: Map<String, DownloadedSectionEntity>,
    targetTab: AppTab,
    callbacks: HomeSectionCallbacks,
    mediumWidth: Boolean
) {
    val onDownloadSection = callbacks.onDownloadSection
    val onOpenSubject = callbacks.onOpenSubject
    // Tablet 1.2.75: two subject cards per row at ≥600 dp
    // (chunked rows); one per row on phones, unchanged.
    if (mediumWidth) {
        val rows = entries.chunked(2)
        items(rows, key = { it.first().key }) { row ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                row.forEach { (path, entry) ->
                    val cardState = sectionCardState(path, entry, downloads, downloadedMap)
                    Box(modifier = Modifier.weight(1f)) {
                        SectionCardContent(
                            state = cardState,
                            onDownloadClick = { onDownloadSection(path, entry) },
                            onOpenClick = { onOpenSubject(path, cardState.displayName, targetTab) },
                            onPauseClick = { callbacks.onPauseSection(path) },
                            onCancelClick = { callbacks.onCancelSection(path) }
                        )
                    }
                }
                if (row.size == 1) Spacer(modifier = Modifier.weight(1f))
            }
        }
    } else {
    items(entries) { (path, entry) ->
    val cardState = sectionCardState(path, entry, downloads, downloadedMap)
    SectionCardContent(
        state = cardState,
        onDownloadClick = { onDownloadSection(path, entry) },
        onOpenClick = { onOpenSubject(path, cardState.displayName, targetTab) },
        onPauseClick = { callbacks.onPauseSection(path) },
        onCancelClick = { callbacks.onCancelSection(path) }
    )
    }
    }
}

/** The subject icon of [SectionCard] (canonical resolver with
 * the unified fallback glyph), verbatim. */
@Composable
internal fun SectionCardIcon(displayName: String) {
val subjectIconRes = sy.medpro.watani.ui.icons.subjectIconRes(displayName)
if (subjectIconRes != null) {
    Image(
        painter = painterResource(subjectIconRes),
        contentDescription = null,
        modifier = Modifier.size(44.dp)
    )
} else {
    Icon(
        Icons.Default.MenuBook,
        contentDescription = null,
        // 1.2.67 night palette: raw maroon on the dark
        // card measured 1.25:1 — ivory ink in dark mode.
        tint = if (wataniDarkTheme()) TextOnDark else LibColors.Maroon,
        modifier = Modifier.size(44.dp)
    )
}
}

/** The meta line text of [SectionCard]: question count plus the
 * download state, verbatim logic. */
internal fun sectionCardMetaText(
    entry: ManifestFileEntry,
    download: SectionDownloadState,
    downloadedSizeText: String
): String = "عدد الأسئلة: ${entry.count ?: 0}" + when {
    download.isDownloading && download.bundleProgressText != null ->
        " • ${download.bundleProgressText}"
    download.isDownloading -> " • جارٍ التحميل"
    download.isPaused -> " • موقوف مؤقتاً"
    download.isDownloaded -> " • محمّل على جهازك$downloadedSizeText"
    else -> " • غير محمّل بعد"
}

/** The action area of [SectionCard] (progress / open / download
 * states), verbatim. */
@Composable
internal fun SectionCardAction(
    download: SectionDownloadState,
    onDownloadClick: () -> Unit,
    onOpenClick: () -> Unit,
    onPauseClick: () -> Unit = {},
    onCancelClick: () -> Unit = {}
) {
if (download.isDownloading) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        if (download.downloadProgress != null && download.downloadProgress > 0f) {
            LibGoldBar(
                fraction = download.downloadProgress.coerceIn(0f, 1f),
                modifier = Modifier.width(72.dp)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(sy.medpro.watani.data.tr("${downloadPercent(download.downloadProgress)}%"),
                fontSize = 11.sp,
                color = libMuted()
            )
        } else {
            CircularProgressIndicator(
                modifier = Modifier.size(36.dp),
                color = if (wataniDarkTheme()) DarkPrimaryLift else LibColors.Maroon,
                strokeWidth = 3.dp
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            OutlinedButton(onClick = onPauseClick) { Text(sy.medpro.watani.data.tr("إيقاف"), fontSize = 11.sp) }
            OutlinedButton(onClick = onCancelClick) { Text(sy.medpro.watani.data.tr("إلغاء"), fontSize = 11.sp) }
        }
    }
} else if (download.isPaused) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Button(
            onClick = onDownloadClick,
            colors = ButtonDefaults.buttonColors(containerColor = LibColors.Maroon),
            shape = MaterialTheme.shapes.medium
        ) { Text(sy.medpro.watani.data.tr("استئناف"), fontSize = 13.sp) }
        OutlinedButton(onClick = onCancelClick) { Text(sy.medpro.watani.data.tr("إلغاء"), fontSize = 11.sp) }
    }
} else if (download.isDownloaded) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Button(
            onClick = onOpenClick,
            colors = ButtonDefaults.buttonColors(containerColor = LibColors.Maroon),
            shape = MaterialTheme.shapes.medium) {
            Icon(Icons.Default.School, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text(sy.medpro.watani.data.tr("فتح القسم"), fontSize = 14.sp)
        }
    }
} else {
    // 1.2.67 night palette: the outlined «تحميل» button's
    // maroon border/text measured ~1.3:1 on the dark card;
    // dark mode takes the ivory ink for both.
    OutlinedButton(border = BorderStroke(1.dp, if (wataniDarkTheme()) TextOnDark else LibColors.Maroon),
        onClick = onOpenClick,
        shape = MaterialTheme.shapes.medium,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = if (wataniDarkTheme()) TextOnDark else LibColors.Maroon)
    ) {
        Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(4.dp))
        Text(sy.medpro.watani.data.tr("فتح المادة"), fontSize = 14.sp)
    }
}
}
