package sy.medpro.watani.ui.simulator

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.MaroonDeep
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.brandInk

/** The mode effects of [ExamSimulatorScreen]: the RUNNING
 * countdown (auto-submit at zero) and the REPORT recording. */
@Composable
internal fun ExamModeEffects(state: ExamSessionState) {
    LaunchedEffect(state.mode) {
        if (state.mode == "RUNNING") {
            state.remainingSeconds = state.timerMinutes * SECONDS_PER_MINUTE
            while (state.remainingSeconds > 0 && state.mode == "RUNNING") {
                delay(TICK_MILLIS)
                state.remainingSeconds--
            }
            if (state.remainingSeconds == 0 && state.mode == "RUNNING") {
                state.mode = "REPORT"
            }
        } else if (state.mode == "REPORT") {
            state.recordReport()
        }
    }
}

/** The scaffold body of [ExamSimulatorScreen]: the mode
 * dispatch (the top bar, with its timer line, stays in the
 * screen itself). */
@Composable
internal fun ExamModeContent(state: ExamSessionState, padding: PaddingValues) {
    when (state.mode) {
        "SETUP" -> ExamSetupColumn(
            state = state,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(MaterialTheme.colorScheme.background)
                .padding(20.dp)
        )
        "RUNNING" -> ExamRunningColumn(
            state = state,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(MaterialTheme.colorScheme.background)
                .padding(16.dp)
        )
        "REPORT" -> ExamReportColumn(state = state, padding = padding)
    }
}

@Composable
internal fun ExamSetupColumn(state: ExamSessionState, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        ExamSetupHero()
        ExamSetupCard(state = state)
    }
}

@Composable
internal fun ExamSetupHero() {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaroonDeep),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.WorkspacePremium, contentDescription = null, tint = GoldAccent, modifier = Modifier.size(36.dp))
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text("بيئة محاكاة الامتحان الطبي الموحد", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text(
                        "توقيت معياري • شطب الخيارات • القيم المخبرية • تقرير تحليلي",
                        color = Color.White.copy(alpha = 0.8f),
                        fontSize = 12.sp
                    )
                }
            }
        }
    }
}

@Composable
internal fun ExamSetupCard(state: ExamSessionState) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("تخصيص جلسة المحاكاة", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = brandInk())
            ExamSpecialtyChips(state = state)
            ExamTimerChips(state = state)
            Spacer(modifier = Modifier.height(8.dp))
            ExamStartButton(state = state, onStart = { state.startExam(scope) })
        }
    }
}

@Composable
internal fun ExamSpecialtyChips(state: ExamSessionState) {
    Text("نطاق الاختصاصات:", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    val specs = listOf("شامل - جميع الاختصاصات", "الباطنة والجراحة", "الأطفال والنسائية")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        specs.forEach { sp ->
            FilterChip(
                selected = state.selectedSpecialty == sp,
                onClick = { state.selectedSpecialty = sp },
                label = { Text(sp, fontSize = 11.sp) }
            )
        }
    }
}

@Composable
internal fun ExamTimerChips(state: ExamSessionState) {
    Text("الزمن المخصص للجلسة:", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf(TIMER_OPTION_MINUTES_SHORT, DEFAULT_TIMER_MINUTES, TIMER_OPTION_MINUTES_LONG).forEach { mins ->
            FilterChip(
                selected = state.timerMinutes == mins,
                onClick = { state.timerMinutes = mins },
                label = { Text("$mins دقيقة", fontSize = 12.sp) }
            )
        }
    }
}

@Composable
internal fun ExamStartButton(state: ExamSessionState, onStart: () -> Unit) {
    Button(
        onClick = onStart,
        enabled = !state.buildingExam,
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp),
        colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
        shape = MaterialTheme.shapes.medium) {
        if (state.buildingExam) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.dp,
                color = Color.White
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("جارٍ تجهيز الأسئلة…", fontSize = 16.sp, fontWeight = FontWeight.Bold)
        } else {
            Icon(Icons.Default.PlayArrow, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("بدء الامتحان التجريبي الآن", fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
    }
}
