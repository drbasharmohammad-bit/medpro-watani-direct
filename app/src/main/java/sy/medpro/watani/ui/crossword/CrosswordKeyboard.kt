package sy.medpro.watani.ui.crossword

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.MaroonContainer
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.ThmanyahFontFamily
import sy.medpro.watani.ui.theme.lineColor

private val KEYBOARD_ROW_SPACING = 4.dp
private val KEYBOARD_KEY_SPACING = 4.dp
private const val KEY_WEIGHT = 1f
private const val BACKSPACE_KEY_WEIGHT = 1.6f
private val KEY_MIN_HEIGHT = 42.dp
private val KEY_CORNER_RADIUS = 10.dp
private val KEY_BORDER_WIDTH = 1.dp
private val KEY_LABEL_SIZE = 18.sp
private val BACKSPACE_ICON_SIZE = 22.dp

/**
 * Compact Arabic keyboard (1.2.87) covering exactly the pack's
 * alphabet, pinned under the clue lists — it never steals the
 * screen from the grid.
 */
@Composable
internal fun ArabicKeyboard(state: CrosswordPlayState, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(KEYBOARD_ROW_SPACING)
    ) {
        for (row in CrosswordLetters.KEYBOARD_ROWS) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(KEYBOARD_KEY_SPACING)
            ) {
                for (letter in row) {
                    KeyButton(letter.toString(), Modifier.weight(KEY_WEIGHT)) {
                        state.typeLetter(letter)
                    }
                }
                if (row == CrosswordLetters.KEYBOARD_ROWS.last()) {
                    BackspaceKey(Modifier.weight(BACKSPACE_KEY_WEIGHT)) { state.backspace() }
                }
            }
        }
    }
}

@Composable
private fun KeyButton(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .heightIn(min = KEY_MIN_HEIGHT)
            .clip(RoundedCornerShape(KEY_CORNER_RADIUS))
            .background(MaterialTheme.colorScheme.surface)
            .border(KEY_BORDER_WIDTH, lineColor(), RoundedCornerShape(KEY_CORNER_RADIUS))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(text = sy.medpro.watani.data.tr(label),
            fontFamily = ThmanyahFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = KEY_LABEL_SIZE,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun BackspaceKey(modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .heightIn(min = KEY_MIN_HEIGHT)
            .clip(RoundedCornerShape(KEY_CORNER_RADIUS))
            .background(MaroonContainer)
            .border(KEY_BORDER_WIDTH, GoldAccent, RoundedCornerShape(KEY_CORNER_RADIUS))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            Icons.AutoMirrored.Filled.Backspace,
            contentDescription = sy.medpro.watani.data.tr("حذف حرف"),
            tint = MaroonPrimary,
            modifier = Modifier.size(BACKSPACE_ICON_SIZE)
        )
    }
}
