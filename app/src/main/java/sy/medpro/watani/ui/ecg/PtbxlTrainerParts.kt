@file:Suppress("MagicNumber", "LongParameterList", "LongMethod") // dp/sp literals of the layout

package sy.medpro.watani.ui.ecg

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.EcgStripDto
import sy.medpro.watani.data.downloadPercent
import sy.medpro.watani.data.PtbxlDiagnosisDto
import sy.medpro.watani.data.PtbxlEnvelope
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.goldInk

// Panes of the PTB-XL trainer: start (level choice + coverage +
// attribution), answer option, post-answer verdict with marked
// rhythm strip, and the session result. Maroon/gold identity,
// Thmanyah via the app theme, spacious — the strip is the hero.

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PtbxlStartPane(
    envelope: PtbxlEnvelope,
    store: EcgProgressStore,
    level: Int?,
    onLevel: (Int?) -> Unit,
    count: Int,
    onCount: (Int) -> Unit,
    onStart: () -> Unit
) {
    val strips = envelope.usableStrips()
    val diagnoses = envelope.diagnoses ?: emptyList()
    Text(sy.medpro.watani.data.tr("شرائط حقيقية موثّقة التشخيص، بلا مؤقّت: اقرأ الاتجاهات الاثني عشر " +
            "على مهل، اختر التشخيص، ثم راجع العلامات مظلَّلة على الشريط نفسه."),
        fontSize = 14.sp
    )
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(sy.medpro.watani.data.tr("${strips.size} شريطًا • ${diagnoses.size} تشخيصًا • " +
                    "قرأت ${store.ptbxlSeenCount()} شريطًا حتى الآن"),
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
            )
            if (store.ptbxlAnswered() > 0) {
                Text(sy.medpro.watani.data.tr("أفضل جلسة: ${store.ptbxlBestScore()} • " +
                        "إجاباتك الصحيحة: ${store.ptbxlCorrect()}/${store.ptbxlAnswered()}"),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
    Text(sy.medpro.watani.data.tr("المستوى"), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
    // 1.2.87 FlowRow + 1.2.89 WrapChip (صورة المالك مرتين):
    // FilterChip بارتفاعها الثابت قصّت «متقدّم» عمودياً على جهازه
    // رغم الالتفاف. WrapChip تقيس النص نفسه بلا ارتفاع ثابت،
    // وFlowRow يلفّها لسطر ثانٍ على الضيق/الخط الكبير.
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        sy.medpro.watani.ui.WrapChip(
            label = sy.medpro.watani.data.tr("الكل — متدرّج"),
            selected = level == null,
            onClick = { onLevel(null) }
        )
        ptbxlLevels(envelope).forEach { candidate ->
            sy.medpro.watani.ui.WrapChip(
                label = ptbxlLevelName(candidate),
                selected = level == candidate,
                onClick = { onLevel(candidate) }
            )
        }
    }
    Text(sy.medpro.watani.data.tr("عدد الشرائط"), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
    val available = ptbxlAvailableCount(envelope, level)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        listOf(5, 10, 20).filter { it <= available }.forEach { candidate ->
            sy.medpro.watani.ui.WrapChip(
                label = sy.medpro.watani.data.tr("$candidate"),
                selected = count == candidate,
                onClick = { onCount(candidate) }
            )
        }
        sy.medpro.watani.ui.WrapChip(
            label = sy.medpro.watani.data.tr("كل المتاح ($available)"),
            selected = count <= 0,
            onClick = { onCount(0) }
        )
    }
    Button(onClick = onStart, modifier = Modifier.fillMaxWidth()) {
        Text(
            sy.medpro.watani.data.tr(
                if (count <= 0) {
                    "ابدأ جلسة من كل المتاح ($available شريطاً)"
                } else {
                    "ابدأ جلسة من ${minOf(count, available)} شرائط"
                }
            )
        )
    }
    // نسب PTB-XL الظاهر (CC BY 4.0 يشترط النسب): سطر ثابت أسفل
    // شاشة بنك التخطيطات مع رابط المصدر، لا يعتمد على بيانات الحزمة.
    Spacer(Modifier.height(8.dp))
    val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
    Text(sy.medpro.watani.data.tr("تخطيطات القلب من قاعدة PTB-XL (Wagner وآخرون، 2020) عبر " +
            "PhysioNet، بترخيص CC BY 4.0، مع شرح عربي من Med Pro."),
        fontSize = 11.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Text(sy.medpro.watani.data.tr("https://doi.org/10.13026/qgmg-0d46"),
        fontSize = 11.sp,
        color = goldInk(),
        modifier = Modifier.clickable {
            uriHandler.openUri("https://doi.org/10.13026/qgmg-0d46")
        }
    )
}

internal fun ptbxlLevelName(level: Int): String = when (level) {
    1 -> "مبتدئ"
    2 -> "متوسط"
    else -> "متقدّم"
}

@Composable
internal fun PtbxlOptionCard(
    option: PtbxlDiagnosisDto,
    answered: Boolean,
    isCorrect: Boolean,
    isPicked: Boolean,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(enabled = !answered) { onClick() },
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = when {
                !answered -> MaterialTheme.colorScheme.surface
                isCorrect -> MaterialTheme.colorScheme.surfaceVariant
                isPicked -> MaterialTheme.colorScheme.errorContainer
                else -> MaterialTheme.colorScheme.surface
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Text(
            (option.ar ?: option.en ?: "") +
                if (answered && isCorrect) " ✓" else if (answered && isPicked) " ✗" else "",
            modifier = Modifier.padding(14.dp),
            fontSize = 15.sp,
            fontWeight = if (answered && isCorrect) FontWeight.Bold else FontWeight.Normal
        )
    }
}

/** Post-answer verdict: correct diagnosis, where to look (focus
 * leads, already gold on the printout above), the rhythm lead
 * with machine-detected R peaks + RR intervals, and the short
 * Arabic explanation. */
@Composable
internal fun PtbxlAnswerPane(
    question: PtbxlQuestion,
    strip: EcgStripDto,
    fs: Int,
    pickedCode: String?,
    isLast: Boolean,
    onNext: () -> Unit
) {
    val correct = question.correct
    val wasRight = pickedCode == correct.code
    val (rhythmLead, peaks) = remember(strip.id) {
        ptbxlMarkerLead(strip.samples ?: emptyMap(), fs)
    }
    val rr = remember(strip.id) { ptbxlRrMs(peaks, fs) }
    PtbxlVerdictCard(correct, wasRight)
    val focus = correct.focusLeads ?: emptyList()
    if (focus.isNotEmpty()) {
        Text(sy.medpro.watani.data.tr("انظر إلى الاتجاهات المظلَّلة بالذهبي: ${focus.joinToString("، ")}"),
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = goldInk()
        )
    }
    EcgRhythmView(
        strip = strip,
        lead = rhythmLead,
        modifier = Modifier.fillMaxWidth().height(110.dp),
        markers = peaks
    )
    if (rr.isNotEmpty()) {
        Text(sy.medpro.watani.data.tr("قمم R مكتشفة آليًا — فواصل RR (مللي ثانية): ${rr.joinToString("، ")}"),
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    correct.explainAr?.let { explain ->
        Text(explain, fontSize = 14.sp)
    }
    Button(onClick = onNext, modifier = Modifier.fillMaxWidth()) {
        Text(sy.medpro.watani.data.tr(if (isLast) "النتيجة" else "الشريط التالي"))
    }
}


@Composable
private fun PtbxlVerdictCard(correct: PtbxlDiagnosisDto, wasRight: Boolean) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaroonPrimary)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(sy.medpro.watani.data.tr(if (wasRight) "صحيح — أحسنت القراءة" else "التشخيص الموثّق لهذا الشريط:"),
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
            )
            Text(
                correct.ar ?: "",
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = MaterialTheme.colorScheme.onPrimary
            )
            correct.en?.let { en ->
                Text(
                    en,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                )
            }
        }
    }
}

@Composable
internal fun PtbxlFinishedPane(
    envelope: PtbxlEnvelope,
    store: EcgProgressStore,
    score: Int,
    total: Int,
    missedCodes: List<String>,
    onRestart: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(sy.medpro.watani.data.tr("انتهت الجلسة"), fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Text(sy.medpro.watani.data.tr("نتيجتك: $score/$total — الأفضل حتى الآن: " +
                    "${store.ptbxlBestScore()}"),
                fontSize = 14.sp
            )
            Text(sy.medpro.watani.data.tr("قرأت حتى الآن ${store.ptbxlSeenCount()} شريطًا من " +
                    "${envelope.usableStrips().size}"),
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
    val missed = missedCodes.distinct()
        .mapNotNull { envelope.diagnosis(it) }
    if (missed.isNotEmpty()) {
        Text(sy.medpro.watani.data.tr("تشخيصات أخطأت فيها — راجع علاماتها:"),
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            color = brandInk()
        )
        missed.forEach { diagnosis ->
            Column {
                Text(sy.medpro.watani.data.tr("• ${diagnosis.ar ?: ""}"),
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
                diagnosis.explainAr?.let { explain ->
                    Text(explain, fontSize = 13.sp)
                }
            }
        }
    }
    Button(onClick = onRestart, modifier = Modifier.fillMaxWidth()) {
        Text(sy.medpro.watani.data.tr("جلسة جديدة"))
    }
}

/**
 * شريط حالة تنزيل الحزمة الكاملة (1.2.89): التنزيل كان صامتاً
 * تماماً، فبقي المالك على المدمجة 312 بلا أي إشارة. الآن:
 * تقدم ظاهر أثناء التنزيل، وزر إعادة صريح عند الفشل.
 */
@Composable
internal fun PtbxlPackBanner(
    packState: sy.medpro.watani.data.PackDownloadState,
    downloadedComplete: Boolean,
    stripCount: Int,
    manifestSize: Long?,
    manifestCount: Int?,
    onRetry: () -> Unit
) {
    val path = "ecg_ptbxl.json"
    when {
        path in packState.downloading -> Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(sy.medpro.watani.data.tr("جارٍ تحميل بنك الشرائط كاملاً أوفلاين" +
                    (manifestCount?.let { " ($it شريطاً)" } ?: "") + "… " +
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
        downloadedComplete -> Text(
            sy.medpro.watani.data.tr("بنك الشرائط محمّل كاملاً أوفلاين • $stripCount شريطاً"),
            fontSize = 13.sp,
            color = brandInk(),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
        )
        else -> Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (path in packState.failed) {
                Text(sy.medpro.watani.data.tr("تعذّر تحميل بنك الشرائط الكامل — المعروض الآن النسخة المدمجة. " +
                        "تحقق من الاتصال وأعد المحاولة."),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.error
                )
            } else {
                Text(sy.medpro.watani.data.tr("المعروض الآن النسخة المدمجة ($stripCount شريطاً). " +
                        "حمّل البنك كاملاً ليعمل أوفلاين."),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Button(onClick = onRetry, modifier = Modifier.fillMaxWidth()) {
                Text(
                    sy.medpro.watani.data.tr(
                        "حمّل بنك الشرائط كاملاً أوفلاين" +
                            (manifestCount?.let { " • $it شريطاً" } ?: "") +
                            " • ${ptbxlPackSizeText(manifestSize)}"
                    )
                )
            }
        }
    }
}
