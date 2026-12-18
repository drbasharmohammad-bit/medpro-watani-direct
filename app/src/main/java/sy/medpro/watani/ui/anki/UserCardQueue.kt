package sy.medpro.watani.ui.anki

/** Due+fresh queue of [cards] under the shared FSRS store. */
internal fun dueQueue(
    context: android.content.Context,
    cards: List<UserCard>
): List<UserCard> {
    val states = FsrsStore.states(context, cards.map { it.id })
    return UserCardLogic.studyQueue(
        cards = cards,
        dueIds = FsrsStore.dueKeys(context, cards.map { it.id }),
        gradedIds = states.keys
    )
}
