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
import androidx.compose.foundation.lazy.items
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.goldInk
import sy.medpro.watani.ui.theme.successInk
import java.util.Locale

/** Batch 5.6: moved verbatim out of BedsideDosingAndIcuSuiteScreen.kt
 * (frozen host) into its own file; logic unchanged. */
@Composable
internal fun HarrietLanePediatricDosingPane() {
    var childWeightKg by remember { mutableFloatStateOf(CHILD_DEFAULT_WEIGHT_KG) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item {
            PediatricWeightCard(childWeightKg) { childWeightKg = it }
        }

        items(AccreditedBedsideCatalog.pediatricDrugs, key = { it.nameEn }) { med ->
            PediatricDrugCard(med, childWeightKg)
        }
    }
}

@Composable
private fun PediatricWeightCard(childWeightKg: Float, onWeightChange: (Float) -> Unit) {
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
                    Text(sy.medpro.watani.data.tr("وزن الطفل (Harriet Lane Weight Dosing):"), fontWeight = FontWeight.Bold, fontSize = 14.sp, color = brandInk())
                    Text(
                        text = String.format(Locale.US, "%.1f كغ", childWeightKg),
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = brandInk()
                    )
                }
                Slider(
                    value = childWeightKg,
                    onValueChange = onWeightChange,
                    valueRange = CHILD_WEIGHT_RANGE_MIN_KG..45f,
                    colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.primary, activeTrackColor = MaterialTheme.colorScheme.primary)
                )
            }
        }
}

@Composable
private fun PediatricDrugCard(med: PediatricMedication, childWeightKg: Float) {
        val rawDoseMg = (childWeightKg * med.doseMgPerKg).coerceAtMost(med.maxSingleDoseMg)
        val suspensionMl = if (med.suspensionMgPer5Ml > 0f) {
            (rawDoseMg * SUSPENSION_VOLUME_ML) / med.suspensionMgPer5Ml
        } else 0f

        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(med.nameAr, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
                Text(med.indicationAr, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                Spacer(modifier = Modifier.height(8.dp))

                PediatricDoseSurface(med, rawDoseMg, suspensionMl)
                Spacer(modifier = Modifier.height(6.dp))
                Text(sy.medpro.watani.data.tr("• المعادلة المعتمدة: ${med.doseMgPerKg} mg/kg/dose (الحد الأقصى للجرعة: ${med.maxSingleDoseMg.toInt()} mg)"), fontSize = 11.sp)
                Text(sy.medpro.watani.data.tr("• تنبيه Harriet Lane: ${med.noteAr}"), fontSize = 11.sp, color = goldInk(), fontWeight = FontWeight.Medium)
            }
        }
}

@Composable
private fun PediatricDoseSurface(med: PediatricMedication, rawDoseMg: Float, suspensionMl: Float) {
            Surface(
                color = successInk().copy(alpha = 0.1f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            // F-12: show the dose with one decimal (the
                            // same raw value the mL is derived from) —
                            // truncating to Int showed "49 mg" beside
                            // mL computed from 49.5 mg.
                            text = "الجرعة الواحدة: ${String.format(java.util.Locale.US, "%.1f", rawDoseMg)} mg",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = successInk()
                        )
                        Text(med.frequencyAr, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                    if (suspensionMl > 0f) {
                        Surface(
                            color = brandInk(),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = String.format(Locale.US, "%.1f mL شراب", suspensionMl),
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
}
