package sy.medpro.watani.ui.girls

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import sy.medpro.watani.ui.library.LibColors
import sy.medpro.watani.ui.theme.brandInk

/**
 * Guided breathing (self-care corner, 1.2.75): 2–3 minutes, 10
 * cycles of inhale 4 s → hold 4 s → exhale 6 s (140 seconds total).
 * A growing/shrinking circle paces the breath; no sound, no
 * network, nothing leaves the phone.
 */
/** Inhale / hold / exhale durations (seconds) of one breathing
 * cycle, and the circle's growth at full inhale. */
private const val BREATH_INHALE_SECONDS: Int = 4
private const val BREATH_HOLD_SECONDS: Int = 4
private const val BREATH_EXHALE_SECONDS: Int = 6
private const val BREATH_GROW_SCALE: Float = 1.3f

private enum class BreathPhase(val label: String, val seconds: Int, val targetScale: Float) {
    INHALE("شهيق…", BREATH_INHALE_SECONDS, BREATH_GROW_SCALE),
    HOLD("احبسي…", BREATH_HOLD_SECONDS, BREATH_GROW_SCALE),
    EXHALE("زفير…", BREATH_EXHALE_SECONDS, 1.0f)
}

private const val BREATH_CYCLES = 10
private const val TICK_MILLIS = 1000L

@Composable
internal fun SelfCareBreathingSection() {
    val state = remember { BreathingState() }
    LaunchedEffect(state.running) {
        while (state.running) {
            delay(TICK_MILLIS)
            state.tick()
        }
    }
    SelfCareSection(title = sy.medpro.watani.data.tr("تمرين التنفس — دقيقتان ونصف")) {
        BreathingContent(state = state)
    }
}

/** Mutable state for one breathing session; kept in remember by the
 * section so the ticker and the controls share one source of truth. */
private class BreathingState {
    var running by mutableStateOf(false)
    var done by mutableStateOf(false)
    var cycle by mutableIntStateOf(0)
    var phase by mutableStateOf(BreathPhase.INHALE)
    var secondsLeft by mutableIntStateOf(BreathPhase.INHALE.seconds)

    val totalSeconds: Int = BREATH_CYCLES * BreathPhase.entries.sumOf { it.seconds }
    val progress: Float
        get() = (breathElapsedSeconds(cycle, phase, secondsLeft).toFloat() / totalSeconds)
            .coerceIn(0f, 1f)

    fun tick() {
        if (secondsLeft > 1) {
            secondsLeft--
        } else {
            val next = nextBreathStep(phase, cycle)
            if (next == null) {
                running = false
                done = true
            } else {
                phase = next.first
                cycle = next.second
                secondsLeft = next.first.seconds
            }
        }
    }

    fun toggle() {
        if (done) reset()
        running = !running
    }

    fun reset() {
        running = false
        done = false
        cycle = 0
        phase = BreathPhase.INHALE
        secondsLeft = BreathPhase.INHALE.seconds
    }
}

@Composable
private fun BreathingContent(state: BreathingState) {
    Text(text = sy.medpro.watani.data.tr("10 دورات: شهيق 4 ثوانٍ، حبس 4، زفير 6. تنفس بطيء يهدئ ضربات قلبك قبل الدراسة أو الامتحان."),
        fontSize = 13.sp,
        lineHeight = 19.sp,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
    )
    Spacer(modifier = Modifier.height(16.dp))
    BreathingCircle(phase = state.phase, running = state.running, secondsLeft = state.secondsLeft, done = state.done)
    Spacer(modifier = Modifier.height(12.dp))
    LinearProgressIndicator(
        progress = { state.progress },
        modifier = Modifier.fillMaxWidth(),
        color = LibColors.Maroon
    )
    Spacer(modifier = Modifier.height(6.dp))
    Text(text = sy.medpro.watani.data.tr(if (state.done) "أحسنتِ — انتهى التمرين" else "الدورة ${minOf(state.cycle + 1, BREATH_CYCLES)} من $BREATH_CYCLES"),
        fontSize = 12.sp,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
    )
    Spacer(modifier = Modifier.height(12.dp))
    BreathingControls(
        running = state.running,
        done = state.done,
        onToggle = { state.toggle() },
        onReset = { state.reset() }
    )
}

/** Seconds elapsed in the exercise, for the progress bar. */
private fun breathElapsedSeconds(cycle: Int, phase: BreathPhase, secondsLeft: Int): Int {
    val perCycle = BreathPhase.entries.sumOf { it.seconds }
    val priorPhases = BreathPhase.entries.takeWhile { it != phase }.sumOf { it.seconds }
    return cycle * perCycle + priorPhases + (phase.seconds - secondsLeft)
}

@Composable
private fun BreathingControls(
    running: Boolean,
    done: Boolean,
    onToggle: () -> Unit,
    onReset: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Button(
            onClick = onToggle,
            colors = ButtonDefaults.buttonColors(containerColor = LibColors.Maroon),
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
        ) {
            Text(text = sy.medpro.watani.data.tr(if (running) "إيقاف مؤقت" else if (done) "إعادة التمرين" else "ابدئي التمرين"),
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
            )
        }
        OutlinedButton(
            onClick = onReset,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.heightIn(min = 48.dp)
        ) {
            Text(sy.medpro.watani.data.tr("إعادة ضبط"), fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
    }
}

/** Next (phase, cycle) after the current phase ends; null when the
 * 10 cycles are complete. */
private fun nextBreathStep(
    phase: BreathPhase,
    cycle: Int
): Pair<BreathPhase, Int>? = when (phase) {
    BreathPhase.INHALE -> BreathPhase.HOLD to cycle
    BreathPhase.HOLD -> BreathPhase.EXHALE to cycle
    BreathPhase.EXHALE -> if (cycle + 1 >= BREATH_CYCLES) null
    else BreathPhase.INHALE to cycle + 1
}

@Composable
private fun BreathingCircle(
    phase: BreathPhase,
    running: Boolean,
    secondsLeft: Int,
    done: Boolean
) {
    val targetScale = if (!running && !done) 1.0f else phase.targetScale
    val scale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = tween(durationMillis = (phase.seconds * TICK_MILLIS).toInt()),
        label = sy.medpro.watani.data.tr("breath-scale")
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(150.dp)
                .scale(scale)
                .clip(CircleShape)
                .background(LibColors.Maroon.copy(alpha = 0.16f))
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(text = sy.medpro.watani.data.tr(if (done) "انتهى" else phase.label),
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = brandInk()
                )
                Text(text = sy.medpro.watani.data.tr(if (done) "" else "$secondsLeft"),
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    color = brandInk()
                )
            }
        }
    }
}
