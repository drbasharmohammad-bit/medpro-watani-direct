package sy.medpro.watani.ui.notify

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Proximity eye guard (owner order 2026-12-14): TYPE_PROXIMITY
 * only, no camera, no permission. These tests pin the pure
 * threshold/sustain/cooldown logic and the shared pref key:
 * warn once after sustained very-near, then a long silence;
 * a passing hand or a far sample never warns; binary sensors
 * (near = 0, far = maxRange) obey the same rule; disabling
 * persists through the one key the drawer switch and the
 * host both read.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ProximityEyeGuardTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before
    fun clearProximityPref() {
        context.getSharedPreferences("watani_settings", Context.MODE_PRIVATE)
            .edit().remove("proximity_eye_guard_enabled").commit()
    }

    @Test
    fun defaultsOnAndTogglePersistsViaSharedKey() {
        assertTrue(ProximityEyeGuardPrefs.isEnabled(context))
        ProximityEyeGuardPrefs.setEnabled(context, false)
        assertFalse(ProximityEyeGuardPrefs.isEnabled(context))
        assertFalse(
            context.getSharedPreferences("watani_settings", Context.MODE_PRIVATE)
                .getBoolean("proximity_eye_guard_enabled", true)
        )
        ProximityEyeGuardPrefs.setEnabled(context, true)
        assertTrue(ProximityEyeGuardPrefs.isEnabled(context))
    }

    @Test
    fun sustainedVeryNearWarnsOnceAfterSustain() {
        val logic = ProximityGuardLogic()
        // Continuous sensor, maxRange 10 cm, held at 3 cm.
        assertFalse(logic.onSample(3f, 10f, nowMillis = 0L))
        assertFalse(logic.onSample(3f, 10f, nowMillis = PROXIMITY_SUSTAIN_MILLIS - 1L))
        assertTrue(logic.onSample(3f, 10f, nowMillis = PROXIMITY_SUSTAIN_MILLIS))
        // Still near right after: cooldown, no second warning.
        assertFalse(logic.onSample(3f, 10f, nowMillis = PROXIMITY_SUSTAIN_MILLIS + 1_000L))
    }

    @Test
    fun passingHandNeverWarns() {
        val logic = ProximityGuardLogic()
        assertFalse(logic.onSample(2f, 10f, nowMillis = 0L))
        // Far again before the sustain elapses: counter resets.
        assertFalse(logic.onSample(10f, 10f, nowMillis = 1_000L))
        assertFalse(logic.onSample(2f, 10f, nowMillis = 2_000L))
        assertFalse(logic.onSample(2f, 10f, nowMillis = 2_000L + PROXIMITY_SUSTAIN_MILLIS - 1L))
        assertTrue(logic.onSample(2f, 10f, nowMillis = 2_000L + PROXIMITY_SUSTAIN_MILLIS))
    }

    @Test
    fun atOrBeyondThresholdIsNotNear() {
        val logic = ProximityGuardLogic()
        // Exactly at the threshold and beyond it: never near,
        // however long it lasts.
        assertFalse(logic.onSample(PROXIMITY_NEAR_THRESHOLD_CM, 10f, nowMillis = 0L))
        assertFalse(
            logic.onSample(
                PROXIMITY_NEAR_THRESHOLD_CM,
                10f,
                nowMillis = PROXIMITY_SUSTAIN_MILLIS * 3L
            )
        )
        assertFalse(logic.onSample(8f, 10f, nowMillis = PROXIMITY_SUSTAIN_MILLIS * 4L))
    }

    @Test
    fun binarySensorNearAndFarObeySameRule() {
        val logic = ProximityGuardLogic()
        // Binary sensor, maxRange 5 cm: near reports 0, far 5.
        assertFalse(logic.onSample(0f, 5f, nowMillis = 0L))
        assertTrue(logic.onSample(0f, 5f, nowMillis = PROXIMITY_SUSTAIN_MILLIS))
        val farLogic = ProximityGuardLogic()
        assertFalse(farLogic.onSample(5f, 5f, nowMillis = 0L))
        assertFalse(farLogic.onSample(5f, 5f, nowMillis = PROXIMITY_SUSTAIN_MILLIS * 3L))
    }

    @Test
    fun cooldownSilencesThenRearmsFromZero() {
        val logic = ProximityGuardLogic()
        assertFalse(logic.onSample(3f, 10f, nowMillis = 0L))
        assertTrue(logic.onSample(3f, 10f, nowMillis = PROXIMITY_SUSTAIN_MILLIS))
        val warnAt = PROXIMITY_SUSTAIN_MILLIS
        // Near the whole cooldown: silent throughout.
        assertFalse(logic.onSample(3f, 10f, nowMillis = warnAt + PROXIMITY_COOLDOWN_MILLIS - 1L))
        // Cooldown over but sustain must be earned again from
        // zero — no instant re-warning.
        val afterCooldown = warnAt + PROXIMITY_COOLDOWN_MILLIS
        assertFalse(logic.onSample(3f, 10f, nowMillis = afterCooldown))
        assertFalse(logic.onSample(3f, 10f, nowMillis = afterCooldown + PROXIMITY_SUSTAIN_MILLIS - 1L))
        assertTrue(logic.onSample(3f, 10f, nowMillis = afterCooldown + PROXIMITY_SUSTAIN_MILLIS))
    }

    @Test
    fun resetForgetsInProgressNear() {
        val logic = ProximityGuardLogic()
        assertFalse(logic.onSample(3f, 10f, nowMillis = 0L))
        // Leaving the study screen / disabling mid-near.
        logic.reset()
        assertFalse(logic.onSample(3f, 10f, nowMillis = PROXIMITY_SUSTAIN_MILLIS))
        assertTrue(logic.onSample(3f, 10f, nowMillis = PROXIMITY_SUSTAIN_MILLIS * 2L))
    }
}
