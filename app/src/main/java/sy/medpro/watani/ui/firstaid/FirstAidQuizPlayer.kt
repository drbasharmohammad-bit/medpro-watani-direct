package sy.medpro.watani.ui.firstaid

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import sy.medpro.watani.data.FirstAidBankQuestionDto
import sy.medpro.watani.data.FirstAidQuestionDto
import sy.medpro.watani.data.safeOptionTexts
import sy.medpro.watani.ui.theme.FaQuizBorder
import sy.medpro.watani.ui.theme.IvoryGradientStart
import sy.medpro.watani.ui.theme.IvoryGradientWarm
import sy.medpro.watani.ui.theme.NotoKufiFontFamily
import sy.medpro.watani.ui.theme.NotoSansArabicFontFamily

internal const val COUNTDOWN_TICK_MS = 1000L
internal const val MILLIS_PER_SECOND = 1000L

fun FirstAidQuestionDto.toFaQuizItem(sourceIndex: Int): FaQuizItem = FaQuizItem(
    stem = question.orEmpty(),
    // Crash fix 1.2.75 (Bug 1): null option elements injected
    // by Moshi crash the option row's Text() — null -> "".
    options = safeOptionTexts(options),
    correctIndex = correctOptionId,
    explanation = explanation,
    optionExplanations = optionExplanations,
    tag = listOfNotNull(
        discipline?.takeIf { it.isNotBlank() },
        competency?.takeIf { it.isNotBlank() },
        if (vignette == true) "حالة سريرية" else null
    ).joinToString(" · ").ifBlank { null },
    sourceIndex = sourceIndex
)

fun FirstAidBankQuestionDto.toFaQuizItem(sourceIndex: Int): FaQuizItem = FaQuizItem(
    stem = stem.orEmpty(),
    // Crash fix 1.2.75 (Bug 1): same null-option guard as above.
    options = safeOptionTexts(options),
    correctIndex = key?.trim()?.uppercase()?.firstOrNull()
        ?.let { it - 'A' }?.takeIf { it in (options.orEmpty().indices) },
    explanation = explanation,
    optionExplanations = null,
    tag = "سؤال ${n ?: sourceIndex + 1}",
    sourceIndex = sourceIndex
)

/** Exit-check duration: the pack's exitCheck is "timed-mini" with no
 * duration of its own — 5 minutes is the merge plan §3.3 UI constant
 * (one editable constant for the whole section). */
const val FA_EXIT_TIME_SECONDS = 5 * 60

/**
 * The 04-quiz player: instant feedback (correct/wrong colours + the
 * explanation + the per-option «لماذا» from option_explanations),
 * progress bar, optional countdown (exit check). Wrong answers are
 * reported through [onWrong] exactly once per item — the caller wires
 * MistakesBank.recordWrong + FirstAidSrs.enqueueQuizError there
 * (merge phase 6). [onFinish] fires once when the result screen is
 * reached, with (correct, keyedTotal).
 */
// 1.2.75: the 8 params ARE the player (content + the resume key +
// the callbacks); the player is one entry point and its params are
// its contract.
/** The resume write (1.2.75 universal resume): the position is
 * written on every advance and cleared the moment the quiz
 * finishes — a finished quiz re-opens at its first question, like
 * a finished unit re-opens at its home. */
@Composable
private fun FaQuizResumeEffect(resumeKey: String?, index: Int, correctCount: Int, finished: Boolean) {
    val context = LocalContext.current
    LaunchedEffect(index, correctCount, finished) {
        val key = resumeKey
        if (key != null) {
            if (finished) {
                FirstAidExerciseResume.clearQuizPosition(context, key)
            } else {
                FirstAidExerciseResume.recordQuizPosition(context, key, index, correctCount)
            }
        }
    }
}

@Suppress("LongParameterList")
@Composable
fun FirstAidQuizPlayer(
    title: String,
    subtitle: String,
    items: List<FaQuizItem>,
    timedSeconds: Int? = null,
    // 1.2.75 universal resume: when non-null, the question
    // index + correct-so-far are saved on every advance and
    // restored on re-entry (precheck / training / printed-bank
    // tests). Null keeps the old start-at-zero behaviour — the
    // timed exit check passes none on purpose.
    resumeKey: String? = null,
    onWrong: (FaQuizItem) -> Unit = {},
    onFinish: (correct: Int, keyedTotal: Int) -> Unit = { _, _ -> },
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val savedPosition = remember(resumeKey) {
        resumeKey?.let { FirstAidExerciseResume.quizPosition(context, it) }
    }
    // A re-downloaded pack can be shorter than the saved index:
    // the saved place is coerced into the current list, never
    // past its end.
    var index by remember(resumeKey) {
        mutableIntStateOf(
            (savedPosition?.first ?: 0).coerceIn(0, (items.size - 1).coerceAtLeast(0))
        )
    }
    var selected by remember { mutableStateOf<Int?>(null) }
    var correctCount by remember(resumeKey) {
        mutableIntStateOf((savedPosition?.second ?: 0).coerceAtLeast(0))
    }
    var finished by remember { mutableStateOf(false) }
    val remainingState = remember { mutableIntStateOf(timedSeconds ?: 0) }
    var remaining by remainingState

    FaQuizResumeEffect(resumeKey, index, correctCount, finished)

    val keyedTotal = remember(items) { items.count { it.correctIndex != null } }

    FaQuizEffects(
        state = FaQuizEffectState(timedSeconds, finished, remainingState, correctCount, keyedTotal),
        onFinish = onFinish,
        onTimeout = { finished = true }
    )

    Column(modifier = Modifier.fillMaxSize().background(faReadingBackground())) {
        FaScreenHeader(title = title, subtitle = subtitle, onBack = onClose)
        if (finished || items.isEmpty()) {
            FaQuizResult(
                correct = correctCount,
                keyedTotal = keyedTotal,
                total = items.size,
                timedOut = timedSeconds != null && remaining <= 0,
                onClose = onClose
            )
        } else {
            FaQuizPlayColumn(
                item = items[index],
                state = FaPlayState(index, items.size, selected, timedSeconds, remaining),
                onSelect = { optIndex ->
                    selected = optIndex
                    val ci = items[index].correctIndex
                    if (ci != null) {
                        if (optIndex == ci) correctCount++ else onWrong(items[index])
                    }
                },
                onAdvance = {
                    if (index < items.lastIndex) {
                        index++
                        selected = null
                    } else {
                        finished = true
                    }
                }
            )
        }
    }
}

/** The design's feedback card: gold gradient panel with «لماذا الصح»
 * and «لماذا الخطأ» rows sourced from option_explanations, plus the
 * general explanation. Unkeyed items get an honest no-grading note. */
@Composable
internal fun FaFeedbackPanel(item: FaQuizItem, selected: Int) {
    val ci = item.correctIndex
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(19.dp))
            .background(
                if (sy.medpro.watani.ui.theme.wataniDarkTheme()) Brush.linearGradient(listOf(faGoldTint(), faGoldTint()))
                else Brush.linearGradient(listOf(IvoryGradientStart, IvoryGradientWarm))
            )
            .border(1.dp, if (sy.medpro.watani.ui.theme.wataniDarkTheme()) faLine() else FaQuizBorder, RoundedCornerShape(19.dp))
            .padding(horizontal = 15.dp, vertical = 11.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        FaFeedbackVerdict(item, selected)
        if (ci == null) {
            Text(sy.medpro.watani.data.tr("هذا السؤال من البنوك المطبوعة بلا مفتاح مطبوع — يُعرض كما هو بلا تصحيح آلي وبلا تخمين."),
                fontFamily = NotoSansArabicFontFamily,
                fontSize = 12.3.sp, lineHeight = 22.sp, color = faFeedbackInk()
            )
        }
        val whyCorrect = ci?.let { item.optionExplanations?.getOrNull(it) }
        if (!whyCorrect.isNullOrBlank()) {
            FaFeedbackRow(correct = true, text = stripWhyPrefix(whyCorrect))
        }
        if (ci != null && selected != ci) {
            val whyWrong = item.optionExplanations?.getOrNull(selected)
            if (!whyWrong.isNullOrBlank()) {
                FaFeedbackRow(correct = false, text = stripWhyPrefix(whyWrong))
            }
        }
        if (!item.explanation.isNullOrBlank() && ci != null) {
            Text(
                item.explanation,
                fontFamily = NotoSansArabicFontFamily,
                fontSize = 12.3.sp, lineHeight = 22.sp, color = faFeedbackInk()
            )
        } else if (ci == null && !item.explanation.isNullOrBlank()) {
            Text(
                item.explanation,
                fontFamily = NotoSansArabicFontFamily,
                fontSize = 12.3.sp, lineHeight = 22.sp, color = faFeedbackInk()
            )
        }
    }
}

@Composable
private fun FaFeedbackRow(correct: Boolean, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .background(if (correct) FaColors.Green else FaColors.Red),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                if (correct) Icons.Filled.Check else Icons.Filled.Close,
                contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp)
            )
        }
        Text(sy.medpro.watani.data.tr(text), fontFamily = NotoSansArabicFontFamily,
            fontSize = 12.3.sp, lineHeight = 22.sp, color = faFeedbackInk(),
            modifier = Modifier.weight(1f)
        )
    }
}

/** option_explanations entries are prefixed «صحيح:» / «خاطئ:» in the
 * packs; the feedback icons already carry that verdict. */
private fun stripWhyPrefix(raw: String): String =
    raw.trim().removePrefix("صحيح:").removePrefix("خاطئ:").trim()

@Composable
private fun FaQuizResult(
    correct: Int,
    keyedTotal: Int,
    total: Int,
    timedOut: Boolean,
    onClose: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        FaCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(sy.medpro.watani.data.tr("انتهت الجلسة"),
                    fontFamily = NotoKufiFontFamily, fontWeight = FontWeight.Bold,
                    fontSize = 17.sp, color = faHeading()
                )
                if (timedOut) {
                    Text(sy.medpro.watani.data.tr("انتهى الوقت المخصص — سُجّلت نتيجتك كما هي."),
                        fontFamily = NotoSansArabicFontFamily,
                        fontSize = 12.5.sp, color = faRedText()
                    )
                }
                if (keyedTotal > 0) {
                    val pct = (correct * PERCENT_FACTOR) / keyedTotal
                    Text(sy.medpro.watani.data.tr("$correct من $keyedTotal إجابة صحيحة ($pct%)"),
                        fontFamily = NotoKufiFontFamily, fontWeight = FontWeight.ExtraBold,
                        fontSize = 20.sp, color = faAccentText()
                    )
                    FaProgressBar(fraction = correct.toFloat() / keyedTotal.toFloat())
                }
                Text(sy.medpro.watani.data.tr("عدد الأسئلة المعروضة: $total"),
                    fontFamily = NotoSansArabicFontFamily,
                    fontSize = 12.sp, color = faMuted()
                )
            }
        }
        FaPrimaryButton(text = "عودة", onClick = onClose)
    }
}
