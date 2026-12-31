package sy.medpro.watani.ui.newtools

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import sy.medpro.watani.data.ToolsContent
import sy.medpro.watani.data.ToolsContentRepository
import sy.medpro.watani.data.withIo


/**
 * 1.2.83 — محقّق الأوبئة (DESIGN outbreak-tool §2/§7).
 * غرفة عمليات وباء: لوحة منحنى تفاعلية يرسمها الطالب بنفسه
 * (نقاط على شبكة + زر «ارسم المنحنى» + تحقق من النقاط حيث
 * تكون الأرقام كاملة في المصدر)، خريطة بدبابيس، جداول معدلات
 * هجوم تُنقر، خط زمني بدل شريط تقدّم عادي.
 *
 * صدق البيانات: التفاعلات التي لا تحمل بيانات منظمة في JSON
 * (الخريطة، قائمة الخط، بطاقات المناعة، جرعة-استجابة) استكشافية
 * — النقاط على سؤال القرار والقرار النهائي فقط. المنحنى
 * يُتحقق منه فقط حيث series_complete = true (10 من 12)؛ حيث
 * تكون الأرقام جزئية يكون الرسم حراً للتعلم بلا تحقق.
 */
@Composable
fun OutbreakToolScreen(onBack: () -> Unit, onOpenMistakes: () -> Unit) {
    val context = LocalContext.current
    val theme = appToolTheme()
    val repository = remember { ToolsContentRepository(context) }
    var cases by remember { mutableStateOf(repository.peekLocalCases(NewToolKind.OUTBREAK).orEmpty()) }
    var syncing by remember { mutableStateOf(cases.isEmpty()) }
    var syncError by remember { mutableStateOf<String?>(null) }
    var progressDone by remember { mutableStateOf(0) }
    var progressTotal by remember { mutableStateOf(0) }
    var downloadComplete by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<ToolCaseDto?>(null) }
    val scope = rememberCoroutineScope()

    fun refresh() {
        scope.launch {
            if (cases.isEmpty()) syncing = true
            downloadComplete = false
            val result = repository.sync(NewToolKind.OUTBREAK) { done, total ->
                progressDone = done
                progressTotal = total
            }
            val fresh = withIo { repository.listLocalCases(NewToolKind.OUTBREAK) }
            if (!sy.medpro.watani.data.sameToolCaseIds(cases, fresh)) cases = fresh
            syncing = false
            syncError = result.error
            downloadComplete = result.failed.isEmpty() && result.error == null
        }
    }

    LaunchedEffect(Unit) {
        if (cases.isEmpty()) {
            val local = withIo { repository.listLocalCases(NewToolKind.OUTBREAK) }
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
        ToolDarkScaffold(theme = theme, title = sy.medpro.watani.data.tr("محقّق الأوبئة"), points = 0, onBack = onBack) {
            ToolCaseList(
                theme = theme,
                cases = cases,
                tool = NewToolKind.OUTBREAK,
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
                        solved < 5 -> "محقق أوبئة"
                        solved < 10 -> "محقق أول"
                        else -> "كبير محققي الأوبئة"
                    }
                }
            )
        }
        return
    }
    OutbreakCasePlayer(
        context = context, theme = theme, case = case,
        onExit = { selected = null }, onBack = { selected = null },
        onOpenMistakes = onOpenMistakes,
    )
}

private enum class OutbreakPhase { ALERT, INTRO, STEPS, FINAL, REVEAL }

@Composable
// 1.2.83 detekt: the six parameters are the player wiring (context + theme + case + three navigation actions).
@Suppress("LongParameterList")
private fun OutbreakCasePlayer(
    context: Context,
    theme: NewToolTheme,
    case: ToolCaseDto,
    onExit: () -> Unit,
    onBack: () -> Unit,
    onOpenMistakes: () -> Unit
) {
    var phase by remember(case.id) { mutableStateOf(OutbreakPhase.ALERT) }
    var stepIndex by remember(case.id) { mutableStateOf(0) }
    var points by remember(case.id) { mutableStateOf(0) }
    var mistakes by remember(case.id) { mutableStateOf(0) }
    val steps = case.steps.orEmpty()
    val units = remember(case.id) { finalUnits(case) }

    when (phase) {
        OutbreakPhase.ALERT -> OutbreakAlert(theme, case, onBack, { phase = OutbreakPhase.INTRO })
        OutbreakPhase.INTRO -> OutbreakIntro(theme, case, points, onExit, { phase = OutbreakPhase.STEPS })
        OutbreakPhase.STEPS -> OutbreakStepsPhase(
            theme = theme,
            case = case,
            steps = steps,
            stepIndex = stepIndex,
            points = points,
            onBack = onBack,
            onStepAnswered = { correct, step ->
                recordOutbreakStepAnswer(context, case, step, correct, { points += it }, { mistakes++ })
            },
            onNextStep = { if (stepIndex + 1 < steps.size) stepIndex++ else phase = OutbreakPhase.FINAL },
            onStepsDone = { phase = OutbreakPhase.FINAL }
        )
        OutbreakPhase.FINAL -> OutbreakFinalPhase(
            theme = theme,
            units = units,
            points = points,
            onBack = onBack,
            onUnitAnswered = { unit, correct ->
                recordOutbreakFinalAnswer(context, case, unit, correct, { points += it }, { mistakes++ })
            },
            onCloseFile = {
                recordToolCompletion(context, NewToolKind.OUTBREAK, case, points, mistakes)
                phase = OutbreakPhase.REVEAL
            }
        )
        OutbreakPhase.REVEAL -> OutbreakRevealPhase(theme, case, points, mistakes, onExit, onBack, onOpenMistakes)
    }
}

/** One investigation-step answer: points on success, a mistake row on failure. */
// 1.2.83 detekt: the six parameters are the answer-recording inputs (context + case + step + verdict + points + mistake callbacks); splitting the
// call would scatter one bookkeeping write.
@Suppress("LongParameterList")
private fun recordOutbreakStepAnswer(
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
            context, NewToolKind.OUTBREAK, case,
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
private fun recordOutbreakFinalAnswer(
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
            context, NewToolKind.OUTBREAK, case,
            stem = unit.stem,
            options = unit.options,
            correctIndex = unit.correctIndex,
            why = unit.why
        )
    }
}

/** Scaffold + «إلى القرار النهائي» button shown when the step list is exhausted. */
@Composable
private fun OutbreakStepsDoneScaffold(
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
private fun OutbreakStepsPhase(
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
        OutbreakStepsDoneScaffold(theme, "محقّق الأوبئة", points, onBack, onStepsDone)
        return
    }
    OutbreakStepContent(
        theme = theme,
        case = case,
        step = step,
        stepIndex = stepIndex,
        totalSteps = steps.size,
        points = points,
        onBack = onBack,
        onStepAnswered = onStepAnswered,
        onNextStep = onNextStep
    )
}

@Composable
// 1.2.83 detekt: the nine parameters are the step content wiring (theme + case + step + step state + points + navigation + callbacks); grouping them
// would change the callers for no gain.
@Suppress("LongParameterList")
private fun OutbreakStepContent(
    theme: NewToolTheme,
    case: ToolCaseDto,
    step: ToolStepDto,
    stepIndex: Int,
    totalSteps: Int,
    points: Int,
    onBack: () -> Unit,
    onStepAnswered: (Boolean, ToolStepDto) -> Unit,
    onNextStep: () -> Unit
) {
    ToolDarkScaffold(theme = theme, title = sy.medpro.watani.data.tr("ملف رقم ${toolCaseNumber(case.number)}"), points = points, onBack = onBack) {
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            item {
                ThreadProgress(
                    theme = theme,
                    current = stepIndex + 1,
                    total = totalSteps,
                    label = "الخط الزمني — ${case.title ?: ""}"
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
            step.interaction?.let { interaction ->
                item {
                    OutbreakInteractionPanel(theme = theme, interaction = interaction)
                    Spacer(modifier = Modifier.height(12.dp))
                }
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
private fun OutbreakFinalPhase(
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
private fun OutbreakRevealPhase(
    theme: NewToolTheme,
    case: ToolCaseDto,
    points: Int,
    mistakes: Int,
    onExit: () -> Unit,
    onBack: () -> Unit,
    onOpenMistakes: () -> Unit
) {
    ToolDarkScaffold(theme = theme, title = sy.medpro.watani.data.tr("حُلّت القضية"), points = points, onBack = onBack) {
        RevealPanel(
            theme = theme,
            title = sy.medpro.watani.data.tr("حُلّت القضية ✓"),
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
private fun OutbreakIntro(
    theme: NewToolTheme,
    case: ToolCaseDto,
    points: Int,
    onBack: () -> Unit,
    onStart: () -> Unit
) {
    ToolDarkScaffold(theme = theme, title = sy.medpro.watani.data.tr("ملف رقم ${toolCaseNumber(case.number)}"), points = points, onBack = onBack) {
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
                Text(text = sy.medpro.watani.data.tr("ابدأ التحقيق"), color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
    }
}

// ------------------------------------------------------------------
// Interaction panels
