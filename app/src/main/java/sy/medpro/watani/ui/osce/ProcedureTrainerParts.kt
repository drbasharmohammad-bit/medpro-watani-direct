package sy.medpro.watani.ui.osce

import android.content.Context
import sy.medpro.watani.ui.skills.SkillsProgress
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.ProcedureDto
import sy.medpro.watani.data.ProcedureStepDto
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.MaroonDeep
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.errorInk
import sy.medpro.watani.ui.theme.lineColor
import sy.medpro.watani.ui.theme.successInk

/**
 * The procedures pack load state, held in one remembered object
 * (the DosingLoadState pattern): the disk reload + first-download
 * entry point live here so the wing body stays a flat dispatch.
 */
// Catch convention: T20 documented keep — same visible-error reload pattern as T9
// (carried from ProceduresWingScreen: its @Suppress scoped this catch while the
// reload lived inside that composable).
/**
 * The ordering trainer's state: the shuffled pool, the student's
 * placement and the scored result, with the reset + scoring
 * operations (the trainer composable's old local state, held in
 * one remembered object).
 */
internal class ProcedureTrainerState(val procedure: ProcedureDto) {
    val ordered: List<ProcedureStepDto> = procedure.orderedSteps()
    val total: Int = ordered.size

    var pool by mutableStateOf<List<ProcedureStepDto>>(emptyList())
    var placed by mutableStateOf<List<ProcedureStepDto>>(emptyList())
    var result by mutableStateOf<OrderingScore?>(null)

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

    fun unplace(step: ProcedureStepDto) {
        placed = placed - step
        pool = pool + step
    }

    fun place(step: ProcedureStepDto) {
        pool = pool - step
        placed = placed + step
    }

    fun check(context: Context) {
        val correctOrders = ordered.map { it.order ?: 0 }
        val studentOrders = placed.map { it.order ?: 0 }
        val critical = ordered.filter { it.critical == true }.map { it.order ?: 0 }.toSet()
        val sc = ProcedureScoring.score(correctOrders, studentOrders, critical)
        result = sc
        procedure.id?.let { SkillsProgress.recordProcedureAttempt(context, it, sc.percent) }
    }
}

@Composable
internal fun TrainerHeader(procedure: ProcedureDto, hasResult: Boolean) {
    Text(procedure.ar ?: "", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = brandInk())
    Spacer(modifier = Modifier.height(4.dp))
    Text(
        if (!hasResult) "اضغط الخطوات بالترتيب الصحيح لبناء قائمة الفحص. اضغط خطوة مرتّبة لإعادتها."
        else "النتيجة والترتيب الصحيح مع سبب كل خطوة:",
        fontSize = 12.5.sp,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
    )
}

/** The placed-steps block of the ordering trainer: header, the
 * empty note, and one card per placed step (tap returns it). */
internal fun LazyListScope.placedStepItems(
    placed: List<ProcedureStepDto>,
    total: Int,
    onUnplace: (ProcedureStepDto) -> Unit
) {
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
            modifier = Modifier.fillMaxWidth().clickable { onUnplace(step) }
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
}

/** The remaining-steps block of the ordering trainer: header +
 * one card per pooled step (tap places it). */
internal fun LazyListScope.poolStepItems(
    pool: List<ProcedureStepDto>,
    onPlace: (ProcedureStepDto) -> Unit
) {
    item {
        Text("الخطوات المتبقية:", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = brandInk())
    }
    items(pool, key = { "s_${it.order}" }) { step ->
        Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier.fillMaxWidth().clickable { onPlace(step) }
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
}

@Composable
internal fun TrainerCheckButton(enabled: Boolean, onCheck: () -> Unit) {
    Spacer(modifier = Modifier.height(6.dp))
    Button(
        onClick = onCheck,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().height(50.dp),
        colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
        shape = MaterialTheme.shapes.medium
    ) {
        Icon(Icons.Default.DoneAll, contentDescription = null)
        Spacer(modifier = Modifier.width(8.dp))
        Text("تحقق من الترتيب", fontWeight = FontWeight.Bold, fontSize = 15.sp)
    }
}

@Composable
internal fun TrainerScoreCard(score: OrderingScore) {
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

/** The result list of the ordering trainer: header + one card per
 * step in the correct order, marked against the student's run. */
internal fun LazyListScope.trainerResultItems(
    ordered: List<ProcedureStepDto>,
    score: OrderingScore
) {
    item {
        Text("قائمة الفحص الصحيحة ومواضعك:", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
    }
    items(ordered, key = { "r_${it.order}" }) { step ->
        val idx = ordered.indexOf(step)
        TrainerResultRow(
            step = step,
            atRightPlace = score.positionCorrect.getOrNull(idx) == true,
            missedCritical = (step.order ?: -1) in score.missedCriticalOrders
        )
    }
}

@Composable
internal fun TrainerResultRow(
    step: ProcedureStepDto,
    atRightPlace: Boolean,
    missedCritical: Boolean
) {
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

@Composable
internal fun TrainerResultActions(onRetry: () -> Unit, onDone: () -> Unit) {
    Spacer(modifier = Modifier.height(6.dp))
    Button(
        onClick = onRetry,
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
