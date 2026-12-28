package sy.medpro.watani.ui.home

import android.content.Context
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Event
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.delay
import sy.medpro.watani.data.OfflineStudyVault
import sy.medpro.watani.ui.library.LibCard
import sy.medpro.watani.ui.library.LibColors
import sy.medpro.watani.ui.library.libGoldTint
import sy.medpro.watani.ui.theme.GirlIvory
import sy.medpro.watani.ui.theme.NotoKufiFontFamily
import sy.medpro.watani.ui.theme.TextOnDark
import sy.medpro.watani.ui.theme.wataniDarkTheme
import sy.medpro.watani.ui.theme.wataniGirlTheme

/**
 * Student-set offline exam countdown (Nov 2026, doctor's order).
 *
 * The student picks his own exam date — nobody else's date (panel or
 * default) decides it. The date is stored in OfflineStudyVault prefs
 * (setExamDate, local midnight) and the countdown is pure local math
 * ticking every second: days / hours / minutes / seconds until that
 * day. No network call happens here at all.
 *
 * Target precedence mirrors the vault: the student's date first, the
 * admin panel date only as a fallback while the student has set none.
 * With no date anywhere, the card shows the picker prompt instead of
 * any made-up number.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ExamCountdownCard() {
    val girl = wataniGirlTheme()
    // 1.2.67 night palette: the card's maroon texts/icons (title,
    // digits, separators, exam-day tile) measured ~1.1:1 on the old
    // dark maroon surfaces — the doctor's «الوضع الليلي سيء»
    // screenshot. In dark mode they take the ivory ink (12.9:1 on
    // the featured surface, pinned by DarkContrastTest); light and
    // Girl keep their exact colours.
    val dark = wataniDarkTheme()
    val countdownInk = if (dark) TextOnDark else LibColors.Maroon
    val context = LocalContext.current
    val stats by OfflineStudyVault.statsFlow.collectAsStateWithLifecycle()
    // 1.2.110: past stored date (block 1) falls back to the
    // server/default block-2 date so the countdown reappears.
    val storedTarget = stats.examDateMillis ?: stats.adminExamDateMillis
    val target = if (storedTarget != null &&
        storedTarget >= System.currentTimeMillis()
    ) storedTarget else sy.medpro.watani.data.DailyGoalEngine
        .defaultExamTargetMillis()
        .takeIf { it >= System.currentTimeMillis() } ?: storedTarget
    var showPicker by remember { mutableStateOf(false) }

    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(target) {
        while (true) {
            now = System.currentTimeMillis()
            delay(TICK_MILLIS)
        }
    }

    if (showPicker) {
        ExamDatePickerDialog(
            target = target,
            context = context,
            onDismiss = { showPicker = false }
        )
    }

    LibCard(modifier = Modifier.fillMaxWidth()) {
        CountdownCardBody(
            target = target,
            now = now,
            theme = CountdownThemeFacts(
                girl = girl,
                dark = dark,
                countdownInk = countdownInk
            ),
            onPick = { showPicker = true }
        )
    }
}

/** The theme facts [CountdownCardBody] renders with, bundled:
 * the Girl-mode flag, the dark-mode flag and the ink the maroon
 * texts/digits take in the active theme. */
internal class CountdownThemeFacts(
    val girl: Boolean,
    val dark: Boolean,
    val countdownInk: Color
)

@Composable
internal fun CountdownCardBody(
    target: Long?,
    now: Long,
    theme: CountdownThemeFacts,
    onPick: () -> Unit
) {
    // 1.2.80 — بطل الشاشة الوحيد: حشوة أعمق قليلًا من البطاقات
    // تحته، وشريط ذهبي رفيع بتدرّج الثيم الموجود تحت الرأس.
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 20.dp)) {
        CountdownHeader(target = target, dark = theme.dark, girl = theme.girl, countdownInk = theme.countdownInk)
        Spacer(modifier = Modifier.height(10.dp))
        Box(
            modifier = Modifier.fillMaxWidth().height(3.dp)
                .clip(RoundedCornerShape(50.dp)).background(LibColors.GoldBrush)
        )
        Spacer(modifier = Modifier.height(12.dp))
        when {
            target == null -> CountdownNoTarget(
                girl = theme.girl,
                onPick = onPick
            )
            target - now <= 0L -> CountdownReached(
                girl = theme.girl,
                countdownInk = theme.countdownInk,
                onPick = onPick
            )
            else -> CountdownRunning(
                target = target,
                now = now,
                countdownInk = theme.countdownInk,
                onPick = onPick
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ExamDatePickerDialog(target: Long?, context: Context, onDismiss: () -> Unit) {
    val pickerState = rememberDatePickerState(
        initialSelectedDateMillis = target?.let { localMidnight ->
            Instant.ofEpochMilli(localMidnight).atZone(ZoneId.systemDefault())
                .toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        }
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                pickerState.selectedDateMillis?.let { utcMidnight ->
                    val localDate = Instant.ofEpochMilli(utcMidnight)
                        .atZone(ZoneOffset.UTC).toLocalDate()
                    val localMidnight = localDate.atStartOfDay(ZoneId.systemDefault())
                        .toInstant().toEpochMilli()
                    OfflineStudyVault.setExamDate(context, localMidnight)
                }
                onDismiss()
            }) { Text(sy.medpro.watani.data.tr("تأكيد")) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(sy.medpro.watani.data.tr("إلغاء")) }
        }
    ) {
        DatePicker(state = pickerState, showModeToggle = false)
    }
}

@Composable
internal fun CountdownHeader(target: Long?, dark: Boolean, girl: Boolean, countdownInk: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (target != null) {
            // Model (01) exam tile: the exam's day-of-month on
            // an ivory tile, e.g. «٢٢» for 22 December 2026.
            val examDay = Instant.ofEpochMilli(target).atZone(ZoneId.systemDefault())
                .toLocalDate().dayOfMonth
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(libGoldTint()),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    sy.medpro.watani.data.CountdownDigits.unit(examDay.toLong()),
                    fontFamily = NotoKufiFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 19.sp,
                    color = if (dark) TextOnDark else girlColor(girl, LibColors.Maroon, LibColors.MaroonDeep)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
        } else {
            Icon(
                Icons.Default.Event, contentDescription = null,
                tint = countdownInk, modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(sy.medpro.watani.data.tr("العد التنازلي للامتحان الوطني"),
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = countdownInk
            )
            Text(sy.medpro.watani.data.tr("يُحفظ على جهازك ويعمل دون إنترنت"),
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
internal fun CountdownNoTarget(girl: Boolean, onPick: () -> Unit) {
    Text(
        girlText(girl, "حدّدي تاريخ امتحانكِ ليبدأ العدّ التنازلي.", "حدد تاريخ امتحانك ليبدأ العد التنازلي."),
        fontSize = 13.sp,
        color = MaterialTheme.colorScheme.onSurface
    )
    Spacer(modifier = Modifier.height(12.dp))
    Button(
        onClick = onPick,
        colors = ButtonDefaults.buttonColors(
            containerColor = girlColor(girl, LibColors.Maroon, LibColors.Gold),
            contentColor = girlColor(girl, GirlIvory, LibColors.MaroonDeep)
        ),
        modifier = Modifier.fillMaxWidth().height(48.dp),
        shape = MaterialTheme.shapes.medium
    ) {
        Text(sy.medpro.watani.data.tr("تحديد تاريخ الامتحان"), fontWeight = FontWeight.Bold, fontSize = 15.sp)
    }
}

@Composable
internal fun CountdownReached(girl: Boolean, countdownInk: Color, onPick: () -> Unit) {
    Text(
        girlText(girl, "حان موعد الامتحان! بالتوفيق يا طبيبة المستقبل", "حان موعد الامتحان! بالتوفيق يا طبيب المستقبل"),
        fontWeight = FontWeight.Bold,
        fontSize = 15.sp,
        color = countdownInk
    )
    Spacer(modifier = Modifier.height(12.dp))
    OutlinedButton(
        onClick = onPick,
        modifier = Modifier.fillMaxWidth().height(48.dp),
        shape = MaterialTheme.shapes.medium
    ) {
        Text(sy.medpro.watani.data.tr("تغيير التاريخ"), fontSize = 14.sp)
    }
}

@Composable
internal fun CountdownRunning(target: Long, now: Long, countdownInk: Color, onPick: () -> Unit) {
    val remaining = target - now
    val days = remaining / DAY_MILLIS
    val hours = (remaining % DAY_MILLIS) / HOUR_MILLIS
    val minutes = (remaining % HOUR_MILLIS) / MINUTE_MILLIS
    val seconds = (remaining % MINUTE_MILLIS) / SECOND_MILLIS
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CountdownUnit(modifier = Modifier.weight(1f), value = sy.medpro.watani.data.CountdownDigits.unit(days), label = sy.medpro.watani.data.tr("يوماً"))
        Text(sy.medpro.watani.data.tr(":"), fontWeight = FontWeight.Bold, fontSize = 18.sp, color = countdownInk)
        CountdownUnit(modifier = Modifier.weight(1f), value = sy.medpro.watani.data.CountdownDigits.unit(hours, 2), label = sy.medpro.watani.data.tr("ساعة"))
        Text(sy.medpro.watani.data.tr(":"), fontWeight = FontWeight.Bold, fontSize = 18.sp, color = countdownInk)
        CountdownUnit(modifier = Modifier.weight(1f), value = sy.medpro.watani.data.CountdownDigits.unit(minutes, 2), label = sy.medpro.watani.data.tr("دقيقة"))
        Text(sy.medpro.watani.data.tr(":"), fontWeight = FontWeight.Bold, fontSize = 18.sp, color = countdownInk)
        CountdownUnit(modifier = Modifier.weight(1f), value = sy.medpro.watani.data.CountdownDigits.unit(seconds, 2), label = sy.medpro.watani.data.tr("ثانية"))
    }
    Spacer(modifier = Modifier.height(10.dp))
    val dateText = Instant.ofEpochMilli(target).atZone(ZoneId.systemDefault())
        .toLocalDate().format(
            java.time.format.DateTimeFormatter.ofPattern(
                "d MMMM yyyy", java.util.Locale("ar")
            )
        )
    Text(sy.medpro.watani.data.tr("تاريخ الامتحان: ${sy.medpro.watani.data.CountdownDigits.eastern(dateText)}"),
        fontSize = 13.sp,
        color = MaterialTheme.colorScheme.onSurface
    )
    Spacer(modifier = Modifier.height(12.dp))
    OutlinedButton(
        onClick = onPick,
        modifier = Modifier.fillMaxWidth().height(48.dp),
        shape = MaterialTheme.shapes.medium
    ) {
        Text(sy.medpro.watani.data.tr("تغيير التاريخ"), fontSize = 14.sp)
    }
}

@Composable
private fun CountdownUnit(modifier: Modifier = Modifier, value: String, label: String) {
    // 1.2.67: the digits sit on libGoldTint() — DarkFeaturedContainer
    // in dark mode — where raw maroon measured 1.07:1 (the doctor's
    // screenshot). Dark takes the ivory ink: 12.88:1, pinned by
    // DarkContrastTest.countdownPairs_meetExplicitHighContrast.
    val digitColor = if (wataniDarkTheme()) TextOnDark else LibColors.Maroon
    Surface(
        color = libGoldTint(),
        shape = MaterialTheme.shapes.medium,
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(vertical = 10.dp)
        ) {
            Text(value, fontWeight = FontWeight.Bold, fontSize = 24.sp, color = digitColor)
            Text(sy.medpro.watani.data.tr(label), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}


