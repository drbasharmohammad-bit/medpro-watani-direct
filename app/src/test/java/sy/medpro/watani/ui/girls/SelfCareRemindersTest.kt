package sy.medpro.watani.ui.girls

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import sy.medpro.watani.notify.ReminderTimeMath
import sy.medpro.watani.ui.notify.NotificationSettingsState
import java.time.ZoneId

/**
 * Girls self-care reminders (1.2.75 fix): the water + bedtime
 * alarms must actually be planted by the store setters, and the
 * toggle state machine must not promise a reminder the system
 * notification permission blocks.
 *
 * Robolectric SDK 34 (Android 14): POST_NOTIFICATIONS starts
 * denied, so the permission-gated paths are exercised for real.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SelfCareRemindersTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val zone: ZoneId = ZoneId.systemDefault()

    @Before
    fun enableGirlMode() {
        // Self-care reminders belong to Girl mode (1.2.77):
        // the scheduler only plants their alarms while it is
        // on, so the tests run with the mode on.
        context.getSharedPreferences("watani_settings", Context.MODE_PRIVATE)
            .edit().putString("theme_mode", "girl").apply()
    }

    private fun scheduledTriggers(): List<Long> {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return Shadows.shadowOf(alarmManager).scheduledAlarms.map { it.triggerAtMs }
    }

    private fun expectedTrigger(hour: Int, minute: Int, now: Long): Long =
        ReminderTimeMath.nextOccurrenceMillis(now, hour, minute, zone)

    private fun grantNotificationPermission() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    }

    @Test
    fun waterReminderDefaultsOffAtTen() {
        assertFalse(SelfCareStore.waterReminderEnabled(context))
        assertEquals(10, SelfCareStore.waterReminderHour(context))
        assertEquals(0, SelfCareStore.waterReminderMinute(context))
    }

    @Test
    fun bedtimeReminderDefaultsOffAtEleven() {
        assertFalse(SelfCareStore.bedtimeReminderEnabled(context))
        assertEquals(23, SelfCareStore.bedtimeHour(context))
        assertEquals(0, SelfCareStore.bedtimeMinute(context))
    }

    @Test
    fun waterReminderEnablePlantsDailyAlarm() {
        val before = System.currentTimeMillis()
        SelfCareStore.setWaterReminderTime(context, 10, 30)
        SelfCareStore.setWaterReminderEnabled(context, true)
        val after = System.currentTimeMillis()
        assertTrue(SelfCareStore.waterReminderEnabled(context))
        val triggers = scheduledTriggers()
        assertTrue(
            "a water alarm at the next 10:30 must be scheduled, got $triggers",
            expectedTrigger(10, 30, before) in triggers ||
                expectedTrigger(10, 30, after) in triggers
        )
    }

    @Test
    fun waterReminderDisableCancelsAlarm() {
        SelfCareStore.setWaterReminderTime(context, 10, 30)
        SelfCareStore.setWaterReminderEnabled(context, true)
        SelfCareStore.setWaterReminderEnabled(context, false)
        assertFalse(SelfCareStore.waterReminderEnabled(context))
        val triggers = scheduledTriggers()
        assertFalse(expectedTrigger(10, 30, System.currentTimeMillis()) in triggers)
    }

    @Test
    fun bedtimeReminderEnablePlantsDailyAlarm() {
        val before = System.currentTimeMillis()
        SelfCareStore.setBedtime(context, 23, 15)
        SelfCareStore.setBedtimeReminderEnabled(context, true)
        val after = System.currentTimeMillis()
        assertTrue(SelfCareStore.bedtimeReminderEnabled(context))
        val triggers = scheduledTriggers()
        assertTrue(
            "a bedtime alarm at the next 23:15 must be scheduled, got $triggers",
            expectedTrigger(23, 15, before) in triggers ||
                expectedTrigger(23, 15, after) in triggers
        )
    }

    @Test
    fun bedtimeChangeReplantsAlarmAtNewTime() {
        SelfCareStore.setBedtime(context, 22, 0)
        SelfCareStore.setBedtimeReminderEnabled(context, true)
        val before = System.currentTimeMillis()
        SelfCareStore.setBedtime(context, 23, 45)
        val after = System.currentTimeMillis()
        val triggers = scheduledTriggers()
        assertTrue(
            "moving the bedtime must move the alarm to 23:45, got $triggers",
            expectedTrigger(23, 45, before) in triggers ||
                expectedTrigger(23, 45, after) in triggers
        )
        assertFalse(expectedTrigger(22, 0, System.currentTimeMillis()) in triggers)
    }

    @Test
    fun waterReminderTimeClamps() {
        SelfCareStore.setWaterReminderTime(context, 25, 70)
        assertEquals(23, SelfCareStore.waterReminderHour(context))
        assertEquals(59, SelfCareStore.waterReminderMinute(context))
    }

    @Test
    fun effectiveEnabledNeedsBothStoredAndPermission() {
        assertTrue(isSelfCareReminderBlocked(true, false))
        assertFalse(isSelfCareReminderBlocked(true, true))
        assertFalse(isSelfCareReminderBlocked(false, false))
        assertFalse(isSelfCareReminderBlocked(false, true))
    }

    @Test
    fun toggleOnWithoutPermissionShowsExplainDialog() {
        // POST_NOTIFICATIONS starts denied on SDK 34.
        val state = NotificationSettingsState()
        state.onToggle(context, "water", true)
        assertTrue(state.showExplainDialog)
        assertEquals("water", state.pendingToggle)
        assertFalse(SelfCareStore.waterReminderEnabled(context))
    }

    @Test
    fun toggleOnWithPermissionEnablesWater() {
        grantNotificationPermission()
        val state = NotificationSettingsState()
        state.onToggle(context, "water", true)
        assertFalse(state.showExplainDialog)
        assertTrue(SelfCareStore.waterReminderEnabled(context))
        assertFalse(state.deniedNote)
    }

    @Test
    fun toggleOffAlwaysDisablesBedtime() {
        grantNotificationPermission()
        val state = NotificationSettingsState()
        state.onToggle(context, "bedtime", true)
        assertTrue(SelfCareStore.bedtimeReminderEnabled(context))
        state.onToggle(context, "bedtime", false)
        assertFalse(SelfCareStore.bedtimeReminderEnabled(context))
    }
}
