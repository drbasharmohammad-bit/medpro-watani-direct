package sy.medpro.watani.ui.hard

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.goldInk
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
        hardReadyItems(
            ui = HardReadyUi(
                data = data,
                visible = visible,
                cohortCount = cohortCount,
                mineCount = mineCount,
                subjectCounts = subjectCounts,
                sourceFilter = sourceFilter,
                blockFilter = blockFilter,
                subjectFilter = subjectFilter
            ),
            actions = HardReadyActions(
                onSource = { sourceFilter = it },
                onBlock = { blockFilter = it },
                onSubject = { subjectFilter = it },
                onRefreshStats = onRefreshStats,
                onStartQuiz = onStartQuiz
            )
        )
    }
}
