package sy.medpro.watani.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.SubtitlesOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import sy.medpro.watani.ui.isMediumWidth
import sy.medpro.watani.ui.theme.MaroonPrimary

/** Batch 5.6 extraction from VideoPlayerScreen.kt: the overlay
 * surfaces (controls bar, fullscreen exit, buffering, error),
 * verbatim. */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun VideoPlayerTopBar(title: String, onBack: () -> Unit) {
    TopAppBar(
        title = { Text(title, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, color = Color.White) },
        navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = Color.White) } },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaroonPrimary)
    )
}

/** The bottom controls bar's state + actions (bundle). */
internal data class VideoPlayerControls(
    val hasSubtitles: Boolean,
    val subtitlesEnabled: Boolean,
    val onToggleSubtitles: () -> Unit,
    val onFullscreen: () -> Unit,
    val onHide: () -> Unit
)

@Composable
internal fun VideoPlayerBottomBar(
    modifier: Modifier,
    controls: VideoPlayerControls
) {
    val hasSubtitles = controls.hasSubtitles
    val subtitlesEnabled = controls.subtitlesEnabled
    val onToggleSubtitles = controls.onToggleSubtitles
    val onFullscreen = controls.onFullscreen
    val onHide = controls.onHide
    Box(
        modifier
            .fillMaxWidth()
            .background(MaroonPrimary.copy(alpha = 0.9f))
            .padding(16.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (hasSubtitles) {
                TextButton(onClick = onToggleSubtitles) {
                    Icon(
                        if (subtitlesEnabled) Icons.Default.Subtitles else Icons.Default.SubtitlesOff,
                        null,
                        tint = Color.White
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (subtitlesEnabled) "إيقاف الترجمة" else "تشغيل الترجمة",
                        color = Color.White
                    )
                }
                Spacer(Modifier.width(16.dp))
            }
            TextButton(onClick = onFullscreen) {
                Text("ملء الشاشة", color = Color.White)
            }
            Spacer(Modifier.width(16.dp))
            IconButton(onClick = onHide) {
                Icon(Icons.Default.Close, null, tint = Color.White)
            }
        }
    }
}

@Composable
internal fun VideoPlayerFullscreenExit(onExit: () -> Unit) {
    Box(
        Modifier.fillMaxSize().padding(16.dp),
        contentAlignment = Alignment.TopStart
    ) {
        Button(
            onClick = onExit,
            colors = ButtonDefaults.buttonColors(containerColor = Color.Black.copy(alpha = 0.6f))
        ) {
            Text("خروج من ملء الشاشة", color = Color.White)
        }
    }
}

@Composable
internal fun VideoPlayerBufferingIndicator() {
    Box(
        Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        CircularProgressIndicator(color = Color.White)
    }
}

@Composable
internal fun VideoPlayerErrorSurface(message: String, canRetry: Boolean, onRetry: () -> Unit, onBack: () -> Unit) {
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.85f)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(24.dp)
        ) {
            Text(message, color = Color.White)
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.Center) {
                if (canRetry) {
                    Button(
                        onClick = onRetry,
                        colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary)
                    ) {
                        Text("إعادة المحاولة", color = Color.White)
                    }
                    Spacer(Modifier.width(12.dp))
                }
                OutlinedButton(onClick = onBack) {
                    Text("رجوع", color = Color.White)
                }
            }
        }
    }
}

/** The engine's effects on the screen state (bundle). */
internal data class VideoPlayerFx(
    val onErrorCode: (Int?) -> Unit,
    val onBuffering: (Boolean) -> Unit,
    val onSnapshot: (Long, Boolean) -> Unit,
    val onEndedReset: () -> Unit
)

/**
 * Builds the player and runs its position-snapshot, background
 * pause/resume and dispose effects (batch 5.6 extraction from
 * VideoPlayerScreen, verbatim). Returns the player.
 */
@androidx.compose.runtime.Composable
internal fun VideoPlayerEngine(
    videoUri: android.net.Uri?,
    subtitleUri: android.net.Uri?,
    resume: PlayerResume,
    fx: VideoPlayerFx
): androidx.media3.exoplayer.ExoPlayer {
    val context = androidx.compose.ui.platform.LocalContext.current
    val player = androidx.compose.runtime.remember(videoUri, subtitleUri) {
        buildVideoPlayer(
            context = context,
            videoUri = videoUri,
            subtitleUri = subtitleUri,
            resume = resume,
            callbacks = PlayerCallbacks(
                onPlayerErrorCode = { fx.onErrorCode(it) },
                onBufferingChange = { fx.onBuffering(it) },
                onPlaybackReady = { fx.onErrorCode(null) },
                onPlaybackEnded = { fx.onEndedReset() }
            )
        )
    }

    // Position snapshot (1.2.31): while this player lives, refresh
    // the saved position every couple of seconds so a later return
    // (or a process death the saveable state survives) resumes
    // within seconds of where playback actually stopped.
    androidx.compose.runtime.LaunchedEffect(player) {
        while (true) {
            kotlinx.coroutines.delay(POSITION_SNAPSHOT_INTERVAL_MS)
            val pos = if (player.playbackState != androidx.media3.common.Player.STATE_ENDED) {
                player.currentPosition
            } else {
                0L
            }
            fx.onSnapshot(pos, player.playWhenReady)
        }
    }

    VideoPlayerLifecycleEffect(player, fx)
    return player
}

/** Background pause/resume + dispose snapshot/release (1.2.31). */
@androidx.compose.runtime.Composable
internal fun VideoPlayerLifecycleEffect(
    player: androidx.media3.exoplayer.ExoPlayer,
    fx: VideoPlayerFx
) {
    var autoResume by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    // Background behaviour (1.2.31): leaving the app pauses the
    // video (it used to keep playing audio in the background);
    // coming back resumes only if it was playing when left.
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(lifecycleOwner, player) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            when (event) {
                androidx.lifecycle.Lifecycle.Event.ON_PAUSE -> {
                    if (player.playWhenReady) {
                        autoResume = true
                        player.playWhenReady = false
                    }
                }
                androidx.lifecycle.Lifecycle.Event.ON_RESUME -> {
                    if (autoResume) {
                        autoResume = false
                        player.playWhenReady = true
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            // Last-chance snapshot before release (1.2.31): leaving
            // the player keeps the exact stop point for the return.
            if (player.playbackState != androidx.media3.common.Player.STATE_ENDED) {
                val pos = player.currentPosition
                if (pos > 0L) fx.onSnapshot(pos, player.playWhenReady || autoResume)
            }
            player.release()
        }
    }
}


private const val POSITION_SNAPSHOT_INTERVAL_MS = 2_000L

/** The screen's UI state holder (batch 5.6): every piece of
 * player chrome state, with the fullscreen/retry actions. */
internal class VideoPlayerUiState(
    private val context: android.content.Context,
    val videoUri: android.net.Uri?,
    val subtitleUri: android.net.Uri?,
    val title: String
) {
    val hasSubtitles: Boolean = subtitleUri != null
    var showControls by androidx.compose.runtime.mutableStateOf(true)
    var subtitlesEnabled by androidx.compose.runtime.mutableStateOf(hasSubtitles)
    var playerErrorCode by androidx.compose.runtime.mutableStateOf<Int?>(null)
    var isBuffering by androidx.compose.runtime.mutableStateOf(false)
    var savedPositionMs by androidx.compose.runtime.mutableLongStateOf(0L)
    var savedPlayWhenReady by androidx.compose.runtime.mutableStateOf(true)

    /** Seeds the resume point from the screen's saveable state. */
    fun seedResume(positionMs: Long, playWhenReady: Boolean) {
        if (savedPositionMs == 0L && positionMs > 0L) {
            savedPositionMs = positionMs
            savedPlayWhenReady = playWhenReady
        }
    }
    var isFullscreen by androidx.compose.runtime.mutableStateOf(false)

    fun setSystemBarsVisible(visible: Boolean) {
        val activity = context as? android.app.Activity ?: return
        val controller = androidx.core.view.WindowInsetsControllerCompat(activity.window, activity.window.decorView)
        if (visible) {
            controller.show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        } else {
            controller.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
            controller.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    fun enterFullscreen() {
        isFullscreen = true
        setSystemBarsVisible(false)
        showControls = false
    }

    fun exitFullscreen() {
        isFullscreen = false
        setSystemBarsVisible(true)
        showControls = true
    }

    fun retry(player: androidx.media3.exoplayer.ExoPlayer) {
        playerErrorCode = null
        val resumeAt = maxOf(savedPositionMs, player.currentPosition)
        if (resumeAt > 0L) player.seekTo(resumeAt)
        player.prepare()
        player.playWhenReady = true
    }
}

/** Fullscreen chrome effects: leaving the player always restores
 * the system bars; Back exits fullscreen first. */
@androidx.compose.runtime.Composable
internal fun VideoFullscreenEffects(
    ui: VideoPlayerUiState,
    onFullscreenChange: ((Boolean) -> Unit)?
) {
    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose { ui.setSystemBarsVisible(true); onFullscreenChange?.invoke(false) }
    }
    androidx.activity.compose.BackHandler(enabled = ui.isFullscreen) {
        ui.exitFullscreen()
    }
    // True fullscreen needs the main Scaffold bars hidden too.
    androidx.compose.runtime.LaunchedEffect(ui.isFullscreen) {
        onFullscreenChange?.invoke(ui.isFullscreen)
    }
}

/** The player's rendering surface: video view + overlays.
 * Tablet 1.2.75: on medium windows (≥600 dp) and NOT fullscreen,
 * the video plays in a 16:9 band with an info panel below it
 * (title + subtitle/fullscreen actions) instead of a tall black
 * void under a small video strip. Phones and fullscreen keep the
 * full-screen surface, unchanged. A side playlist is NOT wired
 * here: the player request carries a single video (no playlist),
 * and threading the subject's list through VideoPlayerRequest +
 * its LibraryRoutes/CoursesScreens callers is a feature change,
 * not a layout tweak — see the 1.2.75 report. */
@androidx.compose.runtime.Composable
internal fun VideoPlayerSurface(
    player: androidx.media3.exoplayer.ExoPlayer,
    ui: VideoPlayerUiState,
    onBack: () -> Unit
) {
    if (isMediumWidth() && !ui.isFullscreen) {
        Column(Modifier.fillMaxSize().background(Color.Black)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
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
            // Info panel below the video: the title (visible even
            // when the overlay controls hide) plus the same
            // subtitle/fullscreen actions as text buttons.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    ui.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (ui.hasSubtitles) {
                        OutlinedButton(onClick = { ui.subtitlesEnabled = !ui.subtitlesEnabled }) {
                            Text(if (ui.subtitlesEnabled) "إيقاف الترجمة" else "تشغيل الترجمة")
                        }
                    }
                    OutlinedButton(onClick = { ui.enterFullscreen() }) {
                        Text("ملء الشاشة")
                    }
                }
            }
        }
        return
    }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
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
                    onFullscreen = { ui.enterFullscreen() },
                    onHide = { ui.showControls = false }
                )
            )
        }
        if (ui.isFullscreen) {
            VideoPlayerFullscreenExit(onExit = { ui.exitFullscreen() })
        }
        // Buffering indicator (1.2.31): loading/re-buffering is
        // shown, never mistaken for a hang.
        if (ui.isBuffering && ui.playerErrorCode == null && ui.videoUri != null) {
            VideoPlayerBufferingIndicator()
        }
        // Error surface (1.2.31): a friendly sentence, a RETRY that
        // re-prepares from the saved position, and a way back —
        // before this, an error was a dead text on a black screen
        // (and with the controls hidden, not even a visible exit).
        val errorCode = ui.playerErrorCode
        if (errorCode != null || ui.videoUri == null) {
            VideoPlayerErrorSurface(
                message = if (ui.videoUri == null) "تعذّر العثور على ملف الفيديو."
                else sy.medpro.watani.data.playbackErrorMessage(errorCode ?: 0),
                canRetry = ui.videoUri != null,
                onRetry = { ui.retry(player) },
                onBack = onBack
            )
        }
    }
}
