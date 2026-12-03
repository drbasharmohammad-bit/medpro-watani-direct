package sy.medpro.watani.ui.osce

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.PendingActions
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import sy.medpro.watani.data.PackDownloadManager
import sy.medpro.watani.data.ProcedureDto
import sy.medpro.watani.data.ProcedureStepDto
import sy.medpro.watani.data.WataniRepository
import sy.medpro.watani.ui.drawer.DrawerScreenScaffold
import sy.medpro.watani.ui.skills.SkillsProgress
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.MaroonDeep
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.errorInk
import sy.medpro.watani.ui.theme.goldInk
import sy.medpro.watani.ui.theme.lineColor
import sy.medpro.watani.ui.theme.successInk

private const val SHUFFLE_GUARD_MAX = 12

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
// Catch convention: T20 documented keep — same visible-error reload pattern as T9.
@Suppress("TooGenericExceptionCaught")
fun ProceduresWingScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var procedures by remember { mutableStateOf<List<ProcedureDto>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var selected by remember { mutableStateOf<ProcedureDto?>(null) }
    var mode by remember { mutableStateOf(ProcedureMode.LIST) }

    // Disk-only reload (F6): reads the installed pack, silently
    // refreshes it if stale, falls back to the bundled procedures,
    // and settles the screen state. NEVER starts a download — a
    // reload that did would loop on the manager's completion
    // signal.
    suspend fun reloadProcedures() {
        isLoading = true
        errorMessage = null
        try {
            val repo = WataniRepository(context)
            var list = repo.getOsceProcedures()
            // 1.2.6: silently refresh a stale local pack (see
            // WataniRepository.refreshSectionIfStale).
            if (!list.isNullOrEmpty() && repo.refreshSectionIfStale("osce_procedures.json")) {
                list = repo.getOsceProcedures() ?: list
            }
            if (list.isNullOrEmpty()) {
                list = repo.getBundledOsceProcedures()
            }
            if (!list.isNullOrEmpty()) {
                procedures = list
            } else {
                errorMessage = "تعذر تحميل الإجراءات. يرجى التحقق من اتصال الإنترنت وإعادة المحاولة."
            }
        } catch (e: Exception) {
            errorMessage = "خطأ في الاتصال: ${e.localizedMessage ?: "تأكد من اتصالك بالإنترنت"}"
        } finally {
            isLoading = false
        }
    }

    // Entry point (cache audit fix F6, 1.2.45): with no pack on
    // disk, the first download is handed to the process-level
    // PackDownloadManager and the screen stays in its loading
    // state — leaving the screen no longer kills the transfer,
    // and the observers below reload from disk when it lands.
    suspend fun loadProcedures() {
        val repo = WataniRepository(context)
        if (repo.getOsceProcedures().isNullOrEmpty()) {
            isLoading = true
            errorMessage = null
            PackDownloadManager.startDownload(context, "osce_procedures.json")
        } else {
            reloadProcedures()
        }
    }

    LaunchedEffect(Unit) { loadProcedures() }

    // F6: the manager announces the pack's fate — completion
    // reloads from disk; failure also reloads, which settles the
    // screen through the bundled fallback (or the error text).
    val packState by PackDownloadManager.state.collectAsStateWithLifecycle()
    LaunchedEffect(packState.completedRuns["osce_procedures.json"]) {
        if (procedures.isEmpty() &&
            (packState.completedRuns["osce_procedures.json"] ?: 0) > 0
        ) {
            reloadProcedures()
        }
    }
    LaunchedEffect(packState.failed, packState.downloading) {
        if ("osce_procedures.json" in packState.failed &&
            "osce_procedures.json" !in packState.downloading && procedures.isEmpty()
        ) {
            reloadProcedures()
        }
    }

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
            when {
                isLoading -> Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator(color = brandInk())
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("جاري تحميل الإجراءات...", fontWeight = FontWeight.Bold, color = brandInk())
                }
                procedures.isEmpty() -> Column(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(Icons.Default.PendingActions, contentDescription = null, tint = goldInk(), modifier = Modifier.size(56.dp))
                    Spacer(modifier = Modifier.height(14.dp))
                    Text("تعذر تحميل الإجراءات", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = brandInk())
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = errorMessage ?: "حدث خطأ أثناء تحميل الإجراءات. يرجى إعادة المحاولة.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                    Button(
                        onClick = { coroutineScope.launch { loadProcedures() } },
                        colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("إعادة المحاولة", fontWeight = FontWeight.Bold)
                    }
                }
                mode == ProcedureMode.LIST -> ProceduresList(
                    procedures = procedures,
                    onOpen = { selected = it; mode = ProcedureMode.DETAIL }
                )
                mode == ProcedureMode.DETAIL && selected != null -> ProcedureDetail(
                    procedure = selected!!,
                    onStartTrain = { mode = ProcedureMode.TRAIN },
                    onBackToList = { mode = ProcedureMode.LIST; selected = null }
                )
                mode == ProcedureMode.TRAIN && selected != null -> ProcedureOrderingTrainer(
                    procedure = selected!!,
                    onDone = { mode = ProcedureMode.DETAIL }
                )
            }
        }
    }
}

@Composable
private fun ProceduresList(procedures: List<ProcedureDto>, onOpen: (ProcedureDto) -> Unit) {
    val context = LocalContext.current
    val changes by SkillsProgress.changes.collectAsStateWithLifecycle()
    val grouped = remember(procedures) { procedures.groupBy { it.category?.takeIf { c -> c.isNotBlank() } ?: "عام" } }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaroonDeep),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("الإجراءات العملية بقوائم فحص موثّقة المصدر", color = GoldAccent, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        "اقرأ قائمة الفحص لكل إجراء ثم تدرّب على ترتيب خطواته بنفسك — الخطوات الحرجة لسلامة المريض مُعلَّمة، وإخطاؤها يظهر لك صراحة.",
                        color = Color.White.copy(alpha = 0.9f), fontSize = 12.sp
                    )
                }
            }
        }
        grouped.forEach { (category, list) ->
            item(key = "cat_$category") {
                Text(category, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = brandInk(), modifier = Modifier.padding(top = 4.dp))
            }
            items(list, key = { it.id ?: it.ar ?: "" }) { proc ->
                val best = remember(changes, proc.id) {
                    proc.id?.let { SkillsProgress.bestProcedurePercent(context, it) } ?: -1
                }
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    border = BorderStroke(1.dp, lineColor()),
                    modifier = Modifier.fillMaxWidth().clickable { onOpen(proc) }
                ) {
                    Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Surface(shape = RoundedCornerShape(12.dp), color = brandInk().copy(alpha = 0.1f), modifier = Modifier.size(48.dp)) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Checklist, contentDescription = null, tint = brandInk())
                            }
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(proc.ar ?: "", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                "${proc.steps?.size ?: 0} خطوة" + if (best >= 0) " • أفضل ترتيب: $best%" else "",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                            )
                        }
                        Icon(Icons.Default.ChevronLeft, contentDescription = null, tint = brandInk())
                    }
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
            Text(title, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = brandInk())
            Spacer(modifier = Modifier.height(8.dp))
            items.forEach { line ->
                Row(modifier = Modifier.padding(vertical = 3.dp)) {
                    Text("•", color = brandInk(), fontWeight = FontWeight.Bold)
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
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item {
            Text(procedure.ar ?: "", fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 30.sp, color = brandInk())
            if (!procedure.en.isNullOrBlank()) {
                Text(procedure.en, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
            }
        }
        item { BulletSection("الاستطبابات", procedure.indicationsAr) }
        item { BulletSection("مضادات الاستطباب", procedure.contraindicationsAr) }
        item { BulletSection("التجهيزات", procedure.equipmentAr) }
        item {
            Text("قائمة الفحص بالترتيب الصحيح:", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
        }
        items(procedure.orderedSteps(), key = { it.order ?: 0 }) { step ->
            Surface(
                color = brandInk().copy(alpha = 0.06f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
                    Surface(color = brandInk(), shape = RoundedCornerShape(8.dp)) {
                        Text(
                            "${step.order ?: ""}",
                            color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(step.ar ?: "", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        if (!step.whyAr.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(step.whyAr, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                        }
                        if (step.critical == true) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text("⚠ خطوة حرجة لسلامة المريض", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = errorInk())
                        }
                    }
                }
            }
        }
        item { BulletSection("العناية بعد الإجراء والتوثيق", procedure.aftercareAr) }
        item { BulletSection("المضاعفات المحتملة", procedure.complicationsAr) }
        if (!procedure.sources.isNullOrEmpty() || !procedure.sourceNote.isNullOrBlank()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("المصادر", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = brandInk())
                        Spacer(modifier = Modifier.height(6.dp))
                        procedure.sources?.forEach { src ->
                            Text("• ${src.name ?: ""}", fontSize = 12.sp, lineHeight = 18.sp)
                        }
                        if (!procedure.sourceNote.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(procedure.sourceNote, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f), lineHeight = 18.sp)
                        }
                    }
                }
            }
        }
        item {
            Spacer(modifier = Modifier.height(4.dp))
            Button(
                onClick = onStartTrain,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                shape = MaterialTheme.shapes.medium
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("تدرّب: رتّب الخطوات بنفسك", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                onClick = onBackToList,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = MaterialTheme.shapes.medium
            ) {
                Text("العودة لقائمة الإجراءات", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun ProcedureOrderingTrainer(procedure: ProcedureDto, onDone: () -> Unit) {
    val context = LocalContext.current
    val ordered = remember(procedure.id) { procedure.orderedSteps() }
    val total = ordered.size

    var pool by remember(procedure.id) { mutableStateOf<List<ProcedureStepDto>>(emptyList()) }
    var placed by remember(procedure.id) { mutableStateOf<List<ProcedureStepDto>>(emptyList()) }
    var result by remember(procedure.id) { mutableStateOf<OrderingScore?>(null) }

    fun resetTrainer() {
        var shuffled = ordered.shuffled()
        if (total > 2) {
            var guard = 0
            while (shuffled == ordered && guard < SHUFFLE_GUARD_MAX) {
                shuffled = ordered.shuffled()
                guard++
            }
        }
        pool = shuffled
        placed = emptyList()
        result = null
    }
    LaunchedEffect(procedure.id) { resetTrainer() }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item {
            Text(procedure.ar ?: "", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = brandInk())
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                if (result == null) "اضغط الخطوات بالترتيب الصحيح لبناء قائمة الفحص. اضغط خطوة مرتّبة لإعادتها."
                else "النتيجة والترتيب الصحيح مع سبب كل خطوة:",
                fontSize = 12.5.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
            )
        }

        val score = result
        if (score == null) {
            item {
                Text("ترتيبك (${placed.size}/$total):", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = brandInk())
            }
            if (placed.isEmpty()) {
                item {
                    Text("لم ترتّب أي خطوة بعد.", fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                }
            }
            items(placed, key = { "p_${it.order}" }) { step ->
                val pos = placed.indexOf(step) + 1
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = brandInk().copy(alpha = 0.08f)),
                    border = BorderStroke(1.dp, lineColor()),
                    modifier = Modifier.fillMaxWidth().clickable {
                        placed = placed - step
                        pool = pool + step
                    }
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Surface(color = brandInk(), shape = RoundedCornerShape(8.dp)) {
                            Text(
                                "$pos",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(step.ar ?: "", fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                        if (step.critical == true) {
                            Icon(Icons.Default.Warning, contentDescription = "خطوة حرجة", tint = errorInk(), modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
            item {
                Text("الخطوات المتبقية:", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = brandInk())
            }
            items(pool, key = { "s_${it.order}" }) { step ->
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier.fillMaxWidth().clickable {
                        pool = pool - step
                        placed = placed + step
                    }
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.AddCircleOutline, contentDescription = null, tint = brandInk(), modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(step.ar ?: "", fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                        if (step.critical == true) {
                            Icon(Icons.Default.Warning, contentDescription = "خطوة حرجة", tint = errorInk(), modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
            item {
                Spacer(modifier = Modifier.height(6.dp))
                Button(
                    onClick = {
                        val correctOrders = ordered.map { it.order ?: 0 }
                        val studentOrders = placed.map { it.order ?: 0 }
                        val critical = ordered.filter { it.critical == true }.map { it.order ?: 0 }.toSet()
                        val sc = ProcedureScoring.score(correctOrders, studentOrders, critical)
                        result = sc
                        procedure.id?.let { SkillsProgress.recordProcedureAttempt(context, it, sc.percent) }
                    },
                    enabled = placed.size == total && total > 0,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Icon(Icons.Default.DoneAll, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("تحقق من الترتيب", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
            }
        } else {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaroonDeep),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("نتيجة ترتيب الخطوات", color = GoldAccent, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("${score.percent}%", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 42.sp)
                        Text(
                            "مواضع صحيحة: ${score.exactPositions} من ${score.totalSteps}",
                            color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp
                        )
                        if (score.missedCriticalOrders.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                "⚠ أخطأت ${score.missedCriticalOrders.size} خطوة حرجة لسلامة المريض — راجعها بالأسفل.",
                                color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    }
                }
            }
            item {
                Text("قائمة الفحص الصحيحة ومواضعك:", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
            }
            items(ordered, key = { "r_${it.order}" }) { step ->
                val idx = ordered.indexOf(step)
                val atRightPlace = score.positionCorrect.getOrNull(idx) == true
                val missedCritical = (step.order ?: -1) in score.missedCriticalOrders
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = when {
                            missedCritical -> errorInk().copy(alpha = 0.08f)
                            atRightPlace -> successInk().copy(alpha = 0.08f)
                            else -> MaterialTheme.colorScheme.surface
                        }
                    ),
                    border = BorderStroke(
                        1.dp,
                        when {
                            missedCritical -> errorInk()
                            atRightPlace -> successInk()
                            else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                        }
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
                        Icon(
                            if (atRightPlace) Icons.Default.CheckCircle else Icons.Default.Cancel,
                            contentDescription = null,
                            tint = if (atRightPlace) successInk() else errorInk(),
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${step.order}. ${step.ar ?: ""}", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            if (!step.whyAr.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(step.whyAr, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                            }
                            if (missedCritical) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text("⚠ أخطأت خطوة حرجة — وضعتها في غير موضعها الصحيح.", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = errorInk())
                            } else if (step.critical == true) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text("خطوة حرجة لسلامة المريض", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = brandInk())
                            }
                        }
                    }
                }
            }
            item {
                Spacer(modifier = Modifier.height(6.dp))
                Button(
                    onClick = { resetTrainer() },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("إعادة المحاولة بخلط جديد", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onDone,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Text("العودة لصفحة الإجراء", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
