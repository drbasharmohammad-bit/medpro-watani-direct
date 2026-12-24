@file:Suppress("TooManyFunctions") // one screen's parts: header, chips, cards — one contract

package sy.medpro.watani.ui.hard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import sy.medpro.watani.data.HardFilter
import sy.medpro.watani.data.HardQuestion
import sy.medpro.watani.data.HardSource
import sy.medpro.watani.data.filterHardQuestions
import sy.medpro.watani.ui.simulator.ExamPoolBuilder
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.goldInk
import sy.medpro.watani.ui.theme.lineColor
import sy.medpro.watani.ui.viewmodel.HardQuestionsData

/** Parts of the hard-questions screen (header, filter chips,
 * question cards) — split out for the detekt file/function caps,
 * same package, same rendering. */
private const val BADGE_CORNER_PERCENT = 50

@Composable
internal fun HardHeaderCard(data: HardQuestionsData, cohortCount: Int, mineCount: Int) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaroonPrimary),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                "أصعب أسئلة كل الدورات",
                color = GoldAccent,
                fontWeight = FontWeight.Bold,
                fontSize = 19.sp
            )
            Text(
                "فرزنا ${data.sweptQuestions} سؤالاً من ${data.sweptDawrat} دورة محمّلة عندك. " +
                    "السؤال بيصل لهون لسبب حقيقي واحد من اثنين: نسبة حلّه أقل من النصف، " +
                    "أو أنت أخطأت فيه ولسا ما أتقنته.",
                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.92f),
                fontSize = 13.sp,
                lineHeight = 20.sp
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                HardStatColumn("سؤال صعب", data.hard.size.toString())
                HardStatColumn("صعبة على الطلاب", cohortCount.toString())
                HardStatColumn("أخطأت فيها", mineCount.toString())
            }
            if (!data.cohortStatsAvailable) {
                Text(
                    "نسب حل الطلاب بتظهر للحسابات المفعّلة — المعروض عندك الآن أخطاؤك أنت فقط.",
                    color = GoldAccent,
                    fontSize = 12.sp,
                    lineHeight = 18.sp
                )
            } else if (data.statsFetchedAt > 0L) {
                val date = remember(data.statsFetchedAt) {
                    SimpleDateFormat("d MMMM yyyy", Locale("ar")).format(Date(data.statsFetchedAt))
                }
                Text(
                    "نسب الحل من ${data.cohortRatedQuestions} سؤالاً له نسبة منشورة، آخر تحديث $date.",
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f),
                    fontSize = 12.sp,
                    lineHeight = 18.sp
                )
            }
        }
    }
}

@Composable
internal fun HardStatColumn(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            value,
            color = MaterialTheme.colorScheme.onPrimary,
            fontWeight = FontWeight.Bold,
            fontSize = 22.sp,
            lineHeight = 30.sp
        )
        Text(
            label,
            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
            fontSize = 12.sp
        )
    }
}

@Composable
internal fun HardEmptyCard(data: HardQuestionsData) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                "لسا ما تجمّع عندك ولا سؤال صعب.",
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = brandInk()
            )
            Text(
                when {
                    !data.cohortStatsAvailable ->
                        "أي سؤال وطني تخطئ فيه بينحفظ وبيرجع يظهر هون حتى تتقنه. " +
                            "حلّ من الدورات المحمّلة، وكل خطأ بيصير سؤالاً صعباً عليك ترجع له قبل الامتحان."
                    data.cohortRatedQuestions == 0 ->
                        "لسا ما في نسب حل منشورة لأسئلة دوراتك المحمّلة، وأنت ما أخطأت بواحد منها بعد. " +
                            "حلّ من الدورات، وكل سؤال تخطئ فيه أو تنخفض نسبة حلّه بيظهر هون تلقائياً."
                    else ->
                        "من ${data.cohortRatedQuestions} سؤالاً له نسبة حل منشورة، ما في ولا واحد " +
                            "نسبته أقل من النصف، وأنت ما أخطأت بواحد بعد. كل خطأ جديد بيظهر هون فوراً."
                },
                fontSize = 13.sp,
                lineHeight = 20.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HardSourceChips(
    total: Int,
    cohortCount: Int,
    mineCount: Int,
    selected: HardSource?,
    onSelect: (HardSource?) -> Unit
) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            FilterChip(
                selected = selected == null,
                onClick = { onSelect(null) },
                label = { Text("الكل ($total)", fontSize = 12.sp) }
            )
        }
        item {
            FilterChip(
                selected = selected == HardSource.COHORT,
                onClick = { onSelect(HardSource.COHORT) },
                label = { Text("صعبة على الطلاب ($cohortCount)", fontSize = 12.sp) }
            )
        }
        item {
            FilterChip(
                selected = selected == HardSource.MINE,
                onClick = { onSelect(HardSource.MINE) },
                label = { Text("أخطأت فيها ($mineCount)", fontSize = 12.sp) }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HardBlockChips(
    data: HardQuestionsData,
    sourceFilter: HardSource?,
    selected: Int?,
    onSelect: (Int?) -> Unit
) {
    val blockOf: (String) -> Int? = { ExamPoolBuilder.blockOfSubject(it) }
    val block1 = remember(data, sourceFilter) {
        filterHardQuestions(data.hard, HardFilter(sourceFilter, 1, null), blockOf).size
    }
    val block2 = remember(data, sourceFilter) {
        filterHardQuestions(data.hard, HardFilter(sourceFilter, 2, null), blockOf).size
    }
    val all = remember(data, sourceFilter) {
        filterHardQuestions(data.hard, HardFilter(sourceFilter, null, null), blockOf).size
    }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            FilterChip(
                selected = selected == null,
                onClick = { onSelect(null) },
                label = { Text("الكتلتان ($all)", fontSize = 12.sp) }
            )
        }
        item {
            FilterChip(
                selected = selected == 1,
                onClick = { onSelect(1) },
                label = { Text("الكتلة الأولى ($block1)", fontSize = 12.sp) }
            )
        }
        item {
            FilterChip(
                selected = selected == 2,
                onClick = { onSelect(2) },
                label = { Text("الكتلة الثانية ($block2)", fontSize = 12.sp) }
            )
        }
    }
}

@Composable
internal fun HardQuestionCard(item: HardQuestion, onClick: () -> Unit) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, lineColor()),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "${item.candidate.subject} — ${item.candidate.session}",
                    color = goldInk(),
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                )
                HardSourceBadge(item.source)
            }
            Text(
                item.candidate.question.text.orEmpty(),
                fontSize = 14.sp,
                lineHeight = 21.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                hardReasonText(item),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
            )
        }
    }
}

@Composable
internal fun HardSourceBadge(source: HardSource) {
    val label = when (source) {
        HardSource.BOTH -> "صعب عليك وعلى الطلاب"
        HardSource.COHORT -> "صعب على الطلاب"
        HardSource.MINE -> "أخطأت فيه"
    }
    Surface(
        shape = RoundedCornerShape(BADGE_CORNER_PERCENT),
        color = MaroonPrimary.copy(alpha = 0.1f)
    ) {
        Text(
            label,
            color = brandInk(),
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

/** The real numbers behind one row, in plain words. */
internal fun hardReasonText(item: HardQuestion): String {
    val parts = ArrayList<String>()
    val percent = item.percentCorrect
    if (percent != null) {
        val sourceLabel = if (item.statsSource == "medboss_poll") {
            "نسبة حلّه بتصويتات سابقة"
        } else {
            "نسبة حلّ الطلاب له"
        }
        parts += "$sourceLabel ${formatPercent(percent)}٪ من ${item.attempts} محاولة"
    }
    if (item.myWrongCount > 0) {
        parts += if (item.myWrongCount == 1) {
            "أخطأت فيه مرة"
        } else {
            "أخطأت فيه ${item.myWrongCount} مرات"
        }
    }
    return parts.joinToString(" — ")
}

private fun formatPercent(percent: Double): String =
    if (percent % 1.0 == 0.0) {
        percent.toInt().toString()
    } else {
        String.format(Locale.US, "%.1f", percent)
    }

internal fun hardQuizTitle(source: HardSource?, block: Int?, subject: String?): String {
    val parts = ArrayList<String>()
    parts += "الأسئلة الصعبة"
    when (source) {
        HardSource.COHORT -> parts += "صعبة على الطلاب"
        HardSource.MINE -> parts += "أخطأت فيها"
        else -> Unit
    }
    when (block) {
        1 -> parts += "الكتلة الأولى"
        2 -> parts += "الكتلة الثانية"
        else -> Unit
    }
    if (subject != null) parts += subject
    return parts.joinToString(" — ")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HardSubjectChips(
    subjectCounts: List<Pair<String, Int>>,
    selected: String?,
    onSelect: (String?) -> Unit
) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            FilterChip(
                selected = selected == null,
                onClick = { onSelect(null) },
                label = { Text("كل المواد", fontSize = 12.sp) }
            )
        }
        items(subjectCounts, key = { it.first }) { (subject, count) ->
            FilterChip(
                selected = selected == subject,
                onClick = { onSelect(if (selected == subject) null else subject) },
                label = { Text("$subject ($count)", fontSize = 12.sp) }
            )
        }
    }
}

@Composable
internal fun HardStartButton(count: Int, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = count > 0,
        colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
    ) {
        Icon(Icons.Default.PlayArrow, contentDescription = null)
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            "ابدأ حل الأسئلة الصعبة ($count)",
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp
        )
    }
}

@Composable
internal fun HardRefreshStatsButton(onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
    ) {
        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text("حدّث نسب حل الطلاب")
    }
}

/** Everything the ready list renders, bundled (detekt caps). */
internal data class HardReadyUi(
    val data: HardQuestionsData,
    val visible: List<HardQuestion>,
    val cohortCount: Int,
    val mineCount: Int,
    val subjectCounts: List<Pair<String, Int>>,
    val sourceFilter: HardSource?,
    val blockFilter: Int?,
    val subjectFilter: String?
)

/** The ready list's callbacks, bundled (detekt caps). */
internal class HardReadyActions(
    val onSource: (HardSource?) -> Unit,
    val onBlock: (Int?) -> Unit,
    val onSubject: (String?) -> Unit,
    val onRefreshStats: () -> Unit,
    val onStartQuiz: (List<HardQuestion>, String) -> Unit
)

internal fun LazyListScope.hardReadyItems(ui: HardReadyUi, actions: HardReadyActions) {
    item { HardHeaderCard(ui.data, ui.cohortCount, ui.mineCount) }
    if (ui.data.hard.isEmpty()) {
        item { HardEmptyCard(ui.data) }
    } else {
        hardFilterItems(ui, actions)
        item {
            HardStartButton(ui.visible.size) {
                actions.onStartQuiz(
                    ui.visible,
                    hardQuizTitle(ui.sourceFilter, ui.blockFilter, ui.subjectFilter)
                )
            }
        }
        if (ui.visible.isEmpty()) {
            item {
                Text(
                    "ما في أسئلة صعبة بهالفلتر — جرّب فلتراً أوسع.",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)
                )
            }
        }
        items(ui.visible, key = { it.candidate.identity }) { item ->
            HardQuestionCard(item) {
                actions.onStartQuiz(listOf(item), "سؤال صعب — ${item.candidate.subject}")
            }
        }
    }
    if (ui.data.cohortStatsAvailable) {
        item { HardRefreshStatsButton(actions.onRefreshStats) }
    }
}

private fun LazyListScope.hardFilterItems(ui: HardReadyUi, actions: HardReadyActions) {
    item {
        HardSourceChips(
            total = ui.data.hard.size,
            cohortCount = ui.cohortCount,
            mineCount = ui.mineCount,
            selected = ui.sourceFilter,
            onSelect = actions.onSource
        )
    }
    item {
        HardBlockChips(
            data = ui.data,
            sourceFilter = ui.sourceFilter,
            selected = ui.blockFilter,
            onSelect = actions.onBlock
        )
    }
    if (ui.subjectCounts.isNotEmpty()) {
        item { HardSubjectChips(ui.subjectCounts, ui.subjectFilter, actions.onSubject) }
    }
}
