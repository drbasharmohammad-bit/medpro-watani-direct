package sy.medpro.watani.ui.features

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.MaroonDeep
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.errorInk
import sy.medpro.watani.ui.theme.lineColor

// Wave 5 cluster 5 batch 5.2: the ABG lab's cards split out of
// AbgLabScreen (NewClinicalFeaturesScreens.kt, same package) —
// verbatim moves; the five slider values live in one holder so
// the cards take a single parameter.

/** The ABG lab's five slider values, hoisted by AbgLabScreen. */
internal class AbgInputState {
    var ph by mutableFloatStateOf(DEFAULT_PH)
    var pco2 by mutableFloatStateOf(DEFAULT_PCO2)
    var hco3 by mutableFloatStateOf(DEFAULT_HCO3)
    var na by mutableFloatStateOf(DEFAULT_NA)
    var cl by mutableFloatStateOf(DEFAULT_CL)
}

@Composable
internal fun AbgHeaderCard() {
    Card(colors = CardDefaults.cardColors(containerColor = MaroonDeep), shape = RoundedCornerShape(16.dp)) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("محلل غازات الدم الشرياني ومفسر الفجوة الصواعدية", color = GoldAccent, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Spacer(modifier = Modifier.height(4.dp))
            Text("ادخل قيم المختبر لتظهر لك المقاربة التشخيصية التدريجية فوراً.", color = Color.White.copy(alpha = 0.9f), fontSize = 12.sp)
        }
    }
}

@Composable
internal fun AbgSlidersCard(inputs: AbgInputState) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("درجة الحموضة (pH): ${String.format(Locale.US, "%.2f", inputs.ph)}", fontWeight = FontWeight.Bold)
            Slider(value = inputs.ph, onValueChange = { inputs.ph = it }, valueRange = 6.8f..7.7f)

            Text("الضغط الجزئي لـ CO2 (PaCO2): ${inputs.pco2.toInt()} mmHg", fontWeight = FontWeight.Bold)
            Slider(value = inputs.pco2, onValueChange = { inputs.pco2 = it }, valueRange = 20f..80f)

            Text("البيكاربونات (HCO3-): ${inputs.hco3.toInt()} mEq/L", fontWeight = FontWeight.Bold)
            Slider(value = inputs.hco3, onValueChange = { inputs.hco3 = it }, valueRange = 10f..HCO3_SLIDER_MAX)

            Text("الصوديوم (Na+): ${inputs.na.toInt()} | الكلور (Cl-): ${inputs.cl.toInt()}", fontWeight = FontWeight.Bold)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Slider(value = inputs.na, onValueChange = { inputs.na = it }, valueRange = 120f..160f, modifier = Modifier.weight(1f))
                Slider(value = inputs.cl, onValueChange = { inputs.cl = it }, valueRange = 80f..130f, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
internal fun AbgInterpretationCard(
    anionGap: Float,
    primaryDisorder: String,
    anionGapStatus: String,
    ph: Float
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = brandInk().copy(alpha = 0.1f)),
        border = BorderStroke(1.dp, lineColor())
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("التفسير السريري الفوري:", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
            Text("• الاضطراب الأولي: $primaryDisorder", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text(
                "• الفجوة الصواعدية الحسابية (Anion Gap): ${String.format(Locale.US, "%.1f", anionGap)} " +
                    "mEq/L (المجال الطبيعي 8–12)",
                fontSize = 13.sp
            )
            if (ph < PH_ACIDOSIS_MAX) {
                Text("• تصنيف الحماض: $anionGapStatus", fontSize = 13.sp, color = errorInk(), fontWeight = FontWeight.Bold)
            }
        }
    }
}
