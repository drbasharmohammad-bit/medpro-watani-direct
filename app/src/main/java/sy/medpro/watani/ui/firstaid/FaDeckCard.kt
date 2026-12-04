package sy.medpro.watani.ui.firstaid

/** One card in a review deck: its owning unit + index inside that
 * unit's flashcards (the FirstAidSrs key is "<unitId>#<index>"). */
data class FaDeckCard(
    val unitId: String,
    val cardIndex: Int,
    val front: String,
    val back: String
)
