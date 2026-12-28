@file:Suppress("MaxLineLength") // نصوص عربية طويلة

package sy.medpro.watani.ui.osce

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircleOutline
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.OsceStation
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.brandInk

/**
 * The OSCE pack load state, held in one remembered object (the
 * DosingLoadState pattern): the disk reload + first-download entry
 * point live here so the screen body stays a flat dispatch.
 */
// Catch convention: T17 documented keep — same visible-error reload pattern as T9
// (carried from OsceStationsScreen: its @Suppress scoped this catch while the
// reload lived inside that composable).
@Composable
internal fun OsceDetailHeader(station: OsceStation, onBack: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.Default.ArrowForward, contentDescription = sy.medpro.watani.data.tr("رجوع"))
        }
        Text(station.specialty ?: "", fontWeight = FontWeight.Bold, color = brandInk(), fontSize = 14.sp)
    }
    Spacer(modifier = Modifier.height(6.dp))
    Text(station.title ?: "", fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 30.sp, color = brandInk())
    Text(sy.medpro.watani.data.tr("المدة الزمنية للمحطة: ${(station.durationSec ?: DEFAULT_STATION_SECONDS) / SECONDS_PER_MINUTE} دقائق"),
        fontSize = 12.sp,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
    )
}

@Composable
internal fun OsceScenarioCard(station: OsceStation) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(sy.medpro.watani.data.tr("السيناريو السريري (Clinical Scenario):"), fontWeight = FontWeight.Bold, fontSize = 14.sp, color = brandInk())
            Spacer(modifier = Modifier.height(6.dp))
            Text(station.scenario ?: "", fontSize = 14.sp, lineHeight = 22.sp)
        }
    }
}

@Composable
internal fun OsceInstructionsCard(station: OsceStation) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(sy.medpro.watani.data.tr("تعليمات الطبيب المرشح (Candidate Instructions):"), fontWeight = FontWeight.Bold, fontSize = 14.sp, color = brandInk())
            Spacer(modifier = Modifier.height(6.dp))
            Text(station.instructions ?: "", fontSize = 14.sp, lineHeight = 22.sp)
        }
    }
}

/** The task list of the station detail: header item + one surface
 * per task, exactly as the detail screen emitted them inline. */
internal fun LazyListScope.osceTaskItems(station: OsceStation) {
    if (!station.tasks.isNullOrEmpty()) {
        item {
            Text(sy.medpro.watani.data.tr("المطلوب منك تنفيذه في هذه المحطة:"), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
        }
        items(station.tasks!!) { task ->
            Surface(
                color = brandInk().copy(alpha = 0.06f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.CheckCircleOutline, contentDescription = null, tint = brandInk(), modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(task, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

@Composable
internal fun OsceStartExamButton(onStartExam: () -> Unit) {
    Spacer(modifier = Modifier.height(8.dp))
    Button(
        onClick = onStartExam,
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp),
        colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
        shape = MaterialTheme.shapes.medium) {
        Icon(Icons.Default.PlayArrow, contentDescription = null)
        Spacer(modifier = Modifier.width(8.dp))
        Text(sy.medpro.watani.data.tr("بدء وضع الامتحان الفعلي مع مؤقت المحطة"), fontWeight = FontWeight.Bold, fontSize = 15.sp)
    }
}
