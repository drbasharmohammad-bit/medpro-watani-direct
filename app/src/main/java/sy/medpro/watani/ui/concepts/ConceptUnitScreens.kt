package sy.medpro.watani.ui.concepts

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import sy.medpro.watani.ui.CenteredContent
import sy.medpro.watani.ui.WidthBreakpoints
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.debounce
import sy.medpro.watani.data.ConceptUnitDto
import sy.medpro.watani.data.WataniRepository
import sy.medpro.watani.data.conceptImageRelativePath
import sy.medpro.watani.ui.PremiumListSkeleton
import sy.medpro.watani.ui.drawer.DrawerScreenScaffold
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.errorInk
import sy.medpro.watani.ui.theme.goldInk

/**
 * Unit-content family of the concepts screens (Wave 5 cluster 5
 * batch 5.3: extracted from ConceptsScreens.kt for its
 * TooManyFunctions cure — the topics/download family stays in
 * ConceptsScreens.kt; the self-test card, diff table and rich
 * text live in ConceptUnitParts.kt). The unit page is a slim
 * LazyColumn host; each numbered section of the page is a
 * LazyListScope child below, in pack order, verbatim.
 */

@Composable
fun ConceptUnitScreen(
    unitId: String,
    onBack: () -> Unit,
    onOpenQuestionById: (String) -> Unit,
    // Build 1.2.71 (doctor's-device fix): a caller that already
    // holds the loaded pack state (the Library route — it loaded
    // the units for its subjects/topics screens anyway) passes it
    // in, and when it actually contains the unit the screen
    // renders from it directly: the duplicate load this screen
    // used to run on every open (a second full read + parse of
    // the 15MB pack behind the first) is gone on that path. Any
    // other caller (deep links) leaves it null and the screen
    // loads as before — with the fixed branches below.
    preloadedState: ConceptUnitsState? = null
) {
    if (preloadedState != null && preloadedState.units.any { it.id == unitId }) {
        ConceptUnitScreenContent(
            unitId = unitId,
            loadState = preloadedState,
            onBack = onBack,
            onOpenQuestionById = onOpenQuestionById,
            onRetry = null
        )
    } else {
        var retryKey by remember { mutableStateOf(0) }
        val loadState = rememberConceptUnits(retryKey)
        ConceptUnitScreenContent(
            unitId = unitId,
            loadState = loadState,
            onBack = onBack,
            onOpenQuestionById = onOpenQuestionById,
            onRetry = { retryKey++ }
        )
    }
}

// LongMethod suppressed deliberately (the ConceptsEntryCard
// precedent in this file): the body is the unit screen's single
// cohesive composition — scaffold, self-test bank lookup and the
// three load branches — and splitting it for a style counter
// would scatter one screen across helpers.
@Suppress("LongMethod")
@Composable
private fun ConceptUnitScreenContent(
    unitId: String,
    loadState: ConceptUnitsState,
    onBack: () -> Unit,
    onOpenQuestionById: (String) -> Unit,
    onRetry: (() -> Unit)?
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val unit = remember(loadState.units, unitId) {
        loadState.units.firstOrNull { it.id == unitId }
    }

    // «افتح السؤال في البنك» is shown ONLY for self-test questions
    // actually found in a downloaded bank on this device.
    var bankQids by remember(unitId) { mutableStateOf<Set<String>>(emptySet()) }
    LaunchedEffect(unit?.id) {
        val selfTests = unit?.selfTest.orEmpty()
        val highlightQids = unit?.highlights.orEmpty()
            .flatMap { it.qids.orEmpty() }
        if (selfTests.isEmpty() && highlightQids.isEmpty()) return@LaunchedEffect
        try {
            val repo = WataniRepository(context)
            // 1.2.31: ONE batch lookup through the repository's
            // question-id index. The old loop called findQuestionById
            // per self-test, and each call rescanned every downloaded
            // shard from the top — the unit page's buttons took
            // seconds to appear on a big install.
            val qids = (selfTests.mapNotNull {
                it.qid?.trim()?.takeIf { qid -> qid.isNotEmpty() }
            } + highlightQids.map { it.trim() }.filter { it.isNotEmpty() }).distinct()
            bankQids = repo.findQuestionsByIds(qids).keys
        } catch (_: Exception) {
            // Lookup failure hides the buttons — never a dead button.
        }
    }

    DrawerScreenScaffold(title = unit?.topic ?: "ادرس مع ميد برو", onBack = onBack) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(padding)
        ) {
            CenteredContent(maxWidth = WidthBreakpoints.READING_MAX) {
            when {
                unit != null -> ConceptUnitContent(
                    unit = unit,
                    bankQids = bankQids,
                    onOpenQuestionById = onOpenQuestionById
                )
                // 1.2.71: «not on this device» may only be concluded
                // once the cache load has actually FINISHED — the
                // old condition read the summary-seeded `loaded`
                // flag, which is true from the first frame (with an
                // empty unit list), so the message covered every
                // load and a failed load left it up forever. The
                // real final state now carries a retry that re-runs
                // the whole load.
                loadState.cacheLoadFinished -> Box(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(sy.medpro.watani.data.tr("هذه الوحدة غير متاحة على الجهاز حاليًا."),
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
                        )
                        if (onRetry != null) {
                            Spacer(modifier = Modifier.height(14.dp))
                            Button(onClick = onRetry) {
                                Icon(
                                    Icons.Default.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(sy.medpro.watani.data.tr("إعادة المحاولة"), fontSize = 14.sp)
                            }
                        }
                    }
                }
                else -> PremiumListSkeleton(caption = "جاري تحميل الوحدة...")
            }
            }
        }
    }
}

@Composable
private fun ConceptUnitContent(
    unit: ConceptUnitDto,
    bankQids: Set<String>,
    onOpenQuestionById: (String) -> Unit
) {
    // 1.2.75 universal resume: the unit page's scroll is DURABLE
    // now, not just rememberSaveable — the doctor's exact
    // complaint (1.2.31: open the source question, come back, and
    // land where you were on THIS page, not at its top) worked
    // only while the page stayed on the back stack; leaving the
    // unit and re-opening it always restarted at the top. The
    // Davidson pattern: the list state is seeded from the saved
    // position, and a debounced tracker writes it back.
    val context = LocalContext.current
    val savedScroll = remember(unit.id) {
        ConceptReadingProgress.readingScroll(context, unit.id.orEmpty())
    }
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = savedScroll?.first ?: 0,
        initialFirstVisibleItemScrollOffset = savedScroll?.second ?: 0
    )
    LaunchedEffect(listState, unit.id) {
        snapshotFlow {
            listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
        }
            .debounce(ConceptReadingProgress.SCROLL_DEBOUNCE_MS)
            .collect { (index, offset) ->
                ConceptReadingProgress.recordReadingScroll(
                    context, unit.id.orEmpty(), index, offset
                )
            }
    }
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {        conceptUnitHeaderItems(unit)
        conceptUnitExplanationItems(unit, bankQids, onOpenQuestionById)
        conceptUnitTrapsItems(unit)
        conceptUnitSelfTestItems(unit, bankQids, onOpenQuestionById)
        conceptUnitDiffTableItem(unit)
        conceptUnitCrossLinksItems(unit)
        conceptUnitMnemonicItem(unit)
    }
}


/** Header card + the unit's clinical image item (1.2.70 IMG), verbatim from ConceptUnitContent. */
internal fun LazyListScope.conceptUnitHeaderItems(unit: ConceptUnitDto) {
    // Header: subject + counts.
    item {
        // Items 4+5 migration: LibCard surface, library foreground.
        sy.medpro.watani.ui.library.LibCard(
            modifier = Modifier.fillMaxWidth(),
            radius = 20.dp
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    unit.subject ?: "",
                    color = goldInk(),
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    unit.topic ?: "",
                    color = sy.medpro.watani.ui.library.libHeading(),
                    fontWeight = FontWeight.Bold,
                    fontSize = 19.sp
                )
                val meta = listOfNotNull(
                    unit.weight?.let { "الوزن في الدورات: $it" },
                    unit.watani?.let { "أسئلة البنك: $it" },
                    unit.damascus?.let { "أسئلة دمشق: $it" }
                )
                if (meta.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        meta.joinToString(" • "),
                        color = sy.medpro.watani.ui.library.libMuted(),
                        fontSize = 12.sp
                    )
                }
            }
        }
    }

    // 1.2.70 IMG: the unit's clinical image, directly under the
    // header card and before the explanation — its own list
    // item, present ONLY when the pack carries a usable image
    // reference for this unit. A unit without one composes no
    // item at all: the page is literally today's page (no
    // reserved space, no empty frame). When the reference
    // exists but the file is not in the local cache, the item
    // itself renders nothing (see ConceptUnitImage) — the pack
    // download is what guarantees the file, never this screen.
    val imagePath = conceptImageRelativePath(unit.image)
    if (imagePath != null) {
        item { ConceptUnitImage(imagePath = imagePath) }
    }
}

/** 1) شرح الفكرة — explanation sections in pack order. */
internal fun LazyListScope.conceptUnitExplanationItems(
    unit: ConceptUnitDto,
    bankQids: Set<String> = emptySet(),
    onOpenQuestionById: (String) -> Unit = {}
) {
    // 1) شرح الفكرة — explanation sections in pack order.
    val sections = unit.explanation.orEmpty()
        .filter { !it.h.isNullOrBlank() || !it.body.isNullOrBlank() }
    if (sections.isNotEmpty()) {
        item { ConceptBlockTitle("شرح الفكرة", Icons.Default.MenuBook) }
        items(sections) { section ->
            Column {
                if (!section.h.isNullOrBlank()) {
                    Text(
                        section.h,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = brandInk()
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                }
                if (!section.body.isNullOrBlank()) {
                    ConceptRichText(
                        section.body,
                        highlights = unit.highlights.orEmpty(),
                        bankQids = bankQids,
                        onOpenQuestionById = onOpenQuestionById
                    )
                }
            }
        }
    }
}

/** 2) أفخاخ الدورات. */
internal fun LazyListScope.conceptUnitTrapsItems(unit: ConceptUnitDto) {
    // 2) أفخاخ الدورات.
    val traps = unit.traps.orEmpty().filter { it.isNotBlank() }
    if (traps.isNotEmpty()) {
        item { ConceptBlockTitle("أفخاخ الدورات", Icons.Default.Warning) }
        items(traps) { trap ->
            Surface(
                color = errorInk().copy(alpha = 0.06f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(12.dp)) {
                    Icon(
                        Icons.Default.Warning,
                        contentDescription = null,
                        tint = errorInk(),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    ConceptRichText(trap, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

/** 3) اختبر نفسك. */
internal fun LazyListScope.conceptUnitSelfTestItems(
    unit: ConceptUnitDto,
    bankQids: Set<String>,
    onOpenQuestionById: (String) -> Unit
) {
    // 3) اختبر نفسك.
    val selfTests = unit.selfTest.orEmpty()
        .filter { !it.text.isNullOrBlank() && !it.options.isNullOrEmpty() }
    if (selfTests.isNotEmpty()) {
        item { ConceptBlockTitle("اختبر نفسك", Icons.Default.Quiz) }
        items(selfTests, key = { it.qid ?: it.text ?: "" }) { test ->
            ConceptSelfTestCard(
                test = test,
                bankAvailable = bankQids.contains(test.qid?.trim() ?: ""),
                onOpenQuestionById = onOpenQuestionById
            )
        }
    }
}

/** 4) الجدول الفارق. */
internal fun LazyListScope.conceptUnitDiffTableItem(unit: ConceptUnitDto) {
    // 4) الجدول الفارق.
    val diffTable = unit.diffTable
    if (diffTable != null &&
        !diffTable.columns.isNullOrEmpty() && !diffTable.rows.isNullOrEmpty()
    ) {
        item { ConceptBlockTitle("الجدول الفارق", Icons.Default.TableChart) }
        item { ConceptDiffTable(table = diffTable) }
    }
}

/** 5) ربط بين المواد. */
internal fun LazyListScope.conceptUnitCrossLinksItems(unit: ConceptUnitDto) {
    // 5) ربط بين المواد.
    val crossLinks = unit.crossLinks.orEmpty()
        .filter { !it.text.isNullOrBlank() || !it.subject.isNullOrBlank() }
    if (crossLinks.isNotEmpty()) {
        item { ConceptBlockTitle("ربط بين المواد", Icons.Default.Link) }
        items(crossLinks) { link ->
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    if (!link.subject.isNullOrBlank()) {
                        Text(
                            link.subject,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = brandInk()
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                    }
                    if (!link.text.isNullOrBlank()) {
                        ConceptRichText(link.text)
                    }
                }
            }
        }
    }
}

/** 6) حيلة الذاكرة — the hook is set apart from the body. */
internal fun LazyListScope.conceptUnitMnemonicItem(unit: ConceptUnitDto) {
    // 6) حيلة الذاكرة — the hook is set apart from the body.
    val mnemonic = unit.mnemonic
    if (mnemonic != null && (!mnemonic.body.isNullOrBlank() || !mnemonic.hook.isNullOrBlank())) {
        item { ConceptBlockTitle("حيلة الذاكرة", Icons.Default.Lightbulb) }
        item {
            // Items 4+5 migration: LibCard surface, library foreground.
            sy.medpro.watani.ui.library.LibCard(
                modifier = Modifier.fillMaxWidth(),
                radius = 20.dp
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    if (!mnemonic.body.isNullOrBlank()) {
                        Text(
                            mnemonic.body,
                            color = sy.medpro.watani.ui.library.libInk(),
                            fontSize = 14.sp,
                            lineHeight = 22.sp
                        )
                    }
                    if (!mnemonic.hook.isNullOrBlank()) {
                        if (!mnemonic.body.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(10.dp))
                        }
                        Surface(
                            color = goldInk().copy(alpha = 0.18f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.Lightbulb,
                                    contentDescription = null,
                                    tint = goldInk(),
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    mnemonic.hook,
                                    color = goldInk(),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    lineHeight = 22.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
