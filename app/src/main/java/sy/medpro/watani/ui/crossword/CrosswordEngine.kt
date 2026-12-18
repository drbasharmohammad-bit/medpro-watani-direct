@file:Suppress("TooManyFunctions") // 1.2.85 new-feature UI/logic bundles; reviewed against detekt report.

package sy.medpro.watani.ui.crossword

/**
 * Pure board logic — no Android, no Compose: unit-tested directly.
 *
 * Coordinates are DATA coordinates: a horizontal word's letters
 * run col, col+1, … and a vertical word's run row, row+1, ….
 * The screen mirrors columns for display ([displayCol]) so an
 * Arabic horizontal word reads right-to-left, exactly like the
 * approved mockup; every rule here stays in data coordinates.
 */
object CrosswordEngine {

    /** The cells a word occupies, in reading order. */
    fun cellsOf(word: CrosswordWord): List<CellPos> =
        word.letters.indices.map { i ->
            when (word.direction) {
                CrosswordDirection.ACROSS -> CellPos(word.row, word.col + i)
                CrosswordDirection.DOWN -> CellPos(word.row + i, word.col)
            }
        }

    /** Solution letter per playable cell (blocked cells absent). */
    fun solutionGrid(board: CrosswordBoard): Map<CellPos, Char> {
        val grid = mutableMapOf<CellPos, Char>()
        for (word in board.words) {
            val cells = cellsOf(word)
            for (i in cells.indices) grid[cells[i]] = word.letters[i]
        }
        return grid
    }

    /**
     * Clue numbers in display reading order (top row first, each
     * row right-to-left): a cell that starts any word takes the
     * next number, shared by its horizontal and vertical words.
     */
    fun numbering(board: CrosswordBoard): Map<CellPos, Int> {
        val starts = board.words.map { CellPos(it.row, it.col) }.toSet()
        val numbers = mutableMapOf<CellPos, Int>()
        var next = 1
        for (row in 0 until board.rows) {
            for (col in board.cols - 1 downTo 0) {
                val pos = CellPos(row, col)
                if (pos in starts) numbers[pos] = next++
            }
        }
        return numbers
    }

    /** Indexes of the words passing through [pos] (0, 1 or 2). */
    fun wordIndexesAt(board: CrosswordBoard, pos: CellPos): List<Int> =
        board.words.indices.filter { pos in cellsOf(board.words[it]) }

    fun isWordSolved(word: CrosswordWord, entries: Map<CellPos, Char>): Boolean {
        val cells = cellsOf(word)
        return cells.indices.all { entries[cells[it]] == word.letters[it] }
    }

    fun solvedWordIndexes(board: CrosswordBoard, entries: Map<CellPos, Char>): Set<Int> =
        board.words.indices.filter { isWordSolved(board.words[it], entries) }.toSet()

    fun isBoardComplete(board: CrosswordBoard, entries: Map<CellPos, Char>): Boolean =
        board.words.isNotEmpty() && board.words.all { isWordSolved(it, entries) }

    /** Cells of [word] currently filled with a wrong letter. */
    fun wrongCells(word: CrosswordWord, entries: Map<CellPos, Char>): Set<CellPos> {
        val cells = cellsOf(word)
        return cells.indices
            .filter { entries[cells[it]] != null && entries[cells[it]] != word.letters[it] }
            .map { cells[it] }
            .toSet()
    }

    /**
     * The cell a paid hint reveals in [word]: the first cell (in
     * reading order) that is empty or wrong and not already
     * revealed; null when the word needs no hint.
     */
    fun hintCell(
        word: CrosswordWord,
        entries: Map<CellPos, Char>,
        revealed: Set<CellPos>
    ): CellPos? {
        val cells = cellsOf(word)
        return cells.indices
            .firstOrNull { entries[cells[it]] != word.letters[it] && cells[it] !in revealed }
            ?.let { cells[it] }
    }

    /**
     * Where the cursor goes after typing at [from] inside [word]:
     * the next cell that is not already correct, wrapping to the
     * word's first not-correct cell; null when the word is done.
     */
    fun nextCell(
        word: CrosswordWord,
        from: CellPos,
        entries: Map<CellPos, Char>
    ): CellPos? {
        val cells = cellsOf(word)
        val start = cells.indexOf(from)
        if (start < 0) return cells.firstOrNull()
        val ordered = cells.drop(start + 1) + cells.take(start + 1)
        return ordered.firstOrNull { pos ->
            entries[pos] != word.letters[cells.indexOf(pos)]
        }
    }

    /** Data column → display column (mirror for RTL reading). */
    fun displayCol(board: CrosswordBoard, col: Int): Int = board.cols - 1 - col
}

/** Letter folding for typed input: the pack's letters are
 * normalised (ا ة ي و …), so hamza/alef variants a student may
 * type fold onto the pack's own alphabet. */
object CrosswordLetters {

    private val FOLDS = mapOf(
        'أ' to 'ا', 'إ' to 'ا', 'آ' to 'ا', 'ٱ' to 'ا',
        'ى' to 'ي', 'ئ' to 'ي', 'ؤ' to 'و'
    )

    fun normalize(letter: Char): Char = FOLDS[letter] ?: letter

    /** The on-screen keyboard rows, in Arabic reading order
     * (first key = rightmost). Covers exactly the pack's
     * 30-letter alphabet. */
    val KEYBOARD_ROWS: List<List<Char>> = listOf(
        listOf('د', 'ج', 'ح', 'خ', 'ه', 'ع', 'غ', 'ف', 'ق', 'ث', 'ص', 'ض'),
        listOf('ط', 'ك', 'م', 'ن', 'ت', 'ا', 'ل', 'ب', 'ي', 'س', 'ش'),
        listOf('ظ', 'ز', 'و', 'ة', 'ر', 'ذ', 'ء')
    )
}

/**
 * Points, kept INSIDE the game: the app has no spendable-points
 * wallet (the weekly leaderboard is derived from study progress,
 * not a balance), so crossword points are earned and spent here
 * only — a hint is paid from what solving earned. Wiring the
 * totals into the weekly leaderboard needs a server endpoint and
 * is deliberately not faked client-side.
 */
object CrosswordScoring {

    const val STARTER_POINTS = 30
    const val WORD_POINTS = 10
    const val BOARD_BONUS = 50
    const val HINT_COST = 5

    fun canAffordHint(balance: Int): Boolean = balance >= HINT_COST

    /** Points a fresh solve state earns over what was awarded. */
    fun newlyEarned(
        solvedNow: Set<Int>,
        awardedBefore: Set<Int>,
        boardComplete: Boolean,
        completionAwardedBefore: Boolean
    ): Int {
        val words = (solvedNow - awardedBefore).size * WORD_POINTS
        val bonus = if (boardComplete && !completionAwardedBefore) BOARD_BONUS else 0
        return words + bonus
    }
}
