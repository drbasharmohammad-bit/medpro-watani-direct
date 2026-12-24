@file:Suppress("TooManyFunctions") // one cohesive screen family (1.2.103)

package sy.medpro.watani.ui.hard

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch
import sy.medpro.watani.data.HardFilter
import sy.medpro.watani.data.HardQuestion
import sy.medpro.watani.data.HardSource
import sy.medpro.watani.data.UworldStatsDto
import sy.medpro.watani.data.filterHardQuestions
import sy.medpro.watani.data.hardSubjectCounts
import sy.medpro.watani.ui.drawer.DrawerScreenScaffold
import sy.medpro.watani.ui.quiz.QuizScreen
import sy.medpro.watani.ui.simulator.ExamPoolBuilder
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.goldInk
import sy.medpro.watani.ui.theme.lineColor
import sy.medpro.watani.ui.viewmodel.HardQuestionsData
import sy.medpro.watani.ui.viewmodel.HardQuestionsLoad
import sy.medpro.watani.ui.viewmodel.MainViewModel
import sy.medpro.watani.ui.viewmodel.loadHardQuestions

/**
 * «الأسئلة الصعبة» (1.2.103): the hardest national questions from
 * every downloaded dawra, gathered on real signals only — the
 * gateway solve percentage (below half correct, server-floored
 * attempts) and the student's own unmastered misses. The list
 * shows the real numbers behind every row; solving runs on the
 * one shared [QuizScreen] with its explanation/زبدة and saved
 * progress, exactly like any national quiz.
 */

private sealed class HardUiState {
    object Loading : HardUiState()
    object Locked : HardUiState()
    object NothingDownloaded : HardUiState()
    data class Ready(val data: HardQuestionsData) : HardUiState()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HardQuestionsScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenActivation: () -> Unit
) {
    var state by remember { mutableStateOf<HardUiState>(HardUiState.Loading) }
    var statsProgress by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var quizItems by remember { mutableStateOf<List<HardQuestion>?>(null) }
    var quizTitle by remember { mutableStateOf("الأسئلة الصعبة") }
    val scope = rememberCoroutineScope()

    fun load(forceRefresh: Boolean) {
        state = HardUiState.Loading
        statsProgress = null
        scope.launch {
            val result = viewModel.loadHardQuestions(forceRefresh) { fetched, total ->
                statsProgress = fetched to total
            }
            statsProgress = null
            state = when (result) {
                is HardQuestionsLoad.Ready -> HardUiState.Ready(result.data)
                HardQuestionsLoad.Locked -> HardUiState.Locked
                HardQuestionsLoad.NothingDownloaded -> HardUiState.NothingDownloaded
            }
        }
    }

    LaunchedEffect(Unit) { load(forceRefresh = false) }

    val activeQuiz = quizItems
    if (activeQuiz != null) {
        BackHandler { quizItems = null }
        QuizScreen(
            title = quizTitle,
            questions = activeQuiz.map { it.candidate.question },
            onBack = { quizItems = null },
            questionStats = activeQuiz.mapNotNull { item ->
                val id = item.candidate.question.id?.trim()?.takeIf { it.isNotEmpty() }
                val percent = item.percentCorrect
                if (id == null || percent == null) {
                    null
                } else {
                    id to UworldStatsDto(
                        peopleTaken = item.attempts,
                        correctTaken = null,
                        percentCorrect = percent,
                        choicePercents = null,
                        difficulty = null,
                        source = item.statsSource
                    )
                }
            }.toMap()
        )
        return
    }

    BackHandler(onBack = onBack)
    DrawerScreenScaffold(title = "الأسئلة الصعبة", onBack = onBack) { padding ->
        when (val current = state) {
            HardUiState.Loading -> HardLoadingPane(padding, statsProgress)
            HardUiState.Locked -> HardLockedPane(padding, onOpenActivation) { load(false) }
            HardUiState.NothingDownloaded -> HardNothingPane(padding, onBack)
            is HardUiState.Ready -> HardReadyPane(
                data = current.data,
                padding = padding,
                onRefreshStats = { load(forceRefresh = true) },
                onStartQuiz = { items, title ->
                    quizTitle = title
                    quizItems = items
                }
            )
        }
    }
}

@Composable
private fun HardLoadingPane(padding: PaddingValues, statsProgress: Pair<Int, Int>?) {
    Box(
        modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            CircularProgressIndicator(color = brandInk())
            Text(
                "عم نجمع الأسئلة الصعبة من كل الدورات المحمّلة…",
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                textAlign = TextAlign.Center
            )
            val progress = statsProgress
            if (progress != null && progress.second > 0) {
                Text(
                    "نسب حل الطلاب: ${progress.first} من ${progress.second} سؤالاً",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun HardLockedPane(
    padding: PaddingValues,
    onOpenActivation: () -> Unit,
    onRetry: () -> Unit
) {
    Box(
        modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                Icons.Default.Lock,
                contentDescription = null,
                tint = goldInk(),
                modifier = Modifier.size(44.dp)
            )
            Text(
                "الأسئلة الصعبة من بنك الوطني نفسه، فبوابتها بوابته.",
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                textAlign = TextAlign.Center
            )
            Text(
                "حسابك الحالي ما بيفتح دورات الوطني، فما بنعرض أسئلتها. " +
                    "فعّل حسابك وارجع — بتتجمع لك أصعب أسئلة كل الدورات فوراً.",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                textAlign = TextAlign.Center
            )
            Button(
                onClick = onOpenActivation,
                colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.heightIn(min = 48.dp)
            ) { Text("الاشتراك وتفعيل الحساب", fontWeight = FontWeight.Bold) }
            OutlinedButton(onClick = onRetry, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("حاول مرة ثانية")
            }
        }
    }
}

@Composable
private fun HardNothingPane(padding: PaddingValues, onBack: () -> Unit) {
    Box(
        modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                "ما في دورات وطني محمّلة على جهازك بعد.",
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                textAlign = TextAlign.Center
            )
            Text(
                "الأسئلة الصعبة بتتجمع من دورات الوطني المحمّلة عندك: " +
                    "حمّل مواد الوطني أو دورة كاملة من قسم الوطني، وارجع لهون — " +
                    "بنفرز لك منها الأسئلة اللي نسبة حلّها أقل من النصف واللي أخطأت فيها أنت.",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                textAlign = TextAlign.Center
            )
            Button(
                onClick = onBack,
                colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.heightIn(min = 48.dp)
            ) { Text("عودة", fontWeight = FontWeight.Bold) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
@Suppress("LongMethod") // one cohesive ready-state layout (1.2.103)
private fun HardReadyPane(
    data: HardQuestionsData,
    padding: PaddingValues,
    onRefreshStats: () -> Unit,
    onStartQuiz: (List<HardQuestion>, String) -> Unit
) {
    var sourceFilter by remember { mutableStateOf<HardSource?>(null) }
    var blockFilter by remember { mutableStateOf<Int?>(null) }
    var subjectFilter by remember { mutableStateOf<String?>(null) }
    val blockOf: (String) -> Int? = { ExamPoolBuilder.blockOfSubject(it) }
    val visible = remember(data, sourceFilter, blockFilter, subjectFilter) {
        filterHardQuestions(
            data.hard,
            HardFilter(sourceFilter, blockFilter, subjectFilter),
            blockOf
        )
    }
    val cohortCount = remember(data) {
        filterHardQuestions(data.hard, HardFilter(source = HardSource.COHORT), blockOf).size
    }
    val mineCount = remember(data) {
        filterHardQuestions(data.hard, HardFilter(source = HardSource.MINE), blockOf).size
    }
    val subjectCounts = remember(data, sourceFilter, blockFilter) {
        hardSubjectCounts(
            filterHardQuestions(data.hard, HardFilter(sourceFilter, blockFilter, null), blockOf)
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 16.dp)
    ) {
        item { HardHeaderCard(data, cohortCount, mineCount) }
        if (data.hard.isEmpty()) {
            item { HardEmptyCard(data) }
        } else {
            item {
                HardSourceChips(
                    total = data.hard.size,
                    cohortCount = cohortCount,
                    mineCount = mineCount,
                    selected = sourceFilter,
                    onSelect = { sourceFilter = it }
                )
            }
            item {
                HardBlockChips(
                    data = data,
                    sourceFilter = sourceFilter,
                    selected = blockFilter,
                    onSelect = { blockFilter = it }
                )
            }
            if (subjectCounts.isNotEmpty()) {
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilterChip(
                                selected = subjectFilter == null,
                                onClick = { subjectFilter = null },
                                label = { Text("كل المواد", fontSize = 12.sp) }
                            )
                        }
                        items(subjectCounts, key = { it.first }) { (subject, count) ->
                            FilterChip(
                                selected = subjectFilter == subject,
                                onClick = {
                                    subjectFilter = if (subjectFilter == subject) null else subject
                                },
                                label = { Text("$subject ($count)", fontSize = 12.sp) }
                            )
                        }
                    }
                }
            }
            item {
                Button(
                    onClick = {
                        onStartQuiz(
                            visible,
                            hardQuizTitle(sourceFilter, blockFilter, subjectFilter)
                        )
                    },
                    enabled = visible.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        "ابدأ حل الأسئلة الصعبة (${visible.size})",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                }
            }
            if (visible.isEmpty()) {
                item {
                    Text(
                        "ما في أسئلة صعبة بهالفلتر — جرّب فلتراً أوسع.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)
                    )
                }
            }
            items(visible, key = { it.candidate.identity }) { item ->
                HardQuestionCard(item) {
                    onStartQuiz(listOf(item), "سؤال صعب — ${item.candidate.subject}")
                }
            }
        }
        if (data.cohortStatsAvailable) {
            item {
                OutlinedButton(
                    onClick = onRefreshStats,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("حدّث نسب حل الطلاب")
                }
            }
        }
    }
}

@Composable
private fun HardHeaderCard(data: HardQuestionsData, cohortCount: Int, mineCount: Int) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaroonPrimary),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                "أصعب أسئلة كل الدورات",
                color = GoldAccent,
                fontWeight = FontWeight.Bold,
                fontSize = 19.sp
            )
            Text(
                "فرزنا ${data.sweptQuestions} سؤالاً من ${data.sweptDawrat} دورة محمّلة عندك. " +
                    "السؤال بيصل لهون لسبب حقيقي واحد من اثنين: نسبة حلّه أقل من النصف، " +
                    "أو أنت أخطأت فيه ولسا ما أتقنته.",
                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.92f),
                fontSize = 13.sp,
                lineHeight = 20.sp
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                HardStatColumn("سؤال صعب", data.hard.size.toString())
                HardStatColumn("صعبة على الطلاب", cohortCount.toString())
                HardStatColumn("أخطأت فيها", mineCount.toString())
            }
            if (!data.cohortStatsAvailable) {
                Text(
                    "نسب حل الطلاب بتظهر للحسابات المفعّلة — المعروض عندك الآن أخطاؤك أنت فقط.",
                    color = GoldAccent,
                    fontSize = 12.sp,
                    lineHeight = 18.sp
                )
            } else if (data.statsFetchedAt > 0L) {
                val date = remember(data.statsFetchedAt) {
                    SimpleDateFormat("d MMMM yyyy", Locale("ar")).format(Date(data.statsFetchedAt))
                }
                Text(
                    "نسب الحل من ${data.cohortRatedQuestions} سؤالاً له نسبة منشورة، آخر تحديث $date.",
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f),
                    fontSize = 12.sp,
                    lineHeight = 18.sp
                )
            }
        }
    }
}

@Composable
private fun HardStatColumn(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            value,
            color = MaterialTheme.colorScheme.onPrimary,
            fontWeight = FontWeight.Bold,
            fontSize = 22.sp,
            lineHeight = 30.sp
        )
        Text(
            label,
            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
            fontSize = 12.sp
        )
    }
}

@Composable
private fun HardEmptyCard(data: HardQuestionsData) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                "لسا ما تجمّع عندك ولا سؤال صعب.",
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = brandInk()
            )
            Text(
                when {
                    !data.cohortStatsAvailable ->
                        "أي سؤال وطني تخطئ فيه بينحفظ وبيرجع يظهر هون حتى تتقنه. " +
                            "حلّ من الدورات المحمّلة، وكل خطأ بيصير سؤالاً صعباً عليك ترجع له قبل الامتحان."
                    data.cohortRatedQuestions == 0 ->
                        "لسا ما في نسب حل منشورة لأسئلة دوراتك المحمّلة، وأنت ما أخطأت بواحد منها بعد. " +
                            "حلّ من الدورات، وكل سؤال تخطئ فيه أو تنخفض نسبة حلّه بيظهر هون تلقائياً."
                    else ->
                        "من ${data.cohortRatedQuestions} سؤالاً له نسبة حل منشورة، ما في ولا واحد " +
                            "نسبته أقل من النصف، وأنت ما أخطأت بواحد بعد. كل خطأ جديد بيظهر هون فوراً."
                },
                fontSize = 13.sp,
                lineHeight = 20.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HardSourceChips(
    total: Int,
    cohortCount: Int,
    mineCount: Int,
    selected: HardSource?,
    onSelect: (HardSource?) -> Unit
) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            FilterChip(
                selected = selected == null,
                onClick = { onSelect(null) },
                label = { Text("الكل ($total)", fontSize = 12.sp) }
            )
        }
        item {
            FilterChip(
                selected = selected == HardSource.COHORT,
                onClick = { onSelect(HardSource.COHORT) },
                label = { Text("صعبة على الطلاب ($cohortCount)", fontSize = 12.sp) }
            )
        }
        item {
            FilterChip(
                selected = selected == HardSource.MINE,
                onClick = { onSelect(HardSource.MINE) },
                label = { Text("أخطأت فيها ($mineCount)", fontSize = 12.sp) }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HardBlockChips(
    data: HardQuestionsData,
    sourceFilter: HardSource?,
    selected: Int?,
    onSelect: (Int?) -> Unit
) {
    val blockOf: (String) -> Int? = { ExamPoolBuilder.blockOfSubject(it) }
    val block1 = remember(data, sourceFilter) {
        filterHardQuestions(data.hard, HardFilter(sourceFilter, 1, null), blockOf).size
    }
    val block2 = remember(data, sourceFilter) {
        filterHardQuestions(data.hard, HardFilter(sourceFilter, 2, null), blockOf).size
    }
    val all = remember(data, sourceFilter) {
        filterHardQuestions(data.hard, HardFilter(sourceFilter, null, null), blockOf).size
    }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            FilterChip(
                selected = selected == null,
                onClick = { onSelect(null) },
                label = { Text("الكتلتان ($all)", fontSize = 12.sp) }
            )
        }
        item {
            FilterChip(
                selected = selected == 1,
                onClick = { onSelect(1) },
                label = { Text("الكتلة الأولى ($block1)", fontSize = 12.sp) }
            )
        }
        item {
            FilterChip(
                selected = selected == 2,
                onClick = { onSelect(2) },
                label = { Text("الكتلة الثانية ($block2)", fontSize = 12.sp) }
            )
        }
    }
}

@Composable
private fun HardQuestionCard(item: HardQuestion, onClick: () -> Unit) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, lineColor()),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "${item.candidate.subject} — ${item.candidate.session}",
                    color = goldInk(),
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                )
                HardSourceBadge(item.source)
            }
            Text(
                item.candidate.question.text.orEmpty(),
                fontSize = 14.sp,
                lineHeight = 21.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                hardReasonText(item),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
            )
        }
    }
}

@Composable
private fun HardSourceBadge(source: HardSource) {
    val label = when (source) {
        HardSource.BOTH -> "صعب عليك وعلى الطلاب"
        HardSource.COHORT -> "صعب على الطلاب"
        HardSource.MINE -> "أخطأت فيه"
    }
    Surface(
        shape = RoundedCornerShape(percent = 50),
        color = MaroonPrimary.copy(alpha = 0.1f)
    ) {
        Text(
            label,
            color = brandInk(),
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

/** The real numbers behind one row, in plain words. */
private fun hardReasonText(item: HardQuestion): String {
    val parts = ArrayList<String>()
    val percent = item.percentCorrect
    if (percent != null) {
        val sourceLabel = if (item.statsSource == "medboss_poll") {
            "نسبة حلّه بتصويتات سابقة"
        } else {
            "نسبة حلّ الطلاب له"
        }
        parts += "$sourceLabel ${formatPercent(percent)}٪ من ${item.attempts} محاولة"
    }
    if (item.myWrongCount > 0) {
        parts += if (item.myWrongCount == 1) {
            "أخطأت فيه مرة"
        } else {
            "أخطأت فيه ${item.myWrongCount} مرات"
        }
    }
    return parts.joinToString(" — ")
}

private fun formatPercent(percent: Double): String =
    if (percent % 1.0 == 0.0) {
        percent.toInt().toString()
    } else {
        String.format(Locale.US, "%.1f", percent)
    }

private fun hardQuizTitle(source: HardSource?, block: Int?, subject: String?): String {
    val parts = ArrayList<String>()
    parts += "الأسئلة الصعبة"
    when (source) {
        HardSource.COHORT -> parts += "صعبة على الطلاب"
        HardSource.MINE -> parts += "أخطأت فيها"
        else -> Unit
    }
    when (block) {
        1 -> parts += "الكتلة الأولى"
        2 -> parts += "الكتلة الثانية"
        else -> Unit
    }
    if (subject != null) parts += subject
    return parts.joinToString(" — ")
}
