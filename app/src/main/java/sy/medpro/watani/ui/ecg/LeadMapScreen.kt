package sy.medpro.watani.ui.ecg

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ChipColors
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.EcgEnvelope
import sy.medpro.watani.ui.isMediumWidth
import sy.medpro.watani.ui.theme.brandInk

/**
 * Interactive lead map (build 1.2.4): tap a lead group and see which
 * heart wall it watches and which artery supplies it — the mental map
 * behind localising an infarction. Data comes from the pack's leadMap;
 * viewing every group marks the unit complete.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LeadMapScreen(envelope: EcgEnvelope, store: EcgProgressStore, onBack: () -> Unit) {
    val entries = envelope.leadMap ?: emptyList()
    var selected by remember { mutableStateOf<Int?>(null) }
    var viewed by remember { mutableStateOf<Set<Int>>(emptySet()) }

    EcgSubScaffold(title = sy.medpro.watani.data.tr("خريطة الاتجاهات"), onBack = onBack) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(sy.medpro.watani.data.tr("انقر أي مجموعة اتجاهات لترى الجدار الذي تراقبه والشريان المغذّي له. مرّ على المجموعات كلها لإتمام الوحدة."),
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            LeadMapEntriesGrid(
                entries = entries,
                selected = selected,
                viewed = viewed,
                onSelectEntry = { index ->
                    // Sweep fix L-1: one selection action shared by the card
                    // and its lead chips — the chips used to carry an empty
                    // onClick and only looked interactive.
                    selected = index
                    viewed = viewed + index
                    if (viewed.size + 1 >= entries.size && entries.isNotEmpty()) {
                        store.markLeadMapDone()
                    }
                }
            )
            if (entries.isNotEmpty() && viewed.size >= entries.size) {
                Text(sy.medpro.watani.data.tr("أتممت خريطة الاتجاهات كلها ✓"),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = brandInk()
                )
            }
        }
    }
}

/** The entry-card grid: two governed columns at >=600 dp window
 * width, one column below it (batch 5.7 detekt cure: extracted
 * verbatim from [LeadMapScreen]; the per-card selection action is
 * the screen's own, passed in as [onSelectEntry]). */
@Composable
private fun LeadMapEntriesGrid(
    entries: List<sy.medpro.watani.data.EcgLeadMapDto>,
    selected: Int?,
    viewed: Set<Int>,
    onSelectEntry: (Int) -> Unit
) {
    // Tablet pass (1.2.5): two governed columns at >=600 dp
    // window width; one column below it (all phones).
    if (isMediumWidth()) {
        entries.withIndex().chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                pair.forEach { (index, entry) ->
                    Box(modifier = Modifier.weight(1f)) {
                        LeadMapEntryCard(
                            entry = entry,
                            isSelected = selected == index,
                            wasViewed = viewed.contains(index),
                            onSelect = { onSelectEntry(index) }
                        )
                    }
                }
                if (pair.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    } else {
        entries.forEachIndexed { index, entry ->
            LeadMapEntryCard(
                entry = entry,
                isSelected = selected == index,
                wasViewed = viewed.contains(index),
                onSelect = { onSelectEntry(index) }
            )
        }
    }
}

/** One lead-group card (batch 5.7 extraction of [LeadMapScreen]'s
 * entry-card block, verbatim). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LeadMapEntryCard(
    entry: sy.medpro.watani.data.EcgLeadMapDto,
    isSelected: Boolean,
    wasViewed: Boolean,
    onSelect: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable { onSelect() },
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (entry.leads ?: emptyList()).forEach { lead ->
                    SuggestionChip(
                        onClick = { onSelect() },
                        label = { Text(lead, fontWeight = FontWeight.Bold) },
                        colors = SuggestionChipDefaults.suggestionChipColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        )
                    )
                }
                @Suppress("UNUSED_EXPRESSION") Unit
            }
            if (isSelected) {
                Spacer(Modifier.height(8.dp))
                entry.wallAr?.let {
                    Text(sy.medpro.watani.data.tr("الجدار: $it"), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = brandInk())
                }
                entry.arteryAr?.let {
                    Text(sy.medpro.watani.data.tr("الشريان: $it"), fontSize = 14.sp)
                }
            } else if (wasViewed) {
                Text(sy.medpro.watani.data.tr("✓ ${entry.wallAr ?: ""}"),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
