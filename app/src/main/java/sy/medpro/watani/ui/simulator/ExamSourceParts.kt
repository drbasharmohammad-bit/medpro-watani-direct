package sy.medpro.watani.ui.simulator

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.brandInk

/** The question source (1.2.92): national bank, the supporting
 * pack, or both merged — same real blocks either way. Picking a
 * supporting source starts the pack's first download when absent. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ExamSourceChips(state: ExamSessionState) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    Text("نوع الأسئلة:", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    val sources = listOf(
        ExamSource.NATIONAL to "أسئلة الوطني",
        ExamSource.SUPPORTING to "أسئلة داعمة",
        ExamSource.MIXED to "مختلط"
    )
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        sources.forEach { (source, label) ->
            FilterChip(
                selected = state.examSource == source,
                onClick = { state.chooseSource(source, scope) },
                label = { Text(label, fontSize = 11.sp, maxLines = 1) }
            )
        }
    }
    Text(
        when (state.examSource) {
            ExamSource.NATIONAL -> "من بنك أسئلة الوطني المنزّل على جهازك"
            ExamSource.SUPPORTING ->
                "5560 سؤالاً موازياً بنمط الوطني مع شرح بعد كل سؤال" +
                    if (state.supportingReady) " — جاهزة على جهازك" else ""
            ExamSource.MIXED -> "الوطني والداعمة معاً في الجلسة نفسها"
        },
        fontSize = 12.sp,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
    )
}

/** Supporting-pack download state (1.2.92), the ECG strip pack's
 * banner pattern: visible progress while downloading, an explicit
 * retry button on failure, nothing once the pack is ready. */
@Composable
internal fun SupportingPackBanner(state: ExamSessionState) {
    if (state.examSource == ExamSource.NATIONAL || state.supportingReady) return
    val context = androidx.compose.ui.platform.LocalContext.current
    val packState by sy.medpro.watani.data.PackDownloadManager.state
        .collectAsStateWithLifecycle()
    val path = sy.medpro.watani.data.ParallelEnvelope.PACK_PATH
    when {
        path in packState.downloading -> Column(
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                "جارٍ تنزيل الأسئلة الداعمة (5560 سؤالاً)… " +
                    "${((packState.progress[path] ?: 0f) * PERCENT_FACTOR).toInt()}%",
                fontSize = 13.sp,
                color = brandInk()
            )
            androidx.compose.material3.LinearProgressIndicator(
                progress = { packState.progress[path] ?: 0f },
                modifier = Modifier.fillMaxWidth(),
                color = MaroonPrimary
            )
        }
        path in packState.failed -> Column(
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                "تعذّر تنزيل الأسئلة الداعمة" +
                    (packState.errors[path]?.let { " — $it" }
                        ?: " — تحقق من الاتصال وأعد المحاولة."),
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.error
            )
            Button(onClick = {
                sy.medpro.watani.data.PackDownloadManager.startDownload(context, path)
            }) { Text("إعادة تنزيل الأسئلة الداعمة") }
        }
        else -> Text(
            "ستُنزَّل الأسئلة الداعمة عند اختيارها أول مرة.",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
        )
    }
}

