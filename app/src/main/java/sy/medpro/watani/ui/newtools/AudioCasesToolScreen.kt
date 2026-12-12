package sy.medpro.watani.ui.newtools

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import kotlinx.coroutines.launch
import sy.medpro.watani.data.NewToolKind
import sy.medpro.watani.data.ToolCaseDto
import sy.medpro.watani.data.ToolsContent
import sy.medpro.watani.data.ToolsContentRepository
import sy.medpro.watani.ui.CenteredContent
import sy.medpro.watani.ui.WidthBreakpoints

/**
 * حالات سريرية صوتية (audioCasesTool) — English listening cases:
 * the narration MP3 and the English transcript are in front of
 * the student (transcript shown, with a hide/show toggle),
 * investigations are requested one by one (each costs points),
 * then one question with options and an explanation. All audio
 * downloads with the sync (~10 MB for 30 cases) and then works
 * fully offline. Gated like forensic/outbreak/poison: 10 free
 * completions, then activated students.
 *
 * Tablet: content is capped at READING_MAX; at ≥840dp two panes
 * (investigations + question on the right, player + transcript
 * on the left, LTR). English blocks render LTR inside the
 * Arabic UI.
 */
@Composable
fun AudioCasesToolScreen(onBack: () -> Unit, onOpenMistakes: () -> Unit) {
    val context = LocalContext.current
    val theme = appToolTheme()
    val repository = remember { ToolsContentRepository(context) }
    var cases by remember { mutableStateOf<List<ToolCaseDto>>(emptyList()) }
    var syncing by remember { mutableStateOf(true) }
    var syncError by remember { mutableStateOf<String?>(null) }
    var progressDone by remember { mutableStateOf(0) }
    var progressTotal by remember { mutableStateOf(0) }
    var downloadComplete by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<ToolCaseDto?>(null) }
    val scope = rememberCoroutineScope()

    fun refresh() {
        scope.launch {
            syncing = true
            downloadComplete = false
            val result = repository.sync(NewToolKind.AUDIO_CASES) { done, total ->
                progressDone = done
                progressTotal = total
            }
            cases = repository.listLocalCases(NewToolKind.AUDIO_CASES)
            syncing = false
            syncError = result.error
            downloadComplete = result.failed.isEmpty() && result.error == null
        }
    }

    LaunchedEffect(Unit) {
        cases = repository.listLocalCases(NewToolKind.AUDIO_CASES)
        refresh()
    }

    val case = selected
    if (case == null) {
        ToolDarkScaffold(theme = theme, title = "حالات سريرية صوتية", points = 0, onBack = onBack) {
            CenteredContent(maxWidth = WidthBreakpoints.READING_MAX) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Text(
                        text = "استمع للحالة بالإنجليزية واقرأ نصها، اطلب الاستقصاءات، ثم أجب. " +
                            "الصوت يُنزَّل مع الحالات (نحو 10 ميغابايت) ويعمل بعدها دون اتصال.",
                        color = theme.mutedOnDark,
                        fontSize = 13.sp
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    ToolCaseList(
                        theme = theme,
                        cases = cases,
                        tool = NewToolKind.AUDIO_CASES,
                        context = context,
                        syncing = syncing,
                        syncError = syncError,
                        progressDone = progressDone,
                        progressTotal = progressTotal,
                        downloadComplete = downloadComplete,
                        onOpen = { selected = it },
                        onRetrySync = { refresh() },
                        badgeLabel = { solved -> audioBadgeLabel(solved) }
                    )
                }
            }
        }
        return
    }
    AudioCasePlayerScreen(
        context = context,
        theme = theme,
        repository = repository,
        case = case,
        onExit = { selected = null },
        onBack = onBack,
        onOpenMistakes = onOpenMistakes
    )
}

/** Play state for one audio case: investigations, answer, score, audio file. */
private class AudioGameState(
    val context: Context,
    val repository: ToolsContentRepository,
    val case: ToolCaseDto
) {
    var requested by mutableStateOf<Set<Int>>(emptySet())
    var answeredCorrect by mutableStateOf<Boolean?>(null)
    var finished by mutableStateOf(false)
    var showTranscript by mutableStateOf(true)
    var audioFile by mutableStateOf<File?>(null)
    var audioLoading by mutableStateOf(true)
    var audioError by mutableStateOf<String?>(null)

    val maxPoints: Int = case.maxPoints ?: DEFAULT_MAX_POINTS
    val investigationCost: Int = case.investigationCost ?: DEFAULT_INVESTIGATION_COST

    /** Points still reachable: full marks minus requested investigations. */
    val reachablePoints: Int
        get() = (maxPoints - requested.size * investigationCost).coerceAtLeast(0)

    val earnedPoints: Int
        get() = if (answeredCorrect == true) reachablePoints else 0

    val mistakes: Int
        get() = if (answeredCorrect == false) 1 else 0

    suspend fun loadAudio() {
        val audio = case.audio
        if (audio == null) {
            audioLoading = false
            audioError = "لا يوجد صوت لهذه الحالة"
            return
        }
        audioLoading = true
        audioError = null
        audioFile = repository.localAudioFile(audio) ?: repository.audioFile(audio)
        audioLoading = false
        if (audioFile == null) {
            audioError = "الصوت غير منزَّل بعد — تحقق من الاتصال ثم نزّله"
        }
    }

    fun requestInvestigation(index: Int) {
        if (answeredCorrect != null) return
        requested = requested + index
    }

    fun recordAnswer(correct: Boolean) {
        answeredCorrect = correct
        if (!correct) {
            val step = case.steps?.firstOrNull()
            recordToolMistake(
                context, NewToolKind.AUDIO_CASES, case,
                stem = step?.question ?: case.title ?: "",
                options = step?.options.orEmpty(),
                correctIndex = step?.correctIndex ?: -1,
                why = step?.why ?: ""
            )
        }
    }

    fun finish() {
        if (finished) return
        finished = true
        recordToolCompletion(
            context, NewToolKind.AUDIO_CASES, case, earnedPoints, mistakes
        )
    }

    companion object {
        const val DEFAULT_MAX_POINTS = 100
        const val DEFAULT_INVESTIGATION_COST = 5
    }
}

@Composable
@Suppress("LongParameterList")
private fun AudioCasePlayerScreen(
    context: Context,
    theme: NewToolTheme,
    repository: ToolsContentRepository,
    case: ToolCaseDto,
    onExit: () -> Unit,
    onBack: () -> Unit,
    onOpenMistakes: () -> Unit
) {
    val game = remember(case.id) { AudioGameState(context, repository, case) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(case.id) { game.loadAudio() }

    val shownPoints = if (game.answeredCorrect == null) {
        game.reachablePoints
    } else {
        game.earnedPoints
    }
    ToolDarkScaffold(theme = theme, title = "حالة صوتية", points = shownPoints, onBack = onBack) {
        CenteredContent(maxWidth = WidthBreakpoints.READING_MAX) {
            if (game.finished) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    RevealPanel(
                        theme = theme,
                        title = if (game.answeredCorrect == true) {
                            "إجابة صحيحة ✓"
                        } else {
                            "انتهت الحالة"
                        },
                        reveal = case.reveal ?: "",
                        sourceLine = ToolsContent.partialSourceLine(case),
                        pointsEarned = game.earnedPoints,
                        maxPoints = game.maxPoints,
                        mistakes = game.mistakes,
                        onAnother = onExit,
                        onMistakes = onOpenMistakes
                    )
                }
            } else {
                AudioCaseBody(theme = theme, case = case, game = game) {
                    scope.launch { game.loadAudio() }
                }
            }
        }
    }
}

@Composable
private fun AudioCaseBody(
    theme: NewToolTheme,
    case: ToolCaseDto,
    game: AudioGameState,
    onRetryAudio: () -> Unit
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        if (maxWidth >= WidthBreakpoints.EXPANDED) {
            // Two panes (≥840dp): in the RTL row the first pane is
            // on the right (investigations + question), the second
            // on the left (player + transcript, LTR).
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item { CaseHeader(theme = theme, case = case) }
                    item { InvestigationsSection(theme = theme, case = case, game = game) }
                    item { QuestionSection(theme = theme, case = case, game = game) }
                }
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item { AudioSection(theme = theme, game = game, onRetryAudio = onRetryAudio) }
                    item { TranscriptSection(theme = theme, case = case, game = game) }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item { CaseHeader(theme = theme, case = case) }
                item { AudioSection(theme = theme, game = game, onRetryAudio = onRetryAudio) }
                item { TranscriptSection(theme = theme, case = case, game = game) }
                item { InvestigationsSection(theme = theme, case = case, game = game) }
                item { QuestionSection(theme = theme, case = case, game = game) }
            }
        }
    }
}

@Composable
private fun CaseHeader(theme: NewToolTheme, case: ToolCaseDto) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        PaperCard(theme = theme) {
            Column {
                Text(
                    text = case.title ?: "",
                    color = theme.paperText,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
                case.specialty?.let { specialty ->
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(text = specialty, color = theme.accent, fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
private fun AudioSection(
    theme: NewToolTheme,
    game: AudioGameState,
    onRetryAudio: () -> Unit
) {
    val file = game.audioFile
    when {
        file != null -> AudioCasePlayer(theme = theme, file = file)
        game.audioLoading -> DarkCard(theme = theme) {
            Text(text = "جارٍ تجهيز الصوت…", color = theme.onDark, fontSize = 14.sp)
        }
        else -> DarkCard(theme = theme) {
            Column {
                Text(
                    text = game.audioError ?: "الصوت غير متاح",
                    color = theme.danger,
                    fontSize = 14.sp
                )
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = onRetryAudio,
                    colors = ButtonDefaults.buttonColors(containerColor = theme.accent)
                ) {
                    Text(text = "تنزيل الصوت", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun TranscriptSection(theme: NewToolTheme, case: ToolCaseDto, game: AudioGameState) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "نص الحالة (إنجليزي)",
                color = theme.onDark,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp
            )
            Text(
                text = if (game.showTranscript) "إخفاء النص" else "إظهار النص",
                color = theme.accent,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                modifier = Modifier
                    .clickable { game.showTranscript = !game.showTranscript }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
        if (game.showTranscript) {
            Spacer(modifier = Modifier.height(8.dp))
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                PaperCard(theme = theme) {
                    Text(
                        text = case.transcript ?: case.intro ?: "",
                        color = theme.paperText,
                        fontSize = 15.sp,
                        lineHeight = 23.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun InvestigationsSection(theme: NewToolTheme, case: ToolCaseDto, game: AudioGameState) {
    val investigations = case.investigations.orEmpty()
    if (investigations.isEmpty()) return
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "الاستقصاءات — كل استقصاء تطلبه يخصم ${game.investigationCost} نقاط",
            color = theme.onDark,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp
        )
        Spacer(modifier = Modifier.height(8.dp))
        investigations.forEachIndexed { index, investigation ->
            InvestigationCard(
                theme = theme,
                title = investigation.title ?: "",
                body = investigation.body ?: "",
                revealed = index in game.requested,
                enabled = game.answeredCorrect == null,
                onRequest = { game.requestInvestigation(index) }
            )
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
@Suppress("LongParameterList")
private fun InvestigationCard(
    theme: NewToolTheme,
    title: String,
    body: String,
    revealed: Boolean,
    enabled: Boolean,
    onRequest: () -> Unit
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(theme.surfaceVariant, RoundedCornerShape(12.dp))
                .clickable(enabled = enabled && !revealed) { onRequest() }
                .padding(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = title,
                    color = theme.paperText,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
                if (!revealed) {
                    Text(
                        text = "Request",
                        color = theme.accent,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }
            }
            if (revealed) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(text = body, color = theme.paperText, fontSize = 14.sp, lineHeight = 20.sp)
            }
        }
    }
}

@Composable
private fun QuestionSection(theme: NewToolTheme, case: ToolCaseDto, game: AudioGameState) {
    val step = case.steps?.firstOrNull() ?: return
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "السؤال",
            color = theme.onDark,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp
        )
        Spacer(modifier = Modifier.height(8.dp))
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            DecisionOptions(
                theme = theme,
                step = step,
                onAnswered = { correct -> game.recordAnswer(correct) },
                onNext = { game.finish() }
            )
        }
    }
}

private const val BADGE_LISTENER_MAX = 10
private const val BADGE_CLINICAL_EAR_MAX = 20

private fun audioBadgeLabel(solved: Int): String = when {
    solved == 0 -> "مستمع"
    solved < BADGE_LISTENER_MAX -> "طبيب يستمع"
    solved < BADGE_CLINICAL_EAR_MAX -> "أذن سريرية"
    else -> "خبير الاستماع"
}
