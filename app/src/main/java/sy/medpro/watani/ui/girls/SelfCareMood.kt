package sy.medpro.watani.ui.girls

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SentimentDissatisfied
import androidx.compose.material.icons.filled.SentimentNeutral
import androidx.compose.material.icons.filled.SentimentSatisfied
import androidx.compose.material.icons.filled.SentimentVeryDissatisfied
import androidx.compose.material.icons.filled.SentimentVerySatisfied
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import sy.medpro.watani.ui.theme.brandInk

/**
 * Mood check-in + daily tip (self-care corner, 1.2.75).
 *
 * «كيف حالك اليوم؟» — five moods; tapping one saves it for today and
 * shows a tailored tip. Below, the last 7 days as coloured dots, so
 * she can see her week at a glance. Then the daily tip, rotating
 * through the 60 bundled tips by day-of-year.
 */
private data class MoodOption(
    val value: Int,
    val label: String,
    val icon: ImageVector,
    val color: Color,
    val tip: String
)

// 1.2.75: the 5 mood entries ARE the scale (level 1-5 with its
// label, icon, display colour and tip); each colour is used
// exactly once, so naming 5 one-off hex values would only
// hide the table. The levels are the scale itself.
@Suppress("MagicNumber")
private val MOODS = listOf(
    MoodOption(
        1, "متعبة جداً", Icons.Filled.SentimentVeryDissatisfied, Color(0xFFB03A5F),
        "جسمك يطلب راحة حقيقية اليوم: نامي مبكراً، وقلّلي جلسات الدراسة، واشربي ماءً. الغد أفضل."
    ),
    MoodOption(
        2, "متوترة", Icons.Filled.SentimentDissatisfied, Color(0xFFD63384),
        "خذي خمس دقائق تنفس عميق (القسم أدناه)، ثم اكتبي ما يقلقك على ورقة — القلق المكتوب يصغر."
    ),
    MoodOption(
        3, "عادية", Icons.Filled.SentimentNeutral, Color(0xFF8A6D7B),
        "يوم عادي جيد للروتين: ابدئي بأسهل مهمة لتسخّني، ثم انتقلي للأصعب."
    ),
    MoodOption(
        4, "جيدة", Icons.Filled.SentimentSatisfied, Color(0xFFC9A227),
        "طاقتك جيدة — استغليها لأصعب مادة اليوم، واحتفظي بالسهل للمساء."
    ),
    MoodOption(
        5, "ممتازة", Icons.Filled.SentimentVerySatisfied, Color(0xFF2E7D32),
        "رائع! يومك للانطلاق: حددي هدفاً كبيراً واحداً وأنجزيه، وكافئي نفسك بعده."
    )
)

@Composable
internal fun SelfCareMoodSection() {
    val context = LocalContext.current
    val changes by SelfCareStore.changes.collectAsStateWithLifecycle()
    val today = rememberTodayDate()
    val todayMood = remember(changes, today) { SelfCareStore.moodFor(context, today) }
    val history = remember(changes, today) { SelfCareStore.moodHistory(context, today) }
    val dailyTip = remember(today) { SelfCareTips.tipForDay(today.dayOfYear) }

    SelfCareSection(title = sy.medpro.watani.data.tr("كيف حالك اليوم؟")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            MOODS.forEach { mood ->
                MoodButton(
                    mood = mood,
                    selected = todayMood == mood.value,
                    onClick = { SelfCareStore.setMood(context, today, mood.value) }
                )
            }
        }
        todayMood?.let { value ->
            val mood = MOODS.first { it.value == value }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = mood.tip,
                fontSize = 13.sp,
                lineHeight = 20.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
            )
        }
        Spacer(modifier = Modifier.height(14.dp))
        Text(text = sy.medpro.watani.data.tr("آخر 7 أيام"),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = brandInk()
        )
        Spacer(modifier = Modifier.height(8.dp))
        MoodHistoryStrip(history = history)
        Spacer(modifier = Modifier.height(14.dp))
        Text(text = sy.medpro.watani.data.tr("نصيحة اليوم"),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = brandInk()
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = dailyTip,
            fontSize = 13.sp,
            lineHeight = 20.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
        )
    }
}

@Composable
private fun MoodButton(mood: MoodOption, selected: Boolean, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable(onClick = onClick).padding(4.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(if (selected) mood.color.copy(alpha = 0.18f) else Color.Transparent)
                .padding(6.dp)
        ) {
            Icon(
                imageVector = mood.icon,
                contentDescription = mood.label,
                tint = if (selected) mood.color else Color.Gray,
                modifier = Modifier.size(32.dp)
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(text = sy.medpro.watani.data.tr(mood.label),
            fontSize = 10.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) mood.color else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun MoodHistoryStrip(history: List<Pair<LocalDate, Int?>>) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        history.forEach { (date, mood) ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(
                            if (mood == null) Color.LightGray.copy(alpha = 0.4f)
                            else MOODS.first { it.value == mood }.color
                        )
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(text = sy.medpro.watani.data.tr("${date.dayOfMonth}/${date.monthValue}"),
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }
        }
    }
}
