@file:Suppress("MaxLineLength") // نصوص عربية طويلة

package sy.medpro.watani.ui.clinical

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.errorInk
import sy.medpro.watani.ui.theme.successInk
import sy.medpro.watani.ui.theme.warningInk
import java.util.Locale

/** Batch 5.6: moved verbatim out of BedsideDosingAndIcuSuiteScreen.kt
 * (frozen host) into its own file; logic unchanged. */
@Composable
internal fun FluidsAndParklandCalculatorPane() {
    var patientWeightKg by remember { mutableFloatStateOf(BURN_DEFAULT_WEIGHT_KG) }
    var burnTbsaPercent by remember { mutableFloatStateOf(BURN_DEFAULT_TBSA_PERCENT) }
    var measuredSerumNa by remember { mutableFloatStateOf(DEFAULT_SERUM_NA) }

    // Parkland Formula = 4 mL * Weight(kg) * %TBSA (2nd & 3rd degree burns)
    val totalParklandMl = PARKLAND_COEF * patientWeightKg * burnTbsaPercent
    val first8HoursMl = totalParklandMl / 2f
    val first8HoursRate = first8HoursMl / PARKLAND_FIRST_PERIOD_HOURS
    val next16HoursRate = (totalParklandMl / 2f) / PARKLAND_SECOND_PERIOD_HOURS

    // Free Water Deficit in Hypernatremia = TBW (0.6 * Wt) * ((Na / 140) - 1)
    val totalBodyWaterL = TBW_FACTOR * patientWeightKg
    val freeWaterDeficitL = if (measuredSerumNa > NA_REFERENCE_F) {
        totalBodyWaterL * ((measuredSerumNa / NA_REFERENCE_F) - 1f)
    } else 0f

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {

        item { ParklandCard(patientWeightKg, burnTbsaPercent, { patientWeightKg = it }, { burnTbsaPercent = it }) }
        item { FreeWaterDeficitCard(measuredSerumNa, freeWaterDeficitL, { measuredSerumNa = it }) }
    }
}

@Composable
private fun ParklandCard(patientWeightKg: Float, burnTbsaPercent: Float, onWeightChange: (Float) -> Unit, onTbsaChange: (Float) -> Unit) {
    val totalParklandMl = PARKLAND_COEF * patientWeightKg * burnTbsaPercent
    val first8HoursMl = totalParklandMl / 2f
    val first8HoursRate = first8HoursMl / PARKLAND_FIRST_PERIOD_HOURS
    val next16HoursRate = (totalParklandMl / 2f) / PARKLAND_SECOND_PERIOD_HOURS
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(text = sy.medpro.watani.data.tr("1. معادلة باركلاند لإنعاش الحروق (Parkland Burn Resuscitation - ATLS)"),
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = brandInk()
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(sy.medpro.watani.data.tr("وزن المريض:"), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text(sy.medpro.watani.data.tr("${patientWeightKg.toInt()} كغ"), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = brandInk())
            }
            Slider(
                value = patientWeightKg,
                onValueChange = onWeightChange,
                valueRange = 15f..130f,
                colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.primary, activeTrackColor = MaterialTheme.colorScheme.primary)
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(sy.medpro.watani.data.tr("نسبة مساحة الحرق (TBSA % للدرجة 2 و 3):"), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text(sy.medpro.watani.data.tr("${burnTbsaPercent.toInt()}%"), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = errorInk())
            }
            Slider(
                value = burnTbsaPercent,
                onValueChange = onTbsaChange,
                valueRange = TBSA_SLIDER_MIN_PERCENT..80f,
                colors = SliderDefaults.colors(thumbColor = errorInk(), activeTrackColor = errorInk())
            )

            ParklandResultSurface(totalParklandMl, first8HoursMl, first8HoursRate, next16HoursRate)
        }
    }
}

@Composable
private fun FreeWaterDeficitCard(measuredSerumNa: Float, freeWaterDeficitL: Float, onNaChange: (Float) -> Unit) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(text = sy.medpro.watani.data.tr("2. حاسبة عجز الماء الحر في فرط صوديوم الدم (Free Water Deficit)"),
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = brandInk()
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(sy.medpro.watani.data.tr("صوديوم المصل الحالي (Na+):"), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Text(sy.medpro.watani.data.tr("${measuredSerumNa.toInt()} mEq/L"), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = brandInk())
                }
                Slider(
                    value = measuredSerumNa,
                    onValueChange = onNaChange,
                    valueRange = 142f..175f,
                    colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.primary, activeTrackColor = MaterialTheme.colorScheme.primary)
                )

                Surface(
                    color = warningInk().copy(alpha = 0.14f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = String.format(Locale.US, "عجز الماء الحر المقدر: %.2f ليتر (%.0f mL)", freeWaterDeficitL, freeWaterDeficitL * ML_PER_L),
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = brandInk()
                        )
                        Text(text = sy.medpro.watani.data.tr("• قاعدة الأمان الذهبية (Harrison's): لا يجوز خفض أو رفع صوديوم المصل بأكثر من " +
                                    "8–10 mEq/L خلال 24 ساعة لتجنب الوذمة الدماغية (في فرط الصوديوم) أو انحلال " +
                                    "النخاعين الجسري المركزي ODS (في نقص الصوديوم)."),
                            fontSize = 12.sp,
                            color = brandInk(),
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
}

@Composable
private fun ParklandResultSurface(totalParklandMl: Float, first8HoursMl: Float, first8HoursRate: Float, next16HoursRate: Float) {
            Surface(
                color = brandInk().copy(alpha = 0.08f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(text = sy.medpro.watani.data.tr("إجمالي رينجر لاكتات (Ringer's Lactate) لأول 24 ساعة: ${totalParklandMl.toInt()} mL"),
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = brandInk()
                    )
                    Text(text = sy.medpro.watani.data.tr("• أول 8 ساعات (من لحظة حدوث الحرق): ${first8HoursMl.toInt()} mL بمعدل ${first8HoursRate.toInt()} mL/hr"),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(text = sy.medpro.watani.data.tr("• الـ 16 ساعة التالية: ${first8HoursMl.toInt()} mL بمعدل ${next16HoursRate.toInt()} mL/hr"),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(text = sy.medpro.watani.data.tr("ملاحظة ATLS: المعيار الأهم لكفاية الإنعاش هو الصبيب البولي (0.5 mL/kg/hr عند البالغ و 1 mL/kg/hr عند الطفل)."),
                        fontSize = 11.sp,
                        color = successInk(),
                        fontWeight = FontWeight.Bold
                    )
                }
            }

}
