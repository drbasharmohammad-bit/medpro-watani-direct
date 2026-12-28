@file:Suppress("MaxLineLength") // نصوص عربية طويلة

package sy.medpro.watani.ui.osce

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.PendingActions
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.PackDownloadManager
import sy.medpro.watani.data.ProcedureDto
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.MaroonDeep
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.goldInk
import sy.medpro.watani.ui.theme.lineColor

/** The pack-manager observers of the procedures wing (F6): the
 * manager announces the pack's fate — completion reloads from
 * disk; failure also reloads, which settles the screen through
 * the bundled fallback (or the error text). */
@Composable
internal fun ProceduresPackEffects(loadState: ProceduresLoadState) {
    val packState by PackDownloadManager.state.collectAsStateWithLifecycle()
    LaunchedEffect(packState.completedRuns["osce_procedures.json"]) {
        if (loadState.procedures.isEmpty() &&
            (packState.completedRuns["osce_procedures.json"] ?: 0) > 0
        ) {
            loadState.reload()
        }
    }
    LaunchedEffect(packState.failed, packState.downloading) {
        if ("osce_procedures.json" in packState.failed &&
            "osce_procedures.json" !in packState.downloading && loadState.procedures.isEmpty()
        ) {
            loadState.reload()
        }
    }
}

@Composable
internal fun ProceduresLoadingState() {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        CircularProgressIndicator(color = brandInk())
        Spacer(modifier = Modifier.height(12.dp))
        Text(sy.medpro.watani.data.tr("جاري تحميل الإجراءات..."), fontWeight = FontWeight.Bold, color = brandInk())
    }
}

@Composable
internal fun ProceduresErrorState(errorMessage: String?, onRetry: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Default.PendingActions, contentDescription = null, tint = goldInk(), modifier = Modifier.size(56.dp))
        Spacer(modifier = Modifier.height(14.dp))
        Text(sy.medpro.watani.data.tr("تعذر تحميل الإجراءات"), fontWeight = FontWeight.Bold, fontSize = 18.sp, color = brandInk())
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = errorMessage ?: "حدث خطأ أثناء تحميل الإجراءات. يرجى إعادة المحاولة.",
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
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

@Composable
internal fun ProceduresListHeader() {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaroonDeep),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(sy.medpro.watani.data.tr("الإجراءات العملية بقوائم فحص موثّقة المصدر"), color = GoldAccent, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Spacer(modifier = Modifier.height(4.dp))
            Text(sy.medpro.watani.data.tr("اقرأ قائمة الفحص لكل إجراء ثم تدرّب على ترتيب خطواته بنفسك — الخطوات الحرجة لسلامة المريض مُعلَّمة، وإخطاؤها يظهر لك صراحة."),
                color = Color.White.copy(alpha = 0.9f), fontSize = 12.sp
            )
        }
    }
}

@Composable
internal fun ProcedureListRow(proc: ProcedureDto, best: Int, onOpen: () -> Unit) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = BorderStroke(1.dp, lineColor()),
        modifier = Modifier.fillMaxWidth().clickable { onOpen() }
    ) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = RoundedCornerShape(12.dp), color = brandInk().copy(alpha = 0.1f), modifier = Modifier.size(48.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Checklist, contentDescription = null, tint = brandInk())
                }
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(proc.ar ?: "", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
                Spacer(modifier = Modifier.height(2.dp))
                Text(sy.medpro.watani.data.tr("${proc.steps?.size ?: 0} خطوة" + if (best >= 0) " • أفضل ترتيب: $best%" else ""),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
            }
            Icon(Icons.Default.ChevronLeft, contentDescription = null, tint = brandInk())
        }
    }
}

@Composable
internal fun ProcedureDetailHeader(procedure: ProcedureDto) {
    Text(procedure.ar ?: "", fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 30.sp, color = brandInk())
    if (!procedure.en.isNullOrBlank()) {
        Text(procedure.en, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
    }
}
