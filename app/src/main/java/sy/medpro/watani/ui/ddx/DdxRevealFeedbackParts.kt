@file:Suppress("LongMethod")

package sy.medpro.watani.ui.ddx

// Reveal feedback cards of the DDx audit fixes (owner audit
// 2026-12-13): the first-impression draft comparison, the
// post-commit decisive-test step and its verdict. Pure option /
// label logic lives in DdxFeedbackLogic.kt.

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.DdxListEntry
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.brandInk

/**
 * The first-impression card: the draft the student wrote from
 * the chief complaint alone, frozen when the first stage
 * opened, against where the reference top diagnosis ended.
 * Unscored — it exists so anchoring (or a good early instinct
 * later abandoned) is visible instead of forgotten.
 */
@Composable
internal fun DdxDraftComparisonCard(
    draft: List<DdxListEntry>,
    topDiagnosisAr: String?,
    topDiagnosisEn: String?
) {
    if (draft.isEmpty()) return
    val topKey = ddxMatchKey(topDiagnosisEn)
    val draftPosition = draft.indexOfFirst { ddxMatchKey(it.keyEn) == topKey }
        .takeIf { it >= 0 }?.plus(1)
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(sy.medpro.watani.data.tr("مسودتك الأولى — من الشكاية وحدها (بلا تنقيط)"),
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = brandInk()
            )
            Spacer(modifier = Modifier.height(6.dp))
            draft.forEachIndexed { index, entry ->
                Text(sy.medpro.watani.data.tr("${index + 1}. ${entry.labelAr}"), fontSize = 13.sp)
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(sy.medpro.watani.data.tr(if (draftPosition != null) {
                    "التشخيص الأرجح «${topDiagnosisAr ?: ""}» كان في مسودتك " +
                        "الأولى بالموضع $draftPosition — حدسك المبكر كان في محله."
                } else {
                    "التشخيص الأرجح «${topDiagnosisAr ?: ""}» لم يكن في مسودتك " +
                        "الأولى — لاحظ ما الذي غيّر رأيك أثناء المراحل."
                }),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

/**
 * The post-commit discriminating-test step (phase 3): the
 * ranking is already locked and scored, so naming the test
 * options cannot leak into the score. The student picks the
 * one test that most decisively separates the leading
 * diagnoses; the verdict lands in the reveal. Unscored.
 */
@Composable
internal fun DdxDecisiveTestStep(
    options: List<String>,
    onPick: (String?) -> Unit
) {
    var selected by remember { mutableStateOf<String?>(null) }
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(sy.medpro.watani.data.tr("قبل الكشف: ما الفحص الأكثر حسمًا؟"),
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = brandInk()
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(sy.medpro.watani.data.tr("قائمتك مقفلة ومُنقَّطة. اختر الفحص الواحد الذي يميّز " +
                    "بأقوى شكل بين التشخيصات المتصدرة ويحسم الأرجح منها. " +
                    "هذه الخطوة للتدريب وبلا تنقيط."),
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
            )
            Spacer(modifier = Modifier.height(10.dp))
            options.forEach { option ->
                val isSelected = option == selected
                Card(
                    shape = RoundedCornerShape(10.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surface
                        }
                    ),
                    modifier = Modifier.fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .clickable(role = Role.RadioButton) { selected = option }
                ) {
                    Text(
                        option,
                        fontSize = 14.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier.padding(14.dp)
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
            Button(
                shape = MaterialTheme.shapes.medium,
                onClick = { onPick(selected) },
                enabled = selected != null,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary)
            ) {
                Text(sy.medpro.watani.data.tr("تأكيد الفحص وعرض الكشف"), fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                onClick = { onPick(null) },
                modifier = Modifier.fillMaxWidth().height(46.dp)
            ) {
                Text(sy.medpro.watani.data.tr("تخطّي إلى الكشف"), fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** The decisive-test verdict inside the reveal. */
@Composable
internal fun DdxDecisiveTestVerdictCard(pick: String?, correct: String?) {
    if (pick == null || correct == null) return
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(sy.medpro.watani.data.tr("اختيارك للفحص الفاصل (بلا تنقيط)"),
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = brandInk()
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(sy.medpro.watani.data.tr("اخترتَ: $pick"), fontSize = 13.sp)
            Spacer(modifier = Modifier.height(4.dp))
            Text(sy.medpro.watani.data.tr(if (pick == correct) {
                    "صحيح — هذا هو الفحص الحاسم للتشخيص الأرجح."
                } else {
                    "الفحص الحاسم للتشخيص الأرجح هو: $correct"
                }),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
