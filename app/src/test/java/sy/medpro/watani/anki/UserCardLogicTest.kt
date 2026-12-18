package sy.medpro.watani.anki

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import sy.medpro.watani.ui.anki.USER_CARD_GENERAL_SUBJECT
import sy.medpro.watani.ui.anki.UserCard
import sy.medpro.watani.ui.anki.UserCardLogic

/**
 * Manual FSRS card (1.2.85): the hand-filled draft rules and the
 * due-session queue. The card itself is stored by UserCards and
 * scheduled by the shared FsrsStore under its own id — covered by
 * CardsAndToolsIntegrationTest; here only the pure decisions.
 */
class UserCardLogicTest {

    private fun card(id: String, subject: String? = null) = UserCard(
        id = id,
        front = "وجه $id",
        back = "خلف $id",
        createdAtMillis = 0L,
        subject = subject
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

    @Test
    fun groupsBySubjectInReadyDeckOrderWithGeneralLast() {
        // 1.2.87: «بطاقاتي» مثل المجموعة الجاهزة — أقسام حسب
        // المواد بترتيب الجاهزة، والقديمة بلا مادة بالعام أخيراً.
        val cards = listOf(
            card("u1"),
            card("u2", "القلبية"),
            card("u3", "الأطفال"),
            card("u4", "القلبية"),
            card("u5", "مادة غير مدرجة")
        )
        val groups = UserCardLogic.groupBySubject(
            cards = cards,
            subjectOrder = listOf("الأطفال", "القلبية", "الجراحة")
        )
        assertEquals(
            listOf("الأطفال", "القلبية", "مادة غير مدرجة", USER_CARD_GENERAL_SUBJECT),
            groups.map { it.first }
        )
        assertEquals(listOf("u2", "u4"), groups[1].second.map { it.id })
        assertEquals(listOf("u1"), groups.last().second.map { it.id })
        // No card is lost or duplicated by grouping.
        assertEquals(
            cards.map { it.id }.sorted(),
            groups.flatMap { it.second }.map { it.id }.sorted()
        )
    }

    @Test
    fun cardsOfSubjectIncludesGeneralSection() {
        val cards = listOf(card("u1"), card("u2", "القلبية"), card("u3", ""))
        assertEquals(
            listOf("u1", "u3"),
            UserCardLogic.cardsOfSubject(cards, USER_CARD_GENERAL_SUBJECT).map { it.id }
        )
        assertEquals(
            listOf("u2"),
            UserCardLogic.cardsOfSubject(cards, "القلبية").map { it.id }
        )
        assertTrue(UserCardLogic.groupBySubject(emptyList(), listOf("القلبية")).isEmpty())
    }
}
