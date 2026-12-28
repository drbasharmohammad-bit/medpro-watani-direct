@file:Suppress("LongMethod", "LongParameterList", "MagicNumber") // 1.2.106 download system
package sy.medpro.watani.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.DownloadedSectionEntity
import sy.medpro.watani.data.DiskSpace
import sy.medpro.watani.data.ManifestFileEntry
import sy.medpro.watani.data.WorkerActivationApi
import sy.medpro.watani.data.planGroupDownloads
import sy.medpro.watani.ui.library.LibColors
import sy.medpro.watani.ui.viewmodel.GroupDownloadState

/** زر «تحميل الكل / حمّل الجديد» فوق قسم أو جامعة واحدة. */
@Composable
internal fun GroupDownloadButton(
    groupKey: String,
    label: String,
    files: Map<String, ManifestFileEntry>,
    downloadedSections: List<DownloadedSectionEntity>,
    state: GroupDownloadState?,
    onDownloadGroup: (String, String) -> Unit,
    onPauseGroup: (String) -> Unit,
    onCancelGroup: (String) -> Unit
) {
    val context = LocalContext.current.applicationContext
    val activated = WorkerActivationApi.isActivated(context)
    val plan = planGroupDownloads(files, downloadedSections, groupKey) { path ->
        activated || !WorkerActivationApi.requiresActivation(context, path)
    }
    val running = state?.running == true
    val paused = state?.paused == true
    Column(modifier = Modifier.fillMaxWidth()) {
        when {
            running -> {
                val totalBytes = state.totalBytes
                val fraction = if (totalBytes > 0) {
                    (state.doneBytes.toFloat() / totalBytes).coerceIn(0f, 0.99f)
                } else 0f
                Text(sy.medpro.watani.data.tr("جارٍ تحميل $label: ${state.doneFiles}/${state.totalFiles} ملفاً • " +
                        "${DiskSpace.formatBytes(state.doneBytes)} / ${DiskSpace.formatBytes(totalBytes)}"),
                    fontSize = 13.sp, fontWeight = FontWeight.Bold, color = LibColors.Maroon
                )
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { fraction },
                    modifier = Modifier.fillMaxWidth().height(7.dp),
                    color = LibColors.Maroon
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { onPauseGroup(groupKey) }) {
                        Icon(Icons.Default.PauseCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(sy.medpro.watani.data.tr("إيقاف مؤقت"))
                    }
                    OutlinedButton(onClick = { onCancelGroup(groupKey) }) {
                        Text(sy.medpro.watani.data.tr("إلغاء"))
                    }
                }
            }
            paused -> {
                Text(sy.medpro.watani.data.tr("التحميل موقوف مؤقتاً: ${state.doneFiles}/${state.totalFiles} ملفاً • " +
                        "${DiskSpace.formatBytes(state.doneBytes)} / ${DiskSpace.formatBytes(state.totalBytes)}"),
                    fontSize = 13.sp, fontWeight = FontWeight.Bold, color = LibColors.Maroon
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onDownloadGroup(groupKey, label) },
                        colors = ButtonDefaults.buttonColors(containerColor = LibColors.Maroon)
                    ) {
                        Icon(Icons.Default.PlayCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(sy.medpro.watani.data.tr("استئناف التحميل"), color = Color.White)
                    }
                    OutlinedButton(onClick = { onCancelGroup(groupKey) }) { Text(sy.medpro.watani.data.tr("إلغاء")) }
                }
            }
            plan.toDownload.isNotEmpty() -> {
                val isUpdate = plan.stale.isNotEmpty()
                Button(
                    onClick = { onDownloadGroup(groupKey, label) },
                    colors = ButtonDefaults.buttonColors(containerColor = LibColors.Maroon),
                    modifier = Modifier.fillMaxWidth().height(50.dp)
                ) {
                    Icon(Icons.Default.CloudDownload, contentDescription = null, tint = Color.White)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(sy.medpro.watani.data.tr(if (isUpdate) {
                            "حمّل الجديد (${plan.toDownload.size} ملفاً • ${DiskSpace.formatBytes(plan.totalBytes)})"
                        } else {
                            "تحميل الكل (${plan.toDownload.size} مادة • ${DiskSpace.formatBytes(plan.totalBytes)})"
                        }),
                        fontWeight = FontWeight.Bold, color = Color.White
                    )
                }
                if (plan.lockedSkipped > 0) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(sy.medpro.watani.data.tr("${plan.lockedSkipped} ملفاً يحتاج تفعيل الحساب."), fontSize = 12.sp)
                }
            }
            plan.lockedSkipped > 0 -> {
                OutlinedButton(onClick = { onDownloadGroup(groupKey, label) }, modifier = Modifier.fillMaxWidth()) {
                    Text(sy.medpro.watani.data.tr("يحتاج تفعيل الحساب (${plan.lockedSkipped} ملفاً)"))
                }
            }
            else -> {
                OutlinedButton(onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(sy.medpro.watani.data.tr("كل المواد محمّلة ومحدّثة"))
                }
            }
        }
        state?.message?.let { message ->
            Spacer(modifier = Modifier.height(6.dp))
            Text(sy.medpro.watani.data.tr(message), fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f))
        }
    }
}
