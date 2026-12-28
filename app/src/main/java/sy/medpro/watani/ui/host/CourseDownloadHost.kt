package sy.medpro.watani.ui.host

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.CourseUpdateNotice

/**
 * 1.2.109: the «وصل تحديث جديد» window with its «تمام، شفتها»
 * button is removed for good by the owner's order — it must
 * never appear in any form. Update notices are dismissed
 * silently; «حمّل الجديد» above each section remains the way
 * updates are fetched. Only the download-all result message
 * still shows.
 */
@Composable
internal fun CourseDownloadHost(
    notices: List<CourseUpdateNotice>,
    downloadAllMessage: String?,
    onDismissNotices: () -> Unit,
    onDismissMessage: () -> Unit
) {
    LaunchedEffect(notices) {
        if (notices.isNotEmpty()) onDismissNotices()
    }
    if (downloadAllMessage != null) {
        AlertDialog(
            onDismissRequest = onDismissMessage,
            title = {
                Text(sy.medpro.watani.data.tr("تحميل كل ملفات الدورات"),
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp
                )
            },
            text = { Text(sy.medpro.watani.data.tr(downloadAllMessage), fontSize = 13.5.sp) },
            confirmButton = {
                TextButton(onClick = onDismissMessage) {
                    Text(sy.medpro.watani.data.tr("تمام"), fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}
