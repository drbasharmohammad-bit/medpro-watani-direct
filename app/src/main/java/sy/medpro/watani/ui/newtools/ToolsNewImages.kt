package sy.medpro.watani.ui.newtools

import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import sy.medpro.watani.data.ToolCaseDto
import sy.medpro.watani.data.ToolCaseImageDto
import sy.medpro.watani.data.ToolImageDto
import sy.medpro.watani.data.ToolsContentRepository
import sy.medpro.watani.ui.ImageDecode

// Case-image sizing / zoom constants (named so MagicNumber stays quiet).
private val IMAGE_CORNER_RADIUS = 12.dp
private val IMAGE_SPACING = 12.dp
private val CAPTION_FONT_SIZE = 12.sp
private const val MIN_IMAGE_SCALE = 1f
private const val MAX_IMAGE_SCALE = 4f

/** Decodes [file] off the main thread at display size (never a
 * full-size decode inside remember); null while loading or on
 * failure. A changed file clears the previous bitmap first, so a
 * stale image is never shown for the new file. */
@Composable
internal fun rememberDecodedImageBitmap(file: File?, targetWidthPx: Int): ImageBitmap? {
    val bitmap by produceState<ImageBitmap?>(initialValue = null, file, targetWidthPx) {
        value = null
        value = file?.let {
            withContext(Dispatchers.IO) {
                ImageDecode.decodeFileDownsampled(it.absolutePath, targetWidthPx)
                    ?.asImageBitmap()
            }
        }
    }
    return bitmap
}

/**
 * 1.2.83 — case images (forensic images[]). A case with images
 * shows them under its intro; a case without any image file
 * renders NOTHING here — no placeholder, no empty frame. Local
 * files are used as-is; a missing file is downloaded on demand
 * through the repository and shown when it arrives (a failed
 * download simply leaves the case text-only). Tap an image to
 * open it larger with pinch zoom.
 */
@Composable
fun CaseImages(theme: NewToolTheme, case: ToolCaseDto, context: Context) {
    val images = case.images.orEmpty().filter { !it.file.isNullOrBlank() }
    if (images.isEmpty()) return
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = IMAGE_SPACING),
        verticalArrangement = Arrangement.spacedBy(IMAGE_SPACING)
    ) {
        images.forEach { image ->
            CaseImageItem(theme = theme, image = image, context = context)
        }
    }
}

/** One case image: local file first, on-demand download if missing, caption below. */
@Composable
private fun CaseImageItem(theme: NewToolTheme, image: ToolCaseImageDto, context: Context) {
    val serverPath = image.file ?: return
    val repository = remember(context) { ToolsContentRepository(context) }
    var file by remember(serverPath) {
        mutableStateOf(repository.localFile(serverPath).takeIf { it.exists() })
    }
    var enlarged by remember(serverPath) { mutableStateOf(false) }

    LaunchedEffect(serverPath) {
        if (file == null) {
            file = repository.imageFile(
                ToolImageDto(
                    file = serverPath,
                    sourceUrl = null,
                    downloaded = true,
                    width = null,
                    height = null,
                    sha256 = image.sha256
                )
            )
        }
    }

    val localFile = file
    val bitmap = rememberDecodedImageBitmap(
        localFile, ImageDecode.FIGURE_TARGET_WIDTH_PX
    )
    val caption = listOfNotNull(
        image.figure?.takeIf { it.isNotBlank() },
        image.description?.takeIf { it.isNotBlank() }
    ).joinToString(" — ")

    if (localFile == null || bitmap == null) return
    Column(modifier = Modifier.fillMaxWidth()) {
        Image(
            bitmap = bitmap,
            contentDescription = caption.ifBlank { null },
            contentScale = ContentScale.FillWidth,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(bitmap.width.toFloat() / bitmap.height.toFloat())
                .clip(RoundedCornerShape(IMAGE_CORNER_RADIUS))
                .clickable { enlarged = true }
        )
        if (caption.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(text = sy.medpro.watani.data.tr(caption), color = theme.mutedOnDark, fontSize = CAPTION_FONT_SIZE)
        }
    }
    if (enlarged) {
        // The dialog reuses this bitmap — no second decode.
        CaseImageDialog(theme = theme, bitmap = bitmap, caption = caption) { enlarged = false }
    }
}

/** Enlarged case image in a dialog: pinch to zoom (1×–4×), drag to pan, tap «إغلاق» to dismiss. */
@Composable
private fun CaseImageDialog(
    theme: NewToolTheme,
    bitmap: ImageBitmap,
    caption: String,
    onDismiss: () -> Unit
) {
    var scale by remember(bitmap) { mutableStateOf(MIN_IMAGE_SCALE) }
    var offset by remember(bitmap) { mutableStateOf(Offset.Zero) }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(theme.background, RoundedCornerShape(IMAGE_CORNER_RADIUS))
                .padding(IMAGE_SPACING)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(IMAGE_CORNER_RADIUS))
                    .pointerInput(bitmap) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            scale = (scale * zoom).coerceIn(MIN_IMAGE_SCALE, MAX_IMAGE_SCALE)
                            offset = if (scale <= MIN_IMAGE_SCALE) Offset.Zero else offset + pan
                        }
                    }
            ) {
                Image(
                    bitmap = bitmap,
                    contentDescription = caption.ifBlank { null },
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(bitmap.width.toFloat() / bitmap.height.toFloat())
                        .graphicsLayer(
                            scaleX = scale,
                            scaleY = scale,
                            translationX = offset.x,
                            translationY = offset.y
                        )
                )
            }
            if (caption.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(text = sy.medpro.watani.data.tr(caption), color = theme.mutedOnDark, fontSize = CAPTION_FONT_SIZE)
            }
            TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                Text(text = sy.medpro.watani.data.tr("إغلاق"), color = theme.onDark, fontWeight = FontWeight.Bold)
            }
        }
    }
}
