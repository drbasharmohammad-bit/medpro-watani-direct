package sy.medpro.watani.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * أمر المالك 2026-12-23: كل الأرقام حقيقية، لا وهمي.
 * نسبة التحميل لا تبلغ 100 قبل الاكتمال الفعلي، ومؤقت
 * الأسئلة يمشي بساعة رتيبة صحيحة.
 */
class RealNumbersMathTest {

    // ── نسبة التحميل ──────────────────────────────────────

    @Test
    fun downloadFraction_lastByteIs99Not100() {
        assertEquals(0f, downloadFraction(0L, 1000L), 0.0001f)
        assertEquals(0.5f, downloadFraction(500L, 1000L), 0.0001f)
        // آخر بايت نزل لكن التحقق والتثبيت لم ينجحا بعد.
        assertEquals(0.99f, downloadFraction(1000L, 1000L), 0.0001f)
        assertEquals(0.99f, downloadFraction(1500L, 1000L), 0.0001f)
    }

    @Test
    fun downloadFraction_unknownTotalNeverInventsDenominator() {
        assertEquals(0f, downloadFraction(500L, 0L), 0.0001f)
        assertEquals(0f, downloadFraction(500L, -1L), 0.0001f)
    }

    @Test
    fun downloadPercent_100OnlyForConfirmedComplete() {
        assertEquals(0, downloadPercent(0f))
        assertEquals(50, downloadPercent(0.5f))
        assertEquals(99, downloadPercent(0.99f))
        assertEquals(99, downloadPercent(0.999f))
        // 1f لا تُرسل إلا بعد الاكتمال المؤكد.
        assertEquals(100, downloadPercent(1f))
    }

    @Test
    fun pairFraction_weightedByRealBytesNotHalves() {
        // مادة 900 بايت اكتمل نقلها وتوأم 100 لم يبدأ: الحقيقي
        // 90٪ من البايتات (محصوراً بسقف 99)، لا 50٪ نصفاً.
        val p = pairDownloadFraction(0.99f, 900L, 0f, 100L)
        assertEquals(0.891f, p, 0.0001f)
        // الملفان عند آخر بايت: ما زال 99 حتى يثبتا معاً.
        assertEquals(
            0.99f,
            pairDownloadFraction(0.99f, 900L, 0.99f, 100L),
            0.0001f
        )
        // أحجام مجهولة: متوسط الكسرين مع بقاء السقف.
        assertEquals(
            0.495f,
            pairDownloadFraction(1f, null, 0f, null),
            0.0001f
        )
    }

    // ── مؤقت الأسئلة ──────────────────────────────────────

    @Test
    fun questionTimer_countsRealElapsedSeconds() {
        val clock = QuestionTimerClock()
        clock.reset(nowMs = 10_000L, running = true)
        assertEquals(0, clock.elapsedSeconds(10_400L))
        assertEquals(1, clock.elapsedSeconds(11_000L))
        assertEquals(61, clock.elapsedSeconds(71_900L))
    }

    @Test
    fun questionTimer_backgroundTimeNotCounted() {
        val clock = QuestionTimerClock()
        clock.reset(nowMs = 0L, running = true)
        clock.pause(nowMs = 5_000L)
        // ساعة كاملة بالخلفية لا تضيف شيئاً.
        assertEquals(5, clock.elapsedSeconds(3_605_000L))
        clock.resume(nowMs = 3_605_000L)
        assertEquals(7, clock.elapsedSeconds(3_607_500L))
    }

    @Test
    fun questionTimer_instantAnswerIsZeroNotFakeOne() {
        val clock = QuestionTimerClock()
        clock.reset(nowMs = 100L, running = true)
        assertEquals(0, clock.elapsedSeconds(900L))
    }

    @Test
    fun questionTimer_resetStartsNewQuestionFromZero() {
        val clock = QuestionTimerClock()
        clock.reset(nowMs = 0L, running = true)
        assertEquals(30, clock.elapsedSeconds(30_000L))
        clock.reset(nowMs = 30_000L, running = true)
        assertEquals(2, clock.elapsedSeconds(32_000L))
        clock.reset(nowMs = 32_000L, running = false)
        assertEquals(0, clock.elapsedSeconds(99_000L))
        assertTrue(!clock.isRunning)
    }

    // ── العدّ التنازلي ────────────────────────────────────

    @Test
    fun remainingSeconds_deadlineExactNoTickDrift() {
        val deadline = 120_000L
        assertEquals(120, remainingSecondsUntil(deadline, 0L))
        assertEquals(120, remainingSecondsUntil(deadline, 400L))
        assertEquals(119, remainingSecondsUntil(deadline, 1_000L))
        assertEquals(1, remainingSecondsUntil(deadline, 119_500L))
        assertEquals(0, remainingSecondsUntil(deadline, 120_000L))
        assertEquals(0, remainingSecondsUntil(deadline, 200_000L))
    }
}
