package sy.medpro.watani.ui.library

import android.content.SharedPreferences
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.unit.dp
import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.Types
import sy.medpro.watani.ui.twoPaneForWidth

// D16-G follow-up (1.2.75, C1 file-length split): the pieces of
// PdfViewerScreen that outgrew the 800-line cap — the uid helper, the
// Moshi marking-adapter remember blocks, the display-mode state +
// page filters, and the pages-branch layout. Same package, so
// PdfViewerScreen resolves them unchanged. See PdfViewerBundles.kt.

// Catch convention (docs/CATCH_CONVENTION.md §1.1): S9 documented keep — uid failure degrades to the signed-out "" suffix for reading-progress prefs only.
@Suppress("SwallowedException", "TooGenericExceptionCaught")
internal fun getFirebaseUid(): String {
    return try {
        com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid ?: ""
    } catch (e: Exception) {
        ""
    }
}

// Crash armor (Crashlytics c3b30976, build 1.2.37): adapter creation is
// runCatching-wrapped — on ANY failure the adapter is null, marking
// persistence is disabled for this session (loads yield empty,
// saves no-op) and the book still opens normally. Each adapter is its
// own remember block so the call sites keep their names.

@Composable
internal fun rememberHighlightAdapter(): JsonAdapter<List<HighlightStrokeDto>>? {
    return remember {
        runCatching {
            sy.medpro.watani.security.NetworkFactory.moshi
                .adapter<List<HighlightStrokeDto>>(
                    Types.newParameterizedType(List::class.java, HighlightStrokeDto::class.java)
                )
        }.getOrNull()
    }
}

@Composable
internal fun rememberAnnotationAdapter(): JsonAdapter<List<PdfAnnotationDto>>? {
    return remember {
        runCatching {
            sy.medpro.watani.security.NetworkFactory.moshi
                .adapter<List<PdfAnnotationDto>>(
                    Types.newParameterizedType(List::class.java, PdfAnnotationDto::class.java)
                )
        }.getOrNull()
    }
}

@Composable
internal fun rememberTextHighlightAdapter(): JsonAdapter<List<TextHighlightDto>>? {
    return remember {
        runCatching {
            sy.medpro.watani.security.NetworkFactory.moshi
                .adapter<List<TextHighlightDto>>(
                    Types.newParameterizedType(List::class.java, TextHighlightDto::class.java)
                )
        }.getOrNull()
    }
}

@Composable
internal fun rememberNamedBookmarkAdapter(): JsonAdapter<List<NamedBookmarkDto>>? {
    return remember {
        runCatching {
            sy.medpro.watani.security.NetworkFactory.moshi
                .adapter<List<NamedBookmarkDto>>(
                    Types.newParameterizedType(List::class.java, NamedBookmarkDto::class.java)
                )
        }.getOrNull()
    }
}

@Composable
internal fun rememberRecentAdapter(): JsonAdapter<List<ReaderRecentDto>>? {
    return remember {
        runCatching {
            sy.medpro.watani.security.NetworkFactory.moshi
                .adapter<List<ReaderRecentDto>>(
                    Types.newParameterizedType(List::class.java, ReaderRecentDto::class.java)
                )
        }.getOrNull()
    }
}

@Composable
internal fun rememberBookmarkAdapter(): JsonAdapter<List<Int>>? {
    return remember {
        runCatching {
            sy.medpro.watani.security.NetworkFactory.plainMoshi
                .adapter<List<Int>>(
                    Types.newParameterizedType(List::class.java, Integer::class.java)
                )
        }.getOrNull()
    }
}

/**
 * Display-mode state (1.2.37) + page colour filters, hoisted out of
 * [PdfViewerScreen] by the 1.2.75 C1 file-length split. The mode itself
 * is a remembered state seeded from prefs (with the old boolean
 * `reader_night_mode` migration); the derived values are getters over
 * that state so they always track the current mode, and the two colour
 * matrices are remembered once. Behaviour is identical to the inline
 * block: each remembered value is created once per composition
 * lifetime, and the getters read the state only during composition.
 */
internal class ReaderDisplayState(
    val mode: MutableState<String>,
    val girlReader: Boolean,
    val nightFilter: ColorFilter,
    val warmFilter: ColorFilter,
) {
    val nightMode: Boolean get() = mode.value == "NIGHT"
    val warmMode: Boolean get() = mode.value == "WARM"

    // Girl mode (1.2.66, doctor's scope): warm-pink paper and a
    // PINK highlighter inside this mode only. The yellow highlighter
    // stays the only marker in light/dark, and the reader's own
    // WARM/NIGHT display modes keep their exact look — the pink
    // paper applies to the NORMAL display mode.
    val girlPaperMode: Boolean get() = girlReader && mode.value == "NORMAL"
    val highlightMarkColor: Color
        get() = if (girlReader) sy.medpro.watani.ui.theme.GirlPetalMid else sy.medpro.watani.ui.theme.ReaderHighlightYellow

    // Girl mode (research spec): NO tint filter over the page —
    // medical figures and tables keep their true colours; the
    // paper pink lives in the page-slot surface (#FBEBEF) only.
    val pageColorFilter: ColorFilter?
        get() = when {
            nightMode -> nightFilter
            warmMode -> warmFilter
            else -> null
        }
}

@Composable
internal fun rememberReaderDisplay(prefs: SharedPreferences, girlReader: Boolean): ReaderDisplayState {
    // Display mode (1.2.37): a READER-WIDE tri-state preference —
    // NORMAL / WARM (sepia paper) / NIGHT (inversion) — stored under
    // "reader_display_mode". Migration: the old boolean key
    // "reader_night_mode" seeds the first value (true -> NIGHT) and
    // is kept in sync on every change for downgrade safety. Filters
    // apply ONLY to the page bitmap; the chrome and every marking
    // layer stay exactly as they are in all three modes.
    val mode = remember {
        mutableStateOf(
            runCatching { prefs.getString("reader_display_mode", null) }.getOrNull()
                ?: if (prefs.getBoolean("reader_night_mode", false)) "NIGHT" else "NORMAL"
        )
    }
    @Suppress("MagicNumber") val nightFilter = remember { // D4: the 255f offsets ARE the published inversion matrix
        ColorFilter.colorMatrix(
            ColorMatrix(
                floatArrayOf(
                    -1f, 0f, 0f, 0f, 255f,
                    0f, -1f, 0f, 0f, 255f,
                    0f, 0f, -1f, 0f, 255f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )
    }
    // Warm paper: the classic sepia matrix (no inversion) — warm
    // tint on the page image only, over a warm page background.
    @Suppress("MagicNumber") val warmFilter = remember { // D4: the coefficients ARE the classic published sepia matrix
        ColorFilter.colorMatrix(
            ColorMatrix(
                floatArrayOf(
                    0.393f, 0.769f, 0.189f, 0f, 0f,
                    0.349f, 0.686f, 0.168f, 0f, 0f,
                    0.272f, 0.534f, 0.131f, 0f, 0f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )
    }
    return ReaderDisplayState(mode, girlReader, nightFilter, warmFilter)
}

/**
 * The pages branch of [PdfViewerScreen] (effects + the wide-window
 * outline layout): moved by the 1.2.75 C1 file-length split. The
 * reader state lives on the scope; the chrome calls resolve against
 * the enclosing BoxScope exactly as they did inline.
 */
@Composable
@Suppress("LongMethod", "MagicNumber")
internal fun BoxScope.PdfViewerPagesLayout(scope: PdfReaderScope) {
    // 1.2.89 داشبورد: وضع تعديل بهامش موسع فوق القارئ النظيف.
    var classicReading by remember { mutableStateOf(false) }
    with(scope) {
        // 1.2.90: مؤثر الإخلاء خارج فرع القراءة — دخول التعديل
        // لا يُتلف كاش صور الصفحات، فالخروج للقراءة وإعادة
        // الدخول فوريّان بلا إعادة رسم متكدسة (صفحة بيضاء).
        PdfEvictionEffect()
        if (!classicReading) {
            // Dashboard-first reading reports the saved start page
            // on open exactly like the classic stack's snapshotFlow
            // did — library booklet cards depend on it.
            LaunchedEffect(totalPages) {
                if (totalPages > 0) onProgress?.invoke(currentPage, totalPages)
            }
            // 1.2.90: سطح التعديل يرسم صفحته بنفسه عبر خط
            // الرسم المحدود بمهلة — لا يعتمد على كاش القراءة
            // الذي كان يُتلف عند دخول التعديل (صفحة بيضاء).
            PdfDashboardEditSurface(
                pdfFile = pdfFile,
                title = title,
                initialPage = currentPage,
                initialBitmap = bitmapCache[currentPage]
                    ?.takeIf { !it.isRecycled },
                totalPages = totalPages,
                pageAspectFor = { pg ->
                    val sizes = pageSizesPt.getOrNull(pg)
                    if (sizes != null && sizes.widthPt > 0f) {
                        sizes.heightPt.toFloat() / sizes.widthPt.toFloat()
                    } else {
                        1.414f
                    }
                },
                renderPageFast = { pg ->
                    renderStage(pg, ReaderPagePipeline.Stage.FAST)
                },
                renderPageFull = { pg ->
                    renderStage(pg, ReaderPagePipeline.Stage.FULL)
                },
                notesFor = { pg ->
                    textHighlights.filter { it.page == pg }
                        .mapNotNull { it.note?.takeIf { n -> n.isNotBlank() } }
                },
                onClose = { onBack() },
                onOpenClassic = { pg ->
                    classicReading = true
                    scrollToPage(pg)
                },
                onTextSelect = { pg, s, e ->
                    selectionStart = androidx.compose.ui.geometry.Offset(s.x, s.y)
                    selectionEnd = androidx.compose.ui.geometry.Offset(e.x, e.y)
                    selectionPage = pg
                    finishTextSelection(pg)
                },
                onTapPage = { pg, point ->
                    // Tap a word: a tiny rect around the point
                    // selects exactly that word; the selection
                    // menu then offers highlight note / FSRS.
                    selectionStart = androidx.compose.ui.geometry.Offset(
                        point.x - 0.008f, point.y - 0.004f
                    )
                    selectionEnd = androidx.compose.ui.geometry.Offset(
                        point.x + 0.008f, point.y + 0.004f
                    )
                    selectionPage = pg
                    finishTextSelection(pg)
                },
                onPageChange = { pg ->
                    prefs.edit()
                        .putInt("last_page_${pdfFile.nameWithoutExtension}", pg)
                        .apply()
                    updateRecentPage(pg)
                    onProgress?.invoke(pg, totalPages)
                },
                onPagePainted = { firstPagePainted = true },
                textHighlightRectsFor = { pg ->
                    textHighlights.filter { it.page == pg }
                        .flatMap { it.rects }
                }
            )
            PdfReaderBackupEffect()
            PdfViewerDialogs()
            return@with
        }
        PdfPageTurnEffects()
        PdfSearchEffects()
        PdfHiResEffects()
        PdfLinksEffect()
        PdfReadingSessionEffect()
        PdfReaderBackupEffect()
        // (1.2.75, tablet 12) On a wide window the outline is a
        // permanent 300dp side panel instead of the popup
        // dialog: the reader keeps its page column and the
        // outline stays open beside it. Everywhere else the
        // layout is exactly the single-column reader as before.
        // (P2-3) In reflow mode the page stack is replaced by
        // the flowing-text view of the current page.
        if (twoPaneForWidth(300.dp) && showOutline) {
            Row(Modifier.fillMaxSize()) {
                PdfOutlineSidePanel(
                    scope,
                    Modifier.width(300.dp).fillMaxHeight()
                )
                Box(Modifier.weight(1f)) {
                    if (reflowMode) PdfReflowView()
                    else PdfPagesViewport()
                    PdfViewerChrome(scope)
                    PdfViewerDialogs()
                }
            }
        } else {
            if (reflowMode) PdfReflowView()
            else PdfPagesViewport()
            PdfViewerChrome(scope)
            PdfViewerDialogs()
        }
        // Small edge button back to the dashboard — never a
        // floating button over the page centre.
        Text(
            "داشبورد",
            Modifier.align(Alignment.BottomStart)
                .padding(start = 10.dp, bottom = 86.dp)
                .clip(RoundedCornerShape(50))
                .background(sy.medpro.watani.ui.theme.MaroonPrimary)
                .clickable { classicReading = false }
                .padding(horizontal = 20.dp, vertical = 10.dp),
            color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold
        )
    }
}
