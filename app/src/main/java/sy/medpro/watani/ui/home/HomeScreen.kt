package sy.medpro.watani.ui.home
import sy.medpro.watani.ui.isMediumWidth
import sy.medpro.watani.ui.library.libGoldTint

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.DownloadedSectionEntity
import sy.medpro.watani.data.ManifestFileEntry
import sy.medpro.watani.data.SubjectEnvelope
import sy.medpro.watani.ui.SlimSubBar
import sy.medpro.watani.ui.SlimBarTitle
import androidx.compose.ui.draw.clip
import sy.medpro.watani.ui.library.LibCard
import sy.medpro.watani.ui.library.LibColors
import sy.medpro.watani.ui.library.libInk
import sy.medpro.watani.ui.library.libMuted
import sy.medpro.watani.ui.theme.screenBackdrop
import sy.medpro.watani.ui.viewmodel.AppTab

/** The Arabic display names of the known universities (1.2.78:
 * the home list itself is now derived from the manifest —
 * [universitiesFromManifest] — so these names are only the
 * labels for keys the manifest actually contains). */
private val knownUniversityNames = mapOf(
    "damascus" to "جامعة دمشق",
    "aleppo" to "جامعة حلب",
    "lattakia" to "جامعة اللاذقية",
    "homs" to "جامعة حمص",
    "hama" to "جامعة حماة",
    "idlib" to "جامعة إدلب",
    "tartus" to "جامعة طرطوس",
    // «دورات هامة للوطني» (owner's order): a subject-divided
    // section beside the university names, no team name. Its
    // files live at dawrat_jami3at/important/<subject>.json
    // (years: dawrat_jami3at/important_years/<subject>.json).
    "important" to "دورات هامة للوطني",
    "watani_important" to "دورات هامة للوطني",
    // «نماذج وزارية»: subject-divided ministry model exams at
    // dawrat_jami3at/نماذج وزارية/<subject>.json, beside the
    // university names like watani_important.
    "نماذج وزارية" to "نماذج وزارية",
    "private" to "جامعة خاصة"
)

/** Universities with no published files yet that must still appear
 * in the home list: `private` (جامعة خاصة) shows the coming-soon
 * state ("تظهر قريباً") until its first files are uploaded to
 * `dawrat_jami3at/private/`. Without this, the manifest-driven
 * list would drop it entirely — it is the only known university
 * with no manifest files (verified against the live manifest,
 * 2026-12-08: all other seven have files). */
private val permanentUniversities = setOf("private", "watani_important")

/** Manifest-driven university list (1.2.78): the university keys
 * are the second path segment of files under `dawrat_jami3at/<key>/`,
 * excluding any segment ending in `_years` and excluding
 * `doctorate` / `doctorate_years` — the owner refused a
 * doctorate section, so doctorate files stay in the manifest but
 * never surface as a university. Known keys keep their Arabic
 * names above, in that order; any unknown future folder follows,
 * sorted, with a readable title derived from its key. The one
 * exception is [permanentUniversities]: `private` stays in the
 * list even with no files yet, showing the coming-soon state. */
fun universitiesFromManifest(
    files: Map<String, ManifestFileEntry>
): List<Pair<String, String>> {
    val keys = files.keys.mapNotNull { path ->
        val parts = path.split("/")
        if (parts.size >= 2 && parts[0] == "dawrat_jami3at") parts[1] else null
    }.filter { key ->
        !key.endsWith("_years") && key != "doctorate" && key != "doctorate_years"
    }.toSet()
    val known = knownUniversityNames.keys.filter { it in keys || it in permanentUniversities }
    val unknown = (keys - knownUniversityNames.keys).sorted()
    return (known + unknown).map { key ->
        key to (knownUniversityNames[key] ?: universityTitleFromKey(key))
    }
}

/** Readable title for a university folder key with no known Arabic
 * name: `new_uni` → `New Uni`. */
private fun universityTitleFromKey(key: String): String =
    key.split('_', '-').joinToString(" ") { part ->
        part.replaceFirstChar { it.uppercaseChar() }
    }

enum class BankSection(val title: String) {
    WATANI("البنك"),
    UNIVERSITIES("الجامعات"),
    UWORLD("UWorld"),
    CASES("الحالات السريرية")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
// D-LPL-1 documented keep (coordinator ruling, Wave 5 cluster 5
// disposition plan §6): HomeScreen's parameter list IS the
// hoisted host contract with MainActivity — the manifest state,
// the download state and the navigation callbacks all cross this
// one boundary, and the body now consumes them through the
// HomeScreenState bundle built below, so the list stays as the
// single wiring point instead of scattering the contract.
@Suppress("LongParameterList")
fun HomeScreen(
    currentTab: AppTab,
    manifestVersion: String?,
    files: Map<String, ManifestFileEntry>,
    isLoadingManifest: Boolean,
    manifestError: String?,
    downloadedSections: List<DownloadedSectionEntity>,
    downloadingPaths: Set<String>,
    downloadingProgress: Map<String, Float> = emptyMap(),
    bundleProgressByPath: Map<String, sy.medpro.watani.data.BundleCounter> = emptyMap(),
    downloadError: String?,
    onRetryExplanations: (() -> Unit)? = null,
    // 1.2.70 O3: retry for a uworld section whose figures did not
    // finish — a second, separately labelled banner button.
    onRetryUworldMedia: (() -> Unit)? = null,
    casesList: List<sy.medpro.watani.data.ClinicalCaseDto>,
    onTabSelected: (AppTab) -> Unit,
    onRefreshManifest: () -> Unit,
    onDownloadSection: (String, ManifestFileEntry) -> Unit,
    onOpenSubject: (String, String, AppTab) -> Unit,
    // «دورة كاملة» (1.2.26): the third path at the top of بنك
    // الوطني, beside the per-subject paths — a whole named dawra
    // assembled across subjects into one sitting.
    onOpenFullDawra: () -> Unit = {},
    // «أسئلة هامة جداً من دمشق» (1.2.104): entry card beside
    // «دورة كاملة» at the top of بنك الوطني.
    onOpenDamascusImportant: () -> Unit = {},
    onOpenMedBoss: () -> Unit = {},
    onOpenUniversity: (String, String) -> Unit,
    onCaseClick: (sy.medpro.watani.data.ClinicalCaseDto) -> Unit,
    onBankSectionsShown: () -> Unit = {},
    // Back-navigation fix (1.2.22): the bank section is HOISTED to
    // MainActivity (rememberSaveable). It used to be a local
    // `remember` reset by a LaunchedEffect(currentTab) on every
    // recomposition — so drilling بنك → الجامعات → جامعة → مادة →
    // كويز and stepping back through the (healthy) view-model stack
    // landed the student on the Watani list (the section start)
    // instead of the universities list they came from. Hoisted +
    // saveable, the section survives detail-screen detours exactly
    // as the student left it; requestTab still presets it on an
    // explicit UNIVERSITIES/UWORLD tab entry.
    bankSection: BankSection,
    onBankSectionChange: (BankSection) -> Unit,
    pausedPaths: Set<String> = emptySet(),
    groupDownloads: Map<String, sy.medpro.watani.ui.viewmodel.GroupDownloadState> = emptyMap(),
    onDownloadGroup: (String, String) -> Unit = { _, _ -> },
    onPauseGroup: (String) -> Unit = {},
    onCancelGroup: (String) -> Unit = {},
    onPauseSection: (String) -> Unit = {},
    onCancelSection: (String) -> Unit = {}
) {
    // Bank auto-update (build 1.2.21): showing a question-bank tab runs
    // the same silent stale-check the self-loading pack screens use —
    // installed banks refresh in the background (MainViewModel ->
    // WataniRepository.refreshInstalledBankSections) without blocking
    // the list. The cases tab is a self-loading pack flow, not a bank.
    LaunchedEffect(bankSection) {
        if (bankSection != BankSection.CASES) onBankSectionsShown()
    }
    val downloads = HomeDownloadState(
        downloadedSections = downloadedSections,
        downloadingPaths = downloadingPaths,
        downloadingProgress = downloadingProgress,
        bundleProgressByPath = bundleProgressByPath,
        pausedPaths = pausedPaths,
        groupDownloads = groupDownloads
    )
    val state = HomeScreenState(
        manifest = HomeManifestState(
            files = files,
            isLoadingManifest = isLoadingManifest,
            manifestError = manifestError,
            downloadError = downloadError,
            downloads = downloads
        ),
        nav = HomeNavCallbacks(
            onTabSelected = onTabSelected,
            onOpenSubject = onOpenSubject,
            onOpenUniversity = onOpenUniversity,
            onCaseClick = onCaseClick,
            onOpenFullDawra = onOpenFullDawra,
            onOpenDamascusImportant = onOpenDamascusImportant,
            onOpenMedBoss = onOpenMedBoss
        ),
        actions = HomeActionCallbacks(
            onRefreshManifest = onRefreshManifest,
            onDownloadSection = onDownloadSection,
            onBankSectionsShown = onBankSectionsShown,
            onRetryExplanations = onRetryExplanations,
            onRetryUworldMedia = onRetryUworldMedia,
            onDownloadGroup = onDownloadGroup,
            onPauseGroup = onPauseGroup,
            onCancelGroup = onCancelGroup,
            onPauseSection = onPauseSection,
            onCancelSection = onCancelSection
        ),
        casesList = casesList,
        bankSection = bankSection
    )
    HomeScreenBody(state = state, onBankSectionChange = onBankSectionChange)
}
@Composable
fun SectionCard(
    path: String,
    displayName: String,
    entry: ManifestFileEntry,
    isDownloaded: Boolean,
    isDownloading: Boolean,
    downloadProgress: Float? = null,
    bundleProgressText: String? = null,
    onDownloadClick: () -> Unit,
    onOpenClick: () -> Unit
) {
    SectionCardContent(
        state = SectionCardState(
            path = path,
            displayName = displayName,
            entry = entry,
            download = SectionDownloadState(
                isDownloaded = isDownloaded,
                isDownloading = isDownloading,
                downloadProgress = downloadProgress,
                bundleProgressText = bundleProgressText
            )
        ),
        onDownloadClick = onDownloadClick,
        onOpenClick = onOpenClick
    )
}

@Composable
internal fun SectionCardContent(
    state: SectionCardState,
    onDownloadClick: () -> Unit,
    onOpenClick: () -> Unit,
    onPauseClick: () -> Unit = {},
    onCancelClick: () -> Unit = {}
) {
    // Approved identity (models 01/02): clean white LibCard, no
    // coloured border; the meta line shows the question count and
    // the download state only — the raw size line is gone for good.
    LibCard(modifier = Modifier.fillMaxWidth(), onClick = onOpenClick) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SectionCardIcon(state.displayName)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = sy.medpro.watani.data.tr(state.displayName),
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = libInk()
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    // 1.2.70 M8: a downloaded section shows its
                    // on-disk size in the meta line (the downloads
                    // surface) — a stat call via remember, no I/O
                    // beyond File.length().
                    // (Remembers are hoisted UNCONDITIONALLY —
                    // a remember inside the isDownloaded branch
                    // would corrupt the slot table when the state
                    // flips; the size read itself is gated.)
                    val appContext =
                        androidx.compose.ui.platform.LocalContext.current.applicationContext
                    val sectionRepo = remember(state.path) {
                        sy.medpro.watani.data.WataniRepository(appContext)
                    }
                    val downloadedBytes = remember(state.path, state.download.isDownloaded) {
                        if (state.download.isDownloaded) {
                            sectionRepo.sectionFileSizeBytes(state.path)
                        } else {
                            0L
                        }
                    }
                    val downloadedSizeText =
                        if (state.download.isDownloaded && downloadedBytes > 0L) {
                            " • الحجم: ${sy.medpro.watani.data.DiskSpace.formatBytes(downloadedBytes)}"
                        } else {
                            ""
                        }
                    Text(
                        text = sectionCardMetaText(state.entry, state.download, downloadedSizeText),
                        fontSize = 13.sp,
                        color = libMuted()
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                SectionCardAction(
                    download = state.download,
                    onDownloadClick = onDownloadClick,
                    onOpenClick = onOpenClick,
                    onPauseClick = onPauseClick,
                    onCancelClick = onCancelClick
                )
            }
        }
    }
}

@Composable
fun UniversityTabContent(
    files: Map<String, ManifestFileEntry>,
    onOpenUniversity: (String, String) -> Unit
) {
    // Tablet 1.2.75: hoisted — LazyColumn's scope is not @Composable.
    val mediumWidth = isMediumWidth()
    // 1.2.78: the university list is derived from the manifest,
    // never hardcoded — a new university folder appears here as
    // soon as its first file is published, and `doctorate` never
    // does (see universitiesFromManifest).
    val universities = universitiesFromManifest(files)
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(text = sy.medpro.watani.data.tr("جامعات"),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(text = sy.medpro.watani.data.tr("اختر الجامعة للاطلاع على مقررات وأسئلة كل جامعة"),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(8.dp))
        }

        // Tablet 1.2.75: two university cards per row at ≥600 dp
        // (chunked rows); one per row on phones, unchanged.
        if (mediumWidth) {
            val rows = universities.chunked(2)
            items(rows, key = { it.first().first }) { row ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    row.forEach { (key, name) ->
                        Box(modifier = Modifier.weight(1f)) {
                            UniversityTabCard(key, name, onOpenUniversity)
                        }
                    }
                    if (row.size == 1) Spacer(modifier = Modifier.weight(1f))
                }
            }
        } else {
        items(universities) { (key, name) ->
            UniversityTabCard(key, name, onOpenUniversity)
        }
        }
    }
}

/** One university card of [UniversityTabContent] (extracted for the
 * tablet two-column grid — the same card in both layouts). */
@Composable
private fun UniversityTabCard(
    key: String,
    name: String,
    onOpenUniversity: (String, String) -> Unit
) {
    LibCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = { onOpenUniversity(key, name) }
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(libGoldTint()),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.AccountBalance, contentDescription = null, tint = LibColors.Maroon)
            }
            Spacer(modifier = Modifier.width(16.dp))
            Text(text = sy.medpro.watani.data.tr(name), fontWeight = FontWeight.Bold, fontSize = 16.sp, color = libInk())
        }
    }
}

@Suppress("LongParameterList")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UniversitySubjectsScreen(
    state: UniversitySubjectsState,
    onDownloadSection: (String, ManifestFileEntry) -> Unit,
    onOpenSubject: (String, String) -> Unit,
    // 1.2.78: years-only subjects — rows for subjects that exist
    // only as a years file open the years view directly (the path
    // IS the years file; see TopicSelection startInYears).
    onOpenYearsSubject: (String, String) -> Unit,
    onBack: () -> Unit,
    onBankSectionsShown: () -> Unit = {},
    onDownloadGroup: (String, String) -> Unit = { _, _ -> },
    onPauseGroup: (String) -> Unit = {},
    onCancelGroup: (String) -> Unit = {},
    onPauseSection: (String) -> Unit = {},
    onCancelSection: (String) -> Unit = {}
) {
    val universityName = state.universityName
    val universityKey = state.universityKey
    val files = state.files
    // Bank auto-update (build 1.2.21): same background stale-check as
    // the bank tabs — this university's installed subjects refresh
    // silently while the list is browsed.
    LaunchedEffect(universityKey) { onBankSectionsShown() }
    val prefix = "dawrat_jami3at/$universityKey/"
    val univFiles = files.filterKeys { it.startsWith(prefix) && it.endsWith(".json") }
    // 1.2.78: years-only subjects — a subject that exists ONLY as a
    // years file (`<uni>_years/<subject>.json`, same file name as no
    // parent `<uni>/<subject>.json`) still gets its own row.
    val yearsPrefix = "dawrat_jami3at/${universityKey}_years/"
    val yearsOnlyFiles = files.filterKeys { it.startsWith(yearsPrefix) && it.endsWith(".json") }
        .filterKeys { yearsPath ->
            univFiles.keys.none { it.substringAfterLast("/") == yearsPath.substringAfterLast("/") }
        }

    Scaffold(
        topBar = {
            // Slim chrome (1.2.7): 48dp sub-bar instead of the 64dp block.
            SlimSubBar(onBack = onBack, containerColor = MaterialTheme.colorScheme.primary) {
                SlimBarTitle(universityName)
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(screenBackdrop())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(text = sy.medpro.watani.data.tr("مقررات وأسئلة $universityName (${univFiles.size + yearsOnlyFiles.size})"),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(10.dp))
                GroupDownloadButton(
                    groupKey = "uni:$universityKey",
                    label = universityName,
                    files = files,
                    downloadedSections = state.downloads.downloadedSections,
                    state = state.downloads.groupDownloads["uni:$universityKey"],
                    onDownloadGroup = onDownloadGroup,
                    onPauseGroup = onPauseGroup,
                    onCancelGroup = onCancelGroup
                )
            }
            universitySubjectItems(
                state, univFiles, yearsOnlyFiles, onDownloadSection,
                onOpenSubject, onOpenYearsSubject, onPauseSection, onCancelSection
            )
        }
    }
}
