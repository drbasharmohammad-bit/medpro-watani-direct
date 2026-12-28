package sy.medpro.watani.ui.newtools

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateIntAsState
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
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.theme.MaroonInk

/**
 * حالات سريرية صوتية — the case screen's sections: stage
 * thread, live points bar, transcript, investigations (each
 * with its −5 cost on its face), the question with instant
 * scored feedback, and the result. Identity: the app's own
 * maroon/gold/ivory through [appToolTheme] (light/dark/girl
 * modes all follow), spacious cards, one gold thread tying
 * the stages together — the listening-room motif.
 */

internal val AUDIO_CARD_RADIUS = 20.dp

/** A soft ivory card: paper surface, hairline gold-tinted border, gentle shadow. */
@Composable
internal fun AudioCard(
    theme: NewToolTheme,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .shadow(4.dp, RoundedCornerShape(AUDIO_CARD_RADIUS), clip = false)
            .clip(RoundedCornerShape(AUDIO_CARD_RADIUS))
            .background(theme.paper)
            .border(
                1.dp, theme.outline.copy(alpha = 0.35f),
                RoundedCornerShape(AUDIO_CARD_RADIUS)
            )
            .padding(18.dp)
    ) {
        content()
    }
}

/** Screen header: back pill (its label says where it goes), title, points chip. */
@Composable
internal fun AudioHeader(
    theme: NewToolTheme,
    title: String,
    backLabel: String,
    points: Int,
    onBack: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(16.dp))
                .background(theme.surfaceVariant)
                .clickable { onBack() }
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.KeyboardArrowRight,
                contentDescription = null,
                tint = theme.accent,
                modifier = Modifier.size(20.dp)
            )
            Text(text = sy.medpro.watani.data.tr(backLabel),
                color = theme.accent,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(text = sy.medpro.watani.data.tr(title),
            color = theme.onDark,
            fontWeight = FontWeight.Bold,
            fontSize = 17.sp,
            modifier = Modifier.weight(1f)
        )
        ScoreChip(theme = theme, points = points)
    }
}

private data class StageNode(val stage: AudioStage, val label: String, val icon: ImageVector)

private val STAGE_NODES = listOf(
    StageNode(AudioStage.NARRATION, "السرد", Icons.Default.GraphicEq),
    StageNode(AudioStage.INVESTIGATIONS, "الاستقصاءات", Icons.Default.Science),
    StageNode(AudioStage.QUESTION, "السؤال", Icons.Default.Quiz),
    StageNode(AudioStage.RESULT, "النتيجة", Icons.Default.EmojiEvents)
)

/**
 * The gold thread: four stage nodes joined by a line that fills
 * as the student advances. Visited stages are tappable — going
 * back to listen or re-read never loses progress.
 */
@Composable
// One cohesive Compose layout; splitting it would scatter one visual unit.
@Suppress("LongMethod", "CyclomaticComplexMethod")
internal fun AudioStageThread(
    theme: NewToolTheme,
    game: AudioCaseGame
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        STAGE_NODES.forEachIndexed { index, node ->
            val isCurrent = game.stage == node.stage
            val isDone = node.stage.ordinal < game.stage.ordinal ||
                (node.stage == AudioStage.QUESTION && game.answered) ||
                (node.stage == AudioStage.RESULT && game.finished)
            val accessible = AudioCaseLogic.stageAccessible(node.stage, game.finished)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(enabled = accessible) { game.goToStage(node.stage) }
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                isCurrent -> theme.accent
                                isDone -> theme.gold
                                else -> theme.surfaceVariant
                            }
                        )
                        .border(
                            1.dp,
                            if (isCurrent) theme.gold else theme.outline.copy(alpha = 0.4f),
                            CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = node.icon,
                        contentDescription = node.label,
                        tint = when {
                            isCurrent -> Color.White
                            isDone -> MaroonInk
                            else -> theme.mutedOnDark
                        },
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.height(5.dp))
                Text(text = sy.medpro.watani.data.tr(node.label),
                    color = if (isCurrent) theme.accent else theme.mutedOnDark,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                    fontSize = 12.sp
                )
            }
            if (index < STAGE_NODES.lastIndex) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(top = 25.dp)
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(
                            if (node.stage.ordinal < game.stage.ordinal) {
                                theme.gold
                            } else {
                                theme.outline.copy(alpha = 0.45f)
                            }
                        )
                )
            }
        }
    }
}

/**
 * The live score: reachable points counting down as each
 * investigation is requested, with the deduction spelled out.
 * After answering it becomes the earned score. Never a silent
 * number in a corner.
 */
@Composable
// One cohesive Compose layout; splitting it would scatter one visual unit.
@Suppress("LongMethod")
internal fun AudioPointsBar(theme: NewToolTheme, game: AudioCaseGame) {
    val animatedPoints by animateIntAsState(
        targetValue = game.shownPoints,
        label = sy.medpro.watani.data.tr("audioPoints")
    )
    AudioCard(theme = theme) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.EmojiEvents,
                    contentDescription = null,
                    tint = theme.gold,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(text = sy.medpro.watani.data.tr(when {
                        game.finished -> "نقاطك في هذه الحالة"
                        game.answered -> "النقاط المكتسبة"
                        else -> "النقاط الممكنة الآن"
                    }),
                    color = theme.paperText,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    modifier = Modifier.weight(1f)
                )
                Text(text = sy.medpro.watani.data.tr("$animatedPoints"),
                    color = theme.accent,
                    fontWeight = FontWeight.Bold,
                    fontSize = 26.sp
                )
                Text(text = sy.medpro.watani.data.tr(" / ${game.maxPoints}"),
                    color = theme.mutedOnDark,
                    fontSize = 15.sp
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                LinearProgressIndicator(
                    progress = {
                        if (game.maxPoints > 0) {
                            game.shownPoints.toFloat() / game.maxPoints.toFloat()
                        } else {
                            0f
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(7.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = theme.gold,
                    trackColor = theme.surfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = pointsBreakdownText(game),
                color = theme.mutedOnDark,
                fontSize = 13.sp
            )
        }
    }
}

private fun pointsBreakdownText(game: AudioCaseGame): String = when {
    game.requested.isEmpty() ->
        "إجابة صحيحة = ${game.maxPoints} نقطة — كل استقصاء تطلبه يخصم ${game.investigationCost} نقاط"
    else ->
        "خصم الاستقصاءات: −${game.deduction} " +
            "(${game.requested.size} × ${game.investigationCost}) من ${game.maxPoints}"
}

/** Case title card (English, LTR) with specialty and practice/solved banner. */
@Composable
// One cohesive Compose layout; splitting it would scatter one visual unit.
@Suppress("LongMethod")
internal fun AudioCaseHeaderCard(theme: NewToolTheme, game: AudioCaseGame) {
    val case = game.case
    AudioCard(theme = theme) {
        Column {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Column {
                    Text(text = sy.medpro.watani.data.tr("Case ${toolCaseNumber(case.number)}"),
                        color = theme.accent,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = case.title ?: "",
                        color = theme.paperText,
                        fontWeight = FontWeight.Bold,
                        fontSize = 21.sp,
                        lineHeight = 31.sp
                    )
                    case.specialty?.let { specialty ->
                        Spacer(modifier = Modifier.height(10.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(theme.gold.copy(alpha = 0.22f))
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = specialty,
                                color = theme.accent,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }
            if (game.wasSolvedBefore) {
                Spacer(modifier = Modifier.height(14.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(theme.good.copy(alpha = 0.14f))
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(text = sy.medpro.watani.data.tr("✓ محلولة سابقاً — أفضل نقاطك ${game.bestPointsBefore}. " +
                            "هذه إعادة تدريب لا تُحتسب من جديد."),
                        color = theme.paperText,
                        fontSize = 13.sp,
                        lineHeight = 19.sp
                    )
                }
            }
        }
    }
}

/** Audio-case transcript (game-bound wrapper of [NarrationTranscriptSection]). */
@Composable
internal fun AudioTranscriptSection(theme: NewToolTheme, game: AudioCaseGame) {
    NarrationTranscriptSection(
        theme = theme,
        transcript = game.case.transcript ?: game.case.intro ?: "",
        title = sy.medpro.watani.data.tr("نص الحالة (إنجليزي)"),
        showTranscript = game.showTranscript,
        onToggleTranscript = { game.showTranscript = !game.showTranscript }
    )
}

/**
 * Narration transcript with a show/hide toggle (shown by
 * default, owner order). Generic: any case player (English
 * audio cases, German cases) passes its own text and title.
 */
@Composable
// One cohesive Compose layout; splitting it would scatter one visual unit.
@Suppress("LongMethod", "LongParameterList")
internal fun NarrationTranscriptSection(
    theme: NewToolTheme,
    transcript: String,
    title: String,
    showTranscript: Boolean,
    onToggleTranscript: () -> Unit,
    german: Boolean = false
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = sy.medpro.watani.data.tr(title),
                color = theme.onDark,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                modifier = Modifier.weight(1f)
            )
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(theme.surfaceVariant)
                    .clickable { onToggleTranscript() }
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (showTranscript) {
                        Icons.Default.VisibilityOff
                    } else {
                        Icons.Default.Visibility
                    },
                    contentDescription = null,
                    tint = theme.accent,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(text = sy.medpro.watani.data.tr(if (german) {
                        if (showTranscript) "Text ausblenden" else "Text anzeigen"
                    } else if (showTranscript) "إخفاء النص" else "إظهار النص"),
                    color = theme.accent,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
            }
        }
        AnimatedVisibility(
            visible = showTranscript,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Column {
                Spacer(modifier = Modifier.height(12.dp))
                AudioCard(theme = theme) {
                    CompositionLocalProvider(
                        LocalLayoutDirection provides LayoutDirection.Ltr
                    ) {
                        Text(
                            text = transcript,
                            color = theme.paperText,
                            fontSize = 16.sp,
                            lineHeight = 25.sp
                        )
                    }
                }
            }
        }
    }
}

