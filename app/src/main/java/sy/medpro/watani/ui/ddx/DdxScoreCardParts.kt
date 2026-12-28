package sy.medpro.watani.ui.ddx

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.theme.brandInk

/** Score-card text groups of [DdxScoreCard] (detekt cure, batch
 * 5.3 follow-up), verbatim. */

/** The head group: title, practice note, total, band, warning. */
@Composable
internal fun DdxScoreHeadTexts(score: DdxScoreBreakdown, practiceRun: Boolean) {
    Text(sy.medpro.watani.data.tr("نتيجة التنقيط"), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
    if (practiceRun) {
        Text(sy.medpro.watani.data.tr("محاولة تدريبية — لم تُستبدل نتيجة المحاولة الأولى."), fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
    Spacer(modifier = Modifier.height(8.dp))
    Text(sy.medpro.watani.data.tr("الدرجة الكلية: ${score.total}/100"),
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp, lineHeight = 30.sp,
        color = brandInk()
    )
    Text(sy.medpro.watani.data.tr(score.bandText),
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold
    )
    if (score.hasMissWarning) {
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            DDX_MISS_WARNING,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.error
        )
    }
    Spacer(modifier = Modifier.height(8.dp))
}

/** The middle group: A1 position, A2, risk and breadth lines. */
@Composable
internal fun DdxScoreDetailTexts(score: DdxScoreBreakdown) {
    Text(sy.medpro.watani.data.tr("موضع التشخيص الأرجح (أ1): ${score.a1Points}/30"),
        fontWeight = FontWeight.Bold,
        fontSize = 16.sp
    )
    Text(sy.medpro.watani.data.tr(if (score.topStudentPosition != null) {
            "وضعتَ التشخيص الأرجح «${score.topDiagnosisAr ?: score.topDiagnosisEn ?: ""}» في الموضع ${score.topStudentPosition} من قائمتك."
        } else {
            "التشخيص الأرجح «${score.topDiagnosisAr ?: score.topDiagnosisEn ?: ""}» كان غائبًا عن قائمتك."
        }),
        fontSize = 13.sp
    )
    Spacer(modifier = Modifier.height(6.dp))
    Text(sy.medpro.watani.data.tr("قرب باقي الترتيب (أ2): ${ddxFormatPoints(score.a2Points)}/20"),
        fontSize = 14.sp
    )
    Text(sy.medpro.watani.data.tr("بُعد الخطر «لا يُفوَّت» (ب): ${ddxFormatPoints(score.riskPoints)}/30"),
        fontSize = 14.sp
    )
    Text(sy.medpro.watani.data.tr("الاتساع (ج): ${ddxFormatPoints(score.breadthPoints)}/20" +
            if (score.disciplineFactor < 1.0) {
                " (خُفّض بعامل انضباط لتجاوز حدّ الإفراط)"
            } else {
                ""
            }),
        fontSize = 14.sp
    )
}

/** The tail group: penalty and extra-elements lines. */
@Composable
internal fun DdxScorePenaltyTexts(score: DdxScoreBreakdown) {
    if (score.penaltyPoints > 0) {
        Text(sy.medpro.watani.data.tr("عقوبة إغفال خطر قاتل بالكامل: −${score.penaltyPoints}"),
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.error
        )
    }
    if (score.extraStudentCount > 0) {
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            // Audit 2026-12-13: name the extras, not just the count.
            "عناصر إضافية في قائمتك خارج الترتيب المرجعي: ${score.extraStudentCount}" +
                if (score.extraLabels.isNotEmpty()) {
                    " (${score.extraLabels.joinToString("، ")})"
                } else {
                    ""
                } +
                if (score.extraStudentCount <= OVER_INCLUSION_FREE_LIMIT) {
                    " (ضمن حدّ الإفراط: بلا نقاط وبلا عقوبة)."
                } else {
                    " (تجاوزت حدّ الإفراط (3) فخُفّض مكوّن الاتساع بعامل الانضباط)."
                },
            fontSize = 12.sp
        )
    }
}
