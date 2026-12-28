package sy.medpro.watani.ui.reverse

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.ReverseRoundDto
import sy.medpro.watani.ui.SlimBarTitle
import sy.medpro.watani.ui.SlimSubBar
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.brandInk

// Wave 5 cluster 5 batch 5.2: ReverseTrainerScreen's remembered
// state and its pack operations are grouped in
// ReverseTrainerState below; the round list, the three plays
// and the loading/empty branches live in sibling files of this
// package (ReverseRoundList.kt, ReversePlayScreens.kt,
// ReversePlayParts.kt, ReverseTrainerChrome.kt,
// ReverseBestScores.kt). Verbatim moves; behaviour unchanged.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReverseTrainerScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state = remember { ReverseTrainerState(context, scope) }

    LaunchedEffect(Unit) {
        state.loadPack()
    }

    ReverseTrainerPackObservers(state)

    // Back-navigation fix (1.2.22): the system back button steps
    // exactly like the top-bar back (open round → round list →
    // exit); it used to exit the whole trainer in one press.
    BackHandler {
        if (state.currentRound != null) state.currentRound = null else onBack()
    }

    Scaffold(
        topBar = {
            // Slim chrome (1.2.7): 48dp sub-bar instead of the 64dp block.
            SlimSubBar(onBack = { if (state.currentRound != null) state.currentRound = null else onBack() }) {
                SlimBarTitle(state.currentRound?.let { patternLabel(it.pattern) } ?: "اقلبها — التدرّب العكسي")
            }
        }
    ) { padding ->
        ReverseTrainerContent(state = state, modifier = Modifier.fillMaxSize().padding(padding))
    }
}

@Composable
internal fun ReverseRoundPlay(
    round: ReverseRoundDto,
    onFinished: (ReverseRoundDto, Int, Int) -> Unit,
    onExit: () -> Unit,
    onReplay: () -> Unit
) {
    when (round.pattern) {
        ReversePatterns.INTRUDER -> IntruderPlay(round, onFinished, onExit, onReplay)
        ReversePatterns.COMPLETE -> CompletePlay(round, onFinished, onExit, onReplay)
        else -> BuildPlay(round, onFinished, onExit, onReplay)
    }
}

@Composable
internal fun DiagnosisHeader(round: ReverseRoundDto, instruction: String) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(sy.medpro.watani.data.tr("التشخيص"), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
            Text(round.diagnosis ?: "", fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 30.sp, color = brandInk())
            round.diagnosisEn?.let {
                Text(it, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
            }
            round.context?.let {
                Spacer(modifier = Modifier.height(8.dp))
                Text(it, fontSize = 14.sp)
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(sy.medpro.watani.data.tr("الشبيه المستهدف: ${round.pairRival ?: "—"} • ${difficultyLabel(round.difficulty)}"),
                fontSize = 12.sp, fontWeight = FontWeight.Medium
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(instruction, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
internal fun ResultCard(score: Int, max: Int, rating: String?, round: ReverseRoundDto) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(sy.medpro.watani.data.tr("نتيجتك: $score / $max"), fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 30.sp, color = brandInk())
            if (rating != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(rating, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
            round.completePicture?.let {
                Spacer(modifier = Modifier.height(12.dp))
                Text(sy.medpro.watani.data.tr("الصورة المرجعية الكاملة"), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
                Spacer(modifier = Modifier.height(4.dp))
                Text(it, fontSize = 14.sp)
            }
            round.keyRule?.let {
                Spacer(modifier = Modifier.height(12.dp))
                Text(sy.medpro.watani.data.tr("قاعدة التمييز"), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
                Spacer(modifier = Modifier.height(4.dp))
                Text(it, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
internal fun RoundEndButtons(onExit: () -> Unit, onReplay: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        Button(
            shape = MaterialTheme.shapes.medium,
            onClick = onReplay,
            modifier = Modifier.weight(1f).height(48.dp),
            colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary)
        ) { Text(sy.medpro.watani.data.tr("إعادة الجولة"), fontWeight = FontWeight.Bold) }
        OutlinedButton(
            shape = MaterialTheme.shapes.medium,
            onClick = onExit,
            modifier = Modifier.weight(1f).height(48.dp)
        ) { Text(sy.medpro.watani.data.tr("جولة أخرى"), fontWeight = FontWeight.Bold) }
    }
}
