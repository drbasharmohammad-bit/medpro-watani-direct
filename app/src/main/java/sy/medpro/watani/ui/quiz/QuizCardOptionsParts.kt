package sy.medpro.watani.ui.quiz

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.NotInterested
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.UworldEnrichDto
import sy.medpro.watani.ui.library.LibColors
import sy.medpro.watani.ui.library.libLine
import sy.medpro.watani.ui.theme.DarkPrimaryLift
import sy.medpro.watani.ui.theme.NotoSansArabicFontFamily
import sy.medpro.watani.ui.theme.ErrorRed
import sy.medpro.watani.ui.theme.GirlAccent
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.errorInk

/**
 * Batch 5.4: QuestionCard's options column, extracted verbatim
 * from the card (the option rows were built in a loop inside the
 * card; the state bundle carries exactly the values that loop
 * read).
 */
@Suppress("LongParameterList") // the option loop's state bundle
internal class QuestionOptionState(
    val selectedOption: Int?,
    val correctIndices: List<Int>,
    val isAnswered: Boolean,
    val ruledOutIndices: Set<Int>,
    val girl: Boolean,
    val dark: Boolean,
    // 1.2.93 «اختبر نفسك»: answered but not revealed.
    val solutionHidden: Boolean = false,
    val allowChangeAnswer: Boolean = false
)

internal class QuestionOptionCallbacks(
    val onToggleRuleOut: (Int) -> Unit,
    val onOptionSelected: (Int) -> Unit
)

@Suppress("LongParameterList") // one option row's state bundle
internal class QuestionOptionSideState(
    val optIndex: Int,
    val isAnswered: Boolean,
    val isRuledOut: Boolean,
    val isCorrectOpt: Boolean,
    val isSelected: Boolean,
    val choicePct: Int?,
    val solutionHidden: Boolean = false
)

/**
 * 1.2.100: on a wide card (landscape phone, tablet) the options
 * sit two per row so every option is visible without scrolling
 * past a panel; on a narrow card they stack exactly as before.
 * Order is preserved (RTL: first option at the start side).
 */
@Composable
internal fun QuestionOptionsColumn(
    options: List<String>,
    state: QuestionOptionState,
    enrichment: UworldEnrichDto?,
    callbacks: QuestionOptionCallbacks
) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        if (maxWidth >= WIDE_OPTIONS_MIN_WIDTH && options.size > 2) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                options.chunked(2).forEachIndexed { rowIndex, pair ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Max),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        pair.forEachIndexed { colIndex, optionText ->
                            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                QuestionOptionRow(
                                    optionText, rowIndex * 2 + colIndex,
                                    state, enrichment, callbacks
                                )
                            }
                        }
                        if (pair.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        } else {
            Column {
                options.forEachIndexed { optIndex, optionText ->
                    QuestionOptionRow(optionText, optIndex, state, enrichment, callbacks)
                }
            }
        }
    }
}

private val WIDE_OPTIONS_MIN_WIDTH = 560.dp

@Composable
internal fun QuestionOptionRow(
    optionText: String,
    optIndex: Int,
    state: QuestionOptionState,
    enrichment: UworldEnrichDto?,
    callbacks: QuestionOptionCallbacks
) {
    val isSelected = state.selectedOption == optIndex
    val isCorrectOpt = state.correctIndices.contains(optIndex)
    val isRuledOut = state.ruledOutIndices.contains(optIndex) && !state.isAnswered

    val borderColor = optionBorderColor(state, isSelected, isCorrectOpt)
    val borderWidth = optionBorderWidth(state, isSelected, isCorrectOpt)
    val backgroundColor = optionBackgroundColor(state, isSelected, isCorrectOpt)

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = backgroundColor,
        border = BorderStroke(borderWidth, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight()
            .padding(vertical = 4.dp)
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .alpha(if (isRuledOut) RULED_OUT_ALPHA else 1f)
            .clickable(enabled = !state.isAnswered || state.allowChangeAnswer) {
                callbacks.onOptionSelected(optIndex)
            }
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                QuestionOptionRadio(isSelected, state.girl)
                Spacer(modifier = Modifier.width(8.dp))
                Text(text = sy.medpro.watani.data.tr(optionText),
                    modifier = Modifier.weight(1f),
                    fontFamily = NotoSansArabicFontFamily,
                    fontSize = 15.sp,
                    style = LocalTextStyle.current.copy(
                        textDecoration = if (isRuledOut) TextDecoration.LineThrough else TextDecoration.None
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
                QuestionOptionSide(
                    QuestionOptionSideState(
                        optIndex = optIndex,
                        isAnswered = state.isAnswered,
                        isRuledOut = isRuledOut,
                        isCorrectOpt = isCorrectOpt,
                        isSelected = isSelected,
                        choicePct = enrichment?.stats?.choicePercents?.getOrNull(optIndex),
                        solutionHidden = state.solutionHidden
                    ),
                    callbacks.onToggleRuleOut
                )
            }
        }
    }
}

@Composable
internal fun QuestionOptionSide(
    side: QuestionOptionSideState,
    onToggleRuleOut: (Int) -> Unit
) {
    if (side.isAnswered && side.solutionHidden) {
        // «اختبر نفسك»: the choice is saved, nothing is revealed.
        Icon(
            imageVector = Icons.Default.VisibilityOff,
            contentDescription = sy.medpro.watani.data.tr("الحل مخفي بوضع اختبر نفسك"),
            tint = brandInk().copy(alpha = 0.7f),
            modifier = Modifier.size(18.dp)
        )
    } else if (!side.isAnswered) {
        IconButton(
            onClick = { onToggleRuleOut(side.optIndex) },
            // Tablet 1.2.75: 48 dp touch target (was 32 dp).
            modifier = Modifier.size(48.dp)
        ) {
            // 1.2.80: the old StrikethroughS read as a grey «S»
            // beside every option — a slashed circle says
            // «exclude this option» at a glance. The behaviour
            // is unchanged: tap to rule out (the option text
            // itself also gains its line-through), tap again
            // (Undo) to restore it.
            Icon(
                imageVector = if (side.isRuledOut) Icons.Default.Undo else Icons.Default.NotInterested,
                contentDescription = if (side.isRuledOut) "إلغاء شطب الخيار" else "شطب واستبعاد الخيار",
                tint = if (side.isRuledOut) brandInk() else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                modifier = Modifier.size(18.dp)
            )
        }
    } else {
        // UWorld enrichment (1.2.63): the share of
        // responders who picked this option, shown
        // once the question is answered.
        val choicePct = side.choicePct
        if (choicePct != null) {
            Text(text = sy.medpro.watani.data.tr("$choicePct٪"),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        if (side.isCorrectOpt) {
            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = LibColors.Green)
        } else if (side.isSelected) {
            Icon(Icons.Default.Error, contentDescription = null, tint = errorInk())
        }
    }
}

@Composable
internal fun optionBorderColor(state: QuestionOptionState, isSelected: Boolean, isCorrectOpt: Boolean): androidx.compose.ui.graphics.Color {
    // Identity border language (items 4+5): a thin line
    // border (#EFE6DA) by default; colour appears ONLY as
    // functional state — gold/maroon for the selection,
    // semantic green #2E7D5B for correct, quiet red for
    // wrong — at 1.5.dp so the state stays legible.
    return when {
        state.isAnswered && !state.solutionHidden && isCorrectOpt -> LibColors.Green
        state.isAnswered && !state.solutionHidden && isSelected && !isCorrectOpt -> ErrorRed
        isSelected && state.girl -> GirlAccent.copy(alpha = 0.55f)
        // 1.2.67 night palette: raw maroon measured 1.25:1
        // on the dark surface — the selection state was
        // nearly invisible; dark takes the lifted burgundy.
        isSelected && state.dark -> DarkPrimaryLift
        isSelected -> LibColors.Maroon
        else -> libLine()
    }
}

internal fun optionBorderWidth(state: QuestionOptionState, isSelected: Boolean, isCorrectOpt: Boolean): androidx.compose.ui.unit.Dp {
    return when {
        state.isAnswered && !state.solutionHidden && isCorrectOpt -> 1.5.dp
        state.isAnswered && !state.solutionHidden && isSelected && !isCorrectOpt -> 1.5.dp
        isSelected -> 1.5.dp
        else -> 1.dp
    }
}

@Composable
internal fun optionBackgroundColor(state: QuestionOptionState, isSelected: Boolean, isCorrectOpt: Boolean): androidx.compose.ui.graphics.Color {
    return when {
        state.isAnswered && !state.solutionHidden && isCorrectOpt -> LibColors.Green.copy(alpha = 0.10f)
        state.isAnswered && !state.solutionHidden && isSelected && !isCorrectOpt -> ErrorRed.copy(alpha = 0.10f)
        isSelected && state.girl -> GirlAccent.copy(alpha = 0.10f)
        // 1.2.80: the selected option shades the WHOLE row, not
        // just the radio dot — a maroon wash in light mode, the
        // lifted burgundy in dark mode (raw maroon is 1.25:1
        // on the dark surface, same reason as the border).
        isSelected && state.dark -> DarkPrimaryLift.copy(alpha = 0.20f)
        isSelected -> LibColors.Maroon.copy(alpha = 0.10f)
        else -> MaterialTheme.colorScheme.surface
    }
}

@Composable
internal fun QuestionOptionRadio(isSelected: Boolean, girl: Boolean) {
    RadioButton(
        selected = isSelected,
        onClick = null,
        colors = RadioButtonDefaults.colors(
            selectedColor = if (girl) GirlAccent else MaterialTheme.colorScheme.primary
        )
    )
}
