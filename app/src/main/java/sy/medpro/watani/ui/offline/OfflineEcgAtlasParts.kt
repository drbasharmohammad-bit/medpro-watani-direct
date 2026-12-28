@file:Suppress("MaxLineLength") // نصوص عربية طويلة

package sy.medpro.watani.ui.offline

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.errorInk
import sy.medpro.watani.ui.theme.lineColor
import sy.medpro.watani.ui.theme.successInk
import sy.medpro.watani.ui.theme.warningInk

/**
 * Batch 5.4: OfflineEcgAtlasScreen children, extracted verbatim
 * from the host screen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EcgCasePicker(selectedCase: EcgAtlasCase, onSelect: (EcgAtlasCase) -> Unit) {
    Text(sy.medpro.watani.data.tr("اختر التخطيط الامتحاني للمعاينة:"), fontWeight = FontWeight.Bold, fontSize = 14.sp, color = brandInk())
    Spacer(modifier = Modifier.height(8.dp))
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(offlineEcgCases, key = { it.id }) { ecgCase ->
            val isSelected = selectedCase.id == ecgCase.id
            FilterChip(
                selected = isSelected,
                onClick = { onSelect(ecgCase) },
                label = { Text(ecgCase.title.substringBefore("(").trim(), fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaroonPrimary,
                    selectedLabelColor = Color.White
                )
            )
        }
    }
}

@Composable
internal fun EcgCaseImageCard(selectedCase: EcgAtlasCase) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.5.dp, lineColor()),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.MonitorHeart, contentDescription = null, tint = errorInk(), modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(sy.medpro.watani.data.tr(selectedCase.title), fontWeight = FontWeight.Bold, fontSize = 14.sp, color = brandInk())
                }
                Text(sy.medpro.watani.data.tr("25 mm/s • 10 mm/mV"), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = brandInk())
            }

            Spacer(modifier = Modifier.height(10.dp))

            Image(
                painter = painterResource(id = selectedCase.imageRes),
                contentDescription = selectedCase.title,
                contentScale = ContentScale.FillWidth,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
            )

            Spacer(modifier = Modifier.height(8.dp))
            Text(selectedCase.heartRateAndRhythm, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = brandInk())
            Text(selectedCase.attribution, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
        }
    }
}

@Composable
internal fun EcgCaseAnalysisCard(selectedCase: EcgAtlasCase) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(sy.medpro.watani.data.tr("التحليل التخطيطي والتدبير السريري المعتمد"), fontWeight = FontWeight.Bold, fontSize = 16.sp, color = brandInk())
            EcgMechanismBox(selectedCase)
            Text(sy.medpro.watani.data.tr("المعايير التشخيصية على ورقة التخطيط:"), fontWeight = FontWeight.Bold, fontSize = 13.sp, color = brandInk())
            selectedCase.ecgCriteria.forEach { crit ->
                Row(verticalAlignment = Alignment.Top) {
                    Text(sy.medpro.watani.data.tr("• "), fontWeight = FontWeight.Bold, color = brandInk())
                    Text(crit, fontSize = 13.sp, lineHeight = 20.sp)
                }
            }
            EcgManagementBox(selectedCase)
            EcgTrapBox(selectedCase)
        }
    }
}

@Composable
internal fun EcgMechanismBox(selectedCase: EcgAtlasCase) {
    Surface(
        color = brandInk().copy(alpha = 0.08f),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(sy.medpro.watani.data.tr("الشريان المصاب / الآلية الإمراضية:"), fontWeight = FontWeight.Bold, fontSize = 12.sp, color = brandInk())
            Spacer(modifier = Modifier.height(4.dp))
            Text(selectedCase.culpritOrMechanism, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
internal fun EcgManagementBox(selectedCase: EcgAtlasCase) {
    Surface(
        color = successInk().copy(alpha = 0.1f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, successInk().copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(sy.medpro.watani.data.tr("خط التدبير الإسعافي الأول المعتمد:"), fontWeight = FontWeight.Bold, fontSize = 12.sp, color = successInk())
            Spacer(modifier = Modifier.height(4.dp))
            Text(selectedCase.firstLineManagement, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
internal fun EcgTrapBox(selectedCase: EcgAtlasCase) {
    Surface(
        color = warningInk().copy(alpha = 0.14f),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
            Icon(Icons.Default.WarningAmber, contentDescription = null, tint = warningInk(), modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(sy.medpro.watani.data.tr("فخ الامتحان الوطني: ${selectedCase.examTrap}"), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = brandInk())
        }
    }
}

@Composable
internal fun StemiTableCard() {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(sy.medpro.watani.data.tr("جدول توضع الاحتشاء السريع والشريان الموافق (STEMI Localization)"),
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = brandInk()
            )
            Spacer(modifier = Modifier.height(8.dp))
            val rows = listOf(
                Triple("V1 – V2", "حاجزي (Septal)", "الفرع الحاجزي من LAD"),
                Triple("V3 – V4", "أمامي (Anterior)", "الشريان الأمامي النازل LAD"),
                Triple("I, aVL, V5 – V6", "جانبي (Lateral)", "الشريان المنعكس LCx"),
                Triple("II, III, aVF", "سفلي (Inferior)", "الشريان الإكليلي الأيمن RCA"),
                Triple("تزحل ST بـ V1-V3 مع R طويلة", "خلفي (Posterior)", "الشريان الإكليلي الأيمن RCA / LCx")
            )
            rows.forEachIndexed { idx, (leads, wall, artery) ->
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .background(if (idx % 2 == 0) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f) else Color.Transparent)
                        .padding(vertical = 8.dp, horizontal = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(leads, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = brandInk(), modifier = Modifier.weight(1f))
                    Text(wall, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    Text(artery, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = brandInk(),
                        modifier = Modifier.weight(ARTERY_COLUMN_WEIGHT))
                }
            }
        }
    }
}
