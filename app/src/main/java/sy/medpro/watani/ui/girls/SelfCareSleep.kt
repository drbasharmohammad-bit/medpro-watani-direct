package sy.medpro.watani.ui.girls

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import kotlin.math.roundToInt
import sy.medpro.watani.ui.library.LibColors
import sy.medpro.watani.ui.notify.NotificationSettingsState
import sy.medpro.watani.ui.theme.brandInk

/**
 * Sleep (self-care corner, 1.2.75): bedtime + bedtime reminder, a
 * sleep log (last nights, hours slept), and exam-night tips. The
 * reminder toggle is permission-gated (1.2.75 fix): it goes through
 * the shared notification state machine, so enabling it requests
 * POST_NOTIFICATIONS when needed and the switch shows the REAL
 * state — off whenever the system permission blocks it.
 */
private const val MINUTES_PER_HOUR = 60
private const val MINUTES_PER_DAY = 1440
/** Hours in a day (the time steppers wrap on it). */
private const val HOURS_PER_DAY: Int = 24
/** The minute stepper moves 15 minutes per tap forward...
 * ...and 45 minutes per tap back (a bigger step back, so
 * reaching an early time takes fewer taps). */
private const val TIME_STEP_MINUTES: Int = 15
private const val TIME_STEP_BACK_MINUTES: Int = 45
/** Sleep hours are shown with one decimal: 6 minutes is a
 * tenth of an hour, 10 tenths make an hour. */
private const val MINUTES_PER_TENTH_HOUR: Float = 6f
private const val TENTHS_PER_HOUR: Float = 10f
private const val DEFAULT_WAKE_HOUR = 7
private const val SLEEP_LOG_SHOWN_ENTRIES = 5

@Composable
internal fun SelfCareSleepSection(
    permissionState: NotificationSettingsState,
    permissionGranted: Boolean
) {
    val context = LocalContext.current
    val changes by SelfCareStore.changes.collectAsStateWithLifecycle()
    val today = rememberTodayDate()
    val bedHour = remember(changes) { SelfCareStore.bedtimeHour(context) }
    val bedMinute = remember(changes) { SelfCareStore.bedtimeMinute(context) }
    val bedReminderStored = remember(changes) { SelfCareStore.bedtimeReminderEnabled(context) }
    val log = remember(changes) { SelfCareStore.sleepLog(context) }
    // Real state: on only when stored AND the permission lets the
    // notification arrive — never a promise the system blocks.
    val bedReminder = bedReminderStored && permissionGranted

    SelfCareSection(title = sy.medpro.watani.data.tr("النوم")) {
        BedtimeSettings(
            bedHour = bedHour,
            bedMinute = bedMinute,
            reminder = bedReminder,
            onBedtimeChange = { hour, minute -> SelfCareStore.setBedtime(context, hour, minute) },
            onReminderChange = { permissionState.onToggle(context, "bedtime", it) }
        )
        if (isSelfCareReminderBlocked(bedReminderStored, permissionGranted)) {
            Spacer(modifier = Modifier.height(8.dp))
            SelfCarePermissionBlockedNote(
                "التذكير مفعّل لكن إشعارات النظام مغلقة — لن يصلك التذكير حتى تفعّلها من إعدادات هاتفك."
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        SleepLogForm(
            defaultBedHour = bedHour,
            defaultBedMinute = bedMinute,
            today = today,
            log = log,
            onSave = { entry -> SelfCareStore.logSleep(context, entry) }
        )
        Spacer(modifier = Modifier.height(12.dp))
        ExamNightTips()
    }
}

@Composable
private fun BedtimeSettings(
    bedHour: Int,
    bedMinute: Int,
    reminder: Boolean,
    onBedtimeChange: (Int, Int) -> Unit,
    onReminderChange: (Boolean) -> Unit
) {
    Text(text = sy.medpro.watani.data.tr("موعد نومك"),
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold,
        color = brandInk()
    )
    SelfCareStepper(
        label = sy.medpro.watani.data.tr("ساعة النوم"),
        valueText = twoDigits(bedHour),
        onDecrease = { onBedtimeChange((bedHour + HOURS_PER_DAY - 1) % HOURS_PER_DAY, bedMinute) },
        onIncrease = { onBedtimeChange((bedHour + 1) % HOURS_PER_DAY, bedMinute) }
    )
    SelfCareStepper(
        label = sy.medpro.watani.data.tr("دقيقة النوم"),
        valueText = twoDigits(bedMinute),
        onDecrease = { onBedtimeChange(bedHour, (bedMinute + TIME_STEP_BACK_MINUTES) % MINUTES_PER_HOUR) },
        onIncrease = { onBedtimeChange(bedHour, (bedMinute + TIME_STEP_MINUTES) % MINUTES_PER_HOUR) }
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = sy.medpro.watani.data.tr("تذكير بموعد النوم"),
            fontSize = 13.sp,
            modifier = Modifier.weight(1f)
        )
        Switch(checked = reminder, onCheckedChange = onReminderChange)
    }
}

@Composable
private fun SleepLogForm(
    defaultBedHour: Int,
    defaultBedMinute: Int,
    today: LocalDate,
    log: List<SelfCareStore.SleepEntry>,
    onSave: (SelfCareStore.SleepEntry) -> Unit
) {
    var logBedHour by remember { mutableIntStateOf(defaultBedHour) }
    var logBedMinute by remember { mutableIntStateOf(defaultBedMinute) }
    var logWakeHour by remember { mutableIntStateOf(DEFAULT_WAKE_HOUR) }
    var logWakeMinute by remember { mutableIntStateOf(0) }

    Text(text = sy.medpro.watani.data.tr("سجّل نوم الليلة الماضية"),
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold,
        color = brandInk()
    )
    SelfCareStepper(
        label = sy.medpro.watani.data.tr("نمتِ الساعة"),
        valueText = "${twoDigits(logBedHour)}:${twoDigits(logBedMinute)}",
        onDecrease = { logBedHour = (logBedHour + 23) % 24 },
        onIncrease = { logBedHour = (logBedHour + 1) % 24 }
    )
    SelfCareStepper(
        label = sy.medpro.watani.data.tr("استيقظتِ الساعة"),
        valueText = "${twoDigits(logWakeHour)}:${twoDigits(logWakeMinute)}",
        onDecrease = { logWakeHour = (logWakeHour + 23) % 24 },
        onIncrease = { logWakeHour = (logWakeHour + 1) % 24 }
    )
    Button(
        onClick = {
            onSave(
                SelfCareStore.SleepEntry(
                    date = today,
                    bedtime = "${twoDigits(logBedHour)}:${twoDigits(logBedMinute)}",
                    wakeTime = "${twoDigits(logWakeHour)}:${twoDigits(logWakeMinute)}",
                    hours = sleepHours(logBedHour, logBedMinute, logWakeHour, logWakeMinute)
                )
            )
        },
        colors = ButtonDefaults.buttonColors(containerColor = LibColors.Maroon),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth().height(46.dp)
    ) {
        Text(sy.medpro.watani.data.tr("حفظ الليلة"), fontWeight = FontWeight.Bold, fontSize = 14.sp)
    }
    if (log.isNotEmpty()) {
        Spacer(modifier = Modifier.height(10.dp))
        SleepLogEntries(log = log)
    }
}

@Composable
private fun SleepLogEntries(log: List<SelfCareStore.SleepEntry>) {
    log.take(SLEEP_LOG_SHOWN_ENTRIES).forEach { entry ->
        Text(text = sy.medpro.watani.data.tr("${entry.date.dayOfMonth}/${entry.date.monthValue}: " +
                "من ${entry.bedtime} إلى ${entry.wakeTime} — ${entry.hours} ساعات"),
            fontSize = 13.sp,
            lineHeight = 20.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
        )
    }
}

@Composable
private fun ExamNightTips() {
    Text(text = sy.medpro.watani.data.tr("ليلة الامتحان"),
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold,
        color = brandInk()
    )
    Column {
        Text(sy.medpro.watani.data.tr("• راجعي بخفة ثم نامي مبكراً — السهر يسرق ما حفظتِه."), fontSize = 13.sp, lineHeight = 20.sp)
        Text(sy.medpro.watani.data.tr("• جهّزي أوراقك وثيابك من الليلة لتستيقظي هادئة."), fontSize = 13.sp, lineHeight = 20.sp)
        Text(sy.medpro.watani.data.tr("• لا مادة جديدة ليلة الامتحان؛ الثقة بما راجعتِه تكفي."), fontSize = 13.sp, lineHeight = 20.sp)
        Text(sy.medpro.watani.data.tr("• استيقظي مبكراً وتناولي فطوراً خفيفاً قبل الخروج."), fontSize = 13.sp, lineHeight = 20.sp)
    }
}

/** Hours slept, overnight-aware: a 23:00 bedtime and 07:00 wake is 8. */
internal fun sleepHours(bedHour: Int, bedMinute: Int, wakeHour: Int, wakeMinute: Int): Float {
    val bed = bedHour * MINUTES_PER_HOUR + bedMinute
    var wake = wakeHour * MINUTES_PER_HOUR + wakeMinute
    if (wake <= bed) wake += MINUTES_PER_DAY
    val minutes = wake - bed
    return (minutes / MINUTES_PER_TENTH_HOUR).roundToInt() / TENTHS_PER_HOUR
}
