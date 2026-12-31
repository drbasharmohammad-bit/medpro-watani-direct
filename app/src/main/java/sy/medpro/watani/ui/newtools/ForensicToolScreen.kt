package sy.medpro.watani.ui.newtools

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import sy.medpro.watani.data.ToolsContent
import sy.medpro.watani.data.ToolsContentRepository
import sy.medpro.watani.data.withIo

/**
 * 1.2.83 — المحقّق الشرعيّ (DESIGN forensic-tool §2/§7).
 * ملف القضية ورقة، ختم «سرّي»، خطوات تُكشف واحدة تلو
 * الأخرى، شريط أدلة مجمّعة، ختم «أُغلقت القضية». صور
 * القضية (images[] ذات file) تظهر في المقدمة إن وُجدت.
 */
@Composable
@Suppress("LongMethod") // 1.2.115: back-step history added to this screen
fun ForensicToolScreen(onBack: () -> Unit, onOpenMistakes: () -> Unit) {
    val context = LocalContext.current
    val theme = appToolTheme()
    val repository = remember { ToolsContentRepository(context) }
    var cases by remember { mutableStateOf(repository.peekLocalCases(NewToolKind.FORENSIC).orEmpty()) }
    var syncing by remember { mutableStateOf(cases.isEmpty()) }
    var syncError by remember { mutableStateOf<String?>(null) }
    var progressDone by remember { mutableStateOf(0) }
    var progressTotal by remember { mutableStateOf(0) }
    var downloadComplete by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<ToolCaseDto?>(null) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    fun refresh() {
        scope.launch {
            if (cases.isEmpty()) syncing = true
            downloadComplete = false
            val result = repository.sync(NewToolKind.FORENSIC) { done, total ->
                progressDone = done
                progressTotal = total
            }
            val fresh = withIo { repository.listLocalCases(NewToolKind.FORENSIC) }
            if (!sy.medpro.watani.data.sameToolCaseIds(cases, fresh)) cases = fresh
            syncing = false
            syncError = result.error
            downloadComplete = result.failed.isEmpty() && result.error == null
        }
    }

    LaunchedEffect(Unit) {
        if (cases.isEmpty()) {
            val local = withIo { repository.listLocalCases(NewToolKind.FORENSIC) }
            if (local.isNotEmpty()) {
                cases = local
                syncing = false
            }
        }
        refresh()
    }

    val case = selected
    // 1.2.115: الرجوع من حالة مفتوحة يعود لقائمة الحالات
    // خطوة واحدة (واجهة ونظاماً) — كان يخرج من الأداة كلها.
    androidx.activity.compose.BackHandler(enabled = selected != null) {
        selected = null
    }
    if (case == null) {
        ToolDarkScaffold(theme = theme, title = sy.medpro.watani.data.tr("المحقّق الشرعيّ"), points = 0, onBack = onBack) {
            ToolCaseList(
                theme = theme,
                cases = cases,
                tool = NewToolKind.FORENSIC,
                context = context,
                syncing = syncing,
                syncError = syncError,
                progressDone = progressDone,
                progressTotal = progressTotal,
                downloadComplete = downloadComplete,
                onOpen = { selected = it },
                onRetrySync = { refresh() },
                badgeLabel = { solved ->
                    when {
                        solved == 0 -> "محقق مبتدئ"
                        solved < 5 -> "محقق"
                        solved < 10 -> "كبير المحققين"
                        else -> "طبيب شرعي"
                    }
                }
            )
        }
        return
    }
    ForensicCasePlayer(
        context = context,
        theme = theme,
        case = case,
        onExit = { selected = null },
        onBack = { selected = null },
        onOpenMistakes = onOpenMistakes
    )
}

private enum class ForensicPhase { INTRO, STEPS, FINAL, REVEAL }

@Composable
// 1.2.83 detekt: the six parameters are the player wiring (context + theme + case + three navigation actions).
@Suppress("LongParameterList")
private fun ForensicCasePlayer(
    context: Context,
    theme: NewToolTheme,
    case: ToolCaseDto,
    onExit: () -> Unit,
    onBack: () -> Unit,
    onOpenMistakes: () -> Unit
) {
    var phase by remember(case.id) { mutableStateOf(ForensicPhase.INTRO) }
    var stepIndex by remember(case.id) { mutableStateOf(0) }
    var points by remember(case.id) { mutableStateOf(0) }
    var mistakes by remember(case.id) { mutableStateOf(0) }
    val steps = case.steps.orEmpty()
    val units = remember(case.id) { finalUnits(case) }

    when (phase) {
        ForensicPhase.INTRO -> ForensicIntro(context, theme, case, points, onExit) { phase = ForensicPhase.STEPS }
        ForensicPhase.STEPS -> ForensicStepsPhase(
            theme = theme,
            case = case,
            steps = steps,
            stepIndex = stepIndex,
            points = points,
            onBack = onBack,
            onStepAnswered = { correct, step ->
                recordForensicStepAnswer(context, case, step, correct, { points += it }, { mistakes++ })
            },
            onNextStep = { if (stepIndex + 1 < steps.size) stepIndex++ else phase = ForensicPhase.FINAL },
            onStepsDone = { phase = ForensicPhase.FINAL }
        )
        ForensicPhase.FINAL -> ForensicFinalPhase(
            theme = theme,
            units = units,
            points = points,
            onBack = onBack,
            onUnitAnswered = { unit, correct ->
                recordForensicFinalAnswer(context, case, unit, correct, { points += it }, { mistakes++ })
            },
            onCloseFile = {
                recordToolCompletion(context, NewToolKind.FORENSIC, case, points, mistakes)
                phase = ForensicPhase.REVEAL
            }
        )
        ForensicPhase.REVEAL -> ForensicRevealPhase(theme, case, points, mistakes, onExit, onBack, onOpenMistakes)
    }
}

/** One investigation-step answer: points on success, a mistake row on failure. */
// 1.2.83 detekt: the six parameters are the answer-recording inputs (context + case + step + verdict + points + mistake callbacks); splitting the
// call would scatter one bookkeeping write.
@Suppress("LongParameterList")
private fun recordForensicStepAnswer(
    context: Context,
    case: ToolCaseDto,
    step: ToolStepDto,
    correct: Boolean,
    addPoints: (Int) -> Unit,
    onMistake: () -> Unit
) {
    if (correct) {
        addPoints(step.points ?: 0)
    } else {
        onMistake()
        recordToolMistake(
            context, NewToolKind.FORENSIC, case,
            stem = step.question ?: step.title ?: "",
            options = step.options.orEmpty(),
            correctIndex = step.correctIndex ?: -1,
            why = step.why ?: ""
        )
    }
}

/** One final-decision answer: points on success, a mistake row on failure. */
// 1.2.83 detekt: the six parameters are the answer-recording inputs (context + case + unit + verdict + points + mistake callbacks); splitting the
// call would scatter one bookkeeping write.
@Suppress("LongParameterList")
private fun recordForensicFinalAnswer(
    context: Context,
    case: ToolCaseDto,
    unit: FinalUnit,
    correct: Boolean,
    addPoints: (Int) -> Unit,
    onMistake: () -> Unit
) {
    if (correct) {
        addPoints(unit.points)
    } else {
        onMistake()
        recordToolMistake(
            context, NewToolKind.FORENSIC, case,
            stem = unit.stem,
            options = unit.options,
            correctIndex = unit.correctIndex,
            why = unit.why
        )
    }
}

/** Scaffold + «إلى القرار النهائي» button shown when the step list is exhausted. */
@Composable
private fun ForensicStepsDoneScaffold(
    theme: NewToolTheme,
    title: String,
    points: Int,
    onBack: () -> Unit,
    onDone: () -> Unit
) {
    ToolDarkScaffold(theme = theme, title = title, points = points, onBack = onBack) {
        Button(
            onClick = onDone,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = theme.accent)
        ) {
            Text(text = sy.medpro.watani.data.tr("إلى القرار النهائي"), color = Color.White, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
// 1.2.83 detekt: the nine parameters are the step screen wiring (theme + case + step state + points + navigation + callbacks); grouping them would
// change the callers' named-argument calls for no gain.
@Suppress("LongParameterList")
private fun ForensicStepsPhase(
    theme: NewToolTheme,
    case: ToolCaseDto,
    steps: List<ToolStepDto>,
    stepIndex: Int,
    points: Int,
    onBack: () -> Unit,
    onStepAnswered: (Boolean, ToolStepDto) -> Unit,
    onNextStep: () -> Unit,
    onStepsDone: () -> Unit
) {
    val step = steps.getOrNull(stepIndex)
    if (step == null) {
        ForensicStepsDoneScaffold(theme, "ملف رقم ${toolCaseNumber(case.number)}", points, onBack, onStepsDone)
        return
    }
    ToolDarkScaffold(theme = theme, title = sy.medpro.watani.data.tr("ملف رقم ${toolCaseNumber(case.number)}"), points = points, onBack = onBack) {
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            item {
                ThreadProgress(
                    theme = theme,
                    current = stepIndex + 1,
                    total = steps.size,
                    // No case title here: forensic titles name
                    // the cause/manner the student must decide.
                    label = sy.medpro.watani.data.tr("لوحة الأدلة")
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
            item {
                DecisionOptions(
                    theme = theme,
                    step = step,
                    onAnswered = { correct -> onStepAnswered(correct, step) },
                    onNext = onNextStep
                )
            }
        }
    }
}

@Composable
// 1.2.83 detekt: the six parameters are the final phase wiring (theme + units + points + callbacks); grouping them would change the callers for no gain.
@Suppress("LongParameterList")
private fun ForensicFinalPhase(
    theme: NewToolTheme,
    units: List<FinalUnit>,
    points: Int,
    onBack: () -> Unit,
    onUnitAnswered: (FinalUnit, Boolean) -> Unit,
    onCloseFile: () -> Unit
) {
    ToolDarkScaffold(theme = theme, title = sy.medpro.watani.data.tr("القرار النهائي"), points = points, onBack = onBack) {
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            item {
                FinalDecision(
                    theme = theme,
                    units = units,
                    onUnitAnswered = onUnitAnswered,
                    onCloseFile = onCloseFile
                )
            }
        }
    }
}

@Composable
// 1.2.83 detekt: the six parameters are the reveal wiring (theme + case + points + mistakes + two actions); grouping them would change the callers for no gain.
@Suppress("LongParameterList")
private fun ForensicRevealPhase(
    theme: NewToolTheme,
    case: ToolCaseDto,
    points: Int,
    mistakes: Int,
    onExit: () -> Unit,
    onBack: () -> Unit,
    onOpenMistakes: () -> Unit
) {
    ToolDarkScaffold(theme = theme, title = sy.medpro.watani.data.tr("أُغلقت القضية"), points = points, onBack = onBack) {
        RevealPanel(
            theme = theme,
            title = sy.medpro.watani.data.tr("أُغلقت القضية ✓"),
            reveal = case.reveal ?: "",
            sourceLine = ToolsContent.partialSourceLine(case),
            pointsEarned = points,
            maxPoints = case.maxPoints ?: 0,
            mistakes = mistakes,
            onAnother = onExit,
            onMistakes = onOpenMistakes
        )
    }
}

@Composable
// 1.2.83 detekt: the six parameters are the intro wiring (context for case images + theme + case + points + two actions).
@Suppress("LongParameterList")
private fun ForensicIntro(
    context: Context,
    theme: NewToolTheme,
    case: ToolCaseDto,
    points: Int,
    onBack: () -> Unit,
    onStart: () -> Unit
) {
    ToolDarkScaffold(theme = theme, title = sy.medpro.watani.data.tr("ملف رقم ${toolCaseNumber(case.number)}"), points = points, onBack = onBack) {
        Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            PaperCard(theme = theme) {
                Column {
                    Text(text = sy.medpro.watani.data.tr("سرّي"),
                        color = theme.danger,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    // Generic headline — the case title names
                    // the cause/manner (the final decision).
                    Text(text = sy.medpro.watani.data.tr("ملف قضية شرعية"),
                        color = theme.paperText,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(text = case.intro ?: "", color = theme.paperText, fontSize = 14.sp)
                }
            }
            CaseImages(theme = theme, case = case, context = context)
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = onStart,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = theme.accent)
            ) {
                Text(text = sy.medpro.watani.data.tr("ابدأ التحقيق"), color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
    }
}
