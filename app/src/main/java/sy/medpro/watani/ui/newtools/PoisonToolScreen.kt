package sy.medpro.watani.ui.newtools

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import sy.medpro.watani.data.NewToolKind
import sy.medpro.watani.data.ToolCaseDto
import sy.medpro.watani.data.ToolStepDto
import sy.medpro.watani.data.ToolsContentRepository

/**
 * 1.2.83 — كاشف السموم (DESIGN poison-tool §2/§4).
 * غرفة طوارئ: شريط مراقبة حي أعلى الشاشة (العلامات من JSON)،
 * مؤشر حالة من 4 مستويات (مستقر ← يتدهور ← حرج ← توقف)،
 * كل إجابة خاطئة تُدهور المريض أمام عيني الطالب حسب نقطة
 * التفرع الموثقة في المصدر — لا موت عشوائي، لا أرقام مختلقة.
 * القرار النهائي «صينية الترياق»: السم ← الترياق ← الجرعة.
 * حيث لا يذكر المصدر جرعة يكون الخيار الصحيح «اطلب الجرعة
 * من مرجع السموم — لا تخمّن».
 */
@Composable
fun PoisonToolScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val theme = POISON_THEME
    val repository = remember { ToolsContentRepository(context) }
    var cases by remember { mutableStateOf<List<ToolCaseDto>>(emptyList()) }
    var syncing by remember { mutableStateOf(true) }
    var syncError by remember { mutableStateOf<String?>(null) }
    var selected by remember { mutableStateOf<ToolCaseDto?>(null) }
    val scope = rememberCoroutineScope()

    fun refresh() {
        scope.launch {
            syncing = true
            val result = repository.sync()
            cases = repository.listLocalCases(NewToolKind.POISON)
            syncing = false
            syncError = result.error
        }
    }

    LaunchedEffect(Unit) {
        cases = repository.listLocalCases(NewToolKind.POISON)
        refresh()
    }

    val case = selected
    if (case == null) {
        ToolDarkScaffold(theme = theme, title = "كاشف السموم", points = 0, onBack = onBack) {
            ToolCaseList(
                theme = theme,
                title = "كاشف السموم",
                cases = cases,
                tool = NewToolKind.POISON,
                context = context,
                syncing = syncing,
                syncError = syncError,
                onOpen = { selected = it },
                onRetrySync = { refresh() },
                badgeLabel = { solved ->
                    when {
                        solved == 0 -> "منقذ"
                        solved < 5 -> "طبيب طوارئ"
                        solved < 10 -> "كاشف السموم"
                        else -> "خبير السموم"
                    }
                }
            )
        }
        return
    }
    PoisonCasePlayer(context = context, theme = theme, case = case, onExit = { selected = null }, onBack = onBack)
}

private enum class PoisonPhase { WARNING, INTRO, STEPS, FINAL, REVEAL }

/** Patient status levels — the deterioration engine (§3). */
private enum class PatientStatus(val label: String, val color: Color) {
    STABLE("مستقر", Color(0xFF43A047)),
    DETERIORATING("يتدهور", Color(0xFFFFB300)),
    CRITICAL("حرج", Color(0xFFD32F2F)),
    ARREST("توقف القلب", Color(0xFF616161))
}

private fun statusOf(raw: String?): PatientStatus = when (raw) {
    "deteriorating" -> PatientStatus.DETERIORATING
    "critical" -> PatientStatus.CRITICAL
    "arrest" -> PatientStatus.ARREST
    else -> PatientStatus.STABLE
}

private fun worsen(status: PatientStatus): PatientStatus = when (status) {
    PatientStatus.STABLE -> PatientStatus.DETERIORATING
    PatientStatus.DETERIORATING -> PatientStatus.CRITICAL
    PatientStatus.CRITICAL -> PatientStatus.ARREST
    PatientStatus.ARREST -> PatientStatus.ARREST
}

@Composable
private fun PoisonCasePlayer(
    context: Context,
    theme: NewToolTheme,
    case: ToolCaseDto,
    onExit: () -> Unit,
    onBack: () -> Unit
) {
    var phase by remember(case.id) { mutableStateOf(PoisonPhase.WARNING) }
    var stepIndex by remember(case.id) { mutableStateOf(0) }
    var points by remember(case.id) { mutableStateOf(0) }
    var mistakes by remember(case.id) { mutableStateOf(0) }
    var status by remember(case.id) { mutableStateOf(PatientStatus.STABLE) }
    var lastDeterioration by remember(case.id) { mutableStateOf<String?>(null) }
    var finalAllCorrect by remember(case.id) { mutableStateOf(true) }
    val steps = case.steps.orEmpty()
    val units = remember(case.id) { finalUnits(case) }

    fun recordStepAnswer(correct: Boolean, step: ToolStepDto) {
        if (correct) {
            points += step.points ?: 0
        } else {
            mistakes++
            status = worsen(status)
            lastDeterioration = step.deteriorationOnWrong ?: case.deteriorationMap
            recordToolMistake(
                context, NewToolKind.POISON, case,
                stem = step.question ?: step.title ?: "",
                options = step.options.orEmpty(),
                correctIndex = step.correctIndex ?: -1,
                why = step.why ?: ""
            )
        }
    }

    fun recordFinalAnswer(unit: FinalUnit, correct: Boolean) {
        if (correct) {
            points += unit.points
        } else {
            mistakes++
            finalAllCorrect = false
            recordToolMistake(
                context, NewToolKind.POISON, case,
                stem = unit.stem,
                options = unit.options,
                correctIndex = unit.correctIndex,
                why = unit.why
            )
        }
    }

    when (phase) {
        PoisonPhase.WARNING -> PoisonWarning(theme, case, onBack, { phase = PoisonPhase.INTRO })
        PoisonPhase.INTRO -> PoisonIntro(theme, case, points, onExit, { phase = PoisonPhase.STEPS })
        PoisonPhase.STEPS -> {
            val step = steps.getOrNull(stepIndex)
            if (step == null) {
                ToolDarkScaffold(theme = theme, title = "كاشف السموم", points = points, onBack = onBack) {
                    Button(
                        onClick = { phase = PoisonPhase.FINAL },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = theme.accent)
                    ) {
                        Text(text = "إلى صينية الترياق", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                val stepStatus = step.vitals?.status?.let { statusOf(it) } ?: status
                ToolDarkScaffold(theme = theme, title = "مناوبة إسعافية", points = points, onBack = onBack) {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        item {
                            VitalsStrip(theme = theme, vitalsText = step.vitals?.text, status = stepStatus)
                            Spacer(modifier = Modifier.height(12.dp))
                        }
                        item {
                            ThreadProgress(
                                theme = theme,
                                current = stepIndex + 1,
                                total = steps.size,
                                label = "الوقت منذ الوصول: الدقيقة ${stepIndex * 2}–${stepIndex * 2 + 2}"
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                        }
                        item {
                            PaperCard(theme = theme) {
                                Column {
                                    Text(
                                        text = step.title ?: "",
                                        color = theme.accent,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(text = step.evidence ?: "", color = theme.paperText, fontSize = 14.sp)
                                }
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                        }
                        lastDeterioration?.let { deterioration ->
                            item {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(theme.danger, androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                                        .padding(12.dp)
                                ) {
                                    Text(text = "تدهور المريض: $deterioration", color = Color.White, fontSize = 13.sp)
                                }
                                Spacer(modifier = Modifier.height(12.dp))
                            }
                        }
                        item {
                            DecisionOptions(
                                theme = theme,
                                step = step,
                                onAnswered = { correct -> recordStepAnswer(correct, step) },
                                onNext = {
                                    lastDeterioration = null
                                    if (stepIndex + 1 < steps.size) stepIndex++ else phase = PoisonPhase.FINAL
                                }
                            )
                        }
                    }
                }
            }
        }
        PoisonPhase.FINAL -> ToolDarkScaffold(theme = theme, title = "صينية الترياق — القرار النهائي", points = points, onBack = onBack) {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                item {
                    VitalsStrip(theme = theme, vitalsText = null, status = status)
                    Spacer(modifier = Modifier.height(12.dp))
                }
                item {
                    FinalDecision(
                        theme = theme,
                        units = units,
                        onUnitAnswered = { unit, correct -> recordFinalAnswer(unit, correct) },
                        onCloseFile = {
                            recordToolCompletion(context, NewToolKind.POISON, case, points, mistakes)
                            phase = PoisonPhase.REVEAL
                        }
                    )
                }
            }
        }
        PoisonPhase.REVEAL -> ToolDarkScaffold(theme = theme, title = "النتيجة", points = points, onBack = onBack) {
            RevealPanel(
                theme = theme,
                title = if (finalAllCorrect) "أُنقذ المريض ✓" else "توفي المريض",
                reveal = case.reveal ?: "",
                revealUrl = case.revealUrl,
                attribution = case.attribution,
                pointsEarned = points,
                maxPoints = case.maxPoints ?: 0,
                mistakes = mistakes,
                onAnother = onExit,
                onMistakes = { onBack() }
            )
        }
    }
}

@Composable
private fun VitalsStrip(theme: NewToolTheme, vitalsText: String?, status: PatientStatus) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF0A1420), androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
            .padding(12.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .background(status.color, androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(text = status.label, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
        }
        if (!vitalsText.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(text = vitalsText, color = Color(0xFF7CFC9A), fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun PoisonWarning(
    theme: NewToolTheme,
    case: ToolCaseDto,
    onBack: () -> Unit,
    onContinue: () -> Unit
) {
    ToolDarkScaffold(theme = theme, title = "كاشف السموم", points = 0, onBack = onBack) {
        Column(modifier = Modifier.fillMaxSize()) {
            PaperCard(theme = theme) {
                Text(
                    text = "هذه الحالة مبنية على حالة محاكاة طبية حقيقية. تتضمن بعض الحالات محاولات انتحار بابتلاع أدوية — تُعرض الوقائع الطبية فقط دون أي تفاصيل مثيرة. إذا شعرت بالانزعاج يمكنك الخروج في أي وقت.",
                    color = theme.paperText,
                    fontSize = 14.sp
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = onContinue,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = theme.accent)
            ) {
                Text(text = "فهمت، أكمل", color = Color.White, fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = onBack,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E2E3A))
            ) {
                Text(text = "رجوع", color = theme.onDark)
            }
        }
    }
}

@Composable
private fun PoisonIntro(
    theme: NewToolTheme,
    case: ToolCaseDto,
    points: Int,
    onBack: () -> Unit,
    onStart: () -> Unit
) {
    ToolDarkScaffold(theme = theme, title = "استقبال مريض", points = points, onBack = onBack) {
        Column(modifier = Modifier.fillMaxSize()) {
            PaperCard(theme = theme) {
                Column {
                    Text(
                        text = case.title ?: "",
                        color = theme.paperText,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(text = case.intro ?: "", color = theme.paperText, fontSize = 14.sp)
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = onStart,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = theme.accent)
            ) {
                Text(text = "استقبل المريض", color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
    }
}
