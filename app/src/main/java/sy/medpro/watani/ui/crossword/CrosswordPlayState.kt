package sy.medpro.watani.ui.crossword

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * One board being played: selection, entries, hints, checking and
 * points, persisted on every change so leaving and returning —
 * or the process dying — resumes the same board. The student may
 * solve in ANY order: tap any horizontal or vertical word (in
 * the grid or in the clue lists) and type.
 */
internal class CrosswordPlayState(
    private val context: Context,
    val subject: CrosswordSubject,
    val boardIndex: Int,
    val board: CrosswordBoard
) {
    val solution: Map<CellPos, Char> = CrosswordEngine.solutionGrid(board)
    val numbering: Map<CellPos, Int> = CrosswordEngine.numbering(board)

    private val saved = CrosswordProgressStore.loadBoard(context, subject.id, boardIndex)

    /** Free fixed given letters (1.2.88), derived from the board
     * itself — never stored, never charged, never erasable. */
    val givenCells: Set<CellPos> = CrosswordEngine.givenCells(board)

    // Saved letters first, givens on top: a given cell always
    // shows its correct letter even over an old save.
    private val initialEntries = saved.entries + CrosswordEngine.givenEntries(board)

    var entries by mutableStateOf(initialEntries)
        private set
    var revealed by mutableStateOf(saved.revealed - givenCells)
        private set
    private var awardedWords: Set<Int> = saved.awardedWords
    private var completionAwarded: Boolean = saved.completionAwarded

    var selectedWord by mutableIntStateOf(firstUnsolvedWord(board, initialEntries))
        private set
    var selectedCell by mutableStateOf<CellPos?>(
        board.words.getOrNull(selectedWord)?.let { word ->
            CrosswordEngine.firstOpenCell(word, initialEntries, givenCells)
                ?: CellPos(word.row, word.col)
        }
    )
        private set
    var wrongMarked by mutableStateOf<Set<CellPos>>(emptySet())
        private set
    var balance by mutableIntStateOf(CrosswordProgressStore.pointsBalance(context))
        private set
    var message by mutableStateOf<String?>(null)

    val solvedWords: Set<Int>
        get() = CrosswordEngine.solvedWordIndexes(board, entries)
    val isComplete: Boolean
        get() = CrosswordEngine.isBoardComplete(board, entries)

    /** Cells the student cannot edit: free givens + paid hints. */
    val fixedCells: Set<CellPos>
        get() = givenCells + revealed

    /** Tap on a grid cell: selects a word through it; tapping a
     * crossing cell of the already-selected word flips direction. */
    fun tapCell(pos: CellPos) {
        if (pos !in solution) return
        val through = CrosswordEngine.wordIndexesAt(board, pos)
        if (through.isEmpty()) return
        selectedWord = when {
            selectedWord in through && through.size > 1 ->
                through.first { it != selectedWord }
            selectedWord in through -> selectedWord
            else -> through.firstOrNull {
                board.words[it].direction == CrosswordDirection.ACROSS
            } ?: through.first()
        }
        selectedCell = pos
        message = null
    }

    /** Tap on a clue: selects that word at its first open cell. */
    fun selectWord(index: Int) {
        if (index !in board.words.indices) return
        selectedWord = index
        val word = board.words[index]
        selectedCell = CrosswordEngine.firstOpenCell(word, entries, fixedCells)
            ?: CellPos(word.row, word.col)
        message = null
    }

    /** Move the cursor inside the selected word (grid tap). */
    fun selectCell(pos: CellPos) {
        if (pos !in CrosswordEngine.cellsOf(board.words[selectedWord])) return
        selectedCell = pos
        message = null
    }

    fun typeLetter(raw: Char) {
        val cell = selectedCell ?: return
        // Typing on a fixed (given/revealed) or solved cell never
        // edits it and never sticks: the cursor just moves on to
        // the next cell that still needs a letter.
        if (cell in fixedCells || this.isLocked(cell)) {
            advanceFrom(cell)
            return
        }
        val letter = CrosswordLetters.normalize(raw)
        entries = entries + (cell to letter)
        wrongMarked = wrongMarked - cell
        afterChange()
        advanceFrom(cell)
    }

    fun backspace() {
        val cell = selectedCell ?: return
        if (cell !in fixedCells && !this.isLocked(cell) && entries[cell] != null) {
            entries = entries - cell
            wrongMarked = wrongMarked - cell
            afterChange()
            return
        }
        CrosswordEngine.previousEditableCell(
            board.words[selectedWord], cell, fixedCells
        )?.let { selectedCell = it }
    }

    /** Paid hint: reveals one letter of the selected word. */
    fun useHint() {
        val word = board.words[selectedWord]
        val target = CrosswordEngine.hintCell(word, entries, fixedCells)
        if (target == null) {
            message = "هذه الكلمة محلولة، اختر كلمة ثانية"
            return
        }
        if (!CrosswordScoring.canAffordHint(balance)) {
            message = "نقاطك لا تكفي للتلميح، حلّ كلمة واكسب نقاطاً"
            return
        }
        balance = CrosswordProgressStore.addPoints(context, -CrosswordScoring.HINT_COST)
        revealed = revealed + target
        entries = entries + (target to word.letters[
            CrosswordEngine.cellsOf(word).indexOf(target)
        ])
        selectedCell = CrosswordEngine.firstOpenCell(word, entries, fixedCells)
            ?: target
        message = "كشفنا لك حرفاً مقابل ${CrosswordScoring.HINT_COST} نقاط"
        afterChange()
    }

    /** «تحقق»: marks the selected word's wrong letters. */
    fun checkWord() {
        val word = board.words[selectedWord]
        wrongMarked = CrosswordEngine.wrongCells(word, entries)
        message = when {
            CrosswordEngine.isWordSolved(word, entries) -> "صحيحة، أحسنت"
            wrongMarked.isNotEmpty() -> "في حرف غلط بهذه الكلمة"
            else -> "الكلمة لم تكتمل بعد"
        }
    }

    /** Clears the selected word's own letters (given, revealed
     * and crossing-solved letters stay). */
    fun clearWord() {
        val word = board.words[selectedWord]
        val removable = CrosswordEngine.cellsOf(word)
            .filter { it !in fixedCells && !this.isLocked(it) }
            .toSet()
        entries = entries - removable
        wrongMarked = wrongMarked - removable
        selectedCell = CrosswordEngine.firstOpenCell(word, entries, fixedCells)
            ?: CrosswordEngine.cellsOf(word).firstOrNull()
        afterChange()
    }

    private fun advanceFrom(cell: CellPos) {
        val word = board.words[selectedWord]
        val next = CrosswordEngine.nextCell(word, cell, entries)
        if (next != null) {
            selectedCell = next
        } else if (CrosswordEngine.isWordSolved(word, entries)) {
            val nextWord = board.words.indices.firstOrNull { it !in solvedWords }
            if (nextWord != null) selectWord(nextWord)
        }
    }

    /** Awards fresh solves, persists, and celebrates completion. */
    private fun afterChange() {
        val solved = solvedWords
        val earned = CrosswordScoring.newlyEarned(
            solvedNow = solved,
            awardedBefore = awardedWords,
            boardComplete = isComplete,
            completionAwardedBefore = completionAwarded
        )
        if (earned > 0) {
            balance = CrosswordProgressStore.addPoints(context, earned)
            awardedWords = awardedWords + solved
            if (isComplete) completionAwarded = true
        }
        // Givens are derived on every open, so they are filtered
        // out of the save: merely opening a board never marks it
        // started, and pre-1.2.88 saves read back unchanged.
        CrosswordProgressStore.saveBoard(
            context, subject.id, boardIndex,
            CrosswordBoardProgress(
                entries - givenCells, revealed - givenCells,
                awardedWords, completionAwarded
            )
        )
        if (isComplete) message = "أكملت اللوحة كلها، أحسنت"
    }

}

private fun firstUnsolvedWord(board: CrosswordBoard, entries: Map<CellPos, Char>): Int =
    board.words.indices.firstOrNull {
        !CrosswordEngine.isWordSolved(board.words[it], entries)
    } ?: 0
