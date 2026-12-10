package sy.medpro.watani.ui.newtools

import android.content.Context
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.MistakeRecord
import sy.medpro.watani.data.MistakesBank
import sy.medpro.watani.data.NewToolKind
import sy.medpro.watani.data.ToolCaseDto
import sy.medpro.watani.data.ToolFinalCardDto
import sy.medpro.watani.data.ToolGate
import sy.medpro.watani.data.ToolStepDto
import sy.medpro.watani.data.ToolUsageStore
import sy.medpro.watani.data.ToolsProgressStore
import sy.medpro.watani.ui.library.LibCard

/**
 * 1.2.83 — shared player engine for the four new server-driven
 * tools. Every tool is the same skeleton (list → warning → intro
 * → steps → final → reveal) with its own visual world and its
 * own interaction widgets; nothing here is a plain quiz screen.
 *
 * Scoring (from the case JSON, never invented): a step is worth
 * its `points` (10); final cards carry their own points. Wrong
 * answers go to «أخطائي» ([MistakesBank]) with the correct «لماذا».
 */

// ------------------------------------------------------------------
// Themes — one visual world per tool (DESIGN.md §7)
// ------------------------------------------------------------------

data class NewToolTheme(
    val background: Color,
    val paper: Color,
    val paperText: Color,
    val accent: Color,
    val gold: Color,
    val danger: Color,
    val good: Color,
    val onDark: Color,
    val mutedOnDark: Color
)

val FORENSIC_THEME = NewToolTheme(
    background = Color(0xFF1A1A22),
    paper = Color(0xFFF5EFE0),
    paperText = Color(0xFF2A2118),
    accent = Color(0xFF7A1F2B),
    gold = Color(0xFFC9A227),
    danger = Color(0xFFB3261E),
    good = Color(0xFF2E7D32),
    onDark = Color(0xFFF5F5F5),
    mutedOnDark = Color(0xFFB0AFA8)
)

val OUTBREAK_THEME = NewToolTheme(
    background = Color(0xFF1E2A33),
    paper = Color(0xFFF2F5F7),
    paperText = Color(0xFF1B2A33),
    accent = Color(0xFF0E7C7B),
    gold = Color(0xFFC9A227),
    danger = Color(0xFFC62828),
    good = Color(0xFF2E7D32),
    onDark = Color(0xFFF5F5F5),
    mutedOnDark = Color(0xFF9FB2BD)
)

val POISON_THEME = NewToolTheme(
    background = Color(0xFF0E1B2E),
    paper = Color(0xFFEAF1F8),
    paperText = Color(0xFF12233A),
    accent = Color(0xFF1565C0),
    gold = Color(0xFFC9A227),
    danger = Color(0xFFD32F2F),
    good = Color(0xFF43A047),
    onDark = Color(0xFFF5F5F5),
    mutedOnDark = Color(0xFF93A7BC)
)

val RADIOLOGY_THEME = NewToolTheme(
    background = Color(0xFF0B0E11),
    paper = Color(0xFFF5EFE0),
    paperText = Color(0xFF1C1C1C),
    accent = Color(0xFFC9A227),
    gold = Color(0xFFC9A227),
    danger = Color(0xFFD32F2F),
    good = Color(0xFF43A047),
    onDark = Color(0xFFF5F5F5),
    mutedOnDark = Color(0xFF9AA0A6)
)

fun themeFor(kind: NewToolKind): NewToolTheme = when (kind) {
    NewToolKind.FORENSIC -> FORENSIC_THEME
    NewToolKind.OUTBREAK -> OUTBREAK_THEME
    NewToolKind.POISON -> POISON_THEME
    NewToolKind.RADIOLOGY -> RADIOLOGY_THEME
}

// ------------------------------------------------------------------
// Bookkeeping: mistakes + completion + progress
// ------------------------------------------------------------------

fun recordToolMistake(
    context: Context,
    tool: NewToolKind,
    case: ToolCaseDto,
    stem: String,
    options: List<String>,
    correctIndex: Int,
    why: String
) {
    MistakesBank.recordWrong(
        context,
        MistakeRecord(
            bank = "tools1283",
            file = tool.key,
            questionId = case.id,
            indexInFile = case.number ?: 0,
            subject = tool.titleAr,
            stem = stem,
            options = options,
            correctIndex = correctIndex,
            explanation = why,
            whyCorrect = why
        )
    )
}

/** A finished case: counts one gated use (never for radiology) + first-solve points. */
fun recordToolCompletion(
    context: Context,
    tool: NewToolKind,
    case: ToolCaseDto,
    points: Int,
    mistakes: Int
) {
    val def = ToolGate.byId(
        when (tool) {
            NewToolKind.FORENSIC -> "tool_forensic"
            NewToolKind.OUTBREAK -> "tool_outbreak"
            NewToolKind.POISON -> "tool_poison"
            NewToolKind.RADIOLOGY -> "tool_radiology"
        }
    )
    if (def != null && !def.freeForever) {
        ToolUsageStore.recordUse(context, def.id)
    }
    ToolsProgressStore.recordSolved(context, tool, case.id ?: "", points, mistakes)
}

// ------------------------------------------------------------------
// Shared pieces
// ------------------------------------------------------------------

@Composable
fun ToolDarkScaffold(
    theme: NewToolTheme,
    title: String,
    points: Int,
    onBack: () -> Unit,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(theme.background)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "‹ رجوع",
                color = theme.gold,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable { onBack() }
            )
            Text(
                text = title,
                color = theme.onDark,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
            ScoreChip(theme = theme, points = points)
        }
        Spacer(modifier = Modifier.height(12.dp))
        content()
    }
}

@Composable
fun ScoreChip(theme: NewToolTheme, points: Int) {
    Box(
        modifier = Modifier
            .background(theme.gold, RoundedCornerShape(20.dp))
            .padding(horizontal = 12.dp, vertical = 5.dp)
    ) {
        Text(
            text = "$points نقطة",
            color = Color(0xFF1A1A1A),
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

/** Dots joined by a thread (forensic) / timeline (outbreak) — never a plain bar. */
@Composable
fun ThreadProgress(
    theme: NewToolTheme,
    current: Int,
    total: Int,
    label: String
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = label, color = theme.mutedOnDark, fontSize = 12.sp)
            Text(
                text = "الخطوة $current من $total",
                color = theme.onDark,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            for (i in 0 until total) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .background(
                            if (i < current) theme.gold else Color(0xFF555555),
                            RoundedCornerShape(6.dp)
                        )
                )
                if (i < total - 1) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(2.dp)
                            .background(if (i < current - 1) theme.gold else Color(0xFF555555))
                    )
                }
            }
        }
    }
}

@Composable
fun PaperCard(theme: NewToolTheme, content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(theme.paper, RoundedCornerShape(14.dp))
            .padding(16.dp)
    ) {
        content()
    }
}

@Composable
fun DarkCard(theme: NewToolTheme, content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF23232E), RoundedCornerShape(14.dp))
            .padding(16.dp)
    ) {
        content()
    }
}

/** One decision question: options as cards, instant feedback, «لماذا», next button. */
@Composable
fun DecisionOptions(
    theme: NewToolTheme,
    step: ToolStepDto,
    onAnswered: (Boolean) -> Unit,
    onNext: () -> Unit
) {
    val options = step.options.orEmpty()
    val correct = step.correctIndex ?: -1
    var selected by androidx.compose.runtime.remember(step.n) {
        androidx.compose.runtime.mutableStateOf<Int?>(null)
    }
    val answered = selected != null
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = step.question ?: "",
            color = theme.onDark,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(10.dp))
        options.forEachIndexed { index, option ->
            val isCorrect = index == correct
            val isSelected = index == selected
            val bg = when {
                answered && isCorrect -> theme.good
                answered && isSelected -> theme.danger
                isSelected -> theme.accent
                else -> Color(0xFF2E2E3A)
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .background(bg, RoundedCornerShape(12.dp))
                    .clickable(enabled = !answered) {
                        selected = index
                        onAnswered(index == correct)
                    }
                    .padding(14.dp)
            ) {
                Text(text = option, color = theme.onDark, fontSize = 14.sp)
            }
        }
        if (answered) {
            Spacer(modifier = Modifier.height(8.dp))
            PaperCard(theme = theme) {
                Column {
                    Text(
                        text = if (selected == correct) "إجابة صحيحة ✓" else "الإجابة الصحيحة:",
                        color = theme.accent,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(text = step.why ?: "", color = theme.paperText, fontSize = 13.sp)
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Button(
                onClick = onNext,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = theme.accent)
            ) {
                Text(text = "الخطوة التالية", color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** The case list: dossier cards, progress, badges. */
@Composable
fun ToolCaseList(
    theme: NewToolTheme,
    title: String,
    cases: List<ToolCaseDto>,
    tool: NewToolKind,
    context: Context,
    syncing: Boolean,
    syncError: String?,
    onOpen: (ToolCaseDto) -> Unit,
    onRetrySync: () -> Unit,
    badgeLabel: (Int) -> String
) {
    if (syncing && cases.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = theme.gold)
                Spacer(modifier = Modifier.height(12.dp))
                Text(text = "جارٍ تحديث القضايا…", color = theme.onDark, fontSize = 14.sp)
            }
        }
        return
    }
    if (cases.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = syncError ?: "لا توجد قضايا بعد — تحقق من الاتصال",
                    color = theme.onDark,
                    fontSize = 14.sp
                )
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = onRetrySync,
                    colors = ButtonDefaults.buttonColors(containerColor = theme.accent)
                ) {
                    Text(text = "إعادة المحاولة", color = Color.White)
                }
            }
        }
        return
    }
    val solved = cases.count { ToolsProgressStore.isSolved(context, tool, it.id ?: "") }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "$solved من ${cases.size} محلولة",
                    color = theme.gold,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
                Text(
                    text = badgeLabel(solved),
                    color = theme.mutedOnDark,
                    fontSize = 12.sp
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            if (syncError != null) {
                Text(text = syncError, color = theme.mutedOnDark, fontSize = 12.sp)
            }
        }
        items(cases, key = { it.id ?: it.number.toString() }) { case ->
            val caseSolved = ToolsProgressStore.isSolved(context, tool, case.id ?: "")
            val points = ToolsProgressStore.bestPoints(context, tool, case.id ?: "")
            LibCard(
                onClick = { onOpen(case) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "ملف رقم ${String.format("%02d", case.number ?: 0)}",
                            color = theme.accent,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                        if (caseSolved) {
                            Text(
                                text = "محلولة ✓ — $points نقطة",
                                color = theme.good,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = case.title ?: "",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = case.intro?.take(120) ?: "",
                        fontSize = 12.sp,
                        color = Color(0xFF666666)
                    )
                }
            }
        }
        item { Spacer(modifier = Modifier.height(8.dp)) }
    }
}

/** The reveal: animated stamp + true conclusion + source + points + actions. */
@Composable
fun RevealPanel(
    theme: NewToolTheme,
    title: String,
    reveal: String,
    revealUrl: String?,
    attribution: String?,
    pointsEarned: Int,
    maxPoints: Int,
    mistakes: Int,
    onAnother: () -> Unit,
    onMistakes: () -> Unit
) {
    val scale by animateFloatAsState(targetValue = 1f, label = "stamp")
    val alpha by animateFloatAsState(targetValue = 1f, label = "stampAlpha")
    val uriHandler = LocalUriHandler.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .scale(scale)
                    .alpha(alpha)
                    .background(theme.good, RoundedCornerShape(14.dp))
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = title,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp
                )
            }
        }
        item {
            PaperCard(theme = theme) {
                Column {
                    Text(
                        text = "النتيجة الحقيقية",
                        color = theme.accent,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(text = reveal, color = theme.paperText, fontSize = 14.sp)
                    if (!attribution.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(text = attribution, color = Color(0xFF777777), fontSize = 11.sp)
                    }
                    if (!revealUrl.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "اقرأ المصدر الأصلي",
                            color = theme.accent,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            modifier = Modifier.clickable { uriHandler.openUri(revealUrl) }
                        )
                    }
                }
            }
        }
        item {
            DarkCard(theme = theme) {
                Column {
                    Text(
                        text = "نقاطك: $pointsEarned من $maxPoints",
                        color = theme.gold,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    if (mistakes > 0) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "$mistakes أخطاء سُجّلت في «أخطائي» للمراجعة",
                            color = theme.mutedOnDark,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onAnother,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = theme.accent)
                ) {
                    Text(text = "قضية أخرى", color = Color.White, fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = onMistakes,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E2E3A))
                ) {
                    Text(text = "راجع أخطائي", color = theme.onDark, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/** One final-decision unit (a card, or one person of a dual card). */
data class FinalUnit(
    val label: String,
    val options: List<String>,
    val correctIndex: Int,
    val why: String,
    val points: Int,
    val stem: String
)

fun finalUnits(c: ToolCaseDto): List<FinalUnit> {
    val final = c.final ?: return emptyList()
    val cards = listOfNotNull(
        final.cause, final.manner, final.weapon,
        final.source, final.route, final.control,
        final.poison, final.antidote, final.dose
    )
    val units = mutableListOf<FinalUnit>()
    for (card in cards) {
        units.addAll(unitsOfCard(card))
    }
    return units
}

private fun unitsOfCard(card: ToolFinalCardDto): List<FinalUnit> {
    if (card.dual == true) {
        val persons = card.persons.orEmpty()
        return persons.map { person ->
            FinalUnit(
                label = "${card.label ?: ""} — ${person.who ?: ""}",
                options = person.options.orEmpty(),
                correctIndex = person.correctIndex ?: -1,
                why = person.why ?: "",
                points = person.points ?: 0,
                stem = "${card.label ?: ""} (${person.who ?: ""})"
            )
        }
    }
    return listOf(
        FinalUnit(
            label = card.label ?: "",
            options = card.options.orEmpty(),
            correctIndex = card.correctIndex ?: -1,
            why = card.why ?: "",
            points = card.points ?: 0,
            stem = card.label ?: ""
        )
    )
}

/** The final decision: sealed envelopes opened one by one, then «أغلق الملف». */
@Composable
fun FinalDecision(
    theme: NewToolTheme,
    units: List<FinalUnit>,
    onUnitAnswered: (FinalUnit, Boolean) -> Unit,
    onCloseFile: () -> Unit
) {
    var opened by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(0) }
    var selected by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<Int?>(null) }
    val allAnswered = opened >= units.size
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "القرار النهائي — أغلق الملف",
            color = theme.onDark,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(10.dp))
        units.forEachIndexed { index, unit ->
            val isOpen = index == opened && !allAnswered
            val isDone = index < opened
            val bg = when {
                isDone -> Color(0xFF2E2E3A)
                isOpen -> theme.paper
                else -> Color(0xFF23232E)
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .background(bg, RoundedCornerShape(12.dp))
                    .padding(14.dp)
            ) {
                Column {
                    Text(
                        text = if (isDone) "✓ ${unit.label}" else unit.label,
                        color = if (isOpen) theme.paperText else theme.onDark,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                    if (isOpen) {
                        Spacer(modifier = Modifier.height(8.dp))
                        unit.options.forEachIndexed { optionIndex, option ->
                            val isCorrect = optionIndex == unit.correctIndex
                            val isSelected = optionIndex == selected
                            val optionBg = when {
                                selected != null && isCorrect -> theme.good
                                selected != null && isSelected -> theme.danger
                                else -> Color(0xFFE8E0CC)
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 3.dp)
                                    .background(optionBg, RoundedCornerShape(10.dp))
                                    .clickable(enabled = selected == null) {
                                        selected = optionIndex
                                        onUnitAnswered(unit, optionIndex == unit.correctIndex)
                                    }
                                    .padding(12.dp)
                            ) {
                                Text(
                                    text = option,
                                    color = if (selected == null) theme.paperText else Color.White,
                                    fontSize = 13.sp
                                )
                            }
                        }
                        if (selected != null) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(text = unit.why, color = theme.paperText, fontSize = 12.sp)
                            Spacer(modifier = Modifier.height(8.dp))
                            Button(
                                onClick = {
                                    opened++
                                    selected = null
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = theme.accent)
                            ) {
                                Text(text = "تأكيد ومتابعة", color = Color.White)
                            }
                        }
                    }
                }
            }
        }
        if (allAnswered) {
            Spacer(modifier = Modifier.height(10.dp))
            Button(
                onClick = onCloseFile,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = theme.accent)
            ) {
                Text(text = "أغلق الملف", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
        }
    }
}
