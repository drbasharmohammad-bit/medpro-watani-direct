package sy.medpro.watani.anki

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import sy.medpro.watani.ui.anki.UserCard
import sy.medpro.watani.ui.anki.UserCardLogic

/**
 * Manual FSRS card (1.2.85): the hand-filled draft rules and the
 * due-session queue. The card itself is stored by UserCards and
 * scheduled by the shared FsrsStore under its own id — covered by
 * CardsAndToolsIntegrationTest; here only the pure decisions.
 */
class UserCardLogicTest {

    private fun card(id: String) = UserCard(
        id = id,
        front = "وجه $id",
        back = "خلف $id",
        createdAtMillis = 0L
    )

    @Test
    fun savableOnlyWhenBothFacesCarryText() {
        assertTrue(UserCardLogic.isSavable("ما العلامة الأشيع؟", "ضيق النفس"))
        assertFalse(UserCardLogic.isSavable("", "ضيق النفس"))
        assertFalse(UserCardLogic.isSavable("ما العلامة الأشيع؟", ""))
        assertFalse(UserCardLogic.isSavable("", ""))
    }

    @Test
    fun whitespaceAloneNeverSaves() {
        assertFalse(UserCardLogic.isSavable("   ", "ضيق النفس"))
        assertFalse(UserCardLogic.isSavable("ما العلامة الأشيع؟", " \n\t "))
        assertTrue(UserCardLogic.isSavable("  سؤال  ", "  جواب  "))
    }

    @Test
    fun queuePutsDueFirstInDueOrderThenFresh() {
        val cards = listOf(card("u1"), card("u2"), card("u3"), card("u4"))
        // u3 due before u1 (earliest first); u2 graded, not due;
        // u4 never graded.
        val queue = UserCardLogic.studyQueue(
            cards = cards,
            dueIds = listOf("u3", "u1"),
            gradedIds = setOf("u1", "u2", "u3")
        )
        assertEquals(listOf("u3", "u1", "u4"), queue.map { it.id })
    }

    @Test
    fun gradedNotDueStaysOutAndUnknownDueIdsAreIgnored() {
        val cards = listOf(card("u1"), card("u2"))
        val queue = UserCardLogic.studyQueue(
            cards = cards,
            dueIds = listOf("uX"),
            gradedIds = setOf("u1", "u2")
        )
        assertTrue(queue.isEmpty())
    }

    @Test
    fun freshOnlyQueueKeepsListOrder() {
        val cards = listOf(card("u2"), card("u1"))
        val queue = UserCardLogic.studyQueue(cards, emptyList(), emptySet())
        assertEquals(listOf("u2", "u1"), queue.map { it.id })
    }

    @Test
    fun emptyDeckGivesEmptyQueue() {
        assertTrue(
            UserCardLogic.studyQueue(emptyList(), listOf("u1"), setOf("u1")).isEmpty()
        )
    }
}
