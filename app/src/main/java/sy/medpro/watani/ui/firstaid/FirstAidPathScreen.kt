package sy.medpro.watani.ui.firstaid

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.FirstAidIndexDto
import sy.medpro.watani.data.FirstAidUnitSummaryDto
import sy.medpro.watani.ui.isWideWindow
import sy.medpro.watani.ui.isMediumWidth
import sy.medpro.watani.ui.theme.NotoSansArabicFontFamily

/** The bundled host state of [FirstAidPathScreen] (batch 5.4
 * §3.1(P)): the step, its index, the activation flag and the free
 * unit ids; the navigation callbacks stay separate. */
data class FaPathScreenState(
    val step: Int,
    val index: FirstAidIndexDto,
    val activated: Boolean = true,
    val freeUnitIds: Set<String> = emptySet()
)

/** The path context shared by every system block of a path screen
 * (batch 5.4 §3.1(P)). */
internal data class FaPathContext(
    val step: Int,
    val index: FirstAidIndexDto,
    val byId: Map<String?, FirstAidUnitSummaryDto>,
    val pathIds: List<String>,
    val sessionIds: Set<String>
)

/** The per-screen flags shared by every system block (batch 5.4). */
internal data class FaPathFlags(
    val suggestedNextId: String?,
    val activated: Boolean,
    val freeUnitIds: Set<String>
)

/** The navigation callbacks of a path screen (batch 5.4). */
internal data class FaPathCallbacks(
    val onOpenUnit: (String) -> Unit,
    val onOpenBooklet: (sy.medpro.watani.data.FirstAidBookletDto) -> Unit
)

/**
 * Path screen (merge phase 5, design model 02-path): one book's
 * systems in book order, each system's units as levels with their
 * live state from [FirstAidProgress], a booklet chip on every system
 * that has one, and the path's overall progress card. On medium+
 * widths the systems flow in two columns.
 *
 * Build 1.2.38: NO hard locks (doctor's decision) — every level is
 * openable on request; the book order stays visible as the suggested
 * path («التالي المقترح» marks the first undone unit). Units beyond
 * the free first three carry a «بالتفعيل» chip when the account is
 * not activated; the click still routes to the host, which shows the
 * activation dialog instead of the content.
 */
@Composable
fun FirstAidPathScreen(
    state: FaPathScreenState,
    onBack: () -> Unit,
    onOpenUnit: (unitId: String) -> Unit,
    onOpenBooklet: (sy.medpro.watani.data.FirstAidBookletDto) -> Unit
) {
    val step = state.step
    val index = state.index
    val context = LocalContext.current
    val derived = rememberFaPathDerived(step, index, context)
    val units = derived.units
    val byId = derived.byId
    val sessionIds = derived.sessionIds
    val pathIds = derived.pathIds
    val doneCount = derived.doneCount
    val suggestedNextId = derived.suggestedNextId
    val currentSystemAr = derived.currentSystemAr
    val wide = isMediumWidth()
    // Tablet 1.2.75: hoisted — LazyColumn's scope is not @Composable.
    val expanded = isWideWindow() // tabletCardsRoomy: 3 columns only on a genuinely wide window

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(faScreenBackground()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            FaScreenHeader(
                title = if (step == 2) "Step 2 — التطبيق السريري" else "Step 1 — الأساسيات",
                // Count reconciliation (1.2.38, item D): the path
                // lists kind != "integration" units only; the step's
                // package ALSO carries its integration sessions, and
                // the two add up to the index's full unit count —
                // Step 1: 77 + 10 = 87 · Step 2: 61 + 6 = 67.
                subtitle = sy.medpro.watani.data.tr("${pathIds.size} وحدة بالمسار + ${sessionIds.size} جلسات تكامل = ${units.size} بالحزمة · ") +
                        "${index.systems.orEmpty().size} نظامًا بترتيب فصول الكتاب",
                onBack = onBack
            )
        }

        // Overall progress card (.overall).
        item { FaPathProgressCard(doneCount, pathIds.size, currentSystemAr) }

        // Systems, each with its level rows.
        faSystemItems(
            systems = index.systems.orEmpty(),
            wide = wide,
            expanded = expanded,
            context = FaPathContext(step, index, byId, pathIds, sessionIds),
            flags = FaPathFlags(suggestedNextId, state.activated, state.freeUnitIds),
            callbacks = FaPathCallbacks(onOpenUnit, onOpenBooklet)
        )

        item {
            Text(sy.medpro.watani.data.tr(if (step == 2) {
                    "ترتيب فصول الكتاب مقترح لا إلزامي — كل وحدة قابلة للفتح مباشرة، ونجاح اختبار الخروج بـ60% فأكثر يُحسب إتمامًا للوحدة"
                } else {
                    "ترتيب فصول الكتاب مقترح لا إلزامي — كل وحدة قابلة للفتح مباشرة، وإتمام التدريب يُحسب إتمامًا للوحدة"
                }),
                fontFamily = NotoSansArabicFontFamily, fontSize = 10.8.sp, color = faMuted(),
                modifier = Modifier.fillMaxWidth(),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
internal fun FaSystemBlock(
    context: FaPathContext,
    flags: FaPathFlags,
    system: sy.medpro.watani.data.FirstAidSystemDto,
    callbacks: FaPathCallbacks
) {
    val appContext = LocalContext.current
    val step = context.step
    val systemUnits = system.units.orEmpty().filter { context.byId[it]?.kind != "integration" }
    val doneInSystem = systemUnits.count { FirstAidProgress.isUnitDone(appContext, step, it) }
    val booklet = remember(context.index, system.code) {
        bookletForSystem(context.index, system.code, system.sectionEn)
    }
    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        FaSystemHeader(system, systemUnits.size, doneInSystem, booklet != null)
        if (booklet != null) {
            BookletRow(
                step = step, booklet = booklet,
                title = bookletDisplayTitle(booklet, context.index.systems.orEmpty())
            ) { callbacks.onOpenBooklet(booklet) }
        }
        systemUnits.forEachIndexed { positionInSystem, unitId ->
            val summary = context.byId[unitId]
            val status = FirstAidProgress.status(appContext, step, context.pathIds, unitId, context.sessionIds)
            FaLevelRow(
                state = FaLevelRowState(
                    position = (context.pathIds.indexOf(unitId) + 1).coerceAtLeast(1),
                    title = summary?.titleAr ?: unitId,
                    sub = "تدريب ${summary?.quizCount ?: "—"}" +
                        (if (step == 2) " · مدخل ${summary?.precheckCount ?: "—"} · خروج ${summary?.exitcheckCount ?: "—"}" else "") +
                        " · بطاقات ${summary?.flashcardCount ?: "—"}",
                    status = status
                ),
                flags = FaLevelRowFlags(
                    exitFraction = if (step == 2) FirstAidProgressStages.exitBestFraction(appContext, unitId) else null,
                    trainDone = FirstAidProgressStages.isTrainingDone(appContext, unitId),
                    isSuggestedNext = unitId == flags.suggestedNextId,
                    needsActivation = !flags.activated && unitId !in flags.freeUnitIds
                ),
                onClick = { callbacks.onOpenUnit(unitId) }
            )
            if (positionInSystem < systemUnits.lastIndex) {
                // connector tick between levels (.connector)
                Box(
                    modifier = Modifier
                        .padding(start = 32.dp)
                        .size(width = 2.dp, height = 0.dp)
                ) {}
            }
        }
    }
}

/** The bundled row state of [FaLevelRow] (batch 5.4 §3.1(P)). */
internal data class FaLevelRowState(
    val position: Int,
    val title: String,
    val sub: String,
    val status: FirstAidProgressRules.UnitStatus
)

/** The bundled row flags of [FaLevelRow] (batch 5.4 §3.1(P)). */
internal data class FaLevelRowFlags(
    val exitFraction: Double?,
    val trainDone: Boolean,
    val isSuggestedNext: Boolean,
    val needsActivation: Boolean
)

@Composable
internal fun FaLevelRow(
    state: FaLevelRowState,
    flags: FaLevelRowFlags,
    onClick: () -> Unit
) {
    val status = state.status
    val isNow = status == FirstAidProgressRules.UnitStatus.AVAILABLE && (flags.trainDone || flags.exitFraction != null)
    // 1.2.38: the row is ALWAYS clickable — no hard locks. A gated
    // row's click reaches the host, which shows the activation
    // dialog instead of the unit.
    FaCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 11.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
        ) {
            FaLevelDisc(status, isNow, state.position)
            Column(modifier = Modifier.weight(1f)) {
                Text(sy.medpro.watani.data.tr(state.title),
                    fontFamily = sy.medpro.watani.ui.theme.NotoKufiFontFamily, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                    fontSize = 14.5.sp,
                    color = faHeading()
                )
                Text(
                    state.sub,
                    fontFamily = NotoSansArabicFontFamily,
                    fontSize = 11.3.sp, color = faMuted()
                )
                if (status == FirstAidProgressRules.UnitStatus.AVAILABLE && flags.exitFraction != null) {
                    FaProgressBar(
                        fraction = flags.exitFraction.toFloat(),
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
            }
            FaLevelChip(status, flags.needsActivation, isNow, flags.isSuggestedNext)
        }
    }
}
