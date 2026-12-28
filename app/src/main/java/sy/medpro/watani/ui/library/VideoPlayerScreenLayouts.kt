package sy.medpro.watani.ui.library

// Video-player layouts, split out of VideoPlayerScreenParts.kt
// (1.2.75): the medium-width layout + info panel live here so the
// parts file stays under detekt's TooManyFunctions cap. Same
// package, same behaviour - only the file changed.

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** The medium-width layout: the video on top (16:9) with the
 * info panel below it — the title stays visible even when the
 * overlay controls hide — instead of the fullscreen-style
 * overlay. */
@Composable
internal fun VideoPlayerMediumLayout(
    player: androidx.media3.exoplayer.ExoPlayer,
    ui: VideoPlayerUiState,
    onBack: () -> Unit
) {
    Column(Modifier.fillMaxSize().background(Color.Black)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(VIDEO_ASPECT_RATIO)
        ) {
            androidx.compose.ui.viewinterop.AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx -> createPlayerView(ctx, player) },
                update = { view -> view.player = player }
            )
            if (ui.showControls) {
                VideoPlayerTopBar(title = ui.title, onBack = onBack)
                VideoPlayerBottomBar(
                    modifier = Modifier.align(Alignment.BottomCenter),
                    controls = VideoPlayerControls(
                        hasSubtitles = ui.hasSubtitles,
                        subtitlesEnabled = ui.subtitlesEnabled,
                        onToggleSubtitles = { ui.subtitlesEnabled = !ui.subtitlesEnabled },
                        speedLabel = sy.medpro.watani.data.VideoPlaybackSpeedMath.label(ui.playbackSpeed),
                        onCycleSpeed = { ui.cycleSpeed() },
                        onFullscreen = { ui.enterFullscreen() },
                        onHide = { ui.showControls = false }
                    )
                )
            }
            if (ui.isBuffering && ui.playerErrorCode == null && ui.videoUri != null) {
                VideoPlayerBufferingIndicator()
            }
            val panelErrorCode = ui.playerErrorCode
            if (panelErrorCode != null || ui.videoUri == null) {
                VideoPlayerErrorSurface(
                    message = if (ui.videoUri == null) "تعذّر العثور على ملف الفيديو."
                    else sy.medpro.watani.data.playbackErrorMessage(panelErrorCode ?: 0),
                    canRetry = ui.videoUri != null,
                    onRetry = { ui.retry(player) },
                    onBack = onBack
                )
            }
        }
        VideoPlayerInfoPanel(ui)
    }
}

/** The info panel below the video: the title (visible even when
 * the overlay controls hide) plus the same subtitle/fullscreen
 * actions as text buttons. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun VideoPlayerInfoPanel(ui: VideoPlayerUiState) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(sy.medpro.watani.data.tr(ui.title),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        // 1.2.87: FlowRow — الترجمة/السرعة/ملء الشاشة تلتف بدل الانضغاط.
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (ui.hasSubtitles) {
                OutlinedButton(onClick = { ui.subtitlesEnabled = !ui.subtitlesEnabled }) {
                    Text(sy.medpro.watani.data.tr(if (ui.subtitlesEnabled) "إيقاف الترجمة" else "تشغيل الترجمة"), maxLines = 1)
                }
            }
            // 1.2.82 (إصلاح 6): السرعة في اللوحة أيضًا — تظهر
            // حتى حين تُخفى أشرطة التحكم فوق الفيديو.
            OutlinedButton(onClick = { ui.cycleSpeed() }) {
                Text(sy.medpro.watani.data.tr("السرعة: ${sy.medpro.watani.data.VideoPlaybackSpeedMath.label(ui.playbackSpeed)}"), maxLines = 1)
            }
            OutlinedButton(onClick = { ui.enterFullscreen() }) {
                Text(sy.medpro.watani.data.tr("ملء الشاشة"), maxLines = 1)
            }
        }
    }
}
