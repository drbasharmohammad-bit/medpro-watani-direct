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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.errorInk
import sy.medpro.watani.ui.theme.goldInk
import sy.medpro.watani.ui.theme.successInk
import sy.medpro.watani.ui.theme.warningInk
import java.util.Locale

/** Batch 5.6: moved verbatim out of BedsideDosingAndIcuSuiteScreen.kt
 * (frozen host) into its own file; logic unchanged. */
/** CrCl inputs + derived value (batch 5.6 bundle). */
internal data class CrClInputs(
    val ageYears: Float,
    val weightKg: Float,
    val serumCreatinine: Float,
    val isFemale: Boolean,
    val crCl: Float
)

@Composable
internal fun SanfordRenalAntibioticsPane() {
    var ageYears by remember { mutableFloatStateOf(DEFAULT_AGE_YEARS) }
    var weightKg by remember { mutableFloatStateOf(CRCL_DEFAULT_WEIGHT_KG) }
    var serumCreatinine by remember { mutableFloatStateOf(DEFAULT_CREATININE) }
    var isFemale by remember { mutableStateOf(false) }

    // Cockcroft-Gault Formula: ((140 - Age) * Weight) / (72 * SCr) * (0.85 if female)
    val crCl = remember(ageYears, weightKg, serumCreatinine, isFemale) {
        val base = ((COCKCROFT_AGE_BASE - ageYears) * weightKg) / (COCKCROFT_DENOMINATOR_COEF * serumCreatinine.coerceAtLeast(CREATININE_FLOOR))
        if (isFemale) base * COCKCROFT_FEMALE_FACTOR else base
    }


    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item {
            CrClCalculatorCard(
                inputs = CrClInputs(ageYears, weightKg, serumCreatinine, isFemale, crCl),
                onFemaleChange = { isFemale = it },
                onScrChange = { serumCreatinine = it }
            )
        }

        items(AccreditedBedsideCatalog.renalAntibiotics, key = { it.nameEn }) { drug ->
            RenalDrugCard(drug, crCl)
        }
    }
}

@Composable
private fun CrClCalculatorCard(
    inputs: CrClInputs, onFemaleChange: (Boolean) -> Unit, onScrChange: (Float) -> Unit
) {
    val ageYears = inputs.ageYears
    val weightKg = inputs.weightKg
    val serumCreatinine = inputs.serumCreatinine
    val isFemale = inputs.isFemale
    val crCl = inputs.crCl
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "حاسبة تصفية الكرياتينين (Cockcroft-Gault CrCl)",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = brandInk()
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FilterChip(
                            selected = !isFemale,
                            onClick = { onFemaleChange(false) },
                            label = { Text("ذكر", fontSize = 11.sp) }
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        FilterChip(
                            selected = isFemale,
                            onClick = { onFemaleChange(true) },
                            label = { Text("أنثى (×0.85)", fontSize = 11.sp) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    "العمر: ${ageYears.toInt()} سنة • الوزن: ${weightKg.toInt()} كغ • الكرياتينين: " +
                        "${String.format(Locale.US, "%.1f", serumCreatinine)} mg/dL",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                Slider(
                    value = serumCreatinine,
                    onValueChange = onScrChange,
                    valueRange = CRCL_SLIDER_MIN..6.0f,
                    colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.primary, activeTrackColor = MaterialTheme.colorScheme.primary)
                )

                CrClResultSurface(crCl)
            }
        }
}

@Composable
private fun RenalDrugCard(drug: RenalDrugGuide, crCl: Float) {
        val recommendedDose = when {
            crCl >= CRCL_NORMAL_MIN -> drug.normalDose
            crCl >= CRCL_MODERATE_MIN -> drug.crCl30To50
            crCl >= CRCL_BAND_10_MIN -> drug.crCl10To29
            else -> drug.crClUnder10OrHd
        }
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(drug.nameEn, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = brandInk())
                Text(drug.classAr, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                Spacer(modifier = Modifier.height(8.dp))

                Surface(
                    color = brandInk().copy(alpha = 0.09f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = "الجرعة الموصى بها لمريضك (CrCl = ${crCl.toInt()} mL/min):",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = brandInk()
                        )
                        Text(recommendedDose, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text("• الجرعة النظامية: ${drug.normalDose}", fontSize = 12.sp)
                Text("• CrCl 30–50: ${drug.crCl30To50}", fontSize = 12.sp)
                Text("• CrCl 10–29: ${drug.crCl10To29}", fontSize = 12.sp)
                Text("• CrCl < 10 / HD: ${drug.crClUnder10OrHd}", fontSize = 12.sp)
                Spacer(modifier = Modifier.height(4.dp))
                Text("ملاحظة Sanford: ${drug.clinicalNoteAr}", fontSize = 11.sp, color = goldInk(), fontWeight = FontWeight.SemiBold)
            }
        }
}

@Composable
private fun CrClResultSurface(crCl: Float) {
            Surface(
                color = when {
                    crCl < CRCL_MODERATE_MIN -> errorInk().copy(alpha = 0.12f)
                    crCl < CRCL_NORMAL_MIN -> warningInk().copy(alpha = 0.15f)
                    else -> successInk().copy(alpha = 0.12f)
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = String.format(Locale.US, "تصفية الكرياتينين المقدرة: %.0f mL/min", crCl),
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = if (crCl < CRCL_MODERATE_MIN) errorInk() else brandInk()
                    )
                    Text(
                        text = when {
                            crCl >= CRCL_NORMAL_MIN -> "لا حاجة لتعديل معظم الصادات"
                            crCl >= CRCL_MODERATE_MIN -> "قصور متوسط (تعديل واجب)"
                            else -> "قصور شديد (تخفيض حاسم)"
                        },
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

}
