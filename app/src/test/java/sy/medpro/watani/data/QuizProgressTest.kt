package sy.medpro.watani.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Build 1.2.71 (Dr. Morhaf's recommendation) — unit proof for the
 * quiz-progress store's pure core: quiz identity, per-question
 * identity (id first, never the presented index — a shuffled list
 * must keep every answer bound to ITS question), and the bounded
 * bookkeeping (upsert / clear-one / prune-oldest).
 */
class QuizProgressTest {

    @Test
    fun quizKeyIsStableAndScopedBySourceSubjectAndTitle() {
        val a = QuizProgressKeys.quizKey("questions/القلبية.json", "القلبية", "موضوع ١")
        val b = QuizProgressKeys.quizKey("questions/القلبية.json", "القلبية", "موضوع ١")
        assertEquals(a, b)
        // A different topic of the same file is a different quiz.
        assertNotEquals(
            a,
            QuizProgressKeys.quizKey("questions/القلبية.json", "القلبية", "موضوع ٢")
        )
        // The same topic title in another bank file is a different quiz.
        assertNotEquals(
            a,
            QuizProgressKeys.quizKey("dawrat_jami3at/damascus/قلبية.json", "قلبية", "موضوع ١")
        )
        // Ad-hoc quizzes (no source path) still get a stable key.
        assertEquals(
            QuizProgressKeys.quizKey(null, null, "اختبار"),
            QuizProgressKeys.quizKey(null, null, "اختبار")
        )
    }

    @Test
    fun questionKeyPrefersTheTextId() {
        assertEquals(
            "id:NAT-QHB-0001",
            QuizProgressKeys.questionKey("NAT-QHB-0001", null, "أي نص")
        )
        assertEquals(
            "id:NAT-QHB-0001",
            QuizProgressKeys.questionKey("  NAT-QHB-0001  ", 42.0, "أي نص")
        )
    }

    @Test
    fun questionKeyFallsBackToTheNumericQid() {
        // Moshi hands JSON numbers back as Double: 123.0 means qid 123.
        assertEquals("id:123", QuizProgressKeys.questionKey(null, 123.0, "نص"))
        assertEquals("id:123", QuizProgressKeys.questionKey("", "123", "نص"))
        assertEquals("id:123", QuizProgressKeys.questionKey(null, 123, "نص"))
    }

    @Test
    fun questionKeyFallsBackToAStableStemHash() {
        val stem = "مريض عمره 60 سنة راجع بألم صدري حاد"
        val a = QuizProgressKeys.questionKey(null, null, stem)
        val b = QuizProgressKeys.questionKey(null, null, stem)
        assertEquals(a, b)
        assertTrue(a.startsWith("stem:"))
        // Whitespace noise in the stem does not change the identity.
        assertEquals(a, QuizProgressKeys.questionKey(null, null, "  $stem  "))
        // A different stem is a different question.
        assertNotEquals(a, QuizProgressKeys.questionKey(null, null, "سؤال آخر تمامًا"))
    }

    @Test
    fun bookUpsertStoresAndReturnsTheProgress() {
        val progress = QuizProgress(
            answers = mapOf("id:A" to 2),
            ruledOut = mapOf("id:B" to setOf(0, 3)),
            updatedAt = 10L
        )
        val book = QuizProgressBook.upsert(emptyMap(), "quiz-1", progress)
        assertEquals(progress, book["quiz-1"])
        // Re-upserting replaces the entry wholesale.
        val newer = progress.copy(answers = mapOf("id:A" to 1), updatedAt = 11L)
        val book2 = QuizProgressBook.upsert(book, "quiz-1", newer)
        assertEquals(newer, book2["quiz-1"])
        assertEquals(1, book2.size)
    }

    @Test
    fun bookRemoveClearsOnlyThatQuiz() {
        var book = QuizProgressBook.upsert(
            emptyMap(), "quiz-1", QuizProgress(answers = mapOf("id:A" to 0), updatedAt = 1L)
        )
        book = QuizProgressBook.upsert(
            book, "quiz-2", QuizProgress(answers = mapOf("id:B" to 1), updatedAt = 2L)
        )
        val after = QuizProgressBook.remove(book, "quiz-1")
        assertNull(after["quiz-1"])
        assertEquals(mapOf("id:B" to 1), after["quiz-2"]?.answers)
    }

    @Test
    fun bookPrunesToTheNewestQuizzes() {
        var book: Map<String, QuizProgress> = emptyMap()
        val total = QuizProgressBook.MAX_QUIZZES + 5
        for (i in 1..total) {
            book = QuizProgressBook.upsert(
                book, "quiz-$i",
                QuizProgress(answers = mapOf("id:A" to 0), updatedAt = i.toLong())
            )
        }
        assertEquals(QuizProgressBook.MAX_QUIZZES, book.size)
        // The five oldest are gone; the newest survive.
        for (i in 1..5) {
            assertNull("quiz-$i must be pruned", book["quiz-$i"])
        }
        assertTrue(book.containsKey("quiz-$total"))
    }

    @Test
    fun bookUpsertKeepsTheSavedScrollPosition() {
        val progress = QuizProgress(
            answers = mapOf("id:A" to 2),
            lastQuestionKey = "id:B",
            updatedAt = 10L
        )
        val book = QuizProgressBook.upsert(emptyMap(), "quiz-1", progress)
        assertEquals("id:B", book["quiz-1"]?.lastQuestionKey)
        // A later answer-only save keeps the position when the
        // caller carries it (the screen always does).
        val newer = progress.copy(answers = mapOf("id:A" to 1), updatedAt = 11L)
        assertEquals("id:B", QuizProgressBook.upsert(book, "quiz-1", newer)["quiz-1"]?.lastQuestionKey)
    }

    @Test
    fun positionKeysMapThroughThePresentedOrder() {
        // Shuffled sitting: display position 0 shows original
        // question 2, position 1 shows original 0, and so on.
        val displayOrder = listOf(2, 0, 3, 1)
        val questionKeys = listOf("id:A", "id:B", "id:C", "id:D")
        // Item 0 is the stats header; Q at display position 0
        // (original 2, key id:C) is list item 1.
        assertEquals(1, QuizPositionKeys.listIndexForQuestionKey(displayOrder, questionKeys, "id:C"))
        assertEquals("id:C", QuizPositionKeys.questionKeyForListIndex(displayOrder, questionKeys, 1))
        // The last display position maps to the last list item.
        assertEquals(4, QuizPositionKeys.listIndexForQuestionKey(displayOrder, questionKeys, "id:B"))
        assertEquals("id:B", QuizPositionKeys.questionKeyForListIndex(displayOrder, questionKeys, 4))
        // The header maps to no question.
        assertNull(QuizPositionKeys.questionKeyForListIndex(displayOrder, questionKeys, 0))
        // A key that left the quiz (bank update) stays at the top.
        assertEquals(-1, QuizPositionKeys.listIndexForQuestionKey(displayOrder, questionKeys, "id:ZZZ"))
        assertEquals(-1, QuizPositionKeys.listIndexForQuestionKey(displayOrder, questionKeys, null))
        assertEquals(-1, QuizPositionKeys.listIndexForQuestionKey(displayOrder, questionKeys, "  "))
        // Out-of-range list indices map to nothing.
        assertNull(QuizPositionKeys.questionKeyForListIndex(displayOrder, questionKeys, 5))
        assertNull(QuizPositionKeys.questionKeyForListIndex(displayOrder, questionKeys, -1))
    }
}
