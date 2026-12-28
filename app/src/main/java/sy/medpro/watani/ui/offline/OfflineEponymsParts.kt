package sy.medpro.watani.ui.offline

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.OfflineStudyVault
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.SuccessGreen
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.goldInk
import sy.medpro.watani.ui.theme.lineColor
import sy.medpro.watani.ui.theme.successInk

/**
 * Batch 5.4: EponymsAtlasScreen children, extracted verbatim
 * from the host screen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EponymsFilterHeader(
    searchQuery: String,
    selectedSpecialty: String,
    specialties: List<String>,
    onQueryChange: (String) -> Unit,
    onSpecialtyChange: (String) -> Unit
) {
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onQueryChange,
            placeholder = { Text(sy.medpro.watani.data.tr("ابحث عن علامة أو متلازمة (مثال: كورفوازييه، ويبل، هورنر)...")) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = brandInk()) },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            singleLine = true
        )
        Spacer(modifier = Modifier.height(8.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(specialties) { spec ->
                FilterChip(
                    selected = selectedSpecialty == spec,
                    onClick = { onSpecialtyChange(spec) },
                    label = { Text(spec, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaroonPrimary,
                        selectedLabelColor = Color.White
                    )
                )
            }
        }
    }
}

@Composable
internal fun EponymCard(item: MedicalEponymEntry, isMastered: Boolean, context: Context) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, if (isMastered) successInk() else lineColor()),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            EponymCardHeader(item)
            Spacer(modifier = Modifier.height(8.dp))
            Text(sy.medpro.watani.data.tr(item.arabicName), fontWeight = FontWeight.Bold, fontSize = 16.sp, color = brandInk())
            Spacer(modifier = Modifier.height(6.dp))
            Text(sy.medpro.watani.data.tr(item.clinicalDescription), fontSize = 14.sp, lineHeight = 22.sp, color = MaterialTheme.colorScheme.onSurface)
            Spacer(modifier = Modifier.height(10.dp))
            EponymConditionBox(item)
            Spacer(modifier = Modifier.height(8.dp))
            EponymExamKeyBox(item)
            Spacer(modifier = Modifier.height(8.dp))
            EponymCardFooter(item, isMastered, context)
        }
    }
}

@Composable
internal fun EponymCardHeader(item: MedicalEponymEntry) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            color = brandInk().copy(alpha = 0.12f),
            shape = RoundedCornerShape(6.dp)
        ) {
            Text(
                text = item.specialty,
                color = brandInk(),
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
        Text(text = sy.medpro.watani.data.tr(item.englishName),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = goldInk()
        )
    }
}

@Composable
internal fun EponymConditionBox(item: MedicalEponymEntry) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(sy.medpro.watani.data.tr("المرض أو الآلية الموافقة:"), fontWeight = FontWeight.Bold, fontSize = 12.sp, color = brandInk())
            Spacer(modifier = Modifier.height(2.dp))
            Text(item.associatedCondition, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
internal fun EponymExamKeyBox(item: MedicalEponymEntry) {
    Surface(
        color = GoldAccent.copy(alpha = 0.16f),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.Top) {
            Icon(Icons.Default.Star, contentDescription = null, tint = goldInk(), modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(item.nationalExamKey, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = brandInk())
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun EponymCardFooter(item: MedicalEponymEntry, isMastered: Boolean, context: Context) {
    // 1.2.87: FlowRow — المرجع وشريحة الإتقان يلتفان بدل الانضغاط.
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(sy.medpro.watani.data.tr("المرجع: ${item.reference}"), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
        FilterChip(
            selected = isMastered,
            onClick = { OfflineStudyVault.toggleEponymMastered(context, item.id) },
            label = { Text(sy.medpro.watani.data.tr(if (isMastered) "محفوظ بذاكرتي ✓" else "تحديد كـ متقن"), fontSize = 11.sp, maxLines = 1) },
            colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = SuccessGreen,
                selectedLabelColor = Color.White
            )
        )
    }
}

@Composable
internal fun rememberEponymsFiltered(
    searchQuery: String,
    selectedSpecialty: String
): List<MedicalEponymEntry> {
    return remember(searchQuery, selectedSpecialty) {
        offlineEponymsList.filter { item ->
            val matchSpec = selectedSpecialty == "الكل" || item.specialty.contains(selectedSpecialty)
            val matchSearch = searchQuery.isBlank() ||
                item.arabicName.contains(searchQuery, ignoreCase = true) ||
                item.englishName.contains(searchQuery, ignoreCase = true) ||
                item.associatedCondition.contains(searchQuery, ignoreCase = true) ||
                item.clinicalDescription.contains(searchQuery, ignoreCase = true)
            matchSpec && matchSearch
        }
    }
}

@Composable
internal fun EponymsList(
    filtered: List<MedicalEponymEntry>,
    stats: sy.medpro.watani.data.OfflineStudyStats,
    context: Context
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        items(filtered, key = { it.id }) { item ->
            EponymCard(item, stats.masteredEponymIds.contains(item.id), context)
        }
    }
}
