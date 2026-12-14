@file:Suppress("MagicNumber", "LongMethod", "CyclomaticComplexMethod")

package sy.medpro.watani.ui.mascot

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import sy.medpro.watani.ui.library.LibCard
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.systemReduceMotion
import sy.medpro.watani.ui.theme.wataniGirlTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Today as an epoch day, via the same yyyy-MM-dd the vault stores. */
internal fun todayEpochDay(nowMs: Long = System.currentTimeMillis()): Long {
    val formatted = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(nowMs))
    return CatMascotBrain.parseEpochDay(formatted) ?: 0L
}

/** Shared ميدو home state: enabled, colour, motion, girl mode. */
private data class MeedoHomeState(
    val enabled: Boolean,
    val color: CatColor,
    val reduceMotion: Boolean,
    val girl: Boolean
)

@Composable
private fun rememberMeedoHomeState(): MeedoHomeState {
    val context = LocalContext.current
    LaunchedEffect(Unit) { CatMascotPrefs.ensureLoaded(context) }
    val enabled by CatMascotPrefs.enabled.collectAsState()
    val color by CatMascotPrefs.color.collectAsState()
    val reduceOverride by CatMascotPrefs.reduceMotionOverride.collectAsState()
    return MeedoHomeState(
        enabled = enabled,
        color = color,
        reduceMotion = reduceOverride || systemReduceMotion(context),
        girl = wataniGirlTheme()
    )
}

/**
 * Home-screen ميدو with the study-day streak (owner order): she
 * sits on the home page, counts the consecutive study days from
 * the app's existing local daily-activity record, and the longer
 * the run the wider her smile, the bigger her bounce and the
 * stronger her push for one more day. Tapping her cycles the same
 * 1-2-3-4 playful reactions as in the quiz. Nothing renders when
 * the student turned her off in Settings.
 *
 * She is permanently visible here, so this is where her senses
 * (owner order 2026-12-13) mainly live: shake the phone and she
 * wobbles saying «هزيتني حيل», tilt and she slides, dim the light
 * and she gets sleepy. Sensors register only while this card is
 * composed and she is enabled; see [rememberMeedoSensors].
 */
@Composable
fun MeedoStreakCard(dailyActivity: Map<String, Int>, modifier: Modifier = Modifier) {
    val meedo = rememberMeedoHomeState()
    // Sensors subscribe only while she is enabled (and this card is
    // composed); turning her off releases them immediately.
    var sensorReaction by remember { mutableStateOf<MeedoSensorReaction?>(null) }
    val context = LocalContext.current
    val sensorPose = rememberMeedoSensors(
        active = meedo.enabled,
        feminine = meedo.girl
    ) { reaction ->
        sensorReaction = reaction
        if (reaction.kind == MeedoSensorKind.HUG && !meedo.reduceMotion) {
            meedoPurrVibration(context)
        }
    }
    LaunchedEffect(sensorReaction?.id) {
        val current = sensorReaction
        if (current != null) {
            delay(current.durationMs)
            if (sensorReaction?.id == current.id) sensorReaction = null
        }
    }
    if (!meedo.enabled) return

    val days = remember(dailyActivity) {
        CatMascotBrain.studyStreakDays(dailyActivity, todayEpochDay())
    }
    var tapReaction by remember { mutableStateOf<MeedoReaction?>(null) }
    var tapCount by remember { mutableIntStateOf(0) }
    var lastTapAt by remember { mutableLongStateOf(0L) }
    val tapPicker = remember { MeedoReactionPicker() }

    LibCard(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CatFigure(
                color = meedo.color,
                state = sensorReaction?.state ?: tapReaction?.state ?: CatState.STREAK,
                clip = sensorReaction?.clip ?: tapReaction?.clip
                    ?: MeedoClipKind.YES,
                effect = sensorReaction?.effect ?: tapReaction?.effect
                    ?: if (days >= 7) MeedoEffect.JUMP else MeedoEffect.SPARKLE,
                intensity = sensorReaction?.intensity
                    ?: CatMascotBrain.streakIntensity(days),
                girlMode = meedo.girl,
                reduceMotion = meedo.reduceMotion,
                pose = sensorPose,
                modifier = Modifier
                    .width(84.dp)
                    .meedoTap(
                        onTap = {
                            val now = System.currentTimeMillis()
                            tapCount = if (now - lastTapAt <= CatMascotBrain.TAP_WINDOW_MS) {
                                tapCount + 1
                            } else {
                                1
                            }
                            lastTapAt = now
                            sensorReaction = null
                            tapReaction = tapPicker.pick(
                                MeedoReactions.pool(
                                    MeedoCategory.TAP,
                                    tapCount.coerceAtMost(CatMascotBrain.MAX_TAP_LEVEL)
                                )
                            )
                        },
                        onLongPress = { MeedoSensorHub.requestHug(meedo.girl) }
                    )
                    .semantics { contentDescription = "ميدو، سلسلة أيام الدراسة" }
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (days > 0) {
                        "سلسلة دراستك: ${CatMascotBrain.arabicDays(days)}"
                    } else {
                        "سلسلة دراستك تبدأ اليوم"
                    },
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = brandInk()
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = sensorReaction?.message
                        ?: tapReaction?.line?.pick(meedo.girl)
                        ?: CatMascotBrain.streakMessage(days, meedo.girl),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

/**
 * ميدو saying one of the app's support/encouraging messages in her
 * own bubble (owner order: those messages are hers to say). The
 * caller keeps the card chrome and actions; this is her figure
 * beside the bubble. Returns false when she is turned off so the
 * caller can fall back to the plain message text.
 */
@Composable
fun MeedoSupportFigure(modifier: Modifier = Modifier): Boolean {
    val meedo = rememberMeedoHomeState()
    if (!meedo.enabled) return false
    CatFigure(
        color = meedo.color,
        state = CatState.ENCOURAGE,
        clip = MeedoClipKind.HELLO,
        effect = MeedoEffect.SPARKLE,
        intensity = 0.55f,
        girlMode = meedo.girl,
        reduceMotion = meedo.reduceMotion,
        modifier = modifier
            .width(68.dp)
            .semantics { contentDescription = "ميدو تقول رسالة داعمة" }
    )
    return true
}

/** Whether ميدو is on (for callers choosing her bubble vs plain text). */
@Composable
fun meedoEnabled(): Boolean = rememberMeedoHomeState().enabled

/** Feminine address active (female-doctors mode). */
@Composable
fun meedoFeminine(): Boolean = wataniGirlTheme()
