package sy.medpro.watani.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * «الأسئلة الصعبة» (1.2.103): a question is hard only on a real
 * signal — gateway percent below half on at least the server's
 * attempt floor, or the student's own unmastered miss. No signal,
 * no row; no invented difficulty anywhere.
 */
class HardQuestionsTest {

    @Suppress("LongParameterList") // test fixture builder: every field has a default
    private fun candidate(
        id: String?,
        subject: String = "القلبية",
        session: String = "أيار 2026",
        stem: String = "سؤال $id",
        options: List<String> = listOf("أ", "ب", "ج", "د"),
        correct: Any? = "أ"
    ): HardCandidate = HardCandidate(
        question = QuestionDto(
            id = id,
            text = stem,
            options = options,
            optionLabels = null,
            correct = correct,
            correctIndices = null,
            explanation = "شرح",
            years = null,
            source = null,
            session = session,
            topics = null,
            free = null
        ),
        subject = subject,
        session = session,
        sourcePath = "questions/$subject.json"
    )

    private fun stats(attempts: Int, percent: Double?, source: String? = null) =
        UworldStatsDto(
            peopleTaken = attempts,
            correctTaken = null,
            percentCorrect = percent,
            choicePercents = null,
            difficulty = null,
            source = source
        )

    @Test
    fun cohortHardNeedsPercentBelowHalfAndAttemptFloor() {
        val hard = buildHardQuestions(
            candidates = listOf(
                candidate("q1"), // 30% of 100 — hard
                candidate("q2"), // exactly 50% — not below half
                candidate("q3"), // 10% but only 9 attempts — unpublished floor
                candidate("q4"), // 80% — easy for the cohort
                candidate("q5")  // no stats row at all
            ),
            statsById = mapOf(
                "q1" to stats(100, 30.0),
                "q2" to stats(100, 50.0),
                "q3" to stats(9, 10.0),
                "q4" to stats(100, 80.0)
            ),
            myMisses = emptyMap()
        )
        assertEquals(listOf("q1"), hard.map { it.candidate.question.id })
        assertEquals(HardSource.COHORT, hard.single().source)
        assertEquals(30.0, hard.single().percentCorrect!!, 0.001)
        assertEquals(100, hard.single().attempts)
    }

    @Test
    fun personalMissQualifiesAndMasteredLeaves() {
        val hard = buildHardQuestions(
            candidates = listOf(candidate("q1"), candidate("q2"), candidate("q3")),
            statsById = emptyMap(),
            myMisses = mapOf(
                "id:q1" to MyMiss(wrongCount = 3, mastered = false),
                "id:q2" to MyMiss(wrongCount = 1, mastered = true)
            )
        )
        assertEquals(listOf("q1"), hard.map { it.candidate.question.id })
        assertEquals(HardSource.MINE, hard.single().source)
        assertEquals(3, hard.single().myWrongCount)
    }

    @Test
    fun bothSignalsRankFirstThenHardestPercentThenMostMissed() {
        val hard = buildHardQuestions(
            candidates = listOf(
                candidate("mine-only"),
                candidate("cohort-40"),
                candidate("both"),
                candidate("cohort-20")
            ),
            statsById = mapOf(
                "cohort-40" to stats(50, 40.0),
                "both" to stats(50, 45.0),
                "cohort-20" to stats(50, 20.0)
            ),
            myMisses = mapOf(
                "id:mine-only" to MyMiss(5, mastered = false),
                "id:both" to MyMiss(1, mastered = false)
            )
        )
        assertEquals(
            listOf("both", "cohort-20", "cohort-40", "mine-only"),
            hard.map { it.candidate.question.id }
        )
        assertEquals(HardSource.BOTH, hard.first().source)
    }

    @Test
    fun duplicateQuestionAcrossFilesIsOneRow() {
        val hard = buildHardQuestions(
            candidates = listOf(
                candidate("q1", session = "أيار 2026"),
                candidate("q1", session = "أيار 2026")
                    .copy(sourcePath = "dawrat_sessions/أيار 2026.json")
            ),
            statsById = mapOf("q1" to stats(20, 25.0)),
            myMisses = emptyMap()
        )
        assertEquals(1, hard.size)
        assertEquals("questions/القلبية.json", hard.single().candidate.sourcePath)
    }

    @Test
    fun unusableQuestionsNeverQualify() {
        val hard = buildHardQuestions(
            candidates = listOf(
                candidate("blank", stem = "  "),
                candidate("one-option", options = listOf("أ")),
                candidate("bad-key", correct = "خيار غير موجود")
            ),
            statsById = mapOf(
                "blank" to stats(100, 5.0),
                "one-option" to stats(100, 5.0),
                "bad-key" to stats(100, 5.0)
            ),
            myMisses = emptyMap()
        )
        assertTrue(hard.isEmpty())
    }

    @Test
    fun pollSourceRidesAlongForHonestLabelling() {
        val hard = buildHardQuestions(
            candidates = listOf(candidate("q1")),
            statsById = mapOf("q1" to stats(200, 35.0, source = "medboss_poll")),
            myMisses = emptyMap()
        )
        assertEquals("medboss_poll", hard.single().statsSource)
    }

    @Test
    fun filtersCountBothSignalRowsInEachSource() {
        val hard = buildHardQuestions(
            candidates = listOf(
                candidate("both", subject = "القلبية"),
                candidate("cohort", subject = "التوليد"),
                candidate("mine", subject = "التوليد")
            ),
            statsById = mapOf(
                "both" to stats(50, 30.0),
                "cohort" to stats(50, 30.0)
            ),
            myMisses = mapOf(
                "id:both" to MyMiss(2, mastered = false),
                "id:mine" to MyMiss(2, mastered = false)
            )
        )
        val blockOf: (String) -> Int? = { if (it == "القلبية") 1 else 2 }
        assertEquals(
            2,
            filterHardQuestions(hard, HardFilter(source = HardSource.COHORT), blockOf).size
        )
        assertEquals(
            2,
            filterHardQuestions(hard, HardFilter(source = HardSource.MINE), blockOf).size
        )
        assertEquals(
            listOf("both"),
            filterHardQuestions(hard, HardFilter(block = 1), blockOf)
                .map { it.candidate.question.id }
        )
        assertEquals(
            listOf("التوليد" to 2, "القلبية" to 1),
            hardSubjectCounts(hard)
        )
    }
}
