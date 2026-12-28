package sy.medpro.watani.ui.girls

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import sy.medpro.watani.ui.library.LibColors

/**
 * Quick stretching + eye rest (self-care corner, 1.2.75).
 *
 * Stretching: five neck/back moves, tapped done for today. Eye rest:
 * the 20-20-20 rule — every 20 minutes of study, look at something
 * 20 feet away for 20 seconds; the button runs a 20-second timer and
 * records the session.
 */
private data class StretchMove(val id: String, val title: String, val detail: String)

private val STRETCH_MOVES = listOf(
    StretchMove("neck-side", "إمالة الرقبة يميناً ويساراً", "10 ثوانٍ لكل جهة، ببطء"),
    StretchMove("shoulders", "تدوير الكتفين للخلف", "10 مرات، بحركة واسعة"),
    StretchMove("back-up", "تمدد الظهر للأعلى", "ذراعان ممدودتان 15 ثانية"),
    StretchMove("cat-cow", "تمدد القطة والجمل للظهر", "5 مرات، مع التنفس"),
    StretchMove("chest", "تمدد الصدر", "يدان خلف الظهر 15 ثانية")
)

private const val EYE_REST_SECONDS = 20
private const val EYE_REST_TICK_MILLIS = 1000L

@Composable
internal fun SelfCareBodySection() {
    StretchSection()
    Spacer(modifier = Modifier.height(12.dp))
    EyeRestSection()
}

@Composable
private fun StretchSection() {
    val context = LocalContext.current
    val changes by SelfCareJournalStore.changes.collectAsStateWithLifecycle()
    val today = rememberTodayDate()
    val doneMoves = remember(changes, today) { SelfCareJournalStore.stretchDoneToday(context, today) }

    SelfCareSection(title = sy.medpro.watani.data.tr("تمدد سريع — الرقبة والظهر")) {
        STRETCH_MOVES.forEach { move ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = move.id in doneMoves,
                    onCheckedChange = { SelfCareJournalStore.toggleStretchMove(context, today, move.id) }
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = sy.medpro.watani.data.tr(move.title),
                        fontSize = 14.sp,
                        fontWeight = if (move.id in doneMoves) FontWeight.Normal else FontWeight.Bold,
                        color = if (move.id in doneMoves) {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                    )
                    Text(
                        text = move.detail,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                    )
                }
            }
        }
    }
}

@Composable
private fun EyeRestSection() {
    val context = LocalContext.current
    val changes by SelfCareJournalStore.changes.collectAsStateWithLifecycle()
    val today = rememberTodayDate()
    val eyeCount = remember(changes, today) { SelfCareJournalStore.eyeRestCountToday(context, today) }
    var eyeRunning by remember { mutableStateOf(false) }
    var eyeSecondsLeft by remember { mutableIntStateOf(EYE_REST_SECONDS) }

    LaunchedEffect(eyeRunning) {
        while (eyeRunning) {
            delay(EYE_REST_TICK_MILLIS)
            if (eyeSecondsLeft > 1) {
                eyeSecondsLeft--
            } else {
                eyeRunning = false
                eyeSecondsLeft = EYE_REST_SECONDS
                SelfCareJournalStore.recordEyeRest(context, today)
            }
        }
    }

    SelfCareSection(title = sy.medpro.watani.data.tr("راحة العينين — قاعدة 20-20-20")) {
        Text(text = sy.medpro.watani.data.tr("كل 20 دقيقة دراسة، انظري إلى شيء بعيد (6 أمتار) لمدة 20 ثانية. جلسات اليوم: $eyeCount."),
            fontSize = 13.sp,
            lineHeight = 20.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
        )
        Spacer(modifier = Modifier.height(10.dp))
        EyeRestButton(
            running = eyeRunning,
            secondsLeft = eyeSecondsLeft,
            onStart = {
                eyeSecondsLeft = EYE_REST_SECONDS
                eyeRunning = true
            }
        )
        if (eyeRunning) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(text = sy.medpro.watani.data.tr("أرخي عينيك وانظري من النافذة أو إلى أبعد نقطة في الغرفة."),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
            )
        }
    }
}

@Composable
private fun EyeRestButton(running: Boolean, secondsLeft: Int, onStart: () -> Unit) {
    Button(
        onClick = { if (!running) onStart() },
        enabled = !running,
        colors = ButtonDefaults.buttonColors(containerColor = LibColors.Maroon),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth().height(48.dp)
    ) {
        Text(text = sy.medpro.watani.data.tr(if (running) "انظري بعيداً… $secondsLeft" else "ابدئي استراحة 20 ثانية"),
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp
        )
    }
}
