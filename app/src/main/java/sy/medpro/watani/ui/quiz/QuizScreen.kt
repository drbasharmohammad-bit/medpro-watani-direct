package sy.medpro.watani.ui.quiz
import sy.medpro.watani.ui.library.libLine

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.StrikethroughS
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import sy.medpro.watani.data.MistakeKeys
import sy.medpro.watani.data.MistakesBank
import sy.medpro.watani.data.OfflineStudyVault
import sy.medpro.watani.data.QuestionDto
import sy.medpro.watani.data.QuizSectionSpan
import sy.medpro.watani.data.UworldEnrichDto
import sy.medpro.watani.data.WataniRepository
import sy.medpro.watani.data.WataniGatewaySync
import sy.medpro.watani.data.findConceptUnit
import sy.medpro.watani.data.getCorrectIndices
import sy.medpro.watani.ui.concepts.rememberConceptUnits
import sy.medpro.watani.ui.SlimSubBar
import sy.medpro.watani.ui.SlimBarTitle
import sy.medpro.watani.ui.reference.QuickMedicalReferenceModal
import sy.medpro.watani.ui.explanation.ExplanationSection
import sy.medpro.watani.ui.explanation.explanationContentOf
import sy.medpro.watani.ui.explanation.ExplanationUiState
import sy.medpro.watani.ui.explanation.explanationKeyOf
import sy.medpro.watani.ui.explanation.rememberExplanationState
import sy.medpro.watani.ui.library.LibColors
import sy.medpro.watani.ui.theme.DarkPrimaryLift
import sy.medpro.watani.ui.theme.ErrorRed
import sy.medpro.watani.ui.theme.GirlAccent
import sy.medpro.watani.ui.theme.GirlCelebrationPetals
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.SuccessGreen
import sy.medpro.watani.ui.theme.WarningAmber
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.errorInk
import sy.medpro.watani.ui.theme.featuredCardBackground
import sy.medpro.watani.ui.theme.studySurface
import sy.medpro.watani.ui.theme.successInk
import sy.medpro.watani.ui.theme.systemReduceMotion
import sy.medpro.watani.ui.theme.wataniDarkTheme
import sy.medpro.watani.ui.theme.wataniGirlTheme
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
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
    // 1.2.70 O5: retry for the EMPTY-quiz state (a topic/session
    // missing from the downloaded envelope). Null (the default)
    // keeps the plain message for quizzes with no section behind
    // them; bank quizzes pass a re-download of their section.
    onRetrySection: (() -> Unit)? = null
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    // «ادرس مع ميد برو» (1.2.13): the downloaded concepts pack, if
    // any. Empty (no pack on device) -> no question gets a concept
    // link and this screen behaves exactly as in 1.2.12.
    val conceptState = rememberConceptUnits()
    val scope = rememberCoroutineScope()
    // Serializes the background tap-time records (1.2.48, item 10b).
    val recordMutex = remember { kotlinx.coroutines.sync.Mutex() }
    LaunchedEffect(Unit) {
        OfflineStudyVault.ensureInitialized(context)
    }
    // F-14: in-progress answers survive process death / activity
    // recreation via rememberSaveable (the quiz is keyed by its
    // question set: a different quiz instance starts clean because
    // the caller composes a fresh screen state per quiz). Previously
    // plain remember{} lost every answer when Android killed the
    // process mid-quiz.
    var selectedAnswers by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(mapOf<Int, Int>()) }
    var ruledOutMap by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(mapOf<Int, Set<Int>>()) }
    var questionTimes by remember { mutableStateOf(mapOf<Int, Int>()) }
    var activeQuestionTimerSeconds by remember { mutableStateOf(0) }
    var highlightKeywords by remember { mutableStateOf(true) }
    var showReferenceSheet by remember { mutableStateOf(false) }
    // 1.2.71 (Dr. Morhaf): the score is DERIVED from the answers,
    // never accumulated — a sitting restored from the progress
    // store (below) recomputes its exact score, where the old
    // accumulated counter restarted at zero after any restore
    // (the latent half of F-14). F-08 semantics are preserved: a
    // question whose key is invalid (empty correctIndices) never
    // counts, exactly as the old guarded increment behaved.
    val score = remember(selectedAnswers, questions) {
        questions.indices.count { index ->
            val selected = selectedAnswers[index]
            selected != null && getCorrectIndices(
                questions[index],
                questions[index].options ?: emptyList()
            ).contains(selected)
        }
    }

    // 1.2.71 (Dr. Morhaf): durable per-quiz progress. The store is
    // keyed by the quiz's identity and, inside it, by each
    // QUESTION's own key (id / qid / stem hash) — never by the
    // presented index — so leaving and returning restores the
    // sitting exactly, a shuffled order cannot rebind an answer
    // to the wrong question, and the UWorld language copies (same
    // question ids, different source paths) stay separate
    // sittings. The restore is SILENT by construction: it only
    // fills state — every vault/mistakes record still happens
    // exclusively inside the tap handler below.
    val quizKey = remember(sourcePath, subjectName, title) {
        sy.medpro.watani.data.QuizProgressKeys.quizKey(sourcePath, subjectName, title)
    }
    val questionKeys = remember(questions) {
        questions.map { question ->
            sy.medpro.watani.data.QuizProgressKeys.questionKey(
                question.id, question.qid, question.text
            )
        }
    }
    var progressRestored by remember { mutableStateOf(false) }
    LaunchedEffect(quizKey) {
        val saved = kotlinx.coroutines.withContext(Dispatchers.IO) {
            sy.medpro.watani.data.QuizProgressStore.load(context, quizKey)
        }
        if (saved != null) {
            // Fill-only merge: an answer given in the moments
            // before the restore landed is never overwritten.
            val mergedAnswers = selectedAnswers.toMutableMap()
            saved.answers.forEach { (qKey, option) ->
                val index = questionKeys.indexOf(qKey)
                if (index >= 0 && index !in mergedAnswers) mergedAnswers[index] = option
            }
            selectedAnswers = mergedAnswers
            val mergedRuledOut = ruledOutMap.toMutableMap()
            saved.ruledOut.forEach { (qKey, indices) ->
                val index = questionKeys.indexOf(qKey)
                if (index >= 0 && index !in mergedRuledOut) mergedRuledOut[index] = indices
            }
            ruledOutMap = mergedRuledOut
        }
        progressRestored = true
    }
    // Persist on every change once the restore has run (saves are
    // gated so the pre-restore empty state can never clobber the
    // stored sitting, and an all-empty state writes nothing — the
    // reset button's clear() is therefore final).
    LaunchedEffect(selectedAnswers, ruledOutMap, progressRestored) {
        if (!progressRestored) return@LaunchedEffect
        if (selectedAnswers.isEmpty() && ruledOutMap.isEmpty()) return@LaunchedEffect
        val answersSnapshot = selectedAnswers
        val ruledOutSnapshot = ruledOutMap
        kotlinx.coroutines.withContext(Dispatchers.IO) {
            sy.medpro.watani.data.QuizProgressStore.save(
                context,
                quizKey,
                sy.medpro.watani.data.QuizProgress(
                    answers = answersSnapshot.entries.associate { (index, option) ->
                        questionKeys[index] to option
                    },
                    ruledOut = ruledOutSnapshot.entries.associate { (index, indices) ->
                        questionKeys[index] to indices
                    }
                )
            )
        }
    }
    // 1.2.71: presented order for the randomise button — a list of
    // ORIGINAL question indices (null = the bank's own order).
    // «دورة كاملة» sittings (sections non-empty) never shuffle:
    // their order is structural, and the button is not rendered.
    var questionOrder by androidx.compose.runtime.saveable.rememberSaveable {
        mutableStateOf<List<Int>?>(null)
    }
    val displayOrder = remember(questions, questionOrder) {
        val order = questionOrder
        if (order == null || order.size != questions.size ||
            order.toSet() != questions.indices.toSet()
        ) {
            questions.indices.toList()
        } else {
            order
        }
    }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    var showResetConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(selectedAnswers.size) {
        activeQuestionTimerSeconds = 0
        if (questions.isNotEmpty() && selectedAnswers.size == questions.size) {
            val user = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser
            if (user != null) {
                scope.launch(Dispatchers.IO) {
                    try {
                        WataniGatewaySync.ensureAndSyncUser(context, user)
                    } catch (_: Exception) {}
                }
            }
        }
        while (true) {
            delay(TICK_MILLIS)
            activeQuestionTimerSeconds++
        }
    }

    // Points sync on quiz exit (Nov 2026 leaderboard fix): the old code
    // synced only when every question was answered, so a partial quiz
    // never moved the leaderboard until the next cold start or full
    // quiz. Leaving a quiz with answers now attempts a push of the
    // current totals too (same idempotent absolute set, same swallowed
    // errors) — since 1.2.15 the attempt passes through the batching
    // gate in WataniGatewaySync, so it reaches the network only when
    // progress changed and the minimum sync interval has passed.
    val latestAnswers by rememberUpdatedState(selectedAnswers)
    DisposableEffect(Unit) {
        onDispose {
            if (latestAnswers.isNotEmpty()) {
                val user = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser
                if (user != null) {
                    val appContext = context.applicationContext
                                        // FIRE-AND-FORGET (1.2.70 M11, unified wording): this launch is
                            // deliberately ownerless — a short, self-contained, fully
                            // try/caught side effect whose result nobody awaits and whose
                            // loss on process death is acceptable (the durable state lives
                            // on disk / is re-driven by the next trigger). Do NOT convert
                            // it into a stored Job unless a caller needs its result or its
                            // cancellation; if it ever grows a result, it moves to a
                            // lifecycle-owned scope instead.
                    CoroutineScope(Dispatchers.IO).launch {
                        try {
                            WataniGatewaySync.ensureAndSyncUser(appContext, user)
                        } catch (_: Exception) {}
                    }
                }
            }
        }
    }

    val averageSeconds = remember(questionTimes) {
        if (questionTimes.isEmpty()) 0 else questionTimes.values.sum() / questionTimes.size
    }
    val accuracyPercent = remember(selectedAnswers, score) {
        if (selectedAnswers.isEmpty()) 0 else (score * PERCENT_FACTOR) / selectedAnswers.size
    }
    val pacerColor by animateColorAsState(
        targetValue = when {
            activeQuestionTimerSeconds < 50 -> SuccessGreen
            activeQuestionTimerSeconds <= 75 -> WarningAmber
            else -> ErrorRed
        },
        label = "pacerColor"
    )

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Scaffold(
            topBar = {
                // Slim chrome (1.2.7): 48dp sub-bar; same title lines and
                // the same two action buttons, just tighter type.
                SlimSubBar(
                    onBack = onBack,
                    actions = {
                        IconButton(onClick = { highlightKeywords = !highlightKeywords }) {
                            Icon(
                                imageVector = Icons.Default.AutoFixHigh,
                                contentDescription = "تظليل الدلالات السريرية",
                                tint = if (highlightKeywords) GoldAccent else MaterialTheme.colorScheme.onPrimary
                            )
                        }
                        IconButton(onClick = { showReferenceSheet = true }) {
                            Icon(
                                imageVector = Icons.Default.Science,
                                contentDescription = "القيم المخبرية والخطوط العلاجية",
                                tint = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                ) {
                    Column {
                        SlimBarTitle("اختبار: $title", maxFontSize = 15.sp, minFontSize = 11.sp)
                        Text(
                            text = "عدد الأسئلة: ${questions.size} • وضع التدريب السريري المتقدم",
                            fontSize = 10.sp,
                            lineHeight = 13.sp,
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                    }
                }
            }
        ) { padding ->
            if (showReferenceSheet) {
                QuickMedicalReferenceModal(onDismiss = { showReferenceSheet = false })
            }

            if (showResetConfirm) {
                AlertDialog(
                    onDismissRequest = { showResetConfirm = false },
                    title = { Text("إعادة تعيين تقدم هذا الاختبار؟") },
                    text = {
                        Text(
                            "ستُمسح إجاباتك وخياراتك المشطوبة المحفوظة في هذا الاختبار فقط " +
                                "وتبدأ من جديد. إحصاءاتك العامة وبنك أخطائك لا يتأثران."
                        )
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                showResetConfirm = false
                                selectedAnswers = emptyMap()
                                ruledOutMap = emptyMap()
                                questionTimes = emptyMap()
                                questionOrder = null
                                scope.launch {
                                    kotlinx.coroutines.withContext(Dispatchers.IO) {
                                        sy.medpro.watani.data.QuizProgressStore.clear(context, quizKey)
                                    }
                                    listState.animateScrollToItem(0)
                                }
                            }
                        ) { Text("إعادة التعيين") }
                    },
                    dismissButton = {
                        TextButton(onClick = { showResetConfirm = false }) { Text("إلغاء") }
                    }
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .background(studySurface())
            ) {
                if (questions.isEmpty()) {
                    // 1.2.70 O5: a DECIDED empty state, not a bare
                    // sentence — it says WHY (the topic/session is
                    // absent from the downloaded copy, e.g. the
                    // section was updated or partially installed)
                    // and offers the fix in place: re-download the
                    // section. Without a retry callback (quizzes
                    // with no section behind them) the explanation
                    // alone renders.
                    Column(
                        modifier = Modifier.fillMaxSize().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            "لا توجد أسئلة متاحة في هذا القسم.",
                            color = MaterialTheme.colorScheme.onBackground,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            "هذا الموضوع أو الجلسة غير موجود في النسخة المحمّلة على جهازك — " +
                                "قد يكون القسم حُدّث أو لم يكتمل تحميله.",
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.75f),
                            fontSize = 13.5.sp,
                            lineHeight = 20.sp
                        )
                        if (onRetrySection != null) {
                            Spacer(modifier = Modifier.height(16.dp))
                            Button(onClick = onRetrySection) {
                                Text("إعادة تحميل القسم")
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        item {
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.Timer, contentDescription = null, tint = pacerColor, modifier = Modifier.size(20.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "مؤقت السؤال: ${activeQuestionTimerSeconds}ث / 75ث",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp,
                                                color = pacerColor
                                            )
                                        }
                                        Surface(
                                            color = brandInk().copy(alpha = 0.1f),
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Text(
                                                text = "متوسط السرعة: ${averageSeconds}ث/سؤال",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = brandInk(),
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(10.dp))

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            "المُنجز: ${selectedAnswers.size} / ${questions.size}",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            "الدقة: $accuracyPercent% ($score صحيحة)",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            color = if (accuracyPercent >= 60) successInk() else brandInk()
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(8.dp))

                                    // FlowRow, not Row (1.2.5 layout-fix
                                    // class): the first chip's label is
                                    // long — a plain Row squeezes chip
                                    // widths on narrow screens.
                                    FlowRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        AssistChip(
                                            onClick = { highlightKeywords = !highlightKeywords },
                                            label = { Text(
                                                if (highlightKeywords) "تظليل الكلمات المفتاحية: مفعل"
                                                else "تفعيل تظليل الكلمات المفتاحية",
                                                fontSize = 11.sp) },
                                            leadingIcon = {
                                                Icon(Icons.Default.Highlight, contentDescription = null, modifier = Modifier.size(16.dp), tint = brandInk())
                                            }
                                        )
                                        AssistChip(
                                            onClick = { showReferenceSheet = true },
                                            label = { Text("القيم المخبرية", fontSize = 11.sp) },
                                            leadingIcon = {
                                                Icon(Icons.Default.Science, contentDescription = null, modifier = Modifier.size(16.dp), tint = brandInk())
                                            }
                                        )
                                        // 1.2.71 (Dr. Morhaf): redo the
                                        // sitting shuffled — same
                                        // subject, fresh order; answers
                                        // stay bound to their questions
                                        // by id. «دورة كاملة» is
                                        // excluded (its order is the
                                        // sitting's structure).
                                        if (sections.isEmpty()) {
                                            AssistChip(
                                                onClick = {
                                                    questionOrder = if (questionOrder == null) {
                                                        questions.indices.shuffled()
                                                    } else {
                                                        null
                                                    }
                                                    scope.launch { listState.animateScrollToItem(0) }
                                                },
                                                label = { Text(if (questionOrder == null) "خلط الأسئلة" else "استعادة الترتيب", fontSize = 11.sp) },
                                                leadingIcon = {
                                                    Icon(Icons.Default.Shuffle, contentDescription = null, modifier = Modifier.size(16.dp), tint = brandInk())
                                                }
                                            )
                                        }
                                        // 1.2.71 (Dr. Morhaf): reset
                                        // THIS quiz only — its saved
                                        // progress is wiped and the
                                        // screen zeroes; vault stats
                                        // and the mistakes bank are
                                        // not touched.
                                        AssistChip(
                                            onClick = { showResetConfirm = true },
                                            label = { Text("إعادة تعيين", fontSize = 11.sp) },
                                            leadingIcon = {
                                                Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp), tint = brandInk())
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        // 1.2.71: items iterate the PRESENTED order
                        // (displayOrder = original indices) and are
                        // keyed by the ORIGINAL index, so a shuffled
                        // sitting keeps every card's state (open
                        // explanation included) attached to its own
                        // question. Everything inside still works on
                        // the original index: answers, timers, the
                        // mistakes bank's indexInFile and the dawra
                        // spans are index-true by construction.
                        itemsIndexed(
                            displayOrder,
                            key = { _, originalIndex -> originalIndex }
                        ) { displayPosition, originalIndex ->
                            val question = questions[originalIndex]
                            val index = originalIndex
                            val options = question.options ?: emptyList()
                            val selectedOption = selectedAnswers[index]
                            val isAnswered = selectedOption != null
                            val correctIndices = getCorrectIndices(question, options)
                            val ruledOutSet = ruledOutMap[index] ?: emptySet()
                            val timeTaken = questionTimes[index]
                            // «دورة كاملة» (1.2.26): in an assembled
                            // full-dawra quiz each question keeps its
                            // OWN subject — for the share-card label,
                            // the vault record and the mistakes bank —
                            // instead of the sitting's title. Ordinary
                            // quizzes carry no sections and keep the
                            // legacy values unchanged.
                            val spanStart = sections.firstOrNull { it.startIndex == index }
                            val sectionSubject = if (sections.isNotEmpty()) {
                                sections.firstOrNull { index in it }?.subjectName
                            } else null
                            val cardSubjectLabel = sectionSubject
                                ?: sy.medpro.watani.data.ShareLinks.subjectLabel(
                                    subjectName, sourcePath, title
                                )
                            // «شرح فكرة هالسؤال» (1.2.13): match this
                            // question's topic — the quiz title (the
                            // topic it was opened from) plus any topic
                            // strings the question itself carries —
                            // against the downloaded concept units by
                            // normalized exact text match. No match ->
                            // null -> no link is rendered at all.
                            val conceptUnit = remember(
                                conceptState.units, subjectName, title,
                                question.id, question.topics
                            ) {
                                if (conceptState.units.isEmpty()) {
                                    null
                                } else {
                                    val candidates = listOf(title) +
                                        question.topics.orEmpty()
                                            .mapNotNull { it as? String }
                                    findConceptUnit(
                                        conceptState.units, subjectName, candidates
                                    )
                                }
                            }

                            Column {
                                if (spanStart != null) {
                                    DawraSectionHeader(
                                        subjectName = spanStart.subjectName,
                                        count = spanStart.count
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))
                                }
                            QuestionCard(
                                questionNumber = displayPosition + 1,
                                question = question,
                                options = options,
                                ltr = ltr,
                                selectedOption = selectedOption,
                                correctIndices = correctIndices,
                                isAnswered = isAnswered,
                                ruledOutIndices = ruledOutSet,
                                highlightKeywords = highlightKeywords,
                                timeSpentSeconds = timeTaken,
                                subjectLabel = cardSubjectLabel,
                                enrichment = question.id?.let { enrichment[it] },
                                conceptUnitId = conceptUnit?.id,
                                onOpenConceptUnit = onOpenConceptUnit,
                                onToggleRuleOut = { optIdx ->
                                    if (!isAnswered) {
                                        val currentSet = ruledOutMap[index] ?: emptySet()
                                        val updatedSet = if (currentSet.contains(optIdx)) currentSet - optIdx else currentSet + optIdx
                                        ruledOutMap = ruledOutMap.toMutableMap().apply { put(index, updatedSet) }
                                    }
                                },
                                onOptionSelected = { optionIndex ->
                                    if (!isAnswered) {
                                        val newAnswers = selectedAnswers.toMutableMap()
                                        newAnswers[index] = optionIndex
                                        selectedAnswers = newAnswers
                                        questionTimes = questionTimes.toMutableMap().apply {
                                            put(index, activeQuestionTimerSeconds.coerceAtLeast(1))
                                        }
                                        // F-08: an empty correctIndices means the
                                        // question's key is invalid — the tap is
                                        // shown as selected above, but the question
                                        // is never graded, scored, or recorded.
                                        if (correctIndices.isNotEmpty()) {
                                            val isCor = correctIndices.contains(optionIndex)
                                            // 1.2.71: no score++ here anymore —
                                            // the score is derived from
                                            // selectedAnswers above, so a
                                            // restored sitting recomputes it.
                                            val correctText = options.getOrNull(correctIndices.firstOrNull() ?: 0) ?: ""
                                            val selectedText = options.getOrNull(optionIndex) ?: ""
                                            // Optimistic persistence (1.2.48,
                                            // item 10b): the selection, the
                                            // grading and the score are
                                            // already on screen above; the
                                            // two local records below used
                                            // to do their disk work INSIDE
                                            // this tap handler. They now
                                            // write on IO under a mutex —
                                            // serial because
                                            // recordQuestionAttempt is a
                                            // read-modify-write on shared
                                            // stats, exactly as the old
                                            // main-thread order guaranteed.
                                            scope.launch(Dispatchers.IO) {
                                            recordMutex.withLock {
                                            OfflineStudyVault.recordQuestionAttempt(
                                                context = context,
                                                subjectTitle = sectionSubject ?: title,
                                                questionId = question.id ?: "${title}_${index + 1}",
                                                questionText = question.text ?: "",
                                                selectedOptionText = selectedText,
                                                correctOptionText = correctText,
                                                explanation = question.explanation ?: "",
                                                isCorrect = isCor
                                            )
                                            // بنك أخطائي (1.2.5): the SAME central
                                            // grading point also files a wrong
                                            // answer — with its full re-askable
                                            // payload — into the personal
                                            // mistakes bank for spaced review.
                                            // This one hook covers every bank
                                            // that renders through QuizScreen
                                            // (questions/, questions_en/,
                                            // dawrat_jami3at/, uworld/). The
                                            // bank is local-only; grading and
                                            // scoring above are untouched.
                                            if (!isCor) {
                                                val (mbBank, mbFile) = MistakeKeys.bankOf(sourcePath, title)
                                                MistakesBank.recordWrong(
                                                    context = context,
                                                    bank = mbBank,
                                                    file = mbFile,
                                                    questionId = question.id,
                                                    indexInFile = index,
                                                    subject = sectionSubject ?: subjectName ?: title,
                                                    stem = question.text ?: "",
                                                    options = options,
                                                    correctIndex = correctIndices.first(),
                                                    explanation = question.explanation ?: "",
                                                    whyCorrect = question.whyCorrect,
                                                    whyWrong = question.whyWrong,
                                                    summary = question.summary,
                                                    ltr = ltr
                                                )
                                            }
                                            }
                                            }
                                        }
                                    }
                                }
                            )
                            }
                        }

                        // «دورة كاملة» (1.2.26): the sitting's end
                        // card — total + per-subject distribution.
                        // Ordinary quizzes never reach this item.
                        if (sections.isNotEmpty()) {
                            item {
                                DawraResultsCard(
                                    sections = sections,
                                    questions = questions,
                                    selectedAnswers = selectedAnswers
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * «دورة كاملة» (1.2.26): subject separator inside an assembled
 * full-dawra sitting — a plain burgundy band (no thick frames).
 */
@Composable
private fun DawraSectionHeader(subjectName: String, count: Int) {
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
                color = Color.White.copy(alpha = 0.85f)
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
        val question = questions.getOrNull(index) ?: continue
        val selected = selectedAnswers[index] ?: continue
        val correctIndices = getCorrectIndices(question, question.options ?: emptyList())
        if (correctIndices.isEmpty()) continue
        answered++
        if (correctIndices.contains(selected)) correct++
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
private fun DawraResultsCard(
    sections: List<QuizSectionSpan>,
    questions: List<QuestionDto>,
    selectedAnswers: Map<Int, Int>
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
            rows.forEach { (subjectName, answered, correct) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(subjectName, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    val pct = if (answered > 0) (correct * PERCENT_FACTOR) / answered else 0
                    Text(
                        "$correct صحيحة من $answered مُجابة ($pct%)",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                "المجموع: $totalCorrect صحيحة من $totalAnswered مُجابة",
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = brandInk()
            )
        }
    }
    if (girl) {
        GirlCelebrationPetals(
            trigger = allAnswered && !reduceMotion,
            modifier = Modifier.matchParentSize()
        )
    }
    }
}

@Composable
private fun ExplanationTabChip(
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuestionCard(
    questionNumber: Int,
    question: QuestionDto,
    options: List<String>,
    selectedOption: Int?,
    correctIndices: List<Int>,
    isAnswered: Boolean,
    ruledOutIndices: Set<Int> = emptySet(),
    highlightKeywords: Boolean = true,
    ltr: Boolean = false,
    timeSpentSeconds: Int? = null,
    subjectLabel: String = "",
    enrichment: UworldEnrichDto? = null,
    conceptUnitId: String? = null,
    onOpenConceptUnit: (String) -> Unit = {},
    onToggleRuleOut: (Int) -> Unit = {},
    onOptionSelected: (Int) -> Unit
) {
    val context = LocalContext.current
    // Girl mode (1.2.66): the models' selected-option treatment
    // (deep-rose tint + border + radio). Read once here — the option
    // rows below are built in a non-composable loop.
    val girl = wataniGirlTheme()
    val dark = wataniDarkTheme()
    val figureRepo = remember { WataniRepository(context) }
    val shareScope = rememberCoroutineScope()
    // Account binding: favorites live per account, never in one shared store.
    val favUid = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid
    val favPrefsName = if (favUid.isNullOrBlank()) "watani_favorites" else "watani_favorites_$favUid"
    val favPrefs = remember(favUid) { context.getSharedPreferences(favPrefsName, android.content.Context.MODE_PRIVATE) }
    var favList by remember(favUid) { mutableStateOf(favPrefs.getStringSet("fav_list", emptySet()) ?: emptySet()) }
    val qId = question.id ?: question.text ?: "سؤال $questionNumber"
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
    // «إظهار الشرح» (doctor's order, build 1.2.3): after answering,
    // NOTHING of the explanation shows automatically — a single button
    // reveals all of it (embedded text, structured fields, layer
    // content) inline in this card's natural scroll column: no text
    // clipping, no capped height, no nested scroll.
    // 1.2.71 companion fix (Morhaf investigation): the open state
    // was a plain remember inside a keyless lazy item — scrolling
    // the card off destroyed it and the explanation collapsed.
    // Saveable state + the caller's item keys keep it attached to
    // its question for the whole session.
    var showExplanation by androidx.compose.runtime.saveable.rememberSaveable(question.id) { mutableStateOf(false) }
    // «الزبدة» tabs (build 1.2.10, doctor's final order 13 Nov 2026):
    // when the question carries a zubda field — its existing تجميعة
    // block, split out of the merged explanation string by the content
    // builders with zero content change — the revealed explanation area
    // opens with a «الشرح» | «الزبدة» tab row side by side. الشرح is
    // the default and renders exactly what rendered before; الزبدة
    // swaps the zubda text into the same card area. A question with no
    // zubda shows NO tab row at all and behaves exactly as in 1.2.9
    // (the same no-content-no-card rule, one level up).
    var explanationTab by androidx.compose.runtime.saveable.rememberSaveable(question.id) { mutableStateOf(0) }
    val hasZubda = !question.zubda.isNullOrBlank()
    val isFav = favList.contains(qId)

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        color = brandInk(),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "سؤال $questionNumber",
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            shareScope.launch(Dispatchers.IO) {
                                shareQuestionAsImage(context, question, subjectLabel)
                            }
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = "مشاركة السؤال",
                            tint = brandInk(),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    IconButton(
                        onClick = {
                            val next = if (isFav) favList - qId else favList + qId
                            favPrefs.edit().putStringSet("fav_list", next).apply()
                            favList = next
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = if (isFav) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = "إضافة للمفضلة",
                            tint = if (isFav) Color.Red else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    if (timeSpentSeconds != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "زمن الحل: ${timeSpentSeconds}ث",
                                fontSize = 11.sp,
                                color = brandInk(),
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    if (!question.session.isNullOrEmpty()) {
                        Surface(
                            color = brandInk().copy(alpha = 0.1f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = question.session,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = brandInk()
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            val rawStem = question.text ?: ""
            val highlightCard = featuredCardBackground()
            val highlightInk = brandInk()
            val styledStem = remember(rawStem, highlightKeywords, highlightCard, highlightInk) {
                if (highlightKeywords) buildHighlightedClinicalStem(rawStem, highlightCard, highlightInk)
                else AnnotatedString(rawStem)
            }

            // English-bank mode (questions_en/): stems and options render
            // LTR; the card chrome and the (Arabic) explanation below
            // stay RTL.
            CompositionLocalProvider(LocalLayoutDirection provides if (ltr) LayoutDirection.Ltr else LocalLayoutDirection.current) {
            Text(
                text = styledStem,
                fontSize = 16.sp,
                lineHeight = 26.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )

            // Question figures (build 1.2.65, the doctor's rule): a
            // figure the question itself carries (stem/attached
            // positions) is part of the question — it renders here,
            // above the options, BEFORE any answer. Pure explanation
            // figures stay below, in the enrichment block under the
            // revealed answer (see QuestionFigures.kt).
            QuestionAreaFigures(figureRepo, enrichment)

            Spacer(modifier = Modifier.height(14.dp))

            options.forEachIndexed { optIndex, optionText ->
                val isSelected = selectedOption == optIndex
                val isCorrectOpt = correctIndices.contains(optIndex)
                val isRuledOut = ruledOutIndices.contains(optIndex) && !isAnswered


                // Identity border language (items 4+5): a thin line
                // border (#EFE6DA) by default; colour appears ONLY as
                // functional state — gold/maroon for the selection,
                // semantic green #2E7D5B for correct, quiet red for
                // wrong — at 1.5.dp so the state stays legible.
                val borderColor = when {
                    isAnswered && isCorrectOpt -> LibColors.Green
                    isAnswered && isSelected && !isCorrectOpt -> ErrorRed
                    isSelected && girl -> GirlAccent.copy(alpha = 0.55f)
                    // 1.2.67 night palette: raw maroon measured 1.25:1
                    // on the dark surface — the selection state was
                    // nearly invisible; dark takes the lifted burgundy.
                    isSelected && dark -> DarkPrimaryLift
                    isSelected -> LibColors.Maroon
                    else -> libLine()
                }
                val borderWidth = when {
                    isAnswered && isCorrectOpt -> 1.5.dp
                    isAnswered && isSelected && !isCorrectOpt -> 1.5.dp
                    isSelected -> 1.5.dp
                    else -> 1.dp
                }

                val backgroundColor = when {
                    isAnswered && isCorrectOpt -> LibColors.Green.copy(alpha = 0.10f)
                    isAnswered && isSelected && !isCorrectOpt -> ErrorRed.copy(alpha = 0.10f)
                    isSelected && girl -> GirlAccent.copy(alpha = 0.10f)
                    else -> MaterialTheme.colorScheme.surface
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = backgroundColor,
                    border = BorderStroke(borderWidth, borderColor),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .alpha(if (isRuledOut) RULED_OUT_ALPHA else 1f)
                        .clickable(enabled = !isAnswered) { onOptionSelected(optIndex) }
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(
                                selected = isSelected,
                                onClick = null,
                                colors = RadioButtonDefaults.colors(
                                    selectedColor = if (girl) GirlAccent else MaterialTheme.colorScheme.primary
                                )
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = optionText,
                                modifier = Modifier.weight(1f),
                                fontSize = 15.sp,
                                style = LocalTextStyle.current.copy(
                                    textDecoration = if (isRuledOut) TextDecoration.LineThrough else TextDecoration.None
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )

                            if (!isAnswered) {
                                IconButton(
                                    onClick = { onToggleRuleOut(optIndex) },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isRuledOut) Icons.Default.Undo else Icons.Default.StrikethroughS,
                                        contentDescription = "شطب واستبعاد الخيار",
                                        tint = if (isRuledOut) brandInk() else MaterialTheme.colorScheme.onSurface.copy(alpha = RULED_OUT_ALPHA),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            } else {
                                // UWorld enrichment (1.2.63): the share of
                                // responders who picked this option, shown
                                // once the question is answered.
                                val choicePct = enrichment?.stats?.choicePercents?.getOrNull(optIndex)
                                if (choicePct != null) {
                                    Text(
                                        text = "$choicePct٪",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                }
                                if (isCorrectOpt) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = LibColors.Green)
                                } else if (isSelected) {
                                    Icon(Icons.Default.Error, contentDescription = null, tint = errorInk())
                                }
                            }
                        }
                    }
                }
            }
            }

            // «شرح فكرة هالسؤال» (1.2.13): a plain text link under the
            // options, shown only when this question's topic matched a
            // downloaded «ادرس مع ميد برو» unit. Uncovered topics (and
            // devices with no concepts pack) render nothing here.
            if (!conceptUnitId.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onOpenConceptUnit(conceptUnitId) }
                        .padding(horizontal = 6.dp, vertical = 6.dp)
                ) {
                    Icon(
                        Icons.Default.MenuBook,
                        contentDescription = null,
                        tint = brandInk(),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "شرح فكرة هالسؤال",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = brandInk(),
                        style = LocalTextStyle.current.copy(
                            textDecoration = TextDecoration.Underline
                        )
                    )
                }
            }

            AnimatedVisibility(
                visible = isAnswered,
                enter = expandVertically(animationSpec = tween(EXPLANATION_EXPAND_MS)) + fadeIn(),
                exit = shrinkVertically(animationSpec = tween(EXPLANATION_COLLAPSE_MS)) + fadeOut()
            ) {
                Column {
                    Spacer(modifier = Modifier.height(12.dp))
                    val layerPresent = explanationState as? ExplanationUiState.Present
                    val hasExplanation = !question.explanation.isNullOrBlank() ||
                        structuredContent != null || layerPresent != null
                    if (hasExplanation && !showExplanation) {
                        // «إظهار الشرح» — the only explanation element
                        // shown until the student taps it. A question
                        // with NO explanation never reaches this branch
                        // (hasExplanation false): no button, and the
                        // card below keeps its fallback line as before.
                        OutlinedButton(
                            onClick = { showExplanation = true },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, if (dark) DarkPrimaryLift else MaroonPrimary),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = if (dark) DarkPrimaryLift else MaroonPrimary)
                        ) {
                            Text("إظهار الشرح", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                    } else {
                    // «الشرح» | «الزبدة» tab row (1.2.10): rendered only
                    // when this question actually carries a zubda text.
                    // Both contents live in this same natural scroll
                    // column — no capped heights, no nested scroll — so
                    // swapping tabs can never clip or trap the text.
                    if (hasZubda) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ExplanationTabChip(
                                text = "الشرح",
                                selected = explanationTab == 0,
                                modifier = Modifier.weight(1f)
                            ) { explanationTab = 0 }
                            ExplanationTabChip(
                                text = "الزبدة",
                                selected = explanationTab == 1,
                                modifier = Modifier.weight(1f)
                            ) { explanationTab = 1 }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                    }
                    if (explanationTab == 1 && hasZubda) {
                    // The zubda card: the question's تجميعة text verbatim
                    // (it arrives in the zubda field), in the same card
                    // chrome as the explanation card.
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = EXPLANATION_CARD_TINT_ALPHA),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = question.zubda ?: "",
                            fontSize = 14.sp,
                            lineHeight = 22.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                    } else {
                    // Dr. Bashar's rule (13 Nov 2026): a question with NO
                    // explanation shows NO explanation card at all — the
                    // old generic fallback line («الإجابة المعتمدة موضحة…»)
                    // is gone. The card renders only with real text.
                    if (!question.explanation.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = EXPLANATION_CARD_TINT_ALPHA),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.MenuBook, contentDescription = null, tint = brandInk(), modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "الشرح السريري والتوضيح المرجعي:",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = brandInk()
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = question.explanation ?: "",
                                fontSize = 14.sp,
                                lineHeight = 22.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    }
                    if (showExplanation) {
                        structuredContent?.let { ExplanationSection(content = it) }
                        layerPresent?.let { ExplanationSection(content = it.content) }
                    }
                    }
                    }
                    when (val ex = explanationState) {
                        // Present is rendered above, behind the
                        // «إظهار الشرح» button; only the load states
                        // remain here.
                        is ExplanationUiState.Present -> Unit
                        // Spinner only when this question actually HAS an
                        // explanation (13 Nov rule): explanation-less
                        // questions never show a loading arrow.
                        ExplanationUiState.Loading -> if (hasExplanation) Box(
                            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = brandInk()
                            )
                        } else Unit
                        is ExplanationUiState.Failed -> Column(
                            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                "تعذر تحميل الشرح — تحقق من الاتصال وحاول مجددًا.",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.error
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            OutlinedButton(
                                border = BorderStroke(1.dp, if (dark) DarkPrimaryLift else MaroonPrimary),
                                shape = MaterialTheme.shapes.medium,
                                onClick = ex.retry
                            ) {
                                Text("إعادة تحميل الشرح", fontSize = 13.sp)
                            }
                        }
                        ExplanationUiState.Absent, ExplanationUiState.Idle -> Unit
                    }
                    // UWorld enrichment (1.2.63): responder statistics
                    // and the source's original figures, revealed with
                    // the explanation (or at once when the question has
                    // no explanation to reveal).
                    if (showExplanation || !hasExplanation) {
                        enrichment?.let { UworldEnrichmentBlock(enrichment = it) }
                    }
                }
            }
        }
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
private fun UworldEnrichmentBlock(enrichment: UworldEnrichDto) {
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
private fun shareQuestionAsImage(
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



private fun buildHighlightedClinicalStem(
    text: String,
    highlightBg: Color,
    highlightInk: Color
): AnnotatedString {
    val clinicalPatterns = Regex(
        "(\\d+[./]?\\d*\\s*(?:سنة|عاماً|عام|أشهر|يوم|ساعة|ملم زئبقي|ملغ/دل|غ/دل|mEq/L|mg/dL|mmHg|°C|%)|" +
            "ألم|حاد|مزمن|إيلام|ترفع حروري|حمى|يرقان|صدمة|هبوط ضغط|تسرع قلب|ضيق نفس|تشنج|اختلاج|نزف|حامل|رضيع|طفل)"
    )
    return buildAnnotatedString {
        append(text)
        clinicalPatterns.findAll(text).forEach { match ->
            addStyle(
                style = SpanStyle(
                    // Keyword highlight: featured container family (was pale yellow) — no-yellow rule.
                    // 1.2.62: colors are passed in dark-aware by the caller
                    // (featuredCardBackground + brandInk), so the highlight
                    // is not an ivory patch inside dark-mode stems.
                    background = highlightBg,
                    color = highlightInk,
                    fontWeight = FontWeight.Bold
                ),
                start = match.range.first,
                end = match.range.last + 1
            )
        }
    }
}
