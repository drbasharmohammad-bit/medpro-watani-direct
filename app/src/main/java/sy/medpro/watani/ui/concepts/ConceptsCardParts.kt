package sy.medpro.watani.ui.concepts

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.ConceptUnitDto
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.MaroonDeep
import sy.medpro.watani.ui.theme.NotoKufiFontFamily
import sy.medpro.watani.ui.theme.NotoSansArabicFontFamily
import sy.medpro.watani.ui.theme.brandInk

/**
 * Card/row children of the concepts list screens (Wave 5 cluster
 * 5 batch 5.3: extracted from ConceptsScreens.kt for the
 * ConceptsDownloadCard and ConceptsTopicsScreen LongMethod
 * cures; bodies verbatim).
 */

/** The action area of [ConceptsDownloadCard]: the download
 * button, the progress bar and the failure note — verbatim from
 * the card (batch 5.3 LongMethod cure). */
@Composable
internal fun ConceptsDownloadAction(
    serverCount: Int,
    downloading: Boolean,
    progress: Float,
    failed: Boolean,
    onDownloadClick: () -> Unit
) {
    Button(
        onClick = onDownloadClick,
        enabled = !downloading,
        colors = ButtonDefaults.buttonColors(
            containerColor = GoldAccent,
            contentColor = MaroonDeep
        ),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text(sy.medpro.watani.data.tr(if (downloading) "جارٍ تحميل المواضيع..." else "تحميل المواضيع ($serverCount)"), fontSize = 14.sp)
    }
    if (downloading) {
        Spacer(modifier = Modifier.height(8.dp))
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier.fillMaxWidth(),
            color = GoldAccent
        )
    }
    if (failed && !downloading) {
        Spacer(modifier = Modifier.height(8.dp))
        Text(sy.medpro.watani.data.tr("تعذّر التحميل — تحقق من الاتصال وحاول مجددًا."),
            fontSize = 12.sp,
            color = sy.medpro.watani.ui.library.libMuted()
        )
    }
}

/** One topic row of [ConceptsTopicsScreen] (the LibCard with
 * the topic title, counts and chevron), verbatim from the screen
 * (batch 5.3 LongMethod cure). */
@Composable
internal fun ConceptTopicRow(idx: Int, unit: ConceptUnitDto, onUnitClick: (String) -> Unit) {
    sy.medpro.watani.ui.library.LibCard(
        modifier = Modifier.fillMaxWidth(),
        radius = 20.dp,
        onClick = { unit.id?.let(onUnitClick) }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(sy.medpro.watani.ui.library.libGoldTint()),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    (idx + 1).toString(),
                    fontFamily = NotoKufiFontFamily, fontWeight = FontWeight.Bold,
                    fontSize = 16.sp, color = brandInk()
                )
            }
            ConceptTopicRowTexts(unit)
            sy.medpro.watani.ui.library.LibChip(
                text = "الوزن ${unit.weight ?: 0}",
                pdfStyle = true
            )
            Icon(
                Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                tint = sy.medpro.watani.ui.library.LibColors.Chevron,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/** The text column of [ConceptTopicRow] (topic title + the
 * bank counts line), verbatim from the row. */
@Composable
internal fun RowScope.ConceptTopicRowTexts(unit: ConceptUnitDto) {
    Column(modifier = Modifier.weight(1f)) {
        Text(
            unit.topic ?: "",
            fontFamily = NotoKufiFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            color = sy.medpro.watani.ui.library.libInk(),
            lineHeight = 22.sp
        )
        val counts = listOfNotNull(
            unit.watani?.let { "البنك: $it" },
            unit.damascus?.let { "دمشق: $it" }
        )
        if (counts.isNotEmpty()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                counts.joinToString(" • ") + " سؤالًا",
                fontFamily = NotoSansArabicFontFamily,
                fontSize = 12.sp,
                color = sy.medpro.watani.ui.library.libMuted()
            )
        }
    }
}
