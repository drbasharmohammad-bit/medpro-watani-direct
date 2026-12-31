package sy.medpro.watani.ui.library

import android.content.Context
import android.net.Uri
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.ui.PlayerView
import java.io.File
import sy.medpro.watani.data.EncryptedHlsDataSource
import sy.medpro.watani.data.GatewayHlsDataSource

private const val LOAD_ERROR_MIN_RETRIES = 5

/**
 * Video player with toggleable Arabic SRT subtitles (Media3 ExoPlayer).
 *
 * Pairing rule: the subtitle belongs to THIS video only. It arrives either
 * as [subtitleFile] (the locally downloaded side-car for a downloaded video)
 * or as [subtitleUrl] (streamed alongside a streamed video). A subtitle is
 * never shown for the wrong video and never invented: when neither is
 * available, playback simply has no subtitles and no toggle is shown.
 *
 * Offline: a downloaded video plays from its local file and its local SRT
 * file, with no network call during playback. The toggle only enables or
 * disables the text track; it never restarts the video.
 *
 * Hardening (build 1.2.31, doctor's device report): a playback error
 * shows a friendly Arabic sentence with «إعادة المحاولة» (re-prepare
 * from the saved position) and «رجوع» — never a raw exception text
 * on a dead black screen; buffering shows a spinner instead of
 * reading as a hang; the watch position is snapshotted (saveable,
 * per video) and resumed on return instead of restarting from
 * zero; leaving the app pauses playback and returning resumes it
 * only if it was playing; transient IO load errors get extra
 * retries before surfacing.
 */
@OptIn(UnstableApi::class, ExperimentalMaterial3Api::class)
@Composable
fun VideoPlayerScreen(
    request: VideoPlayerRequest,
    onBack: () -> Unit,
    onFullscreenChange: ((Boolean) -> Unit)? = null
) {
    val context = LocalContext.current
    val videoUri: Uri? = request.videoUri
    // Local side-car wins for downloaded videos (offline); otherwise the URL.
    val subtitleUri: Uri? = request.subtitleUri
    // Resume state (1.2.31): saveable per video; the holder is
    // seeded from these and every snapshot writes back to both.
    // 1.2.75: the seed ALSO reads the durable position (see
    // VideoResumeStore) — saveable alone survived a process
    // death but not leaving the video and coming back later.
    var savedPositionMs by rememberSaveable(videoUri) {
        mutableLongStateOf(VideoResumeStore.position(context, videoUri))
    }
    var savedPlayWhenReady by rememberSaveable(videoUri) { mutableStateOf(true) }
    val ui = remember(request) {
        VideoPlayerUiState(
            context = context,
            videoUri = videoUri,
            subtitleUri = subtitleUri,
            title = request.title
        )
    }
    ui.seedResume(savedPositionMs, savedPlayWhenReady)
    val player = VideoPlayerEngine(
        videoUri = ui.videoUri,
        subtitleUri = ui.subtitleUri,
        resume = PlayerResume(savedPositionMs, savedPlayWhenReady),
        fx = VideoPlayerFx(
            onErrorCode = { ui.playerErrorCode = it },
            onBuffering = { ui.isBuffering = it },
            onSnapshot = { pos, playWhenReady ->
                if (pos > 0L) {
                    ui.savedPositionMs = pos
                    savedPositionMs = pos
                    // 1.2.75: the durable copy, every snapshot
                    // (2 s while playing) — this is what a later
                    // re-open resumes from.
                    VideoResumeStore.recordPosition(context, videoUri, pos)
                }
                ui.savedPlayWhenReady = playWhenReady
                savedPlayWhenReady = playWhenReady
            },
            onEndedReset = {
                ui.savedPositionMs = 0L
                savedPositionMs = 0L
                // A finished video re-opens from the beginning.
                VideoResumeStore.clearPosition(context, videoUri)
            }
        )
    )

    // Toggling subtitles only flips the text track; playback continues.
    LaunchedEffect(ui.subtitlesEnabled, ui.hasSubtitles) {
        if (ui.hasSubtitles) {
            player.trackSelectionParameters = player.trackSelectionParameters
                .buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !ui.subtitlesEnabled)
                .build()
        }
    }

    // 1.2.82 (إصلاح 6): سرعة التشغيل المحفوظة — تُطبَّق على
    // المشغّل كلما تبدّلت من زر السرعة (الافتراضي 1×).
    LaunchedEffect(ui.playbackSpeed) {
        player.setPlaybackSpeed(ui.playbackSpeed)
    }

    VideoFullscreenEffects(ui, onFullscreenChange)
    // 1.2.115: رجوع النظام خارج ملء الشاشة يغلق المشغّل
    // لشاشته السابقة مثل زر الواجهة — كان يسقط لمعالج
    // المضيف فيقفز فوق الشاشة السابقة أحياناً.
    androidx.activity.compose.BackHandler(enabled = !ui.isFullscreen) { onBack() }
    VideoPlayerSurface(player = player, ui = ui, onBack = onBack)
}

/**
 * Builds the playback ExoPlayer (extracted from the composable in
 * the D-20 lint fix, Wave 1): every media3 unstable-API usage in
 * this screen lives in this ONE plain function, whose own
 * @OptIn(UnstableApi::class) lint can credit directly — the old
 * shape (usages inside the composable's `remember {}` lambda)
 * defeated lint's UnsafeOptInUsageError detector and forced the
 * 7-entry lint baseline. Behaviour is byte-for-byte the old
 * remember block: same DataSource chain, same 5-retry load-error
 * policy, same listener effects (delivered via callbacks), same
 * resume/prepare order.
 *
 * Phase-3 (§4.2 + §6): THE DataSource chain for all playback —
 *  - file:// (session playlist temps, SRT temps) is served by
 *    DefaultDataSource itself;
 *  - watani-enc:/// segments of a downloaded tree are decrypted
 *    in memory by EncryptedHlsDataSource;
 *  - http(s):// streaming (playlists, segments, subtitle URL)
 *    goes through GatewayHlsDataSource, which rebuilds every
 *    request via WorkerActivationApi.contentRequestForUrl with
 *    the activation token — no direct fetch from the public
 *    origin remains in any playback path.
 */
/** Resume point for a (re)built player: where the student left
 * this video and whether it was playing (1.2.31). */
internal data class PlayerResume(val positionMs: Long, val playWhenReady: Boolean)

/** The player listener's effects on the screen's state, grouped
 * so [buildVideoPlayer] stays a plain short signature. */
internal class PlayerCallbacks(
    val onPlayerErrorCode: (Int) -> Unit,
    val onBufferingChange: (Boolean) -> Unit,
    val onPlaybackReady: () -> Unit,
    val onPlaybackEnded: () -> Unit
)

/** The playback listener, wired to the screen state only through
 * [PlayerCallbacks] — the exact effects the inline listener had. */
private fun videoPlayerListener(callbacks: PlayerCallbacks): Player.Listener {
    return object : Player.Listener {
        override fun onPlayerError(error: PlaybackException) {
            callbacks.onPlayerErrorCode(error.errorCode)
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            callbacks.onBufferingChange(
                playbackState == Player.STATE_BUFFERING ||
                    playbackState == Player.STATE_IDLE
            )
            if (playbackState == Player.STATE_READY) {
                // A successful (re)load clears any error the
                // retry path recovered from.
                callbacks.onPlaybackReady()
            }
            if (playbackState == Player.STATE_ENDED) {
                // A finished video restarts from the top next
                // time — never "resume" into the end.
                callbacks.onPlaybackEnded()
            }
        }
    }
}

@OptIn(UnstableApi::class)
internal fun buildVideoPlayer(
    context: Context,
    videoUri: Uri?,
    subtitleUri: Uri?,
    resume: PlayerResume,
    callbacks: PlayerCallbacks
): ExoPlayer {
    val gatewayFactory = GatewayHlsDataSource.Factory(context)
    val encFactory = EncryptedHlsDataSource.Factory(context, gatewayFactory)
    val dataSourceFactory = DefaultDataSource.Factory(context, encFactory)
    val mediaSourceFactory = DefaultMediaSourceFactory(context)
        .setDataSourceFactory(dataSourceFactory)
        // 1.2.31: transient IO failures (a dropped connection
        // mid-segment on a weak network) get more load retries
        // before the player gives up and reports an error.
        .setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(LOAD_ERROR_MIN_RETRIES))
    return ExoPlayer.Builder(context).setMediaSourceFactory(mediaSourceFactory).build().apply {
        if (videoUri != null) {
            val itemBuilder = MediaItem.Builder().setUri(videoUri)
            if (subtitleUri != null) {
                itemBuilder.setSubtitleConfigurations(
                    listOf(
                        MediaItem.SubtitleConfiguration.Builder(subtitleUri)
                            .setMimeType(MimeTypes.APPLICATION_SUBRIP)
                            .setLanguage("ar")
                            .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                            .build()
                    )
                )
            }
            setMediaItem(itemBuilder.build())
            addListener(videoPlayerListener(callbacks))
            // Resume (1.2.31): return to where the student left
            // this video instead of restarting from zero.
            if (resume.positionMs > 0L) seekTo(resume.positionMs)
            prepare()
            playWhenReady = resume.playWhenReady
        }
    }
}

/** The media3 PlayerView for the AndroidView factory — same
 * D-20 extraction as [buildVideoPlayer]: the unstable-API usage
 * sits in a plain @OptIn function lint can credit. */
@OptIn(UnstableApi::class)
internal fun createPlayerView(context: Context, player: ExoPlayer): PlayerView {
    return PlayerView(context).apply {
        this.player = player
        useController = true
    }
}

/**
 * Where a playback subtitle comes from. Pure (no Android APIs) so the
 * offline rule is unit-testable on the JVM (OfflineVideoPlaybackTest):
 * a downloaded video's local SRT side-car ALWAYS wins over the remote
 * URL — a downloaded video that has its subtitles never needs the
 * network for them. A remote URL is used only when no local file
 * exists (streamed video, or a download whose best-effort SRT fetch
 * failed); a failed remote load is swallowed by media3
 * (SingleSampleMediaSource treats load errors as end-of-stream by
 * default), so it can never fail the video itself.
 */
sealed interface SubtitleSource {
    class Local(val file: File) : SubtitleSource
    class Remote(val url: String) : SubtitleSource
    object None : SubtitleSource
}

/** Pure subtitle choice for [VideoPlayerScreen]: local side-car wins
 * whenever it exists, else the remote URL, else no subtitles. */
fun resolveSubtitleSource(subtitleFile: File?, subtitleUrl: String?): SubtitleSource = when {
    subtitleFile != null && subtitleFile.exists() -> SubtitleSource.Local(subtitleFile)
    !subtitleUrl.isNullOrBlank() -> SubtitleSource.Remote(subtitleUrl)
    else -> SubtitleSource.None

}
