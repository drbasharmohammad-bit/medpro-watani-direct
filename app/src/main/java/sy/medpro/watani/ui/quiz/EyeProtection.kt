package sy.medpro.watani.ui.quiz

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.brandInk

// 1.2.77: «حماية العينين» — قاعدة 20-20-20 لكل الطلاب في بنك
// الأسئلة (ليست خاصة بالبنات). زر في أعلى شاشة الكويز يفعّل
// الميزة؛ كل 20 دقيقة تظهر طبقة توقف فوق الكويز تطلب النظر
// إلى مكان بعيد 20 ثانية ثم تختفي وحدها وتعيد ضبط الدورة.
// التصميم الرخيص (SUBJECT_ENTRY_LAG.md §7): كوروتين واحد في
// نطاق شاشة الكويز، لا تنقّل، لا AlarmManager/WorkManager،
// وعدّاد الثواني يحدّث نص المؤقت وحده — لا إعادة رسم للسؤال.

// SharedPreferences file shared with the app settings (theme
// state in MainActivity already uses it); the key is unique.
private const val EYE_PROTECTION_PREFS_NAME = "watani_settings"
private const val EYE_PROTECTION_ENABLED_KEY = "eye_protection_enabled"

// 20 minutes between breaks; 20 seconds per break.
internal const val EYE_BREAK_INTERVAL_MILLIS = 20L * 60L * 1000L
internal const val EYE_BREAK_SECONDS = 20
private const val EYE_BREAK_TICK_MILLIS = 1000L

/**
 * The eye-protection holder for one quiz sitting. The preference
 * is read once when the quiz opens and written on every toggle,
 * so it survives restarts; the break state itself is in-memory
 * only (a break never survives leaving the quiz).
 */
internal class EyeProtectionState(enabled: Boolean) {
    var isEnabled by mutableStateOf(enabled)
        private set
    var isBreakVisible by mutableStateOf(false)
        private set
    var secondsLeft by mutableIntStateOf(EYE_BREAK_SECONDS)
        private set

    fun toggle(context: Context) {
        val newValue = !isEnabled
        context.getSharedPreferences(EYE_PROTECTION_PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(EYE_PROTECTION_ENABLED_KEY, newValue)
            .apply()
        // Turning it off mid-break hides the overlay at once; the
        // effect below is also re-keyed and its coroutine cancelled.
        if (!newValue) isBreakVisible = false
        isEnabled = newValue
    }

    internal fun showBreak() {
        secondsLeft = EYE_BREAK_SECONDS
        isBreakVisible = true
    }

    internal fun tickBreak() {
        if (secondsLeft > 0) secondsLeft--
    }

    internal fun hideBreak() {
        isBreakVisible = false
    }
}

@Composable
internal fun rememberEyeProtectionState(): EyeProtectionState {
    val context = LocalContext.current
    return remember {
        val enabled = context
            .getSharedPreferences(EYE_PROTECTION_PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(EYE_PROTECTION_ENABLED_KEY, false)
        EyeProtectionState(enabled)
    }
}

/**
 * The single coroutine of the feature, owned by the quiz
 * composition: delay(20 minutes) -> show the break overlay ->
 * tick the 20-second counter -> hide and re-arm. Leaving the
 * quiz cancels it (LaunchedEffect leaves the composition) and
 * disabling the feature re-keys it, so no timer ever leaks
 * outside the quiz. The per-second tick writes only
 * [EyeProtectionState.secondsLeft], which only the countdown
 * text below reads — the question list never recomposes per tick.
 */
@Composable
internal fun EyeProtectionEffect(state: EyeProtectionState) {
    LaunchedEffect(state.isEnabled) {
        if (!state.isEnabled) return@LaunchedEffect
        while (true) {
            delay(EYE_BREAK_INTERVAL_MILLIS)
            state.showBreak()
            while (state.secondsLeft > 0) {
                delay(EYE_BREAK_TICK_MILLIS)
                state.tickBreak()
            }
            state.hideBreak()
        }
    }
}

/** The toggle in the quiz top bar: gold eye while on, plain while off. */
@Composable
internal fun EyeProtectionButton(state: EyeProtectionState) {
    val context = LocalContext.current
    IconButton(onClick = { state.toggle(context) }) {
        Icon(
            imageVector = if (state.isEnabled) Icons.Default.Visibility else Icons.Default.VisibilityOff,
            contentDescription = "حماية العينين",
            tint = if (state.isEnabled) GoldAccent else MaterialTheme.colorScheme.onPrimary
        )
    }
}

/**
 * The break screen: an overlay on top of the quiz (a Box sibling
 * of the Scaffold), NOT a navigation destination — the sitting
 * underneath is untouched and resumes exactly where it was.
 */
@Composable
internal fun EyeProtectionBreakOverlay(state: EyeProtectionState) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(24.dp)
        ) {
            Text(
                text = "راحة للعينين",
                fontWeight = FontWeight.Bold,
                fontSize = 24.sp,
                color = brandInk()
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "توقف وانظر إلى مكان بعيد",
                fontSize = 16.sp,
                lineHeight = 24.sp,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(24.dp))
            EyeBreakCountdownText(state)
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "ثانية ثم تعود إلى أسئلتك",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
            )
        }
    }
}

/**
 * The ONLY reader of the per-second counter: this Text alone
 * recomposes each tick; the overlay column and the quiz below
 * never do. The state is read here (not passed as an Int) so the
 * read — and the recomposition — stays scoped to this composable.
 */
@Composable
private fun EyeBreakCountdownText(state: EyeProtectionState) {
    Text(
        text = "${state.secondsLeft}",
        fontWeight = FontWeight.Bold,
        fontSize = 64.sp,
        color = brandInk()
    )
}
