package sy.medpro.watani.ui.davidson

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import sy.medpro.watani.data.DavidsonAccess
import sy.medpro.watani.data.DavidsonExitQuestionDto
import sy.medpro.watani.data.DavidsonStore
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.RoseBackground
import sy.medpro.watani.ui.theme.RoseSurface
import sy.medpro.watani.ui.theme.TextPrimary
import sy.medpro.watani.ui.theme.TextSecondary

/**
 * Build 1.2.58, proposal 11 — the cumulative test: a mixed
 * set generated from the exit tests of the chapters the
 * student has COMPLETED only (a chapter counts as done when
 * its exit test was passed). It appears on the track home
 * once at least one chapter is done, and every open — and
 * every «new set» — regenerates the mix from that same
 * pool. No question ever comes from outside the chapters'
 * own exit tests. In this one-chapter sample the pool is
 * chapter 27's exit test; the mechanism is complete, and
 * the mixing becomes cross-chapter as more chapters are
 * produced.
 */
@Composable
fun DavidsonCumulativeScreen(store: DavidsonStore, lang: String, onBack: () -> Unit) {
    val strings = remember(lang) { DavStrings(lang) }
    var pool by remember(lang) { mutableStateOf<List<DavidsonExitQuestionDto>?>(null) }
    var seed by remember(lang) { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(lang) {
        val loaded = withContext(Dispatchers.IO) {
            DavidsonAccess.cumulativePool(store.loadTrackUnits(lang), store.doneUnits(lang))
        }
        pool = loaded
    }
    Column(modifier = Modifier.fillMaxSize().background(RoseBackground)) {
        DavStudyHeader(title = strings.cumulativeTile, onBack = onBack)
        val loaded = pool
        when {
            loaded == null -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = MaroonPrimary)
            }
            loaded.isEmpty() -> Text(
                strings.cumulativeEmpty,
                modifier = Modifier.padding(16.dp),
                color = TextPrimary
            )
            else -> DavCumulativeBody(
                pool = loaded,
                strings = strings,
                seed = seed,
                onRegenerate = { seed = System.currentTimeMillis() }
            )
        }
    }
}

@Composable
private fun DavCumulativeBody(
    pool: List<DavidsonExitQuestionDto>,
    strings: DavStrings,
    seed: Long,
    onRegenerate: () -> Unit
) {
    val questions = remember(pool, seed) { DavidsonAccess.cumulativeSample(pool, seed) }
    var chosen by remember(seed) { mutableStateOf<List<Int?>>(List(questions.size) { null }) }
    var result by remember(seed) { mutableStateOf<String?>(null) }
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(strings.cumulativeIntro, fontSize = 13.sp, color = TextSecondary)
        }
        itemsIndexed(questions) { qi, q ->
            Column {
                Text(q.stem.orEmpty(), fontWeight = FontWeight.Medium, fontSize = 15.sp, color = TextPrimary)
                Spacer(Modifier.height(6.dp))
                q.options.orEmpty().forEachIndexed { oi, option ->
                    Text(
                        (if (chosen[qi] == oi) "◉ " else "○ ") + option,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                chosen = chosen.toMutableList().also { it[qi] = oi }
                            }
                            .padding(vertical = 6.dp),
                        fontSize = 14.sp,
                        color = TextPrimary
                    )
                }
            }
        }
        item {
            Row {
                Button(onClick = {
                    val correct = DavidsonAccess.gradeExitTest(questions, chosen)
                    val pct = DavidsonAccess.exitScorePercent(correct, questions.size)
                    result = correct.toString() + "/" + questions.size + " (" + pct + "%)"
                }) { Text(strings.cumulativeGrade) }
                Spacer(Modifier.width(10.dp))
                Button(onClick = onRegenerate) { Text(strings.cumulativeRegen) }
            }
            val r = result
            if (r != null) {
                Spacer(Modifier.height(8.dp))
                Text(r, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = MaroonPrimary)
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

/** The track-home entry card, shown only once at least one
 * chapter is completed. */
@Composable
fun DavCumulativeCard(strings: DavStrings, doneCount: Int, onOpen: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable { onOpen() },
        colors = CardDefaults.cardColors(containerColor = RoseSurface)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                strings.cumulativeTile,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = MaroonPrimary
            )
            Spacer(Modifier.height(2.dp))
            Text(strings.cumulativeSub(doneCount), fontSize = 13.sp, color = TextSecondary)
        }
    }
}
