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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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
 * The selected clue under the grid (1.2.87, classic form): its
 * number + direction and the clue text, with previous/next clue
 * arrows like the newspaper apps. Letters are typed inside the
 * grid cells themselves — there are NO letter slots outside the
 * grid, and the full numbered clue lists always sit under it.
 */
@Composable
internal fun SelectedClueBar(state: CrosswordPlayState) {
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
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ClueNavChip("السابق") { state.selectRelative(-1) }
            Column(modifier = Modifier.weight(1f)) {
                Text(text = sy.medpro.watani.data.tr("$number $direction (${word.letters.length})" +
                        if (solved) " · ${word.answer}" else ""),
                    fontFamily = ThmanyahFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = MaroonPrimary
                )
                Text(
                    text = word.clue,
                    fontFamily = ThmanyahFontFamily,
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                    color = MaroonPrimary
                )
            }
            ClueNavChip("التالي") { state.selectRelative(1) }
        }
        state.message?.let { message ->
            Spacer(modifier = Modifier.height(6.dp))
            Text(text = sy.medpro.watani.data.tr(message),
                fontFamily = ThmanyahFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = goldInk()
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(text = sy.medpro.watani.data.tr("الخلايا الذهبية المنقّطة: أحرف معطاة ثابتة مجانية"),
            fontFamily = ThmanyahFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            color = goldInk()
        )
    }
}

/** Previous/next clue chip of the clue bar. */
@Composable
private fun ClueNavChip(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(MaroonPrimary)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(text = sy.medpro.watani.data.tr(label),
            fontFamily = ThmanyahFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            color = GoldAccent,
            maxLines = 1
        )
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
            label = sy.medpro.watani.data.tr("تلميح حرف · ${CrosswordScoring.HINT_COST} نقاط"),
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
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(50))
            .background(if (filled) MaroonPrimary else MaterialTheme.colorScheme.surface)
            .border(1.dp, if (filled) GoldAccent else lineColor(), RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text = sy.medpro.watani.data.tr(label),
            fontFamily = ThmanyahFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            maxLines = 1,
            color = if (filled) GoldAccent else brandInk()
        )
    }
}

/**
 * The numbered clue lists under the grid (1.2.87, the classic
 * newspaper form): أفقي and عمودي side by side, each clue
 * numbered to match its starting cell, with its letter count.
 * Always visible under the grid — tapping any clue selects and
 * highlights its word in the grid, in any order.
 */
@Composable
internal fun ClueLists(state: CrosswordPlayState) {
    Row(
        modifier = Modifier.fillMaxWidth(),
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
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, lineColor(), RoundedCornerShape(16.dp))
            .padding(12.dp)
    ) {
        Text(text = sy.medpro.watani.data.tr(title),
            fontFamily = ThmanyahFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 17.sp,
            color = brandInk()
        )
        Spacer(modifier = Modifier.height(6.dp))
        for (index in indexes) ClueRow(state, index)
    }
}

@Composable
private fun ClueRow(state: CrosswordPlayState, index: Int) {
    val word = state.board.words[index]
    val number = state.numbering[CellPos(word.row, word.col)] ?: 0
    val solved = index in state.solvedWords
    val selected = index == state.selectedWord
    Text(text = sy.medpro.watani.data.tr("$number. ${if (solved) word.answer + " · " else ""}" +
            "${word.clue} (${word.letters.length})"),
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
