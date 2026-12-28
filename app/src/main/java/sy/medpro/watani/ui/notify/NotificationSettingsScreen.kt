@file:Suppress("MaxLineLength") // نصوص عربية طويلة

package sy.medpro.watani.ui.notify

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.ReminderSettings
import sy.medpro.watani.ui.CenteredContent
import sy.medpro.watani.ui.drawer.DrawerScreenScaffold
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.lineColor

/**
 * The one time formatter for this screen. D-LOC ruled keep: the
 * String.format call stays in THIS file with its baseline entry —
 * batch 5.6 deliberately did not move it (see
 * NotificationSettingsParts.kt for the rest of the screen).
 */
internal fun notificationFmtTime(hour: Int, minute: Int): String =
    String.format("%02d:%02d", hour, minute)

/**
 * شاشة «الإشعارات والتذكير» (بناء 1.2.23).
 *
 * تفعيل أي تنبيه لأول مرة يمرّ بإذن صريح: شرح داخل التطبيق أولًا،
 * ثم طلب إذن إشعارات النظام (POST_NOTIFICATIONS على أندرويد 13+)
 * بموافقة الطالب. بلا إذن يبقى المفتاح مطفأً ولا يُعاد الإلحاح —
 * إعادة المحاولة بيد الطالب فقط. كل تنبيه بمفتاح مستقل، والوقت
 * واحد يختاره الطالب.
 *
 * توسيع 1.2.30 (ميزات شاشة القفل): بطاقة العدّاد الدائمة، سؤال
 * اليوم الصباحي بوقته المستقل، وقت مستقل لتنبيه الأخطاء، شريط
 * التركيز الحي، والمنبّه القوي بملء الشاشة مع إرشاد إذنه — كلها
 * بنفس النمط: مفتاح مستقل معطّل افتراضيًا ونفس بوابة الإذن.
 *
 * تنظيم 1.2.31: الشاشة صارت بقسمين معنونين — «التذكير اليومي»
 * (المفتاح + وقته) ثم «الظهور على شاشة القفل» (الميزات الخمس
 * مجموعة تحت اسمها) — بعد شكوى الدكتور أنه لم يجد الميزات أصلًا.
 *
 * تنظيم 1.2.82 (إصلاح 1): ثلاثة أقسام — «التذكير اليومي» ثم
 * «تذكيرات مجدولة» (تنبيه الأخطاء وسؤال اليوم: إشعارات عادية
 * بأوقاتها، ليست من ميزات القفل) ثم «الظهور على شاشة القفل»
 * (المنبّه القوي وبطاقة العدّاد وشريط التركيز فقط).
 *
 * 1.2.82 (إصلاح 2): مفتاح المنبّه القوي معطّل ما دام تذكير
 * الدراسة مطفأً، مع سبب ظاهر — فهو لا يعمل بدونه أصلًا
 * (قرار ملء الشاشة يشترط الاثنين معًا).
 *
 * Batch 5.6: the toggle state machine, the permission/picker
 * dialogs and the cards live in NotificationSettingsParts.kt.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val state = remember { NotificationSettingsState() }
    LaunchedEffect(Unit) {
        if (state.config == null) state.config = ReminderSettings.config(context)
    }
    val config = state.config

    NotificationPermissionLauncher(state)
    NotificationTimePickerDialog(state)

    DrawerScreenScaffold(title = sy.medpro.watani.data.tr("الإشعارات والتذكير"), onBack = onBack) { padding ->
        // Tablet 1.2.75: the toggles are capped at 720 dp and
        // centred instead of stretching across a tablet.
        CenteredContent(maxWidth = 720.dp) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            NotificationDailySection(state)
            NotificationScheduledSection(state)
            NotificationLockSection(state)
            NotificationRafiqSection(state)

            if (state.deniedNote) {
                Text(sy.medpro.watani.data.tr("إشعارات التطبيق غير مفعّلة من النظام بعد — فعّلها من إعدادات هاتفك (التطبيقات ← Med Pro ← الإشعارات) ثم أعد تشغيل المفتاح هنا."),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
        }
    }
}

/**
 * عنوان قسم صريح داخل الشاشة (بناء 1.2.31): «التذكير اليومي» ثم
 * «الظهور على شاشة القفل» — حتى يجد الطالب ميزات القفل مجموعةً
 * تحت اسمها بدل بعثرتها بين بطاقات التذكير.
 */
@Composable
internal fun SectionHeader(title: String, subtitle: String) {
    Column {
        Text(sy.medpro.watani.data.tr(title), fontWeight = FontWeight.Bold, fontSize = 18.sp, color = brandInk())
        Spacer(modifier = Modifier.height(2.dp))
        Text(sy.medpro.watani.data.tr(subtitle),
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
        )
    }
}

/** بطاقة مفتاح بسيطة بنمط شاشة الإشعارات نفسه (عنوان + وصف + مفتاح). */
@Composable
internal fun ToggleCard(
    title: String,
    description: String,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, lineColor()),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(sy.medpro.watani.data.tr(title), fontWeight = FontWeight.Bold, fontSize = 16.sp, color = brandInk())
            Spacer(modifier = Modifier.height(4.dp))
            Text(sy.medpro.watani.data.tr(description),
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(sy.medpro.watani.data.tr(if (enabled) "مفعّل" else "معطّل"), fontSize = 14.sp)
                Switch(
                    checked = enabled,
                    onCheckedChange = onToggle,
                    colors = SwitchDefaults.colors(checkedThumbColor = MaterialTheme.colorScheme.primary)
                )
            }
        }
    }
}
