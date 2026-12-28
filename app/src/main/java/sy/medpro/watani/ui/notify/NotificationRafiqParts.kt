package sy.medpro.watani.ui.notify

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.lineColor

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
        title = sy.medpro.watani.data.tr("رفيق ميد برو"),
        subtitle = sy.medpro.watani.data.tr("حدود موحدة لكل إشعارات الرفيق: 3 إشعارات منبّهة باليوم كحد أقصى، ") +
            "ولا إشعارات منبّهة بالأوقات الصامتة الليلية. بطاقة العدّاد الصامتة " +
            "وإشعار انتهاء جلستك لا يُحسبان بالسقف."
    )

    ToggleCard(
        title = sy.medpro.watani.data.tr("إشعار انتهاء التركيز"),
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
            Text(sy.medpro.watani.data.tr("الأوقات الصامتة الليلية"), fontWeight = FontWeight.Bold, fontSize = 16.sp, color = brandInk())
            Spacer(modifier = Modifier.height(4.dp))
            Text(sy.medpro.watani.data.tr("من الساعة ${notificationFmtTime(config.quietStartHour, 0)} إلى الساعة " +
                    "${notificationFmtTime(config.quietEndHour, 0)} لا تصلك إشعارات الرفيق المنبّهة " +
                    "(سؤال اليوم، مراجعة الأخطاء، تذكير المذاكرة). اجعل البداية والنهاية " +
                    "الساعة نفسها لتعطيل الصمت."),
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(sy.medpro.watani.data.tr("البداية: ${notificationFmtTime(config.quietStartHour, 0)}"), fontSize = 13.sp)
                TextButton(onClick = { state.pickerTarget = "quiet_start" }) { Text(sy.medpro.watani.data.tr("تغيير")) }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(sy.medpro.watani.data.tr("النهاية: ${notificationFmtTime(config.quietEndHour, 0)}"), fontSize = 13.sp)
                TextButton(onClick = { state.pickerTarget = "quiet_end" }) { Text(sy.medpro.watani.data.tr("تغيير")) }
            }
        }
    }
}
