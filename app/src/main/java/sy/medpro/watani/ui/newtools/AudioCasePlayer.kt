package sy.medpro.watani.ui.newtools

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import java.io.File
import kotlinx.coroutines.delay

/**
 * Audio-case narration player (audioCasesTool): one local MP3
 * through ExoPlayer (media3 already in the app for video — no new
 * library), with Compose controls in the tools identity:
 * play/pause, a seek bar with elapsed/total, ±10s, restart,
 * repeat, and 0.5×–1.5× speeds (the chosen speed is remembered
 * for the student). Pauses when the app leaves the foreground,
 * releases on leaving the screen, requests audio focus, and
 * surfaces a playback error with retry — never silence.
 */

private const val SPEED_HALF = 0.5f
private const val SPEED_THREE_QUARTERS = 0.75f
private const val SPEED_NORMAL = 1f
private const val SPEED_ONE_AND_QUARTER = 1.25f
private const val SPEED_ONE_AND_HALF = 1.5f
private val AUDIO_SPEEDS = listOf(
    SPEED_HALF, SPEED_THREE_QUARTERS, SPEED_NORMAL,
    SPEED_ONE_AND_QUARTER, SPEED_ONE_AND_HALF
)
private const val MS_PER_SECOND = 1000L
private const val SECONDS_PER_MINUTE = 60L
private const val PLAY_BUTTON_CORNER_PERCENT = 50
private const val SEEK_STEP_MS = 10_000L
private const val POSITION_POLL_MS = 250L
private const val SPEED_PREFS = "audio_cases"
private const val SPEED_KEY = "playback_speed"
private val PLAYER_TOUCH_TARGET = 48.dp
private val PLAY_BUTTON_SIZE = 64.dp

private fun loadSavedSpeed(context: Context): Float {
    val saved = context.getSharedPreferences(SPEED_PREFS, Context.MODE_PRIVATE)
        .getFloat(SPEED_KEY, SPEED_NORMAL)
    return AUDIO_SPEEDS.minByOrNull { kotlin.math.abs(it - saved) } ?: SPEED_NORMAL
}

private fun saveSpeed(context: Context, speed: Float) {
    context.getSharedPreferences(SPEED_PREFS, Context.MODE_PRIVATE)
        .edit().putFloat(SPEED_KEY, speed).apply()
}

private fun formatTime(ms: Long): String {
    val totalSec = (ms / MS_PER_SECOND).coerceAtLeast(0L)
    return String.format(
        java.util.Locale.ROOT, "%d:%02d",
        totalSec / SECONDS_PER_MINUTE, totalSec % SECONDS_PER_MINUTE
    )
}

private fun speedLabel(speed: Float): String = when (speed) {
    SPEED_HALF -> "0.5×"
    SPEED_THREE_QUARTERS -> "0.75×"
    SPEED_ONE_AND_QUARTER -> "1.25×"
    SPEED_ONE_AND_HALF -> "1.5×"
    else -> "1×"
}

/** Mutable player state, kept in one holder so the controls stay small. */
private class AudioPlayerState(
    val context: Context,
    val file: File
) {
    var playing by mutableStateOf(false)
    var positionMs by mutableLongStateOf(0L)
    var durationMs by mutableLongStateOf(0L)
    var speed by mutableFloatStateOf(loadSavedSpeed(context))
    var repeat by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)

    val player: ExoPlayer = ExoPlayer.Builder(context).build().apply {
        setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
                .build(),
            true
        )
        setMediaItem(MediaItem.fromUri(android.net.Uri.fromFile(file)))
        setPlaybackSpeed(speed)
        prepare()
    }

    val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            playing = isPlaying
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_READY && player.duration > 0) {
                durationMs = player.duration
            }
            if (playbackState == Player.STATE_ENDED) {
                playing = false
                positionMs = durationMs
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            playing = false
            this@AudioPlayerState.error = "تعذّر تشغيل الصوت — حاول مجدداً"
        }
    }

    fun togglePlay() {
        if (player.isPlaying) {
            player.pause()
        } else {
            if (player.playbackState == Player.STATE_ENDED) player.seekTo(0L)
            error = null
            player.play()
        }
    }

    fun seekBy(deltaMs: Long) {
        val target = (player.currentPosition + deltaMs)
            .coerceIn(0L, durationMs.coerceAtLeast(0L))
        player.seekTo(target)
        positionMs = target
    }

    fun restart() {
        player.seekTo(0L)
        positionMs = 0L
        error = null
        player.play()
    }

    fun toggleRepeat() {
        repeat = !repeat
        player.repeatMode = if (repeat) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
    }

    fun applySpeed(value: Float) {
        speed = value
        player.setPlaybackSpeed(value)
        saveSpeed(context, value)
    }

    fun retry() {
        error = null
        player.prepare()
        player.play()
    }
}

@Composable
fun AudioCasePlayer(theme: NewToolTheme, file: File) {
    val context = LocalContext.current
    val state = remember(file.absolutePath) { AudioPlayerState(context, file) }
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(state) {
        state.player.addListener(state.listener)
        onDispose {
            state.player.removeListener(state.listener)
            state.player.release()
        }
    }
    DisposableEffect(lifecycleOwner, state) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) state.player.pause()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(state, state.playing) {
        while (state.playing) {
            state.positionMs = state.player.currentPosition
            if (state.player.duration > 0) state.durationMs = state.player.duration
            delay(POSITION_POLL_MS)
        }
    }

    DarkCard(theme = theme) {
        Column(modifier = Modifier.fillMaxWidth()) {
            PlayerSeekBar(theme = theme, state = state)
            PlayerControls(theme = theme, state = state)
            Spacer(modifier = Modifier.height(8.dp))
            SpeedChips(theme = theme, state = state)
            state.error?.let { message ->
                Spacer(modifier = Modifier.height(10.dp))
                Text(text = message, color = theme.danger, fontSize = 13.sp)
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = { state.retry() },
                    colors = ButtonDefaults.buttonColors(containerColor = theme.accent)
                ) {
                    Text(text = "إعادة المحاولة", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun PlayerSeekBar(theme: NewToolTheme, state: AudioPlayerState) {
    var scrubbing by remember { mutableStateOf<Float?>(null) }
    val duration = state.durationMs.coerceAtLeast(1L)
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Slider(
                value = scrubbing ?: (state.positionMs.toFloat() / duration.toFloat())
                    .coerceIn(0f, 1f),
                onValueChange = { scrubbing = it },
                onValueChangeFinished = {
                    val fraction = scrubbing ?: 0f
                    val target = (fraction * duration.toFloat()).toLong()
                    state.player.seekTo(target)
                    state.positionMs = target
                    scrubbing = null
                },
                colors = SliderDefaults.colors(
                    thumbColor = theme.accent,
                    activeTrackColor = theme.accent,
                    inactiveTrackColor = theme.outline
                ),
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = formatTime(state.positionMs),
                    color = theme.mutedOnDark,
                    fontSize = 12.sp
                )
                Text(
                    text = formatTime(state.durationMs),
                    color = theme.mutedOnDark,
                    fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
private fun PlayerControls(theme: NewToolTheme, state: AudioPlayerState) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            PlayerIconButton(theme, Icons.Default.Replay, "إعادة من البداية") { state.restart() }
            PlayerIconButton(theme, Icons.Default.Replay10, "رجوع 10 ثوانٍ") {
                state.seekBy(-SEEK_STEP_MS)
            }
            Box(
                modifier = Modifier
                    .size(PLAY_BUTTON_SIZE)
                    .background(theme.accent, RoundedCornerShape(PLAY_BUTTON_CORNER_PERCENT))
                    .clickable { state.togglePlay() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (state.playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = if (state.playing) "إيقاف" else "تشغيل",
                    tint = Color.White,
                    modifier = Modifier.size(36.dp)
                )
            }
            PlayerIconButton(theme, Icons.Default.Forward10, "تقديم 10 ثوانٍ") {
                state.seekBy(SEEK_STEP_MS)
            }
            PlayerIconButton(
                theme = theme,
                icon = Icons.Default.Repeat,
                description = "تكرار",
                active = state.repeat
            ) { state.toggleRepeat() }
        }
    }
}

@Composable
private fun PlayerIconButton(
    theme: NewToolTheme,
    icon: ImageVector,
    description: String,
    active: Boolean = false,
    onClick: () -> Unit
) {
    IconButton(onClick = onClick, modifier = Modifier.size(PLAYER_TOUCH_TARGET)) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = if (active) theme.accent else theme.onDark,
            modifier = Modifier.size(28.dp)
        )
    }
}

@Composable
private fun SpeedChips(theme: NewToolTheme, state: AudioPlayerState) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = "السرعة", color = theme.mutedOnDark, fontSize = 12.sp)
        for (speed in AUDIO_SPEEDS) {
            val selected = speed == state.speed
            Box(
                modifier = Modifier
                    .background(
                        if (selected) theme.accent else theme.surfaceVariant,
                        RoundedCornerShape(16.dp)
                    )
                    .clickable { state.applySpeed(speed) }
                    .padding(horizontal = 12.dp, vertical = 12.dp)
            ) {
                Text(
                    text = speedLabel(speed),
                    color = if (selected) Color.White else theme.paperText,
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                )
            }
        }
    }
}
