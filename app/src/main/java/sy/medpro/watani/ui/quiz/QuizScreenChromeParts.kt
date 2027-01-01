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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Language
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
    SlimSubBar(
        onBack = onBack,
        actions = { QuizTopBarActions(session, questionCount, sectionsEmpty) }
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SlimBarTitle(
                title,
                maxFontSize = 16.sp,
                minFontSize = 11.sp,
                modifier = Modifier.weight(1f, fill = false)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(text = sy.medpro.watani.data.tr("$questionCount سؤالاً"),
                fontSize = 11.sp,
                color = GoldAccent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}


@Composable
private fun QuizTopBarActions(
    session: QuizSessionState,
    questionCount: Int,
    sectionsEmpty: Boolean
) {
    val scope = session.core.scope
    IconButton(onClick = { session.showReferenceSheet = true }) {
        Icon(
            imageVector = Icons.Default.Science,
            contentDescription = sy.medpro.watani.data.tr("القيم المخبرية"),
            tint = MaterialTheme.colorScheme.onPrimary
        )
    }
    // Shuffle: same subject, fresh order; answers stay bound to
    // their questions by id. «دورة كاملة» is excluded — its order
    // is the sitting's structure.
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
            contentDescription = sy.medpro.watani.data.tr("إعادة تعيين"),
            tint = MaterialTheme.colorScheme.onPrimary
        )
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
            Text(text = sy.medpro.watani.data.tr(label),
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
        Text(text = sy.medpro.watani.data.tr(label),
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
                QuizStatsCells(session, totalQuestions)
            }
            QuizProgressHairline(session, totalQuestions)
            HorizontalDivider(thickness = 0.5.dp)
        }
    }
}


@Composable
private fun androidx.compose.foundation.layout.RowScope.QuizStatsCells(
    session: QuizSessionState,
    totalQuestions: Int
) {
    SelfTestMiniSwitch(session)
    VerticalDivider(
        modifier = Modifier
            .padding(horizontal = 8.dp)
            .height(30.dp)
    )
    QuizStatCell(
        label = sy.medpro.watani.data.tr("المنجز"),
        value = "${session.selectedAnswers.size}/$totalQuestions",
        valueColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.weight(1f)
    )
    QuizStatCell(
        label = sy.medpro.watani.data.tr("الدقة"),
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
        label = sy.medpro.watani.data.tr("وقت الجلسة"),
        value = sy.medpro.watani.data.QuizTimingMath
            .formatSession(session.sessionTimerSeconds),
        valueColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.weight(1f)
    )
    QuizStatCell(
        label = sy.medpro.watani.data.tr("متوسط السؤال"),
        value = session.stats.averageSeconds?.let { "${it}ث" } ?: "—",
        valueColor = session.stats.pacerColor,
        modifier = Modifier.weight(1f)
    )
}

/** Thin gold progress hairline (done / total). */
@Composable
private fun QuizProgressHairline(session: QuizSessionState, totalQuestions: Int) {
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
}

private const val ACCURACY_GOOD_PERCENT = 60

/**
 * UWorld question-language bar: one labelled row in the fixed
 * chrome under the stats strip. The student picks the language
 * before reading the first question; the row never overlays the
 * timer, the stats, or any question, in either orientation.
 */
@Composable
internal fun UworldLanguageBar(langAr: Boolean, onToggleLang: (Boolean) -> Unit) {
    val landscape = LocalConfiguration.current.orientation ==
        Configuration.ORIENTATION_LANDSCAPE
    Surface(color = MaterialTheme.colorScheme.surface) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = 16.dp,
                        vertical = if (landscape) 4.dp else 8.dp
                    ),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Language,
                        contentDescription = null,
                        tint = brandInk(),
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = sy.medpro.watani.data.tr("لغة السؤال"),
                        fontFamily = sy.medpro.watani.ui.theme.ThmanyahFontFamily,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = brandInk(),
                        maxLines = 1
                    )
                }
                UworldLangToggle(langAr = langAr, onToggleLang = onToggleLang)
            }
            HorizontalDivider(thickness = 0.5.dp)
        }
    }
}

@Composable
internal fun QuizResetDialog(session: QuizSessionState) {
    val context = session.core.context
    val scope = session.core.scope
    AlertDialog(
        onDismissRequest = { session.showResetConfirm = false },
        title = { Text(sy.medpro.watani.data.tr("إعادة تعيين تقدم هذا الاختبار؟")) },
        text = {
            Text(sy.medpro.watani.data.tr("ستُمسح إجاباتك وخياراتك المشطوبة المحفوظة في هذا الاختبار فقط " +
                    "وتبدأ من جديد. إحصاءاتك العامة وبنك أخطائك لا يتأثران."))
        },
        confirmButton = {
            TextButton(
                onClick = {
                    session.showResetConfirm = false
                    session.selectedAnswers = emptyMap()
                    session.ruledOutMap = emptyMap()
                    session.questionTimes = emptyMap()
                    session.questionPartialTimes = emptyMap()
                    session.sessionClock.reset(
                        android.os.SystemClock.elapsedRealtime(),
                        running = session.isResumed
                    )
                    session.sessionTimerSeconds = 0
                    session.activeQuestionIndex = null
                    session.lastAnsweredIndex = null
                    activateQuizQuestion(session, 0)
                    session.questionOrder = null
                    session.revealedSolutions = emptySet()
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
            ) { Text(sy.medpro.watani.data.tr("إعادة التعيين")) }
        },
        dismissButton = {
            TextButton(onClick = { session.showResetConfirm = false }) { Text(sy.medpro.watani.data.tr("إلغاء")) }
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
        Text(sy.medpro.watani.data.tr("لا توجد أسئلة متاحة في هذا القسم."),
            color = MaterialTheme.colorScheme.onBackground,
            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
            fontSize = 16.sp
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(sy.medpro.watani.data.tr("هذا الموضوع أو الجلسة غير موجود في النسخة المحمّلة على جهازك — " +
                "قد يكون القسم حُدّث أو لم يكتمل تحميله."),
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.9f),
            fontSize = 13.5.sp,
            lineHeight = 20.sp
        )
        if (onRetrySection != null) {
            Spacer(modifier = Modifier.height(16.dp))
            Button(onClick = onRetrySection) {
                Text(sy.medpro.watani.data.tr("إعادة تحميل القسم"))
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
    val questionStats: Map<String, UworldStatsDto> = emptyMap(),
    // UWorld language bar state (null = no English sidecar, no bar).
    val uworldLangAr: Boolean? = null,
    val onUworldLangChange: (Boolean) -> Unit = {}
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
    CompositionLocalProvider(LocalLayoutDirection provides sy.medpro.watani.data.AppLanguage.layoutDirection()) {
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
                    // UWorld language lives in the fixed chrome,
                    // directly under the stats strip and above the
                    // first question — visible, labelled, and never
                    // floating over the timer or the question.
                    args.uworldLangAr?.let { langAr ->
                        UworldLanguageBar(langAr, args.onUworldLangChange)
                    }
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
