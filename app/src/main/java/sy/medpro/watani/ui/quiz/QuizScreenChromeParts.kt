package sy.medpro.watani.ui.quiz

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import android.content.res.Configuration
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
 * 1.2.100 question-screen chrome (owner's phone verdict on the
 * landscape bank screen: the stats/tools panel ate half the
 * screen and the question was squeezed to the side). The chrome
 * is now two slim fixed strips and nothing else:
 *  - the 48dp maroon bar: short title + count, and the tools as
 *    small edge icons (lab values, shuffle, reset);
 *  - one slim stats strip under it: «اختبر نفسك» mini-switch,
 *    done / accuracy / timer / speed as label-over-value cells,
 *    sealed by a thin gold progress hairline.
 * Everything below belongs to the question and its options, in
 * portrait and landscape alike. No side panel, no big cards.
 */
@Composable
internal fun QuizScreenTopBar(
    session: QuizSessionState,
    title: String,
    questionCount: Int,
    sectionsEmpty: Boolean,
    onBack: () -> Unit
) {
    val scope = session.core.scope
    SlimSubBar(
        onBack = onBack,
        actions = {
            IconButton(onClick = { session.showReferenceSheet = true }) {
                Icon(
                    imageVector = Icons.Default.Science,
                    contentDescription = "القيم المخبرية",
                    tint = MaterialTheme.colorScheme.onPrimary
                )
            }
            // Shuffle: same subject, fresh order; answers stay bound
            // to their questions by id. «دورة كاملة» is excluded —
            // its order is the sitting's structure.
            if (sectionsEmpty) {
                IconButton(
                    onClick = {
                        session.questionOrder = if (session.questionOrder == null) {
                            (0 until questionCount).shuffled()
                        } else {
                            null
                        }
                        scope.launch { session.core.listState.animateScrollToItem(0) }
                    }
                ) {
                    Icon(
                        imageVector = Icons.Default.Shuffle,
                        contentDescription = if (session.questionOrder == null) {
                            "خلط الأسئلة"
                        } else {
                            "استعادة الترتيب"
                        },
                        tint = if (session.questionOrder == null) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            GoldAccent
                        }
                    )
                }
            }
            IconButton(onClick = { session.showResetConfirm = true }) {
                Icon(
                    imageVector = Icons.Default.RestartAlt,
                    contentDescription = "إعادة تعيين",
                    tint = MaterialTheme.colorScheme.onPrimary
                )
            }
        }
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SlimBarTitle(
                title,
                maxFontSize = 16.sp,
                minFontSize = 11.sp,
                modifier = Modifier.weight(1f, fill = false)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "$questionCount سؤالاً",
                fontSize = 11.sp,
                color = GoldAccent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** One label-over-value cell of the slim stats strip. */
@Composable
private fun QuizStatCell(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    // Landscape height is precious: label + value on ONE line so
    // both option rows fit under the strip (1.2.100).
    if (LocalConfiguration.current.orientation ==
        Configuration.ORIENTATION_LANDSCAPE
    ) {
        Row(
            modifier = modifier,
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                fontSize = 10.5.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                maxLines = 1
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = value,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = valueColor,
                maxLines = 1
            )
        }
        return
    }
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            fontSize = 9.5.sp,
            lineHeight = 12.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
            maxLines = 1
        )
        Text(
            text = value,
            fontSize = 13.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.Bold,
            color = valueColor,
            maxLines = 1
        )
    }
}

/**
 * The slim stats strip: fixed above the question list (never a
 * list item, never a card), one row in both orientations.
 */
@Composable
internal fun QuizStatsStrip(session: QuizSessionState, totalQuestions: Int) {
    Surface(color = MaterialTheme.colorScheme.surface) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SelfTestMiniSwitch(session)
                VerticalDivider(
                    modifier = Modifier
                        .padding(horizontal = 8.dp)
                        .height(30.dp)
                )
                QuizStatCell(
                    label = "المنجز",
                    value = "${session.selectedAnswers.size}/$totalQuestions",
                    valueColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                QuizStatCell(
                    label = "الدقة",
                    value = if (session.selfTestMode) {
                        "مخفية"
                    } else {
                        "${session.stats.accuracyPercent}٪"
                    },
                    valueColor = if (session.stats.accuracyPercent >= ACCURACY_GOOD_PERCENT) {
                        successInk()
                    } else {
                        brandInk()
                    },
                    modifier = Modifier.weight(1f)
                )
                QuizStatCell(
                    label = "المؤقت",
                    value = "${session.activeQuestionTimerSeconds}ث",
                    valueColor = session.stats.pacerColor,
                    modifier = Modifier.weight(1f)
                )
                QuizStatCell(
                    label = "السرعة",
                    value = "${session.stats.averageSeconds}ث",
                    valueColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
            }
            // Thin gold progress hairline (done / total).
            val fraction = if (totalQuestions > 0) {
                session.selectedAnswers.size.toFloat() / totalQuestions
            } else {
                0f
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(GoldAccent.copy(alpha = 0.18f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction.coerceIn(0f, 1f))
                        .fillMaxHeight()
                        .background(GoldAccent)
                )
            }
            HorizontalDivider(thickness = 0.5.dp)
        }
    }
}

private const val ACCURACY_GOOD_PERCENT = 60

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
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.9f),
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
    callbacks: QuizScreenCallbacks
) {
    // Flush any pending question reports left by an earlier
    // offline submit (pure local read when the outbox is empty).
    val flushContext = LocalContext.current
    LaunchedEffect(Unit) {
        QuestionReportsSync.flushPending(flushContext)
    }
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Scaffold(
            topBar = {
                QuizScreenTopBar(
                    session,
                    args.title,
                    args.questions.size,
                    args.sections.isEmpty(),
                    callbacks.onBack
                )
            }
        ) { padding ->
            if (session.showReferenceSheet) {
                QuickMedicalReferenceModal(onDismiss = { session.showReferenceSheet = false })
            }

            if (session.showResetConfirm) {
                QuizResetDialog(session)
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .background(studySurface())
            ) {
                if (args.questions.isEmpty()) {
                    QuizEmptyState(callbacks.onRetrySection)
                } else {
                    // 1.2.100: the slim stats strip is fixed chrome;
                    // the question list owns every remaining pixel.
                    QuizStatsStrip(session, args.questions.size)
                    // Tablet: the question list is capped at the
                    // reading width (880 dp) and centred. Phones are
                    // unaffected (the cap never binds).
                    CenteredContent(maxWidth = WidthBreakpoints.READING_MAX) {
                        QuizQuestionList(session, args, meta, callbacks)
                    }
                }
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
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        // Items iterate the PRESENTED order (displayOrder =
        // original indices) and are keyed by the ORIGINAL index,
        // so a shuffled sitting keeps every card's state attached
        // to its own question. 1.2.100: no stats-header item —
        // item 0 IS the first question (QuizPositionKeys follows).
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
                    // Solve-rate merge (DESIGN.md §3.3 B2): gateway
                    // stats win when present; UWorld figures are
                    // preserved. A gateway row with no percentage
                    // yet is dropped, falling back to UWorld.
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

        // «دورة كاملة»: the sitting's end card — total + per-subject
        // distribution. Ordinary quizzes never reach this item.
        if (args.sections.isNotEmpty()) {
            item {
                DawraResultsCard(
                    sections = args.sections,
                    questions = args.questions,
                    selectedAnswers = session.selectedAnswers,
                    solutionHidden = session.selfTestMode
                )
            }
        }
    }
}
