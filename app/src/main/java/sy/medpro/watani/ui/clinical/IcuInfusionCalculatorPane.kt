@file:Suppress("MaxLineLength") // نصوص عربية طويلة

package sy.medpro.watani.ui.clinical

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.MaroonDeep
import sy.medpro.watani.ui.theme.brandInk
import java.util.Locale

/** Batch 5.6: moved verbatim out of BedsideDosingAndIcuSuiteScreen.kt
 * (frozen host) into its own file; logic unchanged. */
@Composable
internal fun IcuInfusionCalculatorPane() {
    var selectedDrug by remember { mutableStateOf(AccreditedBedsideCatalog.icuDrugs.first()) }
    var weightKg by remember { mutableFloatStateOf(VASOPRESSOR_DEFAULT_WEIGHT_KG) }
    var doseMcgKgMin by remember(selectedDrug) { mutableFloatStateOf(selectedDrug.defaultDoseMcgKgMin) }

    val concentrationMcgPerMl = remember(selectedDrug) {
        (selectedDrug.standardDilutionMg * MG_TO_MCG) / selectedDrug.standardVolumeMl
    }
    val totalMcgPerMin = weightKg * doseMcgKgMin
    val rateMlPerHour = (totalMcgPerMin * MINUTES_PER_HOUR_F) / concentrationMcgPerMl
    val microDropsPerMin = rateMlPerHour // In microdrip set (60 gtt/mL), gtt/min == mL/hr

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item {
            IcuDrugPickerCard(
                selectedDrug = selectedDrug,
                concentrationMcgPerMl = concentrationMcgPerMl,
                onSelect = { selectedDrug = it }
            )
        }
        item {
            IcuWeightDoseCard(
                selectedDrug = selectedDrug,
                weightKg = weightKg,
                doseMcgKgMin = doseMcgKgMin,
                onWeightChange = { weightKg = it },
                onDoseChange = { doseMcgKgMin = it }
            )
        }
        item {
            IcuInfusionResultCard(
                selectedDrug = selectedDrug,
                rateMlPerHour = rateMlPerHour,
                microDropsPerMin = microDropsPerMin,
                totalMcgPerMin = totalMcgPerMin
            )
        }
    }
}

@Composable
private fun IcuDrugPickerCard(
    selectedDrug: VasopressorDrug,
    concentrationMcgPerMl: Float,
    onSelect: (VasopressorDrug) -> Unit
) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(text = sy.medpro.watani.data.tr("اختر الدواء الوعائي الفعال (Vasopressor / Inotrope):"),
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = brandInk()
                )
                Spacer(modifier = Modifier.height(8.dp))
                AccreditedBedsideCatalog.icuDrugs.forEach { drug ->
                    val isSelected = selectedDrug.id == drug.id
                    Surface(
                        color = if (isSelected) brandInk().copy(alpha = 0.1f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = UNSELECTED_ALPHA),
                        shape = RoundedCornerShape(10.dp),
                        border = if (isSelected) BorderStroke(1.5.dp, brandInk()) else null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clickable { onSelect(drug) }
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    drug.nameAr, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                                    color = if (isSelected) brandInk() else MaterialTheme.colorScheme.onSurface
                                )
                                Text(text = sy.medpro.watani.data.tr("التمديد القياسي: ${drug.standardDilutionMg.toInt()} mg في " +
                                            "${drug.standardVolumeMl.toInt()} mL " +
                                            "(${concentrationMcgPerMl.toInt()} mcg/mL)"),
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                                )
                            }
                            RadioButton(selected = isSelected, onClick = { onSelect(drug) })
                        }
                    }
                }
            }
        }
}

@Composable
private fun IcuWeightDoseCard(
    selectedDrug: VasopressorDrug,
    weightKg: Float,
    doseMcgKgMin: Float,
    onWeightChange: (Float) -> Unit,
    onDoseChange: (Float) -> Unit
) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(sy.medpro.watani.data.tr("وزن المريض:"), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Text(sy.medpro.watani.data.tr("${weightKg.toInt()} كغ"), fontWeight = FontWeight.Bold, fontSize = 14.sp, color = brandInk())
                }
                Slider(
                    value = weightKg,
                    onValueChange = onWeightChange,
                    valueRange = 40f..WEIGHT_SLIDER_MAX_KG,
                    colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.primary, activeTrackColor = MaterialTheme.colorScheme.primary)
                )

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(sy.medpro.watani.data.tr("الجرعة المطلوبة (mcg/kg/min):"), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Text(
                        text = String.format(Locale.US, "%.2f mcg/kg/min", doseMcgKgMin),
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = brandInk()
                    )
                }
                Slider(
                    value = doseMcgKgMin,
                    onValueChange = onDoseChange,
                    valueRange = selectedDrug.minDoseMcgKgMin..selectedDrug.maxDoseMcgKgMin,
                    colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.primary, activeTrackColor = MaterialTheme.colorScheme.primary)
                )
            }
        }
}

@Composable
private fun IcuInfusionResultCard(
    selectedDrug: VasopressorDrug,
    rateMlPerHour: Float,
    microDropsPerMin: Float,
    totalMcgPerMin: Float
) {
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaroonDeep),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Text(sy.medpro.watani.data.tr("نتيجة سرعة مضخة التسريب الوريدي الفورية"), color = GoldAccent, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = String.format(Locale.US, "%.1f mL/hr", rateMlPerHour),
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 26.sp
                        )
                        Text(text = sy.medpro.watani.data.tr("أو ${microDropsPerMin.toInt()} قطرة/دقيقة (بجهاز الميكرودريب 60 gtt/mL)"),
                            color = Color.White.copy(alpha = WHITE_OVERLAY_ALPHA),
                            fontSize = 12.sp
                        )
                    }
                    Surface(
                        color = GoldAccent.copy(alpha = 0.2f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = String.format(Locale.US, "%.1f mcg/min", totalMcgPerMin),
                            color = GoldAccent,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = Color.White.copy(alpha = 0.15f))
                Spacer(modifier = Modifier.height(8.dp))
                Text(sy.medpro.watani.data.tr("• الطيف المستقبلات: ${selectedDrug.receptorProfile}"), color = Color.White, fontSize = 12.sp)
                Spacer(modifier = Modifier.height(4.dp))
                Text(sy.medpro.watani.data.tr("• الاستطباب الأول: ${selectedDrug.firstLineIndicationAr}"), color = Color.White, fontSize = 12.sp)
                Spacer(modifier = Modifier.height(4.dp))
                Text(sy.medpro.watani.data.tr("• تنبيه سريري: ${selectedDrug.clinicalWarningAr}"), color = GoldAccent, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
        }
}
