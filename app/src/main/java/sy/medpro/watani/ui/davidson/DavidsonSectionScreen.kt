package sy.medpro.watani.ui.davidson

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.DavTrack
import sy.medpro.watani.data.DavidsonAccess
import sy.medpro.watani.data.DavidsonStore
import sy.medpro.watani.ui.isMediumWidth
import sy.medpro.watani.ui.library.PdfViewerArgs
import sy.medpro.watani.ui.library.PdfViewerScreen
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.screenBackdrop

/**
 * Build 1.2.57 — the Davidson section, redesigned on the
 * doctor-approved mockups (track home with the patient's
 * journey, the deep unit player, the immersive emergency
 * mode), still phase-0 in scope: chapter 27 in two fully
 * independent language tracks, hidden behind the section
 * switch (owner-only while HIDDEN — see [DavidsonAccess]).
 * Each track renders in its own layout direction: Arabic
 * fully RTL, English LTR. The chapter booklet opens in the
 * app's unified PDF reader ([PdfViewerScreen]).
 *
 * Build 1.2.73 (private update) — the host is parameterised
 * by [DavTrack] (default: Davidson, so the Davidson entry is
 * unchanged): a single-language track (Wadih, Arabic-only)
 * opens straight onto its track map instead of the language
 * picker, and every screen below reads the track from the
 * store — the same composables render both courses.
 */
@Composable
fun DavidsonSectionScreen(
    track: DavTrack = DavTrack.DAVIDSON,
    onReaderFullscreenChange: ((Boolean) -> Unit)? = null
) {
    val context = LocalContext.current
    val store = remember(track) { DavidsonStore(context, track) }
    var stack by remember(track) { mutableStateOf(davInitialStack(track)) }
    val dest = stack.last()
    fun push(d: DavDest) { stack = stack + d }
    fun pop() { if (stack.size > 1) stack = stack.dropLast(1) }
    BackHandler(enabled = stack.size > 1) { pop() }
    val direction = if (davDestLang(dest) == DavidsonAccess.LANG_EN) {
        LayoutDirection.Ltr
    } else {
        sy.medpro.watani.data.AppLanguage.layoutDirection()
    }
    CompositionLocalProvider(LocalLayoutDirection provides direction) {
        DavDestHost(
            dest = dest,
            store = store,
            onPush = { push(it) },
            onPop = { pop() },
            onReaderFullscreenChange = onReaderFullscreenChange
        )
    }
}

/** The section's opening destination: a multi-language
 * track (Davidson) starts on the language picker; a
 * single-language track (Wadih, Arabic-only) opens straight
 * onto its track map — there is no second language to pick. */
private fun davInitialStack(track: DavTrack): List<DavDest> =
    if (track.langs.size == 1) {
        listOf(DavDest.Track(track.defaultLang))
    } else {
        listOf(DavDest.Tracks)
    }

/** The language track a destination belongs to (null for the
 * tracks home and the booklet reader). */
private fun davDestLang(dest: DavDest): String? = when (dest) {
    is DavDest.Track -> dest.lang
    is DavDest.Chapter -> dest.lang
    is DavDest.Unit -> dest.lang
    is DavDest.Layer -> dest.lang
    is DavDest.Emergency -> dest.lang
    is DavDest.Cards -> dest.lang
    is DavDest.Case -> dest.lang
    is DavDest.BigCase -> dest.lang
    is DavDest.Zubda -> dest.lang
    is DavDest.Exit -> dest.lang
    is DavDest.Cumulative -> dest.lang
    else -> null
}

@Composable
private fun DavDestHost(
    dest: DavDest,
    store: DavidsonStore,
    onPush: (DavDest) -> Unit,
    onPop: () -> Unit,
    onReaderFullscreenChange: ((Boolean) -> Unit)?
) {
    when (val d = dest) {
        DavDest.Tracks -> DavidsonTracksHome(onOpenTrack = { onPush(DavDest.Track(it)) })
        is DavDest.Track -> DavidsonTrackScreen(
            store = store,
            lang = d.lang,
            onBack = onPop,
            onNavigate = onPush,
            onOpenPdf = { file, title -> onPush(DavDest.Pdf(file, title)) }
        )
        is DavDest.Chapter -> DavidsonChapterScreen(
            model = DavChapterModel(
                store = store,
                lang = d.lang,
                strings = DavStrings(d.lang),
                onNavigate = onPush,
                onOpenPdf = { file, title -> onPush(DavDest.Pdf(file, title)) }
            ),
            chapter = d.chapter,
            onBack = onPop
        )
        is DavDest.Unit -> DavidsonUnitScreen(
            DavUnitModel(store, d.lang, d.unitId, d.startBlock, onPop, onPush)
        )
        is DavDest.Layer -> DavidsonLayerScreen(store, d.lang, d.file, d.chapter, onPop)
        is DavDest.Emergency -> DavidsonEmergencyScreen(store, d.lang, d.chapter, onPop)
        is DavDest.Cards -> DavidsonCardsScreen(store, d.lang, d.unitId, onPop)
        is DavDest.Case -> DavidsonCaseScreen(store, d.lang, d.unitId, big = false, onPop)
        is DavDest.BigCase -> DavidsonCaseScreen(store, d.lang, d.unitId, big = true, onPop)
        is DavDest.Zubda -> DavidsonZubdaScreen(store, d.lang, d.unitId, onPop)
        is DavDest.Exit -> DavidsonExitScreen(store, d.lang, d.unitId, onPop)
        is DavDest.Cumulative -> DavidsonCumulativeScreen(store, d.lang, onPop)
        is DavDest.Pdf -> PdfViewerScreen(
            PdfViewerArgs(
            pdfFile = d.file,
            title = d.title,
            onBack = onPop,
            onFullscreenChange = onReaderFullscreenChange
            )
        )
    }
}

@Composable
private fun DavidsonTracksHome(onOpenTrack: (String) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(screenBackdrop())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(sy.medpro.watani.data.tr("Davidson"), fontWeight = FontWeight.Bold, fontSize = 24.sp, color = brandInk())
        Text(sy.medpro.watani.data.tr("كورس دافيدسون التفاعلي — مساران كاملان مستقلان، إنجليزي وعربي."),
            fontSize = 14.sp,
            color = davMuted()
        )
        // Tablet 1.2.75: the two language tracks sit side by side
        // at ≥600 dp instead of two full-width stacked cards.
        if (isMediumWidth()) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(modifier = Modifier.weight(1f)) {
                    DavidsonTrackCard("Davidson — English", "The book's own English text, chapter by chapter.") {
                        onOpenTrack(DavidsonAccess.LANG_EN)
                    }
                }
                Box(modifier = Modifier.weight(1f)) {
                    DavidsonTrackCard("دافيدسون — العربية", "ترجمة محتوى الكتاب، فصلًا فصلًا.") {
                        onOpenTrack(DavidsonAccess.LANG_AR)
                    }
                }
            }
        } else {
            DavidsonTrackCard("Davidson — English", "The book's own English text, chapter by chapter.") {
                onOpenTrack(DavidsonAccess.LANG_EN)
            }
            DavidsonTrackCard("دافيدسون — العربية", "ترجمة محتوى الكتاب، فصلًا فصلًا.") {
                onOpenTrack(DavidsonAccess.LANG_AR)
            }
        }
    }
}

@Composable
private fun DavidsonTrackCard(title: String, subtitle: String, onClick: () -> Unit) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth().clickable { onClick() }
    ) {
        Row(modifier = Modifier.padding(16.dp)) {
            Spacer(
                modifier = Modifier
                    .width(4.dp)
                    .height(44.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(GoldAccent)
            )
            Spacer(Modifier.width(12.dp))
            Column {
                Text(sy.medpro.watani.data.tr(title), fontWeight = FontWeight.Bold, fontSize = 18.sp, color = davInk())
                Spacer(Modifier.height(4.dp))
                Text(sy.medpro.watani.data.tr(subtitle), fontSize = 14.sp, color = davMuted())
            }
        }
    }
}
