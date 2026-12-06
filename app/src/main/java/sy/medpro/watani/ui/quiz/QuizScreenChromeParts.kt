package sy.medpro.watani.ui.quiz

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import sy.medpro.watani.data.QuestionDto
import sy.medpro.watani.data.QuestionReportsSync
import sy.medpro.watani.data.QuizSectionSpan
import sy.medpro.watani.data.UworldEnrichDto
import sy.medpro.watani.data.UworldStatsDto
import sy.medpro.watani.ui.CenteredContent
import sy.medpro.watani.ui.SlimBarTitle
import sy.medpro.watani.ui.SlimSubBar
import sy.medpro.watani.ui.WidthBreakpoints
import sy.medpro.watani.ui.reference.QuickMedicalReferenceModal
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.studySurface
import sy.medpro.watani.ui.theme.successInk

/**
 * Batch 5.4: QuizScreen chrome children (top bar, dialogs, empty
 * state, stats header) extracted verbatim from the host; they read
 * and mutate the sitting through [QuizSessionState] only.
 */
@Composable
internal fun QuizScreenTopBar(
    session: QuizSessionState,
    title: String,
    questionCount: Int,
    onBack: () -> Unit,
    eyeProtection: EyeProtectionState
) {
    // Slim chrome (1.2.7): 48dp sub-bar; same title lines and
    // the same action buttons, just tighter type.
    SlimSubBar(
        onBack = onBack,
        actions = {
            IconButton(onClick = { session.highlightKeywords = !session.highlightKeywords }) {
                Icon(
                    imageVector = Icons.Default.AutoFixHigh,
                    contentDescription = "تظليل الدلالات السريرية",
                    tint = if (session.highlightKeywords) GoldAccent else MaterialTheme.colorScheme.onPrimary
                )
            }
            IconButton(onClick = { session.showReferenceSheet = true }) {
                Icon(
                    imageVector = Icons.Default.Science,
                    contentDescription = "القيم المخبرية والخطوط العلاجية",
                    tint = MaterialTheme.colorScheme.onPrimary
                )
            }
            // 1.2.77 «حماية العينين» (20-20-20): toggle in the top
            // bar, so it is visible in every section and every quiz.
            EyeProtectionButton(eyeProtection)
        }
    ) {
        Column {
            SlimBarTitle("اختبار: $title", maxFontSize = 15.sp, minFontSize = 11.sp)
            Text(
                text = "عدد الأسئلة: $questionCount • وضع التدريب السريري المتقدم",
                fontSize = 10.sp,
                lineHeight = 13.sp,
                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun QuizResetDialog(session: QuizSessionState) {
    val context = session.core.context
    val scope = session.core.scope
    AlertDialog(
        onDismissRequest = { session.showResetConfirm = false },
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
                    session.showResetConfirm = false
                    session.selectedAnswers = emptyMap()
                    session.ruledOutMap = emptyMap()
                    session.questionTimes = emptyMap()
                    session.questionOrder = null
                    // 1.2.75: the saved scroll position goes with
                    // the answers — without this the persist effect
                    // would re-save the old position into the
                    // freshly cleared record on the next change.
                    session.lastVisibleQuestionKey = null
                    scope.launch {
                        kotlinx.coroutines.withContext(Dispatchers.IO) {
                            sy.medpro.watani.data.QuizProgressStore.clear(context, session.keys.quizKey)
                        }
                        session.core.listState.animateScrollToItem(0)
                    }
                }
            ) { Text("إعادة التعيين") }
        },
        dismissButton = {
            TextButton(onClick = { session.showResetConfirm = false }) { Text("إلغاء") }
        }
    )
}

@Composable
internal fun QuizEmptyState(onRetrySection: (() -> Unit)?) {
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
            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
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
}

@Composable
internal fun QuizStatsHeader(
    session: QuizSessionState,
    totalQuestions: Int,
    sectionsEmpty: Boolean
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            QuizTimerRow(session)
            Spacer(modifier = Modifier.height(10.dp))
            QuizProgressRow(session, totalQuestions)
            Spacer(modifier = Modifier.height(8.dp))
            QuizChipsRow(session, totalQuestions, sectionsEmpty)
        }
    }
}

@Composable
internal fun QuizTimerRow(session: QuizSessionState) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Timer, contentDescription = null, tint = session.stats.pacerColor, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "مؤقت السؤال: ${session.activeQuestionTimerSeconds}ث / 75ث",
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                fontSize = 13.sp,
                color = session.stats.pacerColor
            )
        }
        Surface(
            color = brandInk().copy(alpha = 0.1f),
            shape = RoundedCornerShape(8.dp)
        ) {
            Text(
                text = "متوسط السرعة: ${session.stats.averageSeconds}ث/سؤال",
                fontSize = 12.sp,
                fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                color = brandInk(),
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
internal fun QuizProgressRow(session: QuizSessionState, totalQuestions: Int) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            "المُنجز: ${session.selectedAnswers.size} / $totalQuestions",
            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            "الدقة: ${session.stats.accuracyPercent}% (${session.keys.score} صحيحة)",
            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
            fontSize = 13.sp,
            color = if (session.stats.accuracyPercent >= 60) successInk() else brandInk()
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun QuizChipsRow(
    session: QuizSessionState,
    totalQuestions: Int,
    sectionsEmpty: Boolean
) {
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
            onClick = { session.highlightKeywords = !session.highlightKeywords },
            label = { Text(
                if (session.highlightKeywords) "تظليل الكلمات المفتاحية: مفعل"
                else "تفعيل تظليل الكلمات المفتاحية",
                fontSize = 11.sp) },
            leadingIcon = {
                Icon(Icons.Default.Highlight, contentDescription = null, modifier = Modifier.size(16.dp), tint = brandInk())
            }
        )
        AssistChip(
            onClick = { session.showReferenceSheet = true },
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
        if (sectionsEmpty) {
            QuizShuffleChip(session, totalQuestions)
        }
        // 1.2.71 (Dr. Morhaf): reset
        // THIS quiz only — its saved
        // progress is wiped and the
        // screen zeroes; vault stats
        // and the mistakes bank are
        // not touched.
        AssistChip(
            onClick = { session.showResetConfirm = true },
            label = { Text("إعادة تعيين", fontSize = 11.sp) },
            leadingIcon = {
                Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp), tint = brandInk())
            }
        )
    }
}

@Composable
internal fun QuizShuffleChip(session: QuizSessionState, totalQuestions: Int) {
    val scope = session.core.scope
    AssistChip(
        onClick = {
            session.questionOrder = if (session.questionOrder == null) {
                (0 until totalQuestions).shuffled()
            } else {
                null
            }
            scope.launch { session.core.listState.animateScrollToItem(0) }
        },
        label = { Text(if (session.questionOrder == null) "خلط الأسئلة" else "استعادة الترتيب", fontSize = 11.sp) },
        leadingIcon = {
            Icon(Icons.Default.Shuffle, contentDescription = null, modifier = Modifier.size(16.dp), tint = brandInk())
        }
    )
}

internal class QuizScreenArgs(
    val title: String,
    val questions: List<QuestionDto>,
    val sections: List<QuizSectionSpan>,
    val ltr: Boolean,
    val enrichment: Map<String, UworldEnrichDto>,
    // Solve-rate stats (DESIGN.md §3.3 B2): live gateway aggregates per
    // question id. Merged over the enrichment below (gateway stats win
    // when present); empty means no gateway row for any question.
    val questionStats: Map<String, UworldStatsDto> = emptyMap()
)

internal class QuizScreenMeta(
    val sourcePath: String?,
    val subjectName: String?
)

internal class QuizScreenCallbacks(
    val onBack: () -> Unit,
    val onOpenConceptUnit: (String) -> Unit,
    val onRetrySection: (() -> Unit)?
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun QuizScreenScaffold(
    session: QuizSessionState,
    args: QuizScreenArgs,
    meta: QuizScreenMeta,
    callbacks: QuizScreenCallbacks,
    eyeProtection: EyeProtectionState
) {
    // 1.2.74: flush any pending question reports left by an
    // earlier offline submit. The flush is a pure local read
    // when the outbox is empty (no network at all), so opening
    // a quiz costs nothing when nothing is pending. Voice notes
    // are local-only (owner correction 15:06, 5 Dec 2026) and
    // never flush to the server, so there is no voice flush here.
    val flushContext = LocalContext.current
    LaunchedEffect(Unit) {
        QuestionReportsSync.flushPending(flushContext)
    }
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        // 1.2.77: the eye-break overlay is a Box sibling ON TOP of
        // the Scaffold (not a navigation destination) — it covers
        // the top bar too, and the sitting underneath is untouched.
        Box(modifier = Modifier.fillMaxSize()) {
            Scaffold(
                topBar = {
                    QuizScreenTopBar(session, args.title, args.questions.size, callbacks.onBack, eyeProtection)
                }
            ) { padding ->
                if (session.showReferenceSheet) {
                    QuickMedicalReferenceModal(onDismiss = { session.showReferenceSheet = false })
                }

                if (session.showResetConfirm) {
                    QuizResetDialog(session)
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .background(studySurface())
                ) {
                    if (args.questions.isEmpty()) {
                        QuizEmptyState(callbacks.onRetrySection)
                    } else {
                        // Tablet 1.2.75: the question list is capped at
                        // the reading width (880 dp) and centred — on a
                        // wide tablet the lines no longer stretch past
                        // ~800 dp. Phones are unaffected (cap never binds).
                        CenteredContent(maxWidth = WidthBreakpoints.READING_MAX) {
                            QuizQuestionList(session, args, meta, callbacks)
                        }
                    }
                }
            }
            if (eyeProtection.isBreakVisible) {
                EyeProtectionBreakOverlay(eyeProtection)
            }
        }
    }
}

@Composable
internal fun QuizQuestionList(
    session: QuizSessionState,
    args: QuizScreenArgs,
    meta: QuizScreenMeta,
    callbacks: QuizScreenCallbacks
) {
    LazyColumn(
        state = session.core.listState,
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item {
            QuizStatsHeader(session, args.questions.size, args.sections.isEmpty())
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
            session.keys.displayOrder,
            key = { _, originalIndex -> originalIndex }
        ) { displayPosition, originalIndex ->
            QuizQuestionItem(
                session = session,
                args = QuizItemArgs(
                    question = args.questions[originalIndex],
                    displayPosition = displayPosition,
                    index = originalIndex,
                    sections = args.sections,
                    // Solve-rate merge (DESIGN.md §3.3 B2): gateway stats
                    // win when present (this app's own numbers: seed poll
                    // + collected answers), UWorld figures are preserved
                    // (their images ride along). A gateway row with no
                    // percentage yet (< 10 attempts) is dropped here, so
                    // the block never shows "أجاب N طالبًا" with no
                    // percentage — it falls back to the UWorld record.
                    enrichmentOne = args.questions[originalIndex].id?.let { id ->
                        val gateway = args.questionStats[id]?.takeIf { it.percentCorrect != null }
                        val uworld = args.enrichment[id]
                        when {
                            gateway != null -> UworldEnrichDto(stats = gateway, images = uworld?.images)
                            else -> uworld
                        }
                    }
                ),
                meta = QuizItemMeta(meta.sourcePath, meta.subjectName, args.title, args.ltr),
                onOpenConceptUnit = callbacks.onOpenConceptUnit
            )
        }

        // «دورة كاملة» (1.2.26): the sitting's end
        // card — total + per-subject distribution.
        // Ordinary quizzes never reach this item.
        if (args.sections.isNotEmpty()) {
            item {
                DawraResultsCard(
                    sections = args.sections,
                    questions = args.questions,
                    selectedAnswers = session.selectedAnswers
                )
            }
        }
    }
}
