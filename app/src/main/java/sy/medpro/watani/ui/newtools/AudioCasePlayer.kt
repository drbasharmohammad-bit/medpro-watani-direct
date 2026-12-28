// Player + controller + waveform in one file on purpose;
// waveform bar heights are a drawn silhouette, not logic.
@file:Suppress("TooManyFunctions", "MagicNumber")

package sy.medpro.watani.ui.newtools

import android.content.Context
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import java.io.File
import kotlinx.coroutines.delay
import sy.medpro.watani.ui.theme.MaroonInk

/**
 * حالات سريرية صوتية — narration player.
 *
 * audioKeepsPlayingOnScroll (owner report 2026-12-12: «الصوت
 * يتوقف لحاله عند التمرير»): the root cause was ownership, not
 * the player. The old player composable lived inside a
 * LazyColumn item, so scrolling it off screen disposed the item
 * and its DisposableEffect released ExoPlayer mid-narration.
 * The controller now lives in the case session, created once
 * per case ABOVE every scroll container and stage switch; the
 * composables below only render it. Scrolling, opening
 * investigations, answering, and moving between stages can
 * never dispose it. Playback stops only when the student
 * pauses, leaves the case for the list, or leaves the tool
 * (the session releases the player then). There is deliberately
 * no ON_PAUSE observer: backgrounding the app does not stop
 * the narration either — audio-focus loss (a call) still
 * pauses through ExoPlayer's focus handling.
 */
@Suppress("TopLevelPropertyNaming") // marker name is the rule's name
internal const val audioKeepsPlayingOnScroll = true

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
private const val SEEK_STEP_MS = 10_000L
private const val POSITION_POLL_MS = 250L
private const val SPEED_PREFS = "audio_cases"
private const val SPEED_KEY = "playback_speed"
private val PLAYER_TOUCH_TARGET = 48.dp
private val PLAY_BUTTON_SIZE = 68.dp

/** Deterministic waveform silhouette (bar heights, 0..1). */
private val WAVEFORM = listOf(
    0.35f, 0.55f, 0.8f, 0.5f, 0.95f, 0.65f, 0.4f, 0.75f,
    1f, 0.6f, 0.45f, 0.85f, 0.55f, 0.7f, 0.38f, 0.9f,
    0.62f, 0.48f, 0.78f, 0.52f, 0.98f, 0.66f, 0.42f, 0.82f,
    0.58f, 0.72f, 0.36f, 0.88f, 0.64f, 0.5f, 0.76f, 0.44f
)
private const val WAVEFORM_MAX_HEIGHT = 44f
private const val WAVEFORM_MIN_HEIGHT = 6f
private const val WAVE_PULSE_MS = 900

private fun loadSavedSpeed(context: Context): Float {
    val saved = context.getSharedPreferences(SPEED_PREFS, Context.MODE_PRIVATE)
        .getFloat(SPEED_KEY, SPEED_NORMAL)
    return AUDIO_SPEEDS.minByOrNull { kotlin.math.abs(it - saved) } ?: SPEED_NORMAL
}

private fun saveSpeed(context: Context, speed: Float) {
    context.getSharedPreferences(SPEED_PREFS, Context.MODE_PRIVATE)
        .edit().putFloat(SPEED_KEY, speed).apply()
}

internal fun formatPlayerTime(ms: Long): String {
    val totalSec = (ms / MS_PER_SECOND).coerceAtLeast(0L)
    return String.format(
        java.util.Locale.ROOT, "%d:%02d",
        totalSec / SECONDS_PER_MINUTE, totalSec % SECONDS_PER_MINUTE
    )
}

internal fun speedLabel(speed: Float): String = when (speed) {
    SPEED_HALF -> "0.5×"
    SPEED_THREE_QUARTERS -> "0.75×"
    SPEED_ONE_AND_QUARTER -> "1.25×"
    SPEED_ONE_AND_HALF -> "1.5×"
    else -> "1×"
}

/**
 * One case's ExoPlayer plus its observable state. Owned by the
 * case session (see audioKeepsPlayingOnScroll above) — never by
 * a scrollable item. [release] is called only when the student
 * leaves the case or the tool.
 */
@Suppress("TooManyFunctions")
internal class AudioPlayerController(
    private val context: Context,
    source: android.net.Uri,
    startPositionMs: Long = 0L
) {
    /** Local-file source (the usual case: downloaded narration). */
    constructor(
        context: Context,
        file: File,
        startPositionMs: Long = 0L
    ) : this(context, android.net.Uri.fromFile(file), startPositionMs)
    var playing by mutableStateOf(false)
        private set
    var positionMs by mutableLongStateOf(startPositionMs)
        private set
    var durationMs by mutableLongStateOf(0L)
        private set
    var speed by mutableFloatStateOf(loadSavedSpeed(context))
        private set
    var repeat by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    private var released = false

    val progress: Float
        get() = if (durationMs > 0) {
            (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

    private val player: ExoPlayer = ExoPlayer.Builder(context).build().apply {
        setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
                .build(),
            true
        )
        setMediaItem(MediaItem.fromUri(source))
        setPlaybackSpeed(speed)
        if (startPositionMs > 0L) seekTo(startPositionMs)
        prepare()
    }

    private val listener = object : Player.Listener {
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
            this@AudioPlayerController.error = "تعذّر تشغيل الصوت — حاول مجدداً"
        }
    }

    init {
        player.addListener(listener)
    }

    /** Poll the playhead; called from the case screen, above the scroll. */
    fun syncPosition() {
        if (released) return
        positionMs = player.currentPosition
        if (player.duration > 0) durationMs = player.duration
    }

    fun togglePlay() {
        if (released) return
        if (player.isPlaying) {
            player.pause()
        } else {
            if (player.playbackState == Player.STATE_ENDED) player.seekTo(0L)
            error = null
            player.play()
        }
    }

    fun seekBy(deltaMs: Long) {
        if (released) return
        val target = (player.currentPosition + deltaMs)
            .coerceIn(0L, durationMs.coerceAtLeast(0L))
        player.seekTo(target)
        positionMs = target
    }

    fun seekToFraction(fraction: Float) {
        if (released || durationMs <= 0L) return
        val target = (fraction.coerceIn(0f, 1f) * durationMs.toFloat()).toLong()
        player.seekTo(target)
        positionMs = target
    }

    fun restart() {
        if (released) return
        player.seekTo(0L)
        positionMs = 0L
        error = null
        player.play()
    }

    fun pauseAtStart() {
        if (released) return
        player.pause()
        player.seekTo(0L)
        positionMs = 0L
    }

    fun toggleRepeat() {
        if (released) return
        repeat = !repeat
        player.repeatMode = if (repeat) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
    }

    fun applySpeed(value: Float) {
        if (released) return
        speed = value
        player.setPlaybackSpeed(value)
        saveSpeed(context, value)
    }

    fun retry() {
        if (released) return
        error = null
        player.prepare()
        player.play()
    }

    /** Pause and remember where the student stopped (leaving the case). */
    fun pauseAndSavePosition(): Long {
        if (released) return positionMs
        player.pause()
        positionMs = player.currentPosition
        return positionMs
    }

    fun release() {
        if (released) return
        released = true
        player.removeListener(listener)
        player.release()
    }
}

/**
 * Keeps the playhead fresh while playing. Hoisted to the case
 * screen so scrolling can never cancel it
 * (audioKeepsPlayingOnScroll).
 */
@Composable
internal fun AudioPositionPoller(controller: AudioPlayerController?) {
    LaunchedEffect(controller, controller?.playing) {
        val active = controller ?: return@LaunchedEffect
        while (active.playing) {
            active.syncPosition()
            delay(POSITION_POLL_MS)
        }
    }
}

/** The full player: maroon gradient card, gold waveform, controls, speeds. */
@Composable
// One cohesive Compose layout; splitting it would scatter one visual unit.
@Suppress("LongMethod")
internal fun AudioPlayerCard(
    theme: NewToolTheme,
    controller: AudioPlayerController,
    title: String = "سرد الحالة بالإنجليزية",
    german: Boolean = false
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(10.dp, RoundedCornerShape(24.dp), clip = false)
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.linearGradient(
                    listOf(theme.accent, theme.accent.copy(alpha = 0.78f))
                )
            )
            .border(1.dp, theme.gold.copy(alpha = 0.55f), RoundedCornerShape(24.dp))
            .padding(horizontal = 20.dp, vertical = 18.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.GraphicEq,
                    contentDescription = null,
                    tint = theme.gold,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(text = sy.medpro.watani.data.tr(title),
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(text = sy.medpro.watani.data.tr(if (german) {
                            if (controller.playing) "Wird abgespielt" else "Pausiert"
                        } else if (controller.playing) "يُشغَّل الآن" else "متوقف"),
                    color = Color.White.copy(alpha = 0.75f),
                    fontSize = 12.sp
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            PlayerWaveform(theme = theme, controller = controller)
            PlayerSeekBar(theme = theme, controller = controller)
            PlayerControls(theme = theme, controller = controller, german = german)
            Spacer(modifier = Modifier.height(10.dp))
            SpeedChips(theme = theme, controller = controller)
            controller.error?.let { message ->
                Spacer(modifier = Modifier.height(12.dp))
                Text(text = sy.medpro.watani.data.tr(message), color = Color.White, fontSize = 13.sp)
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(theme.gold)
                        .clickable { controller.retry() }
                        .padding(horizontal = 18.dp, vertical = 12.dp)
                ) {
                    Text(text = sy.medpro.watani.data.tr(if (german) "Erneut versuchen" else "إعادة المحاولة"),
                        color = MaroonInk,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }
            }
        }
    }
}

/** Gold waveform that fills with progress and breathes while playing. */
@Composable
private fun PlayerWaveform(theme: NewToolTheme, controller: AudioPlayerController) {
    val transition = rememberInfiniteTransition(label = sy.medpro.watani.data.tr("wave"))
    val pulse by transition.animateFloat(
        initialValue = 0.82f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(WAVE_PULSE_MS),
            repeatMode = RepeatMode.Reverse
        ),
        label = sy.medpro.watani.data.tr("wavePulse")
    )
    val scale = if (controller.playing) pulse else 1f
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            modifier = Modifier.fillMaxWidth().height(48.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            WAVEFORM.forEachIndexed { index, level ->
                val filled = index.toFloat() / WAVEFORM.size <= controller.progress
                val height = (WAVEFORM_MIN_HEIGHT +
                    level * (WAVEFORM_MAX_HEIGHT - WAVEFORM_MIN_HEIGHT)) * scale
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .height(height.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(
                            if (filled) theme.gold else Color.White.copy(alpha = 0.35f)
                        )
                )
            }
        }
    }
}

@Composable
private fun PlayerSeekBar(theme: NewToolTheme, controller: AudioPlayerController) {
    var scrubbing by remember(controller) { mutableStateOf<Float?>(null) }
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Slider(
                value = scrubbing ?: controller.progress,
                onValueChange = { scrubbing = it },
                onValueChangeFinished = {
                    scrubbing?.let { controller.seekToFraction(it) }
                    scrubbing = null
                },
                colors = SliderDefaults.colors(
                    thumbColor = theme.gold,
                    activeTrackColor = theme.gold,
                    inactiveTrackColor = Color.White.copy(alpha = 0.35f)
                ),
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = formatPlayerTime(controller.positionMs),
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = formatPlayerTime(controller.durationMs),
                    color = Color.White.copy(alpha = 0.75f),
                    fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
private fun PlayerControls(
    theme: NewToolTheme,
    controller: AudioPlayerController,
    german: Boolean = false
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            PlayerIconButton(theme, Icons.Default.Replay, if (german) "Von vorne" else "إعادة من البداية") {
                controller.restart()
            }
            PlayerIconButton(theme, Icons.Default.Replay10, if (german) "10 Sekunden zurück" else "رجوع 10 ثوانٍ") {
                controller.seekBy(-SEEK_STEP_MS)
            }
            Box(
                modifier = Modifier
                    .size(PLAY_BUTTON_SIZE)
                    .shadow(8.dp, CircleShape, clip = false)
                    .clip(CircleShape)
                    .background(theme.gold)
                    .clickable { controller.togglePlay() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (controller.playing) {
                        Icons.Default.Pause
                    } else {
                        Icons.Default.PlayArrow
                    },
                    contentDescription = if (german) {
                            if (controller.playing) "Pause" else "Abspielen"
                        } else if (controller.playing) "إيقاف" else "تشغيل",
                    tint = MaroonInk,
                    modifier = Modifier.size(38.dp)
                )
            }
            PlayerIconButton(theme, Icons.Default.Forward10, if (german) "10 Sekunden vor" else "تقديم 10 ثوانٍ") {
                controller.seekBy(SEEK_STEP_MS)
            }
            PlayerIconButton(
                theme = theme,
                icon = Icons.Default.Repeat,
                description = if (german) "Wiederholen" else "تكرار",
                active = controller.repeat
            ) { controller.toggleRepeat() }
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
            tint = if (active) theme.gold else Color.White,
            modifier = Modifier.size(28.dp)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SpeedChips(theme: NewToolTheme, controller: AudioPlayerController) {
    // 1.2.87: FlowRow — شرائح السرعة الخمس تلتف بدل الانضغاط.
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        for (speed in AUDIO_SPEEDS) {
            val selected = speed == controller.speed
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        if (selected) theme.gold else Color.White.copy(alpha = 0.16f)
                    )
                    .clickable { controller.applySpeed(speed) }
                    .padding(horizontal = 13.dp, vertical = 10.dp)
            ) {
                Text(
                    text = speedLabel(speed),
                    maxLines = 1,
                    color = if (selected) MaroonInk else Color.White,
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                )
            }
        }
    }
}

