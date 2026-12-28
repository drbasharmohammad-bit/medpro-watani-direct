package sy.medpro.watani.ui.simulator

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.theme.brandInk

/**
 * The varied simulator choices (1.2.93, owner's order): before
 * starting, the student picks the subject and the time — the
 * question type is [ExamSourceChips]. Defaults keep the real
 * exam exactly as before (all subjects, real duration).
 */

@Suppress("MagicNumber") // the sitting lengths themselves, in minutes
private val EXAM_TIME_CHOICES_MINUTES = listOf(30, 60, 90, 120, 180, 240)

/** Subject picker: «كل المواد» (the kind's real composition)
 * or one of the 27 official subjects alone. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ExamSubjectChips(state: ExamSessionState) {
    Text(sy.medpro.watani.data.tr("المادة:"), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        FilterChip(
            selected = state.selectedSubject == null,
            onClick = { state.selectedSubject = null },
            label = { Text(sy.medpro.watani.data.tr("كل المواد"), fontSize = 11.sp, maxLines = 1) }
        )
        state.subjectChoices().forEach { subject ->
            FilterChip(
                selected = state.selectedSubject == subject,
                onClick = { state.selectedSubject = subject },
                label = { Text(subject, fontSize = 11.sp, maxLines = 1) }
            )
        }
    }
    Text(
        state.selectedSubject?.let {
            "الجلسة من أسئلة «$it» وحدها، بعدد أسئلة النوع المختار أو ما عندك منها."
        } ?: "الجلسة بتركيبة النوع المختار الحقيقية من كل مواده.",
        fontSize = 12.sp,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
    )
}

/** Time picker: the real exam duration (default) or a shorter /
 * longer sitting the student chooses. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ExamTimeChips(state: ExamSessionState) {
    Text(sy.medpro.watani.data.tr("الوقت:"), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    val realMinutes = state.kindMinutes()
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        FilterChip(
            selected = state.selectedMinutes == null,
            onClick = { state.selectedMinutes = null },
            label = {
                Text(sy.medpro.watani.data.tr("الزمن الحقيقي ($realMinutes دقيقة)"), fontSize = 11.sp, maxLines = 1)
            }
        )
        EXAM_TIME_CHOICES_MINUTES.forEach { minutes ->
            FilterChip(
                selected = state.selectedMinutes == minutes,
                onClick = { state.selectedMinutes = minutes },
                label = { Text(sy.medpro.watani.data.tr("$minutes دقيقة"), fontSize = 11.sp, maxLines = 1) }
            )
        }
    }
    Text(sy.medpro.watani.data.tr("زمن جلستك: ${state.sittingMinutes()} دقيقة — الصيغة الحقيقية كتلتان، " +
            "كل كتلة 120 سؤالًا في ساعتين، والنجاح 60% في كل كتلة."),
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        color = brandInk()
    )
}
