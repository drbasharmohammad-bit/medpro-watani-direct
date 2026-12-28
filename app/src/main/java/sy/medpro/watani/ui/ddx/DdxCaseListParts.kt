package sy.medpro.watani.ui.ddx

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.DdxCaseDto
import sy.medpro.watani.ui.icons.SubjectIcon
import sy.medpro.watani.ui.icons.subjectIconRes
import sy.medpro.watani.ui.theme.brandInk

/** Filter rows and card rows of the DDX case list (detekt cure,
 * batch 5.3 follow-up), verbatim from [DdxCaseList] and
 * [DdxCaseCard]. */

/** The system filter chip row of the case list. */
@Composable
internal fun DdxSystemFilterRow(
    systems: List<String>,
    filters: DdxListFilters,
    callbacks: DdxListCallbacks
) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        FilterChip(
            selected = filters.systemFilter == null,
            onClick = { callbacks.onSystemFilterChange(null) },
            label = { Text(sy.medpro.watani.data.tr("كل الأجهزة")) }
        )
        systems.forEach { system ->
            FilterChip(
                selected = filters.systemFilter == system,
                onClick = { callbacks.onSystemFilterChange(if (filters.systemFilter == system) null else system) },
                label = { Text(system) }
            )
        }
    }
}

/** The difficulty filter chip row of the case list. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DdxDifficultyFilterRow(
    filters: DdxListFilters,
    callbacks: DdxListCallbacks
) {
    // 1.2.87: FlowRow — الشرائح بعرضها الطبيعي تلتف بدل الانضغاط.
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 1.2.89: WrapChip لا FilterChip — الارتفاع الثابت قصّ
        // «متقدّم» على جهاز المالك رغم FlowRow (انظر WrapChip).
        sy.medpro.watani.ui.WrapChip(
            label = sy.medpro.watani.data.tr("كل المستويات"),
            selected = filters.difficultyFilter == null,
            onClick = { callbacks.onDifficultyFilterChange(null) }
        )
        sy.medpro.watani.ui.WrapChip(
            label = sy.medpro.watani.data.tr("أساسي"),
            selected = filters.difficultyFilter == "core",
            onClick = {
                callbacks.onDifficultyFilterChange(
                    if (filters.difficultyFilter == "core") null else "core"
                )
            }
        )
        sy.medpro.watani.ui.WrapChip(
            label = sy.medpro.watani.data.tr("متقدّم"),
            selected = filters.difficultyFilter == "advanced",
            onClick = {
                callbacks.onDifficultyFilterChange(
                    if (filters.difficultyFilter == "advanced") null else "advanced"
                )
            }
        )
    }
}

/** The specialty and time rows of one case card. */
@Composable
internal fun DdxCaseCardMetaRows(c: DdxCaseDto) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (subjectIconRes(c.specialtyAr) != null) {
            SubjectIcon(c.specialtyAr, Modifier.size(13.dp))
            Spacer(modifier = Modifier.width(4.dp))
        }
        Text(
            listOfNotNull(c.systemAr, c.specialtyAr)
                .joinToString(" • "),
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
        )
    }
    Spacer(modifier = Modifier.height(4.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            Icons.Default.AccessTime,
            contentDescription = null,
            modifier = Modifier.size(14.dp),
            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(sy.medpro.watani.data.tr("${ddxDifficultyLabel(c.difficulty)} • ≈ ${c.estimatedMinutes ?: 0} دقيقة"),
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
        )
    }
}

/** The saved-first-attempt row of one case card. */
@Composable
internal fun DdxCaseRecordRow(record: DdxAttemptRecord?) {
    if (record != null) {
        Spacer(modifier = Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Default.CheckCircle,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = brandInk()
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(sy.medpro.watani.data.tr(if (record.total != null) {
                    "المحاولة الأولى محفوظة (الدرجة: ${record.total}/100) — إعادة اللعب تدريب"
                } else {
                    "المحاولة الأولى محفوظة (أ1: ${record.a1Points}/30) — إعادة اللعب تدريب"
                }),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = brandInk()
            )
        }
    }
}
