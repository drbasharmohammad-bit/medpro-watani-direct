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
import sy.medpro.watani.data.downloadPercent
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.brandInk

/** The question source — exactly four (owner's order, 1.2.104):
 * «وطني», «بورد هامة», «دمشق هامة», «داعمة جديدة». Picking the
 * supporting source starts its pack's first download when
 * absent; the two important packs are bundled and ready. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ExamSourceChips(state: ExamSessionState) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    Text(sy.medpro.watani.data.tr("نوع الأسئلة:"), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    val sources = listOf(
        ExamSource.NATIONAL to "وطني",
        ExamSource.BOARD to "بورد هامة",
        ExamSource.DAMASCUS to "دمشق هامة",
        ExamSource.SUPPORTING to "داعمة جديدة"
    )
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        sources.forEach { (source, label) ->
            FilterChip(
                selected = state.examSource == source,
                onClick = { state.chooseSource(source, scope) },
                label = { Text(sy.medpro.watani.data.tr(label), fontSize = 11.sp, maxLines = 1) }
            )
        }
    }
    Text(sy.medpro.watani.data.tr(when (state.examSource) {
            ExamSource.NATIONAL -> "من بنك أسئلة الوطني المنزّل على جهازك"
            ExamSource.BOARD ->
                "350 سؤالاً هاماً من مواد الكتلة الثانية، بجلسة كتلة ثانية"
            ExamSource.DAMASCUS ->
                "1825 سؤالاً هاماً من دمشق، أقسام النجمة أولاً بمواد الكتلة الثانية، بجلسة كتلة ثانية"
            ExamSource.SUPPORTING ->
                "أسئلة موازية بنمط الوطني مع شرح بعد كل سؤال" +
                    if (state.supportingReady) {
                        " — ${state.supportingCount} سؤالاً جاهزة على جهازك"
                    } else {
                        ""
                    }
        }),
        fontSize = 12.sp,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
    )
}

/** Supporting-pack download state (1.2.92), the ECG strip pack's
 * banner pattern: visible progress while downloading, an explicit
 * retry button on failure, nothing once the pack is ready. */
@Composable
internal fun SupportingPackBanner(state: ExamSessionState) {
    if (state.examSource != ExamSource.SUPPORTING || state.supportingReady) return
    val context = androidx.compose.ui.platform.LocalContext.current
    val packState by sy.medpro.watani.data.PackDownloadManager.state
        .collectAsStateWithLifecycle()
    val path = sy.medpro.watani.data.ParallelEnvelope.PACK_PATH
    when {
        path in packState.downloading -> Column(
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(sy.medpro.watani.data.tr("جارٍ تنزيل الأسئلة الداعمة الجديدة… " +
                    "${downloadPercent(packState.progress[path] ?: 0f)}%"),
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
            Text(sy.medpro.watani.data.tr("تعذّر تنزيل الأسئلة الداعمة" +
                    (packState.errors[path]?.let { " — $it" }
                        ?: " — تحقق من الاتصال وأعد المحاولة.")),
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.error
            )
            Button(onClick = {
                sy.medpro.watani.data.PackDownloadManager.startDownload(context, path)
            }) { Text(sy.medpro.watani.data.tr("إعادة تنزيل الأسئلة الداعمة")) }
        }
        else -> Text(sy.medpro.watani.data.tr("ستُنزَّل الأسئلة الداعمة عند اختيارها أول مرة."),
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
        )
    }
}

