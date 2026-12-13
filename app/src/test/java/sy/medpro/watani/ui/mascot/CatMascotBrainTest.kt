package sy.medpro.watani.ui.mascot

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
        assertEquals(CatState.COMFORT_3, brain.onEvent(CatEvent.AnsweredWrong, 3L)?.state)
        brain.onEvent(CatEvent.AnsweredCorrect, 4L)
        assertEquals(0, brain.wrongStreak)
        assertEquals(CatState.COMFORT_1, brain.onEvent(CatEvent.AnsweredWrong, 5L)?.state)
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
        assertEquals(true, (giggle?.durationMs ?: Long.MAX_VALUE) <= 4_200L)
    }

    @Test
    fun `unknown colour falls back to brown`() {
        assertEquals(CatColor.BROWN, CatColor.fromName(null))
        assertEquals(CatColor.BROWN, CatColor.fromName("PURPLE"))
        assertEquals(CatColor.MAROON, CatColor.fromName("MAROON"))
        assertEquals(4, CatColor.entries.size)
    }
}
