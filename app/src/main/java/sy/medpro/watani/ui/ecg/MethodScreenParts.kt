package sy.medpro.watani.ui.ecg

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.EcgMethodLessonDto
import sy.medpro.watani.data.EcgPatternDto
import sy.medpro.watani.data.EcgStripDto
import sy.medpro.watani.ui.isMediumWidth
import sy.medpro.watani.ui.theme.brandInk

/** Batch 5.6 extraction from MethodScreen.kt: the lesson list and
 * the lesson-detail item groups, verbatim. */

@Composable
internal fun MethodLessonCard(index: Int, lesson: EcgMethodLessonDto, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable { onClick() },
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(sy.medpro.watani.data.tr("${index + 1}"),
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = brandInk(),
                modifier = Modifier.padding(end = 12.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(lesson.title ?: "درس", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(
                    listOfNotNull(
                        lesson.level,
                        lesson.minutes?.takeIf { it > 0 }?.let { "$it دقيقة" },
                        lesson.sections?.size?.takeIf { it > 0 }?.let { "$it أقسام" }
                    ).joinToString(" • "),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(Icons.Default.PlayArrow, contentDescription = null, tint = brandInk())
        }
    }
}

/** The lessons index: two governed columns at >=600 dp window
 * width; one column below it (the original tablet pass). */
@Composable
internal fun MethodLessonLists(lessons: List<EcgMethodLessonDto>, onSelect: (String?) -> Unit) {
    if (isMediumWidth()) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.fillMaxSize().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(lessons.withIndex().toList()) { (index, lesson) ->
                MethodLessonCard(index, lesson) { onSelect(lesson.id) }
            }
        }
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            itemsIndexed(lessons) { index, lesson ->
                MethodLessonCard(index, lesson) { onSelect(lesson.id) }
            }
        }
    }
}

/** The lesson's sourced sections, in order. */
internal fun LazyListScope.methodSectionItems(lesson: EcgMethodLessonDto) {
    val sections = lesson.sections ?: emptyList()
    items(sections) { section ->
        Column {
            section.h?.let {
                Text(it, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
                Spacer(Modifier.height(4.dp))
            }
            section.t?.let {
                Text(it, fontSize = 14.sp, lineHeight = 22.sp)
            }
            val points = section.points ?: emptyList()
            points.forEach { point ->
                Text(sy.medpro.watani.data.tr("• $point"), fontSize = 14.sp, lineHeight = 22.sp)
            }
            section.source?.let {
                Spacer(Modifier.height(4.dp))
                Text(sy.medpro.watani.data.tr("المصدر: $it"),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** The lesson's practice strips (only ids the pack actually has). */
internal fun LazyListScope.methodStripItems(
    lesson: EcgMethodLessonDto,
    stripsById: Map<String?, EcgStripDto>,
    patternsById: Map<String?, EcgPatternDto>,
    onOpenStrip: (String) -> Unit
) {
    val stripIds = (lesson.stripIds ?: emptyList()).filter { stripsById.containsKey(it) }
    if (stripIds.isNotEmpty()) {
        item {
            Text(sy.medpro.watani.data.tr("شرائط هذا الدرس — افتحها بالقارئ الموجَّه"),
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = brandInk()
            )
        }
        items(stripIds) { stripId ->
            val strip = stripsById[stripId]
            val patternName = patternsById[strip?.patternId]?.ar
            OutlinedButton(
                onClick = { onOpenStrip(stripId) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null)
                Text(sy.medpro.watani.data.tr("  ${patternName ?: "شريط تدريبي"}"))
            }
        }
    }
}

/** The closing self-check list (local state, nothing persisted). */
internal fun LazyListScope.methodChecklistItems(
    lesson: EcgMethodLessonDto,
    checked: Set<Int>,
    onToggle: (Int, Boolean) -> Unit
) {
    val checklist = lesson.checklist ?: emptyList()
    if (checklist.isNotEmpty()) {
        item {
            Text(sy.medpro.watani.data.tr("قائمة التحقق الختامية"),
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = brandInk()
            )
        }
        itemsIndexed(checklist) { index, item ->
            Row(
                modifier = Modifier.fillMaxWidth().clickable {
                    onToggle(index, index !in checked)
                },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = index in checked,
                    onCheckedChange = { on -> onToggle(index, on) },
                    colors = CheckboxDefaults.colors(checkedColor = MaterialTheme.colorScheme.primary)
                )
                Text(item, fontSize = 14.sp, lineHeight = 21.sp, modifier = Modifier.weight(1f))
            }
        }
    }
}
