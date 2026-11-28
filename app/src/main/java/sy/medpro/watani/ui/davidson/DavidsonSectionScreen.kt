package sy.medpro.watani.ui.davidson

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import java.io.File
import sy.medpro.watani.data.DavidsonAccess
import sy.medpro.watani.data.DavidsonStore
import sy.medpro.watani.ui.library.PdfViewerScreen
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.RoseBackground
import sy.medpro.watani.ui.theme.RoseSurface
import sy.medpro.watani.ui.theme.TextPrimary
import sy.medpro.watani.ui.theme.TextSecondary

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
 */
sealed interface DavDest {
    data object Tracks : DavDest
    data class Track(val lang: String) : DavDest
    data class Unit(val lang: String, val unitId: String, val startBlock: Int) : DavDest
    data class Layer(val lang: String, val file: String) : DavDest
    data class Emergency(val lang: String) : DavDest
    data class Cards(val lang: String, val unitId: String) : DavDest
    data class Case(val lang: String, val unitId: String) : DavDest
    data class Exit(val lang: String, val unitId: String) : DavDest
    data class Pdf(val file: File, val title: String) : DavDest
}

@Composable
fun DavidsonSectionScreen(onReaderFullscreenChange: ((Boolean) -> Unit)? = null) {
    val context = LocalContext.current
    val store = remember { DavidsonStore(context) }
    var stack by remember { mutableStateOf<List<DavDest>>(listOf(DavDest.Tracks)) }
    val dest = stack.last()
    fun push(d: DavDest) { stack = stack + d }
    fun pop() { if (stack.size > 1) stack = stack.dropLast(1) }
    BackHandler(enabled = stack.size > 1) { pop() }

    val lang = when (dest) {
        is DavDest.Track -> dest.lang
        is DavDest.Unit -> dest.lang
        is DavDest.Layer -> dest.lang
        is DavDest.Emergency -> dest.lang
        is DavDest.Cards -> dest.lang
        is DavDest.Case -> dest.lang
        is DavDest.Exit -> dest.lang
        else -> null
    }
    val direction = if (lang == DavidsonAccess.LANG_EN) LayoutDirection.Ltr else LayoutDirection.Rtl
    CompositionLocalProvider(LocalLayoutDirection provides direction) {
        when (val d = dest) {
            DavDest.Tracks -> DavidsonTracksHome(onOpenTrack = { push(DavDest.Track(it)) })
            is DavDest.Track -> DavidsonTrackScreen(
                store = store,
                lang = d.lang,
                onBack = { pop() },
                onNavigate = { push(it) },
                onOpenPdf = { file, title -> push(DavDest.Pdf(file, title)) }
            )
            is DavDest.Unit -> DavidsonUnitScreen(
                store = store,
                lang = d.lang,
                unitId = d.unitId,
                startBlock = d.startBlock,
                onBack = { pop() },
                onNavigate = { push(it) }
            )
            is DavDest.Layer -> DavidsonLayerScreen(
                store = store,
                lang = d.lang,
                file = d.file,
                onBack = { pop() }
            )
            is DavDest.Emergency -> DavidsonEmergencyScreen(
                store = store,
                lang = d.lang,
                onBack = { pop() }
            )
            is DavDest.Cards -> DavidsonCardsScreen(
                store = store,
                lang = d.lang,
                unitId = d.unitId,
                onBack = { pop() }
            )
            is DavDest.Case -> DavidsonCaseScreen(
                store = store,
                lang = d.lang,
                unitId = d.unitId,
                onBack = { pop() }
            )
            is DavDest.Exit -> DavidsonExitScreen(
                store = store,
                lang = d.lang,
                unitId = d.unitId,
                onBack = { pop() }
            )
            is DavDest.Pdf -> PdfViewerScreen(
                pdfFile = d.file,
                title = d.title,
                onBack = { pop() },
                onFullscreenChange = onReaderFullscreenChange
            )
        }
    }
}

@Composable
private fun DavidsonTracksHome(onOpenTrack: (String) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(RoseBackground)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Davidson", fontWeight = FontWeight.Bold, fontSize = 24.sp, color = MaroonPrimary)
        Text(
            "كورس دافيدسون التفاعلي — مساران كاملان مستقلان، إنجليزي وعربي.",
            fontSize = 14.sp,
            color = TextSecondary
        )
        DavidsonTrackCard("Davidson — English", "The book's own English text, chapter by chapter.") {
            onOpenTrack(DavidsonAccess.LANG_EN)
        }
        DavidsonTrackCard("دافيدسون — العربية", "ترجمة محتوى الكتاب، فصلًا فصلًا.") {
            onOpenTrack(DavidsonAccess.LANG_AR)
        }
    }
}

@Composable
private fun DavidsonTrackCard(title: String, subtitle: String, onClick: () -> Unit) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = RoseSurface),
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
                Text(title, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = TextPrimary)
                Spacer(Modifier.height(4.dp))
                Text(subtitle, fontSize = 14.sp, color = TextSecondary)
            }
        }
    }
}
