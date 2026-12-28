@file:Suppress("MaxLineLength") // نصوص عربية طويلة

package sy.medpro.watani.ui.dosing

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.filled.PendingActions
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.goldInk
import sy.medpro.watani.data.DosingDrillDto
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.MaroonDeep
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.errorInk

@Composable
internal fun DosingHomeHero() {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaroonDeep),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(sy.medpro.watani.data.tr("مدرب الجرعات والأدوية"), color = GoldAccent, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Spacer(modifier = Modifier.height(4.dp))
            Text(sy.medpro.watani.data.tr("سيناريوهات سريرية قصيرة: اختر الدواء والجرعة والطريق الصحيحين. كل جرعة موثّقة بمصدرها (لصاقة رسمية أو إرشاد معتمد) يظهر مع الشرح."),
                color = Color.White.copy(alpha = 0.9f), fontSize = 12.sp
            )
        }
    }
}

@Composable
internal fun DosingWeakRow(drill: DosingDrillDto, misses: Int) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = errorInk().copy(alpha = 0.06f)),
        border = BorderStroke(1.dp, errorInk().copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Warning, contentDescription = null, tint = errorInk(), modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(drill.drug ?: "", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = brandInk())
                Text(drill.focusAr ?: "", fontSize = 12.sp, color = androidx.compose.material3.MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
            }
            Text(sy.medpro.watani.data.tr("أخطأت $misses"), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = errorInk())
        }
    }
}

@Composable
internal fun DosingResultHero(score: DosingSessionScore) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaroonDeep),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(sy.medpro.watani.data.tr("نتيجة جلسة الجرعات"), color = GoldAccent, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Spacer(modifier = Modifier.height(8.dp))
            Text(sy.medpro.watani.data.tr("${score.percent}%"), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 42.sp)
            Text(sy.medpro.watani.data.tr("أجبت صحيحًا عن ${score.correct} من ${score.total} تدريبًا"),
                color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp
            )
        }
    }
}

@Composable
internal fun DosingMissedRow(drill: DosingDrillDto?, fallbackId: String) {
    Surface(
        color = errorInk().copy(alpha = 0.06f),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Warning, contentDescription = null, tint = errorInk(), modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(drill?.drug ?: fallbackId, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                if (!drill?.focusAr.isNullOrBlank()) {
                    Text(drill.focusAr, fontSize = 12.sp, color = androidx.compose.material3.MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                }
            }
        }
    }
}

@Composable
internal fun DosingLoadingColumn() {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        CircularProgressIndicator(color = androidx.compose.material3.MaterialTheme.colorScheme.primary)
        Spacer(modifier = Modifier.height(12.dp))
        Text(sy.medpro.watani.data.tr("جاري تحميل تدريبات الجرعات..."), fontWeight = FontWeight.Bold, color = brandInk())
    }
}

@Composable
internal fun DosingLoadErrorColumn(errorMessage: String?, onRetry: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Default.PendingActions, contentDescription = null, tint = goldInk(), modifier = Modifier.size(56.dp))
        Spacer(modifier = Modifier.height(14.dp))
        Text(sy.medpro.watani.data.tr("تعذر تحميل تدريبات الجرعات"), fontWeight = FontWeight.Bold, fontSize = 18.sp, color = brandInk())
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = errorMessage ?: "حدث خطأ أثناء تحميل التدريبات. يرجى إعادة المحاولة.",
            fontSize = 13.sp,
            color = androidx.compose.material3.MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        Spacer(modifier = Modifier.height(20.dp))
        Button(
            onClick = onRetry,
            colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary)
        ) {
            Icon(Icons.Default.Refresh, contentDescription = null)
            Spacer(modifier = Modifier.width(6.dp))
            Text(sy.medpro.watani.data.tr("إعادة المحاولة"), fontWeight = FontWeight.Bold)
        }
    }
}
