package sy.medpro.watani.ui.davidson

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.MaterialTheme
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
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.screenBackdrop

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
    var reloadTick by remember(lang) { mutableStateOf(0) }
    LaunchedEffect(lang, reloadTick) {
        pool = null
        val loaded = withContext(Dispatchers.IO) {
            DavidsonAccess.cumulativePool(store.loadTrackUnits(lang), store.doneUnits(lang))
        }
        pool = loaded
    }
    Column(modifier = Modifier.fillMaxSize().background(screenBackdrop())) {
        DavStudyHeader(title = strings.cumulativeTile, onBack = onBack)
        val loaded = pool
        when {
            loaded == null -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = brandInk())
            }
            loaded.isEmpty() -> DavRetryBlock(strings.cumulativeEmpty, strings.retry) { reloadTick++ }
            else -> DavCumulativeBody(
                pool = loaded,
                strings = strings,
                seed = seed,
                onRegenerate = { seed = System.currentTimeMillis() }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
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
            Text(strings.cumulativeIntro, fontSize = 13.sp, color = davMuted())
        }
        itemsIndexed(questions) { qi, q ->
            Column {
                Text(q.stem.orEmpty(), fontWeight = FontWeight.Medium, fontSize = 15.sp, color = davInk())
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
                        color = davInk()
                    )
                }
            }
        }
        item {
            // 1.2.87: FlowRow — زرا التصحيح/المجموعة الجديدة يلتفان بدل الانضغاط.
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(onClick = {
                    val correct = DavidsonAccess.gradeExitTest(questions, chosen)
                    val pct = DavidsonAccess.exitScorePercent(correct, questions.size)
                    result = correct.toString() + "/" + questions.size + " (" + pct + "%)"
                }) { Text(strings.cumulativeGrade, maxLines = 1) }
                Button(onClick = onRegenerate) { Text(strings.cumulativeRegen, maxLines = 1) }
            }
            val r = result
            if (r != null) {
                Spacer(Modifier.height(8.dp))
                Text(r, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = brandInk())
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
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                strings.cumulativeTile,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = brandInk()
            )
            Spacer(Modifier.height(2.dp))
            Text(strings.cumulativeSub(doneCount), fontSize = 13.sp, color = davMuted())
        }
    }
}
