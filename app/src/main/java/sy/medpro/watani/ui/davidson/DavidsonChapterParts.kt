package sy.medpro.watani.ui.davidson

// Chapter-home pieces, split out of DavidsonChapterHome.kt
// (1.2.75): the hero, the units column and the unit chip live here
// so the chapter file stays under detekt's TooManyFunctions cap.
// Same package, same behaviour - only the file changed.

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The chapter hero: progress, continue/resume and the booklet
 * chip — the same hero tops the chapter on expanded and narrow
 * windows. */
@Composable
internal fun DavChapterHero(
    model: DavChapterModel,
    state: DavChapterState,
    resumeDest: DavDest?,
    stop: String
) {
    val strings = model.strings
    val store = model.store
    val lang = model.lang
    val scope = rememberCoroutineScope()
    DavHero(
        strings = strings,
        state = state,
        stopLabel = if (resumeDest != null) davStopLabel(stop) else null,
        // 1.2.73: a track without booklets (Wadih) shows
        // no booklet chip — there is no booklet to open.
        hasBooklet = store.track.hasBooklets,
        onContinue = {
            model.onNavigate(resumeDest ?: DavDest.Unit(lang, state.continueUnitId, 0))
        },
        onBooklet = {
            val chapter = state.chapter
            if (chapter != null) {
                scope.launch {
                    val file = withContext(Dispatchers.IO) { store.loadBooklet(lang, chapter) }
                    if (file != null) model.onOpenPdf(file, strings.bookletTitle)
                }
            }
        }
    )
}

/** The units-list column of the expanded two-pane chapter: the
 * units alone, so the hero + journey + kit take the other pane. */
@Composable
internal fun DavChapterUnitsColumn(model: DavChapterModel, data: DavLoadedChapter) {
    val strings = model.strings
    val summaries = data.chapterDto.units.orEmpty()
    LazyColumn(
        modifier = Modifier.width(360.dp).fillMaxHeight(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 20.dp)
    ) {
        if (summaries.size > 1) {
            item { DavSectionHeader(strings.chapterUnitsTitle, strings.chapterUnitsSub) }
        }
        items(summaries) { summary ->
            DavUnitRow(model = model, data = data, summary = summary)
        }
    }
}

/** The unit row's status chip: done, in progress (any block read
 * or the unit exited as done), or not started. */
internal fun davUnitChip(
    strings: DavStrings,
    isDone: Boolean,
    blocksRead: Int,
    totalBlocks: Int,
    exitDone: Boolean
): String = when {
    isDone -> strings.doneChip(blocksRead, totalBlocks)
    blocksRead > 0 || exitDone -> strings.inProgress
    else -> strings.notStarted
}
