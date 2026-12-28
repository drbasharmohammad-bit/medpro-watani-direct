package sy.medpro.watani.ui.simulator

import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
            // عدّ تنازلي حقيقي بموعد نهائي على ساعة رتيبة:
            // لا انحراف متراكم من عدّ نبضات delay، وزمن
            // الخلفية محسوب كما في الامتحان الحقيقي.
            val totalSeconds = state.timerMinutes * SECONDS_PER_MINUTE
            val deadlineMs = android.os.SystemClock.elapsedRealtime() +
                totalSeconds * MILLIS_PER_SECOND
            state.remainingSeconds = totalSeconds
            while (state.mode == "RUNNING") {
                val left = sy.medpro.watani.data.remainingSecondsUntil(
                    deadlineMs, android.os.SystemClock.elapsedRealtime()
                )
                state.remainingSeconds = left
                if (left <= 0) break
                delay(TICK_MILLIS)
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

/**
 * Setup layout (1.2.92 — owner screenshot: no start button on
 * screen). The old setup was one non-scrolling Column: hero +
 * a tall setup card pushed ExamStartButton below the fold with
 * no way to reach it, worst on short screens / large fonts.
 * Now the setup content scrolls in full and the start button is
 * a sticky bar pinned above the navigation bar, always visible.
 */
@Composable
internal fun ExamSetupColumn(state: ExamSessionState, modifier: Modifier = Modifier) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val setupContext = androidx.compose.ui.platform.LocalContext.current
    // 1.2.93: parse the candidates in the background while the
    // student picks — Start then begins from memory at once.
    LaunchedEffect(Unit) { ExamCandidatesCache.prewarm(setupContext) }
    Column(modifier = modifier) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            ExamSetupHero()
            ExamSetupCard(state = state)
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background)
                .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 16.dp)
        ) {
            state.startError?.let { error ->
                Text(
                    error,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.error
                )
                Spacer(modifier = Modifier.height(8.dp))
            }
            ExamStartButton(state = state, onStart = { state.startExam(scope) })
        }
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
                    Text(sy.medpro.watani.data.tr("بيئة محاكاة الامتحان الطبي الموحد"), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text(sy.medpro.watani.data.tr("كتلتان × 120 سؤالاً بساعتين • النجاح 60% في كل كتلة • تقرير تحليلي"),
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
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(sy.medpro.watani.data.tr("تخصيص جلسة المحاكاة"), fontWeight = FontWeight.Bold, fontSize = 16.sp, color = brandInk())
            ExamKindChips(state = state)
            if (state.examKind != ExamKind.PAST_SESSION) {
                // Source and time first (visible at once); the
                // 27-subject picker last so it never pushes the
                // question-type choice below the fold.
                ExamSourceChips(state = state)
                SupportingPackBanner(state = state)
            }
            ExamTimeChips(state = state)
            if (state.examKind != ExamKind.PAST_SESSION) {
                ExamSubjectChips(state = state)
            }
            if (state.examKind == ExamKind.PAST_SESSION) {
                ExamSessionPicker(state = state)
            }
        }
    }
}

/** The real exam kinds (1.2.78): one block, the full exam,
 * or a replay of a downloaded past session — the old
 * «الباطنة والجراحة» / «الأطفال والنسائية» chips did not
 * match the real blocks at all. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ExamKindChips(state: ExamSessionState) {
    Text(sy.medpro.watani.data.tr("نوع الامتحان:"), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    val kinds = listOf(
        ExamKind.BLOCK_1 to "الكتلة الأولى",
        ExamKind.BLOCK_2 to "الكتلة الثانية",
        ExamKind.FULL_EXAM to "دورة كاملة",
        ExamKind.PAST_SESSION to "دورة سابقة"
    )
    // 1.2.87: FlowRow واحد بعرض طبيعي بدل صفوف chunked(2) الثابتة
    // التي تنضغط على الشاشة الضيقة/الخط الكبير.
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        kinds.forEach { (kind, label) ->
            FilterChip(
                selected = state.examKind == kind,
                onClick = { state.examKind = kind },
                label = { Text(sy.medpro.watani.data.tr(label), fontSize = 11.sp, maxLines = 1) }
            )
        }
    }
    Text(sy.medpro.watani.data.tr(when (state.examKind) {
            ExamKind.BLOCK_1 -> "120 سؤالاً • ساعتان — باطنة وأطفال وجلدية"
            ExamKind.BLOCK_2 -> "120 سؤالاً • ساعتان — نسائية وتوليد وجراحة وعينية وأذنية"
            ExamKind.FULL_EXAM -> "240 سؤالاً • 4 ساعات — الكتلتان معاً"
            ExamKind.PAST_SESSION -> "جلسة سابقة كاملة بأسئلتها الحقيقية وترتيبها"
        }),
        fontSize = 12.sp,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
    )
}

/** The past-session picker (1.2.78): the downloaded sessions
 * replayable as a real exam, and which part of the chosen
 * session to sit. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ExamSessionPicker(state: ExamSessionState) {
    Text(sy.medpro.watani.data.tr("اختر الدورة:"), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    if (state.sessionsLoading) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            Spacer(modifier = Modifier.width(8.dp))
            Text(sy.medpro.watani.data.tr("جارٍ البحث عن الدورات المنزّلة…"), fontSize = 12.sp)
        }
    } else if (state.downloadedSessions.isEmpty()) {
        Text(sy.medpro.watani.data.tr("لا توجد دورة منزّلة — نزّل دورة كاملة من قسم «الدورات» أولاً."),
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
        )
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            state.downloadedSessions.forEach { session ->
                FilterChip(
                    selected = state.selectedSession == session.name,
                    onClick = { state.selectedSession = session.name },
                    label = { Text(sy.medpro.watani.data.tr("${session.name} (${session.count} سؤالاً)"), fontSize = 11.sp) }
                )
            }
        }
        Text(sy.medpro.watani.data.tr("نطاق الدورة:"), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(0 to "الدورة كاملة", 1 to "الكتلة الأولى فقط", 2 to "الكتلة الثانية فقط").forEach { (block, label) ->
                FilterChip(
                    selected = state.pastSessionBlock == block,
                    onClick = { state.pastSessionBlock = block },
                    label = { Text(sy.medpro.watani.data.tr(label), fontSize = 11.sp, maxLines = 1) }
                )
            }
        }
    }
}

@Composable
internal fun ExamStartButton(state: ExamSessionState, onStart: () -> Unit) {
    val waitingPack = state.examKind != ExamKind.PAST_SESSION &&
        state.examSource != ExamSource.NATIONAL && !state.sourceReady
    val canStart = !state.buildingExam && !waitingPack &&
        !(state.examKind == ExamKind.PAST_SESSION && state.selectedSession == null)
    Button(
        onClick = onStart,
        enabled = canStart,
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp),
        colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
        shape = MaterialTheme.shapes.medium) {
        if (waitingPack && !state.buildingExam) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.dp,
                color = Color.White
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(sy.medpro.watani.data.tr(if (state.examSource == ExamSource.SUPPORTING) {
                    "جارٍ تنزيل الأسئلة الداعمة الجديدة…"
                } else {
                    "جارٍ تجهيز الأسئلة…"
                }),
                fontSize = 16.sp, fontWeight = FontWeight.Bold
            )
        } else if (state.buildingExam) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.dp,
                color = Color.White
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(sy.medpro.watani.data.tr("جارٍ تجهيز الأسئلة…"), fontSize = 16.sp, fontWeight = FontWeight.Bold)
        } else {
            Icon(Icons.Default.PlayArrow, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text(sy.medpro.watani.data.tr("بدء الامتحان التجريبي الآن"), fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
    }
}
