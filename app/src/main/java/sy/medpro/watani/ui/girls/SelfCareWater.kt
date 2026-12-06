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
import java.time.LocalDate
import sy.medpro.watani.ui.library.LibColors
import sy.medpro.watani.ui.theme.brandInk

/**
 * Water tracker (self-care corner, 1.2.75): 250 ml per tap, 8-glass
 * goal (2 litres), a progress ring, and a daily reminder time.
 * The count resets with the date. The reminder toggle + time are
 * stored here; the alarm itself is wired in the app's reminder
 * system as a follow-up (see [SelfCareStore]).
 */
@Composable
internal fun SelfCareWaterSection() {
    val context = LocalContext.current
    val changes by SelfCareStore.changes.collectAsStateWithLifecycle()
    val today = remember { LocalDate.now() }
    val glasses = remember(changes) { SelfCareStore.glassesToday(context, today) }
    val reminderOn = remember(changes) { SelfCareStore.waterReminderEnabled(context) }
    val reminderHour = remember(changes) { SelfCareStore.waterReminderHour(context) }
    val reminderMinute = remember(changes) { SelfCareStore.waterReminderMinute(context) }
    val goal = SelfCareStore.WATER_GLASSES_GOAL
    val mlPerGlass = SelfCareStore.WATER_ML_PER_GLASS

    SelfCareSection(title = "الماء — ${glasses * mlPerGlass} مل من ${goal * mlPerGlass}") {
        WaterProgressRow(glasses = glasses, goal = goal, mlPerGlass = mlPerGlass)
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
            onToggle = { SelfCareStore.setWaterReminderEnabled(context, it) },
            onTimeChange = { hour, minute -> SelfCareStore.setWaterReminderTime(context, hour, minute) }
        )
    }
}

@Composable
private fun WaterProgressRow(glasses: Int, goal: Int, mlPerGlass: Int) {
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
            Text(
                text = "$glasses/$goal",
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = brandInk()
            )
        }
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "كل ضغطة = كوب (250 مل). هدف اليوم 8 أكواب.",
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
            Icon(Icons.Default.Remove, contentDescription = "كوب أقل")
        }
        Button(
            onClick = onAdd,
            enabled = glasses < goal,
            colors = ButtonDefaults.buttonColors(containerColor = LibColors.Maroon),
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.weight(2f).height(46.dp)
        ) {
            Text("+ كوب ماء (250 مل)", fontWeight = FontWeight.Bold, fontSize = 14.sp)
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
        Text(
            text = "تذكير يومي بالماء",
            fontSize = 13.sp,
            modifier = Modifier.weight(1f)
        )
        Switch(checked = enabled, onCheckedChange = onToggle)
    }
    if (enabled) {
        SelfCareStepper(
            label = "ساعة التذكير",
            valueText = twoDigits(hour),
            onDecrease = { onTimeChange((hour + 23) % 24, minute) },
            onIncrease = { onTimeChange((hour + 1) % 24, minute) }
        )
        SelfCareStepper(
            label = "دقيقة التذكير",
            valueText = twoDigits(minute),
            onDecrease = { onTimeChange(hour, (minute + 45) % 60) },
            onIncrease = { onTimeChange(hour, (minute + 15) % 60) }
        )
        Text(
            text = "سيصلك تذكير كل يوم الساعة ${twoDigits(hour)}:${twoDigits(minute)}.",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
        )
    }
}

internal fun twoDigits(value: Int): String = if (value < 10) "0$value" else "$value"
