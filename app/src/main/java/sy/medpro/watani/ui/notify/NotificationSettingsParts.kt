package sy.medpro.watani.ui.notify

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import sy.medpro.watani.data.ReminderConfig
import sy.medpro.watani.data.ReminderSettings
import sy.medpro.watani.data.ReminderSettingsTimes
import sy.medpro.watani.notify.FocusSessionService
import sy.medpro.watani.notify.ReminderScheduler
import sy.medpro.watani.notify.StudyNotificationPlumbing
import sy.medpro.watani.notify.StudyNotifications
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.lineColor

/** Batch 5.6 extraction from NotificationSettingsScreen.kt: the
 * permission/toggle state machine and the screen's cards, verbatim.
 * The String.format time call stays in the host file (D-LOC keep). */

internal class NotificationSettingsState {
    var config by mutableStateOf<ReminderConfig?>(null)
    var deniedNote by mutableStateOf(false)

    // أيّ مفتاح ينتظر نتيجة الإذن (قيمة من مفاتيح applyToggle).
    var pendingToggle by mutableStateOf<String?>(null)
    var showExplainDialog by mutableStateOf(false)

    // منتقي الوقت المفتوح الآن: "study" أو "mistakes" أو "question".
    var pickerTarget by mutableStateOf<String?>(null)

    fun notificationsGranted(context: android.content.Context): Boolean {
        if (!StudyNotificationPlumbing.canPost(context)) return false
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
    }

    fun applyToggle(context: android.content.Context, kind: String, enabled: Boolean) {
        when (kind) {
            "study" -> ReminderSettings.setStudyEnabled(context, enabled)
            "mistakes" -> ReminderSettings.setMistakesEnabled(context, enabled)
            "countdown" -> {
                ReminderSettings.setCountdownCardEnabled(context, enabled)
                // البطاقة تظهر/تختفي فورًا مع مفتاحها.
                if (enabled) StudyNotifications.postCountdownCard(context)
                else StudyNotifications.cancelCountdownCard(context)
            }
            "question" -> ReminderSettings.setQuestionEnabled(context, enabled)
            "focusbar" -> {
                ReminderSettings.setFocusBarEnabled(context, enabled)
                // جلسة جارية الآن تلحقها الخدمة أو تتركها فورًا.
                FocusSessionService.sync(context)
            }
            "strong" -> ReminderSettings.setStrongAlarmEnabled(context, enabled)
            "focusdone" -> ReminderSettings.setFocusDoneEnabled(context, enabled)
            // Girls self-care (1.2.75 fix): the water + bedtime
            // reminders are permission-gated here too — the same
            // explain-dialog → system-request → denied-note flow
            // as the study reminders, so the toggle never promises
            // a notification the system permission blocks.
            // (The store setters re-plant the alarms themselves;
            // the rescheduleAll below is the same idempotent call.)
            "water" -> sy.medpro.watani.ui.girls.SelfCareStore.setWaterReminderEnabled(context, enabled)
            "bedtime" -> sy.medpro.watani.ui.girls.SelfCareStore.setBedtimeReminderEnabled(context, enabled)
        }
        config = ReminderSettings.config(context)
        ReminderScheduler.rescheduleAll(context)
    }

    fun onToggle(context: android.content.Context, kind: String, wantOn: Boolean) {
        if (!wantOn) {
            applyToggle(context, kind, false)
            return
        }
        if (notificationsGranted(context)) {
            applyToggle(context, kind, true)
            deniedNote = false
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // شرح أولًا، ثم طلب النظام — مرة واحدة لكل محاولة طالب.
            pendingToggle = kind
            showExplainDialog = true
        } else {
            // أندرويد أقدم: لا إذن تشغيل، لكن إشعارات التطبيق قد تكون
            // معطلة من إعدادات النظام — لا نفترض النجاح.
            deniedNote = true
        }
    }
}

@Composable
internal fun NotificationPermissionLauncher(
    state: NotificationSettingsState,
    // Self-care (1.2.75 fix) explains its own reminders; the
    // default text stays the study-reminder one for the
    // notification settings screen.
    explainText: String? = null
) {
    val context = LocalContext.current
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val kind = state.pendingToggle
        state.pendingToggle = null
        if (granted && kind != null) {
            state.applyToggle(context, kind, true)
            state.deniedNote = false
        } else {
            state.deniedNote = true
        }
    }
    if (state.showExplainDialog) {
        AlertDialog(
            onDismissRequest = {
                state.showExplainDialog = false
                state.pendingToggle = null
            },
            title = { Text("إذن الإشعارات") },
            text = {
                Text(
                    explainText ?: "ليصلك التذكير على شاشة هاتفك حتى والتطبيق مغلق، يحتاج التطبيق إذن الإشعارات من النظام. " +
                        "الإشعارات محلية من جهازك فقط (تذكير الدراسة ومستحقّات مراجعة الأخطاء وميزات شاشة القفل)، ويمكنك إيقافها متى شئت من هنا."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    state.showExplainDialog = false
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }) { Text("متابعة") }
            },
            dismissButton = {
                TextButton(onClick = {
                    state.showExplainDialog = false
                    state.pendingToggle = null
                }) { Text("ليس الآن") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NotificationTimePickerDialog(state: NotificationSettingsState) {
    val context = LocalContext.current
    val target = state.pickerTarget ?: return
    val config = state.config ?: return
    val (initHour, initMinute, pickerTitle) = when (target) {
        "mistakes" -> Triple(config.mistakesHour, config.mistakesMinute, "وقت تنبيه مراجعة الأخطاء")
        "question" -> Triple(config.questionHour, config.questionMinute, "وقت سؤال اليوم")
        "quiet_start" -> Triple(config.quietStartHour, 0, "بداية الأوقات الصامتة")
        "quiet_end" -> Triple(config.quietEndHour, 0, "نهاية الأوقات الصامتة")
        else -> Triple(config.hour, config.minute, "وقت التذكير اليومي")
    }
    val pickerState = rememberTimePickerState(
        initialHour = initHour,
        initialMinute = initMinute,
        is24Hour = true
    )
    AlertDialog(
        onDismissRequest = { state.pickerTarget = null },
        title = { Text(pickerTitle) },
        text = { TimePicker(state = pickerState) },
        confirmButton = {
            TextButton(onClick = {
                when (target) {
                    "mistakes" -> ReminderSettingsTimes.setMistakesTime(context, pickerState.hour, pickerState.minute)
                    "question" -> ReminderSettingsTimes.setQuestionTime(context, pickerState.hour, pickerState.minute)
                    "quiet_start" -> ReminderSettingsTimes.setQuietStartHour(context, pickerState.hour)
                    "quiet_end" -> ReminderSettingsTimes.setQuietEndHour(context, pickerState.hour)
                    else -> ReminderSettingsTimes.setTime(context, pickerState.hour, pickerState.minute)
                }
                state.config = ReminderSettings.config(context)
                ReminderScheduler.rescheduleAll(context)
                state.pickerTarget = null
            }) { Text("حفظ") }
        },
        dismissButton = {
            TextButton(onClick = { state.pickerTarget = null }) { Text("إلغاء") }
        }
    )
}

@Composable
internal fun StudyTimeCard(state: NotificationSettingsState) {
    val config = state.config ?: return
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, lineColor()),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("وقت تذكير الدراسة", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = brandInk())
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                "الساعة ${notificationFmtTime(config.hour, config.minute)} — وقت تذكير الدراسة اليومي (والمنبّه القوي " +
                    "معه). لتنبيه الأخطاء وسؤال اليوم وقتاهما داخل بطاقتيهما " +
                    "بقسم «تذكيرات مجدولة».",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
            )
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedButton(
                onClick = { state.pickerTarget = "study" },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = MaterialTheme.shapes.medium
            ) {
                Text("تغيير الوقت", fontSize = 14.sp)
            }
        }
    }
}

@Composable
internal fun StrongAlarmCard(state: NotificationSettingsState) {
    val context = LocalContext.current
    val config = state.config ?: return
    // 1.2.82 (إصلاح 2): المنبّه القوي لا يعمل إلا مع تذكير
    // الدراسة اليومي (قرار ملء الشاشة يشترط الاثنين معًا) —
    // فمفتاحه معطّل ما دام التذكير مطفأً، مع سبب ظاهر، بدل
    // مفتاح حرّ يوحي بأنه يعمل وحده.
    val studyOn = config.studyEnabled
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, lineColor()),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("منبّه الدراسة القوي (ملء الشاشة)", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = brandInk())
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                "بدل الإشعار العادي: في وقت تذكير الدراسة تضيء شاشة كاملة فوق القفل «حان وقت الدراسة» مع هدف " +
                    "اليوم وزر بدء أو تأجيل عشر دقائق. يعمل مع تذكير الدراسة اليومي حين يكون مفعّلًا.",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    when {
                        !studyOn && config.strongAlarmEnabled -> "مفعّل لكنه لا يعمل الآن"
                        config.strongAlarmEnabled -> "مفعّل"
                        else -> "معطّل"
                    },
                    fontSize = 14.sp
                )
                Switch(
                    checked = config.strongAlarmEnabled,
                    onCheckedChange = { state.onToggle(context, "strong", it) },
                    enabled = studyOn,
                    colors = SwitchDefaults.colors(checkedThumbColor = MaterialTheme.colorScheme.primary)
                )
            }
            if (!studyOn) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "يحتاج تذكير الدراسة اليومي أولًا — فعّله من قسم «التذكير اليومي» " +
                        "ليشتغل المنبّه القوي في وقته.",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
            }
            FullScreenIntentGuidance(config, context)
        }
    }
}

/** A timed toggle card's texts and routing (bundle). */
internal data class TimedToggleSpec(
    val title: String,
    val description: String,
    val kind: String,
    val pickerTarget: String
)

@Composable
internal fun TimedToggleCard(
    state: NotificationSettingsState,
    spec: TimedToggleSpec,
    enabled: Boolean,
    timeLabel: String
) {
    val title = spec.title
    val description = spec.description
    val kind = spec.kind
    val pickerTarget = spec.pickerTarget
    val context = LocalContext.current
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, lineColor()),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = brandInk())
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                description,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(if (enabled) "مفعّل" else "معطّل", fontSize = 14.sp)
                Switch(
                    checked = enabled,
                    onCheckedChange = { state.onToggle(context, kind, it) },
                    colors = SwitchDefaults.colors(checkedThumbColor = MaterialTheme.colorScheme.primary)
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("وقته: الساعة $timeLabel", fontSize = 13.sp)
                TextButton(onClick = { state.pickerTarget = pickerTarget }) { Text("تغيير") }
            }
        }
    }
}

@Composable
internal fun FullScreenIntentGuidance(config: ReminderConfig, context: android.content.Context) {
        if (config.strongAlarmEnabled &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
            !StudyNotificationPlumbing.canUseFullScreenIntent(context)
        ) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                "ينقصه إذن «إشعارات ملء الشاشة» من نظام هاتفك — بدونه يصلك التذكير إشعارًا عاديًا. فعّله من إعدادات النظام:",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.error
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                onClick = {
                    val intent = Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                        data = Uri.parse("package:${context.packageName}")
                    }
                    try {
                        context.startActivity(intent)
                    } catch (_: Exception) {
                        // Sweep fix L-5: the failure used to be
                        // swallowed, leaving a seemingly dead
                        // button; mirror the Toast feedback the
                        // share flows already use.
                        android.widget.Toast.makeText(
                            context,
                            "تعذّرت فتح إعدادات النظام — أعد المحاولة.",
                            android.widget.Toast.LENGTH_SHORT
                        ).show()
                    }
                },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = MaterialTheme.shapes.medium
            ) {
                Text("فتح إعدادات ملء الشاشة", fontSize = 14.sp)
            }
        }

}

@Composable
internal fun NotificationDailySection(state: NotificationSettingsState) {
    val context = LocalContext.current
    val config = state.config ?: return
    // ---------------- قسم: التذكير اليومي ----------------
    // 1.2.31: قسمان بعناوين صريحة — قبل هذا كانت ميزات شاشة
    // القفل مبعثرة بين التذكيرات بلا عنوان يجمعها، فلم يجدها
    // الدكتور أصلًا («وين أشوفها بالتطبيق»).
    SectionHeader(
        title = "التذكير اليومي",
        subtitle = "الإشعار الأساسي الذي يصلك كل يوم في وقت الدراسة."
    )

    // ---------------- تذكير الدراسة اليومي ----------------
    if (config != null) {
        ToggleCard(
            title = "تذكير الدراسة اليومي",
            description = "إشعار يصلك على هاتفك كل يوم في الوقت الذي تختاره — حتى والتطبيق مغلق ودون إنترنت.",
            enabled = config.studyEnabled,
            onToggle = { state.onToggle(context, "study", it) }
        )

        // ---------------- وقت تذكير الدراسة ----------------
        StudyTimeCard(state)
    }
}

@Composable
internal fun NotificationScheduledSection(state: NotificationSettingsState) {
    val context = LocalContext.current
    val config = state.config ?: return
    // ---------------- قسم: تذكيرات مجدولة ----------------
    // 1.2.82 (إصلاح 1): تنبيه الأخطاء وسؤال اليوم تنبيهات يومية
    // بأوقاتها — تصل كإشعارات عادية، وليست من ميزات شاشة القفل.
    // كانت مجموعة تحت عنوان «الظهور على شاشة القفل» فأوهم
    // العنوان أنها تظهر على القفل؛ الآن بقسمها الخاص.
    SectionHeader(
        title = "تذكيرات مجدولة",
        subtitle = "تنبيهات يومية بأوقاتها الخاصة — تصل كإشعارات عادية على هاتفك، " +
            "وليست من ميزات شاشة القفل."
    )

    if (config != null) {
        // ---------------- تنبيه مراجعة الأخطاء ----------------
        TimedToggleCard(
            state = state,
            spec = TimedToggleSpec(
                title = "تنبيه مراجعة الأخطاء",
                description = "إشعار يومي واحد بعدد أسئلة «أخطائي» التي حان وقت مراجعتها — لا يُرسل إن لم يوجد " +
                    "مستحقّات. زره «ابدأ المراجعة» يفتح جلسة المراجعة مباشرة.",
                kind = "mistakes",
                pickerTarget = "mistakes"
            ),
            enabled = config.mistakesEnabled,
            timeLabel = notificationFmtTime(config.mistakesHour, config.mistakesMinute)
        )

        // ---------------- سؤال اليوم صباحًا ----------------
        TimedToggleCard(
            state = state,
            spec = TimedToggleSpec(
                title = "سؤال اليوم صباحًا",
                description = "كل صباح يصلك سؤال اليوم بنصّه ومادته، والنقر عليه يفتح " +
                    "شاشة «التحدي اليومي» لحلّه فورًا. يحتاج بنوكًا محمّلة على جهازك.",
                kind = "question",
                pickerTarget = "question"
            ),
            enabled = config.questionEnabled,
            timeLabel = notificationFmtTime(config.questionHour, config.questionMinute)
        )
    }
}

@Composable
internal fun NotificationLockSection(state: NotificationSettingsState) {
    val context = LocalContext.current
    val config = state.config ?: return
    // ---------------- قسم: الظهور على شاشة القفل ----------------
    // 1.2.82 (إصلاح 1): هنا فقط ما يظهر فعلًا على شاشة القفل —
    // المنبّه بملء الشاشة وبطاقة العدّاد الدائمة وشريط التركيز
    // الحي. التذكيرات المجدولة انتقلت لقسمها الخاص أعلاه.
    SectionHeader(
        title = "الظهور على شاشة القفل",
        subtitle = "ميزات تظهر فعلًا على شاشة قفل هاتفك — كل واحدة بمفتاحها، " +
            "وكلها معطّلة حتى تفعّلها بنفسك."
    )

    if (config != null) {
        // ---------------- المنبّه القوي بملء الشاشة ----------------
        StrongAlarmCard(state)

        // ---------------- بطاقة العدّاد الدائمة ----------------
        ToggleCard(
            title = "بطاقة العدّاد على شاشة القفل",
            description =
                "بطاقة ثابتة صامتة أعلى إشعارات القفل: كم بقي على الامتحان الوطني وشريط تقدم هدف اليوم — تتحدث " +
                    "وحدها عند منتصف الليل وبعد جلساتك وعند فتح التطبيق.",
            enabled = config.countdownCardEnabled,
            onToggle = { state.onToggle(context, "countdown", it) }
        )

        // ---------------- شريط التركيز الحي ----------------
        ToggleCard(
            title = "شريط التركيز على شاشة القفل",
            description = "أثناء جلسة التركيز (البومودورو) يعيش عدّادها على شاشة القفل مع زرّي إيقاف مؤقت وإنهاء، والجلسة لا تموت إذا أُغلق التطبيق.",
            enabled = config.focusBarEnabled,
            onToggle = { state.onToggle(context, "focusbar", it) }
        )
    }
}

/**
 * قسم «رفيق ميد برو»: حدود الإشعارات الموحدة — سقف 3 إشعارات
 * منبّهة باليوم، وأوقات صامتة ليلية (افتراضيًا 23:00–07:00)،
 * ومفتاح إشعار انتهاء التركيز. مفاتيح سؤال اليوم ومراجعة
 * الأخطاء وتذكير المذاكرة وبطاقة العدّاد هي مفاتيح أقسامها
 * أعلاه نفسها — البوابة تقرؤها ولا تُكرَّر هنا.
 */
@Composable
internal fun NotificationRafiqSection(state: NotificationSettingsState) {
    val context = LocalContext.current
    val config = state.config ?: return
    SectionHeader(
        title = "رفيق ميد برو",
        subtitle = "حدود موحدة لكل إشعارات الرفيق: 3 إشعارات منبّهة باليوم كحد أقصى، " +
            "ولا إشعارات منبّهة بالأوقات الصامتة الليلية. بطاقة العدّاد الصامتة " +
            "وإشعار انتهاء جلستك لا يُحسبان بالسقف."
    )

    ToggleCard(
        title = "إشعار انتهاء التركيز",
        description = "حين تنتهي جلسة التركيز أو الاستراحة يصلك إشعار بذلك — حتى بالأوقات " +
            "الصامتة، لأنها جلسة بدأتها بنفسك. أوقفه من هنا إن لم ترده.",
        enabled = config.focusDoneEnabled,
        onToggle = { state.onToggle(context, "focusdone", it) }
    )

    QuietHoursCard(state)
}

/** بطاقة ضبط الأوقات الصامتة الليلية (بداية ونهاية بالساعة). */
@Composable
internal fun QuietHoursCard(state: NotificationSettingsState) {
    val config = state.config ?: return
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, lineColor()),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("الأوقات الصامتة الليلية", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = brandInk())
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                "من الساعة ${notificationFmtTime(config.quietStartHour, 0)} إلى الساعة " +
                    "${notificationFmtTime(config.quietEndHour, 0)} لا تصلك إشعارات الرفيق المنبّهة " +
                    "(سؤال اليوم، مراجعة الأخطاء، تذكير المذاكرة). اجعل البداية والنهاية " +
                    "الساعة نفسها لتعطيل الصمت.",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("البداية: ${notificationFmtTime(config.quietStartHour, 0)}", fontSize = 13.sp)
                TextButton(onClick = { state.pickerTarget = "quiet_start" }) { Text("تغيير") }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("النهاية: ${notificationFmtTime(config.quietEndHour, 0)}", fontSize = 13.sp)
                TextButton(onClick = { state.pickerTarget = "quiet_end" }) { Text("تغيير") }
            }
        }
    }
}
