package sy.medpro.watani.ui.notify

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Eye rest 20-20-20 (1.2.81): the toggle moved from the quiz top
 * bar to «الإشعارات والتذكير» and the reminder now runs app-wide.
 * These tests pin the contract both sides share: one pref key
 * (`sensor_system_enabled` in `watani_settings`, the one sensor-system toggle), a 20-minute
 * trigger, and a 20-second break cycle the overlay drives.
 *
 * The break overlay itself is Compose (not unit-tested here); the
 * coroutine in [EyeProtectionEffect] is a thin loop over the
 * state machine below — delay(INTERVAL) -> showBreak -> tick
 * to zero -> hideBreak -> re-arm.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EyeProtectionTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before
    fun clearEyePref() {
        context.getSharedPreferences("watani_settings", Context.MODE_PRIVATE)
            .edit().remove("sensor_system_enabled").commit()
    }

    @Test
    fun defaultsOnWithSensorSystem() {
        // نظام الحساسات (2026-12-14): مفتاح واحد للنظام كله
        // ومفعّل افتراضياً — استراحة العين تتبعه.
        assertTrue(EyeProtectionPrefs.isEnabled(context))
    }

    @Test
    fun togglePersistsViaSharedKey() {
        EyeProtectionPrefs.setEnabled(context, true)
        assertTrue(EyeProtectionPrefs.isEnabled(context))
        // The Settings toggle and the app-wide reminder share
        // this exact key — a raw read must see the same value.
        assertTrue(
            context.getSharedPreferences("watani_settings", Context.MODE_PRIVATE)
                .getBoolean("sensor_system_enabled", false)
        )
        EyeProtectionPrefs.setEnabled(context, false)
        assertFalse(EyeProtectionPrefs.isEnabled(context))
        assertFalse(
            context.getSharedPreferences("watani_settings", Context.MODE_PRIVATE)
                .getBoolean("sensor_system_enabled", true)
        )
    }

    @Test
    fun triggerIsTwentyMinutes() {
        assertEquals(EXPECTED_INTERVAL_MILLIS, EYE_BREAK_INTERVAL_MILLIS)
    }

    @Test
    fun breakIsTwentySeconds() {
        assertEquals(EXPECTED_BREAK_SECONDS, EYE_BREAK_SECONDS)
    }

    @Test
    fun breakCycleShowsCountsDownAndHides() {
        val state = EyeProtectionState(enabled = true)
        assertFalse(state.isBreakVisible)
        state.showBreak()
        assertTrue(state.isBreakVisible)
        assertEquals(EXPECTED_BREAK_SECONDS, state.secondsLeft)
        repeat(EXPECTED_BREAK_SECONDS) { state.tickBreak() }
        assertEquals(0, state.secondsLeft)
        state.hideBreak()
        assertFalse(state.isBreakVisible)
    }

    @Test
    fun tickNeverGoesBelowZero() {
        val state = EyeProtectionState(enabled = true)
        state.showBreak()
        repeat(EXPECTED_BREAK_SECONDS + EXTRA_TICKS) { state.tickBreak() }
        assertEquals(0, state.secondsLeft)
    }

    @Test
    fun dismissEndsBreakEarlyAndRearms() {
        val state = EyeProtectionState(enabled = true)
        state.showBreak()
        repeat(PARTIAL_TICKS) { state.tickBreak() }
        assertEquals(EXPECTED_BREAK_SECONDS - PARTIAL_TICKS, state.secondsLeft)
        state.dismissBreak()
        assertFalse(state.isBreakVisible)
        // Zero seconds ends the effect's countdown loop, so the
        // next cycle re-arms from a fresh 20-minute delay.
        assertEquals(0, state.secondsLeft)
    }

    @Test
    fun disablingMidBreakHidesOverlayAtOnce() {
        val state = EyeProtectionState(enabled = true)
        state.showBreak()
        assertTrue(state.isBreakVisible)
        state.syncEnabled(false)
        assertFalse(state.isEnabled)
        assertFalse(state.isBreakVisible)
        state.syncEnabled(true)
        assertTrue(state.isEnabled)
        assertFalse(state.isBreakVisible)
    }

    private companion object {
        // The pinned 20-20-20 values, written out once here so
        // the assertions below name them instead of repeating
        // bare numbers.
        const val EXPECTED_INTERVAL_MILLIS = 20L * 60L * 1000L
        const val EXPECTED_BREAK_SECONDS = 20
        const val PARTIAL_TICKS = 5
        const val EXTRA_TICKS = 5
    }
}
