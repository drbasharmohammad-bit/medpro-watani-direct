package sy.medpro.watani.ui.library

import java.io.File

/**
 * What the video player is showing (batch 5.6 parameter bundle):
 * the video source plus its paired subtitle source. Pairing rule:
 * the subtitle belongs to THIS video only — [subtitleFile] is the
 * locally downloaded side-car, [subtitleUrl] streams alongside a
 * streamed video; when neither exists there are no subtitles.
 */
data class VideoPlayerRequest(
    val videoFile: File?,
    val title: String,
    val videoFileUrl: String? = null,
    val subtitleFile: File? = null,
    val subtitleUrl: String? = null
)

/** The playback Uri for this request (local file wins). */
internal val VideoPlayerRequest.videoUri: android.net.Uri?
    get() = when {
        videoFile != null -> android.net.Uri.fromFile(videoFile)
        !videoFileUrl.isNullOrBlank() -> android.net.Uri.parse(videoFileUrl)
        else -> null
    }

/** The subtitle Uri for this request (local side-car wins).
 * Delegates to [resolveSubtitleSource] so the offline rule has a
 * single implementation, unit-tested in OfflineVideoPlaybackTest. */
internal val VideoPlayerRequest.subtitleUri: android.net.Uri?
    get() = when (val source = resolveSubtitleSource(subtitleFile, subtitleUrl)) {
        is SubtitleSource.Local -> android.net.Uri.fromFile(source.file)
        is SubtitleSource.Remote -> android.net.Uri.parse(source.url)
        SubtitleSource.None -> null
    }
