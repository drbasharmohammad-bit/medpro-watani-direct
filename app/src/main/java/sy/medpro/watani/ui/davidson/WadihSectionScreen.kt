package sy.medpro.watani.ui.davidson

import androidx.compose.runtime.Composable
import sy.medpro.watani.data.DavTrack

/**
 * Build 1.2.73 (private update) — the Wadih entry point:
 * «الواضح في طب الأطفال» as a Davidson-style track. This is
 * a THIN wrapper only: the whole course (track map, chapter
 * homes, unit player, exit tests, flashcards, cases, zubda)
 * renders through the shared Davidson screens hosted by
 * [DavidsonSectionScreen], with the Wadih track config
 * ([DavTrack.WADIH]) supplying the content base, the
 * separate cache/progress stores and the track's shape
 * (Arabic-only, no layers, no booklets, no cumulative test,
 * no image gallery — figures appear only inside their
 * units). The Wadih `related` fields are all empty, so no
 * question links are invented.
 */
@Composable
fun WadihSectionScreen(onReaderFullscreenChange: ((Boolean) -> Unit)? = null) {
    DavidsonSectionScreen(
        track = DavTrack.WADIH,
        onReaderFullscreenChange = onReaderFullscreenChange
    )
}
