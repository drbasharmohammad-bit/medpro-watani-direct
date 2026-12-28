package sy.medpro.watani.ui.girls

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.time.LocalDate
import sy.medpro.watani.ui.drawer.DrawerScreenScaffold
import sy.medpro.watani.ui.library.LibCard
import sy.medpro.watani.ui.notify.NotificationPermissionLauncher
import sy.medpro.watani.ui.notify.NotificationSettingsState
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.wataniGirlTheme

/**
 * «ركن العناية» (1.2.75) — the Girls self-care corner, Girl mode only.
 *
 * Everything here is local and private: mood, water, sleep and
 * gratitude never leave the phone. Sections, each in its own file so
 * no file grows past the length gate:
 * - mood check-in + 7-day history + daily tip ([SelfCareMood])
 * - water tracker ([SelfCareWater])
 * - guided breathing ([SelfCareBreathing])
 * - sleep: bedtime + log + exam-night tips ([SelfCareSleep])
 * - stretching + eye rest ([SelfCareBody])
 * - gratitude + nutrition + vitamins ([SelfCareMind])
 *
 * Deliberately NOT included: a break reminder (the Pomodoro/focus
 * timer already does that) and a cycle tracker (removed by the
 * owner).
 */
@Composable
fun SelfCareScreen(onBack: () -> Unit) {
    // 1.2.77 self-guard: same as GirlsCardsScreen — the route
    // is gated in TipsScreensHost too, but the screen itself
    // must never render outside Girl mode.
    if (!wataniGirlTheme()) {
        GirlsModeUnavailable(title = sy.medpro.watani.data.tr("ركن العناية"), onBack = onBack)
        return
    }
    val context = LocalContext.current
    // Reminder permission (1.2.75 fix): the water + bedtime toggles
    // share the notification state machine — enabling one requests
    // POST_NOTIFICATIONS when needed, and a denial shows a settings
    // shortcut instead of a silent failure.
    val permissionState = remember { NotificationSettingsState() }
    // Re-check the permission whenever the screen resumes: the
    // student may have granted or revoked it in system settings,
    // and the toggles must show the real state. A grant clears a
    // stale denial note from this session.
    val lifecycleOwner = LocalLifecycleOwner.current
    var permissionTick by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                permissionTick++
                if (permissionState.notificationsGranted(context)) {
                    permissionState.deniedNote = false
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val permissionGranted = remember(permissionTick) {
        permissionState.notificationsGranted(context)
    }
    NotificationPermissionLauncher(
        permissionState,
        explainText = "ليصلك تذكير الماء وموعد النوم على شاشة هاتفك حتى والتطبيق مغلق، يحتاج التطبيق إذن الإشعارات من النظام. " +
            "الإشعارات محلية من جهازك فقط، ويمكنك إيقافها متى شئت من هنا."
    )
    DrawerScreenScaffold(title = sy.medpro.watani.data.tr("ركن العناية"), onBack = onBack) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { SelfCareMoodSection() }
            item { SelfCareWaterSection(permissionState, permissionGranted) }
            item { SelfCareBreathingSection() }
            item { SelfCareSleepSection(permissionState, permissionGranted) }
            item { SelfCareBodySection() }
            item { SelfCareMindSection() }
            if (permissionState.deniedNote) {
                item {
                    SelfCarePermissionBlockedNote(
                        "إشعارات التطبيق غير مفعّلة من النظام بعد — فعّلها من إعدادات هاتفك (التطبيقات ← Med Pro ← الإشعارات) ثم أعد تشغيل المفتاح هنا."
                    )
                }
            }
        }
    }
}

/** Today's date, refreshed on every resume (1.2.77): a bare
 * `remember { LocalDate.now() }` goes stale when the app stays
 * open across midnight, so every write after midnight would
 * land on yesterday's date. Recomputing on ON_RESUME keeps
 * the six sections on the right day; the day-dependent reads
 * key on the returned date too, so they refresh with it. */
@Composable
internal fun rememberTodayDate(): LocalDate {
    val lifecycleOwner = LocalLifecycleOwner.current
    var dayTick by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) dayTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    return remember(dayTick) { LocalDate.now() }
}

/** One self-care section: a card with a title and its content. */
@Composable
internal fun SelfCareSection(title: String, content: @Composable () -> Unit) {
    LibCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(text = sy.medpro.watani.data.tr(title),
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = brandInk()
            )
            Spacer(modifier = Modifier.height(10.dp))
            content()
        }
    }
}

/** Small − value + stepper (hours, minutes, glasses) shared by the
 * water, sleep and reminder rows. */
@Composable
internal fun SelfCareStepper(
    label: String,
    valueText: String,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(text = sy.medpro.watani.data.tr(label),
            fontSize = 13.sp,
            modifier = Modifier.weight(1f)
        )
        IconButton(onClick = onDecrease) {
            Icon(Icons.Default.Remove, contentDescription = sy.medpro.watani.data.tr("إنقاص"))
        }
        Text(text = sy.medpro.watani.data.tr(valueText),
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            color = brandInk()
        )
        IconButton(onClick = onIncrease) {
            Icon(Icons.Default.Add, contentDescription = sy.medpro.watani.data.tr("زيادة"))
        }
    }
}
