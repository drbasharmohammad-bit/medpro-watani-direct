package sy.medpro.watani.ui.osce

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import sy.medpro.watani.data.OsceChecklistItem
import sy.medpro.watani.data.OsceStation
import sy.medpro.watani.ui.isExpandedWidth
import sy.medpro.watani.ui.theme.ErrorRed
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.MaroonDeep
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.SuccessGreen
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.goldInk
import sy.medpro.watani.ui.theme.successInk

/**
 * The OSCE pack load state, held in one remembered object (the
 * DosingLoadState pattern): the disk reload + first-download entry
 * point live here so the screen body stays a flat dispatch.
 */
// Catch convention: T17 documented keep — same visible-error reload pattern as T9
// (carried from OsceStationsScreen: its @Suppress scoped this catch while the
// reload lived inside that composable).
@Composable
internal fun OsceRunnerHeader(station: OsceStation, timeLeft: Int) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(station.title ?: "", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = brandInk(), modifier = Modifier.weight(1f))
        Surface(
            color = if (timeLeft < 30) ErrorRed else MaroonPrimary,
            shape = RoundedCornerShape(10.dp)
        ) {
            val mins = timeLeft / SECONDS_PER_MINUTE
            val secs = timeLeft % SECONDS_PER_MINUTE
            // Tablet 1.2.75: a bigger countdown on wide windows —
            // the student reads the remaining time at a glance.
            val timerSize = if (isExpandedWidth()) 20.sp else 14.sp
            Text(
                text = String.format(Locale.US, "%02d:%02d", mins, secs),
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = timerSize,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
            )
        }
    }
    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
}

@Composable
internal fun OsceRunnerInstructions(station: OsceStation) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text("تعليمات الفاحص والتقييم المعياري:", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = brandInk())
            Spacer(modifier = Modifier.height(4.dp))
            Text(station.instructions ?: "", fontSize = 12.sp)
        }
    }
}

/** The examiner checklist of the runner: header item + one card
 * per checklist entry, exactly as the runner emitted them inline. */
internal fun LazyListScope.osceChecklistItems(
    checklist: List<OsceChecklistItem>,
    checkedItems: Set<Int>,
    onToggle: (Int) -> Unit
) {
    if (checklist.isNotEmpty()) {
        item {
            Text("بنود قائمة الفحص والإنجاز (Examiner Checklist):", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
        }
        items(checklist.size) { idx ->
            OsceChecklistRow(
                checkItem = checklist[idx],
                isChecked = checkedItems.contains(idx),
                onToggle = { onToggle(idx) }
            )
        }
    }
}

@Composable
internal fun OsceChecklistRow(
    checkItem: OsceChecklistItem,
    isChecked: Boolean,
    onToggle: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (isChecked) successInk().copy(alpha = 0.08f)
            else MaterialTheme.colorScheme.surface
        ),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, if (isChecked) successInk() else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggle() }
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = isChecked,
                onCheckedChange = { onToggle() },
                colors = CheckboxDefaults.colors(checkedColor = MaroonPrimary)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = checkItem.item ?: "",
                modifier = Modifier.weight(1f),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
            Surface(
                color = brandInk().copy(alpha = 0.1f),
                shape = RoundedCornerShape(6.dp)
            ) {
                Text(
                    text = "+${checkItem.points ?: 1} درجات",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = brandInk(),
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
    }
}

/** The exam runner's column: countdown effect + header, then the
 * live checklist or the submitted report. */
@Composable
internal fun OsceRunnerColumn(runner: OsceRunnerState, onExit: () -> Unit) {
    LaunchedEffect(Unit) {
        while (runner.timeLeft > 0 && !runner.submitted) {
            kotlinx.coroutines.delay(TICK_MILLIS)
            runner.timeLeft--
        }
    }

    // Tablet 1.2.75: the header (station title + countdown) is a
    // FIXED header above the scrolling content — it never scrolls
    // away while the student ticks the checklist. On expanded
    // windows the run splits into two panes: instructions +
    // submit on the left, checklist on the right.
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        OsceRunnerHeader(station = runner.station, timeLeft = runner.timeLeft)
        Spacer(modifier = Modifier.height(14.dp))
        if (!runner.submitted && isExpandedWidth()) {
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    OsceRunnerInstructions(runner.station)
                    OsceSubmitButton(onSubmit = { runner.submitted = true })
                }
                androidx.compose.foundation.lazy.LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 28.dp)
                ) {
                    osceChecklistItems(
                        checklist = runner.checklist,
                        checkedItems = runner.checkedItems,
                        onToggle = { idx -> runner.toggle(idx) }
                    )
                }
            }
            return
        }
        androidx.compose.foundation.lazy.LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 28.dp)
        ) {
        if (!runner.submitted) {
            item {
                OsceRunnerInstructions(runner.station)
            }

            osceChecklistItems(
                checklist = runner.checklist,
                checkedItems = runner.checkedItems,
                onToggle = { idx -> runner.toggle(idx) }
            )

            item {
                OsceSubmitButton(onSubmit = { runner.submitted = true })
            }
        } else {
            item {
                OsceScoreCard(
                    scorePercent = runner.scorePercent,
                    earnedPoints = runner.earnedPoints,
                    totalPoints = runner.totalPoints
                )
            }

            osceKeyPointItems(runner.station)

            osceLearningPointItems(runner.station)

            item {
                OsceExitButton(onExit)
            }
        }
        }
    }
}

@Composable
internal fun OsceSubmitButton(onSubmit: () -> Unit) {
    Spacer(modifier = Modifier.height(10.dp))
    Button(
        onClick = onSubmit,
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp),
        colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
        shape = MaterialTheme.shapes.medium) {
        Icon(Icons.Default.DoneAll, contentDescription = null)
        Spacer(modifier = Modifier.width(8.dp))
        Text("إنهاء المحطة وإصدار تقرير الأداء", fontWeight = FontWeight.Bold, fontSize = 15.sp)
    }
}

@Composable
internal fun OsceScoreCard(scorePercent: Int, earnedPoints: Int, totalPoints: Int) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaroonDeep),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("نتيجة أداء محطة الـ OSCE", color = GoldAccent, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "$scorePercent%",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 42.sp
            )
            Text(
                text = "الدرجة المكتسبة: $earnedPoints من أصل $totalPoints نقطة",
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 13.sp
            )
        }
    }
}

/** The key-points list of the runner report. */
internal fun LazyListScope.osceKeyPointItems(station: OsceStation) {
    if (!station.keyPoints.isNullOrEmpty()) {
        item {
            Text("النقاط الحرجة المفصلية (Key Performance Points):", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
        }
        items(station.keyPoints!!) { kp ->
            Surface(
                color = brandInk().copy(alpha = 0.08f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Star, contentDescription = null, tint = goldInk(), modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(kp, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

/** The learning-points list of the runner report. */
internal fun LazyListScope.osceLearningPointItems(station: OsceStation) {
    if (!station.learningPoints.isNullOrEmpty()) {
        item {
            Text("الدروس المستفادة ونقاط التعلم الطبية:", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
        }
        items(station.learningPoints!!) { lp ->
            Surface(
                color = successInk().copy(alpha = 0.1f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Lightbulb, contentDescription = null, tint = successInk(), modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(lp, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

@Composable
internal fun OsceExitButton(onExit: () -> Unit) {
    Spacer(modifier = Modifier.height(10.dp))
    Button(
        onClick = onExit,
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp),
        colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
        shape = MaterialTheme.shapes.medium) {
        Text("العودة لقائمة محطات OSCE", fontWeight = FontWeight.Bold, fontSize = 15.sp)
    }
}
