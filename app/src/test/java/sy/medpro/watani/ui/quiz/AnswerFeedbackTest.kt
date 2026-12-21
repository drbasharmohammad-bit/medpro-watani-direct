package sy.medpro.watani.ui.quiz

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 1.2.99: اهتزاز الخطأ الدائم بلا مفتاح، واحتفال الصواب —
 * قرارات نقية وجسيمات حتمية. الحل المخفي (اختبر نفسك) لا
 * اهتزاز ولا احتفال فيه حتى لا يتسرّب الحل.
 */
class AnswerFeedbackTest {

    @Test
    fun wrongAnswerAlwaysVibrates() {
        assertTrue(shouldVibrateWrongAnswer(1, listOf(0), alreadyAnswered = false, solutionHidden = false))
        assertFalse(shouldVibrateWrongAnswer(0, listOf(0), alreadyAnswered = false, solutionHidden = false))
        // لا تكرار بعد الإجابة، ولا مفتاح حلّ لم يُعرف.
        assertFalse(shouldVibrateWrongAnswer(1, listOf(0), alreadyAnswered = true, solutionHidden = false))
        assertFalse(shouldVibrateWrongAnswer(1, emptyList(), alreadyAnswered = false, solutionHidden = false))
    }

    @Test
    fun hiddenSolutionNeverLeaksByTouchOrMotion() {
        assertFalse(shouldVibrateWrongAnswer(1, listOf(0), alreadyAnswered = false, solutionHidden = true))
        assertFalse(shouldCelebrateCorrectAnswer(0, listOf(0), isAnswered = true, solutionHidden = true))
    }

    @Test
    fun correctAnswerCelebratesOnlyWhenRevealed() {
        assertTrue(shouldCelebrateCorrectAnswer(0, listOf(0), isAnswered = true, solutionHidden = false))
        assertFalse(shouldCelebrateCorrectAnswer(1, listOf(0), isAnswered = true, solutionHidden = false))
        assertFalse(shouldCelebrateCorrectAnswer(0, listOf(0), isAnswered = false, solutionHidden = false))
        assertFalse(shouldCelebrateCorrectAnswer(null, listOf(0), isAnswered = true, solutionHidden = false))
    }

    @Test
    fun celebrationParticlesSpreadAndFade() {
        val start = celebrationParticles(0f)
        val middle = celebrationParticles(0.5f)
        val end = celebrationParticles(1f)
        assertEquals(CELEBRATION_PARTICLE_COUNT, start.size)
        assertTrue(start.all { it.alpha == 1f })
        assertTrue(end.all { it.alpha == 0f })
        val startSpread = start.maxOf { it.xFraction } - start.minOf { it.xFraction }
        val middleSpread = middle.maxOf { it.xFraction } - middle.minOf { it.xFraction }
        assertTrue("particles spread out", middleSpread > startSpread)
        assertTrue(middle.any { it.star })
        // حتمية: نفس التقدّم يعطي نفس الجسيمات.
        assertEquals(middle, celebrationParticles(0.5f))
    }
}
