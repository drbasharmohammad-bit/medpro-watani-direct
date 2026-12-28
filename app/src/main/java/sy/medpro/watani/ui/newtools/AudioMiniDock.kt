package sy.medpro.watani.ui.newtools

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * حالات سريرية صوتية — pinned mini-player dock (split from
 * AudioCasePlayer for file length).
 */

private val DOCK_PLAY_SIZE = 52.dp

/**
 * The pinned mini-player dock: visible under every stage on
 * phones, so the narration stays controllable while the student
 * scrolls investigations and the question
 * (audioKeepsPlayingOnScroll). Tapping the label returns to
 * the narration stage.
 */
@Composable
// One cohesive Compose layout; splitting it would scatter one visual unit.
@Suppress("LongMethod")
internal fun AudioMiniDock(
    theme: NewToolTheme,
    controller: AudioPlayerController?,
    statusText: String,
    onOpenNarration: () -> Unit,
    title: String = "سرد الحالة"
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(12.dp, RoundedCornerShape(22.dp), clip = false)
            .clip(RoundedCornerShape(22.dp))
            .background(theme.paper)
            .border(1.dp, theme.gold.copy(alpha = 0.6f), RoundedCornerShape(22.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(DOCK_PLAY_SIZE)
                    .clip(CircleShape)
                    .background(if (controller != null) theme.accent else theme.outline)
                    .clickable(enabled = controller != null) { controller?.togglePlay() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (controller?.playing == true) {
                        Icons.Default.Pause
                    } else {
                        Icons.Default.PlayArrow
                    },
                    contentDescription = if (controller?.playing == true) {
                        "إيقاف"
                    } else {
                        "تشغيل"
                    },
                    tint = Color.White,
                    modifier = Modifier.size(30.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable { onOpenNarration() }
                    .padding(vertical = 4.dp)
            ) {
                Text(text = sy.medpro.watani.data.tr(title),
                    color = theme.paperText,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
                Spacer(modifier = Modifier.height(5.dp))
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    LinearProgressIndicator(
                        progress = { controller?.progress ?: 0f },
                        modifier = Modifier.fillMaxWidth().height(5.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = theme.gold,
                        trackColor = theme.surfaceVariant
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(text = sy.medpro.watani.data.tr(statusText),
                    color = theme.mutedOnDark,
                    fontSize = 12.sp
                )
            }
            if (controller != null) {
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = speedLabel(controller.speed),
                    color = theme.accent,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
            }
        }
    }
}
