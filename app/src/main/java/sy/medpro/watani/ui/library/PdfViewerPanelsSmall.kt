package sy.medpro.watani.ui.library

// Small reader panels, split out of PdfViewerPanels.kt (1.2.75):
// the search-hit row, fullscreen exit, viewer status and thumb
// image live here so the panels file stays under detekt's
// TooManyFunctions cap. Same package, same behaviour - only the
// file changed.

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.theme.MaroonPrimary

@Composable
internal fun PdfReaderScope.PdfSearchHitRow() {
    // Hit counter + prev/next walk (1.2.37):
    // navigation itself is the effect on
    // currentHitIndex above.
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(sy.medpro.watani.data.tr(if (searchHits.isEmpty()) "لا نتائج"
            else "${currentHitIndex + 1} من ${searchHits.size} نتيجة"),
            color = Color.White,
            fontSize = 12.sp,
            modifier = Modifier.weight(1f)
        )
        IconButton(
            onClick = {
                if (searchHits.isNotEmpty()) {
                    currentHitIndex =
                        (currentHitIndex - 1 + searchHits.size) % searchHits.size
                }
            },
            enabled = searchHits.isNotEmpty()
        ) {
            Icon(Icons.Default.KeyboardArrowUp, null, tint = Color.White)
        }
        IconButton(
            onClick = {
                if (searchHits.isNotEmpty()) {
                    currentHitIndex = (currentHitIndex + 1) % searchHits.size
                }
            },
            enabled = searchHits.isNotEmpty()
        ) {
            Icon(Icons.Default.KeyboardArrowDown, null, tint = Color.White)
        }
    }
}

@Composable
internal fun PdfReaderScope.PdfFullscreenExit() {
    if (isFullscreen) {
        Box(
            Modifier.fillMaxSize().padding(16.dp),
            contentAlignment = Alignment.TopStart
        ) {
            Button(
                onClick = {
                    isFullscreen = false
                    setSystemBarsVisible(true)
                    showBars = true
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color.Black.copy(alpha = 0.6f))
            ) {
                Text(sy.medpro.watani.data.tr("خروج من ملء الشاشة"), color = Color.White)
            }
        }
    }
}

@Composable
internal fun PdfViewerStatus(isLoading: Boolean, error: String?, onDeleteCorrupt: (() -> Unit)?) {
    if (isLoading) {
        // 1.2.47: labelled, so the black canvas never reads as a
        // dead screen while the book opens.
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(14.dp))
                Text(sy.medpro.watani.data.tr("جارٍ فتح الكتاب…"), color = Color.White, fontSize = 13.5.sp)
            }
        }
    } else if (error != null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Default.Error, null, Modifier.size(64.dp), tint = MaterialTheme.colorScheme.error)
                Spacer(Modifier.height(16.dp))
                Text(error!!, color = Color.White, fontSize = 14.sp)
                if (onDeleteCorrupt != null) {
                    Spacer(Modifier.height(24.dp))
                    Button(
                        onClick = onDeleteCorrupt,
                        colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(sy.medpro.watani.data.tr("حذف النسخة التالفة وإعادة التحميل"))
                    }
                }
            }
        }
}

}

/**
 * One lazy thumbnail (1.2.75, P0-2): the cached thumb when it
 * exists, otherwise a placeholder box that renders the THUMB
 * pipeline stage exactly once. Shared by the strip and the grid
 * dialog, so both stay lazy — a 500-page book renders thumbs
 * only for the pages the student actually looks at.
 */
@Composable
internal fun PdfReaderScope.PdfThumbImage(page: Int, modifier: Modifier = Modifier) {
    val bmp = thumbCache[page]
    if (bmp != null) {
        Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = sy.medpro.watani.data.tr("صفحة ${page + 1}"),
            contentScale = ContentScale.Fit,
            modifier = modifier.background(Color.White)
        )
    } else {
        val stage = renderStage
        LaunchedEffect(page) {
            stage(page, ReaderPagePipeline.Stage.THUMB)?.let { thumbCache[page] = it }
        }
        Box(modifier.background(Color.White.copy(alpha = 0.15f)))
    }
}
