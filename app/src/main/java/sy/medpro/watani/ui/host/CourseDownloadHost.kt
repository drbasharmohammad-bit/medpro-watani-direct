@file:Suppress("LongMethod") // 1.2.106 download system
package sy.medpro.watani.ui.host

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.CourseUpdateNotice

/**
 * تنبيه الأسئلة الجديدة ونتيجة «تحميل الكل» (2026-12-23):
 * حوار واضح لا يمرّ صامتاً — اسم المادة وعدد الأسئلة
 * الجديدة التي وصلتها ونزلت فعلاً، وإجابات الطالب
 * وتقدمه محفوظة كما هي. يبقى حتى يغلقه الطالب بنفسه.
 */
@Composable
internal fun CourseDownloadHost(
    notices: List<CourseUpdateNotice>,
    downloadAllMessage: String?,
    onDismissNotices: () -> Unit,
    onDismissMessage: () -> Unit
) {
    if (notices.isNotEmpty()) {
        val totalAdded = notices.sumOf { it.addedCount }
        AlertDialog(
            onDismissRequest = onDismissNotices,
            title = {
                Text(
                    "وصل تحديث جديد",
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        "وصل تحديث لملفات حمّلتها سابقاً" +
                            (if (totalAdded > 0) " وفيه $totalAdded أسئلة جديدة" else "") +
                            ". اضغط «حمّل الجديد» فوق القسم أو الجامعة لينزل المتغير فقط. " +
                            "إجاباتك وتقدمك محفوظة كما هي.",
                        fontSize = 13.5.sp
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    notices.forEach { notice ->
                        Text(
                            if (notice.addedCount > 0) {
                                "• ${notice.displayName}: +${notice.addedCount} سؤالاً جديداً " +
                                    "(${notice.oldCount} ← ${notice.newCount})"
                            } else {
                                "• ${notice.displayName}: تحديث وتصحيحات"
                            },
                            fontSize = 13.5.sp,
                            modifier = Modifier.heightIn(min = 22.dp)
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = onDismissNotices) {
                    Text("تمام، شفتها", fontWeight = FontWeight.Bold)
                }
            }
        )
    } else if (downloadAllMessage != null) {
        AlertDialog(
            onDismissRequest = onDismissMessage,
            title = {
                Text(
                    "تحميل كل ملفات الدورات",
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp
                )
            },
            text = { Text(downloadAllMessage, fontSize = 13.5.sp) },
            confirmButton = {
                TextButton(onClick = onDismissMessage) {
                    Text("تمام", fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}
