@file:Suppress("MagicNumber")

package sy.medpro.watani.ui.mascot

import androidx.compose.foundation.clickable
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
 */
@Composable
fun MeedoStreakCard(dailyActivity: Map<String, Int>, modifier: Modifier = Modifier) {
    val meedo = rememberMeedoHomeState()
    if (!meedo.enabled) return

    val days = remember(dailyActivity) {
        CatMascotBrain.studyStreakDays(dailyActivity, todayEpochDay())
    }
    var tapMessage by remember { mutableStateOf<String?>(null) }
    var tapCount by remember { mutableIntStateOf(0) }
    var lastTapAt by remember { mutableLongStateOf(0L) }

    LibCard(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CatFigure(
                color = meedo.color,
                state = if (tapMessage != null) CatState.GIGGLE else CatState.STREAK,
                intensity = CatMascotBrain.streakIntensity(days),
                girlMode = meedo.girl,
                reduceMotion = meedo.reduceMotion,
                modifier = Modifier
                    .width(92.dp)
                    .clickable {
                        val now = System.currentTimeMillis()
                        tapCount = if (now - lastTapAt <= CatMascotBrain.TAP_WINDOW_MS) {
                            tapCount % CatMascotBrain.MAX_TAPS + 1
                        } else {
                            1
                        }
                        lastTapAt = now
                        tapMessage = CatMascotBrain.TAP_MESSAGES[tapCount - 1].pick(meedo.girl)
                    }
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
                    text = tapMessage ?: CatMascotBrain.streakMessage(days, meedo.girl),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

/**
 * ميدو inside the daily-progress section: her icon and a bubble
 * line about today's progress, in the feminine in female-doctors
 * mode. Renders nothing when she is turned off.
 */
@Composable
fun MeedoDailyProgressRow(doneToday: Int, goal: Int, modifier: Modifier = Modifier) {
    val meedo = rememberMeedoHomeState()
    if (!meedo.enabled) return

    val line = when {
        goal > 0 && doneToday >= goal -> MeedoLine(
            "أنجزت هدف اليوم كاملاً! أنا ميدو وفخورة فيك",
            "أنجزتِ هدف اليوم كاملاً! أنا ميدو وفخورة فيكِ"
        )
        goal > 0 && doneToday > 0 -> MeedoLine(
            "حلّيت $doneToday من $goal اليوم، باقي شوي وأنا عم أشجعك",
            "حلّيتِ $doneToday من $goal اليوم، باقي شوي وأنا عم أشجعكِ"
        )
        doneToday > 0 -> MeedoLine(
            "حلّيت $doneToday سؤالاً اليوم، بداية حلوة يا بطل",
            "حلّيتِ $doneToday سؤالاً اليوم، بداية حلوة يا بطلة"
        )
        else -> MeedoLine(
            "أنا ميدو ناطرتك: أول سؤال اليوم بيفتح سلسلتك",
            "أنا ميدو ناطرتكِ: أول سؤال اليوم بيفتح سلسلتكِ"
        )
    }.pick(meedo.girl)

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        CatFigure(
            color = meedo.color,
            state = if (goal > 0 && doneToday >= goal) CatState.CELEBRATE else CatState.ENCOURAGE,
            intensity = if (goal > 0) {
                (doneToday.toFloat() / goal.toFloat()).coerceIn(0.3f, 1f)
            } else {
                0.45f
            },
            girlMode = meedo.girl,
            reduceMotion = meedo.reduceMotion,
            modifier = Modifier
                .width(56.dp)
                .semantics { contentDescription = "ميدو في تقدمك اليومي" }
        )
        MeedoSpeechBubble(message = line, maxWidth = 340.dp, modifier = Modifier.weight(1f))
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
        intensity = 0.55f,
        girlMode = meedo.girl,
        reduceMotion = meedo.reduceMotion,
        modifier = modifier
            .width(72.dp)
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
