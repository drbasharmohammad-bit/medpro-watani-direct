package sy.medpro.watani.ui.crossword

/** Previous/next clue in numbering order (أفقي before عمودي
 * on a shared number), wrapping — the clue-bar arrows. Any
 * word stays reachable in any order from grid or clue lists. */
internal fun CrosswordPlayState.selectRelative(delta: Int) {
    val ordered = board.words.indices.sortedWith(
        compareBy(
            { numbering[CellPos(board.words[it].row, board.words[it].col)] ?: 0 },
            { board.words[it].direction.ordinal }
        )
    )
    if (ordered.isEmpty()) return
    val at = ordered.indexOf(selectedWord).coerceAtLeast(0)
    val next = ordered[(at + delta).mod(ordered.size)]
    selectWord(next)
}
