package sy.medpro.watani.ui.newtools

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import sy.medpro.watani.data.ToolsContentRepository

/**
 * 1.2.83 — المحقّق الشرعيّ (DESIGN forensic-tool §2/§7).
 * مكتب تحقيق داكن: ملف القضية ورقة بيج، ختم «سرّي»، خطوات
 * تُكشف واحدة تلو الأخرى، شريط أدلة مجمّعة، ختم «أُغلقت القضية».
 * الصور الصادمة مخفاة أصلاً (images[].usage = real_gated) — لا
 * صور تُعرض تلقائياً في هذه النسخة (الصور لم تُنزَّل بعد).
 */
@Composable
fun ForensicToolScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val theme = FORENSIC_THEME
    val repository = remember { ToolsContentRepository(context) }
    var cases by remember { mutableStateOf<List<ToolCaseDto>>(emptyList()) }
    var syncing by remember { mutableStateOf(true) }
    var syncError by remember { mutableStateOf<String?>(null) }
    var selected by remember { mutableStateOf<ToolCaseDto?>(null) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    fun refresh() {
        scope.launch {
            syncing = true
            val result = repository.sync()
            cases = repository.listLocalCases(NewToolKind.FORENSIC)
            syncing = false
            syncError = result.error
        }
    }

    LaunchedEffect(Unit) {
        cases = repository.listLocalCases(NewToolKind.FORENSIC)
        refresh()
    }

    val case = selected
    if (case == null) {
        ToolDarkScaffold(theme = theme, title = "المحقّق الشرعيّ", points = 0, onBack = onBack) {
            ToolCaseList(
                theme = theme,
                title = "المحقّق الشرعيّ",
                cases = cases,
                tool = NewToolKind.FORENSIC,
                context = context,
                syncing = syncing,
                syncError = syncError,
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
        onBack = onBack
    )
}

private enum class ForensicPhase { WARNING, INTRO, STEPS, FINAL, REVEAL }

@Composable
private fun ForensicCasePlayer(
    context: Context,
    theme: NewToolTheme,
    case: ToolCaseDto,
    onExit: () -> Unit,
    onBack: () -> Unit
) {
    var phase by remember(case.id) { mutableStateOf(ForensicPhase.WARNING) }
    var stepIndex by remember(case.id) { mutableStateOf(0) }
    var points by remember(case.id) { mutableStateOf(0) }
    var mistakes by remember(case.id) { mutableStateOf(0) }
    val steps = case.steps.orEmpty()
    val units = remember(case.id) { finalUnits(case) }

    fun recordStepAnswer(correct: Boolean, step: sy.medpro.watani.data.ToolStepDto) {
        if (correct) {
            points += step.points ?: 0
        } else {
            mistakes++
            recordToolMistake(
                context, NewToolKind.FORENSIC, case,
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
            recordToolMistake(
                context, NewToolKind.FORENSIC, case,
                stem = unit.stem,
                options = unit.options,
                correctIndex = unit.correctIndex,
                why = unit.why
            )
        }
    }

    when (phase) {
        ForensicPhase.WARNING -> ForensicWarning(theme, case, onBack, { phase = ForensicPhase.INTRO })
        ForensicPhase.INTRO -> ForensicIntro(theme, case, points, onExit, { phase = ForensicPhase.STEPS })
        ForensicPhase.STEPS -> {
            val step = steps.getOrNull(stepIndex)
            if (step == null) {
                ToolDarkScaffold(theme = theme, title = "ملف رقم ${String.format("%02d", case.number ?: 0)}", points = points, onBack = onBack) {
                    Button(
                        onClick = { phase = ForensicPhase.FINAL },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = theme.accent)
                    ) {
                        Text(text = "إلى القرار النهائي", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                ToolDarkScaffold(theme = theme, title = "ملف رقم ${String.format("%02d", case.number ?: 0)}", points = points, onBack = onBack) {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        item {
                            ThreadProgress(
                                theme = theme,
                                current = stepIndex + 1,
                                total = steps.size,
                                label = "لوحة الأدلة — ${case.title ?: ""}"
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
                                onAnswered = { correct -> recordStepAnswer(correct, step) },
                                onNext = {
                                    if (stepIndex + 1 < steps.size) stepIndex++ else phase = ForensicPhase.FINAL
                                }
                            )
                        }
                    }
                }
            }
        }
        ForensicPhase.FINAL -> ToolDarkScaffold(theme = theme, title = "القرار النهائي", points = points, onBack = onBack) {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                item {
                    FinalDecision(
                        theme = theme,
                        units = units,
                        onUnitAnswered = { unit, correct -> recordFinalAnswer(unit, correct) },
                        onCloseFile = {
                            recordToolCompletion(context, NewToolKind.FORENSIC, case, points, mistakes)
                            phase = ForensicPhase.REVEAL
                        }
                    )
                }
            }
        }
        ForensicPhase.REVEAL -> ToolDarkScaffold(theme = theme, title = "أُغلقت القضية", points = points, onBack = onBack) {
            RevealPanel(
                theme = theme,
                title = "أُغلقت القضية ✓",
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
private fun ForensicWarning(
    theme: NewToolTheme,
    case: ToolCaseDto,
    onBack: () -> Unit,
    onContinue: () -> Unit
) {
    ToolDarkScaffold(theme = theme, title = "المحقّق الشرعيّ", points = 0, onBack = onBack) {
        Column(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(theme.danger, androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
                    .padding(16.dp)
            ) {
                Text(
                    text = "تنبيه: محتوى حساس",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            PaperCard(theme = theme) {
                Text(
                    text = case.contentWarning
                        ?: "هذه القضية مبنية على حالة طبية شرعية حقيقية. قد تحتوي خطوات التحقيق على صور تشريح أو إصابات قد تكون مزعجة. الصور الصادمة مخفاة ولا تظهر إلا إذا اخترت عرضها. لا توجد صور لوجوه. إذا شعرت بالانزعاج، يمكنك الخروج في أي وقت — لا شيء إلزامي هنا.",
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
private fun ForensicIntro(
    theme: NewToolTheme,
    case: ToolCaseDto,
    points: Int,
    onBack: () -> Unit,
    onStart: () -> Unit
) {
    ToolDarkScaffold(theme = theme, title = "ملف رقم ${String.format("%02d", case.number ?: 0)}", points = points, onBack = onBack) {
        Column(modifier = Modifier.fillMaxSize()) {
            PaperCard(theme = theme) {
                Column {
                    Text(
                        text = "سرّي",
                        color = theme.danger,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                    Spacer(modifier = Modifier.height(6.dp))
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
                Text(text = "ابدأ التحقيق", color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
    }
}
