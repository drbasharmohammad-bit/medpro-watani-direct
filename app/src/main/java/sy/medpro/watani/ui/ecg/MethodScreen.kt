package sy.medpro.watani.ui.ecg

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.EcgEnvelope
import sy.medpro.watani.ui.WidthBreakpoints
import sy.medpro.watani.data.EcgMethodLessonDto

/**
 * «منهج القراءة المنهجية» (build 1.2.5): the long-form reading
 * curriculum — numbered lessons from first principles to heavy
 * pathology, each with sourced sections, practice strips that open
 * in the existing guided reader, and a closing self-check list.
 * Content comes from the optional `methodLessons` field of ecg.json;
 * when the pack carries none, the home tile stays hidden and this
 * screen shows a plain empty state.
 */
@Composable
fun MethodCourseScreen(
    envelope: EcgEnvelope?,
    onOpenStrip: (String) -> Unit,
    onBack: () -> Unit
) {
    val lessons = envelope?.methodLessons ?: emptyList()
    var selectedLessonId by remember { mutableStateOf<String?>(null) }
    val selected = lessons.firstOrNull { it.id == selectedLessonId }

    if (selected != null) {
        MethodLessonDetail(
            envelope = envelope,
            lesson = selected,
            onOpenStrip = onOpenStrip,
            onBack = { selectedLessonId = null }
        )
        return
    }

    EcgSubScaffold(title = "منهج القراءة — من الأساس إلى الاحتراف", onBack = onBack) {
        if (lessons.isEmpty()) {
            Column(modifier = Modifier.fillMaxSize().padding(24.dp)) {
                Text("دروس المنهج لم تصل بعد — تُنزَّل تلقائيًا مع حزمة الكورس الكاملة.", fontSize = 14.sp)
            }
            return@EcgSubScaffold
        }
        MethodLessonLists(lessons = lessons, onSelect = { selectedLessonId = it })
    }
}

@Composable
private fun MethodLessonDetail(
    envelope: EcgEnvelope?,
    lesson: EcgMethodLessonDto,
    onOpenStrip: (String) -> Unit,
    onBack: () -> Unit
) {
    val stripsById = remember(envelope) { (envelope?.strips ?: emptyList()).associateBy { it.id } }
    val patternsById = remember(envelope) { (envelope?.patterns ?: emptyList()).associateBy { it.id } }
    // Self-check state is local to this visit (per parent spec:
    // interactive local checkboxes, nothing persisted).
    var checked by remember(lesson.id) { mutableStateOf<Set<Int>>(emptySet()) }

    EcgSubScaffold(title = lesson.title ?: "درس", onBack = onBack) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().widthIn(max = WidthBreakpoints.READING_MAX)
                .align(Alignment.TopCenter).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(
                    listOfNotNull(
                        lesson.level,
                        lesson.minutes?.takeIf { it > 0 }?.let { "$it دقيقة" }
                    ).joinToString(" • "),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            methodSectionItems(lesson)
            methodStripItems(lesson, stripsById, patternsById, onOpenStrip)
            methodChecklistItems(lesson, checked) { index, on ->
                checked = if (on) checked + index else checked - index
            }
        }
        }
    }
}
