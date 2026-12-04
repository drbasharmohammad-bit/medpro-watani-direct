package sy.medpro.watani.ui.mistakes

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.MistakeEntry
import sy.medpro.watani.data.MistakesBank
import sy.medpro.watani.data.MistakesSrs
import sy.medpro.watani.data.getCorrectIndices
import sy.medpro.watani.ui.quiz.QuestionCard
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.errorInk
import sy.medpro.watani.ui.theme.lineColor
import sy.medpro.watani.ui.theme.successInk

/** Batch 5.6 extraction from MistakesBankScreen.kt: the screen's
 * state holder and its session/deck panes, verbatim logic. */

internal class MistakesBankScreenState {
    var entries by mutableStateOf<List<MistakeEntry>>(emptyList())
    var subjectFilter by mutableStateOf<String?>(null)
    var showMastered by mutableStateOf(false)
    var showClearDialog by mutableStateOf(false)
    var sessionItems by mutableStateOf<List<MistakeEntry>?>(null)
    var sessionAnswers by mutableStateOf(mapOf<String, Int>())
    var autoReviewConsumed by mutableStateOf(false)

    val active: List<MistakeEntry> get() = entries.filter { !it.mastered }
    val mastered: List<MistakeEntry> get() = entries.filter { it.mastered }

    fun dueCount(now: Long): Int = active.count { MistakesSrs.isDue(it, now) }

    val subjects: List<Pair<String, Int>>
        get() = active.groupBy { it.subject }.entries
            .map { it.key to it.value.size }
            .sortedByDescending { it.second }

    val visibleDeck: List<MistakeEntry>
        get() {
            val scoped = if (subjectFilter == null) active else active.filter { it.subject == subjectFilter }
            return scoped.sortedWith(compareBy({ it.dueAt }, { -it.lastWrongAt }))
        }

    fun startSession(items: List<MistakeEntry>) {
        if (items.isEmpty()) return
        sessionItems = items
        sessionAnswers = emptyMap()
    }

    fun answer(context: android.content.Context, entry: MistakeEntry, optIdx: Int, correctIndices: List<Int>) {
        if (sessionAnswers[entry.key] == null && correctIndices.isNotEmpty()) {
            sessionAnswers = sessionAnswers + (entry.key to optIdx)
            MistakesBank.recordReviewResult(
                context = context,
                key = entry.key,
                correct = correctIndices.contains(optIdx)
            )
        }
    }
}

@Composable
internal fun MistakesSessionPane(state: MistakesBankScreenState, padding: PaddingValues) {
    val context = LocalContext.current
    val items = state.sessionItems ?: return
    val sessionAnswers = state.sessionAnswers
    val answeredCount = items.count { sessionAnswers.containsKey(it.key) }
    val correctCount = items.count { entry ->
        val sel = sessionAnswers[entry.key] ?: return@count false
        getCorrectIndices(entry.toDto(), entry.options).contains(sel)
    }
    val finished = answeredCount == items.size && items.isNotEmpty()
    // بوابة الأدوات (1.2.54): إنهاء جلسة مراجعة أخطاء كاملة =
    // استخدام واحد لبنك أخطائي.
    LaunchedEffect(finished) {
        if (finished) {
            sy.medpro.watani.data.ToolUsageStore.recordUse(context, "mistakes_bank")
        }
    }
    Column(modifier = Modifier.fillMaxSize().padding(padding)) {
        MistakesSessionHeader(state, finished, correctCount, answeredCount, items.size)
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            itemsIndexed(items, key = { _, e -> e.key }) { index, entry ->
                val dto = androidx.compose.runtime.remember(entry.key) { entry.toDto() }
                val correctIndices = androidx.compose.runtime.remember(entry.key) { getCorrectIndices(dto, entry.options) }
                val selected = sessionAnswers[entry.key]
                QuestionCard(
                    questionNumber = index + 1,
                    question = dto,
                    options = entry.options,
                    ltr = entry.ltr,
                    selectedOption = selected,
                    correctIndices = correctIndices,
                    isAnswered = selected != null,
                    subjectLabel = entry.subject,
                    onOptionSelected = { optIdx -> state.answer(context, entry, optIdx, correctIndices) }
                )
            }
        }
    }
}

@Composable
internal fun MistakesEmptyPane(padding: PaddingValues, onBack: () -> Unit) {
    Box(
        modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(shape = CircleShape, color = brandInk().copy(alpha = 0.12f), modifier = Modifier.size(96.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = brandInk(), modifier = Modifier.size(48.dp))
                }
            }
            Text("لا توجد أخطاء مسجلة حالياً.", fontWeight = FontWeight.Bold, fontSize = 17.sp, textAlign = TextAlign.Center)
            Text(
                "أي سؤال تخطئ فيه بأي بنك (البنك، الإنجليزي، دورات الجامعات، UWorld، التحدي اليومي، المحاكاة) " +
                    "سيُحفظ هنا تلقائياً لتراجعه بجدولة متباعدة حتى تتقنه — كل ذلك على جهازك وبدون إنترنت.",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                textAlign = TextAlign.Center
            )
            Button(
                onClick = onBack,
                colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.height(48.dp)
            ) { Text("عودة") }
        }
    }
}

@Composable
internal fun MistakesDeckPane(state: MistakesBankScreenState, padding: PaddingValues, now: Long) {
    val context = LocalContext.current
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 16.dp)
    ) {
        mistakesDeckStatsItem(state, now)
        mistakesDeckTrainItem(state, context)
        mistakesSubjectChipsItem(state)
        items(state.visibleDeck, key = { it.key }) { entry ->
            MistakeDeckCard(state, entry, now)
        }
        mistakesMasteredItems(state)
        item {
            TextButton(
                onClick = { state.showClearDialog = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Delete, contentDescription = null, tint = errorInk(), modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("مسح بنك الأخطاء", color = errorInk(), fontSize = 13.sp)
            }
        }
    }
}

internal fun androidx.compose.foundation.lazy.LazyListScope.mistakesDeckStatsItem(state: MistakesBankScreenState, now: Long) {
    item {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaroonPrimary),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                StatColumn("أخطاء نشطة", state.active.size.toString())
                StatColumn("مستحقة اليوم", state.dueCount(now).toString())
                StatColumn("أتقنتها", state.mastered.size.toString())
            }
        }
    }
}

internal fun androidx.compose.foundation.lazy.LazyListScope.mistakesDeckTrainItem(state: MistakesBankScreenState, context: android.content.Context) {
    item {
        Button(
            onClick = {
                state.startSession(
                    MistakesBank.sessionQueue(
                        context = context,
                        subject = state.subjectFilter
                    )
                )
            },
            enabled = state.active.isNotEmpty(),
            colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth().height(50.dp)
        ) {
            Icon(Icons.Default.PlayArrow, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("درّبني الآن", fontWeight = FontWeight.Bold, fontSize = 15.sp)
        }
    }
}

internal fun androidx.compose.foundation.lazy.LazyListScope.mistakesSubjectChipsItem(state: MistakesBankScreenState) {
    val subjects = state.subjects
    if (subjects.isNotEmpty()) {
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = state.subjectFilter == null,
                        onClick = { state.subjectFilter = null },
                        label = { Text("الكل (${state.active.size})", fontSize = 12.sp) }
                    )
                }
                items(subjects, key = { it.first }) { (subject, count) ->
                    FilterChip(
                        selected = state.subjectFilter == subject,
                        onClick = { state.subjectFilter = if (state.subjectFilter == subject) null else subject },
                        label = { Text("$subject ($count)", fontSize = 12.sp) }
                    )
                }
            }
        }
    }
}

internal fun androidx.compose.foundation.lazy.LazyListScope.mistakesMasteredItems(state: MistakesBankScreenState) {
    if (state.mastered.isNotEmpty()) {
        item {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, successInk().copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth().clickable { state.showMastered = !state.showMastered }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = successInk(), modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        "أتقنتها (${state.mastered.size}) — اضغط ${if (state.showMastered) "للإخفاء" else "للعرض"}",
                        fontWeight = FontWeight.Bold, fontSize = 13.sp, color = successInk()
                    )
                }
            }
        }
        if (state.showMastered) {
            items(state.mastered, key = { "m_${it.key}" }) { entry ->
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            entry.stem,
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "${entry.subject} • ${bankLabel(entry.bank)}",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun MistakeDeckCard(state: MistakesBankScreenState, entry: MistakeEntry, now: Long) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, lineColor()),
        modifier = Modifier.fillMaxWidth().clickable { state.startSession(listOf(entry)) }
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                entry.stem,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "${entry.subject} • ${bankLabel(entry.bank)}",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
                Text(
                    dueLabel(entry, now),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (MistakesSrs.isDue(entry, now)) errorInk() else brandInk()
                )
            }
            if (entry.wrongCount > 1) {
                Text(
                    "أخطأت في هذا السؤال ${entry.wrongCount} مرات",
                    fontSize = 11.sp,
                    color = errorInk()
                )
            }
        }
    }
}

@Composable
internal fun MistakesSessionHeader(state: MistakesBankScreenState, finished: Boolean, correctCount: Int, answeredCount: Int, totalCount: Int) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, lineColor()),
        modifier = Modifier.fillMaxWidth().padding(16.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    if (finished) "انتهت الجلسة: $correctCount صحيحة من $totalCount"
                    else "جلسة تدريب الأخطاء: أجبت عن $answeredCount من $totalCount",
                    fontWeight = FontWeight.Bold, fontSize = 14.sp, color = brandInk()
                )
                TextButton(onClick = { state.sessionItems = null }) {
                    Text(if (finished) "عودة للبنك" else "إنهاء الجلسة", fontSize = 13.sp)
                }
            }
            if (finished) {
                Text(
                    "الأخطاء المتكررة عادت لجدولتها بعد يوم، والصحيحة تقدّمت بفواصل أطول (3 ثم 7 ثم 21 يومًا) حتى الإتقان.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
            }
        }
    }
}
