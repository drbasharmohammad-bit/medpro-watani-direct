package sy.medpro.watani.ui.focus

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.FocusEvent
import sy.medpro.watani.data.FocusMode
import sy.medpro.watani.data.FocusPhase
import sy.medpro.watani.data.FocusTimerEngine
import sy.medpro.watani.data.FocusTimerState
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.goldInk
import sy.medpro.watani.ui.theme.wataniDarkTheme

/** The landscape two-pane layout (batch 5.7 extraction, verbatim). */
@Composable
internal fun FocusLandscapePane(
    state: FocusTimerState,
    context: Context,
    visuals: FocusVisuals,
    callbacks: FocusScreenCallbacks,
    selectedSubject: String?
) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.weight(1f).fillMaxHeight(),
            contentAlignment = Alignment.Center
        ) {
            FocusTimerHero(state = state, isBreak = visuals.isBreak, progress = visuals.progress, ringSize = visuals.ringSize)
        }
        Spacer(modifier = Modifier.width(28.dp))
        Column(
            modifier = Modifier
                .weight(FOCUS_CONTROLS_PANE_WEIGHT)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (visuals.motivationVisible) {
                FocusMotivationBanner(state = state)
                Spacer(modifier = Modifier.height(14.dp))
            }
            if (state.isIdle) {
                FocusIdleSettings(
                    state = state,
                    selectedSubject = selectedSubject,
                    onSubjectSelected = callbacks.onSubjectSelected,
                    startEarly = true,
                    onStart = callbacks.onStart,
                    sectionText = callbacks.sectionText,
                    onSectionChange = callbacks.onSectionChange
                )
            } else {
                FocusRunningControls(state = state, context = context)
            }
            Spacer(modifier = Modifier.height(18.dp))
            FocusStats(state = state)
            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

/** The portrait stacked layout (batch 5.7 extraction, verbatim). */
@Composable
internal fun FocusPortraitPane(
    state: FocusTimerState,
    context: Context,
    visuals: FocusVisuals,
    callbacks: FocusScreenCallbacks,
    selectedSubject: String?
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        FocusTimerHero(
            state = state,
            isBreak = visuals.isBreak,
            progress = visuals.progress,
            ringSize = visuals.ringSize
        )
        if (visuals.motivationVisible) {
            Spacer(modifier = Modifier.height(16.dp))
            FocusMotivationBanner(state = state)
        }
        Spacer(modifier = Modifier.height(24.dp))
        if (state.isIdle) {
            FocusIdleSettings(
                state = state,
                selectedSubject = selectedSubject,
                onSubjectSelected = callbacks.onSubjectSelected,
                startEarly = false,
                onStart = callbacks.onStart,
                sectionText = callbacks.sectionText,
                onSectionChange = callbacks.onSectionChange
            )
        } else {
            FocusRunningControls(state = state, context = context)
        }
        Spacer(modifier = Modifier.height(28.dp))
        FocusStats(state = state)
        // حافة أمان سفلية: آخر بطاقة لا تلتصق بحافة منطقة
        // الشريط السفلي العائم مهما كان الاستضافة.
        Spacer(modifier = Modifier.height(24.dp))
    }
}

/** 1.2.82 (إصلاح 6): إعادة ضبط المؤقت — يوقف الجلسة ويعيد
 * المؤقت كاملًا دون تسجيل الدقائق المنقضية ودون مساس بعدد
 * جلسات اليوم (خلاف «إنهاء الجلسة» الذي يسجّل الدقائق).
 * بلا زرّ لها كان المحرك بلا إعادة ضبط. (في هذا الملف
 * لا في FocusScreen.kt حتى لا يتجاوز عدد دوالها حد detekt.) */
@Composable
internal fun FocusResetControl(context: Context) {
    Spacer(modifier = Modifier.height(12.dp))
    OutlinedButton(
        onClick = { FocusTimerEngine.resetSession(context) },
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = MaterialTheme.colorScheme.primary
        ),
        modifier = Modifier.fillMaxWidth().height(52.dp)
    ) {
        Text(sy.medpro.watani.data.tr("إعادة ضبط المؤقت"), fontSize = 15.sp)
    }
    Spacer(modifier = Modifier.height(8.dp))
    Text(sy.medpro.watani.data.tr("إعادة الضبط توقف الجلسة وتعيد المؤقت كاملًا دون تسجيل الدقائق المنقضية."),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = 12.sp,
        textAlign = TextAlign.Center
    )
}
