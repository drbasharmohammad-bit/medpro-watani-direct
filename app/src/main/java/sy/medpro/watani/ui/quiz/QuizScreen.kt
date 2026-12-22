package sy.medpro.watani.ui.quiz
import sy.medpro.watani.ui.library.libLine

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.QuestionDto
import sy.medpro.watani.data.QuizSectionSpan
import sy.medpro.watani.data.UworldEnrichDto
import sy.medpro.watani.data.UworldStatsDto
import sy.medpro.watani.data.WataniRepository
import sy.medpro.watani.data.getCorrectIndices
import sy.medpro.watani.data.safeOptionTexts
import sy.medpro.watani.ui.explanation.explanationContentOf
import sy.medpro.watani.ui.explanation.explanationKeyOf
import sy.medpro.watani.ui.explanation.rememberExplanationState
import sy.medpro.watani.ui.notify.SensorQuizSignal
import sy.medpro.watani.ui.theme.GirlCelebrationPetals
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.featuredCardBackground
import sy.medpro.watani.ui.theme.systemReduceMotion
import sy.medpro.watani.ui.theme.wataniDarkTheme
import sy.medpro.watani.ui.theme.wataniGirlTheme


@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
// 1.2.74: the 11 params ARE the screen (content + callbacks + the
// optional enrichment / stats / retry); the screen is one entry
// point and its params are its contract.
@Suppress("LongParameterList")
fun QuizScreen(
    title: String,
    questions: List<QuestionDto>,
    onBack: () -> Unit,
    sourcePath: String? = null,
    subjectName: String? = null,
    ltr: Boolean = false,
    // «دورة كاملة» (1.2.26): per-subject spans of an assembled
    // full-dawra quiz. Empty (the default) for every ordinary quiz —
    // the screen then renders and records exactly as before.
    sections: List<QuizSectionSpan> = emptyList(),
    onOpenConceptUnit: (String) -> Unit = {},
    // UWorld enrichment (1.2.63): responder statistics + original
    // figures per question id. Empty (the default) for every other
    // bank — those quizzes render exactly as before.
    enrichment: Map<String, UworldEnrichDto> = emptyMap(),
    // Solve-rate stats (DESIGN.md §3.3 B2): live gateway aggregates
    // per question id — national + university + UWorld alike. Merged
    // over the enrichment in the question list (gateway stats win
    // when present); empty means no gateway row for any question.
    questionStats: Map<String, UworldStatsDto> = emptyMap(),
    // 1.2.70 O5: retry for the EMPTY-quiz state (a topic/session
    // missing from the downloaded envelope). Null (the default)
    // keeps the plain message for quizzes with no section behind
    // them; bank quizzes pass a re-download of their section.
    onRetrySection: (() -> Unit)? = null
) {
    BackHandler(onBack = onBack)
    val session = rememberQuizSessionState(
        questions, sourcePath, subjectName, title,
        // «اختبر نفسك» on EVERY question screen (owner's order).
        selfTestAvailable = true
    )
    QuizInitEffect(session)
    QuizRestoreEffect(session)
    QuizScrollPositionEffect(session)
    QuizPersistEffect(session)
    QuizTimerEffect(session, questions)
    QuizExitSyncEffect(session)
    // 1.2.81: راحة العينين انتقلت إلى الإعدادات («الإشعارات
    // والتذكير») وتشتغل على مستوى التطبيق كله من MainActivity —
    // لا حالة ولا مؤقت ولا زر عين هنا بعد اليوم.

    QuizScreenScaffold(
        session = session,
        args = QuizScreenArgs(title, questions, sections, ltr, enrichment, questionStats),
        meta = QuizScreenMeta(sourcePath, subjectName),
        callbacks = QuizScreenCallbacks(onBack, onOpenConceptUnit, onRetrySection)
    )
    ShakeReportHost(session, questions, QuizItemMeta(sourcePath, subjectName, title, ltr))
}

/**
 * هزّ الهاتف أثناء سؤال (نظام الحساسات 2026-12-14): يفتح
 * تأكيداً أولاً — لا بلاغ بالغلط أبداً — والتأكيد يفتح
 * حوار الإبلاغ المعتاد للسؤال الظاهر الآن، وإرساله يبقى
 * بيد الطالب وحده. كما يعلن لنظام الحساسات أن سؤالاً
 * مفتوحاً حتى تُؤجَّل تنبيهات العين والوضعية لبعد الإجابة.
 */
@Composable
private fun ShakeReportHost(
    session: QuizSessionState,
    questions: List<QuestionDto>,
    meta: QuizItemMeta
) {
    androidx.compose.runtime.DisposableEffect(Unit) {
        SensorQuizSignal.quizVisible = true
        onDispose { SensorQuizSignal.quizVisible = false }
    }
    val shakeRequests = SensorQuizSignal.shakeReportRequests
    val initialRequests = remember { shakeRequests }
    var confirmVisible by remember { mutableStateOf(false) }
    var reportVisible by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(shakeRequests) {
        if (shakeRequests > initialRequests && !confirmVisible && !reportVisible) {
            confirmVisible = true
        }
    }
    val currentIndex = session.lastVisibleQuestionKey
        ?.let { session.keys.questionKeys.indexOf(it) }
        ?.takeIf { it >= 0 }
        ?: session.keys.displayOrder.firstOrNull()
        ?: 0
    val currentQuestion = questions.getOrNull(currentIndex)
    if (confirmVisible && currentQuestion != null) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmVisible = false },
            title = { Text("إبلاغ عن هذا السؤال؟", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
            text = {
                Text(
                    "هزّيت الموبايل — بدك تبلّغ عن السؤال الظاهر الآن؟ " +
                        "ما بينبعت شي إلا إذا أكّدت وأرسلت بنفسك.",
                    fontSize = 14.sp
                )
            },
            confirmButton = {
                androidx.compose.material3.TextButton(
                    onClick = { confirmVisible = false; reportVisible = true }
                ) { Text("إبلاغ") }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(
                    onClick = { confirmVisible = false }
                ) { Text("إلغاء") }
            }
        )
    }
    if (reportVisible && currentQuestion != null) {
        QuestionReportDialog(
            feedback = questionFeedbackContextOf(
                currentQuestion,
                currentIndex,
                meta,
                sy.medpro.watani.data.ShareLinks.subjectLabel(
                    meta.subjectName, meta.sourcePath, meta.title
                )
            ),
            onDismiss = { reportVisible = false }
        )
    }
}

/**
 * «دورة كاملة» (1.2.26): subject separator inside an assembled
 * full-dawra sitting — a plain burgundy band (no thick frames).
 */
@Composable
internal fun DawraSectionHeader(subjectName: String, count: Int) {
    Surface(
        color = brandInk(),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = subjectName,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = Color.White
            )
            Text(
                text = "$count سؤال",
                fontSize = 12.sp,
                color = Color.White.copy(alpha = 0.95f)
            )
        }
    }
}


/**
 * Per-span (answered, correct) counts for [DawraResultsCard],
 * extracted so the card itself stays a flat composition (and
 * under the detekt complexity threshold): a question counts as
 * answered only when it was actually graded (F-08).
 */
private fun dawraSpanCounts(
    sections: List<QuizSectionSpan>,
    questions: List<QuestionDto>,
    selectedAnswers: Map<Int, Int>
): List<Triple<String, Int, Int>> = sections.map { span ->
    var answered = 0
    var correct = 0
    for (index in span.startIndex until (span.startIndex + span.count)) {
        val question = questions.getOrNull(index)
        val selected = selectedAnswers[index]
        val correctIndices = if (question != null && selected != null) {
            getCorrectIndices(question, question.options ?: emptyList())
        } else {
            emptyList()
        }
        if (selected != null && correctIndices.isNotEmpty()) {
            answered++
            if (correctIndices.contains(selected)) correct++
        }
    }
    Triple(span.subjectName, answered, correct)
}

/**
 * «دورة كاملة» (1.2.26): the sitting's end card — the total result
 * plus the per-subject distribution, computed live from the same
 * answers and the same grading rule as the rest of the screen
 * (F-08: a question whose key does not resolve is never graded, so
 * it counts in neither the correct nor the graded total).
 */
@Composable
internal fun DawraResultsCard(
    sections: List<QuizSectionSpan>,
    questions: List<QuestionDto>,
    selectedAnswers: Map<Int, Int>,
    // 1.2.93 «اختبر نفسك»: while ON the result stays hidden too.
    solutionHidden: Boolean = false
) {
    val rows = remember(sections, questions, selectedAnswers) {
        dawraSpanCounts(sections, questions, selectedAnswers)
    }
    val totalAnswered = rows.sumOf { it.second }
    val totalCorrect = rows.sumOf { it.third }
    // 1.2.67 Girl celebration: this card is the sitting's END
    // surface — in Girl mode, the moment every question of the
    // sitting is answered, one bounded burst of petals falls over
    // the card (result surface only, never while solving; system
    // reduce-motion honoured like every Girl motion).
    val girl = wataniGirlTheme()
    val totalQuestions = sections.sumOf { it.count }
    val allAnswered = totalQuestions > 0 && totalAnswered >= totalQuestions
    val cardContext = LocalContext.current
    val reduceMotion = remember { systemReduceMotion(cardContext) }
    Box(modifier = Modifier.fillMaxWidth()) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                "نتيجة الدورة حسب المادة",
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = brandInk()
            )
            Spacer(modifier = Modifier.height(8.dp))
            if (solutionHidden) {
                Text(
                    "نتيجتك مخفية بوضع «اختبر نفسك» — طفّيه من فوق الشاشة لتشوفها.",
                    fontSize = 13.sp,
                    color = brandInk()
                )
            } else {
            DawraResultRows(rows)
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                "المجموع: $totalCorrect صحيحة من $totalAnswered مُجابة",
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = brandInk()
            )
            }
        }
    }
    if (girl && !solutionHidden) {
        GirlCelebrationPetals(
            trigger = allAnswered && !reduceMotion,
            modifier = Modifier.matchParentSize()
        )
    }
    }
}


@Composable
internal fun ExplanationTabChip(
    text: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) MaroonPrimary else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (selected) MaroonPrimary else libLine()
        ),
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable { onClick() }
    ) {
        Box(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = text,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = if (selected) Color.White else brandInk()
            )
        }
    }
}




/**
 * 1.2.100 answer feedback: wrong vibrates lightly (always, no
 * switch), correct bursts maroon/gold confetti. «اختبر نفسك» and
 * exam sittings reveal nothing, so neither fires while the
 * solution is hidden. Returns (celebration trigger, tap handler).
 */
@Composable
private fun rememberAnswerFeedback(
    questionId: String?,
    questionNumber: Int,
    isAnswered: Boolean,
    solutionHidden: Boolean,
    correctIndices: List<Int>,
    onOptionSelected: (Int) -> Unit
): Pair<Int, (Int) -> Unit> {
    val context = LocalContext.current
    var celebrationTrigger by remember(questionId, questionNumber) {
        androidx.compose.runtime.mutableIntStateOf(0)
    }
    val reduceMotion = remember { systemReduceMotion(context) }
    val handler: (Int) -> Unit = { optionIndex ->
        if (!isAnswered && !solutionHidden && correctIndices.isNotEmpty()) {
            if (optionIndex in correctIndices) {
                if (!reduceMotion) celebrationTrigger++
            } else {
                vibrateWrongAnswer(context)
            }
        }
        onOptionSelected(optionIndex)
    }
    return celebrationTrigger to handler
}

private data class QuestionCardDerived(
    val safeOptions: List<String>,
    val structuredContent: sy.medpro.watani.ui.explanation.ExplanationContent?,
    val explanationState: sy.medpro.watani.ui.explanation.ExplanationUiState
)

@Composable
private fun rememberQuestionCardDerived(
    question: QuestionDto,
    options: List<String>
): QuestionCardDerived {
    // Architectural key rule (Damascus readiness, build 1.2.67):
    // the explanation layer is keyed by text id for the national
    // bank and by NUMERIC qid for the university banks — the UI
    // resolves id-or-qid by text normalization, so a Damascus
    // question binds its record whichever field carries the key.
    val qLookupKey = explanationKeyOf(question.id, question.qid)
    // Unified explanation rule (Nov 2026): a question with a non-blank
    // embedded explanation (shown below from the file itself) never
    // consults the separate explanation layer — the lookup is disabled,
    // so the retired layer can no longer produce a false "failed to
    // load" state or a retry button under an explanation already shown.
    // Structured explanation embedded on the question object itself
    // (build 1.2.3 content waves: why_correct/why_wrong/summary added
    // to section files, dawrat_jami3at first). When present it IS the
    // explanation — the separate layer lookup stays disabled, exactly
    // like the embedded-text rule above.
    val structuredContent = remember(question.id, question.summary, question.whyCorrect, question.whyWrong) {
        explanationContentOf(question.summary, question.whyCorrect, question.whyWrong)
    }
    val explanationState = rememberExplanationState(
        qLookupKey,
        enabled = question.explanation.isNullOrBlank() && structuredContent == null
    )
    // Crash fix 1.2.75 (Bug 1): a null element injected by Moshi
    // into the options list would crash the option row's Text()
    // — sanitize once here so every QuestionCard caller (quiz,
    // mistakes bank) is covered. Indices are preserved (null ->
    // ""), so the positional correctIndices stay aligned.
    val safeOptions = remember(options) { safeOptionTexts(options) }
    return QuestionCardDerived(safeOptions, structuredContent, explanationState)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
// 1.2.74: the 17 params ARE the card (the question + its state +
// the optional enrichment / feedback / callbacks); splitting the
// card would scatter one question across several composables.
@Suppress("LongParameterList")
fun QuestionCard(
    questionNumber: Int,
    question: QuestionDto,
    options: List<String>,
    selectedOption: Int?,
    correctIndices: List<Int>,
    isAnswered: Boolean,
    ruledOutIndices: Set<Int> = emptySet(),
    ltr: Boolean = false,
    timeSpentSeconds: Int? = null,
    subjectLabel: String = "",
    enrichment: UworldEnrichDto? = null,
    conceptUnitId: String? = null,
    // 1.2.74 «إبلاغ» + «ملاحظة صوتية»: null hides both buttons
    // (the mistakes bank calls this card without feedback).
    feedback: QuestionFeedbackContext? = null,
    // 1.2.93 «اختبر نفسك»: hide colours/marks/explanation after
    // answering until the student turns the mode off at the top.
    solutionHidden: Boolean = false,
    // 1.2.93 simulator: inside an exam sitting the student may
    // change his answer before submitting (the solution stays
    // hidden); ordinary quizzes keep the locked first answer.
    allowChangeAnswer: Boolean = false,
    onOpenConceptUnit: (String) -> Unit = {},
    onToggleRuleOut: (Int) -> Unit = {},
    onOptionSelected: (Int) -> Unit
) {
    val context = LocalContext.current
    val girl = wataniGirlTheme()
    val dark = wataniDarkTheme()
    val figureRepo = remember { WataniRepository(context) }
    val derived = rememberQuestionCardDerived(question, options)
    val feedbackState = rememberAnswerFeedback(
        question.id, questionNumber, isAnswered, solutionHidden,
        correctIndices, onOptionSelected
    )
    val celebrationTrigger = feedbackState.first
    val feedbackOptionSelected = feedbackState.second

    Box(modifier = Modifier.fillMaxWidth()) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            QuestionCardGoldStrip()
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                QuestionCardBody(
                    data = QuestionCardBodyData(
                        questionNumber = questionNumber,
                        question = question,
                        options = derived.safeOptions,
                        selectedOption = selectedOption,
                        correctIndices = correctIndices,
                        isAnswered = isAnswered,
                        ruledOutIndices = ruledOutIndices,
                        ltr = ltr,
                        timeSpentSeconds = timeSpentSeconds,
                        subjectLabel = subjectLabel,
                        enrichment = enrichment,
                        conceptUnitId = conceptUnitId,
                        structuredContent = derived.structuredContent,
                        explanationState = derived.explanationState,
                        girl = girl,
                        dark = dark,
                        figureRepo = figureRepo,
                        feedback = feedback,
                        solutionHidden = solutionHidden,
                        allowChangeAnswer = allowChangeAnswer
                    ),
                    optionCallbacks = QuestionOptionCallbacks(onToggleRuleOut, feedbackOptionSelected),
                    onOpenConceptUnit = onOpenConceptUnit
                )
            }
        }
    }
    CorrectAnswerCelebration(
        trigger = celebrationTrigger,
        modifier = Modifier.matchParentSize()
    )
    }
}

/**
 * The enrichment block under a revealed answer (build 1.2.63): how many
 * students answered this question at the source bank, how many of them
 * answered correctly, the difficulty, and the question's original
 * explanation figures. Since build 1.2.65 the stem/attached figures no
 * longer wait for this block — they render with the question itself,
 * above the options, before any answer (the doctor's rule; see
 * QuestionFigures.kt) — so this block draws the explanation figures
 * only, and nothing is drawn twice. There are no videos here, ever.
 * Renders nothing when the record carries neither stats nor figures.
 */
@Composable
internal fun UworldEnrichmentBlock(enrichment: UworldEnrichDto) {
    val context = LocalContext.current
    val repo = remember { WataniRepository(context) }
    val stats = enrichment.stats
    val images = explanationFigureFiles(enrichment)
    if (stats?.peopleTaken == null && images.isEmpty()) return
    Column(modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
        val s = stats
        if (s != null && s.peopleTaken != null) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = "إحصائيات المجاوبين",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = brandInk()
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    val pct = s.percentCorrect
                    Text(
                        text = "أجاب عن هذا السؤال ${s.peopleTaken} طالبًا" +
                            (if (pct != null) " — أجاب صحيحًا $pct٪ منهم" else ""),
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    s.difficulty?.takeIf { it.isNotBlank() }?.let { diff ->
                        val label = when (diff.lowercase()) {
                            "easy" -> "سهل"
                            "medium" -> "متوسط"
                            "hard" -> "صعب"
                            else -> diff
                        }
                        Text(
                            text = "الصعوبة: $label",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
        images.forEach { file ->
            Spacer(modifier = Modifier.height(10.dp))
            UworldFigureImage(
                repo = repo,
                fileName = file,
                contentDescription = EXPLANATION_FIGURE_DESCRIPTION
            )
        }
    }
}

/** Image-only share: renders the spec card, saves it to cacheDir and
 * shares it via FileProvider. The ONLY accompanying text is the
 * channel URL (ShareLinks.FALLBACK_URL) — the question text itself
 * never leaves the app as text. On any rendering/IO failure nothing
 * is shared at all: there is deliberately no text fallback. */
internal fun shareQuestionAsImage(
    context: android.content.Context,
    question: QuestionDto,
    subjectLabel: String
) {
    try {
        val bitmap = sy.medpro.watani.ui.share.ShareCardRenderer.render(context, question, subjectLabel)
        val file = sy.medpro.watani.ui.share.ShareCardRenderer.saveToCache(context, bitmap)
        val uri = androidx.core.content.FileProvider.getUriForFile(
            context, "${context.packageName}.fileprovider", file
        )
        val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(android.content.Intent.EXTRA_STREAM, uri)
            putExtra(android.content.Intent.EXTRA_TEXT, sy.medpro.watani.data.ShareLinks.FALLBACK_URL)
            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(
            android.content.Intent.createChooser(intent, "مشاركة السؤال").apply {
                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        )
    } catch (_: Exception) {
        // F-15: the failure is VISIBLE now (the old code swallowed it
        // and the share tap looked dead). Still no text fallback:
        // image-only sharing is the doctor's rule — nothing is shared
        // on failure, the user is simply told.
        try {
            android.widget.Toast.makeText(context, "تعذّرت مشاركة السؤال — أعد المحاولة.", android.widget.Toast.LENGTH_SHORT).show()
        } catch (_: Exception) { }
    }
}



