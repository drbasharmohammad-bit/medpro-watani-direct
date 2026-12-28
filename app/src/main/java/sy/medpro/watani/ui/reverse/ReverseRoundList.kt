@file:Suppress("MaxLineLength") // نصوص عربية طويلة

package sy.medpro.watani.ui.reverse

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.ReverseRoundDto
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.brandInk

// Wave 5 cluster 5 batch 5.2: ReverseRoundList split out of
// ReverseTrainerScreen.kt (same package). Its thirteen
// parameters are grouped per plan §3.1 (P): the seven value
// parameters travel in ReverseRoundListState, leaving six
// parameters on the composable. The header, the three filter
// rows and the round card are child composables here — verbatim
// moves; behaviour unchanged.

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReverseRoundList(
    state: ReverseRoundListState,
    callbacks: ReverseRoundListCallbacks
) {
    val rounds = state.rounds
    val systems = remember(rounds) { rounds.mapNotNull { it.systemAr }.distinct().sorted() }
    val filtered = rounds.filter { r ->
        (state.systemFilter == null || r.systemAr == state.systemFilter) &&
            (state.patternFilter == null || r.pattern == state.patternFilter) &&
            (state.difficultyFilter == null || r.difficulty == state.difficultyFilter)
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            ReverseRoundListHeader(
                intruderStreak = state.intruderStreak,
                intruderBestStreak = state.intruderBestStreak,
                onMixed = callbacks.onMixed
            )
        }
        item {
            ReversePatternFilterRow(patternFilter = state.patternFilter, onPatternFilter = callbacks.onPatternFilter)
        }
        item {
            ReverseDifficultyFilterRow(
                difficultyFilter = state.difficultyFilter,
                onDifficultyFilter = callbacks.onDifficultyFilter
            )
        }
        item {
            ReverseSystemFilterRow(
                systems = systems, systemFilter = state.systemFilter,
                onSystemFilter = callbacks.onSystemFilter
            )
        }
        item {
            Text(sy.medpro.watani.data.tr("الجولات (${filtered.size})"), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
        }
        if (filtered.isEmpty()) {
            item {
                Text(sy.medpro.watani.data.tr("لا جولات مطابقة للمرشّحات الحالية."), fontSize = 14.sp)
            }
        }
        // Key includes the index so a future bank with a duplicated or
        // missing round id can never crash the list with a repeated key.
        itemsIndexed(filtered, key = { index, round -> "${round.id ?: "round"}-$index" }) { _, round ->
            ReverseRoundCard(
                round = round,
                best = round.id?.let { state.bestScores[it] },
                onPick = { callbacks.onPick(round) }
            )
        }
    }
}

@Composable
internal fun ReverseRoundListHeader(intruderStreak: Int, intruderBestStreak: Int, onMixed: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(sy.medpro.watani.data.tr("يُعرض التشخيص جاهزًا — ومهمّتك أن تبني صورته السريرية بنفسك: ما الذي يجب أن تجده عند هذا المريض، وما الذي ينقض التشخيص؟"),
                fontSize = 14.sp
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(sy.medpro.watani.data.tr("سلسلة «اطرِد الدخيل» الحالية: $intruderStreak • أفضل سلسلة: $intruderBestStreak"),
                fontSize = 13.sp, fontWeight = FontWeight.Bold, color = brandInk()
            )
        }
    }
    Spacer(modifier = Modifier.height(10.dp))
    Button(
        shape = MaterialTheme.shapes.medium,
        onClick = onMixed,
        modifier = Modifier.fillMaxWidth().height(50.dp),
        colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary)
    ) {
        Text(sy.medpro.watani.data.tr("🎲 جولة مختلطة عشوائية"), fontWeight = FontWeight.Bold, fontSize = 16.sp)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReversePatternFilterRow(patternFilter: String?, onPatternFilter: (String?) -> Unit) {
    Text(sy.medpro.watani.data.tr("النمط"), fontWeight = FontWeight.Bold, fontSize = 14.sp)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
        FilterChip(selected = patternFilter == null, onClick = { onPatternFilter(null) }, label = { Text(sy.medpro.watani.data.tr("الكل")) })
        FilterChip(
            selected = patternFilter == ReversePatterns.BUILD,
            onClick = { onPatternFilter(ReversePatterns.BUILD) },
            label = { Text(sy.medpro.watani.data.tr("ركّب الصورة")) }
        )
        FilterChip(
            selected = patternFilter == ReversePatterns.INTRUDER,
            onClick = { onPatternFilter(ReversePatterns.INTRUDER) },
            label = { Text(sy.medpro.watani.data.tr("اطرِد الدخيل")) }
        )
        FilterChip(
            selected = patternFilter == ReversePatterns.COMPLETE,
            onClick = { onPatternFilter(ReversePatterns.COMPLETE) },
            label = { Text(sy.medpro.watani.data.tr("أكمل الناقص")) }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReverseDifficultyFilterRow(difficultyFilter: Int?, onDifficultyFilter: (Int?) -> Unit) {
    Text(sy.medpro.watani.data.tr("الصعوبة"), fontWeight = FontWeight.Bold, fontSize = 14.sp)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
        // 1.2.89: WrapChip لا FilterChip (قصّ الارتفاع الثابت).
        sy.medpro.watani.ui.WrapChip(
            label = sy.medpro.watani.data.tr("الكل"),
            selected = difficultyFilter == null,
            onClick = { onDifficultyFilter(null) }
        )
        listOf(1, 2, DIFFICULTY_HIGH).forEach { level ->
            sy.medpro.watani.ui.WrapChip(
                label = difficultyLabel(level),
                selected = difficultyFilter == level,
                onClick = { onDifficultyFilter(level) }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReverseSystemFilterRow(systems: List<String>, systemFilter: String?, onSystemFilter: (String?) -> Unit) {
    Text(sy.medpro.watani.data.tr("الجهاز / الاختصاص"), fontWeight = FontWeight.Bold, fontSize = 14.sp)
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
    ) {
        FilterChip(selected = systemFilter == null, onClick = { onSystemFilter(null) }, label = { Text(sy.medpro.watani.data.tr("الكل")) })
        systems.forEach { system ->
            FilterChip(
                selected = systemFilter == system,
                onClick = { onSystemFilter(system) },
                label = { Text(system) }
            )
        }
    }
}

@Composable
internal fun ReverseRoundCard(round: ReverseRoundDto, best: Pair<Int, Int>?, onPick: () -> Unit) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth().clickable { onPick() }
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(round.diagnosis ?: "", fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.weight(1f))
                if (best != null && best.second > 0 && best.first >= best.second) {
                    Icon(Icons.Default.Check, contentDescription = sy.medpro.watani.data.tr("مكتملة"), tint = brandInk())
                }
            }
            round.diagnosisEn?.let {
                Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(sy.medpro.watani.data.tr("${patternLabel(round.pattern)} • ${round.systemAr ?: ""} • ${difficultyLabel(round.difficulty)}"),
                fontSize = 13.sp, color = brandInk(), fontWeight = FontWeight.Medium
            )
            round.pairRival?.let {
                Text(sy.medpro.watani.data.tr("الشبيه المستهدف: $it"), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
            }
            if (best != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(sy.medpro.watani.data.tr("أفضل نتيجة: ${best.first}/${best.second}"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
