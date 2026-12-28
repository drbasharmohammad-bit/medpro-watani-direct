package sy.medpro.watani.ui.ecg

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.EcgStripDto
import sy.medpro.watani.ui.theme.brandInk

internal fun guidedCorrectForStep(s: Int, strip: EcgStripDto): String? = when (s) {
    0 -> strip.hr?.toString()
    1 -> strip.guided?.rhythmAr
    2 -> strip.guided?.axisAr
    else -> null
}

/** One pick-option card (batch 5.7 detekt cure: extracted
 * verbatim from [GuidedPickOptions]). */
@Composable
internal fun GuidedPickOptionCard(
    ui: GuidedReaderState,
    option: String,
    isPicked: Boolean,
    isCorrect: Boolean
) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
            .clickable(enabled = !ui.revealed) {
                ui.picked = option
                ui.revealed = true
                if (isCorrect) ui.correctPicks++
            },
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(
            containerColor = when {
                !ui.revealed -> MaterialTheme.colorScheme.surface
                isCorrect -> MaterialTheme.colorScheme.surfaceVariant
                isPicked -> MaterialTheme.colorScheme.errorContainer
                else -> MaterialTheme.colorScheme.surface
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Text(
            option + if (ui.revealed && isCorrect) " ✓" else if (ui.revealed && isPicked) " ✗" else "",
            modifier = Modifier.padding(12.dp),
            fontSize = 14.sp
        )
    }
}

/** The documented answer line shown once a pick is revealed
 * (batch 5.7 detekt cure: extracted verbatim from
 * [GuidedPickOptions]). */
@Composable
internal fun GuidedRevealedAnswerLine(ui: GuidedReaderState, step: Int, strip: EcgStripDto) {
    if (ui.revealed) {
        val correct = guidedCorrectForStep(step, strip)
        Text(sy.medpro.watani.data.tr(when (step) {
                0 -> "المعدّل الموثّق: ${strip.hr ?: "—"}/دقيقة"
                1 -> "النظم الموثّق: ${strip.guided?.rhythmAr ?: "—"}"
                else -> "المحور الموثّق: ${strip.guided?.axisAr ?: "—"}${strip.axis?.let { " ($it°)" } ?: ""}"
            }),
            fontSize = 13.sp,
            color = brandInk()
        )
        @Suppress("UNUSED_EXPRESSION") correct
    }
}

/** The measurement step's reveal section (batch 5.7 detekt
 * cure: extracted verbatim from [GuidedRevealSections]). */
@Composable
internal fun GuidedMeasurementReveal(ui: GuidedReaderState, guided: sy.medpro.watani.data.EcgGuidedDto?) {
    if (ui.step == MEASUREMENT_STEP_INDEX && !ui.revealed) {
        Spacer(Modifier.height(10.dp))
        OutlinedButton(onClick = { ui.revealed = true }) {
            Text(sy.medpro.watani.data.tr("قستُ — اكشف الموجودات"))
        }
    }
    if (ui.step == MEASUREMENT_STEP_INDEX && ui.revealed) {
        val findings = guided?.findingsAr ?: emptyList()
        if (findings.isEmpty()) {
            Text(sy.medpro.watani.data.tr("لا موجودات موثّقة بهذا الشريط بعد."), fontSize = 13.sp)
        } else {
            findings.forEach { Text(sy.medpro.watani.data.tr("• $it"), fontSize = 13.sp) }
        }
    }
}

/** The last step's reveal section (batch 5.7 detekt cure:
 * extracted verbatim from [GuidedRevealSections]). */
@Composable
internal fun GuidedConclusionReveal(ui: GuidedReaderState, guided: sy.medpro.watani.data.EcgGuidedDto?) {
    if (ui.step == LAST_STEP_INDEX && !ui.revealed) {
        Spacer(Modifier.height(10.dp))
        OutlinedButton(onClick = { ui.revealed = true }) {
            Text(sy.medpro.watani.data.tr("اكشف الخلاصة"))
        }
    }
    if (ui.step == LAST_STEP_INDEX && ui.revealed) {
        guided?.conclusionAr?.let {
            Text(sy.medpro.watani.data.tr("الخلاصة: $it"), fontSize = 14.sp, fontWeight = FontWeight.Medium)
        }
        val findings = guided?.findingsAr ?: emptyList()
        findings.forEach { Text(sy.medpro.watani.data.tr("• $it"), fontSize = 13.sp) }
    }
}
