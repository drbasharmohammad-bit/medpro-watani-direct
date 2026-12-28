package sy.medpro.watani.ui.library

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Error
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.HighlightSelection
import sy.medpro.watani.data.WordBox
import sy.medpro.watani.ui.theme.MaroonPrimary
import kotlin.math.abs

// D16-G: the text-markings layer moved verbatim from
// PdfViewerScreen (Wave 5 / D-16); see PdfViewerBundles.kt.

/**
 * The draw colour of one highlight colour key (1.2.75, P0-4):
 * yellow = important, green = memorize, blue = exam question,
 * pink = note. A null/unknown key draws as [fallback] — the
 * girl-mode pink in girl mode, the historic yellow otherwise —
 * so highlights stored before colours existed keep their exact
 * old look.
 */
/** The four highlight colours (green = memorize, blue = exam
 * question, pink = note, yellow = important); blue is also the
 * clickable-link underline below, so it is shared. */
@Suppress("MagicNumber") // the literal IS the design token this colour names
private val HIGHLIGHT_GREEN: Color = Color(0xFF4CAF50)
@Suppress("MagicNumber") // the literal IS the design token this colour names
private val HIGHLIGHT_BLUE: Color = Color(0xFF2196F3)
@Suppress("MagicNumber") // the literal IS the design token this colour names
private val HIGHLIGHT_PINK: Color = Color(0xFFE91E63)
@Suppress("MagicNumber") // the literal IS the design token this colour names
private val HIGHLIGHT_YELLOW: Color = Color(0xFFFFEB3B)

internal fun highlightColorFor(key: String?, fallback: Color): Color = when (key) {
    HighlightColor.GREEN -> HIGHLIGHT_GREEN
    HighlightColor.BLUE -> HIGHLIGHT_BLUE
    HighlightColor.PINK -> HIGHLIGHT_PINK
    HighlightColor.YELLOW -> HIGHLIGHT_YELLOW
    else -> fallback
}

@Composable
internal fun PdfReaderScope.PdfPagePreparingState(page: Int, bitmap: Bitmap?): Boolean {
    // The labelled preparing state is gated behind
    // the pipeline grace (1.2.50): a downloaded
    // book's fast paint lands far inside it, so the
    // label is effectively never seen for local
    // files; before the grace the slot is just the
    // paper colour.
    var showPreparing by remember(page) { mutableStateOf(false) }
    LaunchedEffect(page, bitmap == null, failedPages[page]) {
        showPreparing = false
        if (bitmap == null && failedPages[page] != true) {
            kotlinx.coroutines.delay(
                ReaderPagePipeline.PREPARING_LABEL_DELAY_MS
            )
            showPreparing = true
        }
    }
    return showPreparing
}

@Composable
// The markings are one Canvas draw pass (1.2.38/1.2.75): saved
// highlights, search hits, link underlines and the live
// selection share one fitted-page transform and one local
// draw helper, so the function stays a single pass rather
// than threading the same geometry through four helpers.
@Suppress("LongMethod", "CyclomaticComplexMethod")
internal fun PdfReaderScope.PdfPageMarkings(page: Int, bitmap: Bitmap) {
    // Highlighter layer: strokes drawn over the page,
    // inside the same zoom/pan transform as the image.
    Canvas(Modifier.fillMaxSize()) {
        val fit = minOf(size.width / bitmap.width, size.height / bitmap.height)
        val fittedW = bitmap.width * fit
        val fittedH = bitmap.height * fit
        val offX = (size.width - fittedW) / 2f
        val offY = (size.height - fittedH) / 2f
        // Text-layer markings (1.2.37), drawn in
        // this same fitted-page transform (offX/
        // offY/fittedW/fittedH): saved text
        // highlights first, then this page's
        // search hits (the current hit stronger
        // + outlined), then the live selection
        // rect. Since 1.2.38 these are the ONLY
        // markings drawn — the freehand layer
        // that used to sit above them is deleted.
        fun drawWordRect(w: WordBox, color: Color, alpha: Float, outline: Boolean = false) {
            val left = offX + w.x0 * fittedW
            val top = offY + w.y0 * fittedH
            val rectSize = Size((w.x1 - w.x0) * fittedW, (w.y1 - w.y0) * fittedH)
            drawRect(color = color, topLeft = Offset(left, top), size = rectSize, alpha = alpha)
            if (outline) {
                drawRect(
                    color = color, topLeft = Offset(left, top), size = rectSize,
                    style = Stroke(width = 2f)
                )
            }
        }
        textHighlights.filter { it.page == page }.forEach { th ->
            val color = highlightColorFor(th.color, highlightMarkColor)
            th.rects.forEach { r -> drawWordRect(r, color, HIGHLIGHT_FILL_ALPHA) }
        }
        if (searchHits.isNotEmpty()) {
            val pageWords = textIndex?.pages?.firstOrNull { it.page == page }?.words.orEmpty()
            searchHits.withIndex()
                .filter { it.value.page == page || it.value.endPage == page }
                .forEach { (hitIdx, hit) ->
                    val isCurrentHit = hitIdx == currentHitIndex
                    // (1.2.75, P1-6) A cross-page hit draws its head
                    // words on the head page and its tail words
                    // (0..endWord) on the tail page.
                    val range = when (page) {
                        hit.page -> hit.wordStart..hit.wordEnd
                        hit.endPage -> 0..hit.endWord
                        else -> IntRange.EMPTY
                    }
                    for (wi in range) {
                        pageWords.getOrNull(wi)?.let { w ->
                            if (isCurrentHit) {
                                drawWordRect(w, sy.medpro.watani.ui.theme.ReaderSearchOrange, SEARCH_HIT_ALPHA, outline = true)
                            } else {
                                drawWordRect(w, highlightMarkColor, HIGHLIGHT_DIM_ALPHA)
                            }
                        }
                    }
                }
        }
        // (1.2.75, P2-6) Clickable links: a thin blue underline at
        // the bottom of each link rect — visible enough to find,
        // quiet enough not to fight the page.
        pdfLinks.filter { it.page == page }.forEach { link ->
            val left = offX + link.x0 * fittedW
            val top = offY + link.y1 * fittedH - 2f
            drawRect(
                color = HIGHLIGHT_BLUE,
                topLeft = Offset(left, top),
                size = Size((link.x1 - link.x0) * fittedW, 2f),
                alpha = 0.65f
            )
        }
        if (page == selectionPage) {
            val s = selectionStart
            val e = selectionEnd
            if (s != null && e != null) {
                val left = offX + minOf(s.x, e.x) * fittedW
                val top = offY + minOf(s.y, e.y) * fittedH
                val rectSize = Size(abs(e.x - s.x) * fittedW, abs(e.y - s.y) * fittedH)
                // (1.2.75, P0-4) The live drag paints in the
                // colour the student picked for the next highlight.
                val liveColor = highlightColorFor(pendingHighlightColor, highlightMarkColor)
                drawRect(
                    color = liveColor, topLeft = Offset(left, top),
                    size = rectSize, alpha = 0.30f
                )
                drawRect(
                    color = sy.medpro.watani.ui.theme.ReaderSearchOrange, topLeft = Offset(left, top),
                    size = rectSize, style = Stroke(width = 2f)
                )
            }
        }
    }
}

// 1.2.47: an unrendered page looks like a PAGE
// (the display mode's paper color), never a
// black void; while rendering it carries a
// labelled spinner, and a failed render is an
// explicit error with a retry — no silent
// black screen and no endless spinner (the
// professional-cache rule: every loading state
// resolves to content or an error).
@Composable
internal fun PdfReaderScope.PdfPagePlaceholder(page: Int, showPreparing: Boolean) {
    Box(
    Modifier.fillMaxSize().background(
        when {
            nightMode -> Color.Black
            warmMode -> sy.medpro.watani.ui.theme.ReaderWarmPaper
            girlPaperMode -> sy.medpro.watani.ui.theme.GirlPaper
            else -> Color.White
        }
    ),
    contentAlignment = Alignment.Center
) {
    if (failedPages[page] == true) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                Icons.Default.Error, null, Modifier.size(40.dp),
                tint = MaterialTheme.colorScheme.error
            )
            Spacer(Modifier.height(10.dp))
            Text(sy.medpro.watani.data.tr("تعذّرت قراءة هذه الصفحة"),
                color = if (nightMode) Color.White else Color.Black,
                fontSize = 13.5.sp
            )
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = {
                    failedPages.remove(page)
                    pageRenderAttempts[page] =
                        (pageRenderAttempts[page] ?: 0) + 1
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaroonPrimary
                )
            ) {
                Text(sy.medpro.watani.data.tr("إعادة المحاولة"))
            }
        }
    } else if (showPreparing) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(
                modifier = Modifier.size(36.dp),
                color = MaterialTheme.colorScheme.primary,
                strokeWidth = 3.dp
            )
            Spacer(Modifier.height(10.dp))
            Text(sy.medpro.watani.data.tr("جارٍ تجهيز الصفحة…"),
                color = if (nightMode) Color.White else Color.Black,
                fontSize = 12.5.sp
            )
        }
    }
}
}

internal fun PdfReaderScope.finishTextSelection(page: Int) {
val s = selectionStart
val e = selectionEnd
selectionStart = null
selectionEnd = null
selectionPage = -1
if (s != null && e != null) {
    val left = minOf(s.x, e.x)
    val right = maxOf(s.x, e.x)
    val top = minOf(s.y, e.y)
    val bottom = maxOf(s.y, e.y)
    val pageWords = textIndex
        ?.pages?.firstOrNull { it.page == page }
        ?.words.orEmpty()
    // Tolerant matching
    // (1.2.50 —
    // HighlightSelection):
    // a graze at a word's
    // edge counts, where
    // the old strict
    // overlap silently
    // selected nothing.
    val matched = HighlightSelection.selectWords(
        pageWords,
        HighlightSelection.SelectionRect(
            left, top, right, bottom
        )
    )
    if (matched.isNotEmpty()) {
        selectionMissed = false
        val created = TextHighlightDto(
            page = page,
            rects = matched,
            text = matched.joinToString(" ") { it.text },
            // (1.2.75, P0-4) The drag paints in the picked colour.
            color = HighlightColor.keyOrDefault(pendingHighlightColor)
        )
        textHighlights = textHighlights + created
        saveTextHighlights()
        // (1.2.75, P0-3) The selection action menu opens on the
        // highlight just made: copy / share / add-note / save-as-
        // card — the student acts on the selection while it is
        // still in front of him, instead of hunting for it later.
        pendingSelectionHighlight = created
        showSelectionMenu = true
    } else if (textLayerState == TextLayerState.READY) {
        selectionMissed = true
    }
}
}
