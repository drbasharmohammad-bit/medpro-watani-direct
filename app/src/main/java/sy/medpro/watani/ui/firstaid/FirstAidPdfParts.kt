package sy.medpro.watani.ui.firstaid

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.FirstAidBookletDto
import sy.medpro.watani.data.FirstAidIndexDto
import sy.medpro.watani.data.WataniRepository
import sy.medpro.watani.ui.library.PdfViewerArgs
import sy.medpro.watani.ui.library.PdfViewerScreen
import sy.medpro.watani.ui.theme.NotoKufiFontFamily
import sy.medpro.watani.ui.theme.NotoSansArabicFontFamily
import java.io.File

/** The bundled state of the PDF destination (batch 5.4 §3.1(P)). */
internal data class FaPdfState(
    val file: File,
    val title: String,
    val booklets: List<FirstAidBookletDto>
)

/** The callbacks of the PDF destination (batch 5.4). */
internal data class FaPdfCallbacks(
    val onBack: () -> Unit,
    val onOpenRecent: (File, String) -> Unit
)

/** The booklet gate outcome (batch 5.4): null when [file] opens
 * cleanly; otherwise the real failure reason after the single
 * delete + re-download retry, exactly as the host computed it. */
internal suspend fun faPdfGateOutcome(
    file: File,
    booklets: List<FirstAidBookletDto>,
    repo: WataniRepository
): String? {
    val firstError = validateFaPdfFile(file)
    if (firstError == null) return null
    val booklet = booklets.firstOrNull { b ->
        !b.file.isNullOrBlank() &&
            repo.getFirstAidBookletFile("firstaid/${b.file}") == file
    }
    var secondError: String? = firstError
    if (booklet?.file != null) {
        try { file.delete() } catch (_: Exception) {}
        val dl = repo.downloadFirstAidBooklet(
            "firstaid/${booklet.file}",
            booklet.size ?: 0L
        )
        secondError = dl.fold(
            onSuccess = { validateFaPdfFile(file) },
            onFailure = { e ->
                "${e.javaClass.simpleName}: ${e.message ?: "فشل إعادة تحميل الكتيّب"}"
            }
        )
    } else {
        try { file.delete() } catch (_: Exception) {}
    }
    return secondError
}

/** The PDF destination of the section host (booklet integrity gate
 * 1.2.37 + the reader), extracted from FirstAidSectionScreen in
 * batch 5.4; its gate state is local to this destination. */
@Composable
internal fun FaPdfDestination(
    state: FaPdfState,
    repo: WataniRepository,
    onReaderFullscreenChange: ((Boolean) -> Unit)?,
    callbacks: FaPdfCallbacks
) {
    var pdfGate by remember(state.file) { mutableIntStateOf(0) } // 0 checking, 1 ready, 2 failed
    var pdfGateError by remember(state.file) { mutableStateOf<String?>(null) }
    LaunchedEffect(state.file) {
        pdfGate = 0
        pdfGateError = null
        val error = faPdfGateOutcome(state.file, state.booklets, repo)
        if (error == null) {
            pdfGate = 1
        } else {
            pdfGateError = error
            pdfGate = 2
        }
    }
    when (pdfGate) {
        1 -> {
            // The PDF reader owns the whole window (never the
            // width-governed reading column). Recents from
            // inside the reader open as new Pdf destinations.
            PdfViewerScreen(
                PdfViewerArgs(
                pdfFile = state.file,
                title = state.title,
                onBack = callbacks.onBack,
                // 1.2.38 (item هـ): the First Aid host now
                // reports reader fullscreen exactly like
                // the Library host, so the app scaffold
                // hides its bars during reading here too.
                onFullscreenChange = onReaderFullscreenChange,
                onOpenRecent = { f, t -> callbacks.onOpenRecent(f, t) }
                )
            )
        }
        2 -> FaPdfFailedBox(pdfGateError, callbacks.onBack)
        else -> Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(color = faAccentText())
        }
    }
}

@Composable
internal fun FaPathCardBadge(badge: String, step: Int) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (step == 1) FaColors.MaroonMidBrush else FaColors.GoldBrush),
        contentAlignment = Alignment.Center
    ) {
        Text(
            badge, fontFamily = NotoKufiFontFamily, fontWeight = FontWeight.ExtraBold,
            fontSize = 13.5.sp, color = Color.White
        )
    }
}

@Composable
internal fun FaPathCardStats(total: Int, index: FirstAidIndexDto, done: Int) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(sy.medpro.watani.data.tr("$total وحدة · ${index.totals?.quiz ?: "—"} سؤال تدريب"),
            fontFamily = NotoSansArabicFontFamily, fontSize = 11.sp, color = faMuted()
        )
        Text(sy.medpro.watani.data.tr("أُنجز $done"),
            fontFamily = NotoSansArabicFontFamily, fontWeight = FontWeight.Bold,
            fontSize = 11.sp, color = faAccentText()
        )
    }
}

/** One integration link card, extracted verbatim from
 * FaIntegrationScreen in batch 5.4. */
@Composable
internal fun FaIntegrationLinkCard(
    link: sy.medpro.watani.data.FirstAidTopicLinkDto,
    unitTitleOf: (Int, String) -> String?,
    onOpenLinkedUnit: (Int, String) -> Unit
) {
    FaCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(horizontal = 15.dp, vertical = 11.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    link.topicAr ?: link.topicEn ?: "",
                    fontFamily = NotoSansArabicFontFamily, fontWeight = FontWeight.Bold,
                    fontSize = 13.sp, color = faAccentText(),
                    modifier = Modifier.weight(1f)
                )
                if (link.crossSystem == true) {
                    FaChip("عابر للأنظمة", faGoldTint(), faGoldText())
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                link.step1Unit?.let { id ->
                    FaUnitLinkRow(1, unitTitleOf(1, id) ?: id) { onOpenLinkedUnit(1, id) }
                }
                link.step2Unit?.let { id ->
                    FaUnitLinkRow(2, unitTitleOf(2, id) ?: id) { onOpenLinkedUnit(2, id) }
                }
            }
        }
    }
}

@Composable
internal fun FaHomeHeroProgress(totalDone: Int, totalUnits: Int) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 11.dp)
            .height(7.dp)
            .clip(RoundedCornerShape(99.dp))
            .background(Color.White.copy(alpha = 0.18f))
    ) {
        val f = if (totalUnits == 0) 0f else totalDone.toFloat() / totalUnits
        if (f > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(f)
                    .height(7.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(FaColors.GoldBrush)
            )
        }
    }
}

@Composable
internal fun FaPdfFailedBox(pdfGateError: String?, onBack: () -> Unit) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(24.dp)
        ) {
            Text(sy.medpro.watani.data.tr("تعذّر فتح الكتيّب — ${pdfGateError ?: "خطأ غير معروف"}"),
                fontFamily = NotoSansArabicFontFamily,
                fontSize = 13.5.sp, color = faHeading()
            )
            Spacer(modifier = Modifier.height(14.dp))
            Button(onClick = onBack) {
                Text(sy.medpro.watani.data.tr("رجوع"), fontFamily = NotoSansArabicFontFamily)
            }
        }
    }
}

internal fun LazyListScope.faHomeStartItems(
    stats: FaHomeStats,
    index1: FirstAidIndexDto?,
    index2: FirstAidIndexDto?,
    nav: FaHomeNavCallbacks
) {
    // Resume card (.resume): the student's own stopping point —
    // shown only when they actually started something.
    if (stats.resumeUnitId != null && stats.resumeStep != null) {
        val rStep = stats.resumeStep
        val rUnit = stats.resumeUnitId
        item {
            FaHomeStartCard(
                sub = "تابع من حيث توقفت",
                title = sy.medpro.watani.data.tr("Step $rStep — ${stats.resumeTitle ?: rUnit}"),
                onClick = { nav.onOpenUnit(rStep, rUnit, false) }
            )
        }
    }

    // Start card (1.2.38, item أ): a student with zero progress
    // gets NO resume card — this start card takes its place.
    if (stats.resumeUnitId == null && (index1 != null || index2 != null)) {
        item {
            FaHomeStartCard(
                sub = "ابدأ الكورس",
                title = sy.medpro.watani.data.tr("ابدأ من Step 1 — الأساسيات بترتيب الكتاب المقترح"),
                onClick = { nav.onOpenPath(1) }
            )
        }
    }
}
