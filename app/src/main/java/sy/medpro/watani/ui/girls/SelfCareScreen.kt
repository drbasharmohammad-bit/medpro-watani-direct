package sy.medpro.watani.ui.girls

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.drawer.DrawerScreenScaffold
import sy.medpro.watani.ui.library.LibCard
import sy.medpro.watani.ui.theme.brandInk

/**
 * «ركن العناية» (1.2.75) — the Girls self-care corner, Girl mode only.
 *
 * Everything here is local and private: mood, water, sleep and
 * gratitude never leave the phone. Sections, each in its own file so
 * no file grows past the length gate:
 * - mood check-in + 7-day history + daily tip ([SelfCareMood])
 * - water tracker ([SelfCareWater])
 * - guided breathing ([SelfCareBreathing])
 * - sleep: bedtime + log + exam-night tips ([SelfCareSleep])
 * - stretching + eye rest ([SelfCareBody])
 * - gratitude + nutrition + vitamins ([SelfCareMind])
 *
 * Deliberately NOT included: a break reminder (the Pomodoro/focus
 * timer already does that) and a cycle tracker (removed by the
 * owner).
 */
@Composable
fun SelfCareScreen(onBack: () -> Unit) {
    DrawerScreenScaffold(title = "ركن العناية", onBack = onBack) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { SelfCareMoodSection() }
            item { SelfCareWaterSection() }
            item { SelfCareBreathingSection() }
            item { SelfCareSleepSection() }
            item { SelfCareBodySection() }
            item { SelfCareMindSection() }
        }
    }
}

/** One self-care section: a card with a title and its content. */
@Composable
internal fun SelfCareSection(title: String, content: @Composable () -> Unit) {
    LibCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = brandInk()
            )
            Spacer(modifier = Modifier.height(10.dp))
            content()
        }
    }
}

/** Small − value + stepper (hours, minutes, glasses) shared by the
 * water, sleep and reminder rows. */
@Composable
internal fun SelfCareStepper(
    label: String,
    valueText: String,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = label,
            fontSize = 13.sp,
            modifier = Modifier.weight(1f)
        )
        IconButton(onClick = onDecrease) {
            Icon(Icons.Default.Remove, contentDescription = "إنقاص")
        }
        Text(
            text = valueText,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            color = brandInk()
        )
        IconButton(onClick = onIncrease) {
            Icon(Icons.Default.Add, contentDescription = "زيادة")
        }
    }
}
