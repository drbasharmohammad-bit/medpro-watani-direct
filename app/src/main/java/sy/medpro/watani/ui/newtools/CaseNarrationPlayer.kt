package sy.medpro.watani.ui.newtools
import sy.medpro.watani.data.tr

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * Reusable case-narration player — one clean interface for any
 * case screen that gains a spoken narration: the English audio
 * cases today, the German cases («الحالات الألمانية», ~436
 * cases, shared CasePlayerScreen) next. The caller owns the
 * audio source and the transcript text; this component owns
 * the look (maroon/gold player card + waveform + speeds +
 * transcript with show/hide) in the app's own theme.
 *
 * Integration contract (German cases):
 * 1. Download/cache the case MP3 on first open and keep it
 *    offline (same rule as audioDownloadOnFirstOpen — never
 *    bulk-download hundreds of files in a sync).
 * 2. Create ONE [AudioPlayerController] per case at the case
 *    screen level, ABOVE every scroll container, and release
 *    it when leaving the case:
 *    `val controller = remember(caseId) { AudioPlayerController(context, file) }`
 *    `DisposableEffect(controller) { onDispose { controller.release() } }`
 *    `AudioPositionPoller(controller)`
 *    Putting the controller inside a LazyColumn item is the
 *    bug that stopped playback on scroll
 *    (audioKeepsPlayingOnScroll) — never do it.
 * 3. Render [CaseNarrationPlayer] with the case transcript and
 *    a title naming the language, e.g.
 *    `title = tr("سرد الحالة بالألمانية")`,
 *    `transcriptTitle = "نص الحالة (ألماني)"`.
 *    The theme comes from [appToolTheme] wherever a
 *    MaterialTheme is present, so light/dark/girl modes match.
 * 4. Optionally pin [AudioMiniDock] under the scrolling
 *    content so playback stays controllable on every stage.
 *
 * Playback speed is one shared student preference across all
 * narration players.
 */
@Composable
@Suppress("LongParameterList")
internal fun CaseNarrationPlayer(
    theme: NewToolTheme,
    controller: AudioPlayerController,
    title: String,
    transcript: String,
    transcriptTitle: String,
    showTranscript: Boolean,
    onToggleTranscript: () -> Unit,
    german: Boolean = false
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        AudioPlayerCard(theme = theme, controller = controller, title = title, german = german)
        Spacer(modifier = Modifier.height(16.dp))
        NarrationTranscriptSection(
            theme = theme,
            transcript = transcript,
            title = transcriptTitle,
            showTranscript = showTranscript,
            onToggleTranscript = onToggleTranscript,
            german = german
        )
    }
}
