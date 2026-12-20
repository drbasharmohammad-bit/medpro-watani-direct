package sy.medpro.watani.ui.home

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.library.LibCard
import sy.medpro.watani.ui.library.LibColors
import sy.medpro.watani.ui.library.libAccentText
import sy.medpro.watani.ui.library.libMuted

/**
 * Auto-download of a full dawra (1.2.93, owner's order): opening
 * the dawra starts its complete-questions download by itself —
 * no manual step — with a visible animated progress bar and
 * percentage while it runs, and an explicit retry button when
 * it fails. The download itself is the existing section
 * download (gate, dedupe and progress map unchanged).
 */

private const val PROGRESS_ANIM_MS = 350

/** The live auto-download card: animated bar + percentage (or
 * the bundle phase text while explanations are prefetched). */
@Composable
@Suppress("LongMethod") // one cohesive card layout
internal fun DawraAutoDownloadCard(
    dawraName: String,
    progress: Float?,
    bundleProgressText: String?
) {
    val fraction = (progress ?: 0f).coerceIn(0f, 1f)
    val animated by animateFloatAsState(
        targetValue = fraction,
        animationSpec = tween(PROGRESS_ANIM_MS),
        label = "dawraDownloadProgress"
    )
    LibCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.CloudDownload,
                    contentDescription = null,
                    tint = libAccentText()
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    "جارٍ تنزيل أسئلة دورة $dawraName كاملة…",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = libAccentText(),
                    modifier = Modifier.weight(1f)
                )
                Text(
                    "${(fraction * PERCENT_FACTOR).toInt()}%",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = libAccentText()
                )
            }
            if (progress != null && progress > 0f) {
                LinearProgressIndicator(
                    progress = { animated },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp),
                    color = LibColors.Maroon,
                    trackColor = LibColors.Maroon.copy(alpha = 0.15f)
                )
            } else {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp),
                    color = LibColors.Maroon,
                    trackColor = LibColors.Maroon.copy(alpha = 0.15f)
                )
            }
            Text(
                bundleProgressText
                    ?: "تنزيل تلقائي عند فتح الدورة — لا حاجة لأي خطوة، " +
                    "وعند اكتماله تصبح الدورة كاملة عندك دون اتصال.",
                fontSize = 12.sp,
                color = libMuted()
            )
        }
    }
}

/** The failure card: what went wrong + an explicit retry. */
@Composable
internal fun DawraAutoDownloadFailedCard(
    dawraName: String,
    error: String?,
    onRetry: () -> Unit
) {
    LibCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                "تعذّر تنزيل أسئلة دورة $dawraName كاملة",
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.error
            )
            Text(
                error ?: "تحقق من الاتصال وحاول مجددًا.",
                fontSize = 12.sp,
                color = libMuted()
            )
            Button(
                onClick = onRetry,
                colors = ButtonDefaults.buttonColors(containerColor = LibColors.Maroon),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("إعادة تنزيل الدورة", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
        }
    }
}
