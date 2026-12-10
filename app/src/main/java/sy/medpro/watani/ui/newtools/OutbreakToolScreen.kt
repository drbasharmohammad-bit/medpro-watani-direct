package sy.medpro.watani.ui.newtools

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import sy.medpro.watani.data.NewToolKind
import sy.medpro.watani.data.ToolCaseDto
import sy.medpro.watani.data.ToolInteractionDto
import sy.medpro.watani.data.ToolStepDto
import sy.medpro.watani.data.ToolsContentRepository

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
fun OutbreakToolScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val theme = OUTBREAK_THEME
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
            cases = repository.listLocalCases(NewToolKind.OUTBREAK)
            syncing = false
            syncError = result.error
        }
    }

    LaunchedEffect(Unit) {
        cases = repository.listLocalCases(NewToolKind.OUTBREAK)
        refresh()
    }

    val case = selected
    if (case == null) {
        ToolDarkScaffold(theme = theme, title = "محقّق الأوبئة", points = 0, onBack = onBack) {
            ToolCaseList(
                theme = theme,
                title = "محقّق الأوبئة",
                cases = cases,
                tool = NewToolKind.OUTBREAK,
                context = context,
                syncing = syncing,
                syncError = syncError,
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
    OutbreakCasePlayer(context = context, theme = theme, case = case, onExit = { selected = null }, onBack = onBack)
}

private enum class OutbreakPhase { ALERT, INTRO, STEPS, FINAL, REVEAL }

@Composable
private fun OutbreakCasePlayer(
    context: Context,
    theme: NewToolTheme,
    case: ToolCaseDto,
    onExit: () -> Unit,
    onBack: () -> Unit
) {
    var phase by remember(case.id) { mutableStateOf(OutbreakPhase.ALERT) }
    var stepIndex by remember(case.id) { mutableStateOf(0) }
    var points by remember(case.id) { mutableStateOf(0) }
    var mistakes by remember(case.id) { mutableStateOf(0) }
    val steps = case.steps.orEmpty()
    val units = remember(case.id) { finalUnits(case) }

    fun recordStepAnswer(correct: Boolean, step: ToolStepDto) {
        if (correct) {
            points += step.points ?: 0
        } else {
            mistakes++
            recordToolMistake(
                context, NewToolKind.OUTBREAK, case,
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
                context, NewToolKind.OUTBREAK, case,
                stem = unit.stem,
                options = unit.options,
                correctIndex = unit.correctIndex,
                why = unit.why
            )
        }
    }

    when (phase) {
        OutbreakPhase.ALERT -> OutbreakAlert(theme, case, onBack, { phase = OutbreakPhase.INTRO })
        OutbreakPhase.INTRO -> OutbreakIntro(theme, case, points, onExit, { phase = OutbreakPhase.STEPS })
        OutbreakPhase.STEPS -> {
            val step = steps.getOrNull(stepIndex)
            if (step == null) {
                ToolDarkScaffold(theme = theme, title = "محقّق الأوبئة", points = points, onBack = onBack) {
                    Button(
                        onClick = { phase = OutbreakPhase.FINAL },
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
                                onAnswered = { correct -> recordStepAnswer(correct, step) },
                                onNext = {
                                    if (stepIndex + 1 < steps.size) stepIndex++ else phase = OutbreakPhase.FINAL
                                }
                            )
                        }
                    }
                }
            }
        }
        OutbreakPhase.FINAL -> ToolDarkScaffold(theme = theme, title = "القرار النهائي", points = points, onBack = onBack) {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                item {
                    FinalDecision(
                        theme = theme,
                        units = units,
                        onUnitAnswered = { unit, correct -> recordFinalAnswer(unit, correct) },
                        onCloseFile = {
                            recordToolCompletion(context, NewToolKind.OUTBREAK, case, points, mistakes)
                            phase = OutbreakPhase.REVEAL
                        }
                    )
                }
            }
        }
        OutbreakPhase.REVEAL -> ToolDarkScaffold(theme = theme, title = "حُلّت القضية", points = points, onBack = onBack) {
            RevealPanel(
                theme = theme,
                title = "حُلّت القضية ✓",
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
private fun OutbreakAlert(
    theme: NewToolTheme,
    case: ToolCaseDto,
    onBack: () -> Unit,
    onContinue: () -> Unit
) {
    ToolDarkScaffold(theme = theme, title = "محقّق الأوبئة", points = 0, onBack = onBack) {
        Column(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(theme.danger, androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
                    .padding(16.dp)
            ) {
                Text(
                    text = "بلاغ تفشٍّ",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            PaperCard(theme = theme) {
                Column {
                    Text(
                        text = case.title ?: "",
                        color = theme.paperText,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(text = case.intro ?: "", color = theme.paperText, fontSize = 14.sp)
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = onContinue,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = theme.accent)
            ) {
                Text(text = "افتح الملف", color = Color.White, fontWeight = FontWeight.Bold)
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
private fun OutbreakIntro(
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

// ------------------------------------------------------------------
// Interaction panels
// ------------------------------------------------------------------

@Composable
private fun OutbreakInteractionPanel(theme: NewToolTheme, interaction: ToolInteractionDto) {
    when (interaction.type) {
        "epi_curve" -> EpiCurvePanel(theme = theme, interaction = interaction)
        "map" -> MapPinPanel(theme = theme, interaction = interaction)
        "attack_rate_table" -> TappableRowsPanel(
            theme = theme,
            interaction = interaction,
            hint = "انقر الصف الذي ترى فيه أعلى فرق بين المعرضين وغير المعرضين — ثم أجب سؤال القرار"
        )
        "line_list", "immunity_cards" -> TappableRowsPanel(
            theme = theme,
            interaction = interaction,
            hint = "انقر كل صف لتصنيفه — ثم أجب سؤال القرار"
        )
        "dose_response" -> TappableRowsPanel(
            theme = theme,
            interaction = interaction,
            hint = "اقرأ المنحنيات ثم أجب سؤال القرار"
        )
        else -> DataTextCard(theme = theme, text = interaction.dataText ?: "")
    }
}

@Composable
private fun DataTextCard(theme: NewToolTheme, text: String) {
    DarkCard(theme = theme) {
        Text(text = text, color = theme.onDark, fontSize = 13.sp)
    }
}

@Composable
private fun TappableRowsPanel(theme: NewToolTheme, interaction: ToolInteractionDto, hint: String) {
    val rows = remember(interaction.dataText) {
        (interaction.dataText ?: "")
            .split("؛", "\n")
            .map { it.trim() }
            .filter { it.isNotBlank() }
    }
    var selected by remember(interaction.dataText) { mutableStateOf<Int?>(null) }
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(text = hint, color = theme.mutedOnDark, fontSize = 12.sp)
        Spacer(modifier = Modifier.height(8.dp))
        rows.forEachIndexed { index, row ->
            val isSelected = index == selected
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 3.dp)
                    .background(
                        if (isSelected) theme.accent else Color(0xFF2E2E3A),
                        androidx.compose.foundation.shape.RoundedCornerShape(10.dp)
                    )
                    .clickable { selected = index }
                    .padding(12.dp)
            ) {
                Text(text = row, color = theme.onDark, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun MapPinPanel(theme: NewToolTheme, interaction: ToolInteractionDto) {
    var pin by remember(interaction.dataText) { mutableStateOf<Offset?>(null) }
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "انقر على الخريطة لوضع دبوس على المصدر المشتبه — يُحفظ مع إجابتك",
            color = theme.mutedOnDark,
            fontSize = 12.sp
        )
        Spacer(modifier = Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
                .background(Color(0xFF26343F), androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                .pointerInput(interaction.dataText) {
                    detectTapGestures { offset -> pin = offset }
                }
        ) {
            androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                val stepX = size.width / 6
                val stepY = size.height / 4
                for (i in 1..5) {
                    drawLine(
                        Color(0xFF3A4A56),
                        Offset(stepX * i, 0f),
                        Offset(stepX * i, size.height),
                        strokeWidth = 1f
                    )
                }
                for (i in 1..3) {
                    drawLine(
                        Color(0xFF3A4A56),
                        Offset(0f, stepY * i),
                        Offset(size.width, stepY * i),
                        strokeWidth = 1f
                    )
                }
                pin?.let { p ->
                    drawCircle(Color(0xFFC62828), radius = 14f, center = p)
                    drawCircle(Color.White, radius = 5f, center = p)
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(text = interaction.dataText ?: "", color = theme.onDark, fontSize = 13.sp)
        if (interaction.note != null) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(text = interaction.note, color = theme.mutedOnDark, fontSize = 12.sp)
        }
    }
}

// ------------------------------------------------------------------
// Epidemic curve: tap cells to place points, draw the curve,
// verify against the source series only when it is complete.
// ------------------------------------------------------------------

@Composable
private fun EpiCurvePanel(theme: NewToolTheme, interaction: ToolInteractionDto) {
    val series = interaction.series.orEmpty()
    val complete = interaction.seriesComplete == true && series.isNotEmpty()
    val labels = series.map { it.label ?: "" }
    val maxCount = (series.maxOfOrNull { it.count ?: 0 } ?: 10).coerceAtLeast(5)
    val columnCount = if (complete) series.size else 10
    var placed by remember(interaction.dataText) { mutableStateOf<Map<Int, Int>>(emptyMap()) }
    var drawn by remember(interaction.dataText) { mutableStateOf(false) }
    var verdict by remember(interaction.dataText) { mutableStateOf<String?>(null) }
    val textMeasurer = rememberTextMeasurer()

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = if (complete) {
                "ارسم المنحنى بنفسك: انقر كل خلية لوضع نقطة، ثم اضغط «ارسم المنحنى»"
            } else {
                "ارسم المنحنى بنفسك (الأرقام في المصدر جزئية — الرسم للتعلم، بلا تحقق)"
            },
            color = theme.mutedOnDark,
            fontSize = 12.sp
        )
        Spacer(modifier = Modifier.height(8.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
                .background(Color(0xFFF2F5F7), androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                .pointerInput(columnCount, maxCount) {
                    detectTapGestures { offset ->
                        val cellW = size.width / columnCount
                        val cellH = size.height / (maxCount + 1)
                        val col = (offset.x / cellW).toInt().coerceIn(0, columnCount - 1)
                        val row = (offset.y / cellH).toInt().coerceIn(0, maxCount)
                        val count = maxCount - row
                        placed = placed.toMutableMap().apply { put(col, count) }
                        drawn = false
                        verdict = null
                    }
                }
        ) {
            val cellW = size.width / columnCount
            val cellH = size.height / (maxCount + 1)
            val gridColor = Color(0xFFB0BEC5)
            for (i in 0..columnCount) {
                drawLine(gridColor, Offset(cellW * i, 0f), Offset(cellW * i, size.height), strokeWidth = 1f)
            }
            for (i in 0..maxCount) {
                drawLine(gridColor, Offset(0f, cellH * i), Offset(size.width, cellH * i), strokeWidth = 1f)
            }
            if (drawn && placed.size > 1) {
                val path = Path()
                val sorted = placed.entries.sortedBy { it.key }
                sorted.forEachIndexed { index, entry ->
                    val x = cellW * entry.key + cellW / 2
                    val y = cellH * (maxCount - entry.value) + cellH / 2
                    if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path, theme.accent, style = Stroke(width = 4f))
            }
            placed.forEach { (col, count) ->
                val x = cellW * col + cellW / 2
                val y = cellH * (maxCount - count) + cellH / 2
                val correct = if (complete) {
                    series.getOrNull(col)?.count == count
                } else {
                    null
                }
                val color = when (correct) {
                    true -> theme.good
                    false -> theme.danger
                    null -> theme.accent
                }
                drawCircle(color, radius = 12f, center = Offset(x, y))
                drawCircle(Color.White, radius = 4f, center = Offset(x, y))
            }
            if (complete) {
                labels.forEachIndexed { index, label ->
                    val layout = textMeasurer.measure(
                        text = label,
                        style = TextStyle(fontSize = 9.sp, color = Color(0xFF455A64))
                    )
                    drawText(
                        layout,
                        topLeft = Offset(
                            cellW * index + cellW / 2 - layout.size.width / 2,
                            size.height - 16f
                        )
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Button(
            onClick = { drawn = true },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = theme.accent)
        ) {
            Text(text = "ارسم المنحنى", color = Color.White, fontWeight = FontWeight.Bold)
        }
        if (complete) {
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = {
                    val wrong = series.mapIndexedNotNull { index, point ->
                        if (placed[index] != point.count) point.label else null
                    }
                    verdict = if (wrong.isEmpty() && placed.size == series.size) {
                        "المنحنى صحيح ✓ — النقاط تطابق المصدر"
                    } else if (wrong.isEmpty()) {
                        "أكمل كل النقاط أولاً (${placed.size} من ${series.size})"
                    } else {
                        "راجع عدد الحالات في: ${wrong.joinToString("، ")}"
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E2E3A))
            ) {
                Text(text = "تحقق من المنحنى", color = theme.onDark, fontWeight = FontWeight.Bold)
            }
        }
        verdict?.let {
            Spacer(modifier = Modifier.height(8.dp))
            Text(text = it, color = theme.gold, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(text = interaction.dataText ?: "", color = theme.onDark, fontSize = 13.sp)
        interaction.note?.let {
            Spacer(modifier = Modifier.height(4.dp))
            Text(text = it, color = theme.mutedOnDark, fontSize = 12.sp)
        }
    }
}
