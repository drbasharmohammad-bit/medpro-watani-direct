package sy.medpro.watani.ui.notify

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import sy.medpro.watani.ui.theme.brandInk

// 1.2.77: «حماية العينين» — قاعدة 20-20-20 لكل الطلاب: كل 20 دقيقة
// تظهر طبقة توقف تطلب النظر إلى مكان بعيد 20 ثانية ثم تختفي وحدها
// وتعيد ضبط الدورة. التصميم الرخيص (SUBJECT_ENTRY_LAG.md §7):
// كوروتين واحد، لا تنقّل، لا AlarmManager/WorkManager، وعدّاد الثواني
// يحدّث نص المؤقت وحده — لا إعادة رسم للشاشة تحته.
// 1.2.81: نُقلت من داخل الأسئلة (ui.quiz) إلى هنا — والتذكير
// يشتغل على مستوى التطبيق كله من MainActivity، وين ما كان
// الطالب، مو بس داخل الأسئلة. زر العين في أعلى شاشة الكويز
// أُلغي. المفتاح نفسه صار صفًا مباشرًا بمفتاح في مجموعة
// «الأدوات» في الدرج، فوق «الوضع الليلي» (بأمر الدكتور —
// مكانه في «الإشعارات والتذكير» كان خطأ). الأداة اليدوية
// في «ركن العناية» (SelfCareBody) منفصلة وتبقى كما هي.
// لا يناسبها ReminderScheduler: ذاك منبّهات AlarmManager لإشعارات
// نظام تصل والتطبيق مغلق؛ هذا تذكير داخل التطبيق أثناء استخدامه.

// SharedPreferences file shared with the app settings (theme
// state in MainActivity already uses it); the key is unique.
private const val EYE_PROTECTION_PREFS_NAME = "watani_settings"
// نظام الحساسات (2026-12-14): مفتاح واحد للنظام كله —
// استراحة العين تتبع مفتاح النظام نفسه، لا مفتاحاً منفصلاً.
private const val EYE_PROTECTION_ENABLED_KEY = "sensor_system_enabled"

// 20 minutes between breaks; 20 seconds per break.
internal const val EYE_BREAK_INTERVAL_MILLIS = 20L * 60L * 1000L
internal const val EYE_BREAK_SECONDS = 20
private const val EYE_BREAK_TICK_MILLIS = 1000L
private const val EYE_BREAK_DEFER_MAX_MILLIS = 5L * 60L * 1000L

/**
 * The ONE source of truth for the eye-rest toggle: the same
 * `eye_protection_enabled` key in `watani_settings` the quiz
 * button used to read/write (1.2.77). The Settings toggle and
 * the app-wide reminder both go through here, so they can
 * never diverge.
 */
internal object EyeProtectionPrefs {
    fun isEnabled(context: Context): Boolean =
        SensorSystemPrefs.isEnabled(context)

    fun setEnabled(context: Context, enabled: Boolean) {
        SensorSystemPrefs.setEnabled(context, enabled)
    }
}

/**
 * The eye toggle's live value for a switch that lives outside
 * the reminder itself (the drawer «الأدوات» row, 1.2.81): reads
 * the same `eye_protection_enabled` key and re-reads it on
 * every write, so the switch always shows the pref's value.
 */
@Composable
internal fun rememberEyeProtectionEnabled(): Boolean {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(EyeProtectionPrefs.isEnabled(context)) }
    // Same listener shape as rememberEyeProtectionState: a write
    // from the drawer switch (or anywhere else) reaches every
    // live reader — the pref file is the single source of truth.
    DisposableEffect(context) {
        val prefs = context.getSharedPreferences(EYE_PROTECTION_PREFS_NAME, Context.MODE_PRIVATE)
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == EYE_PROTECTION_ENABLED_KEY) {
                enabled = EyeProtectionPrefs.isEnabled(context)
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose {
            prefs.unregisterOnSharedPreferenceChangeListener(listener)
        }
    }
    return enabled
}

/**
 * The eye-protection holder for one app session. The preference
 * is read once when the app opens and re-read on every write
 * (see [rememberEyeProtectionState]); the break state itself is
 * in-memory only (a break never survives a process restart).
 */
internal class EyeProtectionState(enabled: Boolean) {
    var isEnabled by mutableStateOf(enabled)
        private set
    var isBreakVisible by mutableStateOf(false)
        private set
    var secondsLeft by mutableIntStateOf(EYE_BREAK_SECONDS)
        private set

    /**
     * Sync from the shared pref (driven by the listener in
     * [rememberEyeProtectionState]): turning it off mid-break
     * hides the overlay at once; the effect below is also
     * re-keyed and its coroutine cancelled.
     */
    internal fun syncEnabled(enabled: Boolean) {
        if (!enabled) isBreakVisible = false
        isEnabled = enabled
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

    /**
     * Dismiss early (the overlay's «متابعة الدراسة الآن» button):
     * hides the overlay and ends the countdown, so the effect
     * re-arms the next 20-minute cycle.
     */
    internal fun dismissBreak() {
        isBreakVisible = false
        secondsLeft = 0
    }
}

@Composable
internal fun rememberEyeProtectionState(): EyeProtectionState {
    val context = LocalContext.current
    val state = remember { EyeProtectionState(EyeProtectionPrefs.isEnabled(context)) }
    // Same listener shape as rememberThemeModeState: a write from
    // the Settings toggle (or anywhere else) reaches every live
    // reader — the pref file is the single source of truth.
    DisposableEffect(context) {
        val prefs = context.getSharedPreferences(EYE_PROTECTION_PREFS_NAME, Context.MODE_PRIVATE)
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == EYE_PROTECTION_ENABLED_KEY) {
                state.syncEnabled(EyeProtectionPrefs.isEnabled(context))
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose {
            prefs.unregisterOnSharedPreferenceChangeListener(listener)
        }
    }
    return state
}

/**
 * The single coroutine of the feature, owned by the app
 * composition: delay(20 minutes) -> show the break overlay ->
 * tick the 20-second counter -> hide and re-arm. Disabling the
 * feature re-keys it, so no timer ever leaks while it is off.
 * The per-second tick writes only [EyeProtectionState.secondsLeft],
 * which only the countdown text below reads — the screen under
 * the overlay never recomposes per tick.
 */
@Composable
internal fun EyeProtectionEffect(state: EyeProtectionState) {
    LaunchedEffect(state.isEnabled) {
        if (!state.isEnabled) return@LaunchedEffect
        while (true) {
            delay(EYE_BREAK_INTERVAL_MILLIS)
            // لا مقاطعة أثناء الإجابة (2026-12-14): أثناء سؤال
            // مفتوح تُؤجَّل الاستراحة حتى يُجاب عنه، وبحد أقصى
            // خمس دقائق ثم تُتخطى هذه الدورة بهدوء.
            val dueAt = android.os.SystemClock.elapsedRealtime()
            var waitedMillis = 0L
            while (SensorQuizSignal.quizVisible &&
                SensorQuizSignal.lastAnswerAtMillis <= dueAt &&
                waitedMillis < EYE_BREAK_DEFER_MAX_MILLIS
            ) {
                delay(EYE_BREAK_TICK_MILLIS)
                waitedMillis += EYE_BREAK_TICK_MILLIS
            }
            if (waitedMillis >= EYE_BREAK_DEFER_MAX_MILLIS) continue
            state.showBreak()
            while (state.secondsLeft > 0) {
                delay(EYE_BREAK_TICK_MILLIS)
                state.tickBreak()
            }
            state.hideBreak()
        }
    }
}

/**
 * The app-wide eye-rest host (1.2.81): one state + the single
 * break coroutine, owned by the MainActivity composition, with
 * the break overlay drawn on top of every screen. Call once,
 * as the last child of the root Box, so it covers drawer, top
 * bar and content alike.
 */
@Composable
internal fun EyeProtectionAppHost() {
    val state = rememberEyeProtectionState()
    EyeProtectionEffect(state)
    if (state.isBreakVisible) {
        EyeProtectionBreakOverlay(state)
    }
}

/**
 * The break screen: a full-screen overlay on top of whatever
 * the student is doing (a Box sibling of the app content), NOT
 * a navigation destination — the screen underneath is untouched
 * and resumes exactly where it was.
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
            Text(text = sy.medpro.watani.data.tr("راحة للعينين"),
                fontWeight = FontWeight.Bold,
                fontSize = 24.sp,
                color = brandInk()
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(text = sy.medpro.watani.data.tr("توقف وانظر إلى شيء بعيد (نحو 20 قدمًا) لمدة 20 ثانية"),
                fontSize = 16.sp,
                lineHeight = 35.sp,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(24.dp))
            EyeBreakCountdownText(state)
            Spacer(modifier = Modifier.height(8.dp))
            Text(text = sy.medpro.watani.data.tr("ثانية ثم تعود إلى دراستك"),
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
            )
            Spacer(modifier = Modifier.height(16.dp))
            TextButton(onClick = { state.dismissBreak() }) {
                Text(sy.medpro.watani.data.tr("متابعة الدراسة الآن"), fontSize = 15.sp, color = brandInk())
            }
        }
    }
}

/**
 * The ONLY reader of the per-second counter: this Text alone
 * recomposes each tick; the overlay column and the screen below
 * never do. The state is read here (not passed as an Int) so the
 * read — and the recomposition — stays scoped to this composable.
 */
@Composable
private fun EyeBreakCountdownText(state: EyeProtectionState) {
    Text(text = sy.medpro.watani.data.tr("${state.secondsLeft}"),
        fontWeight = FontWeight.Bold,
        fontSize = 64.sp,
        color = brandInk()
    )
}
