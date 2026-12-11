package sy.medpro.watani.ui.newtools

import android.content.Context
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.NewToolKind
import sy.medpro.watani.data.ToolCaseDto
import sy.medpro.watani.data.ToolStepDto
import sy.medpro.watani.data.ToolsProgressStore
import sy.medpro.watani.ui.library.LibCard
import sy.medpro.watani.ui.theme.MaroonInk

/**
 * 1.2.83 — shared player engine for the four new server-driven
 * tools. Every tool is the same skeleton (list → warning → intro
 * → steps → final → reveal) in the app's own MaterialTheme
 * (maroon/gold) with its own interaction widgets.
 *
 * Split across the package: [ToolsNewThemes] (app-derived theme),
 * [ToolsNewBookkeeping] (mistakes +
 * completion), [ToolsNewFinal] (final decision + reveal). This
 * file keeps the scaffold, the small shared pieces, the
 * decision question and the case list.
 */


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
            color = MaroonInk,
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
                            if (i < current) theme.gold else theme.outline,
                            RoundedCornerShape(6.dp)
                        )
                )
                if (i < total - 1) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(2.dp)
                            .background(if (i < current - 1) theme.gold else theme.outline)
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
            .background(theme.surfaceVariant, RoundedCornerShape(14.dp))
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
    var selected by remember(step.n, step.question) { mutableStateOf<Int?>(null) }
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
                else -> theme.surfaceVariant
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
                Text(
                    text = option,
                    color = if (answered && (isCorrect || isSelected)) {
                        Color.White
                    } else {
                        theme.paperText
                    },
                    fontSize = 14.sp
                )
            }
        }
        if (answered) {
            DecisionFeedback(
                theme = theme,
                step = step,
                selected = selected,
                correct = correct,
                onNext = onNext
            )
        }
    }
}

/** The «لماذا» card + next-step button shown after an answer. */
@Composable
private fun DecisionFeedback(
    theme: NewToolTheme,
    step: ToolStepDto,
    selected: Int?,
    correct: Int,
    onNext: () -> Unit
) {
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

/** The case list: dossier cards, progress, badges, download state. */
@Composable
// 1.2.83 detekt cleanup: the twelve parameters ARE the list screen
// (content + sync/download state + two callbacks + badge rule);
// the four tool screens call this with named arguments, so
// grouping them into a data class would change the public
// signature for no gain.
@Suppress("LongParameterList")
fun ToolCaseList(
    theme: NewToolTheme,
    cases: List<ToolCaseDto>,
    tool: NewToolKind,
    context: Context,
    syncing: Boolean,
    syncError: String?,
    progressDone: Int,
    progressTotal: Int,
    downloadComplete: Boolean,
    onOpen: (ToolCaseDto) -> Unit,
    onRetrySync: () -> Unit,
    badgeLabel: (Int) -> String
) {
    // Download status shown in BOTH the empty and non-empty states:
    // progress bar while syncing, error + retry on failure, and a
    // small completion line once the download finishes.
    val downloadStatus: @Composable () -> Unit = {
        when {
            syncing -> {
                if (progressTotal > 0) {
                    LinearProgressIndicator(
                        progress = {
                            (progressDone.toFloat() / progressTotal.toFloat())
                                .coerceIn(0f, 1f)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        color = theme.accent,
                        trackColor = theme.outline
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = theme.accent,
                        trackColor = theme.outline
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (progressTotal > 0) {
                        "جارٍ تنزيل القضايا… $progressDone من $progressTotal"
                    } else {
                        "جارٍ تنزيل القضايا…"
                    },
                    color = theme.onDark,
                    fontSize = 13.sp
                )
            }
            syncError != null -> {
                Text(text = syncError, color = theme.danger, fontSize = 13.sp)
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = onRetrySync,
                    colors = ButtonDefaults.buttonColors(containerColor = theme.accent)
                ) {
                    Text(text = "إعادة المحاولة", color = Color.White)
                }
            }
            downloadComplete -> {
                Text(
                    text = "اكتمل تنزيل القضايا ✓",
                    color = theme.good,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
    if (cases.isEmpty()) {
        CaseListEmptyState(
            theme = theme,
            syncing = syncing,
            syncError = syncError,
            onRetrySync = onRetrySync,
            downloadStatus = downloadStatus
        )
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
            Spacer(modifier = Modifier.height(6.dp))
            downloadStatus()
        }
        items(cases, key = { it.id ?: it.number.toString() }) { case ->
            CaseListCard(theme = theme, case = case, tool = tool, context = context, onOpen = onOpen)
        }
        item { Spacer(modifier = Modifier.height(8.dp)) }
    }
}

/** Download status / empty state + retry, shown instead of the list when it is empty. */
@Composable
private fun CaseListEmptyState(
    theme: NewToolTheme,
    syncing: Boolean,
    syncError: String?,
    onRetrySync: () -> Unit,
    downloadStatus: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            downloadStatus()
            if (!syncing && syncError == null) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "لا توجد قضايا بعد",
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
    }
}

/** One dossier card in the case list. */
@Composable
private fun CaseListCard(
    theme: NewToolTheme,
    case: ToolCaseDto,
    tool: NewToolKind,
    context: Context,
    onOpen: (ToolCaseDto) -> Unit
) {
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
                    text = "ملف رقم ${toolCaseNumber(case.number)}",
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
                color = theme.paperText,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = case.intro?.take(ToolPalette.IntroPreviewChars) ?: "",
                fontSize = 12.sp,
                color = theme.mutedOnDark
            )
        }
    }
}
