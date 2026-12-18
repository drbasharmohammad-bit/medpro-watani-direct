// Design-token literals (cell radii, zoom bounds, font ratios)
// are named by their use site in this file, like Color.kt's
// palette definitions; the logic constants live in the engine.
@file:Suppress("MagicNumber")

package sy.medpro.watani.ui.crossword

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.theme.DarkMaroonSurfaceVariant
import sy.medpro.watani.ui.theme.ErrorRed
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.GoldAccentDark
import sy.medpro.watani.ui.theme.MaroonContainer
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.SuccessGreen
import sy.medpro.watani.ui.theme.ThmanyahFontFamily
import sy.medpro.watani.ui.theme.lineColor
import sy.medpro.watani.ui.theme.wataniDarkTheme
import kotlin.math.floor

/**
 * The full board, movable: drag to pan, pinch to zoom (the
 * owner's «شبكة كاملة متحركة سحب وتكبير بإصبعين»), tap any cell
 * to select its word. Columns are mirrored for display so
 * horizontal Arabic words read right-to-left; blocked cells are
 * the mockup's maroon squares.
 */
@Composable
internal fun CrosswordGrid(state: CrosswordPlayState, modifier: Modifier = Modifier) {
    val board = state.board
    var scale by remember(board) { mutableFloatStateOf(1f) }
    var pan by remember(board) { mutableStateOf(Offset.Zero) }
    val transformState = rememberTransformableState { zoomChange, panChange, _ ->
        scale = (scale * zoomChange).coerceIn(1f, 3.5f)
        pan = if (scale <= 1f) Offset.Zero else pan + panChange
    }
    BoxWithConstraints(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, lineColor(), RoundedCornerShape(18.dp))
            .padding(8.dp),
        contentAlignment = Alignment.Center
    ) {
        val cell = minOf(maxWidth / board.cols, maxHeight / board.rows)
        val gridWidth = cell * board.cols
        val gridHeight = cell * board.rows
        val density = LocalDensity.current
        Box(
            modifier = Modifier
                .size(gridWidth, gridHeight)
                .pointerInput(board, cell) {
                    detectTapGestures { tap ->
                        // Hit testing already maps through the
                        // graphicsLayer transform, so the tap is in
                        // unscaled grid coordinates at any zoom.
                        val cellPx = with(density) { cell.toPx() }
                        val displayCol = floor(tap.x / cellPx).toInt()
                        val row = floor(tap.y / cellPx).toInt()
                        if (row in 0 until board.rows && displayCol in 0 until board.cols) {
                            state.tapCell(CellPos(row, board.cols - 1 - displayCol))
                        }
                    }
                }
                .transformable(transformState)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = pan.x
                    translationY = pan.y
                    transformOrigin = TransformOrigin(0f, 0f)
                }
        ) {
            GridCells(state, cell)
        }
        if (scale > 1.05f) {
            ResetZoomChip(Modifier.align(Alignment.BottomStart)) {
                scale = 1f
                pan = Offset.Zero
            }
        }
    }
}

@Composable
private fun ResetZoomChip(modifier: Modifier, onReset: () -> Unit) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(MaroonPrimary)
            .pointerInput(Unit) { detectTapGestures { onReset() } }
            .padding(horizontal = 14.dp, vertical = 7.dp)
    ) {
        Text(
            text = "إعادة الحجم",
            color = Color.White,
            fontFamily = ThmanyahFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp
        )
    }
}

@Composable
private fun GridCells(state: CrosswordPlayState, cell: Dp) {
    // Cells are laid out in explicit visual columns (mirrored
    // data), so the row direction is pinned LTR; the tap math in
    // CrosswordGrid uses the same visual coordinates.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column {
            for (row in 0 until state.board.rows) GridRow(state, row, cell)
        }
    }
}

@Composable
private fun GridRow(state: CrosswordPlayState, row: Int, cell: Dp) {
    Row {
        // Visual column 0 is the left edge and holds data column
        // cols-1, so horizontal words read right-to-left.
        for (displayCol in 0 until state.board.cols) {
            GridCell(state, CellPos(row, state.board.cols - 1 - displayCol), cell)
        }
    }
}

@Composable
private fun GridCell(state: CrosswordPlayState, pos: CellPos, cell: Dp) {
    val playable = pos in state.solution
    val letter = state.entries[pos]
    Box(
        modifier = Modifier
            .size(cell)
            .padding(1.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(cellBackground(state, pos, playable))
            .border(0.5.dp, lineColor(), RoundedCornerShape(4.dp))
            .semantics {
                contentDescription = if (playable) {
                    "خلية ${state.numbering[pos]?.toString() ?: ""} ${letter ?: "فارغة"}"
                } else {
                    "خلية مغلقة"
                }
            },
        contentAlignment = Alignment.Center
    ) {
        if (playable) {
            state.numbering[pos]?.let { number ->
                Text(
                    text = number.toString(),
                    fontSize = (cell.value * 0.30f).coerceAtLeast(7f).sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = (-2).dp, y = 0.dp)
                )
            }
            if (letter != null) {
                Text(
                    text = letter.toString(),
                    fontFamily = ThmanyahFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = (cell.value * 0.58f).sp,
                    color = letterColor(state, pos)
                )
            }
        }
    }
}

@Composable
private fun cellBackground(state: CrosswordPlayState, pos: CellPos, playable: Boolean): Color {
    if (!playable) return MaroonPrimary
    val selectedCells = CrosswordEngine.cellsOf(state.board.words[state.selectedWord])
    return when {
        pos == state.selectedCell -> GoldAccent
        pos in state.wrongMarked -> ErrorRed.copy(alpha = 0.20f)
        pos in selectedCells -> MaroonContainer
        state.isLocked(pos) -> SuccessGreen.copy(alpha = 0.16f)
        wataniDarkTheme() -> DarkMaroonSurfaceVariant
        else -> Color.White
    }
}

@Composable
private fun letterColor(state: CrosswordPlayState, pos: CellPos): Color = when {
    pos in state.revealed -> if (wataniDarkTheme()) GoldAccent else GoldAccentDark
    pos == state.selectedCell -> MaroonPrimary
    else -> MaterialTheme.colorScheme.onSurface
}
