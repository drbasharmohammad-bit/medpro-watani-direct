package sy.medpro.watani.ui.newtools

@file:Suppress("MatchingDeclarationName")
// 1.2.83 detekt: this file holds the final-decision screen
// pieces (FinalDecision + RevealPanel + helpers); its data
// class FinalUnit is not the file's subject, so the file
// keeps the ToolsNewFinal name.

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.ToolCaseDto
import sy.medpro.watani.data.ToolFinalCardDto

/**
 * 1.2.83 — the end of a case: the final decision (sealed
 * envelopes opened one by one, then «أغلق الملف») and the
 * reveal (animated stamp + true conclusion + source + points
 * + actions).
 */

/** One final-decision unit (a card, or one person of a dual card). */
data class FinalUnit(
    val label: String,
    val options: List<String>,
    val correctIndex: Int,
    val why: String,
    val points: Int,
    val stem: String
)

fun finalUnits(c: ToolCaseDto): List<FinalUnit> {
    val final = c.final ?: return emptyList()
    val cards = listOfNotNull(
        final.cause, final.manner, final.weapon,
        final.source, final.route, final.control,
        final.poison, final.antidote, final.dose
    )
    val units = mutableListOf<FinalUnit>()
    for (card in cards) {
        units.addAll(unitsOfCard(card))
    }
    return units
}

private fun unitsOfCard(card: ToolFinalCardDto): List<FinalUnit> {
    if (card.dual == true) {
        val persons = card.persons.orEmpty()
        return persons.map { person ->
            FinalUnit(
                label = "${card.label ?: ""} — ${person.who ?: ""}",
                options = person.options.orEmpty(),
                correctIndex = person.correctIndex ?: -1,
                why = person.why ?: "",
                points = person.points ?: 0,
                stem = "${card.label ?: ""} (${person.who ?: ""})"
            )
        }
    }
    return listOf(
        FinalUnit(
            label = card.label ?: "",
            options = card.options.orEmpty(),
            correctIndex = card.correctIndex ?: -1,
            why = card.why ?: "",
            points = card.points ?: 0,
            stem = card.label ?: ""
        )
    )
}

/** Whether a sealed envelope is still closed, open, or answered. */
private enum class EnvelopeState { SEALED, OPEN, DONE }

/** The final decision: sealed envelopes opened one by one, then «أغلق الملف». */
@Composable
fun FinalDecision(
    theme: NewToolTheme,
    units: List<FinalUnit>,
    onUnitAnswered: (FinalUnit, Boolean) -> Unit,
    onCloseFile: () -> Unit
) {
    var opened by remember { mutableStateOf(0) }
    var selected by remember { mutableStateOf<Int?>(null) }
    val allAnswered = opened >= units.size
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "القرار النهائي — أغلق الملف",
            color = theme.onDark,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(10.dp))
        units.forEachIndexed { index, unit ->
            val state = when {
                index < opened -> EnvelopeState.DONE
                index == opened && !allAnswered -> EnvelopeState.OPEN
                else -> EnvelopeState.SEALED
            }
            FinalUnitEnvelope(
                theme = theme,
                unit = unit,
                state = state,
                selected = selected,
                onSelect = { optionIndex ->
                    selected = optionIndex
                    onUnitAnswered(unit, optionIndex == unit.correctIndex)
                },
                onConfirm = {
                    opened++
                    selected = null
                }
            )
        }
        if (allAnswered) {
            Spacer(modifier = Modifier.height(10.dp))
            Button(
                onClick = onCloseFile,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = theme.accent)
            ) {
                Text(text = "أغلق الملف", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
        }
    }
}

/** One sealed envelope: its label, and its options while open. */
@Composable
// 1.2.83 detekt: the six parameters are the envelope wiring (theme + unit + state + selection + callbacks); grouping them would change the callers for no gain.
@Suppress("LongParameterList")
private fun FinalUnitEnvelope(
    theme: NewToolTheme,
    unit: FinalUnit,
    state: EnvelopeState,
    selected: Int?,
    onSelect: (Int) -> Unit,
    onConfirm: () -> Unit
) {
    val bg = when (state) {
        EnvelopeState.DONE -> ToolPalette.DarkSurfaceRaised
        EnvelopeState.OPEN -> theme.paper
        EnvelopeState.SEALED -> ToolPalette.DarkSurface
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .background(bg, RoundedCornerShape(12.dp))
            .padding(14.dp)
    ) {
        Column {
            Text(
                text = if (state == EnvelopeState.DONE) "✓ ${unit.label}" else unit.label,
                color = if (state == EnvelopeState.OPEN) theme.paperText else theme.onDark,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
            )
            if (state == EnvelopeState.OPEN) {
                Spacer(modifier = Modifier.height(8.dp))
                FinalUnitOptions(
                    theme = theme,
                    unit = unit,
                    selected = selected,
                    onSelect = onSelect,
                    onConfirm = onConfirm
                )
            }
        }
    }
}

/** The options of one open envelope: instant feedback, «لماذا», confirm. */
@Composable
private fun FinalUnitOptions(
    theme: NewToolTheme,
    unit: FinalUnit,
    selected: Int?,
    onSelect: (Int) -> Unit,
    onConfirm: () -> Unit
) {
    unit.options.forEachIndexed { optionIndex, option ->
        val isCorrect = optionIndex == unit.correctIndex
        val isSelected = optionIndex == selected
        val optionBg = when {
            selected != null && isCorrect -> theme.good
            selected != null && isSelected -> theme.danger
            else -> ToolPalette.OptionOnPaper
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 3.dp)
                .background(optionBg, RoundedCornerShape(10.dp))
                .clickable(enabled = selected == null) { onSelect(optionIndex) }
                .padding(12.dp)
        ) {
            Text(
                text = option,
                color = if (selected == null) theme.paperText else Color.White,
                fontSize = 13.sp
            )
        }
    }
    if (selected != null) {
        Spacer(modifier = Modifier.height(6.dp))
        Text(text = unit.why, color = theme.paperText, fontSize = 12.sp)
        Spacer(modifier = Modifier.height(8.dp))
        Button(
            onClick = onConfirm,
            colors = ButtonDefaults.buttonColors(containerColor = theme.accent)
        ) {
            Text(text = "تأكيد ومتابعة", color = Color.White)
        }
    }
}

/** The reveal: animated stamp + true conclusion + source + points + actions. */
@Composable
// 1.2.83 detekt cleanup: the ten parameters ARE the reveal
// screen (content + score + two actions); the four tool screens
// call this with named arguments, so grouping them into a data
// class would change the public signature for no gain.
@Suppress("LongParameterList")
fun RevealPanel(
    theme: NewToolTheme,
    title: String,
    reveal: String,
    revealUrl: String?,
    attribution: String?,
    pointsEarned: Int,
    maxPoints: Int,
    mistakes: Int,
    onAnother: () -> Unit,
    onMistakes: () -> Unit
) {
    val scale by animateFloatAsState(targetValue = 1f, label = "stamp")
    val alpha by animateFloatAsState(targetValue = 1f, label = "stampAlpha")
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            RevealStampItem(theme = theme, title = title, scale = scale, alpha = alpha)
        }
        item {
            RevealResultItem(
                theme = theme,
                reveal = reveal,
                revealUrl = revealUrl,
                attribution = attribution
            )
        }
        item {
            RevealScoreActionsItem(
                theme = theme,
                pointsEarned = pointsEarned,
                maxPoints = maxPoints,
                mistakes = mistakes,
                onAnother = onAnother,
                onMistakes = onMistakes
            )
        }
    }
}

/** The animated stamp header of the reveal. */
@Composable
private fun RevealStampItem(theme: NewToolTheme, title: String, scale: Float, alpha: Float) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .scale(scale)
            .alpha(alpha)
            .background(theme.good, RoundedCornerShape(14.dp))
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = title,
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = 20.sp
        )
    }
}

/** The true conclusion card: result + source line + source link. */
@Composable
private fun RevealResultItem(
    theme: NewToolTheme,
    reveal: String,
    revealUrl: String?,
    attribution: String?
) {
    val uriHandler = LocalUriHandler.current
    PaperCard(theme = theme) {
        Column {
            Text(
                text = "النتيجة الحقيقية",
                color = theme.accent,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(text = reveal, color = theme.paperText, fontSize = 14.sp)
            if (!attribution.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(text = attribution, color = ToolPalette.AttributionMuted, fontSize = 11.sp)
            }
            if (!revealUrl.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "اقرأ المصدر الأصلي",
                    color = theme.accent,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    modifier = Modifier.clickable { uriHandler.openUri(revealUrl) }
                )
            }
        }
    }
}

/** Points card + the two actions (another case / review mistakes). */
@Composable
// 1.2.83 detekt: the six parameters are the score-row wiring (theme + points + mistakes + two actions); grouping them would change the callers for no gain.
@Suppress("LongParameterList")
private fun RevealScoreActionsItem(
    theme: NewToolTheme,
    pointsEarned: Int,
    maxPoints: Int,
    mistakes: Int,
    onAnother: () -> Unit,
    onMistakes: () -> Unit
) {
    Column {
        DarkCard(theme = theme) {
            Column {
                Text(
                    text = "نقاطك: $pointsEarned من $maxPoints",
                    color = theme.gold,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
                if (mistakes > 0) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "$mistakes أخطاء سُجّلت في «أخطائي» للمراجعة",
                        color = theme.mutedOnDark,
                        fontSize = 12.sp
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = onAnother,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = theme.accent)
            ) {
                Text(text = "قضية أخرى", color = Color.White, fontWeight = FontWeight.Bold)
            }
            Button(
                onClick = onMistakes,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = ToolPalette.DarkSurfaceRaised)
            ) {
                Text(text = "راجع أخطائي", color = theme.onDark, fontWeight = FontWeight.Bold)
            }
        }
    }
}
