package sy.medpro.watani.ui.firstaid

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import sy.medpro.watani.ui.theme.FaCorrectBorder
import sy.medpro.watani.ui.theme.FaWrongBorder
import sy.medpro.watani.ui.theme.NotoSansArabicFontFamily

private const val FINAL_MINUTE_SECONDS = 60

@Composable
internal fun FaQuizProgressRow(index: Int, total: Int, timedSeconds: Int?, remaining: Int) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        FaProgressBar(
            fraction = (index + 1).toFloat() / total.toFloat(),
            modifier = Modifier.weight(1f)
        )
        Text(sy.medpro.watani.data.tr("السؤال ${index + 1} من ${total}"),
            fontFamily = NotoSansArabicFontFamily, fontWeight = FontWeight.Bold,
            fontSize = 11.5.sp, color = faAccentText()
        )
        if (timedSeconds != null) {
            FaChip(
                text = "%d:%02d".format(remaining / SECONDS_PER_MINUTE, remaining % SECONDS_PER_MINUTE),
                bg = if (remaining <= FINAL_MINUTE_SECONDS) faRedTint() else faGoldTint(),
                fg = if (remaining <= FINAL_MINUTE_SECONDS) faRedText() else faGoldText()
            )
        }
}
}

@Composable
internal fun FaQuizStemCard(item: FaQuizItem) {
    FaCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp)) {
            if (!item.tag.isNullOrBlank()) {
                FaChip(item.tag, faGoldTint(), faGoldText())
            }
            Text(
                item.stem,
                fontFamily = NotoSansArabicFontFamily,
                fontSize = 15.sp, lineHeight = 29.sp, color = faInk(),
                modifier = Modifier.padding(top = 9.dp)
            )
        }
}
}

@Composable
internal fun FaQuizOptionsColumn(item: FaQuizItem, selected: Int?, onSelect: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        item.options.forEachIndexed { optIndex, option ->
            FaOptionRow(
                letter = faOptionLetter(optIndex),
                text = option,
                state = optionState(item, selected, optIndex),
                onClick = { if (selected == null) onSelect(optIndex) }
            )
        }
}
}

@Composable
internal fun FaQuizNextSection(item: FaQuizItem, selected: Int?, isLast: Boolean, onAdvance: () -> Unit) {
    Column {
        FaPrimaryButton(
            text = if (isLast) "إنهاء وعرض النتيجة" else "السؤال التالي",
            onClick = onAdvance
        )
        if (item.correctIndex != null && selected != item.correctIndex) {
            Text(sy.medpro.watani.data.tr("أخطأت في هذا السؤال — حُفظ في «أخطائي» وستجده في مراجعاتك."),
                fontFamily = NotoSansArabicFontFamily,
                fontSize = 11.3.sp, color = faMuted(),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
}
}

private enum class FaOptionState { IDLE, CHOSEN, CORRECT, WRONG, REVEALED }

private fun optionState(item: FaQuizItem, selected: Int?, optIndex: Int): FaOptionState = when {
    selected == null -> FaOptionState.IDLE
    item.correctIndex == null -> if (optIndex == selected) FaOptionState.CHOSEN else FaOptionState.IDLE
    optIndex == item.correctIndex -> FaOptionState.CORRECT
    optIndex == selected -> FaOptionState.WRONG
    else -> FaOptionState.IDLE
}

private data class FaOptionColors(
    val bg: Color,
    val borderColor: Color,
    val letterBg: Color,
    val letterFg: Color
)

@Composable
private fun FaOptionRow(letter: String, text: String, state: FaOptionState, onClick: () -> Unit) {
    val colors = faOptionColors(state)
    val bg = colors.bg
    val borderColor = colors.borderColor
    val letterBg = colors.letterBg
    val letterFg = colors.letterFg
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(15.dp))
            .background(bg)
            .border(1.5.dp, borderColor, RoundedCornerShape(15.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 9.5.dp),
        horizontalArrangement = Arrangement.spacedBy(11.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(letterBg)
                .border(1.5.dp, borderColor, RoundedCornerShape(9.dp)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                letter, fontFamily = NotoSansArabicFontFamily, fontWeight = FontWeight.Bold,
                fontSize = 12.5.sp, color = letterFg
            )
        }
        Text(sy.medpro.watani.data.tr(text), fontFamily = NotoSansArabicFontFamily,
            fontSize = 13.3.sp, lineHeight = 22.5.sp, color = faInk(),
            modifier = Modifier.weight(1f).padding(top = 2.dp)
        )
        FaOptionBadge(state)
    }
}


internal class FaQuizEffectState(
    val timedSeconds: Int?,
    val finished: Boolean,
    val remainingState: androidx.compose.runtime.MutableState<Int>,
    val correctCount: Int,
    val keyedTotal: Int
)

@Composable
internal fun FaQuizEffects(
    state: FaQuizEffectState,
    onFinish: (correct: Int, keyedTotal: Int) -> Unit,
    onTimeout: () -> Unit
) {
    var remaining by state.remainingState
    // Exit-check countdown: at zero the sitting ends as-is.
    LaunchedEffect(state.timedSeconds, state.finished) {
        if (state.timedSeconds == null || state.finished) return@LaunchedEffect
        // موعد نهائي على ساعة رتيبة — لا انحراف عدّ نبضات.
        val deadlineMs = android.os.SystemClock.elapsedRealtime() +
            remaining * MILLIS_PER_SECOND
        while (!state.finished) {
            val left = sy.medpro.watani.data.remainingSecondsUntil(
                deadlineMs, android.os.SystemClock.elapsedRealtime()
            )
            remaining = left
            if (left <= 0) break
            delay(COUNTDOWN_TICK_MS)
        }
        if (remaining <= 0 && !state.finished) onTimeout()
    }
    LaunchedEffect(state.finished) {
        if (state.finished) onFinish(state.correctCount, state.keyedTotal)
    }
}

internal class FaPlayState(
    val index: Int,
    val total: Int,
    val selected: Int?,
    val timedSeconds: Int?,
    val remaining: Int
)

@Composable
internal fun androidx.compose.foundation.layout.ColumnScope.FaQuizPlayColumn(
    item: FaQuizItem,
    state: FaPlayState,
    onSelect: (Int) -> Unit,
    onAdvance: () -> Unit
) {
    FaQuizProgressRow(index = state.index, total = state.total, timedSeconds = state.timedSeconds, remaining = state.remaining)

    LazyColumn(
        modifier = Modifier.weight(1f).padding(top = 12.dp),
        verticalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        item { FaQuizStemCard(item) }
        item {
            FaQuizOptionsColumn(item = item, selected = state.selected, onSelect = onSelect)
        }
        if (state.selected != null) {
            item { FaFeedbackPanel(item, state.selected) }
            item {
                FaQuizNextSection(item = item, selected = state.selected, isLast = state.index == state.total - 1, onAdvance = onAdvance)
            }
        }
    }
}

@Composable
private fun faOptionColors(state: FaOptionState): FaOptionColors {
    return when (state) {
        FaOptionState.CORRECT -> FaOptionColors(faGreenTint(), FaCorrectBorder, FaColors.Green, Color.White)
        FaOptionState.WRONG -> FaOptionColors(faRedTint(), FaWrongBorder, FaColors.Red, Color.White)
        FaOptionState.CHOSEN -> FaOptionColors(faGoldTint(), FaColors.Gold, FaColors.Gold, Color.White)
        else -> FaOptionColors(faNeutralOptionBg(), faLine(), faSurface(), faMuted())
    }
}

@Composable
private fun FaOptionBadge(state: FaOptionState) {
    if (state == FaOptionState.CORRECT || state == FaOptionState.WRONG) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .background(if (state == FaOptionState.CORRECT) FaColors.Green else FaColors.Red),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                if (state == FaOptionState.CORRECT) Icons.Filled.Check else Icons.Filled.Close,
                contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp)
            )
        }
    }
}
