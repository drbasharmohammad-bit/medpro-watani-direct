package sy.medpro.watani.ui.mascot

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CatMascotBrainTest {

    @Test
    fun `welcome once then throttled encouragement`() {
        val brain = CatMascotBrain()
        assertEquals(CatState.WELCOME, brain.onEvent(CatEvent.SessionStarted, 0L)?.state)
        assertNull(brain.onEvent(CatEvent.SessionStarted, 10_000L))
        assertEquals(
            CatState.ENCOURAGE,
            brain.onEvent(CatEvent.SessionStarted, CatMascotBrain.START_COOLDOWN_MS + 1)?.state
        )
    }

    @Test
    fun `correct smiles and third in a row celebrates`() {
        val brain = CatMascotBrain()
        assertEquals(CatState.SMILE, brain.onEvent(CatEvent.AnsweredCorrect, 0L)?.state)
        assertEquals(CatState.SMILE, brain.onEvent(CatEvent.AnsweredCorrect, 1L)?.state)
        assertEquals(CatState.CELEBRATE, brain.onEvent(CatEvent.AnsweredCorrect, 2L)?.state)
    }

    @Test
    fun `wrong streak escalates comfort and correct resets it`() {
        val brain = CatMascotBrain()
        assertEquals(CatState.COMFORT_1, brain.onEvent(CatEvent.AnsweredWrong, 0L)?.state)
        assertEquals(CatState.COMFORT_2, brain.onEvent(CatEvent.AnsweredWrong, 1L)?.state)
        assertEquals(CatState.COMFORT_3, brain.onEvent(CatEvent.AnsweredWrong, 2L)?.state)
        brain.onEvent(CatEvent.AnsweredCorrect, 4L)
        assertEquals(0, brain.wrongStreak)
        assertEquals(CatState.COMFORT_1, brain.onEvent(CatEvent.AnsweredWrong, 5L)?.state)
    }

    @Test
    fun `ten correct in a row each get a different sentence`() {
        val brain = CatMascotBrain()
        val messages = (1..10).map { brain.onEvent(CatEvent.AnsweredCorrect, it.toLong())!!.message }
        assertEquals(10, messages.toSet().size)
    }

    @Test
    fun `ten wrong in a row each get a different sentence with no blame`() {
        val brain = CatMascotBrain()
        val messages = (1..10).map { brain.onEvent(CatEvent.AnsweredWrong, it.toLong())!!.message }
        assertEquals(10, messages.toSet().size)
        val blameWords = listOf("غبي", "فاشل", "كسول", "عيب", "ألومك")
        messages.forEach { message ->
            blameWords.forEach { word -> assertTrue(word !in message) }
        }
    }

    @Test
    fun `beyond ten joy and comfort never repeat consecutively`() {
        val correct = CatMascotBrain()
        val correctShown = (1..25).map {
            correct.onEvent(CatEvent.AnsweredCorrect, it.toLong())!!
        }
        correctShown.map { it.message }.zipWithNext()
            .forEach { (a, b) -> assertNotEquals(a, b) }
        // Beyond ten: pure joy scenes (spin/jump/sparkle).
        correctShown.drop(10).forEach {
            assertEquals(MeedoCategory.JOY, it.category)
        }

        val wrong = CatMascotBrain()
        val wrongShown = (1..25).map {
            wrong.onEvent(CatEvent.AnsweredWrong, it.toLong())!!
        }
        wrongShown.map { it.message }.zipWithNext()
            .forEach { (a, b) -> assertNotEquals(a, b) }
        // Beyond ten: consolation scenes, white tear among them.
        wrongShown.drop(10).forEach {
            assertEquals(MeedoCategory.COMFORT, it.category)
        }
        assertTrue(wrongShown.drop(10).any { it.effect == MeedoEffect.TEAR })
    }

    @Test
    fun `streak intensity grows with the count and caps at one`() {
        assertTrue(CatMascotBrain.intensityFor(1) < CatMascotBrain.intensityFor(5))
        assertTrue(CatMascotBrain.intensityFor(5) < CatMascotBrain.intensityFor(10))
        assertEquals(1f, CatMascotBrain.intensityFor(50), 0.001f)
    }

    @Test
    fun `taps one to four each react differently and beyond has its pool`() {
        val brain = CatMascotBrain()
        val messages = (0..3).map { brain.onEvent(CatEvent.Tapped, it * 300L)!!.message }
        assertEquals(4, messages.toSet().size)
        assertEquals(4, brain.tapCount)
        // Fifth rapid tap: the «نقرات أكثر» pool, still giggling.
        val fifth = brain.onEvent(CatEvent.Tapped, 1_200L)!!
        assertEquals(5, brain.tapCount)
        assertTrue(fifth.message in MeedoReactions.pool(MeedoCategory.TAP, 5)
            .map { it.line.masculine })
        val sixth = brain.onEvent(CatEvent.Tapped, 1_500L)!!
        assertNotEquals(fifth.message, sixth.message)
        // A pause restarts the count at one.
        val afterPause = brain.onEvent(
            CatEvent.Tapped, 1_500L + CatMascotBrain.TAP_WINDOW_MS + 1
        )!!
        assertEquals(1, brain.tapCount)
        assertTrue(afterPause.message in MeedoReactions.pool(MeedoCategory.TAP, 1)
            .map { it.line.masculine })
    }

    @Test
    fun `feminine mode addresses the doctor in the feminine everywhere`() {
        val allLines = CatMascotBrain.CORRECT_MESSAGES +
            CatMascotBrain.WRONG_MESSAGES +
            CatMascotBrain.TAP_MESSAGES
        assertEquals(24, allLines.size)
        allLines.forEach { line ->
            assertNotEquals(line.masculine, line.feminine)
        }
        // Through the brain, both modes, full 1..10 runs stay distinct.
        listOf(false, true).forEach { feminine ->
            val correct = CatMascotBrain()
            val correctMessages = (1..10).map {
                correct.onEvent(CatEvent.AnsweredCorrect, it.toLong(), feminine)!!.message
            }
            assertEquals(10, correctMessages.toSet().size)
            val wrong = CatMascotBrain()
            val wrongMessages = (1..10).map {
                wrong.onEvent(CatEvent.AnsweredWrong, it.toLong(), feminine)!!.message
            }
            assertEquals(10, wrongMessages.toSet().size)
            val taps = CatMascotBrain()
            val tapMessages = (0..3).map {
                taps.onEvent(CatEvent.Tapped, it * 300L, feminine)!!.message
            }
            assertEquals(4, tapMessages.toSet().size)
        }
        // Feminine markers actually present in the feminine forms.
        val feminineText = allLines.joinToString(" ") { it.feminine }
        assertTrue("دكتورة" in feminineText)
        assertTrue("بطلة" in feminineText)
        assertTrue("كمّلي" in feminineText)
        assertNotEquals(
            CatMascotBrain.supportHeader(false),
            CatMascotBrain.supportHeader(true)
        )
        assertNotEquals(
            CatMascotBrain.streakMessage(3, false),
            CatMascotBrain.streakMessage(3, true)
        )
    }

    @Test
    fun `session start resets streaks`() {
        val brain = CatMascotBrain()
        brain.onEvent(CatEvent.AnsweredWrong, 0L)
        brain.onEvent(CatEvent.AnsweredWrong, 1L)
        brain.onEvent(CatEvent.SessionStarted, 2L)
        assertEquals(0, brain.wrongStreak)
        assertEquals(CatState.COMFORT_1, brain.onEvent(CatEvent.AnsweredWrong, 3L)?.state)
    }

    @Test
    fun `tap giggles and presentations are short`() {
        val brain = CatMascotBrain()
        val giggle = brain.onEvent(CatEvent.Tapped, 0L)
        assertNotNull(giggle)
        assertEquals(CatState.GIGGLE, giggle?.state)
        assertTrue((giggle?.durationMs ?: Long.MAX_VALUE) <= 4_200L)
    }

    @Test
    fun `long study asks for a break every twenty five minutes`() {
        val brain = CatMascotBrain()
        val minute = 60_000L
        // Continuous solving: an answer every few minutes.
        var stateAt24: CatState? = null
        var breakLine: CatPresentation? = null
        for (minuteMark in 0..25 step 1) {
            val presentation = brain.onEvent(
                CatEvent.AnsweredCorrect, minuteMark * minute
            )
            if (minuteMark == 24) stateAt24 = presentation?.state
            if (minuteMark == 25) breakLine = presentation
        }
        assertNotEquals(CatState.SLEEPY, stateAt24)
        // At 25 minutes she asks for a break instead, once.
        assertEquals(CatState.SLEEPY, breakLine?.state)
        assertEquals(MeedoCategory.LONG_STUDY, breakLine?.category)
        assertNotEquals(
            CatState.SLEEPY,
            brain.onEvent(CatEvent.AnsweredCorrect, 26 * minute)?.state
        )
        // Another 25 minutes of solving: a different break line.
        var secondBreak: CatPresentation? = null
        for (minuteMark in 27..50 step 1) {
            val presentation = brain.onEvent(
                CatEvent.AnsweredWrong, minuteMark * minute
            )
            if (minuteMark == 50) secondBreak = presentation
        }
        assertEquals(CatState.SLEEPY, secondBreak?.state)
        assertNotEquals(breakLine?.message, secondBreak?.message)
        // Feminine break lines address the doctor.
        CatMascotBrain.BREAK_MESSAGES.forEach { line ->
            assertNotEquals(line.masculine, line.feminine)
        }
    }

    @Test
    fun `a real gap resets the long study clock`() {
        val brain = CatMascotBrain()
        val minute = 60_000L
        brain.onEvent(CatEvent.AnsweredCorrect, 0L)
        brain.onEvent(CatEvent.AnsweredCorrect, 20 * minute)
        // 15-minute gap: the clock restarts, no break nagging.
        assertNotEquals(
            CatState.SLEEPY,
            brain.onEvent(CatEvent.AnsweredCorrect, 35 * minute)?.state
        )
        assertNotEquals(
            CatState.SLEEPY,
            brain.onEvent(CatEvent.AnsweredCorrect, 55 * minute)?.state
        )
    }

    @Test
    fun `unknown colour falls back to brown`() {
        assertEquals(CatColor.BROWN, CatColor.fromName(null))
        assertEquals(CatColor.BROWN, CatColor.fromName("PURPLE"))
        assertEquals(CatColor.MAROON, CatColor.fromName("MAROON"))
        assertEquals(CatColor.PINK, CatColor.fromName("PINK"))
        assertEquals(5, CatColor.entries.size)
    }

    @Test
    fun `meedo is on by default`() {
        assertTrue(CatMascotPrefs.MEEDO_ENABLED_BY_DEFAULT)
    }

    @Test
    fun `study streak counts consecutive days ending today or yesterday`() {
        val today = CatMascotBrain.parseEpochDay("2026-12-13")!!
        fun activity(vararg dates: String): Map<String, Int> =
            dates.associateWith { 12 }
        assertEquals(
            3,
            CatMascotBrain.studyStreakDays(
                activity("2026-12-11", "2026-12-12", "2026-12-13"), today
            )
        )
        // Morning before answering: yesterday's run is still alive.
        assertEquals(
            2,
            CatMascotBrain.studyStreakDays(activity("2026-12-11", "2026-12-12"), today)
        )
        // A gap breaks the run.
        assertEquals(
            1,
            CatMascotBrain.studyStreakDays(
                activity("2026-12-10", "2026-12-11", "2026-12-13"), today
            )
        )
        // Nothing recent: no streak.
        assertEquals(
            0,
            CatMascotBrain.studyStreakDays(activity("2026-12-01", "2026-12-02"), today)
        )
        assertEquals(0, CatMascotBrain.studyStreakDays(emptyMap(), today))
        // Zero-count and malformed entries do not count.
        assertEquals(
            0,
            CatMascotBrain.studyStreakDays(
                mapOf("2026-12-13" to 0, "not-a-date" to 5), today
            )
        )
        // Month boundary.
        val jan1 = CatMascotBrain.parseEpochDay("2027-01-01")!!
        assertEquals(
            3,
            CatMascotBrain.studyStreakDays(
                activity("2026-12-30", "2026-12-31", "2027-01-01"), jan1
            )
        )
    }

    @Test
    fun `arabic day wording follows the count`() {
        assertEquals("يوم واحد", CatMascotBrain.arabicDays(1))
        assertEquals("يومان", CatMascotBrain.arabicDays(2))
        assertEquals("ثلاثة أيام", CatMascotBrain.arabicDays(3))
        assertEquals("أربعة أيام", CatMascotBrain.arabicDays(4))
        assertEquals("عشرة أيام", CatMascotBrain.arabicDays(10))
        assertEquals("أحد عشر يوماً", CatMascotBrain.arabicDays(11))
        assertEquals("عشرون يوماً", CatMascotBrain.arabicDays(20))
        assertEquals("ثلاثون يوماً", CatMascotBrain.arabicDays(30))
    }

    @Test
    fun `streak smile grows with the days`() {
        assertTrue(CatMascotBrain.streakIntensity(1) < CatMascotBrain.streakIntensity(2))
        assertTrue(CatMascotBrain.streakIntensity(2) < CatMascotBrain.streakIntensity(4))
        assertTrue(CatMascotBrain.streakIntensity(4) < CatMascotBrain.streakIntensity(7))
        assertTrue(CatMascotBrain.streakIntensity(7) < CatMascotBrain.streakIntensity(30))
        assertEquals(1f, CatMascotBrain.streakIntensity(30), 0.001f)
        // Every tier has its own greeting.
        val greetings = listOf(0, 1, 2, 3, 5, 7, 14, 30).map {
            CatMascotBrain.streakMessage(it, false)
        }
        assertEquals(greetings.size, greetings.toSet().size)
    }
}
