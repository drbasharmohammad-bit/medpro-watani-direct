package sy.medpro.watani.data

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import sy.medpro.watani.ui.widget.RafiqWidgetMath

class Release1114LogicTest {
    @Test fun averageAnsweredOnly() {
        assertNull(QuizTimingMath.averageSeconds(emptyList()))
        assertEquals(8, QuizTimingMath.averageSeconds(listOf(6, 10)))
        assertEquals(11, QuizTimingMath.averageSeconds(listOf(11)))
    }

    @Test fun sessionFormat() {
        assertEquals("0:16", QuizTimingMath.formatSession(16))
        assertEquals("2:05", QuizTimingMath.formatSession(125))
        assertEquals("1:02:03", QuizTimingMath.formatSession(3723))
        assertEquals("0:00", QuizTimingMath.formatSession(-5))
    }

    @Test fun clockRestoreAndBackgroundPause() {
        val clock = QuestionTimerClock()
        clock.restore(savedMs = 16_000, nowMs = 100_000, running = true)
        assertEquals(20, clock.elapsedSeconds(104_000))
        clock.pause(104_000)
        assertEquals(20, clock.elapsedSeconds(999_000))
        clock.resume(1_000_000)
        assertEquals(23, clock.elapsedSeconds(1_003_000))
    }

    @Test fun mergePreservesAbsentTimes() {
        val stored = QuizProgress(
            answers = mapOf("id:gone" to 1),
            questionTimes = mapOf("id:gone" to 9, "id:here" to 4),
            questionPartialTimes = mapOf("id:gone2" to 3),
            sessionSeconds = 40
        )
        val current = QuizProgress(
            answers = mapOf("id:here" to 2),
            questionTimes = mapOf("id:here" to 7),
            sessionSeconds = 55
        )
        val merged = QuizProgressBook.mergePreservingAbsent(
            stored, current, setOf("id:here")
        )
        assertEquals(9, merged.questionTimes["id:gone"])
        assertEquals(7, merged.questionTimes["id:here"])
        assertEquals(3, merged.questionPartialTimes["id:gone2"])
        assertEquals(55, merged.sessionSeconds)
    }

    @Test fun widgetGreetingStreakWeekFocus() {
        assertEquals("صباح الخير، د. إبراهيم", RafiqWidgetMath.greetingText("د. إبراهيم", 9))
        assertEquals("مساء الخير، Dr. Ibrahim", RafiqWidgetMath.greetingText("Dr. Ibrahim", 20))
        assertEquals("مرحباً بك زميلي الطبيب", RafiqWidgetMath.greetingText(null, 9))
        val today = LocalDate.of(2026, 12, 30)
        val activity = mapOf(
            "2026-12-28" to 5,
            "2026-12-29" to 7,
            "2026-12-30" to 3,
            "2026-12-26" to 9
        )
        assertEquals(3, RafiqWidgetMath.streakDays(activity, today))
        assertEquals(
            2,
            RafiqWidgetMath.streakDays(activity - "2026-12-30", today)
        )
        assertEquals(
            listOf(0, 0, 9, 0, 5, 7, 3),
            RafiqWidgetMath.weekActivity(activity, today)
        )
        assertTrue(
            RafiqWidgetMath.streakWeekText(3, listOf(0, 0, 9, 0, 5, 7, 3))
                .contains("24 سؤالاً")
        )
        assertEquals(
            "تركيز جارٍ 24:31",
            RafiqWidgetMath.focusButtonText(true, false, false, 1471)
        )
        assertEquals(
            "استراحة 04:12",
            RafiqWidgetMath.focusButtonText(true, true, false, 252)
        )
        assertEquals(
            "تركيز 25 دقيقة",
            RafiqWidgetMath.focusButtonText(false, false, true, 1500)
        )
    }

    @Test fun downloadAllIncludesPtbxlPack() {
        val files = mapOf(
            "questions/القلبية.json" to ManifestFileEntry("h1", 1000, 10, "v"),
            "ecg_ptbxl.json" to ManifestFileEntry("h2", 17_901_375, 1000, "v"),
            "ecg.json" to ManifestFileEntry("h3", 1000, 92, "v")
        )
        val plan = planCourseDownloads(files, emptyList()) { true }
        assertTrue("ecg_ptbxl.json" in plan.toDownload)
        assertTrue("ecg.json" !in plan.toDownload)
    }
}
