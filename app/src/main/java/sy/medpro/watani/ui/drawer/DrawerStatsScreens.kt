@file:Suppress("MaxLineLength") // نصوص عربية طويلة

package sy.medpro.watani.ui.drawer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Icon
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import sy.medpro.watani.data.OfflineStudyVault
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.brandInk

// Wave 5 cluster 5 batch 5.2: WeakPointsScreen and BadgesScreen
// moved verbatim out of AllDrawerScreens.kt (same package) to
// relieve its TooManyFunctions entry; behaviour unchanged.

// 11. Weak Points
@Composable
fun WeakPointsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { OfflineStudyVault.ensureInitialized(context) }
    val stats by OfflineStudyVault.statsFlow.collectAsStateWithLifecycle()

    DrawerScreenScaffold(title = sy.medpro.watani.data.tr("نقاط الضعف والتحليل"), onBack = onBack) { padding ->
        LazyColumn(modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(sy.medpro.watani.data.tr("إجمالي الأسئلة المجابة: ${stats.totalAnswered} | الصحيحة: ${stats.totalCorrect}"), fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    }
                }
            }
            val specs = listOf("الباطنة", "الجراحة", "الأطفال", "النسائية والتوليد", "الجلدية والعينية والأذنية")
            items(specs) { spec ->
                val ans = stats.specialtyAnswered[spec] ?: 0
                val cor = stats.specialtyCorrect[spec] ?: 0
                val ratio = if (ans > 0) (cor * PERCENT_FACTOR / ans) else 0
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(spec, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text(sy.medpro.watani.data.tr("$ratio% دقة ($cor / $ans)"), fontWeight = FontWeight.Bold, color = brandInk())
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { (ratio.toFloat() / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(6.dp),
                            color = brandInk()
                        )
                    }
                }
            }
        }
    }
}

// 12. Focus Timer — الحالة كلها بمحرك FocusTimerEngine المشترك الوحيد؛

// 13. Badges (Computed from real stats)
@Composable
fun BadgesScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { OfflineStudyVault.ensureInitialized(context) }
    val stats by OfflineStudyVault.statsFlow.collectAsStateWithLifecycle()

    DrawerScreenScaffold(title = sy.medpro.watani.data.tr("الأوسمة ونقاط الخبرة"), onBack = onBack) { padding ->
        LazyColumn(modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaroonPrimary)) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(sy.medpro.watani.data.tr("إجمالي النقاط: ${stats.totalCorrect * XP_PER_CORRECT_ANSWER} XP"),
                            color = MaterialTheme.colorScheme.onPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp
                        )
                        Text(sy.medpro.watani.data.tr("الأسئلة المحلولة: ${stats.totalAnswered}"), color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f), fontSize = 13.sp)
                    }
                }
            }
            val badges = listOf(
                Triple("طبيب نشط", "حل 10 أسئلة على الأقل", stats.totalAnswered >= BADGE_ACTIVE_SOLVE_THRESHOLD),
                Triple("مثابر متقدم", "حل 50 سؤالاً على الأقل", stats.totalAnswered >= BADGE_ADVANCED_SOLVE_THRESHOLD),
                Triple("خبير البنوك", "حل 200 سؤال على الأقل", stats.totalAnswered >= BADGE_EXPERT_SOLVE_THRESHOLD),
                Triple("مستوى البورد", "تجاوز 500 نقطة XP", (stats.totalCorrect * XP_PER_CORRECT_ANSWER) >= BADGE_BOARD_XP_THRESHOLD)
            )
            items(badges) { (title, desc, unlocked) ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (unlocked) Icons.Default.WorkspacePremium else Icons.Default.Lock,
                            contentDescription = null,
                            tint = if (unlocked) brandInk() else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(modifier = Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(sy.medpro.watani.data.tr(title),
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = if (unlocked) MaterialTheme.colorScheme.onSurface
                                        else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                            )
                            Text(desc, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                        }
                    }
                }
            }
        }
    }
}

