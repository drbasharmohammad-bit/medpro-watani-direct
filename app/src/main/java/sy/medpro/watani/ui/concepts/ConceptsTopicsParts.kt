package sy.medpro.watani.ui.concepts
import sy.medpro.watani.data.tr

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.ConceptUnitDto
import sy.medpro.watani.data.WataniRepository
import sy.medpro.watani.data.conceptUnitExamOrder
import sy.medpro.watani.ui.ImageDecode
import sy.medpro.watani.ui.drawer.DrawerScreenScaffold
import sy.medpro.watani.ui.theme.NotoSansArabicFontFamily

@Composable
fun ConceptsTopicsScreen(
    subject: String,
    units: List<ConceptUnitDto>,
    onUnitClick: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val topics = remember(units, subject) {
        units.filter { it.subject?.trim() == subject }
            .sortedWith(conceptUnitExamOrder)
    }
    // 1.2.31: saveable scroll, same rule as the subjects list.
    val listState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    // Item ح (21 Nov 2026): topics rows in the library language —
    // LibCard rows with the gold rank tile (the list is ordered, so
    // the tile carries the topic's rank, the same role the letter
    // mark plays on library cards), Kufi titles, bold-maroon counts,
    // and the weight as a LibChip. Same topics, same order, same
    // numbers — presentation only.
    DrawerScreenScaffold(title = subject, onBack = onBack) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .background(sy.medpro.watani.ui.library.libReadingBackground())
                .padding(padding)
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            item {
                Text(tr("المواضيع مرتّبة بعدد أسئلة البنك — الأعلى أولًا."),
                    fontFamily = NotoSansArabicFontFamily,
                    fontSize = 12.5.sp,
                    color = sy.medpro.watani.ui.library.libMuted()
                )
                Spacer(modifier = Modifier.height(4.dp))
            }
            items(topics.size, key = { idx -> topics[idx].id ?: topics[idx].topic ?: idx }) { idx ->
                ConceptTopicRow(idx = idx, unit = topics[idx], onUnitClick = onUnitClick)
            }
        }
    }
}



/** Content description of a concept unit's clinical image
 * (1.2.70 IMG): announced by accessibility services, and the
 * handle the layer-3 rendering proof uses to find the image.
 * Deliberately generic — no source or file name ever reaches the
 * student, here or anywhere else on the page. */
internal const val CONCEPT_IMAGE_DESCRIPTION = "صورة سريرية توضيحية"

/**
 * One concept unit's clinical image (1.2.70 IMG), rendered from
 * the LOCAL cache file only — this composable never touches the
 * network: the pack download (downloadConceptsPack) lands every
 * referenced image with the pack, and a file that is not on the
 * device renders nothing at all, exactly like a unit that carries
 * no image. Decode follows the app's figure discipline
 * (ImageDecode at display width, decode off the main thread).
 *
 * Sizing — decided from the app's existing figure pattern
 * (UworldFigureImage, DavidsonBlocks, FirstAidMarkdown all use
 * it): full card width with ContentScale.FillWidth and NO fixed
 * height and NO crop — the image keeps its natural aspect ratio
 * at that width, so the whole medical content is always visible;
 * nothing is cut and no letterbox frame is drawn around it.
 */
@Composable
internal fun ConceptUnitImage(imagePath: String) {
    val context = LocalContext.current
    var bitmap by remember(imagePath) {
        mutableStateOf<android.graphics.Bitmap?>(null)
    }
    LaunchedEffect(imagePath) {
        bitmap = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            try {
                val file = WataniRepository(context).getConceptImageFile(imagePath)
                if (file.exists() && file.length() > 0) {
                    ImageDecode.decodeFileDownsampled(
                        file.absolutePath, ImageDecode.FIGURE_TARGET_WIDTH_PX
                    )
                } else {
                    null
                }
            } catch (_: Exception) {
                null
            }
        }
    }
    val bmp = bitmap ?: return
    Image(
        bitmap = bmp.asImageBitmap(),
        contentDescription = CONCEPT_IMAGE_DESCRIPTION,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)),
        contentScale = ContentScale.FillWidth
    )
}
