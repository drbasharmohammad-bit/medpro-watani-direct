package sy.medpro.watani.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 1.2.117 — مؤقت السؤال والمتوسط (شكوى المالك: «متوسط المؤقت
 * خطأ» ثم «زمن حل كل سؤال مو شغال»). السبب الجذري في 1.2.115:
 * التفعيل بأول عنصر ظاهر فقط، فمن يمرّر حتى يظهر سؤاله كاملاً
 * تحت طرف سؤال مجاب يبقى بلا سؤال فعّال ويُسجَّل زمنه صفراً،
 * والعدّاد الجاري لم يكن معروضاً أصلاً. هنا المنطق النقي كما
 * يمشيه الطالب: تمرير، إجابات بأزمنة معلومة، خلفية، استئناف.
 */
class Timer117LogicTest {

    private fun span(index: Int, offset: Int, size: Int) =
        VisibleQuestionSpan(index, offset, size)

    @Test fun mostVisibleUnansweredWinsNotFirstVisible() {
        // شاشة 1000: مجاب طرفه 200 أعلى، وغير مجاب ظاهر 800 تحته.
        val picked = QuizTimingMath.pickActiveQuestion(
            visible = listOf(span(0, -600, 800), span(1, 200, 800)),
            viewportHeightPx = 1000,
            answered = setOf(0),
            currentActive = null
        )
        assertEquals(1, picked)
    }

    @Test fun twoUnansweredPicksLargerVisibleShare() {
        val picked = QuizTimingMath.pickActiveQuestion(
            visible = listOf(span(0, -500, 700), span(1, 200, 800)),
            viewportHeightPx = 1000,
            answered = emptySet(),
            currentActive = null
        )
        assertEquals(1, picked)
    }

    @Test fun hysteresisKeepsCurrentWhileScrollingSlightly() {
        // الفعّال 0 ظاهر 450، وغيره 550: فرق أقل من ربع الشاشة.
        val picked = QuizTimingMath.pickActiveQuestion(
            visible = listOf(span(0, -250, 700), span(1, 450, 700)),
            viewportHeightPx = 1000,
            answered = emptySet(),
            currentActive = 0
        )
        assertEquals(0, picked)
        // فرق حاسم: ينتقل.
        val moved = QuizTimingMath.pickActiveQuestion(
            visible = listOf(span(0, -600, 700), span(1, 100, 900)),
            viewportHeightPx = 1000,
            answered = emptySet(),
            currentActive = 0
        )
        assertEquals(1, moved)
    }

    @Test fun readingExplanationStartsNoTimerUntilNextDominates() {
        // شرح آخر مجاب ظاهر 700، والتالي 300: لا فعّال.
        assertNull(
            QuizTimingMath.pickActiveQuestion(
                visible = listOf(span(0, -100, 800), span(1, 700, 800)),
                viewportHeightPx = 1000,
                answered = setOf(0),
                currentActive = null,
                lastAnswered = 0
            )
        )
        // مرّر حتى صار التالي 800 والشرح 200: يبدأ مؤقته.
        assertEquals(
            1,
            QuizTimingMath.pickActiveQuestion(
                visible = listOf(span(0, -600, 800), span(1, 200, 800)),
                viewportHeightPx = 1000,
                answered = setOf(0),
                currentActive = null,
                lastAnswered = 0
            )
        )
    }

    @Test fun allVisibleAnsweredMeansNoActive() {
        assertNull(
            QuizTimingMath.pickActiveQuestion(
                visible = listOf(span(0, 0, 500), span(1, 500, 500)),
                viewportHeightPx = 1000,
                answered = setOf(0, 1),
                currentActive = null
            )
        )
    }

    @Test fun averageIsAnsweredTimesOverAnsweredCountOnly() {
        // مثال المالك المحسوب يدوياً: 10 + 20 + 30 على 3 = 20.
        assertEquals(20, QuizTimingMath.averageSeconds(listOf(10, 20, 30)))
        // بعد إجابة رابعة 50: 110/4 = 28 (تقريب لأقرب ثانية).
        assertEquals(28, QuizTimingMath.averageSeconds(listOf(10, 20, 30, 50)))
        assertNull(QuizTimingMath.averageSeconds(emptyList()))
    }

    @Test fun answerSecondsNeverFalseZeroWhileTimerRuns() {
        // الفعّال نفسه: جاريه.
        assertEquals(17, QuizTimingMath.answerSeconds(2, 2, 17, 0))
        // غير الفعّال بجزئي محفوظ: جزئيه.
        assertEquals(9, QuizTimingMath.answerSeconds(2, 1, 17, 9))
        // ملموس ظاهر غير الفعّال بلا جزئي: الجاري زمن حلّه.
        assertEquals(17, QuizTimingMath.answerSeconds(2, 1, 17, 0))
        // لا فعّال (قراءة شرح): لا إعادة حساب زمن سابق.
        assertEquals(0, QuizTimingMath.answerSeconds(2, null, 17, 0))
    }

    @Test fun sittingJourneyKnownTimesBackgroundAndResume() {
        // جلسة كاملة بساعة رتيبة وهمية: س1 10ث، خلفية 5 دقائق
        // لا تُحتسب، س2 20ث، س3 30ث. المتوسط 20، والجلسة 60.
        val session = QuestionTimerClock()
        val question = QuestionTimerClock()
        var now = 0L
        session.reset(now, running = true)
        question.reset(now, running = true)
        now += 10_000
        val t1 = question.elapsedSeconds(now)
        // خلفية: الساعتان تقفان.
        session.pause(now); question.pause(now)
        now += 300_000
        assertEquals(10, session.elapsedSeconds(now))
        session.resume(now)
        question.reset(now, running = true)
        now += 20_000
        val t2 = question.elapsedSeconds(now)
        question.reset(now, running = true)
        now += 30_000
        val t3 = question.elapsedSeconds(now)
        assertEquals(listOf(10, 20, 30), listOf(t1, t2, t3))
        assertEquals(20, QuizTimingMath.averageSeconds(listOf(t1, t2, t3)))
        assertEquals(60, session.elapsedSeconds(now))
        // استئناف بعد خروج: المحفوظ يُستعاد ويكمل منه.
        val restored = QuestionTimerClock()
        restored.restore(60_000, nowMs = 9_000_000, running = true)
        assertEquals(65, restored.elapsedSeconds(9_005_000))
    }

    @Test fun changingAnswerCannotDoubleCount() {
        // خريطة الأزمنة بمفتاح السؤال: إعادة الكتابة تستبدل لا تجمع.
        val times = mutableMapOf(0 to 10, 1 to 20)
        times[0] = 10
        assertEquals(15, QuizTimingMath.averageSeconds(times.values))
    }
}
