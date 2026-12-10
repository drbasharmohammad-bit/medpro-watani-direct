package sy.medpro.watani.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * إصلاحات الإعدادات 1.2.82 (1/2/3/4/6) — pins للمنطق الصافي
 * الجديد: تحقق رقم الهدف، سرعة الفيديو، الأزرار السريعة
 * الفعّالة، وحالة إعادة ضبط المؤقت.
 */
class SettingsFixes1282Test {

    // ---------------- إصلاح 4: رقم الهدف ----------------

    @Test
    fun parseManualGoalAcceptsInRange() {
        assertEquals(1, DailyGoalMath.parseManualGoal("1"))
        assertEquals(20, DailyGoalMath.parseManualGoal("20"))
        assertEquals(2000, DailyGoalMath.parseManualGoal("2000"))
        assertEquals(20, DailyGoalMath.parseManualGoal(" 20 "))
    }

    @Test
    fun parseManualGoalRejectsEmptyZeroAndOverMax() {
        assertNull(DailyGoalMath.parseManualGoal(""))
        assertNull(DailyGoalMath.parseManualGoal("   "))
        assertNull(DailyGoalMath.parseManualGoal("0"))
        assertNull(DailyGoalMath.parseManualGoal("2001"))
        assertNull(DailyGoalMath.parseManualGoal("abc"))
    }

    // ---------------- إصلاح 6: سرعة الفيديو ----------------

    @Test
    fun speedValidateSnapsToNearest() {
        assertEquals(1.25f, VideoPlaybackSpeedMath.validate(1.3f), 0.001f)
        assertEquals(0.5f, VideoPlaybackSpeedMath.validate(0.1f), 0.001f)
        assertEquals(2f, VideoPlaybackSpeedMath.validate(3f), 0.001f)
        assertEquals(1f, VideoPlaybackSpeedMath.validate(1f), 0.001f)
    }

    @Test
    fun speedNextCyclesAndWraps() {
        assertEquals(1.25f, VideoPlaybackSpeedMath.next(1f), 0.001f)
        assertEquals(1.5f, VideoPlaybackSpeedMath.next(1.25f), 0.001f)
        assertEquals(2f, VideoPlaybackSpeedMath.next(1.5f), 0.001f)
        assertEquals(0.5f, VideoPlaybackSpeedMath.next(2f), 0.001f)
        assertEquals(0.75f, VideoPlaybackSpeedMath.next(0.5f), 0.001f)
    }

    @Test
    fun speedLabelFormats() {
        assertEquals("1×", VideoPlaybackSpeedMath.label(1f))
        assertEquals("1.25×", VideoPlaybackSpeedMath.label(1.25f))
        assertEquals("0.5×", VideoPlaybackSpeedMath.label(0.5f))
        assertEquals("2×", VideoPlaybackSpeedMath.label(2f))
    }

    // ---------------- إصلاح 3: الأزرار السريعة ----------------

    @Test
    fun effectiveQuickActionsEmptyWhenButtonsOff() {
        val settings = WidgetSettings(
            showButtons = false,
            quickActions = listOf(WidgetQuickAction.FOCUS, WidgetQuickAction.MISTAKES)
        )
        assertTrue(WidgetSettingsMath.effectiveQuickActions(settings).isEmpty())
    }

    @Test
    fun effectiveQuickActionsKeptWhenButtonsOn() {
        val settings = WidgetSettings(
            showButtons = true,
            quickActions = listOf(WidgetQuickAction.FOCUS, WidgetQuickAction.FOCUS)
        )
        assertEquals(
            listOf(WidgetQuickAction.FOCUS),
            WidgetSettingsMath.effectiveQuickActions(settings)
        )
    }

    // ---------------- إصلاح 2: المنبّه القوي يحتاج التذكير ----------------

    @Test
    fun strongAlarmNeverFiresWithoutStudyReminder() {
        assertFalse(FullScreenAlarmMath.useFullScreen(true, false, true))
        assertTrue(FullScreenAlarmMath.useFullScreen(true, true, true))
    }

    // ---------------- إصلاح 6: إعادة ضبط المؤقت ----------------

    @Test
    fun resetTimerStateReturnsToFullIdleSession() {
        val running = FocusTimerState(
            mode = FocusMode.CLASSIC,
            phase = FocusPhase.FOCUS,
            timeLeftSec = 600,
            phaseTotalSec = 1500,
            isRunning = true,
            sessionsToday = 3,
            minutesToday = 42,
            lastEvent = FocusEvent.FOCUS_DONE,
            lastEventAt = 123L
        )
        val reset = resetTimerState(running)
        assertEquals(FocusPhase.FOCUS, reset.phase)
        assertEquals(FocusTimerEngine.FULL_SESSION_SEC, reset.timeLeftSec)
        assertEquals(FocusTimerEngine.FULL_SESSION_SEC, reset.phaseTotalSec)
        assertFalse(reset.isRunning)
        assertTrue(reset.isIdle)
        // بلا تسجيل وبلا مساس بعدّاد الجلسات أو دقائق اليوم.
        assertEquals(3, reset.sessionsToday)
        assertEquals(42, reset.minutesToday)
        assertEquals(FocusEvent.NONE, reset.lastEvent)
        assertEquals(0L, reset.lastEventAt)
    }

    @Test
    fun resetTimerStateResetsBreakToFullFocusAndHonorsCustomMode() {
        val inBreak = FocusTimerState(
            mode = FocusMode.CUSTOM,
            customFocusMin = 40,
            phase = FocusPhase.BREAK,
            timeLeftSec = 100,
            phaseTotalSec = 480,
            isRunning = true
        )
        val reset = resetTimerState(inBreak)
        assertEquals(FocusPhase.FOCUS, reset.phase)
        assertEquals(2400, reset.timeLeftSec)
        assertEquals(2400, reset.phaseTotalSec)
        assertFalse(reset.isRunning)
    }
}
