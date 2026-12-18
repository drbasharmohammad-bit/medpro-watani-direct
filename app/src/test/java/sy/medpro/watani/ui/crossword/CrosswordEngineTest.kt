package sy.medpro.watani.ui.crossword

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Engine rules pinned on a hand-built crossing board:
 *   . . . . .
 *   . ق ل ب .   (أفقي: قلب)
 *   . م . ي .
 *   . ر . ت .
 * (عمودي: قمر at col 1, بيت at col 3)
 */
class CrosswordEngineTest {

    private fun word(
        letters: String,
        row: Int,
        col: Int,
        direction: CrosswordDirection
    ) = CrosswordWord(
        answer = letters, letters = letters, row = row, col = col,
        direction = direction, clue = "دليل", source = "مصدر", ref = "1", kind = "نوع"
    )

    private val board = CrosswordBoard(
        rows = 4, cols = 5,
        words = listOf(
            word("قلب", 1, 1, CrosswordDirection.ACROSS),
            word("قمر", 1, 1, CrosswordDirection.DOWN),
            word("بيت", 1, 3, CrosswordDirection.DOWN)
        )
    )

    @Test
    fun cellsRunInReadingOrderPerDirection() {
        assertEquals(
            listOf(CellPos(1, 1), CellPos(1, 2), CellPos(1, 3)),
            CrosswordEngine.cellsOf(board.words[0])
        )
        assertEquals(
            listOf(CellPos(1, 1), CellPos(2, 1), CellPos(3, 1)),
            CrosswordEngine.cellsOf(board.words[1])
        )
    }

    @Test
    fun solutionGridHoldsCrossingsAndSkipsBlockedCells() {
        val grid = CrosswordEngine.solutionGrid(board)
        assertEquals('ق', grid[CellPos(1, 1)])
        assertEquals('ب', grid[CellPos(1, 3)])
        assertEquals('ت', grid[CellPos(3, 3)])
        assertFalse(CellPos(0, 0) in grid)
        assertEquals(7, grid.size)
    }

    @Test
    fun numberingFollowsDisplayReadingOrderRightToLeft() {
        val numbers = CrosswordEngine.numbering(board)
        // Row 1 scanned right-to-left: col 3 (بيت) before col 1.
        assertEquals(1, numbers[CellPos(1, 3)])
        assertEquals(2, numbers[CellPos(1, 1)])
        assertEquals(2, numbers.size)
    }

    @Test
    fun wordsAtFindsBothDirectionsAtACrossing() {
        assertEquals(listOf(0, 1), CrosswordEngine.wordIndexesAt(board, CellPos(1, 1)))
        assertEquals(listOf(0), CrosswordEngine.wordIndexesAt(board, CellPos(1, 2)))
        assertTrue(CrosswordEngine.wordIndexesAt(board, CellPos(0, 0)).isEmpty())
    }

    @Test
    fun solvedDetectionAndCompletion() {
        val partial = mapOf(CellPos(1, 1) to 'ق', CellPos(1, 2) to 'ل', CellPos(1, 3) to 'ب')
        assertTrue(CrosswordEngine.isWordSolved(board.words[0], partial))
        assertFalse(CrosswordEngine.isBoardComplete(board, partial))
        val full = CrosswordEngine.solutionGrid(board)
        assertTrue(CrosswordEngine.isBoardComplete(board, full))
        assertEquals(setOf(0, 1, 2), CrosswordEngine.solvedWordIndexes(board, full))
    }

    @Test
    fun wrongCellsOnlyMarkFilledWrongLetters() {
        val entries = mapOf(CellPos(1, 1) to 'ق', CellPos(1, 2) to 'م')
        assertEquals(
            setOf(CellPos(1, 2)),
            CrosswordEngine.wrongCells(board.words[0], entries)
        )
    }

    @Test
    fun hintRevealsFirstOpenCellAndSkipsRevealed() {
        val entries = mapOf(CellPos(1, 1) to 'ق')
        assertEquals(
            CellPos(1, 2),
            CrosswordEngine.hintCell(board.words[0], entries, emptySet())
        )
        assertEquals(
            CellPos(1, 3),
            CrosswordEngine.hintCell(board.words[0], entries, setOf(CellPos(1, 2)))
        )
        assertNull(
            CrosswordEngine.hintCell(
                board.words[0], CrosswordEngine.solutionGrid(board), emptySet()
            )
        )
    }

    @Test
    fun nextCellAdvancesToNextOpenCellAndWraps() {
        val entries = mapOf(CellPos(1, 2) to 'ل')
        assertEquals(
            CellPos(1, 3),
            CrosswordEngine.nextCell(board.words[0], CellPos(1, 1), entries)
        )
        assertEquals(
            CellPos(1, 1),
            CrosswordEngine.nextCell(board.words[0], CellPos(1, 3), entries)
        )
        assertNull(
            CrosswordEngine.nextCell(
                board.words[0], CellPos(1, 1), CrosswordEngine.solutionGrid(board)
            )
        )
    }

    @Test
    fun displayColumnMirrorsDataColumn() {
        assertEquals(4, CrosswordEngine.displayCol(board, 0))
        assertEquals(0, CrosswordEngine.displayCol(board, 4))
        assertEquals(2, CrosswordEngine.displayCol(board, 2))
    }

    @Test
    fun typedVariantsFoldOntoPackAlphabet() {
        assertEquals('ا', CrosswordLetters.normalize('أ'))
        assertEquals('ا', CrosswordLetters.normalize('إ'))
        assertEquals('ي', CrosswordLetters.normalize('ى'))
        assertEquals('و', CrosswordLetters.normalize('ؤ'))
        assertEquals('ق', CrosswordLetters.normalize('ق'))
        assertEquals('ة', CrosswordLetters.normalize('ة'))
    }

    @Test
    fun keyboardCoversPackAlphabetExactlyOnce() {
        val keys = CrosswordLetters.KEYBOARD_ROWS.flatten()
        assertEquals(30, keys.size)
        assertEquals(keys.size, keys.toSet().size)
        assertTrue('ذ' in keys && 'ء' in keys && 'ة' in keys)
    }
}

class CrosswordScoringTest {

    @Test
    fun hintNeedsEnoughBalance() {
        assertFalse(CrosswordScoring.canAffordHint(CrosswordScoring.HINT_COST - 1))
        assertTrue(CrosswordScoring.canAffordHint(CrosswordScoring.HINT_COST))
        assertTrue(CrosswordScoring.canAffordHint(CrosswordScoring.STARTER_POINTS))
    }

    @Test
    fun onlyFreshSolvesEarnAndBonusPaysOnce() {
        assertEquals(
            CrosswordScoring.WORD_POINTS,
            CrosswordScoring.newlyEarned(setOf(0), emptySet(), false, false)
        )
        assertEquals(
            0,
            CrosswordScoring.newlyEarned(setOf(0), setOf(0), false, false)
        )
        assertEquals(
            CrosswordScoring.WORD_POINTS + CrosswordScoring.BOARD_BONUS,
            CrosswordScoring.newlyEarned(setOf(0, 1), setOf(0), true, false)
        )
        assertEquals(
            0,
            CrosswordScoring.newlyEarned(setOf(0, 1), setOf(0, 1), true, true)
        )
    }
}

class CrosswordSubjectsTest {

    @Test
    fun subjectIndexIsCompleteWithMixedLast() {
        assertEquals(28, CrosswordSubjects.ALL.size)
        assertEquals(28, CrosswordSubjects.ALL.map { it.id }.toSet().size)
        assertEquals("منوّعة", CrosswordSubjects.mixed().name)
        assertTrue(CrosswordSubjects.ALL.all { it.boardCount == 100 })
        assertTrue(CrosswordSubjects.ALL.none { it.name.contains("حماة") })
    }

    @Test
    fun dailyBoardRotatesThroughMixedPack() {
        assertEquals(0, CrosswordSubjects.dailyBoardIndex(1))
        assertEquals(99, CrosswordSubjects.dailyBoardIndex(100))
        assertEquals(0, CrosswordSubjects.dailyBoardIndex(101))
        assertEquals(64, CrosswordSubjects.dailyBoardIndex(365))
    }
}
