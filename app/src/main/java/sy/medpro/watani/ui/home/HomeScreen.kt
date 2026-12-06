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

val universitiesMap = mapOf(
    "damascus" to "جامعة دمشق",
    "aleppo" to "جامعة حلب",
    "lattakia" to "جامعة اللاذقية",
    "homs" to "جامعة حمص",
    "hama" to "جامعة حماة",
    "idlib" to "جامعة إدلب",
    "tartus" to "جامعة طرطوس",
    "private" to "جامعة خاصة"
)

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
    onBankSectionChange: (BankSection) -> Unit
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
        bundleProgressByPath = bundleProgressByPath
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
            onOpenFullDawra = onOpenFullDawra
        ),
        actions = HomeActionCallbacks(
            onRefreshManifest = onRefreshManifest,
            onDownloadSection = onDownloadSection,
            onBankSectionsShown = onBankSectionsShown,
            onRetryExplanations = onRetryExplanations,
            onRetryUworldMedia = onRetryUworldMedia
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
    onOpenClick: () -> Unit
) {
    // Approved identity (models 01/02): clean white LibCard, no
    // coloured border; the meta line shows the question count and
    // the download state only — the raw size line is gone for good.
    LibCard(modifier = Modifier.fillMaxWidth()) {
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
                    Text(
                        text = state.displayName,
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
                    onOpenClick = onOpenClick
                )
            }
        }
    }
}

@Composable
fun UniversityTabContent(onOpenUniversity: (String, String) -> Unit) {
    // Tablet 1.2.75: hoisted — LazyColumn's scope is not @Composable.
    val mediumWidth = isMediumWidth()
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = "جامعات",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "اختر الجامعة للاطلاع على مقررات وأسئلة كل جامعة",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = SECONDARY_TEXT_ALPHA)
            )
            Spacer(modifier = Modifier.height(8.dp))
        }

        // Tablet 1.2.75: two university cards per row at ≥600 dp
        // (chunked rows); one per row on phones, unchanged.
        if (mediumWidth) {
            val rows = universitiesMap.entries.toList().chunked(2)
            items(rows, key = { it.first().key }) { row ->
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
        items(universitiesMap.entries.toList()) { (key, name) ->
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
            Text(text = name, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = libInk())
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
// LongMethod + CyclomaticComplexMethod + LongParameterList: this
// screen's size, complexity and parameter count are a pre-existing
// legacy condition (the first two are baselined in
// config/detekt/baseline.xml under the pre-1.2.44 signature); the
// 1.2.44 signature extension (two optional years parameters,
// following the englishPath/onOpenEnglish pattern) re-surfaced
// them. The new years code itself is extracted (yearSummaryRows)
// and passes cleanly; the suppression is scoped to this one
// legacy function rather than editing the baseline.
@Suppress("LongMethod", "CyclomaticComplexMethod", "LongParameterList")
fun TopicSelectionScreen(
    subjectName: String,
    subjectEnvelope: SubjectEnvelope?,
    downloaded: Boolean,
    onDownloadClick: () -> Unit,
    onTopicClick: (String) -> Unit,
    onSessionClick: (String, String) -> Unit = { _, _ -> },
    onBack: () -> Unit,
    englishPath: String? = null,
    onOpenEnglish: (String) -> Unit = {},
    isDownloading: Boolean = false,
    downloadProgress: Float = 0f,
    // 1.2.77 (lag fix 1): lightweight topic index — topic names +
    // question counts + session names/years + counts only, no
    // question text — rendered when the full envelope has not been
    // parsed (yet). Null = no index for these bytes (the screen
    // then shows the loading state until the envelope lands).
    subjectIndex: sy.medpro.watani.data.SubjectIndexEntry? = null,
    // «حسب السنوات» لمواد الجامعات (مواصفة الدكتور 23 Nov 2026):
    // مغلف سنوات المادة من ملفها المستقل
    // (dawrat_jami3at/<uni>_years/<subject>.json)، يُغذّي وضع
    // «حسب السنوات» بالمبدّل القائم نفسه. المعاملات اختيارية
    // افتراضية: غلاف null ⇒ لا وضع سنوات من هذا المصدر إطلاقًا
    // وسلوك الشاشة كما كان حرفيًا. لا تحميل منفصل للسنوات:
    // تنزيل المادة موحّد كل-أو-لا-شيء (الملفان معًا).
    yearsEnvelope: sy.medpro.watani.data.YearsEnvelope? = null,
    onYearClick: (Int, String) -> Unit = { _, _ -> },
    // «زوادة الطالب» (1.2.51): strip inside the bank subject page —
    // opens the tips section on THIS subject. Null = no strip (every
    // non-national-bank caller keeps its exact previous behaviour).
    onOpenTips: ((String) -> Unit)? = null
) {
    // «حسب السنوات» (مواصفة الدكتور 21:51): المواد التي تحمل sessions[]
    // بالشاردة المنزّلة تعرض مبدّلًا بين عرض المواضيع (الأصلي، لا يتغير)
    // وعرض الجلسات. مادة بلا جلسات لا ترى المبدّل إطلاقًا — صفر انحدار.
    // 1.2.77 (lag fix 1): sessions render from the envelope when
    // parsed, else from the lightweight index (same rows — the
    // index sessions carry no questions, only their count, which
    // is exactly what the row shows).
    val sessions: List<sy.medpro.watani.data.SessionDto> = when {
        subjectEnvelope?.sessions != null -> subjectEnvelope.sessions
        subjectIndex?.sessions != null -> subjectIndex.sessions.map {
            sy.medpro.watani.data.SessionDto(
                id = it.id,
                name = it.name,
                year = it.year,
                term = null,
                questionCount = it.count,
                questions = null
            )
        }
        else -> emptyList()
    }
    // Back-navigation fix (1.2.22): rememberSaveable — a plain
    // `remember` reset the toggle on return from a session quiz, so
    // the student who came from «حسب السنوات» landed back on the
    // topics view (a lost step state).
    var byYears by androidx.compose.runtime.saveable.rememberSaveable(subjectName) { mutableStateOf(false) }
    // مصدرا وضع «حسب السنوات» بالمبدّل نفسه: جلسات الشاردة
    // (sessions[] — مواد الوطني) أو سنوات ملف السنوات المستقل
    // (مواد الجامعات). عند توفر سنوات الملف المستقل تُعرَض هي
    // (صفّ السنة يفتح كويز أسئلتها المسطّح مباشرة — بلا مواضيع
    // داخل السنوات، تصحيح الدكتور 23 Nov 2026)، وإلا صفوف
    // الجلسات المسطّحة كما كانت. لا مصدر ⇒ لا مبدّل إطلاقًا.
    val yearSummaries = sy.medpro.watani.data.yearSummaries(yearsEnvelope)
    val hasYearsView = sessions.isNotEmpty() || yearSummaries.isNotEmpty()
    val showYears = byYears && hasYearsView
    Scaffold(
        topBar = {
            // Slim chrome (1.2.7): 48dp sub-bar instead of the 64dp block.
            SlimSubBar(onBack = onBack, containerColor = MaterialTheme.colorScheme.primary) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Same canonical resolver as SectionCard (1.2.43)
                    // + the same unified fallback — the subject title
                    // bar never renders iconless either.
                    val titleIconRes = sy.medpro.watani.ui.icons.subjectIconRes(subjectName)
                    if (titleIconRes != null) {
                        Image(
                            painter = painterResource(titleIconRes),
                            contentDescription = null,
                            modifier = Modifier.size(24.dp)
                        )
                    } else {
                        Icon(
                            Icons.Default.MenuBook,
                            contentDescription = null,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    SlimBarTitle(
                        text = when {
                            showYears && yearSummaries.isNotEmpty() -> "سنوات: $subjectName"
                            showYears -> "جلسات: $subjectName"
                            else -> "مواضيع: $subjectName"
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(screenBackdrop())
                .padding(16.dp)
        ) {
            if (!downloaded) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("القسم غير محمل أو لم يتم تنزيل ملفاته بعد.", fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(12.dp))
                    if (isDownloading) {
                        // Fix 1.2.1: the prompt state used to show the button
                        // unchanged during an in-screen download — the tap
                        // looked dead. Show real progress instead.
                        LinearProgressIndicator(
                            progress = { downloadProgress },
                            modifier = Modifier.fillMaxWidth(PROGRESS_BAR_WIDTH_FRACTION),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("جاري تحميل القسم...", fontSize = 13.sp)
                    } else {
                        Button(shape = MaterialTheme.shapes.medium,
                            onClick = onDownloadClick,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                        ) {
                            Text("تحميل القسم الآن")
                        }
                    }
                }
            } else if (subjectEnvelope == null && subjectIndex == null) {
                // 1.2.77 (lag fix 1): downloaded, but neither the
                // envelope nor the lightweight index is ready yet —
                // the section IS downloaded, so this is a loading
                // state, never a download prompt: the old branch
                // showed «القسم غير محمل» + a download button here
                // while the parse was still running.
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("جارٍ تحميل المادة…", fontWeight = FontWeight.Bold)
                }
            } else {
                // 1.2.77 (lag fix 1): topic rows render from the
                // envelope when parsed, else from the lightweight
                // index (name + count only) — the same compact
                // cards either way.
                val topicRows: List<Pair<String, Int>> = when {
                    subjectEnvelope?.topics != null -> subjectEnvelope.topics.map {
                        (it.name ?: "موضوع") to (it.questions?.size ?: 0)
                    }
                    subjectIndex?.topics != null -> subjectIndex.topics.map {
                        (it.name ?: "موضوع") to it.count
                    }
                    else -> emptyList()
                }
                // ترتيب السنوات: ترتيب البيانات نفسه، ودلو «دورات قديمة»
                // (بلا سنة) أخيرًا دائمًا — فرز مستقر يبقي بقية الجلسات
                // بترتيب الشاردة كما هي.
                val orderedSessions = sessions.sortedWith(
                    compareBy { session ->
                        if (session.year == null || session.name?.trim() == "دورات قديمة") 1 else 0
                    }
                )
                // Tablet 1.2.75: hoisted — LazyColumn's scope is not @Composable.
                val mediumWidth = isMediumWidth()
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    // مدخل ثالث بمستوى مدخلي المادة (المواضيع/السنوات) — بأمر
                    // الدكتور: «باللغة الإنجليزية» يفتح شاردة المادة
                    // الإنجليزية (questions_en/) بنفس تصفح المواضيع، ولا
                    // يظهر إطلاقًا إن غابت الشاردة من الفهرس.
                    if (englishPath != null) {
                        item {
                            LibCard(
                                modifier = Modifier.fillMaxWidth(),
                                onClick = { onOpenEnglish(englishPath) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(16.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            "باللغة الإنجليزية", fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp, color = LibColors.Maroon
                                        )
                                        Text(
                                            "نفس أسئلة المادة بالإنجليزية (الشرح يبقى بالعربية)",
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                                        )
                                    }
                                    Icon(Icons.Default.Language, contentDescription = null, tint = LibColors.Maroon)
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                        }
                    }
                    if (onOpenTips != null) {
                        item {
                            LibCard(
                                modifier = Modifier.fillMaxWidth(),
                                onClick = { onOpenTips(subjectName) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(16.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            "زوادة الطالب", fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp, color = LibColors.Maroon
                                        )
                                        Text(
                                            "نصائح زملائك في هذه المادة — وأضف زوادتك",
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                                        )
                                    }
                                    Icon(Icons.Default.Lightbulb, contentDescription = null, tint = LibColors.Maroon)
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                        }
                    }
                    if (hasYearsView) {
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = !showYears,
                                    onClick = { byYears = false },
                                    label = { Text("حسب المواضيع") }
                                )
                                FilterChip(
                                    selected = showYears,
                                    onClick = { byYears = true },
                                    label = { Text("حسب السنوات") }
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                        }
                    }
                    item {
                        Text(
                            when {
                                showYears && yearSummaries.isNotEmpty() -> "اختر السنة للبدء بالأسئلة:"
                                showYears -> "اختر الجلسة للبدء بالأسئلة:"
                                else -> "اختر الموضوع للبدء بالأسئلة:"
                            },
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                    }
                    // Topic/session rows (giant-card fix, Nov 2026):
                    // rows are COMPACT and height-bounded exactly like
                    // the app's other lists (Anki subject picker): the
                    // card height is capped (52–76dp), the name takes
                    // the flexible width with at most 2 lines, and the
                    // count is a fixed trailing label. Previously these
                    // cards carried NO height bound of their own and the
                    // LazyColumn sat unbounded inside the fillMaxSize
                    // Box of a Scaffold nested in AnimatedContent — on
                    // the doctor's device the cards rendered as giant
                    // empty squares filling the screen (two topics per
                    // screen). The explicit bound makes that layout
                    // impossible regardless of ancestor measurement.
                    if (showYears && yearSummaries.isNotEmpty()) {
                        // سنوات ملف السنوات المستقل (مواد الجامعات) —
                        // الصفوف مستخرجة بـyearSummaryRows تحت.
                        yearSummaryRows(yearSummaries, onYearClick)
                    } else if (showYears) {
                        items(orderedSessions) { session ->
                            val sessionName = session.name ?: "جلسة"
                            val yearText = when (val y = session.year) {
                                is Double -> if (y % 1.0 == 0.0) y.toInt().toString() else y.toString()
                                null -> ""
                                else -> y.toString()
                            }
                            LibCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp, max = 76.dp),
                                onClick = { onSessionClick(session.id ?: sessionName, sessionName) }
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            sessionName,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp,
                                            maxLines = 2,
                                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                        )
                                        if (yearText.isNotEmpty()) {
                                            Text(
                                                yearText,
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        "(${session.questions?.size ?: session.questionCount ?: 0} سؤال)",
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                    )
                                }
                            }
                        }
                    } else if (mediumWidth) {
                    // Tablet 1.2.75: two topic cards per row at ≥600 dp.
                    items(topicRows.chunked(2), key = { it.first().first }) { row ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            row.forEach { (name, count) ->
                                Box(modifier = Modifier.weight(1f)) {
                                    TopicRowCard(name, count) { onTopicClick(name) }
                                }
                            }
                            if (row.size == 1) Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                    } else {
                    items(topicRows) { (name, count) ->
                        TopicRowCard(name, count) { onTopicClick(name) }
                    }
                    }
                }
            }
        }
    }
}

/** One compact topic row card of [TopicSelectionScreen] (extracted
 * for the tablet two-column grid — the same card in both layouts). */
@Composable
private fun TopicRowCard(name: String, questionCount: Int, onClick: () -> Unit) {
    LibCard(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp, max = 76.dp),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                name,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                maxLines = 2,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                "($questionCount سؤال)",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            )
        }
    }
}

/**
 * صفوف سنوات ملف السنوات المستقل (مواد الجامعات — 1.2.44):
 * تنازليًا، وصفّ السنة يعرض اسمها كما بالملف («دمشق 2026») وعدد
 * أسئلتها، ويفتح كويز أسئلة السنة كاملة مباشرة — بنفس صفوف
 * الجلسات المحدودة الارتفاع (52–76dp).
 */
private fun LazyListScope.yearSummaryRows(
    summaries: List<sy.medpro.watani.data.YearSummary>,
    onYearClick: (Int, String) -> Unit
) {
    items(summaries.sortedByDescending { it.year }) { summary ->
        LibCard(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp, max = 76.dp),
            onClick = { onYearClick(summary.year, summary.name) }
        ) {
            Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    summary.name,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    maxLines = 2,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    "(${summary.count} سؤال)",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UniversitySubjectsScreen(
    state: UniversitySubjectsState,
    onDownloadSection: (String, ManifestFileEntry) -> Unit,
    onOpenSubject: (String, String) -> Unit,
    onBack: () -> Unit,
    onBankSectionsShown: () -> Unit = {}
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
                Text(
                    text = "مقررات وأسئلة $universityName (${univFiles.size})",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(4.dp))
            }
            universitySubjectItems(state, univFiles, onDownloadSection, onOpenSubject)
        }
    }
}
