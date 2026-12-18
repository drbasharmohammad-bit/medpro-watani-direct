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
     * reading order) that is empty or wrong and not fixed —
     * neither a free given letter nor already hint-revealed, so
     * the -5 hint always buys a NEW letter. Null when the word
     * needs no hint.
     */
    fun hintCell(
        word: CrosswordWord,
        entries: Map<CellPos, Char>,
        fixed: Set<CellPos>
    ): CellPos? {
        val cells = cellsOf(word)
        return cells.indices
            .firstOrNull { entries[cells[it]] != word.letters[it] && cells[it] !in fixed }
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

    // ── الأحرف المعطاة (1.2.88) ──────────────────────────────
    // Derived, never stored: the same board always yields the
    // same given cells, so the 2,800-board pack needs no new
    // field and old saves stay valid. Every word gets at least
    // one free given letter; long words (8-9 letters, the pack's
    // longest) get a second. Crossings are preferred (one given
    // serves two words), then internal letters over a word's
    // first/last, and two givens never sit side by side in one
    // word when an alternative exists. Measured over the whole
    // pack: ≈15.2% of playable cells, max board ≈19.7% — inside
    // the 15-22% band of educational given-letter puzzles.

    private const val LONG_WORD_MIN = 8
    private const val LONG_WORD_GIVENS = 2
    private const val TIE_RANGE = 1000
    private const val BINARY_RADIX = 2
    private const val TERNARY_RADIX = 3
    private const val FNV_OFFSET = 2166136261L
    private const val FNV_PRIME = 16777619L
    private const val FNV_MASK = 0xffffffffL

    /** The board's fixed given cells (deterministic per board). */
    fun givenCells(board: CrosswordBoard): Set<CellPos> {
        if (board.words.isEmpty()) return emptySet()
        val wordCells = board.words.map { cellsOf(it) }
        val cellWords = mutableMapOf<CellPos, MutableList<Int>>()
        wordCells.forEachIndexed { index, cells ->
            cells.forEach { cellWords.getOrPut(it) { mutableListOf() }.add(index) }
        }
        val tie = givenTieBreaks(board, cellWords.keys)
        val chosen = mutableSetOf<CellPos>()

        fun adjacentToGiven(pos: CellPos): Boolean =
            cellWords.getValue(pos).any { index ->
                val cells = wordCells[index]
                val at = cells.indexOf(pos)
                (at > 0 && cells[at - 1] in chosen) ||
                    (at + 1 < cells.size && cells[at + 1] in chosen)
            }

        // Packed lexicographic score: words covered first, then
        // non-adjacency, crossing, internal letters, non-endpoint,
        // and finally the board's deterministic tie-break.
        fun score(pos: CellPos, need: Set<Int>): Int {
            val through = cellWords.getValue(pos)
            val cover = through.count { it in need }
            val internal = through.count { index ->
                val at = wordCells[index].indexOf(pos)
                at > 0 && at + 1 < wordCells[index].size
            }
            var packed = cover
            packed = packed * BINARY_RADIX + if (adjacentToGiven(pos)) 0 else 1
            packed = packed * BINARY_RADIX + if (through.size > 1) 1 else 0
            packed = packed * TERNARY_RADIX + internal
            packed = packed * TERNARY_RADIX +
                (BINARY_RADIX - (through.size - internal))
            return packed * TIE_RANGE + tie.getValue(pos)
        }

        coverEveryWord(wordCells, cellWords, chosen, ::score)
        topUpLongWords(board, wordCells, chosen, ::score)
        return chosen
    }

    /** Phase 1: greedily give until every word holds a given. */
    private fun coverEveryWord(
        wordCells: List<List<CellPos>>,
        cellWords: Map<CellPos, List<Int>>,
        chosen: MutableSet<CellPos>,
        score: (CellPos, Set<Int>) -> Int
    ) {
        var done = false
        while (!done) {
            val uncovered = wordCells.indices
                .filter { index -> wordCells[index].none { it in chosen } }
                .toSet()
            val best = if (uncovered.isEmpty()) {
                null
            } else {
                cellWords.keys
                    .filter { pos ->
                        pos !in chosen &&
                            cellWords.getValue(pos).any { it in uncovered }
                    }
                    .maxByOrNull { score(it, uncovered) }
            }
            if (best == null) done = true else chosen.add(best)
        }
    }

    /** Phase 2: long words (8-9 letters) get a second given. */
    private fun topUpLongWords(
        board: CrosswordBoard,
        wordCells: List<List<CellPos>>,
        chosen: MutableSet<CellPos>,
        score: (CellPos, Set<Int>) -> Int
    ) {
        board.words.forEachIndexed { index, word ->
            while (word.letters.length >= LONG_WORD_MIN &&
                wordCells[index].count { it in chosen } < LONG_WORD_GIVENS
            ) {
                val best = wordCells[index]
                    .filter { it !in chosen }
                    .maxByOrNull { score(it, setOf(index)) } ?: break
                chosen.add(best)
            }
        }
    }

    /** Given cells with their (always correct) solution letters. */
    fun givenEntries(board: CrosswordBoard): Map<CellPos, Char> {
        val solution = solutionGrid(board)
        return givenCells(board).associateWith { solution.getValue(it) }
    }

    /**
     * First cell of [word] the student still has to fill: not yet
     * correct and not fixed (given or hint-revealed). Null when
     * the word needs no typing.
     */
    fun firstOpenCell(
        word: CrosswordWord,
        entries: Map<CellPos, Char>,
        fixed: Set<CellPos>
    ): CellPos? {
        val cells = cellsOf(word)
        return cells.indices
            .firstOrNull { entries[cells[it]] != word.letters[it] && cells[it] !in fixed }
            ?.let { cells[it] }
    }

    /** Editable cell before [from] in [word] (backspace target):
     * fixed given/revealed cells are stepped over, never erased. */
    fun previousEditableCell(
        word: CrosswordWord,
        from: CellPos,
        fixed: Set<CellPos>
    ): CellPos? {
        val cells = cellsOf(word)
        val at = cells.indexOf(from)
        if (at <= 0) return null
        return cells.subList(0, at).lastOrNull { it !in fixed }
    }

    /** Stable per-board tie-break per cell (FNV-1a over the
     * board's identity), so givens differ board to board yet are
     * identical on every open, device and reinstall. */
    private fun givenTieBreaks(
        board: CrosswordBoard,
        cells: Set<CellPos>
    ): Map<CellPos, Int> {
        val fingerprint = board.words.joinToString(";") { word ->
            "${word.letters},${word.row},${word.col},${word.direction.ordinal}"
        }
        return cells.associateWith { pos ->
            var hash = FNV_OFFSET
            for (char in "$fingerprint|${pos.row},${pos.col}") {
                hash = ((hash xor char.code.toLong()) * FNV_PRIME) and FNV_MASK
            }
            (hash % TIE_RANGE).toInt()
        }
    }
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
