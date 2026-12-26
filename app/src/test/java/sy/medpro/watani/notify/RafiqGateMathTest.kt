package sy.medpro.watani.notify

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * «رفيق ميد برو» notification gate pins: the 3-per-day cap, the
 * night quiet window across midnight, the documented exemptions
 * (silent countdown card, focus-done as the student's own act),
 * per-kind switches, and the one-hour snooze.
 */
class RafiqGateMathTest {

    private fun minute(hour: Int, minute: Int = 0): Int = hour * 60 + minute

    // ---------------- quiet window across midnight ----------------

    @Test
    fun quietWindowWrapsMidnight() {
        val start = minute(23)
        val end = minute(7)
        assertTrue(RafiqGateMath.isQuietMinute(minute(23), start, end))
        assertTrue(RafiqGateMath.isQuietMinute(minute(23, 59), start, end))
        assertTrue(RafiqGateMath.isQuietMinute(minute(0), start, end))
        assertTrue(RafiqGateMath.isQuietMinute(minute(3, 30), start, end))
        assertTrue(RafiqGateMath.isQuietMinute(minute(6, 59), start, end))
    }

    @Test
    fun quietWindowBoundariesAreHalfOpen() {
        val start = minute(23)
        val end = minute(7)
        assertFalse(RafiqGateMath.isQuietMinute(minute(7), start, end))
        assertFalse(RafiqGateMath.isQuietMinute(minute(12), start, end))
        assertFalse(RafiqGateMath.isQuietMinute(minute(22, 59), start, end))
    }

    @Test
    fun quietWindowSameStartAndEndDisablesQuiet() {
        assertFalse(RafiqGateMath.isQuietMinute(minute(23), minute(23), minute(23)))
        assertFalse(RafiqGateMath.isQuietMinute(minute(0), minute(0), minute(0)))
        assertFalse(RafiqGateMath.isQuietMinute(minute(12), minute(7), minute(7)))
    }

    @Test
    fun quietWindowWithinOneDay() {
        val start = minute(13)
        val end = minute(15)
        assertFalse(RafiqGateMath.isQuietMinute(minute(12, 59), start, end))
        assertTrue(RafiqGateMath.isQuietMinute(minute(13), start, end))
        assertTrue(RafiqGateMath.isQuietMinute(minute(14, 59), start, end))
        assertFalse(RafiqGateMath.isQuietMinute(minute(15), start, end))
        assertFalse(RafiqGateMath.isQuietMinute(minute(23), start, end))
    }

    // ---------------- daily cap ----------------

    @Test
    fun capAllowsThreeThenBlocks() {
        for (posted in 0 until RafiqGateMath.DAILY_CAP) {
            assertEquals(
                RafiqDecision.ALLOW,
                RafiqGateMath.decide(RafiqKind.STUDY_REMINDER, enabled = true, quietNow = false, postedToday = posted)
            )
        }
        assertEquals(
            RafiqDecision.BLOCK_CAP,
            RafiqGateMath.decide(
                RafiqKind.STUDY_REMINDER, enabled = true, quietNow = false,
                postedToday = RafiqGateMath.DAILY_CAP
            )
        )
        assertEquals(
            RafiqDecision.BLOCK_CAP,
            RafiqGateMath.decide(
                RafiqKind.DAILY_QUESTION, enabled = true, quietNow = false,
                postedToday = RafiqGateMath.DAILY_CAP + 5
            )
        )
    }

    @Test
    fun alertingKindsCountTowardCap() {
        assertTrue(RafiqGateMath.countsTowardCap(RafiqKind.DAILY_QUESTION))
        assertTrue(RafiqGateMath.countsTowardCap(RafiqKind.MISTAKES_REVIEW))
        assertTrue(RafiqGateMath.countsTowardCap(RafiqKind.STUDY_REMINDER))
        assertFalse(RafiqGateMath.countsTowardCap(RafiqKind.COUNTDOWN_CARD))
        assertFalse(RafiqGateMath.countsTowardCap(RafiqKind.FOCUS_DONE))
    }

    // ---------------- quiet + switches ----------------

    @Test
    fun quietBlocksAlertingKinds() {
        for (kind in listOf(RafiqKind.DAILY_QUESTION, RafiqKind.MISTAKES_REVIEW, RafiqKind.STUDY_REMINDER)) {
            assertEquals(
                RafiqDecision.BLOCK_QUIET,
                RafiqGateMath.decide(kind, enabled = true, quietNow = true, postedToday = 0)
            )
        }
    }

    @Test
    fun disabledSwitchBlocksEveryKind() {
        for (kind in RafiqKind.entries) {
            assertEquals(
                RafiqDecision.BLOCK_DISABLED,
                RafiqGateMath.decide(kind, enabled = false, quietNow = false, postedToday = 0)
            )
        }
    }

    // ---------------- documented exemptions ----------------

    @Test
    fun countdownCardExemptFromQuietAndCap() {
        assertEquals(
            RafiqDecision.ALLOW,
            RafiqGateMath.decide(
                RafiqKind.COUNTDOWN_CARD, enabled = true, quietNow = true,
                postedToday = RafiqGateMath.DAILY_CAP + 10
            )
        )
    }

    @Test
    fun focusDoneExemptFromQuietAndCap() {
        assertEquals(
            RafiqDecision.ALLOW,
            RafiqGateMath.decide(
                RafiqKind.FOCUS_DONE, enabled = true, quietNow = true,
                postedToday = RafiqGateMath.DAILY_CAP + 10
            )
        )
    }

    // ---------------- snooze ----------------

    @Test
    fun snoozeRepostsExactlyOneHourLater() {
        val now = 1_800_000_000_000L
        assertEquals(now + 60L * 60L * 1000L, RafiqGateMath.snoozeTriggerMillis(now))
        assertEquals(60L * 60L * 1000L, RafiqGateMath.SNOOZE_HOUR_MS)
    }
}
