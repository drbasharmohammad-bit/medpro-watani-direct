package sy.medpro.watani.ui.dosing

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import sy.medpro.watani.ui.CenteredContent
import sy.medpro.watani.ui.WidthBreakpoints
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.DosingDrillDto
import sy.medpro.watani.data.safeOptionTexts
import sy.medpro.watani.ui.drawer.DrawerScreenScaffold
import sy.medpro.watani.ui.skills.SkillsProgress
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.successInk

/**
 * Dosing drills trainer (build 1.2.6) — Tools tile «مدرب الجرعات».
 * Content = dosing_drills.json (20 sourced drug/dose/route drills),
 * loaded exactly like osce.json: downloaded section first, manifest +
 * downloadSection on first use, bundled sample as the last fallback —
 * fully offline afterwards. A session walks the pack as scenario
 * cards with instant verdicts, the sourced explanation and the source
 * line; per-drill miss counts persist locally (SkillsProgress) and
 * feed the «أدويتي الضعيفة» review list. Session scoring is the pure
 * DosingScoring core.
 */
@Composable
fun DosingDrillsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val loadState = remember { DosingLoadState() }
    val session = remember { DosingSessionState() }

    DosingFinishedEffect(session.finished, context)
    LaunchedEffect(Unit) { loadState.load(context) }
    DosingPackEffects(loadState, context)

    fun goBack() {
        if (session.inSession) {
            session.inSession = false
            session.finished = false
        } else {
            onBack()
        }
    }
    BackHandler { goBack() }

    DrawerScreenScaffold(title = sy.medpro.watani.data.tr("مدرب الجرعات"), onBack = { goBack() }) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(padding)
        ) {
            CenteredContent(maxWidth = WidthBreakpoints.READING_MAX) {
                DosingScreenBody(loadState, session, context, coroutineScope)
            }
        }
    }
}

@Composable
internal fun DosingHome(
    drills: List<DosingDrillDto>,
    onStartAll: () -> Unit,
    onStartWeak: (Set<String>) -> Unit
) {
    val context = LocalContext.current
    val changes by SkillsProgress.changes.collectAsStateWithLifecycle()
    val weakIds = remember(changes, drills) {
        SkillsProgress.weakDrillIds(context, drills.mapNotNull { it.id })
    }
    val weakDrills = remember(weakIds, drills) { drills.filter { (it.id ?: "") in weakIds } }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item { DosingHomeHero() }
        item {
            Button(
                onClick = onStartAll,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                shape = MaterialTheme.shapes.medium
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(sy.medpro.watani.data.tr("بدء جلسة كاملة (${drills.size} تدريبًا)"), fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
        }
        if (weakDrills.isNotEmpty()) {
            item {
                Text(sy.medpro.watani.data.tr("أدويتي الضعيفة — أخطأت فيها من قبل:"), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
            }
            items(weakDrills, key = { it.id ?: it.drug ?: "" }) { drill ->
                val misses = remember(changes, drill.id) {
                    drill.id?.let { SkillsProgress.drillMissCount(context, it) } ?: 0
                }
                DosingWeakRow(drill, misses)
            }
            item {
                OutlinedButton(
                    onClick = { onStartWeak(weakIds.toSet()) },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Text(sy.medpro.watani.data.tr("مراجعة الأدوية الضعيفة فقط"), fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

internal fun formatWeight(weightKg: Double?): String {
    if (weightKg == null) return ""
    return if (weightKg % 1.0 == 0.0) weightKg.toInt().toString() else weightKg.toString()
}

@Composable
internal fun DosingDrillCard(
    state: DosingDrillState,
    onChoose: (Int) -> Unit,
    onNext: () -> Unit
) {
    val drill = state.drill
    // Crash fix 1.2.75 (Bug 1): a null option element injected
    // by Moshi would crash the option row's Text() — null -> ""
    // (indices preserved, the positional correctIndex still fits).
    val options = safeOptionTexts(drill.options)
    val correctIndex = drill.correctIndex ?: -1
    val answered = state.chosen != null

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item { DosingDrillHeader(state) }
        item { DosingScenarioCard(drill) }
        if (!drill.focusAr.isNullOrBlank()) {
            item {
                Text(drill.focusAr, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
            }
        }
        items(options.size) { idx ->
            DosingOptionCard(
                text = options[idx],
                isChosen = state.chosen == idx,
                isCorrect = idx == correctIndex,
                answered = answered,
                onClick = { onChoose(idx) }
            )
        }
        if (answered) {
            item {
                DosingVerdictCard(
                    drill = drill,
                    wasCorrect = state.chosen == correctIndex,
                    correctText = options.getOrNull(correctIndex) ?: ""
                )
            }
            item { DosingNextButton(isLast = state.position >= state.total, onNext = onNext) }
        }
    }
}

@Composable
internal fun DosingSessionResult(
    score: DosingSessionScore,
    drillsById: Map<String, DosingDrillDto>,
    onRestart: () -> Unit,
    onHome: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item { DosingResultHero(score) }
        if (score.missedDrillIds.isNotEmpty()) {
            item {
                Text(sy.medpro.watani.data.tr("أدوية أخطأت فيها بهذه الجلسة:"), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
            }
            items(score.missedDrillIds, key = { it }) { id ->
                DosingMissedRow(drillsById[id], id)
            }
        } else if (score.total > 0) {
            item {
                Text(sy.medpro.watani.data.tr("جلسة كاملة بلا أخطاء — أحسنت."), fontWeight = FontWeight.Bold, fontSize = 14.sp, color = successInk())
            }
        }
        item {
            Spacer(modifier = Modifier.height(6.dp))
            Button(
                onClick = onRestart,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                shape = MaterialTheme.shapes.medium
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(sy.medpro.watani.data.tr("جلسة جديدة"), fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                onClick = onHome,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = MaterialTheme.shapes.medium
            ) {
                Text(sy.medpro.watani.data.tr("العودة لبداية المدرب"), fontWeight = FontWeight.Bold)
            }
        }
    }
}
