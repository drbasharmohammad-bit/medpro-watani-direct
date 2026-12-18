// Design-token literals (paddings, radii, type sizes) are named
// by their use site here, like Color.kt's palette definitions.
@file:Suppress("MagicNumber")

package sy.medpro.watani.ui.crossword

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.MaroonContainer
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.SuccessGreen
import sy.medpro.watani.ui.theme.ThmanyahFontFamily
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.goldInk
import sy.medpro.watani.ui.theme.lineColor

/**
 * The selected word under the board (1.2.86): its clue, then its
 * letter slots — filled letters shown, missing ones empty boxes —
 * so the student sees what is left to fill in the board above.
 * Tapping a slot moves the cursor there; «كل التلميحات» swaps
 * the keyboard for the أفقي/عمودي lists (any word, any order).
 */
@Composable
internal fun SelectedClueBar(
    state: CrosswordPlayState,
    showClues: Boolean,
    onToggleClues: () -> Unit
) {
    val word = state.board.words[state.selectedWord]
    val number = state.numbering[CellPos(word.row, word.col)] ?: 0
    val direction = if (word.direction == CrosswordDirection.ACROSS) "أفقي" else "عمودي"
    val solved = state.selectedWord in state.solvedWords
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaroonContainer)
            .border(1.dp, GoldAccent, RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "$number $direction" + if (solved) " · ${word.answer}" else "",
                fontFamily = ThmanyahFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = MaroonPrimary,
                modifier = Modifier.weight(1f)
            )
            CluesToggleChip(showClues, onToggleClues)
        }
        Text(
            text = word.clue,
            fontFamily = ThmanyahFontFamily,
            fontSize = 15.sp,
            lineHeight = 22.sp,
            color = MaroonPrimary
        )
        Spacer(modifier = Modifier.height(8.dp))
        WordSlots(state)
        state.message?.let { message ->
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = message,
                fontFamily = ThmanyahFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = goldInk()
            )
        }
    }
}

/** Swaps the keyboard for the أفقي/عمودي clue lists and back. */
@Composable
private fun CluesToggleChip(showClues: Boolean, onToggleClues: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(MaroonPrimary)
            .clickable(onClick = onToggleClues)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(
            text = if (showClues) "لوحة الأحرف" else "كل التلميحات",
            fontFamily = ThmanyahFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            color = GoldAccent
        )
    }
}

/** Letter slots of the selected word, first letter at the
 * start (right in RTL) — the missing letters are the empty
 * boxes; the cursor slot is gold. */
@Composable
private fun WordSlots(state: CrosswordPlayState) {
    val word = state.board.words[state.selectedWord]
    val cells = CrosswordEngine.cellsOf(word)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        for (pos in cells) {
            val letter = state.entries[pos]
            val isCursor = pos == state.selectedCell
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(36.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        when {
                            isCursor -> GoldAccent
                            letter != null -> Color.White
                            else -> Color.White.copy(alpha = 0.45f)
                        }
                    )
                    .border(
                        1.dp,
                        if (isCursor) MaroonPrimary else GoldAccent,
                        RoundedCornerShape(8.dp)
                    )
                    .clickable { state.selectCell(pos) },
                contentAlignment = Alignment.Center
            ) {
                if (letter != null) {
                    Text(
                        text = letter.toString(),
                        fontFamily = ThmanyahFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        color = MaroonPrimary
                    )
                }
            }
        }
    }
}

/** Hint (paid in points), check, and clear for the selected word. */
@Composable
internal fun CrosswordActions(state: CrosswordPlayState) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ActionButton(
            label = "تلميح حرف · ${CrosswordScoring.HINT_COST} نقاط",
            filled = true,
            modifier = Modifier.weight(1.4f)
        ) { state.useHint() }
        ActionButton("تحقق", filled = false, modifier = Modifier.weight(1f)) {
            state.checkWord()
        }
        ActionButton("مسح الكلمة", filled = false, modifier = Modifier.weight(1f)) {
            state.clearWord()
        }
    }
}

@Composable
private fun ActionButton(
    label: String,
    filled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(50))
            .background(if (filled) MaroonPrimary else MaterialTheme.colorScheme.surface)
            .border(1.dp, if (filled) GoldAccent else lineColor(), RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontFamily = ThmanyahFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            color = if (filled) GoldAccent else brandInk()
        )
    }
}

/** أفقي / عمودي clue lists side by side, like the mockup;
 * tapping a clue selects its word. */
@Composable
internal fun ClueLists(state: CrosswordPlayState, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ClueColumn(state, CrosswordDirection.ACROSS, "أفقي", Modifier.weight(1f))
        ClueColumn(state, CrosswordDirection.DOWN, "عمودي", Modifier.weight(1f))
    }
}

@Composable
private fun ClueColumn(
    state: CrosswordPlayState,
    direction: CrosswordDirection,
    title: String,
    modifier: Modifier = Modifier
) {
    val indexes = state.board.words.indices
        .filter { state.board.words[it].direction == direction }
        .sortedBy { state.numbering[CellPos(state.board.words[it].row, state.board.words[it].col)] }
    Column(
        modifier = modifier
            .fillMaxHeight()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, lineColor(), RoundedCornerShape(16.dp))
            .padding(12.dp)
    ) {
        Text(
            text = title,
            fontFamily = ThmanyahFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 17.sp,
            color = brandInk()
        )
        Spacer(modifier = Modifier.height(6.dp))
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
            for (index in indexes) ClueRow(state, index)
        }
    }
}

@Composable
private fun ClueRow(state: CrosswordPlayState, index: Int) {
    val word = state.board.words[index]
    val number = state.numbering[CellPos(word.row, word.col)] ?: 0
    val solved = index in state.solvedWords
    val selected = index == state.selectedWord
    Text(
        text = "$number ${if (solved) word.answer + " · " else ""}${word.clue}",
        fontFamily = ThmanyahFontFamily,
        fontSize = 14.sp,
        lineHeight = 21.sp,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        textDecoration = if (solved) TextDecoration.LineThrough else null,
        color = when {
            solved -> SuccessGreen
            selected -> brandInk()
            else -> MaterialTheme.colorScheme.onSurface
        },
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) MaroonContainer else Color.Transparent)
            .clickable { state.selectWord(index) }
            .padding(horizontal = 8.dp, vertical = 7.dp)
    )
}

/** Arabic keyboard covering exactly the pack's alphabet. */
@Composable
internal fun ArabicKeyboard(state: CrosswordPlayState) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (row in CrosswordLetters.KEYBOARD_ROWS) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                for (letter in row) {
                    KeyButton(letter.toString(), Modifier.weight(1f)) {
                        state.typeLetter(letter)
                    }
                }
                if (row == CrosswordLetters.KEYBOARD_ROWS.last()) {
                    BackspaceKey(Modifier.weight(1.6f)) { state.backspace() }
                }
            }
        }
    }
}

@Composable
private fun KeyButton(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, lineColor(), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontFamily = ThmanyahFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 19.sp,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun BackspaceKey(modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MaroonContainer)
            .border(1.dp, GoldAccent, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            Icons.AutoMirrored.Filled.Backspace,
            contentDescription = "حذف حرف",
            tint = MaroonPrimary,
            modifier = Modifier.size(22.dp)
        )
    }
}
