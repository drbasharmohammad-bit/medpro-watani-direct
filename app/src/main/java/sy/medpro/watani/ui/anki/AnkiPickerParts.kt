package sy.medpro.watani.ui.anki

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ArrowForwardIos
import androidx.compose.material.icons.filled.Style
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.icons.SubjectIcon
import sy.medpro.watani.ui.icons.subjectIconRes
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.isMediumWidth
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.errorInk

@Composable
internal fun AnkiSubjectPicker(
    state: AnkiPickerState,
    onSubjectSelected: (String) -> Unit,
    onMixedSelected: () -> Unit,
    onWrongSelected: () -> Unit,
    onDueSelected: () -> Unit
) {
    val totalCards = state.allCards.size
    val totalUnmastered = state.allCards.count { it.id !in state.mastered }
    // Tablet 1.2.75: hoisted — LazyColumn's scope is not @Composable.
    val mediumWidth = isMediumWidth()
    Column(modifier = Modifier.fillMaxSize()) {
        Text(sy.medpro.watani.data.tr("اختر مادة للمراجعة"), fontWeight = FontWeight.Bold, fontSize = 18.sp, color = brandInk())
        Spacer(modifier = Modifier.height(6.dp))
        Text(sy.medpro.watani.data.tr("اختر مادة لمراجعة بطاقاتها فقط، أو راجع بطاقاتك الخاطئة المحفوظة."),
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
        )
        Spacer(modifier = Modifier.height(16.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                AnkiDueCard(dueCount = state.dueCount, onDueSelected = onDueSelected)
            }
            // Tablet 1.2.75: two subject rows per row at ≥600 dp.
            if (mediumWidth) {
                ankiSubjectGridRows(state, onSubjectSelected)
            } else {
                items(state.subjects) { subject ->
                    AnkiSubjectRow(
                        subject = subject,
                        mastered = state.mastered,
                        dueCount = state.dueCountBySubject[subject.name] ?: 0,
                        onClick = { onSubjectSelected(subject.name) }
                    )
                }
            }
            item {
                AnkiMixedCard(
                    totalCards = totalCards,
                    totalUnmastered = totalUnmastered,
                    onMixedSelected = onMixedSelected
                )
            }
            item {
                AnkiWrongCard(wrongCount = state.wrongCount, onWrongSelected = onWrongSelected)
            }
        }
    }
}

/** The subject rows, two per row at ≥600 dp. */
private fun LazyListScope.ankiSubjectGridRows(state: AnkiPickerState, onSubjectSelected: (String) -> Unit) {
    val rows = state.subjects.chunked(2)
    items(rows, key = { it.first().name }) { row ->
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            row.forEach { subject ->
                Box(modifier = Modifier.weight(1f)) {
                    AnkiSubjectRow(
                        subject = subject,
                        mastered = state.mastered,
                        dueCount = state.dueCountBySubject[subject.name] ?: 0,
                        onClick = { onSubjectSelected(subject.name) }
                    )
                }
            }
            if (row.size == 1) Spacer(modifier = Modifier.weight(1f))
        }
    }
}

@Composable
internal fun AnkiDueCard(dueCount: Int, onDueSelected: () -> Unit) {
    Card(
        onClick = { if (dueCount > 0) onDueSelected() },
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (dueCount > 0) brandInk().copy(alpha = 0.1f) else MaterialTheme.colorScheme.surfaceVariant
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(sy.medpro.watani.data.tr("مستحق اليوم"), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
                Text(sy.medpro.watani.data.tr(if (dueCount > 0) "$dueCount بطاقة حان موعد مراجعتها المجدولة" else "لا بطاقات مستحقة اليوم — راجع لاحقًا"),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }
            if (dueCount > 0) {
                Icon(Icons.Default.ArrowForwardIos, contentDescription = null, tint = brandInk(), modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
internal fun AnkiSubjectRow(
    subject: AnkiSubject,
    mastered: Set<Int>,
    dueCount: Int,
    onClick: () -> Unit
) {
    val subjectCards = subject.topics.flatMap { it.cards }
    val unmasteredCount = subjectCards.count { it.id !in mastered }
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (subjectIconRes(subject.name) != null) {
                SubjectIcon(subject.name, Modifier.size(32.dp))
                Spacer(modifier = Modifier.width(12.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(sy.medpro.watani.data.tr(subject.name), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
                Text(sy.medpro.watani.data.tr("${subjectCards.size} بطاقة • $unmasteredCount غير متقنة" +
                        if (dueCount > 0) " • $dueCount مستحقة اليوم" else ""),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }
            Icon(Icons.Default.ArrowForwardIos, contentDescription = null, tint = brandInk(), modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
internal fun AnkiMixedCard(totalCards: Int, totalUnmastered: Int, onMixedSelected: () -> Unit) {
    Card(
        onClick = onMixedSelected,
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = brandInk().copy(alpha = 0.08f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(sy.medpro.watani.data.tr("الكل (مختلط)"), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
                Text(sy.medpro.watani.data.tr("$totalCards بطاقة • $totalUnmastered غير متقنة"),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }
            Icon(Icons.Default.ArrowForwardIos, contentDescription = null, tint = brandInk(), modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
internal fun AnkiWrongCard(wrongCount: Int, onWrongSelected: () -> Unit) {
    Card(
        onClick = { if (wrongCount > 0) onWrongSelected() },
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (wrongCount > 0) errorInk().copy(alpha = 0.08f) else MaterialTheme.colorScheme.surfaceVariant
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(sy.medpro.watani.data.tr("راجع بطاقاتي الخاطئة"), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = errorInk())
                Text(sy.medpro.watani.data.tr(if (wrongCount > 0) "$wrongCount بطاقة خاطئة بانتظار المراجعة" else "لا توجد بطاقات خاطئة حاليًا"),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }
            if (wrongCount > 0) {
                Icon(Icons.Default.ArrowForwardIos, contentDescription = null, tint = errorInk(), modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
internal fun AnkiFilterBar(
    state: AnkiFilterState,
    onSubjectSelected: (String) -> Unit,
    onTopicSelected: (String) -> Unit
) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AnkiDropdown(
            label = sy.medpro.watani.data.tr("المادة"),
            options = listOf(ANKI_ALL) + state.subjects,
            selected = state.selectedSubject,
            onSelected = onSubjectSelected,
            modifier = Modifier.weight(1f)
        )
        AnkiDropdown(
            label = sy.medpro.watani.data.tr("الموضوع"),
            options = listOf(ANKI_ALL) + state.topics,
            selected = state.selectedTopic,
            onSelected = onTopicSelected,
            modifier = Modifier.weight(1f)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AnkiDropdown(
    label: String,
    options: List<String>,
    selected: String,
    onSelected: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        OutlinedCard(
            onClick = { expanded = true },
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(sy.medpro.watani.data.tr(label), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                    Text(selected, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = brandInk())
            }
        }
        // Plain scrollable Column, not a LazyColumn: a lazy list inside a
        // dropdown menu is the fragile combination on this exact path
        // (subject selection) — the menu measures its popup content
        // loosely, and a lazy list inside it is the one construct that
        // can blow up on some devices. A fixed-height scroll column
        // cannot.
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            Column(
                modifier = Modifier
                    .heightIn(max = 320.dp)
                    .verticalScroll(androidx.compose.foundation.rememberScrollState())
            ) {
                options.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option, fontSize = 14.sp) },
                        onClick = {
                            expanded = false
                            onSelected(option)
                        }
                    )
                }
            }
        }
    }
}

@Composable
internal fun AnkiEmptyState(title: String, message: String) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(24.dp)
        ) {
            Icon(Icons.Default.Style, contentDescription = null, tint = brandInk(), modifier = Modifier.size(64.dp))
            Text(sy.medpro.watani.data.tr(title), fontWeight = FontWeight.Bold, fontSize = 16.sp, textAlign = TextAlign.Center)
            Text(sy.medpro.watani.data.tr(message), fontSize = 13.sp, textAlign = TextAlign.Center)
        }
    }
}

/**
 * Deck switcher (1.2.54): the ready-made rebuilt deck vs the
 * student's own authored cards — both scheduled by FSRS.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DeckSwitcherRow(myCardsMode: Boolean, onSelect: (Boolean) -> Unit) {
    // 1.2.87: FlowRow بعرض طبيعي — «المجموعة الجاهزة» لا تنضغط
    // ولا تلتف أحرفها على الشاشة الضيقة/الخط الكبير.
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        FilterChip(
            selected = !myCardsMode,
            onClick = { onSelect(false) },
            label = { Text(sy.medpro.watani.data.tr("المجموعة الجاهزة"), fontWeight = FontWeight.Bold, maxLines = 1) },
            colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = MaroonPrimary,
                selectedLabelColor = androidx.compose.ui.graphics.Color.White
            )
        )
        FilterChip(
            selected = myCardsMode,
            onClick = { onSelect(true) },
            label = { Text(sy.medpro.watani.data.tr("بطاقاتي"), fontWeight = FontWeight.Bold, maxLines = 1) },
            colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = MaroonPrimary,
                selectedLabelColor = androidx.compose.ui.graphics.Color.White
            )
        )
    }
}
