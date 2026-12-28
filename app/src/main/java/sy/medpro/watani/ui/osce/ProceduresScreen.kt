package sy.medpro.watani.ui.osce

import android.content.Context
import androidx.compose.foundation.lazy.LazyListScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import sy.medpro.watani.data.ProcedureDto
import sy.medpro.watani.ui.CenteredContent
import sy.medpro.watani.ui.WidthBreakpoints
import sy.medpro.watani.ui.drawer.DrawerScreenScaffold
import sy.medpro.watani.ui.isWideWindow
import sy.medpro.watani.ui.isMediumWidth
import sy.medpro.watani.ui.skills.SkillsProgress
import sy.medpro.watani.ui.theme.brandInk

internal const val SHUFFLE_GUARD_MAX = 12

/**
 * OSCE procedures wing (build 1.2.6) — the «الإجراءات» entry inside
 * the OSCE section. Content = osce_procedures.json (15 procedures with
 * sourced checklists), loaded exactly like osce.json: downloaded
 * section first, manifest + downloadSection on first use, bundled
 * sample as the last fallback. Read view (indications /
 * contraindications / equipment / aftercare / complications / sources)
 * plus the ordering trainer: shuffled steps, tap-to-place sequencing,
 * exact-position scoring (ProcedureScoring), missed CRITICAL steps
 * flagged explicitly. Best score per procedure persists locally
 * (SkillsProgress).
 */
private enum class ProcedureMode { LIST, DETAIL, TRAIN }

@Composable
fun ProceduresWingScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    val loadState = remember { ProceduresLoadState(context) }
    var selected by remember { mutableStateOf<ProcedureDto?>(null) }
    var mode by remember { mutableStateOf(ProcedureMode.LIST) }

    LaunchedEffect(Unit) { loadState.load() }

    ProceduresPackEffects(loadState)

    fun goBack() {
        when (mode) {
            ProcedureMode.TRAIN -> mode = ProcedureMode.DETAIL
            ProcedureMode.DETAIL -> { mode = ProcedureMode.LIST; selected = null }
            ProcedureMode.LIST -> onBack()
        }
    }
    BackHandler { goBack() }

    DrawerScreenScaffold(
        title = when (mode) {
            ProcedureMode.LIST -> "الإجراءات العملية — OSCE"
            ProcedureMode.DETAIL -> selected?.ar ?: "الإجراء"
            ProcedureMode.TRAIN -> "رتّب الخطوات"
        },
        onBack = { goBack() }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(padding)
        ) {
            ProceduresWingBody(
                loadState = loadState,
                mode = mode,
                selected = selected,
                callbacks = ProceduresWingCallbacks(
                    onRetry = { coroutineScope.launch { loadState.load() } },
                    onOpen = { selected = it; mode = ProcedureMode.DETAIL },
                    onStartTrain = { mode = ProcedureMode.TRAIN },
                    onBackToList = { mode = ProcedureMode.LIST; selected = null },
                    onDone = { mode = ProcedureMode.DETAIL }
                )
            )
        }
    }
}

/** The navigation callbacks of [ProceduresWingBody], bundled
 * so the body keeps its load state and mode separate. */
internal class ProceduresWingCallbacks(
    val onRetry: () -> Unit,
    val onOpen: (ProcedureDto) -> Unit,
    val onStartTrain: () -> Unit,
    val onBackToList: () -> Unit,
    val onDone: () -> Unit
)

/** The mode dispatch of [ProceduresWingScreen]: loading / error /
 * list / detail / trainer inside the scaffold's box. */
@Composable
private fun ProceduresWingBody(
    loadState: ProceduresLoadState,
    mode: ProcedureMode,
    selected: ProcedureDto?,
    callbacks: ProceduresWingCallbacks
) {
    when {
        loadState.isLoading -> ProceduresLoadingState()
        loadState.procedures.isEmpty() -> ProceduresErrorState(
            errorMessage = loadState.errorMessage,
            onRetry = callbacks.onRetry
        )
        mode == ProcedureMode.LIST -> ProceduresList(
            procedures = loadState.procedures,
            onOpen = callbacks.onOpen
        )
        mode == ProcedureMode.DETAIL && selected != null -> ProcedureDetail(
            procedure = selected!!,
            onStartTrain = callbacks.onStartTrain,
            onBackToList = callbacks.onBackToList
        )
        mode == ProcedureMode.TRAIN && selected != null -> ProcedureOrderingTrainer(
            procedure = selected!!,
            onDone = callbacks.onDone
        )
    }
}

@Composable
private fun ProceduresList(procedures: List<ProcedureDto>, onOpen: (ProcedureDto) -> Unit) {
    val context = LocalContext.current
    val changes by SkillsProgress.changes.collectAsStateWithLifecycle()
    val grouped = remember(procedures) { procedures.groupBy { it.category?.takeIf { c -> c.isNotBlank() } ?: "عام" } }
    // Tablet 1.2.75: hoisted — LazyColumn's scope is not @Composable.
    val mediumWidth = isMediumWidth()

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item {
            ProceduresListHeader()
        }
        grouped.forEach { (category, list) ->
            item(key = "cat_$category") {
                Text(category, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = brandInk(), modifier = Modifier.padding(top = 4.dp))
            }
            // Tablet 1.2.75: two cards per row at ≥600 dp
            // (chunked rows inside each category group).
            if (mediumWidth) {
                val rows = list.chunked(2)
                items(rows, key = { it.first().id ?: it.first().ar ?: "" }) { row ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        row.forEach { proc ->
                            val best = remember(changes, proc.id) {
                                proc.id?.let { SkillsProgress.bestProcedurePercent(context, it) } ?: -1
                            }
                            Box(modifier = Modifier.weight(1f)) {
                                ProcedureListRow(
                                    proc = proc,
                                    best = best,
                                    onOpen = { onOpen(proc) }
                                )
                            }
                        }
                        if (row.size == 1) Spacer(modifier = Modifier.weight(1f))
                    }
                }
            } else {
                items(list, key = { it.id ?: it.ar ?: "" }) { proc ->
                    val best = remember(changes, proc.id) {
                        proc.id?.let { SkillsProgress.bestProcedurePercent(context, it) } ?: -1
                    }
                    ProcedureListRow(
                        proc = proc,
                        best = best,
                        onOpen = { onOpen(proc) }
                    )
                }
            }
        }
    }
}

@Composable
private fun BulletSection(title: String, items: List<String>?) {
    if (items.isNullOrEmpty()) return
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(sy.medpro.watani.data.tr(title), fontWeight = FontWeight.Bold, fontSize = 14.sp, color = brandInk())
            Spacer(modifier = Modifier.height(8.dp))
            items.forEach { line ->
                Row(modifier = Modifier.padding(vertical = 3.dp)) {
                    Text(sy.medpro.watani.data.tr("•"), color = brandInk(), fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(line, fontSize = 13.sp, lineHeight = 20.sp, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ProcedureDetail(
    procedure: ProcedureDto,
    onStartTrain: () -> Unit,
    onBackToList: () -> Unit
) {
    // Tablet 1.2.75: the detail reads at READING_MAX (880 dp),
    // centred — the bullet sections no longer stretch edge to edge.
    CenteredContent(maxWidth = WidthBreakpoints.READING_MAX) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item {
            ProcedureDetailHeader(procedure)
        }
        item { BulletSection("الاستطبابات", procedure.indicationsAr) }
        item { BulletSection("مضادات الاستطباب", procedure.contraindicationsAr) }
        item { BulletSection("التجهيزات", procedure.equipmentAr) }
        item {
            Text(sy.medpro.watani.data.tr("قائمة الفحص بالترتيب الصحيح:"), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
        }
        procedureStepItems(procedure)
        item { BulletSection("العناية بعد الإجراء والتوثيق", procedure.aftercareAr) }
        item { BulletSection("المضاعفات المحتملة", procedure.complicationsAr) }
        if (!procedure.sources.isNullOrEmpty() || !procedure.sourceNote.isNullOrBlank()) {
            item {
                ProcedureSourcesCard(procedure)
            }
        }
        item {
            ProcedureDetailActions(onStartTrain = onStartTrain, onBackToList = onBackToList)
        }
    }
    }
}

@Composable
private fun ProcedureOrderingTrainer(procedure: ProcedureDto, onDone: () -> Unit) {
    val context = LocalContext.current
    val trainer = remember(procedure.id) { ProcedureTrainerState(procedure) }
    LaunchedEffect(procedure.id) { trainer.resetTrainer() }
    // Tablet 1.2.75: hoisted — LazyColumn's scope is not @Composable.
    val expandedWidth = isWideWindow()

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item {
            TrainerHeader(procedure = procedure, hasResult = trainer.result != null)
        }

        val score = trainer.result
        if (score == null && expandedWidth) {
            procedureOrderingExpanded(trainer, context)
        } else if (score == null) {
            placedStepItems(
                placed = trainer.placed,
                total = trainer.total,
                onUnplace = { step -> trainer.unplace(step) }
            )
            poolStepItems(
                pool = trainer.pool,
                onPlace = { step -> trainer.place(step) }
            )
            item {
                TrainerCheckButton(
                    enabled = trainer.placed.size == trainer.total && trainer.total > 0,
                    onCheck = { trainer.check(context) }
                )
            }
        } else {
            item {
                TrainerScoreCard(score)
            }
            trainerResultItems(ordered = trainer.ordered, score = score)
            item {
                TrainerResultActions(onRetry = { trainer.resetTrainer() }, onDone = onDone)
            }
        }
    }
}

/** The expanded two-pane trainer: the placed sequence on the
 * left, the step pool on the right, with the check button
 * fixed below both panes. */
private fun LazyListScope.procedureOrderingExpanded(trainer: ProcedureTrainerState, context: Context) {
    // Tablet 1.2.75: two panes — the placed sequence on
    // the left, the step pool on the right — with the
    // check button fixed below both panes.
    item {
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            androidx.compose.foundation.lazy.LazyColumn(
                modifier = Modifier.weight(1f).height(520.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                placedStepItems(
                    placed = trainer.placed,
                    total = trainer.total,
                    onUnplace = { step -> trainer.unplace(step) }
                )
            }
            androidx.compose.foundation.lazy.LazyColumn(
                modifier = Modifier.weight(1f).height(520.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                poolStepItems(
                    pool = trainer.pool,
                    onPlace = { step -> trainer.place(step) }
                )
            }
        }
    }
    item {
        TrainerCheckButton(
            enabled = trainer.placed.size == trainer.total && trainer.total > 0,
            onCheck = { trainer.check(context) }
        )
    }
}
