package sy.medpro.watani.ui.newtools

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 1.2.83 fix — case-download status for the four tools: a real
 * progress bar while cases download («جارٍ تنزيل القضايا… X من
 * Y»), a clear completion line, and an error with retry on
 * failure. The student always sees downloading → done / failed;
 * never a silent empty list.
 */
@Composable
// The seven parameters are the download state + retry action;
// grouping them would change the single call site for no gain.
@Suppress("LongParameterList")
fun ToolDownloadStatus(
    theme: NewToolTheme,
    syncing: Boolean,
    syncError: String?,
    progressDone: Int,
    progressTotal: Int,
    downloadComplete: Boolean,
    onRetrySync: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        when {
            syncing -> {
                if (progressTotal > 0) {
                    LinearProgressIndicator(
                        progress = {
                            (progressDone.toFloat() / progressTotal.toFloat())
                                .coerceIn(0f, 1f)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        color = theme.accent,
                        trackColor = theme.outline
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = theme.accent,
                        trackColor = theme.outline
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(text = sy.medpro.watani.data.tr(if (progressTotal > 0) {
                        "جارٍ تنزيل القضايا… $progressDone من $progressTotal"
                    } else {
                        "جارٍ تنزيل القضايا…"
                    }),
                    color = theme.onDark,
                    fontSize = 13.sp
                )
            }
            syncError != null -> {
                Text(text = syncError, color = theme.danger, fontSize = 13.sp)
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = onRetrySync,
                    colors = ButtonDefaults.buttonColors(containerColor = theme.accent)
                ) {
                    Text(text = sy.medpro.watani.data.tr("إعادة المحاولة"), color = Color.White)
                }
            }
            downloadComplete -> {
                Text(text = sy.medpro.watani.data.tr("اكتمل تنزيل القضايا ✓"),
                    color = theme.good,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

/** Download status / empty state + retry, shown instead of the list when it is empty. */
@Composable
internal fun CaseListEmptyState(
    theme: NewToolTheme,
    syncing: Boolean,
    syncError: String?,
    onRetrySync: () -> Unit,
    downloadStatus: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            downloadStatus()
            if (!syncing && syncError == null) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(text = sy.medpro.watani.data.tr("لا توجد قضايا بعد"),
                    color = theme.onDark,
                    fontSize = 14.sp
                )
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = onRetrySync,
                    colors = ButtonDefaults.buttonColors(containerColor = theme.accent)
                ) {
                    Text(text = sy.medpro.watani.data.tr("إعادة المحاولة"), color = Color.White)
                }
            }
        }
    }
}

