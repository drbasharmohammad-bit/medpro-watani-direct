package sy.medpro.watani.ui.newtools

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Science
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.theme.MaroonInk

/**
 * حالات سريرية صوتية — investigations (each with its −5 cost
 * on its face) and the question with instant scored feedback
 * (split from AudioCaseSections for file length).
 */

/** Investigations: each card carries its −5 cost; requesting reveals the result. */
@Composable
internal fun AudioInvestigationsSection(theme: NewToolTheme, game: AudioCaseGame) {
    val investigations = game.case.investigations.orEmpty()
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(text = sy.medpro.watani.data.tr("الاستقصاءات"),
            color = theme.onDark,
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(text = sy.medpro.watani.data.tr("اطلب ما تحتاجه فقط — كل استقصاء يخصم ${game.investigationCost} نقاط " +
                "من نتيجتك فوراً. يمكنك المتابعة دون أي استقصاء."),
            color = theme.mutedOnDark,
            fontSize = 13.sp,
            lineHeight = 19.sp
        )
        Spacer(modifier = Modifier.height(16.dp))
        if (investigations.isEmpty()) {
            AudioCard(theme = theme) {
                Text(text = sy.medpro.watani.data.tr("لا استقصاءات في هذه الحالة — تابع إلى السؤال."),
                    color = theme.paperText,
                    fontSize = 14.sp
                )
            }
        }
        investigations.forEachIndexed { index, investigation ->
            InvestigationCard(
                theme = theme,
                game = game,
                index = index,
                title = investigation.title ?: "",
                body = investigation.body ?: ""
            )
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
// One cohesive Compose layout; splitting it would scatter one visual unit.
@Suppress("LongParameterList", "LongMethod")
private fun InvestigationCard(
    theme: NewToolTheme,
    game: AudioCaseGame,
    index: Int,
    title: String,
    body: String
) {
    val revealed = index in game.requested
    val canRequest = AudioCaseLogic.canRequestInvestigation(
        index, game.requested, game.answered
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(4.dp, RoundedCornerShape(AUDIO_CARD_RADIUS), clip = false)
            .clip(RoundedCornerShape(AUDIO_CARD_RADIUS))
            .background(if (revealed) theme.paper else theme.surfaceVariant)
            .border(
                1.dp,
                if (revealed) {
                    theme.gold.copy(alpha = 0.65f)
                } else {
                    theme.outline.copy(alpha = 0.35f)
                },
                RoundedCornerShape(AUDIO_CARD_RADIUS)
            )
            .clickable(enabled = canRequest) { game.requestInvestigation(index) }
            .padding(18.dp)
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(
                            if (revealed) theme.gold else theme.paper
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Science,
                        contentDescription = null,
                        tint = if (revealed) MaroonInk else theme.accent,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Box(modifier = Modifier.weight(1f)) {
                    CompositionLocalProvider(
                        LocalLayoutDirection provides LayoutDirection.Ltr
                    ) {
                        Text(text = sy.medpro.watani.data.tr(title),
                            color = theme.paperText,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                    }
                }
                InvestigationCostBadge(theme = theme, game = game, revealed = revealed)
            }
            AnimatedVisibility(
                visible = revealed,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column {
                    Spacer(modifier = Modifier.height(14.dp))
                    Box(
                        modifier = Modifier.fillMaxWidth().height(1.dp)
                            .background(theme.gold.copy(alpha = 0.5f))
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    CompositionLocalProvider(
                        LocalLayoutDirection provides LayoutDirection.Ltr
                    ) {
                        Text(
                            text = body,
                            color = theme.paperText,
                            fontSize = 15.sp,
                            lineHeight = 22.sp
                        )
                    }
                }
            }
            if (!revealed) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(text = sy.medpro.watani.data.tr(if (game.answered) {
                        "لم تُطلب — أُغلقت بعد الإجابة"
                    } else {
                        "اضغط لطلب النتيجة — تُخصم ${game.investigationCost} نقاط فوراً"
                    }),
                    color = theme.mutedOnDark,
                    fontSize = 13.sp
                )
            }
        }
    }
}

/** «−5 نقاط» before requesting, «خُصم 5 ✓» after. */
@Composable
private fun InvestigationCostBadge(
    theme: NewToolTheme,
    game: AudioCaseGame,
    revealed: Boolean
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (revealed) theme.good.copy(alpha = 0.16f) else theme.accent
            )
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(text = sy.medpro.watani.data.tr(if (revealed) {
                "خُصم ${game.investigationCost} ✓"
            } else {
                "−${game.investigationCost} نقاط"
            }),
            color = if (revealed) theme.paperText else Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp
        )
    }
}

/**
 * The question: lettered options, instant scored feedback
 * (صح/خطأ + النقاط المكتسبة), then the explanation. The
 * selection lives in the game session, so leaving and
 * returning shows the answered state — never a fresh question.
 */
@Composable
internal fun AudioQuestionSection(theme: NewToolTheme, game: AudioCaseGame) {
    val step = game.case.steps?.firstOrNull() ?: return
    val options = step.options.orEmpty()
    val correct = step.correctIndex ?: -1
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(text = sy.medpro.watani.data.tr("السؤال"),
            color = theme.onDark,
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(text = sy.medpro.watani.data.tr(if (game.answered) {
                "أجبت عن هذا السؤال — يمكنك مراجعة الشرح والرجوع للسرد والاستقصاءات."
            } else {
                "إجابة صحيحة تمنحك ${game.reachablePoints} نقطة " +
                    "(بعد خصم الاستقصاءات). اختر إجابة واحدة."
            }),
            color = theme.mutedOnDark,
            fontSize = 13.sp,
            lineHeight = 19.sp
        )
        Spacer(modifier = Modifier.height(16.dp))
        AudioCard(theme = theme) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(
                    text = step.question ?: "",
                    color = theme.paperText,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    lineHeight = 24.sp
                )
            }
        }
        Spacer(modifier = Modifier.height(14.dp))
        options.forEachIndexed { index, option ->
            QuestionOptionCard(
                theme = theme,
                game = game,
                index = index,
                option = option,
                isCorrect = index == correct
            )
            Spacer(modifier = Modifier.height(10.dp))
        }
        if (game.answered) {
            AnswerFeedback(theme = theme, game = game)
        }
    }
}

@Composable
// One cohesive Compose layout; splitting it would scatter one visual unit.
@Suppress("LongParameterList", "LongMethod", "CyclomaticComplexMethod")
private fun QuestionOptionCard(
    theme: NewToolTheme,
    game: AudioCaseGame,
    index: Int,
    option: String,
    isCorrect: Boolean
) {
    val isSelected = game.selectedOption == index
    val bg = when {
        game.answered && isCorrect -> theme.good
        game.answered && isSelected -> theme.danger
        else -> theme.paper
    }
    val fg = if (game.answered && (isCorrect || isSelected)) {
        Color.White
    } else {
        theme.paperText
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(3.dp, RoundedCornerShape(16.dp), clip = false)
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .border(
                1.dp,
                if (game.answered && (isCorrect || isSelected)) {
                    bg
                } else {
                    theme.outline.copy(alpha = 0.35f)
                },
                RoundedCornerShape(16.dp)
            )
            .clickable(enabled = !game.answered) { game.recordAnswer(index) }
            .padding(horizontal = 16.dp, vertical = 15.dp)
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(
                            if (game.answered && (isCorrect || isSelected)) {
                                Color.White.copy(alpha = 0.25f)
                            } else {
                                theme.surfaceVariant
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = ('A' + index).toString(),
                        color = if (game.answered && (isCorrect || isSelected)) {
                            Color.White
                        } else {
                            theme.accent
                        },
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = option,
                    color = fg,
                    fontSize = 15.sp,
                    lineHeight = 21.sp,
                    modifier = Modifier.weight(1f)
                )
                if (game.answered && isCorrect) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = sy.medpro.watani.data.tr("الإجابة الصحيحة"),
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                } else if (game.answered && isSelected) {
                    Icon(
                        imageVector = Icons.Default.Cancel,
                        contentDescription = sy.medpro.watani.data.tr("إجابتك غير صحيحة"),
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    }
}

/** Instant result banner + explanation, right under the options. */
@Composable
// One cohesive Compose layout; splitting it would scatter one visual unit.
@Suppress("LongMethod")
private fun AnswerFeedback(theme: NewToolTheme, game: AudioCaseGame) {
    val correct = game.answeredCorrect == true
    val step = game.case.steps?.firstOrNull()
    Spacer(modifier = Modifier.height(6.dp))
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AUDIO_CARD_RADIUS))
            .background(
                if (correct) theme.good.copy(alpha = 0.15f) else theme.danger.copy(alpha = 0.12f)
            )
            .border(
                1.dp,
                if (correct) theme.good else theme.danger,
                RoundedCornerShape(AUDIO_CARD_RADIUS)
            )
            .padding(18.dp)
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (correct) {
                        Icons.Default.CheckCircle
                    } else {
                        Icons.Default.Cancel
                    },
                    contentDescription = null,
                    tint = if (correct) theme.good else theme.danger,
                    modifier = Modifier.size(28.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(text = sy.medpro.watani.data.tr(if (correct) {
                        "إجابة صحيحة ✓  +${game.earnedPoints} نقطة"
                    } else {
                        "إجابة غير صحيحة — 0 نقطة"
                    }),
                    color = theme.paperText,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp
                )
            }
            if (!correct) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(text = sy.medpro.watani.data.tr(if (game.isPractice) {
                        "الإجابة الصحيحة مظللة بالأخضر أعلاه — هذه إعادة تدريب."
                    } else {
                        "سُجّلت في «أخطائي» للمراجعة — الإجابة الصحيحة مظللة بالأخضر أعلاه."
                    }),
                    color = theme.mutedOnDark,
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )
            }
            step?.why?.takeIf { it.isNotBlank() }?.let { why ->
                Spacer(modifier = Modifier.height(14.dp))
                Text(text = sy.medpro.watani.data.tr("لماذا؟"),
                    color = theme.accent,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
                Spacer(modifier = Modifier.height(6.dp))
                CompositionLocalProvider(
                    LocalLayoutDirection provides LayoutDirection.Ltr
                ) {
                    Text(
                        text = why,
                        color = theme.paperText,
                        fontSize = 15.sp,
                        lineHeight = 22.sp
                    )
                }
            }
        }
    }
}

