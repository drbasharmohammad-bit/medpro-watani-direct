package sy.medpro.watani.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.MaroonPrimary

// D16-G follow-up (1.2.75, C1 file-length split): the text-highlight
// panel + colour picker moved verbatim from PdfViewerPanels (which
// grew past the 800-line cap); same package, so every caller
// (PdfViewerChrome) resolves them unchanged. See PdfViewerBundles.kt.

@Composable
internal fun BoxScope.PdfHighlightPanel(scope: PdfReaderScope) {
    // Text-highlight panel (1.2.38): a slim overlay row
    // under the top bar — the hint, the saved-highlights
    // list entry, undo, and the mode's ONE exit («إنهاء ✓»
    // → exitTextHighlightMode()).
    // (1.2.75, tablet 20) On a wide window (≥840dp) the panel
    // is a small SIDE panel at the screen's edge instead of the
    // floating top bar — it never covers the page it annotates.
    // (1.2.75, P0-4) Both shapes carry the colour picker: four
    // dots; the next drag paints in the chosen colour.
    if (scope.textHighlightMode) {
        val hint = scope.highlightHint()
        if (scope.isExpanded) {
            PdfHighlightSidePanel(scope, hint)
        } else {
            PdfHighlightTopRow(scope, hint)
        }
    }
}

/** The hint the highlight panel narrates (1.2.50): the text
 * layer's state — still extracting, no text layer in this
 * book, a selection that just missed, or the normal hint.
 * Split out of [PdfHighlightPanel] (1.2.75 detekt cure) so
 * the panel itself stays shallow. */
internal fun PdfReaderScope.highlightHint(): String = when (textLayerState) {
    TextLayerState.LOADING ->
        "جارٍ تجهيز نص الكتاب… لحظات ويصير التظليل جاهزًا"
    TextLayerState.UNAVAILABLE ->
        "هذا الكتاب بلا طبقة نصية — التظليل غير متاح له"
    TextLayerState.READY ->
        if (selectionMissed) {
            "اسحب فوق كلمات النص مباشرة حتى يثبت التظليل"
        } else {
            "اسحب فوق النص لتظليله — ولمس مظللة يحذفها"
        }
}

/** The highlight panel's wide-window shape (1.2.75, tablet 20):
 * a small side panel at the screen's edge instead of the
 * floating top bar — it never covers the page it annotates. */
@Composable
internal fun BoxScope.PdfHighlightSidePanel(scope: PdfReaderScope, hint: String) {
    with(scope) {
        Column(
            Modifier
                .width(216.dp)
                .align(Alignment.CenterEnd)
                .padding(end = 8.dp)
                .background(MaroonPrimary.copy(alpha = 0.95f), RoundedCornerShape(14.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(hint, color = Color.White, fontSize = 12.sp)
            PdfHighlightColorPicker()
            TextButton(onClick = { showTextHighlights = true }) {
                Text(sy.medpro.watani.data.tr("المظللات (${textHighlights.size})"), color = Color.White, fontSize = 12.sp)
            }
            TextButton(onClick = { undoLastTextHighlight() }) {
                Text(sy.medpro.watani.data.tr("تراجع"),
                    color = Color.White.copy(
                        alpha = if (textHighlights.any { it.page == currentPage }) 1f else 0.4f
                    ),
                    fontSize = 12.sp
                )
            }
            TextButton(onClick = { exitTextHighlightMode() }) {
                Text(sy.medpro.watani.data.tr("إنهاء ✓"), color = GoldAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** The highlight panel's narrow shape: a slim overlay row
 * under the top bar — the hint, the saved-highlights list
 * entry, undo, and the mode's ONE exit. */
@Composable
internal fun BoxScope.PdfHighlightTopRow(scope: PdfReaderScope, hint: String) {
    with(scope) {
        Row(
            Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(top = 48.dp)
                .background(MaroonPrimary.copy(alpha = 0.92f))
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    // The panel narrates the text layer's
                    // state (1.2.50): still extracting, no
                    // text layer in this book, a selection
                    // that just missed, or the normal hint.
                    hint,
                    color = Color.White, fontSize = 12.sp
                )
                PdfHighlightColorPicker()
            }
            TextButton(onClick = { showTextHighlights = true }) {
                Text(sy.medpro.watani.data.tr("المظللات (${textHighlights.size})"), color = Color.White, fontSize = 12.sp)
            }
            TextButton(onClick = { undoLastTextHighlight() }) {
                Text(sy.medpro.watani.data.tr("تراجع"),
                    color = Color.White.copy(
                        alpha = if (textHighlights.any { it.page == currentPage }) 1f else 0.4f
                    ),
                    fontSize = 12.sp
                )
            }
            TextButton(onClick = { exitTextHighlightMode() }) {
                Text(sy.medpro.watani.data.tr("إنهاء ✓"), color = GoldAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/**
 * The four-colour picker (1.2.75, P0-4): a dot per colour with its
 * Arabic label; the selected dot carries a white ring. Sets the
 * colour the next drag paints with — existing highlights keep
 * theirs.
 */
@Composable
internal fun PdfReaderScope.PdfHighlightColorPicker() {
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for ((key, label) in HighlightColor.ALL) {
            val selected = pendingHighlightColor == key
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier
                        .size(24.dp)
                        .background(
                            highlightColorFor(key, Color.Yellow),
                            androidx.compose.foundation.shape.CircleShape
                        )
                        // The selected dot carries a white ring.
                        .then(
                            if (selected) Modifier.border(
                                2.dp, Color.White,
                                androidx.compose.foundation.shape.CircleShape
                            ) else Modifier
                        )
                        .clickable { pendingHighlightColor = key },
                    contentAlignment = Alignment.Center
                ) {
                    if (selected) {
                        Text(sy.medpro.watani.data.tr("✓"), color = Color.Black, fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Text(sy.medpro.watani.data.tr(label), color = Color.White, fontSize = 9.sp)
            }
        }
    }
}
