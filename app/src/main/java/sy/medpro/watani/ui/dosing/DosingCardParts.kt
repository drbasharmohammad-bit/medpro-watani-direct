package sy.medpro.watani.ui.dosing

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.DosingDrillDto
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.errorInk
import sy.medpro.watani.ui.theme.successInk

/** The bundled card state of the dosing drill card (batch 5.4
 * §3.1(P)): the drill, its position in the session, the session size
 * and the current choice; the choose/next callbacks stay separate. */
internal data class DosingDrillState(
    val drill: DosingDrillDto,
    val position: Int,
    val total: Int,
    val chosen: Int?
)

@Composable
internal fun DosingDrillHeader(state: DosingDrillState) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(state.drill.drug ?: "", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = brandInk())
        Surface(color = brandInk().copy(alpha = 0.1f), shape = RoundedCornerShape(8.dp)) {
            Text(
                "تدريب ${state.position} من ${state.total}",
                fontSize = 12.sp, fontWeight = FontWeight.Bold, color = brandInk(),
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
    LinearProgressIndicator(
        progress = { state.position.toFloat() / state.total.coerceAtLeast(1) },
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp)
    )
}

@Composable
internal fun DosingScenarioCard(drill: DosingDrillDto) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("الحالة:", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = brandInk())
            Spacer(modifier = Modifier.height(4.dp))
            Text(drill.scenarioAr ?: "", fontSize = 14.sp, lineHeight = 22.sp)
            val patient = drill.patient
            if (patient != null) {
                Spacer(modifier = Modifier.height(8.dp))
                val sexAr = when (patient.sex) { "M" -> "ذكر"; "F" -> "أنثى"; else -> patient.sex ?: "" }
                val parts = listOfNotNull(
                    patient.age?.let { "العمر: $it سنة" },
                    sexAr.takeIf { it.isNotBlank() }?.let { "الجنس: $it" },
                    formatWeight(patient.weightKg).takeIf { it.isNotBlank() }?.let { "الوزن: $it كغ" }
                )
                if (parts.isNotEmpty()) {
                    Text(parts.joinToString(" • "), fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f))
                }
            }
        }
    }
}

@Composable
internal fun DosingOptionCard(
    text: String,
    isChosen: Boolean,
    isCorrect: Boolean,
    answered: Boolean,
    onClick: () -> Unit
) {
    val container = when {
        !answered -> MaterialTheme.colorScheme.surface
        isCorrect -> successInk().copy(alpha = 0.1f)
        isChosen -> errorInk().copy(alpha = 0.08f)
        else -> MaterialTheme.colorScheme.surface
    }
    val border = when {
        !answered -> BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
        isCorrect -> BorderStroke(1.dp, successInk())
        isChosen -> BorderStroke(1.dp, errorInk())
        else -> BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
    }
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = container),
        border = border,
        modifier = Modifier.fillMaxWidth().clickable(enabled = !answered) { onClick() }
    ) {
        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(text, fontSize = 13.5.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            if (answered && isCorrect) {
                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = successInk(), modifier = Modifier.size(20.dp))
            } else if (answered && isChosen) {
                Icon(Icons.Default.Cancel, contentDescription = null, tint = errorInk(), modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
internal fun DosingVerdictCard(drill: DosingDrillDto, wasCorrect: Boolean, correctText: String) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (wasCorrect) successInk().copy(alpha = 0.08f) else errorInk().copy(alpha = 0.06f)
        ),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                if (wasCorrect) "إجابة صحيحة ✓" else "إجابة خاطئة — الصواب: $correctText",
                fontWeight = FontWeight.Bold, fontSize = 14.sp,
                color = if (wasCorrect) successInk() else errorInk()
            )
            if (!drill.explanationAr.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(drill.explanationAr, fontSize = 13.sp, lineHeight = 20.sp)
            }
            val src = drill.source
            if (src != null && (!src.name.isNullOrBlank() || !src.detail.isNullOrBlank())) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "المصدر: ${src.name ?: ""}" + if (!src.detail.isNullOrBlank()) " — ${src.detail}" else "",
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                    lineHeight = 17.sp
                )
            }
        }
    }
}

@Composable
internal fun DosingNextButton(isLast: Boolean, onNext: () -> Unit) {
    Button(
        onClick = onNext,
        modifier = Modifier.fillMaxWidth().height(50.dp),
        colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
        shape = MaterialTheme.shapes.medium
    ) {
        Text(if (isLast) "إنهاء الجلسة ورؤية النتيجة" else "التدريب التالي", fontWeight = FontWeight.Bold, fontSize = 15.sp)
    }
}
