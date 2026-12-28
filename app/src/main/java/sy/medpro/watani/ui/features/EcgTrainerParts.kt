@file:Suppress("MaxLineLength") // نصوص عربية طويلة

package sy.medpro.watani.ui.features

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.R
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.MaroonDeep
import sy.medpro.watani.ui.theme.brandInk

// Wave 5 cluster 5 batch 5.2: the ECG trainer's trace catalogue
// and cards split out of EcgTrainerScreen
// (NewClinicalFeaturesScreens.kt, same package) — verbatim
// moves; behaviour unchanged.

internal val ecgTrainerTraces = listOf(
    TrainerTrace(
        "النظم الجيبي الطبيعي (Normal Sinus Rhythm)",
        "معدل 75 ضربة/دقيقة، أمواج P نظامية تليها QRS ومسافة PR طبيعية (0.12–0.20s).",
        true,
        R.drawable.ecg_nsr,
        "المصدر: Ptrump16 — CC BY-SA 4.0 (مقصوصة الترويسة)"
    ),
    TrainerTrace(
        "احتشاء العضلة القلبية حاد (STEMI - ST Elevation)",
        "ارتفاع قطعة ST مقعر للأعلى مع أمواج T حادة شاهقة في المساري المخبرية الأمامية V1-V4.",
        false,
        R.drawable.ecg_stemi_ant,
        "المصدر: Cureus 2018 — CC BY"
    ),
    TrainerTrace(
        "الرجفان الأذيني (Atrial Fibrillation)",
        "غياب أمواج P الواضحة، عدم انتظام مسافات R-R تماماً، وظهور خط الأساس المتعرج (Baseline Fibrillatory " +
            "waves).",
        false,
        R.drawable.ecg_afib,
        "المصدر: R.W. Koster (ECGPedia) — CC BY-SA 3.0"
    ),
    TrainerTrace(
        "تسرع القلب البطيني (Ventricular Tachycardia - VT)",
        "مركبات QRS عريضة ومنتظمة وسريعة (> 150 bpm) دون أمواج P سابقة.",
        false,
        R.drawable.ecg_vtach,
        "المصدر: Glenlarson — ملكية عامة"
    )
)

@Composable
internal fun EcgTrainerHeader() {
    Card(colors = CardDefaults.cardColors(containerColor = MaroonDeep), shape = RoundedCornerShape(16.dp)) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(sy.medpro.watani.data.tr("تدريب قراءة تخطيط القلب الحالات الحرجة"), color = GoldAccent, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Spacer(modifier = Modifier.height(4.dp))
            Text(sy.medpro.watani.data.tr("تخطيطات حقيقية لمرضى معروضة داخل بيئة LTR معزولة لضمان دقة المحور."), color = Color.White.copy(alpha = 0.9f), fontSize = 12.sp)
        }
    }
}

@Composable
internal fun EcgTraceCard(trace: TrainerTrace, isSelected: Boolean, onSelect: () -> Unit) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = if (isSelected) brandInk().copy(alpha = 0.08f) else MaterialTheme.colorScheme.surface),
        border = BorderStroke(if (isSelected) 2.dp else 1.dp, if (isSelected) brandInk() else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
        modifier = Modifier.fillMaxWidth().clickable { onSelect() }
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(sy.medpro.watani.data.tr(trace.title), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
            Spacer(modifier = Modifier.height(8.dp))

            // LTR Isolated ECG image (real patient tracing)
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Image(
                    painter = painterResource(id = trace.imageRes),
                    contentDescription = trace.title,
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                )
            }
            Text(trace.attribution, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
            Spacer(modifier = Modifier.height(8.dp))
            Text(sy.medpro.watani.data.tr(trace.description), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f))
        }
    }
}
