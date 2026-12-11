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

// Patient-status palette and vitals-strip colors (design tokens).
private const val STATUS_STABLE_COLOR_VALUE: Long = 0xFF43A047
private const val STATUS_DETERIORATING_COLOR_VALUE: Long = 0xFFFFB300
private const val STATUS_CRITICAL_COLOR_VALUE: Long = 0xFFD32F2F
private const val STATUS_ARREST_COLOR_VALUE: Long = 0xFF616161
private const val VITALS_STRIP_BACKGROUND_VALUE: Long = 0xFF0A1420
private const val VITALS_TEXT_COLOR_VALUE: Long = 0xFF7CFC9A
private const val SECONDARY_BUTTON_COLOR_VALUE: Long = 0xFF2E2E3A

/** Patient status levels — the deterioration engine (§3). */
private enum class PatientStatus(val label: String, val color: Color) {
    STABLE("مستقر", Color(STATUS_STABLE_COLOR_VALUE)),
    DETERIORATING("يتدهور", Color(STATUS_DETERIORATING_COLOR_VALUE)),
    CRITICAL("حرج", Color(STATUS_CRITICAL_COLOR_VALUE)),
    ARREST("توقف القلب", Color(STATUS_ARREST_COLOR_VALUE))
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

/**
 * Mutable play state for one poison case: score, patient status,
 * deterioration note and step progress. Kept in one holder so the
 * phase composables below stay small and the player stays a thin
 * phase dispatcher (detekt LongMethod / complexity).
 */
private class PoisonGameState(
    val context: Context,
    val case: ToolCaseDto
) {
    var points by mutableStateOf(0)
    var mistakes by mutableStateOf(0)
    var status by mutableStateOf(PatientStatus.STABLE)
    var lastDeterioration by mutableStateOf<String?>(null)
    var finalAllCorrect by mutableStateOf(true)
    var stepIndex by mutableStateOf(0)

    fun recordStepAnswer(correct: Boolean, step: ToolStepDto) {
        if (correct) {
            points += step.points ?: 0
            return
        }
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

    fun recordFinalAnswer(unit: FinalUnit, correct: Boolean) {
        if (correct) {
            points += unit.points
            return
        }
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

    /** Advances to the next step; returns true when the steps are exhausted. */
    fun advanceStep(totalSteps: Int): Boolean {
        lastDeterioration = null
        if (stepIndex + 1 < totalSteps) {
            stepIndex++
            return false
        }
        return true
    }
}

@Composable
private fun PoisonCasePlayer(
    context: Context,
    theme: NewToolTheme,
    case: ToolCaseDto,
    onExit: () -> Unit,
    onBack: () -> Unit
) {
    val game = remember(case.id) { PoisonGameState(context, case) }
    var phase by remember(case.id) { mutableStateOf(PoisonPhase.WARNING) }
    val steps = case.steps.orEmpty()
    val units = remember(case.id) { finalUnits(case) }

    when (phase) {
        PoisonPhase.WARNING -> PoisonWarning(theme, onBack) { phase = PoisonPhase.INTRO }
        PoisonPhase.INTRO -> PoisonIntro(theme, case, game.points, onExit) { phase = PoisonPhase.STEPS }
        PoisonPhase.STEPS -> PoisonStepsPhase(
            theme = theme,
            game = game,
            steps = steps,
            onBack = onBack,
            onNext = { if (game.advanceStep(steps.size)) phase = PoisonPhase.FINAL },
            onToFinal = { phase = PoisonPhase.FINAL }
        )
        PoisonPhase.FINAL -> PoisonFinalPhase(
            theme = theme,
            game = game,
            units = units,
            onBack = onBack,
            onCloseFile = {
                recordToolCompletion(context, NewToolKind.POISON, case, game.points, game.mistakes)
                phase = PoisonPhase.REVEAL
            }
        )
        PoisonPhase.REVEAL -> PoisonRevealPhase(
            theme = theme,
            case = case,
            game = game,
            onBack = onBack,
            onAnother = onExit,
            onMistakes = { onBack() }
        )
    }
}

@Composable
// 1.2.83 detekt: the six parameters are the steps phase wiring (theme + game + steps + navigation callbacks); grouping them would change the callers
// for no gain.
@Suppress("LongParameterList")
private fun PoisonStepsPhase(
    theme: NewToolTheme,
    game: PoisonGameState,
    steps: List<ToolStepDto>,
    onBack: () -> Unit,
    onNext: () -> Unit,
    onToFinal: () -> Unit
) {
    @Composable
    fun StepCard(step: ToolStepDto) {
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
    }

    @Composable
    fun DeteriorationBanner(deterioration: String) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(theme.danger, androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                .padding(12.dp)
        ) {
            Text(text = "تدهور المريض: $deterioration", color = Color.White, fontSize = 13.sp)
        }
    }

    val step = steps.getOrNull(game.stepIndex)
    if (step == null) {
        ToolDarkScaffold(theme = theme, title = "كاشف السموم", points = game.points, onBack = onBack) {
            Button(
                onClick = onToFinal,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = theme.accent)
            ) {
                Text(text = "إلى صينية الترياق", color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
        return
    }
    val stepStatus = step.vitals?.status?.let { statusOf(it) } ?: game.status
    ToolDarkScaffold(theme = theme, title = "مناوبة إسعافية", points = game.points, onBack = onBack) {
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            item {
                VitalsStrip(vitalsText = step.vitals?.text, status = stepStatus)
                Spacer(modifier = Modifier.height(12.dp))
            }
            item {
                ThreadProgress(
                    theme = theme,
                    current = game.stepIndex + 1,
                    total = steps.size,
                    label = "الوقت منذ الوصول: الدقيقة ${game.stepIndex * 2}–${game.stepIndex * 2 + 2}"
                )
                Spacer(modifier = Modifier.height(12.dp))
            }
            item {
                StepCard(step)
                Spacer(modifier = Modifier.height(12.dp))
            }
            game.lastDeterioration?.let { deterioration ->
                item {
                    DeteriorationBanner(deterioration)
                    Spacer(modifier = Modifier.height(12.dp))
                }
            }
            item {
                DecisionOptions(
                    theme = theme,
                    step = step,
                    onAnswered = { correct -> game.recordStepAnswer(correct, step) },
                    onNext = onNext
                )
            }
        }
    }
}

@Composable
private fun PoisonFinalPhase(
    theme: NewToolTheme,
    game: PoisonGameState,
    units: List<FinalUnit>,
    onBack: () -> Unit,
    onCloseFile: () -> Unit
) {
    ToolDarkScaffold(theme = theme, title = "صينية الترياق — القرار النهائي", points = game.points, onBack = onBack) {
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            item {
                VitalsStrip(vitalsText = null, status = game.status)
                Spacer(modifier = Modifier.height(12.dp))
            }
            item {
                FinalDecision(
                    theme = theme,
                    units = units,
                    onUnitAnswered = { unit, correct -> game.recordFinalAnswer(unit, correct) },
                    onCloseFile = onCloseFile
                )
            }
        }
    }
}

@Composable
// 1.2.83 detekt: the six parameters are the reveal wiring (theme + case + game + three actions); grouping them would change the callers for no gain.
@Suppress("LongParameterList")
private fun PoisonRevealPhase(
    theme: NewToolTheme,
    case: ToolCaseDto,
    game: PoisonGameState,
    onBack: () -> Unit,
    onAnother: () -> Unit,
    onMistakes: () -> Unit
) {
    ToolDarkScaffold(theme = theme, title = "النتيجة", points = game.points, onBack = onBack) {
        RevealPanel(
            theme = theme,
            title = if (game.finalAllCorrect) "أُنقذ المريض ✓" else "توفي المريض",
            reveal = case.reveal ?: "",
            revealUrl = case.revealUrl,
            attribution = case.attribution,
            pointsEarned = game.points,
            maxPoints = case.maxPoints ?: 0,
            mistakes = game.mistakes,
            onAnother = onAnother,
            onMistakes = onMistakes
        )
    }
}

@Composable
private fun VitalsStrip(vitalsText: String?, status: PatientStatus) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(VITALS_STRIP_BACKGROUND_VALUE), androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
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
            Text(text = vitalsText, color = Color(VITALS_TEXT_COLOR_VALUE), fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun PoisonWarning(
    theme: NewToolTheme,
    onBack: () -> Unit,
    onContinue: () -> Unit
) {
    ToolDarkScaffold(theme = theme, title = "كاشف السموم", points = 0, onBack = onBack) {
        Column(modifier = Modifier.fillMaxSize()) {
            PaperCard(theme = theme) {
                Text(
                    text = "هذه الحالة مبنية على حالة محاكاة طبية حقيقية. تتضمن بعض الحالات محاولات انتحار بابتلاع أدوية — " +
                        "تُعرض الوقائع الطبية فقط دون أي تفاصيل مثيرة. إذا شعرت بالانزعاج يمكنك الخروج في أي وقت.",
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
                colors = ButtonDefaults.buttonColors(containerColor = Color(SECONDARY_BUTTON_COLOR_VALUE))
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
