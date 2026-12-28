package sy.medpro.watani.ui.features
import sy.medpro.watani.data.tr

// Clinical-feature pieces, split out of NewClinicalFeaturesScreens.kt
// (1.2.75): the ABG analyzer tab + the calculator category chips
// live here so the screens file stays under detekt's
// TooManyFunctions cap. Same package, same behaviour - only the
// file changed.

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import sy.medpro.watani.ui.isWideWindow
import sy.medpro.watani.ui.clinical.calcCatalogCountOf
import sy.medpro.watani.ui.theme.MaroonPrimary

/** The ABG analyzer tab: the sliders and the interpretation
 * card — side by side on expanded windows, stacked on
 * phones, so the student keeps the result visible while
 * moving a slider. */
@Composable
internal fun AbgAnalyzerTab(inputs: AbgInputState) {
    val anionGap = inputs.na - (inputs.cl + inputs.hco3)
    val primaryDisorder = when {
        inputs.ph < PH_ACIDOSIS_MAX ->
            if (inputs.pco2 > PCO2_RESP_ACIDOSIS_MIN) "حماض تنفسي (Respiratory Acidosis)" else "حماض استقلابي (Metabolic Acidosis)"
        inputs.ph > PH_ALKALOSIS_MIN ->
            if (inputs.pco2 < PCO2_RESP_ALKALOSIS_MAX) "قلاء تنفسي (Respiratory Alkalosis)" else "قلاء استقلابي (Metabolic Alkalosis)"
        else -> "درجة حموضة طبيعية (Normal pH)"
    }
    val anionGapStatus = if (anionGap > ANION_GAP_NORMAL_MAX) "حماض استقلابي ذو فجوة صواعدية مرتفعة (High Anion Gap HAGMA)"
            else "حماض استقلابي طبيعي الفجوة (Normal Anion Gap / NAGMA)"

    // Tablet 1.2.75: on expanded windows the sliders sit
    // left and the interpretation card right, instead of
    // one stacked column — the student keeps the result
    // visible while moving a slider.
    if (isWideWindow()) {
        Row(modifier = Modifier.fillMaxSize().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(
                modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                AbgHeaderCard()
                AbgSlidersCard(inputs)
            }
            Column(
                modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                AbgInterpretationCard(
                    anionGap = anionGap,
                    primaryDisorder = primaryDisorder,
                    anionGapStatus = anionGapStatus,
                    ph = inputs.ph
                )
            }
        }
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            item { AbgHeaderCard() }
            item { AbgSlidersCard(inputs) }
            item {
                AbgInterpretationCard(
                    anionGap = anionGap,
                    primaryDisorder = primaryDisorder,
                    anionGapStatus = anionGapStatus,
                    ph = inputs.ph
                )
            }
        }
    }
}

/** The specialty bar: horizontally scrollable chips with the
 * catalog count of each of the 10 specialties. */
@Composable
internal fun CalcCategoryChips(selectedCategory: String, onSelectCategory: (String) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        CALC_CATEGORIES.forEach { category ->
            FilterChip(
                selected = selectedCategory == category,
                onClick = { onSelectCategory(category) },
                label = { Text(tr("$category (${calcCatalogCountOf(category)})"), fontWeight = FontWeight.Bold) },
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MaroonPrimary, selectedLabelColor = Color.White)
            )
        }
    }
}
