package sy.medpro.watani.ui.medsearch

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.ThmanyahFontFamily
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.featuredCardBackground

/**
 * جسم حالات شاشة «بحث طبي عالمي» ومنطق تشغيل البحث: تحميل،
 * نتائج، فراغ، خطأ واضح، وسجل البحوث المحفوظة على التلفون.
 * عند فشل الشبكة يعرض آخر نسخة محفوظة من نفس البحث إن وجدت.
 */

private const val HISTORY_SHOWN = 8

@Composable
internal fun MedSearchPhaseBody(state: MedSearchState, scope: CoroutineScope, context: Context) {
    when (val phase = state.phase) {
        MedSearchPhase.Idle -> IdleHistory(state = state, scope = scope, context = context)
        MedSearchPhase.Loading -> LoadingState()
        is MedSearchPhase.Failed -> FailedState(error = phase.error) {
            runNameSearch(state, scope, context, state.tab, state.query)
        }
        is MedSearchPhase.Drugs -> ResultList(
            count = phase.results.size,
            fromPhoneCache = phase.fromPhoneCache
        ) { phase.results.forEach { DrugResultCard(it) } }
        is MedSearchPhase.Research -> ResultList(
            count = phase.results.size,
            fromPhoneCache = phase.fromPhoneCache
        ) { phase.results.forEach { ResearchResultCard(it) } }
        is MedSearchPhase.Rare -> ResultList(
            count = phase.results.size,
            fromPhoneCache = phase.fromPhoneCache
        ) { phase.results.forEach { RareResultCard(it) } }
    }
}

@Composable
private fun ResultList(count: Int, fromPhoneCache: Boolean, cards: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(space = 14.dp)) {
        if (fromPhoneCache) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.CloudOff,
                    contentDescription = null,
                    tint = GoldAccent,
                    modifier = Modifier.size(size = 18.dp)
                )
                Spacer(modifier = Modifier.width(width = 8.dp))
                Text(
                    text = "نتائج محفوظة على تلفونك من بحث سابق — لا اتصال الآن.",
                    fontSize = 13.sp,
                    color = brandInk()
                )
            }
        }
        if (count == 0) {
            EmptyState()
        } else {
            Text(
                text = "وجدنا $count نتيجة",
                fontFamily = ThmanyahFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = brandInk()
            )
            cards()
        }
    }
}

@Composable
private fun EmptyState() {
    InfoCard(
        title = "لا نتائج",
        body = "لم يجد المصدر شيئاً بهذا الاسم. جرّب الاسم العلمي بالإنجليزية أو كلمة أقصر."
    )
}

@Composable
private fun LoadingState() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(space = 14.dp)
    ) {
        CircularProgressIndicator(color = brandInk())
        Text(
            text = "جارٍ البحث في المراجع العالمية…",
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
        )
    }
}

@Composable
private fun FailedState(error: MedSearchError, onRetry: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(space = 14.dp)) {
        InfoCard(title = "تعذر البحث", body = medSearchErrorText(error))
        Button(
            onClick = onRetry,
            modifier = Modifier
                .fillMaxWidth()
                .height(height = 50.dp),
            shape = RoundedCornerShape(size = 16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary)
        ) {
            Text(
                text = "حاول مجدداً",
                fontFamily = ThmanyahFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp
            )
        }
    }
}

@Composable
private fun InfoCard(title: String, body: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(size = 20.dp),
        colors = CardDefaults.cardColors(containerColor = featuredCardBackground()),
        border = BorderStroke(width = 1.dp, color = GoldAccent.copy(alpha = 0.5f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(space = 8.dp)
        ) {
            Text(
                text = title,
                fontFamily = ThmanyahFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = brandInk()
            )
            Text(text = body, fontSize = 14.sp, lineHeight = 22.sp)
        }
    }
}

@Composable
private fun IdleHistory(state: MedSearchState, scope: CoroutineScope, context: Context) {
    Column(verticalArrangement = Arrangement.spacedBy(space = 12.dp)) {
        if (state.history.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.History,
                    contentDescription = null,
                    tint = GoldAccent,
                    modifier = Modifier.size(size = 20.dp)
                )
                Spacer(modifier = Modifier.width(width = 8.dp))
                Text(
                    text = "بحوثك السابقة — محفوظة على تلفونك",
                    fontFamily = ThmanyahFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = brandInk()
                )
            }
            state.history.take(HISTORY_SHOWN).forEach { entry ->
                HistoryRow(entry = entry) {
                    state.tab = entry.tab
                    state.rareBySigns = false
                    state.query = entry.query
                    runNameSearch(state, scope, context, entry.tab, entry.query)
                }
            }
        }
        Text(
            text = "المصادر: DailyMed وopenFDA لنشرات الأدوية، Europe PMC للأبحاث، " +
                "Orphadata وHPO للأمراض النادرة. المحتوى بالإنجليزية كما نشره مصدره.",
            fontSize = 12.sp,
            lineHeight = 20.sp,
            textAlign = TextAlign.Start,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
        )
    }
}

@Composable
private fun HistoryRow(entry: MedSearchHistoryEntry, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        shape = RoundedCornerShape(size = 16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(width = 1.dp, color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Text(
                text = entry.tab.titleAr,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = GoldAccent
            )
            Spacer(modifier = Modifier.width(width = 12.dp))
            Text(text = entry.query, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
    }
}
