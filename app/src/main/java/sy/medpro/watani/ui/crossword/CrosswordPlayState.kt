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

    var entries by mutableStateOf(saved.entries)
        private set
    var revealed by mutableStateOf(saved.revealed)
        private set
    private var awardedWords: Set<Int> = saved.awardedWords
    private var completionAwarded: Boolean = saved.completionAwarded

    var selectedWord by mutableIntStateOf(firstUnsolvedWord(board, saved.entries))
        private set
    var selectedCell by mutableStateOf<CellPos?>(firstCellOf(board, selectedWord))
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
        selectedCell = CrosswordEngine.cellsOf(word)
            .firstOrNull { entries[it] != solution[it] }
            ?: CellPos(word.row, word.col)
        message = null
    }

    /** Tap on a letter slot under the clue: moves the cursor
     * inside the selected word without changing the word. */
    fun selectCell(pos: CellPos) {
        if (pos !in CrosswordEngine.cellsOf(board.words[selectedWord])) return
        selectedCell = pos
        message = null
    }

    fun typeLetter(raw: Char) {
        val cell = selectedCell ?: return
        if (cell in revealed || isLocked(cell)) return
        val letter = CrosswordLetters.normalize(raw)
        entries = entries + (cell to letter)
        wrongMarked = wrongMarked - cell
        afterChange()
        advanceFrom(cell)
    }

    fun backspace() {
        val cell = selectedCell ?: return
        if (cell !in revealed && !isLocked(cell) && entries[cell] != null) {
            entries = entries - cell
            wrongMarked = wrongMarked - cell
            afterChange()
            return
        }
        val cells = CrosswordEngine.cellsOf(board.words[selectedWord])
        val index = cells.indexOf(cell)
        if (index > 0) selectedCell = cells[index - 1]
    }

    /** Paid hint: reveals one letter of the selected word. */
    fun useHint() {
        val word = board.words[selectedWord]
        val target = CrosswordEngine.hintCell(word, entries, revealed)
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
        selectedCell = target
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

    /** Clears the selected word's own letters (revealed and
     * crossing-solved letters stay). */
    fun clearWord() {
        val word = board.words[selectedWord]
        val removable = CrosswordEngine.cellsOf(word)
            .filter { it !in revealed && !isLocked(it) }
            .toSet()
        entries = entries - removable
        wrongMarked = wrongMarked - removable
        selectedCell = CrosswordEngine.cellsOf(word).firstOrNull()
        afterChange()
    }

    /** A cell is locked when it belongs to a solved word. */
    fun isLocked(cell: CellPos): Boolean =
        CrosswordEngine.wordIndexesAt(board, cell).any { it in solvedWords }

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
        CrosswordProgressStore.saveBoard(
            context, subject.id, boardIndex,
            CrosswordBoardProgress(entries, revealed, awardedWords, completionAwarded)
        )
        if (isComplete) message = "أكملت اللوحة كلها، أحسنت"
    }

}

private fun firstUnsolvedWord(board: CrosswordBoard, entries: Map<CellPos, Char>): Int =
    board.words.indices.firstOrNull {
        !CrosswordEngine.isWordSolved(board.words[it], entries)
    } ?: 0

private fun firstCellOf(board: CrosswordBoard, wordIndex: Int): CellPos? =
    board.words.getOrNull(wordIndex)?.let { CellPos(it.row, it.col) }
