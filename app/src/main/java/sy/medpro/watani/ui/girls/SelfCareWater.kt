package sy.medpro.watani.ui.girls

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import sy.medpro.watani.ui.library.LibColors
import sy.medpro.watani.ui.notify.NotificationSettingsState
import sy.medpro.watani.ui.theme.brandInk

/** Hours in a day / minutes in an hour (the reminder-time
 * steppers wrap on them). */
private const val HOURS_PER_DAY: Int = 24
private const val MINUTES_PER_HOUR: Int = 60
/** The minute stepper moves 15 minutes per tap forward and
 * 45 minutes per tap back (same as the bedtime stepper). */
private const val TIME_STEP_MINUTES: Int = 15
private const val TIME_STEP_BACK_MINUTES: Int = 45
/** Below 10 a time value is shown with a leading zero. */
private const val TWO_DIGIT_THRESHOLD: Int = 10

/**
 * Water tracker (self-care corner, 1.2.75): 250 ml per tap, 8-glass
 * goal (2 litres), a progress ring, and a daily reminder time.
 * The count resets with the date. The reminder toggle is
 * permission-gated (1.2.75 fix): it goes through the shared
 * notification state machine, so enabling it requests
 * POST_NOTIFICATIONS when needed and the switch shows the REAL
 * state — off whenever the system permission blocks it.
 */
@Composable
internal fun SelfCareWaterSection(
    permissionState: NotificationSettingsState,
    permissionGranted: Boolean
) {
    val context = LocalContext.current
    val changes by SelfCareStore.changes.collectAsStateWithLifecycle()
    val today = rememberTodayDate()
    val glasses = remember(changes, today) { SelfCareStore.glassesToday(context, today) }
    val reminderStored = remember(changes) { SelfCareStore.waterReminderEnabled(context) }
    val reminderHour = remember(changes) { SelfCareStore.waterReminderHour(context) }
    val reminderMinute = remember(changes) { SelfCareStore.waterReminderMinute(context) }
    val goal = SelfCareStore.WATER_GLASSES_GOAL
    val mlPerGlass = SelfCareStore.WATER_ML_PER_GLASS
    // Real state: on only when stored AND the permission lets the
    // notification arrive — never a promise the system blocks.
    val reminderOn = reminderStored && permissionGranted

    SelfCareSection(title = sy.medpro.watani.data.tr("الماء — ${glasses * mlPerGlass} مل من ${goal * mlPerGlass}")) {
        WaterProgressRow(glasses = glasses, goal = goal)
        Spacer(modifier = Modifier.height(12.dp))
        WaterAddRow(
            glasses = glasses,
            goal = goal,
            onAdd = { SelfCareStore.addGlass(context, today) },
            onRemove = { SelfCareStore.removeGlass(context, today) }
        )
        Spacer(modifier = Modifier.height(12.dp))
        WaterReminderRow(
            enabled = reminderOn,
            hour = reminderHour,
            minute = reminderMinute,
            onToggle = { permissionState.onToggle(context, "water", it) },
            onTimeChange = { hour, minute -> SelfCareStore.setWaterReminderTime(context, hour, minute) }
        )
        if (isSelfCareReminderBlocked(reminderStored, permissionGranted)) {
            Spacer(modifier = Modifier.height(8.dp))
            SelfCarePermissionBlockedNote(
                "التذكير مفعّل لكن إشعارات النظام مغلقة — لن يصلك التذكير حتى تفعّلها من إعدادات هاتفك."
            )
        }
    }
}

@Composable
private fun WaterProgressRow(glasses: Int, goal: Int) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(84.dp)) {
            CircularProgressIndicator(
                progress = { glasses.toFloat() / goal },
                modifier = Modifier.size(84.dp),
                color = LibColors.Maroon,
                strokeWidth = 7.dp
            )
            Text(text = sy.medpro.watani.data.tr("$glasses/$goal"),
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = brandInk()
            )
        }
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = sy.medpro.watani.data.tr("كل ضغطة = كوب (250 مل). هدف اليوم 8 أكواب."),
                fontSize = 13.sp,
                lineHeight = 19.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                repeat(goal) { index ->
                    Icon(
                        imageVector = Icons.Filled.WaterDrop,
                        contentDescription = null,
                        tint = if (index < glasses) LibColors.Maroon
                        else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun WaterAddRow(glasses: Int, goal: Int, onAdd: () -> Unit, onRemove: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth()) {
        IconButton(
            onClick = onRemove,
            enabled = glasses > 0,
            modifier = Modifier.weight(1f)
        ) {
            Icon(Icons.Default.Remove, contentDescription = sy.medpro.watani.data.tr("كوب أقل"))
        }
        Button(
            onClick = onAdd,
            enabled = glasses < goal,
            colors = ButtonDefaults.buttonColors(containerColor = LibColors.Maroon),
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.weight(2f).height(46.dp)
        ) {
            Text(sy.medpro.watani.data.tr("+ كوب ماء (250 مل)"), fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
        Spacer(modifier = Modifier.weight(1f))
    }
}

@Composable
private fun WaterReminderRow(
    enabled: Boolean,
    hour: Int,
    minute: Int,
    onToggle: (Boolean) -> Unit,
    onTimeChange: (Int, Int) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = sy.medpro.watani.data.tr("تذكير يومي بالماء"),
            fontSize = 13.sp,
            modifier = Modifier.weight(1f)
        )
        Switch(checked = enabled, onCheckedChange = onToggle)
    }
    if (enabled) {
        SelfCareStepper(
            label = sy.medpro.watani.data.tr("ساعة التذكير"),
            valueText = twoDigits(hour),
            onDecrease = { onTimeChange((hour + HOURS_PER_DAY - 1) % HOURS_PER_DAY, minute) },
            onIncrease = { onTimeChange((hour + 1) % HOURS_PER_DAY, minute) }
        )
        SelfCareStepper(
            label = sy.medpro.watani.data.tr("دقيقة التذكير"),
            valueText = twoDigits(minute),
            onDecrease = { onTimeChange(hour, (minute + TIME_STEP_BACK_MINUTES) % MINUTES_PER_HOUR) },
            onIncrease = { onTimeChange(hour, (minute + TIME_STEP_MINUTES) % MINUTES_PER_HOUR) }
        )
        Text(text = sy.medpro.watani.data.tr("سيصلك تذكير كل يوم الساعة ${twoDigits(hour)}:${twoDigits(minute)}."),
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
        )
    }
}

internal fun twoDigits(value: Int): String = if (value < TWO_DIGIT_THRESHOLD) "0$value" else "$value"
