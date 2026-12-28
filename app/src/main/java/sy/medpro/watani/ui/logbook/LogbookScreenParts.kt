package sy.medpro.watani.ui.logbook

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.theme.brandInk

/** The list column's counters + sync header card (batch 5.7
 * detekt cure: extracted verbatim from [LogbookListColumn]). */
@Composable
internal fun LogbookListHeaderCard(data: LogbookListData, syncInfo: LogbookSyncInfo) {
    // ترويسة العدّادات + حالة المزامنة
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(sy.medpro.watani.data.tr("${data.entries.size} حالة موثّقة"), fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(sy.medpro.watani.data.tr("${data.weekCount} هذا الأسبوع"), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            SyncStatusBadge(syncInfo)
        }
    }
}

/** The list column's specialty filter row (batch 5.7 detekt
 * cure: extracted verbatim from [LogbookListColumn]). */
@Composable
internal fun LogbookSpecialtyFilterRow(state: LogbookMainState, data: LogbookListData) {
    if (data.presentSpecialties.size > 1) {
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(vertical = 8.dp)
        ) {
            item {
                FilterChip(
                    selected = state.specialtyFilter == null,
                    onClick = { state.specialtyFilter = null },
                    label = { Text(sy.medpro.watani.data.tr("الكل")) }
                )
            }
            items(data.presentSpecialties) { sp ->
                FilterChip(
                    selected = state.specialtyFilter == sp,
                    onClick = { state.specialtyFilter = if (state.specialtyFilter == sp) null else sp },
                    label = { Text(sp) }
                )
            }
        }
    }
}

@Composable
internal fun SyncStatusBadge(info: LogbookSyncInfo) {
    if (info.blocked > 0) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
            Spacer(Modifier.size(4.dp))
            Text(sy.medpro.watani.data.tr("${info.blocked} فوق حدّ الرفع — قلّص نصّها"),
                fontSize = 11.sp, color = MaterialTheme.colorScheme.error
            )
        }
        return
    }
    val (icon: ImageVector, text: String) = when (info.state) {
        LogbookSyncState.SYNCING -> Icons.Default.Sync to "جارٍ المزامنة…"
        LogbookSyncState.SYNCED -> Icons.Default.CheckCircle to "متزامن مع حسابك"
        LogbookSyncState.AUTH_ERROR -> Icons.Default.Schedule to "المزامنة بانتظار الدخول"
        else -> when {
            info.pending > 0 -> Icons.Default.Schedule to "${info.pending} بانتظار الرفع — محفوظة بجهازك"
            info.lastSyncAt > 0L -> Icons.Default.CheckCircle to "متزامن مع حسابك"
            else -> Icons.Default.Schedule to "محفوظ على جهازك"
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = brandInk(), modifier = Modifier.size(16.dp))
        Text(sy.medpro.watani.data.tr(" $text"), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
