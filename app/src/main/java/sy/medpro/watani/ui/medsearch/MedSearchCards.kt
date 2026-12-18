package sy.medpro.watani.ui.medsearch

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.theme.errorInk
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.featuredCardBackground

/**
 * بطاقات نتائج «بحث طبي عالمي»: المحتوى إنجليزي LTR كما جاء من
 * مصدره، واسعة بلا حشو، وكل بطاقة تختم بسطر مصدر صغير.
 * الأقسام الطويلة مطوية وتفتح بضغطة حتى لا تغرق الشاشة.
 */

private const val PREVIEW_CHARS = 420
private const val MUTED_ALPHA = 0.65f

@Composable
private fun ResultCard(content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(size = 20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(width = 1.dp, color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(space = 10.dp)
            ) { content() }
        }
    }
}

@Composable
private fun SourceLine(source: String, sourceUrl: String?) {
    val context = LocalContext.current
    val allowed = MedSearchPaths.isSourceUrlAllowed(sourceUrl)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = if (allowed) {
            Modifier.clickable {
                // الرابط من رد الخادم: لا يفتح إلا https على مضيف مصدر معروف.
                // Catch convention §1.1: no browser on device reads
                // as a no-op tap; nothing is written or lost.
                try {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(sourceUrl)))
                } catch (_: android.content.ActivityNotFoundException) {
                    // لا متصفح على الجهاز — الضغطة بلا أثر.
                }
            }
        } else {
            Modifier
        }
    ) {
        Text(
            text = "Source: $source",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = MUTED_ALPHA)
        )
        if (allowed) {
            Spacer(modifier = Modifier.width(width = 4.dp))
            Icon(
                imageVector = Icons.Default.OpenInNew,
                contentDescription = null,
                tint = GoldAccent,
                modifier = Modifier.size(size = 13.dp)
            )
        }
    }
}

@Composable
private fun MetaLine(parts: List<String?>) {
    val line = parts.filterNotNull().filter { it.isNotBlank() }.joinToString(" · ")
    if (line.isNotEmpty()) {
        Text(
            text = line,
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = MUTED_ALPHA),
            lineHeight = 18.sp
        )
    }
}

/** قسم نصي من النشرة/الملخص: معاينة ثم «عرض الكل» عند الطول. */
@Composable
private fun ExpandableSection(title: String, body: String, startExpanded: Boolean = false) {
    var expanded by remember(body) { mutableStateOf(startExpanded) }
    val long = body.length > PREVIEW_CHARS
    Column(verticalArrangement = Arrangement.spacedBy(space = 6.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = long) { expanded = !expanded }
        ) {
            Text(
                text = title,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = brandInk(),
                modifier = Modifier.weight(weight = 1f)
            )
            if (long) {
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null,
                    tint = GoldAccent,
                    modifier = Modifier.size(size = 20.dp)
                )
            }
        }
        Text(
            text = if (long && !expanded) body.take(PREVIEW_CHARS).trimEnd() + "…" else body,
            fontSize = 14.sp,
            lineHeight = 22.sp,
            color = MaterialTheme.colorScheme.onSurface
        )
        if (long) {
            Text(
                text = if (expanded) "Show less" else "Show full section",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = brandInk(),
                modifier = Modifier.clickable { expanded = !expanded }
            )
        }
    }
}

@Composable
fun DrugResultCard(drug: DrugResult) {
    ResultCard {
        Text(
            text = drug.name,
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 26.sp,
            color = MaterialTheme.colorScheme.onSurface
        )
        MetaLine(listOf(drug.genericName, drug.labeler, drug.publishedDate))
        drug.boxedWarning?.let { warning ->
            Card(
                shape = RoundedCornerShape(size = 14.dp),
                colors = CardDefaults.cardColors(containerColor = featuredCardBackground())
            ) {
                Row(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                    Icon(
                        imageVector = Icons.Default.WarningAmber,
                        contentDescription = null,
                        tint = errorInk(),
                        modifier = Modifier.size(size = 20.dp)
                    )
                    Spacer(modifier = Modifier.width(width = 10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(space = 4.dp)) {
                        Text(
                            text = "Boxed warning",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = errorInk()
                        )
                        Text(text = warning, fontSize = 13.sp, lineHeight = 20.sp)
                    }
                }
            }
        }
        drug.sections.present().forEachIndexed { index, (title, body) ->
            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
            ExpandableSection(title = title, body = body, startExpanded = index == 0)
        }
        Spacer(modifier = Modifier.height(height = 2.dp))
        SourceLine(source = drug.source, sourceUrl = drug.sourceUrl)
    }
}

@Composable
fun ResearchResultCard(paper: ResearchResult) {
    ResultCard {
        Text(
            text = paper.title,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 24.sp,
            color = MaterialTheme.colorScheme.onSurface
        )
        MetaLine(listOf(paper.authors, paper.journal, paper.year))
        if (paper.isOpenAccess) {
            Text(
                text = "Open access full text",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = brandInk()
            )
        }
        paper.abstractText?.let { abstract ->
            ExpandableSection(title = "Abstract", body = abstract, startExpanded = true)
        }
        Spacer(modifier = Modifier.height(height = 2.dp))
        SourceLine(source = paper.source, sourceUrl = paper.fullTextUrl)
    }
}

@Composable
fun RareResultCard(disease: RareResult) {
    ResultCard {
        Text(
            text = disease.name,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 25.sp,
            color = MaterialTheme.colorScheme.onSurface
        )
        MetaLine(
            listOf(
                disease.orphaCode.takeIf { it.isNotBlank() }?.let { "ORPHA:$it" },
                disease.prevalence?.let { "Prevalence: $it" },
                disease.inheritance,
                disease.ageOfOnset?.let { "Onset: $it" }
            )
        )
        if (disease.synonyms.isNotEmpty()) {
            MetaLine(listOf("Also known as: " + disease.synonyms.joinToString(", ")))
        }
        if (disease.matchedSigns.isNotEmpty()) {
            MetaLine(listOf("Matched signs: " + disease.matchedSigns.joinToString(", ")))
        }
        disease.definition?.let { definition ->
            ExpandableSection(title = "Definition", body = definition, startExpanded = true)
        }
        Spacer(modifier = Modifier.height(height = 2.dp))
        SourceLine(source = disease.source, sourceUrl = disease.sourceUrl)
    }
}
