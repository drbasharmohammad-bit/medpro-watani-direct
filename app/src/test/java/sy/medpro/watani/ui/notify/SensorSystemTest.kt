package sy.medpro.watani.ui.notify

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Sensor system (owner orders 2026-12-14): proximity eye guard
 * (full-screen until moved away / short break / skip), neck
 * posture (small top banner, X dismisses into a long cooldown,
 * daily cap), shake-to-report (clear threshold, confirmation in
 * the UI), one system toggle + independent wrong-answer haptic
 * toggle. No mic, no camera, no permission. These tests pin the
 * pure logic: thresholds, sustain, cooldowns, dismiss, cap,
 * day rollover, shake peaks and refractory.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SensorSystemTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before
    fun clearSensorPrefs() {
        context.getSharedPreferences("watani_settings", Context.MODE_PRIVATE)
            .edit()
            .remove("sensor_system_enabled")
            .remove("wrong_answer_haptic_enabled")
            .remove("posture_alert_epoch_day")
            .remove("posture_alert_day_count")
            .commit()
    }

    @Test
    fun oneSystemToggleAndIndependentHapticToggle() {
        assertTrue(SensorSystemPrefs.isEnabled(context))
        assertTrue(SensorSystemPrefs.isWrongAnswerHapticEnabled(context))
        // Turning the haptic off alone leaves the system on.
        SensorSystemPrefs.setWrongAnswerHapticEnabled(context, false)
        assertFalse(SensorSystemPrefs.isWrongAnswerHapticEnabled(context))
        assertTrue(SensorSystemPrefs.isEnabled(context))
        // Turning the system off leaves the haptic choice alone.
        SensorSystemPrefs.setEnabled(context, false)
        assertFalse(SensorSystemPrefs.isEnabled(context))
        assertFalse(SensorSystemPrefs.isWrongAnswerHapticEnabled(context))
        // The eye break follows the ONE system toggle.
        assertFalse(EyeProtectionPrefs.isEnabled(context))
        EyeProtectionPrefs.setEnabled(context, true)
        assertTrue(SensorSystemPrefs.isEnabled(context))
    }

    @Test
    fun sustainedVeryNearWarnsOnceThenCooldownAfterDismiss() {
        val logic = ProximityGuardLogic()
        assertFalse(logic.onSample(3f, 10f, nowMillis = 0L))
        assertFalse(logic.onSample(3f, 10f, nowMillis = PROXIMITY_SUSTAIN_MILLIS - 1L))
        assertTrue(logic.onSample(3f, 10f, nowMillis = PROXIMITY_SUSTAIN_MILLIS))
        // Overlay dismissed (skip / moved away / break over):
        // long silence even if the phone stays near.
        logic.beginCooldown(PROXIMITY_SUSTAIN_MILLIS)
        assertFalse(
            logic.onSample(
                3f, 10f,
                nowMillis = PROXIMITY_SUSTAIN_MILLIS + PROXIMITY_COOLDOWN_MILLIS - 1L
            )
        )
        val after = PROXIMITY_SUSTAIN_MILLIS + PROXIMITY_COOLDOWN_MILLIS
        assertFalse(logic.onSample(3f, 10f, nowMillis = after))
        assertTrue(logic.onSample(3f, 10f, nowMillis = after + PROXIMITY_SUSTAIN_MILLIS))
    }

    @Test
    fun passingHandAndThresholdEdgeNeverWarn() {
        val logic = ProximityGuardLogic()
        assertFalse(logic.onSample(2f, 10f, nowMillis = 0L))
        assertFalse(logic.onSample(10f, 10f, nowMillis = 1_000L))
        assertFalse(logic.onSample(2f, 10f, nowMillis = 2_000L))
        assertFalse(logic.onSample(2f, 10f, nowMillis = 2_000L + PROXIMITY_SUSTAIN_MILLIS - 1L))
        val edge = ProximityGuardLogic()
        assertFalse(edge.onSample(PROXIMITY_NEAR_THRESHOLD_CM, 10f, nowMillis = 0L))
        assertFalse(
            edge.onSample(
                PROXIMITY_NEAR_THRESHOLD_CM, 10f,
                nowMillis = PROXIMITY_SUSTAIN_MILLIS * 3L
            )
        )
    }

    @Test
    fun binaryProximitySensorObeysSameRule() {
        val logic = ProximityGuardLogic()
        assertFalse(logic.onSample(0f, 5f, nowMillis = 0L))
        assertTrue(logic.onSample(0f, 5f, nowMillis = PROXIMITY_SUSTAIN_MILLIS))
        val far = ProximityGuardLogic()
        assertFalse(far.onSample(5f, 5f, nowMillis = 0L))
        assertFalse(far.onSample(5f, 5f, nowMillis = PROXIMITY_SUSTAIN_MILLIS * 3L))
    }

    @Test
    fun postureSustainedTiltWarnsThenLongCooldown() {
        val logic = PostureGuardLogic()
        val day = 20_000L
        assertFalse(logic.onSample(80f, nowMillis = 0L, todayEpochDay = day))
        assertFalse(
            logic.onSample(80f, nowMillis = POSTURE_SUSTAIN_MILLIS - 1L, todayEpochDay = day)
        )
        assertTrue(logic.onSample(80f, nowMillis = POSTURE_SUSTAIN_MILLIS, todayEpochDay = day))
        assertEquals(1, logic.dayCount)
        // Still tilted through the whole cooldown: silent.
        assertFalse(
            logic.onSample(
                80f,
                nowMillis = POSTURE_SUSTAIN_MILLIS + POSTURE_COOLDOWN_MILLIS - 1L,
                todayEpochDay = day
            )
        )
        // After cooldown the sustain must be earned again.
        val after = POSTURE_SUSTAIN_MILLIS + POSTURE_COOLDOWN_MILLIS
        assertFalse(logic.onSample(80f, nowMillis = after, todayEpochDay = day))
        assertTrue(
            logic.onSample(80f, nowMillis = after + POSTURE_SUSTAIN_MILLIS, todayEpochDay = day)
        )
        assertEquals(2, logic.dayCount)
    }

    @Test
    fun postureGoodTiltResetsAndDismissExtendsCooldown() {
        val logic = PostureGuardLogic()
        val day = 20_000L
        assertFalse(logic.onSample(80f, nowMillis = 0L, todayEpochDay = day))
        // Straightening up resets the sustain counter.
        assertFalse(logic.onSample(30f, nowMillis = 5_000L, todayEpochDay = day))
        assertFalse(logic.onSample(80f, nowMillis = 6_000L, todayEpochDay = day))
        assertTrue(
            logic.onSample(80f, nowMillis = 6_000L + POSTURE_SUSTAIN_MILLIS, todayEpochDay = day)
        )
        val warnAt = 6_000L + POSTURE_SUSTAIN_MILLIS
        // X dismiss: no repeat for the long dismiss cooldown,
        // well past the ordinary cooldown.
        logic.onDismissed(warnAt)
        assertFalse(
            logic.onSample(
                80f,
                nowMillis = warnAt + POSTURE_COOLDOWN_MILLIS + POSTURE_SUSTAIN_MILLIS,
                todayEpochDay = day
            )
        )
        val afterDismiss = warnAt + POSTURE_DISMISS_COOLDOWN_MILLIS
        assertFalse(logic.onSample(80f, nowMillis = afterDismiss, todayEpochDay = day))
        assertTrue(
            logic.onSample(
                80f, nowMillis = afterDismiss + POSTURE_SUSTAIN_MILLIS, todayEpochDay = day
            )
        )
    }

    @Test
    fun postureDailyCapAndDayRollover() {
        val day = 20_000L
        val logic = PostureGuardLogic(initialEpochDay = day, initialDayCount = POSTURE_DAILY_CAP)
        // Cap reached: never warns again today, however tilted.
        assertFalse(logic.onSample(85f, nowMillis = 0L, todayEpochDay = day))
        assertFalse(
            logic.onSample(85f, nowMillis = POSTURE_SUSTAIN_MILLIS * 4L, todayEpochDay = day)
        )
        // Next day: counter resets and warnings resume.
        assertFalse(logic.onSample(85f, nowMillis = 200_000L, todayEpochDay = day + 1L))
        assertEquals(0, logic.dayCount)
        assertTrue(
            logic.onSample(
                85f, nowMillis = 200_000L + POSTURE_SUSTAIN_MILLIS, todayEpochDay = day + 1L
            )
        )
        assertEquals(1, logic.dayCount)
    }

    @Test
    fun postureDayCountPersistsThroughPrefs() {
        SensorSystemPrefs.savePostureDayCount(context, 20_000L, 3)
        val (day, count) = SensorSystemPrefs.postureDayCount(context)
        assertEquals(20_000L, day)
        assertEquals(3, count)
    }

    @Test
    fun tiltFromGravityVerticalFlatAndViolentMotion() {
        // Upright phone: gravity along -Y, Z ~ 0.
        assertEquals(0f, screenTiltFromVerticalDegrees(0f, 9.81f) ?: -1f, 0.5f)
        // Flat face-up: gravity along +Z.
        assertEquals(90f, screenTiltFromVerticalDegrees(9.81f, 9.81f) ?: -1f, 0.5f)
        // Violent motion magnitude: not a posture sample.
        assertNull(screenTiltFromVerticalDegrees(20f, 25f))
    }

    @Test
    fun shakeNeedsClearPeaksWithinWindow() {
        val logic = ShakeLogic()
        // Ordinary handling never reaches the threshold.
        assertFalse(logic.onSample(12f, nowMillis = 0L))
        assertFalse(logic.onSample(20f, nowMillis = 200L))
        // Two peaks are not a deliberate shake.
        assertFalse(logic.onSample(30f, nowMillis = 400L))
        assertFalse(logic.onSample(30f, nowMillis = 600L))
        // Peaks too close together count once.
        assertFalse(logic.onSample(30f, nowMillis = 650L))
        // Third separated peak inside the window triggers.
        assertTrue(logic.onSample(30f, nowMillis = 800L))
        // Refractory: immediate re-shake does not re-trigger.
        assertFalse(logic.onSample(30f, nowMillis = 1_000L))
        assertFalse(logic.onSample(30f, nowMillis = 1_300L))
        assertFalse(logic.onSample(30f, nowMillis = 1_600L))
    }

    @Test
    fun shakePeaksOutsideWindowExpire() {
        val logic = ShakeLogic()
        assertFalse(logic.onSample(30f, nowMillis = 0L))
        assertFalse(logic.onSample(30f, nowMillis = SHAKE_WINDOW_MILLIS + 500L))
        assertFalse(logic.onSample(30f, nowMillis = SHAKE_WINDOW_MILLIS + 800L))
        assertTrue(logic.onSample(30f, nowMillis = SHAKE_WINDOW_MILLIS + 1_100L))
    }
}
