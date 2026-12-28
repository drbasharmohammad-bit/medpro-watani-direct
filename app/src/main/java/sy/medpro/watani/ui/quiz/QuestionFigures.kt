package sy.medpro.watani.ui.quiz
import sy.medpro.watani.data.tr

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.UworldEnrichDto
import sy.medpro.watani.data.WataniRepository
import sy.medpro.watani.ui.ImageDecode

/**
 * Figure placement rules (build 1.2.65, the doctor's explicit rule):
 * a figure the question itself carries — stem or attached position —
 * is part of the question and renders in the question area, above the
 * options, BEFORE the student answers. The student never answers
 * blind and only then meets the figure inside the explanation. Pure
 * explanation figures stay in the explanation, under the revealed
 * answer, exactly as before.
 *
 * The partition lives here as pure functions so the placement rule is
 * unit-testable without a composition, and so both quiz paths that
 * feed [QuestionCard] — the UWorld section and the First Aid Step 1
 * bank — share the one rule.
 */

/** Content description of a figure that belongs to the question
 * itself: announced by accessibility services, and the handle the
 * end-to-end rendering proof uses to find the figure pre-answer. */
internal const val QUESTION_FIGURE_DESCRIPTION = "صورة مرفقة مع السؤال"

/** Content description of a figure that belongs to the explanation. */
internal const val EXPLANATION_FIGURE_DESCRIPTION = "صورة ضمن الشرح"

/** Files rendered with the question, above the options, before any
 * answer: the stem and attached figures, in record order. Blank or
 * missing file names are dropped and duplicates collapse. */
internal fun questionAreaFigureFiles(enrichment: UworldEnrichDto?): List<String> =
    enrichment?.images.orEmpty()
        .filter { it.position == "stem" || it.position == "attached" }
        .mapNotNull { it.file?.takeIf { f -> f.isNotBlank() } }
        .distinct()

/** Files rendered inside the explanation block, after the answer is
 * revealed: the pure explanation figures only. Stem and attached
 * figures are excluded here — the question area already shows them,
 * so nothing is drawn twice. */
internal fun explanationFigureFiles(enrichment: UworldEnrichDto?): List<String> =
    enrichment?.images.orEmpty()
        .filter { it.position == "explanation" }
        .mapNotNull { it.file?.takeIf { f -> f.isNotBlank() } }
        .distinct()

/** The question area's figures (build 1.2.65): the stem/attached
 * figures of the question, drawn under the stem text and above the
 * options, visible before any answer. Renders nothing when the
 * question carries no such figure. */
@Composable
internal fun QuestionAreaFigures(repo: WataniRepository, enrichment: UworldEnrichDto?) {
    val files = questionAreaFigureFiles(enrichment)
    if (files.isEmpty()) return
    Spacer(modifier = Modifier.height(12.dp))
    files.forEach { file ->
        UworldFigureImage(
            repo = repo,
            fileName = file,
            contentDescription = QUESTION_FIGURE_DESCRIPTION
        )
        Spacer(modifier = Modifier.height(10.dp))
    }
}

/** One enrichment figure: local cache first, on-demand download
 * otherwise (the First Aid media pattern); nothing renders until the
 * bitmap is actually on the device.
 *
 * 1.2.70 O3: a FAILED figure is no longer silent. The old code
 * collapsed every failure (not activated, network, corrupt) into
 * "no figure", so a student could face a question whose stem
 * figure never arrived and never know. A failure now renders a
 * tappable retry row on the figure's own spot; tapping re-runs
 * the load for this figure only. */
@Composable
internal fun UworldFigureImage(
    repo: WataniRepository,
    fileName: String,
    contentDescription: String? = null
) {
    var bitmap by remember(fileName) { mutableStateOf<android.graphics.Bitmap?>(null) }
    var failed by remember(fileName) { mutableStateOf(false) }
    var attempt by remember(fileName) { mutableStateOf(0) }
    LaunchedEffect(fileName, attempt) {
        failed = false
        val local = repo.getUworldMediaFile(fileName)
        val file = if (local.exists() && local.length() > 0) local
            else repo.downloadUworldMedia(fileName).getOrNull()
        val decoded = if (file != null && file.exists()) {
            ImageDecode.decodeFileDownsampled(file.absolutePath, ImageDecode.ENRICH_FIGURE_TARGET_WIDTH_PX)
        } else null
        if (decoded != null) {
            bitmap = decoded
        } else if (bitmap == null) {
            failed = true
        }
    }
    val bmp = bitmap
    if (bmp != null) {
        Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = contentDescription,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)),
            contentScale = ContentScale.FillWidth
        )
    } else if (failed) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable { attempt++ }
                .padding(horizontal = 14.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(tr("تعذّر تحميل الشكل — اضغط لإعادة المحاولة"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp
            )
        }
    }
}
