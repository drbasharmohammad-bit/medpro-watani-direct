package sy.medpro.watani.ui.newtools

// Interaction panels for the Outbreak Detective tool, split out of
// OutbreakToolScreen.kt so neither file exceeds the detekt
// TooManyFunctions file threshold (11) nor the 800-line file cap.
// OutbreakAlert and OutbreakInteractionPanel are internal: the case
// player in OutbreakToolScreen.kt calls them. Everything else here
// is private to this file.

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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.ToolCaseDto
import sy.medpro.watani.data.ToolInteractionDto
import sy.medpro.watani.data.ToolSeriesPointDto

private const val MUTED_SURFACE = 0xFF2E2E3A
private const val MAP_BACKGROUND = 0xFF26343F
private const val MAP_GRID_LINE = 0xFF3A4A56
private const val MAP_GRID_COLUMNS = 6
private const val MAP_GRID_ROWS = 4
private const val EPI_DEFAULT_MAX_COUNT = 10
private const val EPI_MIN_MAX_COUNT = 5
private const val EPI_DEFAULT_COLUMN_COUNT = 10
private const val EPI_GRID_LINE = 0xFFB0BEC5
private const val EPI_LABEL_TEXT = 0xFF455A64
private const val EPI_LABEL_BOTTOM_OFFSET = 16f


@Composable
internal fun OutbreakAlert(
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
                colors = ButtonDefaults.buttonColors(containerColor = Color(MUTED_SURFACE))
            ) {
                Text(text = "رجوع", color = theme.onDark)
            }
        }
    }
}


@Composable
internal fun OutbreakInteractionPanel(theme: NewToolTheme, interaction: ToolInteractionDto) {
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
                        if (isSelected) theme.accent else Color(MUTED_SURFACE),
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
                .background(Color(MAP_BACKGROUND), androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                .pointerInput(interaction.dataText) {
                    detectTapGestures { offset -> pin = offset }
                }
        ) {
            androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                val stepX = size.width / MAP_GRID_COLUMNS
                val stepY = size.height / MAP_GRID_ROWS
                for (i in 1 until MAP_GRID_COLUMNS) {
                    drawLine(
                        Color(MAP_GRID_LINE),
                        Offset(stepX * i, 0f),
                        Offset(stepX * i, size.height),
                        strokeWidth = 1f
                    )
                }
                for (i in 1 until MAP_GRID_ROWS) {
                    drawLine(
                        Color(MAP_GRID_LINE),
                        Offset(0f, stepY * i),
                        Offset(size.width, stepY * i),
                        strokeWidth = 1f
                    )
                }
                pin?.let { p ->
                    drawCircle(theme.danger, radius = 14f, center = p)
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
    val maxCount = (series.maxOfOrNull { it.count ?: 0 } ?: EPI_DEFAULT_MAX_COUNT).coerceAtLeast(EPI_MIN_MAX_COUNT)
    val columnCount = if (complete) series.size else EPI_DEFAULT_COLUMN_COUNT
    var placed by remember(interaction.dataText) { mutableStateOf<Map<Int, Int>>(emptyMap()) }
    var drawn by remember(interaction.dataText) { mutableStateOf(false) }
    var verdict by remember(interaction.dataText) { mutableStateOf<String?>(null) }
    val textMeasurer = rememberTextMeasurer()
    val hint = if (complete) {
        "ارسم المنحنى بنفسك: انقر كل خلية لوضع نقطة، ثم اضغط «ارسم المنحنى»"
    } else {
        "ارسم المنحنى بنفسك (الأرقام في المصدر جزئية — الرسم للتعلم، بلا تحقق)"
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(text = hint, color = theme.mutedOnDark, fontSize = 12.sp)
        Spacer(modifier = Modifier.height(8.dp))
        EpiCurveCanvas(
            theme = theme,
            series = series,
            labels = labels,
            complete = complete,
            maxCount = maxCount,
            columnCount = columnCount,
            placed = placed,
            drawn = drawn,
            textMeasurer = textMeasurer,
            onPlacePoint = { col, count ->
                placed = placed.toMutableMap().apply { put(col, count) }
                drawn = false
                verdict = null
            }
        )
        Spacer(modifier = Modifier.height(8.dp))
        EpiCurveActions(
            theme = theme,
            complete = complete,
            onDraw = { drawn = true },
            onVerify = { verdict = epiCurveVerdict(series, placed) }
        )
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

@Composable
private fun EpiCurveActions(
    theme: NewToolTheme,
    complete: Boolean,
    onDraw: () -> Unit,
    onVerify: () -> Unit
) {
    Button(
        onClick = onDraw,
        modifier = Modifier.fillMaxWidth(),
        colors = ButtonDefaults.buttonColors(containerColor = theme.accent)
    ) {
        Text(text = "ارسم المنحنى", color = Color.White, fontWeight = FontWeight.Bold)
    }
    if (complete) {
        Spacer(modifier = Modifier.height(8.dp))
        Button(
            onClick = onVerify,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Color(MUTED_SURFACE))
        ) {
            Text(text = "تحقق من المنحنى", color = theme.onDark, fontWeight = FontWeight.Bold)
        }
    }
}

// 1.2.83 detekt: the ten parameters are the canvas wiring (theme
// + series + labels + placement state + measurer + tap callback);
// grouping them would change the caller's named-argument call.
@Suppress("LongParameterList")
@Composable
private fun EpiCurveCanvas(
    theme: NewToolTheme,
    series: List<ToolSeriesPointDto>,
    labels: List<String>,
    complete: Boolean,
    maxCount: Int,
    columnCount: Int,
    placed: Map<Int, Int>,
    drawn: Boolean,
    textMeasurer: TextMeasurer,
    onPlacePoint: (Int, Int) -> Unit
) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(220.dp)
            .background(theme.paper, androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
            .pointerInput(columnCount, maxCount) {
                detectTapGestures { offset ->
                    val cellW = size.width / columnCount
                    val cellH = size.height / (maxCount + 1)
                    val col = (offset.x / cellW).toInt().coerceIn(0, columnCount - 1)
                    val row = (offset.y / cellH).toInt().coerceIn(0, maxCount)
                    onPlacePoint(col, maxCount - row)
                }
            }
    ) {
        drawEpiCurveContent(theme, series, labels, complete, maxCount, columnCount, placed, drawn, textMeasurer)
    }
}

// 1.2.83 detekt: extracted from EpiCurveCanvas so the canvas
// composable stays under the complexity gate; the nine parameters
// are the draw inputs (theme + series + placement state + measurer).
@Suppress("LongParameterList")
private fun DrawScope.drawEpiCurveContent(
    theme: NewToolTheme,
    series: List<ToolSeriesPointDto>,
    labels: List<String>,
    complete: Boolean,
    maxCount: Int,
    columnCount: Int,
    placed: Map<Int, Int>,
    drawn: Boolean,
    textMeasurer: TextMeasurer
) {
    val cellW = size.width / columnCount
    val cellH = size.height / (maxCount + 1)
    /** Epi-curve grid: one vertical line per column, one horizontal line per count row. */
    fun DrawScope.drawEpiGrid(cellW: Float, cellH: Float, columnCount: Int, maxCount: Int) {
        val gridColor = Color(EPI_GRID_LINE)
        for (i in 0..columnCount) {
            drawLine(gridColor, Offset(cellW * i, 0f), Offset(cellW * i, size.height), strokeWidth = 1f)
        }
        for (i in 0..maxCount) {
            drawLine(gridColor, Offset(0f, cellH * i), Offset(size.width, cellH * i), strokeWidth = 1f)
        }
    }

    /** The student's curve: a polyline through the placed points, in column order. */
    fun DrawScope.drawEpiSeriesPath(
        cellW: Float,
        cellH: Float,
        maxCount: Int,
        placed: Map<Int, Int>,
        accent: Color
    ) {
        if (placed.size <= 1) return
        val path = Path()
        placed.entries.sortedBy { it.key }.forEachIndexed { index, entry ->
            val x = cellW * entry.key + cellW / 2
            val y = cellH * (maxCount - entry.value) + cellH / 2
            if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, accent, style = Stroke(width = 4f))
    }

    /** Placed points: green where they match the source, red where not, accent when free-draw. */
    fun DrawScope.drawEpiPoints(
        theme: NewToolTheme,
        complete: Boolean,
        series: List<ToolSeriesPointDto>,
        cellW: Float,
        cellH: Float,
        maxCount: Int,
        placed: Map<Int, Int>
    ) {
        placed.forEach { (col, count) ->
            val x = cellW * col + cellW / 2
            val y = cellH * (maxCount - count) + cellH / 2
            val correct = if (complete) series.getOrNull(col)?.count == count else null
            val color = when (correct) {
                true -> theme.good
                false -> theme.danger
                null -> theme.accent
            }
            drawCircle(color, radius = 12f, center = Offset(x, y))
            drawCircle(Color.White, radius = 4f, center = Offset(x, y))
        }
    }

    /** Day labels under the grid (only when the source series is complete). */
    fun DrawScope.drawEpiLabels(labels: List<String>, cellW: Float, textMeasurer: TextMeasurer) {
        labels.forEachIndexed { index, label ->
            val layout = textMeasurer.measure(
                text = label,
                style = TextStyle(fontSize = 9.sp, color = Color(EPI_LABEL_TEXT))
            )
            drawText(
                layout,
                topLeft = Offset(
                    cellW * index + cellW / 2 - layout.size.width / 2,
                    size.height - EPI_LABEL_BOTTOM_OFFSET
                )
            )
        }
    }

    drawEpiGrid(cellW, cellH, columnCount, maxCount)
    if (drawn) drawEpiSeriesPath(cellW, cellH, maxCount, placed, theme.accent)
    drawEpiPoints(theme, complete, series, cellW, cellH, maxCount, placed)
    if (complete) drawEpiLabels(labels, cellW, textMeasurer)
}

/** Verdict for «تحقق من المنحنى»: exact match, incomplete, or the labels to review. */
private fun epiCurveVerdict(series: List<ToolSeriesPointDto>, placed: Map<Int, Int>): String {
    val wrong = series.mapIndexedNotNull { index, point ->
        if (placed[index] != point.count) point.label else null
    }
    return if (wrong.isEmpty() && placed.size == series.size) {
        "المنحنى صحيح ✓ — النقاط تطابق المصدر"
    } else if (wrong.isEmpty()) {
        "أكمل كل النقاط أولاً (${placed.size} من ${series.size})"
    } else {
        "راجع عدد الحالات في: ${wrong.joinToString("، ")}"
    }
}
