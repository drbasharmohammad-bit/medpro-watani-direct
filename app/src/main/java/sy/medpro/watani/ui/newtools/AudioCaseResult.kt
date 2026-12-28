package sy.medpro.watani.ui.newtools

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * حالات سريرية صوتية — the result stage and stage navigation
 * buttons (split from AudioCaseSections for file length).
 */

/**
 * The result: earned points large, the full breakdown, the
 * case summary, and the three exits — another case, review my
 * mistakes, replay. Recording already happened exactly once
 * in [AudioCaseGame.finish].
 */
@Composable
// One cohesive Compose layout; splitting it would scatter one visual unit.
@Suppress("LongParameterList", "LongMethod")
internal fun AudioResultSection(
    theme: NewToolTheme,
    game: AudioCaseGame,
    onAnother: () -> Unit,
    onMistakes: () -> Unit,
    onReplay: () -> Unit
) {
    val correct = game.answeredCorrect == true
    Column(modifier = Modifier.fillMaxWidth()) {
        AudioCard(theme = theme) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(84.dp)
                        .clip(CircleShape)
                        .background(
                            if (correct) {
                                theme.good.copy(alpha = 0.16f)
                            } else {
                                theme.danger.copy(alpha = 0.12f)
                            }
                        )
                        .border(2.dp, theme.gold, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (correct) {
                            Icons.Default.EmojiEvents
                        } else {
                            Icons.Default.Quiz
                        },
                        contentDescription = null,
                        tint = if (correct) theme.good else theme.danger,
                        modifier = Modifier.size(42.dp)
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
                Text(text = sy.medpro.watani.data.tr(if (correct) "إجابة صحيحة ✓" else "انتهت الحالة"),
                    color = theme.paperText,
                    fontWeight = FontWeight.Bold,
                    fontSize = 22.sp
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(text = sy.medpro.watani.data.tr("${game.earnedPoints}"),
                        color = theme.accent,
                        fontWeight = FontWeight.Bold,
                        fontSize = 44.sp
                    )
                    Text(text = sy.medpro.watani.data.tr(" / ${game.maxPoints} نقطة"),
                        color = theme.mutedOnDark,
                        fontSize = 16.sp
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
                ResultBreakdownRows(theme = theme, game = game)
                if (game.finishedAsPractice) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(text = sy.medpro.watani.data.tr("إعادة تدريب — لم تُحتسب نقاط جديدة لهذه الحالة."),
                        color = theme.mutedOnDark,
                        fontSize = 13.sp
                    )
                } else if (game.mistakes > 0) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(text = sy.medpro.watani.data.tr("سُجّل خطأ واحد في «أخطائي» للمراجعة."),
                        color = theme.mutedOnDark,
                        fontSize = 13.sp
                    )
                }
            }
        }
        game.case.reveal?.takeIf { it.isNotBlank() }?.let { reveal ->
            Spacer(modifier = Modifier.height(16.dp))
            Text(text = sy.medpro.watani.data.tr("ملخص الحالة"),
                color = theme.onDark,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
            )
            Spacer(modifier = Modifier.height(10.dp))
            AudioCard(theme = theme) {
                CompositionLocalProvider(
                    LocalLayoutDirection provides LayoutDirection.Ltr
                ) {
                    Text(
                        text = reveal,
                        color = theme.paperText,
                        fontSize = 15.sp,
                        lineHeight = 23.sp
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(20.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(
                onClick = onAnother,
                modifier = Modifier.weight(1f).height(54.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = theme.accent)
            ) {
                Text(text = sy.medpro.watani.data.tr("حالة أخرى"),
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            }
            Button(
                onClick = onMistakes,
                modifier = Modifier.weight(1f).height(54.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = theme.surfaceVariant
                )
            ) {
                Text(text = sy.medpro.watani.data.tr("راجع أخطائي"),
                    color = theme.paperText,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .clickable { onReplay() }
                .padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Replay,
                contentDescription = null,
                tint = theme.accent,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(text = sy.medpro.watani.data.tr("إعادة الحالة من البداية"),
                color = theme.accent,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
            )
        }
        Text(text = sy.medpro.watani.data.tr("يمكنك الرجوع لأي مرحلة من الشريط أعلاه للمراجعة — السرد يبقى متاحاً."),
            color = theme.mutedOnDark,
            fontSize = 12.sp,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
        )
    }
}

@Composable
private fun ResultBreakdownRows(theme: NewToolTheme, game: AudioCaseGame) {
    Column(modifier = Modifier.fillMaxWidth()) {
        BreakdownRow(theme, "نقاط الإجابة الكاملة", "${game.maxPoints}")
        BreakdownRow(
            theme,
            "خصم الاستقصاءات (${game.requested.size} × ${game.investigationCost})",
            "−${game.deduction}"
        )
        if (game.answeredCorrect != true) {
            BreakdownRow(theme, "إجابة غير صحيحة", "0")
        }
        Box(
            modifier = Modifier.fillMaxWidth().height(1.dp)
                .background(theme.gold.copy(alpha = 0.55f))
        )
        BreakdownRow(theme, "المجموع المكتسب", "${game.earnedPoints}", bold = true)
    }
}

@Composable
private fun BreakdownRow(
    theme: NewToolTheme,
    label: String,
    value: String,
    bold: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = sy.medpro.watani.data.tr(label),
            color = theme.paperText,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            fontSize = 14.sp,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value,
            color = if (bold) theme.accent else theme.mutedOnDark,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp
        )
    }
}

/** Stage navigation buttons under the content (previous / next with names). */
@Composable
// One cohesive Compose layout; splitting it would scatter one visual unit.
@Suppress("LongParameterList", "LongMethod")
internal fun AudioStageNavButtons(
    theme: NewToolTheme,
    previousLabel: String?,
    nextLabel: String?,
    nextEnabled: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (previousLabel != null) {
            Button(
                onClick = onPrevious,
                modifier = Modifier.weight(1f).height(54.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = theme.surfaceVariant
                )
            ) {
                Icon(
                    imageVector = Icons.Default.KeyboardArrowRight,
                    contentDescription = null,
                    tint = theme.paperText,
                    modifier = Modifier.size(20.dp)
                )
                Text(text = sy.medpro.watani.data.tr(previousLabel),
                    color = theme.paperText,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            }
        }
        if (nextLabel != null) {
            Button(
                onClick = onNext,
                enabled = nextEnabled,
                modifier = Modifier.weight(1f).height(54.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = theme.accent,
                    disabledContainerColor = theme.surfaceVariant
                )
            ) {
                Text(text = sy.medpro.watani.data.tr(nextLabel),
                    color = if (nextEnabled) Color.White else theme.mutedOnDark,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
                Icon(
                    imageVector = Icons.Default.KeyboardArrowLeft,
                    contentDescription = null,
                    tint = if (nextEnabled) Color.White else theme.mutedOnDark,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
