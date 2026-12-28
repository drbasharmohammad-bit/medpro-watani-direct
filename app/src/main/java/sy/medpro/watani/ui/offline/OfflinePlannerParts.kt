package sy.medpro.watani.ui.offline

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.OfflineStudyStats
import sy.medpro.watani.data.OfflineStudyVault
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.MaroonDeep
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.SuccessGreen
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.lineColor
import sy.medpro.watani.ui.theme.successInk

/**
 * Batch 5.4: SmartStudyPlannerScreen children and its allocation
 * builder, extracted verbatim from the host screen.
 */
internal fun studyPhaseAllocations(stats: OfflineStudyStats): List<StudyPhaseAllocation> {
    val h = stats.dailyStudyHours
    val phaseDays = allocateStudyPhaseDays(stats.examDaysRemaining)
    return studyPhasesFirst(phaseDays, h) + studyPhasesLast(phaseDays, h)
}

internal fun studyPhasesFirst(phaseDays: List<Int>, h: Int): List<StudyPhaseAllocation> {
    val internalDays = phaseDays[0]
    val surgeryDays = phaseDays[1]
    val pedsDays = phaseDays[2]
    return listOf(
        StudyPhaseAllocation(
            id = "phase_internal",
            specialtyTitle = "المرحلة 1: الأمراض الباطنية (القلبية، الصدرية، الهضمية، الغدد، الكلية، العصبية)",
            examWeightPercent = 30,
            allocatedDays = internalDays,
            totalHours = internalDays * h,
            keyTopicsChecklist = "التركيز على ACS، قصور القلب، الربو و COPD، تشمع الكبد، DKA، والتهاب السحايا + حل دورات الباطنة."
        ),
        StudyPhaseAllocation(
            id = "phase_surgery",
            specialtyTitle = "المرحلة 2: الجراحة العامة والرضوض والجراحات التخصصية",
            examWeightPercent = 25,
            allocatedDays = surgeryDays,
            totalHours = surgeryDays * h,
            keyTopicsChecklist = "بروتوكول ATLS، البطن الحاد، انسداد الأمعاء، أورام الكولون والثدي والدرق، والطرق الصفراوية."
        ),
        StudyPhaseAllocation(
            id = "phase_pediatrics",
            specialtyTitle = "المرحلة 3: طب الأطفال والوليد",
            examWeightPercent = 15,
            allocatedDays = pedsDays,
            totalHours = pedsDays * h,
            keyTopicsChecklist = "اليرقان الوليدي، تضيق البواب، الإنتانات التنفسية، المعالم التطورية، اللقاحات، وداء كاواساكي."
        )
    )
}

internal fun studyPhasesLast(phaseDays: List<Int>, h: Int): List<StudyPhaseAllocation> {
    val obgynDays = phaseDays[PHASE_INDEX_OBGYN]
    val minorDays = phaseDays[PHASE_INDEX_MINORS]
    val revDays = phaseDays[PHASE_INDEX_REVISION]
    return listOf(
        StudyPhaseAllocation(
            id = "phase_obgyn",
            specialtyTitle = "المرحلة 4: النسائية والتوليد",
            examWeightPercent = 15,
            allocatedDays = obgynDays,
            totalHours = obgynDays * h,
            keyTopicsChecklist = "نزوف الثلث الأول والثالث، الانسمام الحملي و HELLP، السكري الحملي، وأورام عنق وبطانة الرحم."
        ),
        StudyPhaseAllocation(
            id = "phase_minors",
            specialtyTitle = "المرحلة 5: الجلدية، العينية، والأذنية (ENT)",
            examWeightPercent = 5,
            allocatedDays = minorDays,
            totalHours = minorDays * h,
            keyTopicsChecklist = "العين الحمراء الحادة والزرق، التهاب الأذن الوسطى والدوار، والاندفاعات الجلدية الفقاعية والحمامية."
        ),
        StudyPhaseAllocation(
            id = "phase_revision",
            specialtyTitle = "المرحلة 6: المراجعة الشاملة وحل الامتحانات التجريبية والأخطاء المحفوظة",
            examWeightPercent = 10,
            allocatedDays = revDays,
            totalHours = revDays * h,
            keyTopicsChecklist = "مراجعة موسوعة المتلازمات والخطوط العلاجية الأولى، سجل الأخطاء المحفوظة أوفلاين، وإجراء محاكاة امتحان كاملة يومياً."
        )
    )
}

@Composable
internal fun PlannerSettingsCard(stats: OfflineStudyStats, context: Context) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(sy.medpro.watani.data.tr("ضبط الأيام المتبقية وساعات الدراسة اليومية:"), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
            Spacer(modifier = Modifier.height(10.dp))
            PlannerDayChips(stats, context)
            Spacer(modifier = Modifier.height(10.dp))
            PlannerHourChips(stats, context)
            Spacer(modifier = Modifier.height(10.dp))
            PlannerExamDateBlock(stats)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlannerDayChips(stats: OfflineStudyStats, context: Context) {
    Text(sy.medpro.watani.data.tr("الأيام المتبقية للامتحان الوطني: ${stats.examDaysRemaining} يوماً"), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    Spacer(modifier = Modifier.height(6.dp))
    if (stats.adminExamDateMillis == null) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(PLANNER_DAY_OPTIONS) { days ->
                FilterChip(
                    selected = stats.examDaysRemaining == days,
                    onClick = { OfflineStudyVault.updateStudyPlannerConfig(context, days, stats.dailyStudyHours) },
                    label = { Text(sy.medpro.watani.data.tr("$days يوماً"), fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaroonPrimary,
                        selectedLabelColor = Color.White
                    )
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlannerHourChips(stats: OfflineStudyStats, context: Context) {
    Text(sy.medpro.watani.data.tr("ساعات الدراسة الصافية يومياً: ${stats.dailyStudyHours} ساعات"), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    Spacer(modifier = Modifier.height(6.dp))
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(PLANNER_HOUR_OPTIONS) { hrs ->
            FilterChip(
                selected = stats.dailyStudyHours == hrs,
                onClick = { OfflineStudyVault.updateDailyHours(context, hrs) },
                label = { Text(sy.medpro.watani.data.tr("$hrs ساعات/يوم"), fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaroonPrimary,
                    selectedLabelColor = Color.White
                )
            )
        }
    }
}

@Composable
internal fun PlannerExamDateBlock(stats: OfflineStudyStats) {
    // Exam date: set ONLY by the admin panel and shown
    // to every user. The old frozen "60" never counted
    // down, so it was wrong the moment time passed — a
    // date counts down daily. Manual chips remain only
    // as a fallback while the panel has no date.
    val examDateMillis = stats.adminExamDateMillis
    Text(sy.medpro.watani.data.tr("تاريخ الامتحان الوطني:"), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
    Spacer(modifier = Modifier.height(6.dp))
    if (examDateMillis != null) {
        val examDateText = try {
            val zone = java.time.ZoneId.systemDefault()
            val d = java.time.Instant.ofEpochMilli(examDateMillis).atZone(zone).toLocalDate()
            "%02d/%02d/%04d".format(d.dayOfMonth, d.monthValue, d.year)
        } catch (_: Exception) { "" }
        Text(sy.medpro.watani.data.tr("الامتحان: $examDateText — باقي ${stats.examDaysRemaining} يوماً (محدد من لوحة الإدارة ويظهر لكل المستخدمين)"),
            fontSize = 13.sp, fontWeight = FontWeight.SemiBold
        )
    } else {
        Text(sy.medpro.watani.data.tr("لم يُحدد موعد الامتحان من لوحة الإدارة بعد — العداد يدوي حاليًا: ${stats.examDaysRemaining} يوماً."),
            fontSize = 13.sp, fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
internal fun PlannerTotalsCard(stats: OfflineStudyStats) {
    val completedCount = stats.completedPlanPhaseIds.size
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaroonDeep),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(sy.medpro.watani.data.tr("إجمالي الساعات التخصصية المخططة"), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(sy.medpro.watani.data.tr("${stats.examDaysRemaining * stats.dailyStudyHours} ساعة دراسية صافية • أُنجزت $completedCount من 6 مراحل"),
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 12.sp
                )
            }
            Surface(color = GoldAccent, shape = RoundedCornerShape(8.dp)) {
                Text(text = sy.medpro.watani.data.tr("${(completedCount * PERCENT_FACTOR) / PHASE_COUNT}%"),
                    color = MaroonDeep,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlannerPhaseCard(phase: StudyPhaseAllocation, isDone: Boolean, context: Context) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, if (isDone) successInk() else lineColor()),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            PlannerPhaseHeader(phase)
            Spacer(modifier = Modifier.height(8.dp))
            Text(sy.medpro.watani.data.tr(phase.specialtyTitle), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface)
            Spacer(modifier = Modifier.height(4.dp))
            Text(phase.keyTopicsChecklist, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f))
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                FilterChip(
                    selected = isDone,
                    onClick = { OfflineStudyVault.togglePlanPhaseCompleted(context, phase.id) },
                    label = { Text(sy.medpro.watani.data.tr(if (isDone) "تم إنجاز المرحلة ✓" else "تأشير كمكتملة"), fontSize = 12.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = SuccessGreen,
                        selectedLabelColor = Color.White
                    )
                )
            }
        }
    }
}

@Composable
internal fun PlannerPhaseHeader(phase: StudyPhaseAllocation) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            color = brandInk().copy(alpha = 0.12f),
            shape = RoundedCornerShape(6.dp)
        ) {
            Text(text = sy.medpro.watani.data.tr("الثقل الامتحاني: ${phase.examWeightPercent}%"),
                color = brandInk(),
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
        Surface(
            color = GoldAccent.copy(alpha = 0.2f),
            shape = RoundedCornerShape(6.dp)
        ) {
            Text(text = sy.medpro.watani.data.tr("${phase.allocatedDays} أيام (${phase.totalHours} ساعة)"),
                color = brandInk(),
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}
