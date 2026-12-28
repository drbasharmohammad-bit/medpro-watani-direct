package sy.medpro.watani.ui.osce

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.ProcedureDto
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.errorInk

/**
 * The procedures pack load state, held in one remembered object
 * (the DosingLoadState pattern): the disk reload + first-download
 * entry point live here so the wing body stays a flat dispatch.
 */
// Catch convention: T20 documented keep — same visible-error reload pattern as T9
// (carried from ProceduresWingScreen: its @Suppress scoped this catch while the
// reload lived inside that composable).
/** The ordered checklist steps of the procedure detail. */
internal fun LazyListScope.procedureStepItems(procedure: ProcedureDto) {
    items(procedure.orderedSteps(), key = { it.order ?: 0 }) { step ->
        Surface(
            color = brandInk().copy(alpha = 0.06f),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
                Surface(color = brandInk(), shape = RoundedCornerShape(8.dp)) {
                    Text(sy.medpro.watani.data.tr("${step.order ?: ""}"),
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
                        Text(sy.medpro.watani.data.tr("⚠ خطوة حرجة لسلامة المريض"), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = errorInk())
                    }
                }
            }
        }
    }
}

@Composable
internal fun ProcedureSourcesCard(procedure: ProcedureDto) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(sy.medpro.watani.data.tr("المصادر"), fontWeight = FontWeight.Bold, fontSize = 14.sp, color = brandInk())
            Spacer(modifier = Modifier.height(6.dp))
            procedure.sources?.forEach { src ->
                Text(sy.medpro.watani.data.tr("• ${src.name ?: ""}"), fontSize = 12.sp, lineHeight = 21.sp)
            }
            if (!procedure.sourceNote.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(procedure.sourceNote, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f), lineHeight = 21.sp)
            }
        }
    }
}

@Composable
internal fun ProcedureDetailActions(onStartTrain: () -> Unit, onBackToList: () -> Unit) {
    Spacer(modifier = Modifier.height(4.dp))
    Button(
        onClick = onStartTrain,
        modifier = Modifier.fillMaxWidth().height(50.dp),
        colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
        shape = MaterialTheme.shapes.medium
    ) {
        Icon(Icons.Default.PlayArrow, contentDescription = null)
        Spacer(modifier = Modifier.width(8.dp))
        Text(sy.medpro.watani.data.tr("تدرّب: رتّب الخطوات بنفسك"), fontWeight = FontWeight.Bold, fontSize = 15.sp)
    }
    Spacer(modifier = Modifier.height(8.dp))
    OutlinedButton(
        onClick = onBackToList,
        modifier = Modifier.fillMaxWidth().height(48.dp),
        shape = MaterialTheme.shapes.medium
    ) {
        Text(sy.medpro.watani.data.tr("العودة لقائمة الإجراءات"), fontWeight = FontWeight.Bold)
    }
}
