@file:Suppress("MaxLineLength") // نصوص عربية طويلة

package sy.medpro.watani.ui.ecg

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.EcgEnvelope
import sy.medpro.watani.data.EcgPatternDto
import sy.medpro.watani.data.EcgStripDto
import sy.medpro.watani.ui.isMediumWidth
import sy.medpro.watani.ui.theme.brandInk
import kotlin.random.Random

private const val FLASH_DRAW_WEIGHT_MAX = 6
private const val FLASH_DISTRACTOR_COUNT = 3

internal data class DrillQuestion(
    val strip: EcgStripDto,
    val correct: EcgPatternDto,
    val options: List<EcgPatternDto>
)

private fun buildQuestion(
    envelope: EcgEnvelope,
    store: EcgProgressStore,
    excludeStripIds: Set<String>
): DrillQuestion? {
    val patterns = (envelope.patterns ?: emptyList()).filter { it.id != null }
    val patternsById = patterns.associateBy { it.id }
    val strips = (envelope.strips ?: emptyList()).filter {
        it.patternId != null && patternsById.containsKey(it.patternId)
    }
    val strip = if (strips.isEmpty() || patterns.size < 2) {
        null
    } else {
        // Adaptive weighting: strips of often-missed patterns weigh more.
        val pool = strips.filter { it.id !in excludeStripIds }.ifEmpty { strips }
        val weighted = pool.flatMap { s ->
            val w = store.drawWeight(s.patternId!!).coerceIn(1, FLASH_DRAW_WEIGHT_MAX)
            List(w) { s }
        }
        weighted[Random.nextInt(weighted.size)]
    }
    val correct = strip?.let { patternsById[it.patternId] }
    return if (strip == null || correct == null) {
        null
    } else {
        val sameCategory = patterns.filter { it.id != correct.id && it.category == correct.category }
        val others = patterns.filter { it.id != correct.id && it.category != correct.category }
        val distractors = (sameCategory.shuffled() + others.shuffled()).take(FLASH_DISTRACTOR_COUNT)
        val options = (listOf(correct) + distractors).shuffled()
        DrillQuestion(strip, correct, options)
    }
}

/** Session state of one flash drill (extracted from the screen's
 * local state + local functions, verbatim logic). */
internal class FlashDrillState(
    private val envelope: EcgEnvelope,
    private val store: EcgProgressStore,
    val totalRounds: Int,
    val secondsPerRound: Int
) {
    var round by mutableIntStateOf(0)
    var question by mutableStateOf<DrillQuestion?>(null)
    var usedStripIds by mutableStateOf<Set<String>>(emptySet())
    var secondsLeft by mutableIntStateOf(secondsPerRound)
    var pickedId by mutableStateOf<String?>(null)
    var timedOut by mutableStateOf(false)
    var score by mutableIntStateOf(0)
    var missedPatterns by mutableStateOf<List<EcgPatternDto>>(emptyList())
    var finished by mutableStateOf(false)
    var started by mutableStateOf(false)

    fun nextRound() {
        val q = buildQuestion(envelope, store, usedStripIds)
        if (q == null || round >= totalRounds) {
            finished = true
            store.recordDrillScore(score, totalRounds)
            return
        }
        question = q
        q.strip.id?.let { usedStripIds = usedStripIds + it }
        pickedId = null
        timedOut = false
        secondsLeft = secondsPerRound
    }

    fun answer(patternId: String?) {
        val q = question ?: return
        if (pickedId != null) return
        if (patternId == null) timedOut = true
        pickedId = patternId ?: ""
        val correctId = q.correct.id
        if (patternId != null && patternId == correctId) {
            score++
            correctId?.let { store.recordHit(it) }
        } else {
            correctId?.let {
                store.recordMiss(it)
                if (missedPatterns.none { p -> p.id == it }) {
                    missedPatterns = missedPatterns + q.correct
                }
            }
        }
    }

    fun bestScore(): Int = store.drillBestScore()

    fun restart() {
        round = 0
        score = 0
        missedPatterns = emptyList()
        usedStripIds = emptySet()
        finished = false
        nextRound()
    }

    fun advance() {
        round++
        if (round >= totalRounds) {
            finished = true
            store.recordDrillScore(score, totalRounds)
        } else {
            nextRound()
        }
    }
}

@Composable
internal fun DrillStartPane(onStart: () -> Unit) {
    Text(sy.medpro.watani.data.tr("10 شرائط، لكل شريط 10 ثوانٍ لتلتقط التشخيص من لمحة واحدة. الخيارات الأربعة من عائلة متقاربة — والأنماط التي تخطئ فيها تعود إليك أكثر."),
        fontSize = 14.sp
    )
    Button(onClick = onStart, modifier = Modifier.fillMaxWidth()) { Text(sy.medpro.watani.data.tr("ابدأ التدريب")) }
}

@Composable
internal fun DrillFinishedPane(state: FlashDrillState, onOpenPattern: (String) -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(sy.medpro.watani.data.tr("انتهى التدريب"), fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Text(sy.medpro.watani.data.tr("نتيجتك: ${state.score}/${state.totalRounds} — الأفضل حتى الآن: ${state.bestScore()}/${state.totalRounds}"),
                fontSize = 14.sp
            )
        }
    }
    if (state.missedPatterns.isNotEmpty()) {
        Text(sy.medpro.watani.data.tr("أنماط أخطأت فيها — راجعها:"), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
        state.missedPatterns.forEach { pattern ->
            OutlinedButton(
                onClick = { pattern.id?.let { onOpenPattern(it) } },
                modifier = Modifier.fillMaxWidth()
            ) { Text(pattern.ar ?: pattern.en ?: "نمط") }
        }
    }
    Button(onClick = { state.restart() }, modifier = Modifier.fillMaxWidth()) { Text(sy.medpro.watani.data.tr("جولة جديدة")) }
}

@Composable
internal fun DrillOptionCard(
    option: EcgPatternDto,
    answered: Boolean,
    isCorrect: Boolean,
    isPicked: Boolean,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(enabled = !answered) { onClick() },
        shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(
            containerColor = when {
                !answered -> MaterialTheme.colorScheme.surface
                isCorrect -> MaterialTheme.colorScheme.surfaceVariant
                isPicked -> MaterialTheme.colorScheme.errorContainer
                else -> MaterialTheme.colorScheme.surface
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Text(
            (option.ar ?: option.en ?: "") +
                if (answered && isCorrect) " ✓" else if (answered && isPicked) " ✗" else "",
            modifier = Modifier.padding(13.dp),
            fontSize = 14.sp
        )
    }
}

@Composable
internal fun DrillQuestionPane(state: FlashDrillState, q: DrillQuestion) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(sy.medpro.watani.data.tr("الشريط ${state.round + 1}/${state.totalRounds}"),
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            modifier = Modifier.weight(1f)
        )
        Text(sy.medpro.watani.data.tr(if (state.pickedId == null && !state.timedOut) "⏱ ${state.secondsLeft} ث" else "النقاط: ${state.score}"),
            fontSize = 14.sp,
            color = brandInk(),
            fontWeight = FontWeight.Bold
        )
    }
    LinearProgressIndicator(
        progress = { state.secondsLeft.toFloat() / state.secondsPerRound },
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.primary
    )
    EcgRhythmView(
        strip = q.strip,
        lead = q.strip.rhythmLead(),
        modifier = Modifier.fillMaxWidth().height(120.dp),
        interactive = false
    )
    DrillOptionsGrid(state, q)
    if (state.pickedId != null || state.timedOut) {
        if (state.timedOut) {
            Text(sy.medpro.watani.data.tr("انتهى الوقت — الجواب: ${q.correct.ar ?: ""}"), fontSize = 13.sp, color = brandInk())
        }
        Spacer(Modifier.height(4.dp))
        Button(onClick = { state.advance() }, modifier = Modifier.fillMaxWidth()) {
            Text(sy.medpro.watani.data.tr(if (state.round + 1 >= state.totalRounds) "النتيجة" else "الشريط التالي"))
        }
    }
}

@Composable
internal fun DrillOptionsGrid(state: FlashDrillState, q: DrillQuestion) {
    val optionCard: @Composable (EcgPatternDto) -> Unit = { option ->
        DrillOptionCard(
            option = option,
            answered = state.pickedId != null || state.timedOut,
            isCorrect = option.id == q.correct.id,
            isPicked = state.pickedId == option.id,
            onClick = { state.answer(option.id) }
        )
    }
    // Tablet pass (1.2.5): answer options in two governed
    // columns at >=600 dp window width; stacked below it.
    if (isMediumWidth()) {
        q.options.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { option ->
                    Box(modifier = Modifier.weight(1f)) { optionCard(option) }
                }
                if (pair.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    } else {
        q.options.forEach { option -> optionCard(option) }
    }
}
