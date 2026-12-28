@file:Suppress("MaxLineLength") // نصوص عربية طويلة

package sy.medpro.watani.ui.features

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.MaroonDeep
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.lineColor
import sy.medpro.watani.ui.theme.successInk

// Wave 5 cluster 5 batch 5.2: the night-shift simulator's
// scenarios and cards split out of NightShiftSimulatorScreen
// (NewClinicalFeaturesScreens.kt, same package) — verbatim
// moves; behaviour unchanged.

internal val nightShiftScenarios = listOf(
    Triple(
        "المريض 1 (الإسعاف): مريض مسن 68 سنة يعاني ألماَ غامضاً بالبطن مع هبوط ضغط (80/50 mmHg) وتبيّن وجود كتلة نابضة بالبطن.",
        listOf(
            Pair("إجراء طبقي محوري وعائي إسعافي فوراً لنفي أم دم أبهر بطينية منفتقة", 0),
            Pair("الإنعاش الفوري بالسوائل الوريدية المحدودة ونقل الدم والاستدعاء الجراحي الإسعافي", SCENARIO_CORRECT_ACTION_POINTS),
            Pair("إعطاء مسكنات أفيونية قوية ومراقبة المريض بالمصل العادي", SCENARIO_HARMFUL_ACTION_POINTS)
        ),
        "أم الدم الأبهرية البطينية المنفتقة (Ruptured AAA) هي طارئة جراحية قصوى؛ الطبقي المحوري مسموح فقط إذا " +
            "كان المريض مستقراً تماماً، وإلا فالتحويل الفوري للعمليات هو المنقذ للحياة."
    ),
    Triple(
        "المريض 2 (العناية): مريض مزروع قلب وضع على جهاز التنفس الاصطناعي أصيب بحمى مفاجئة وضيق تنفس وتراجع إشباع الأكسجين إلى 86%.",
        listOf(
            Pair("إجراء صورة شعاعية للصدر وتركيب قثطرة وريدية مركزية وبدء صادات واسعة الطيف", SCENARIO_CORRECT_ACTION_POINTS),
            Pair("تطبيق مناورات فتح الطرق الهوائية وشفط المفرزات وأخذ غازات دم شرياني ABG وتعديل إعدادات المنفسة", SCENARIO_PARTIAL_ACTION_POINTS),
            Pair("الانتظار حتى صباح الغد لرؤية الطبيب الأخصائي", SCENARIO_DANGEROUS_DELAY_POINTS)
        ),
        "تدبير القصور التنفسي الحاد في العناية يتطلب تقييم ABCDE فورياً وشفط المفرزات و ABG وتعديل الأكسجة دون إبطاء."
    )
)

@Composable
internal fun NightShiftHeader(shiftScore: Int) {
    Card(colors = CardDefaults.cardColors(containerColor = MaroonDeep), shape = RoundedCornerShape(16.dp)) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(sy.medpro.watani.data.tr("محاكي المناوبة الليلية (حالات طوارئ متسلسلة)"), color = GoldAccent, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Spacer(modifier = Modifier.height(4.dp))
            Text(sy.medpro.watani.data.tr("تقييم قدرتك على اتخاذ القرارات الإسعافية الحرجة تحت الضغط."), color = Color.White.copy(alpha = 0.9f), fontSize = 12.sp)
            Spacer(modifier = Modifier.height(6.dp))
            Text(sy.medpro.watani.data.tr("رصيد نقاط المناوبة: $shiftScore / 100"), color = GoldAccent, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
    }
}

@Composable
internal fun NightShiftScenarioCard(
    scenario: Triple<String, List<Pair<String, Int>>, String>,
    index: Int,
    total: Int
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(sy.medpro.watani.data.tr("الحالة الإسعافية رقم ${index + 1} من $total:"),
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = brandInk()
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(scenario.first, fontSize = 15.sp, lineHeight = 23.sp)
        }
    }
}

@Composable
internal fun NightShiftOptionRow(option: Pair<String, Int>, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = brandInk().copy(alpha = 0.06f),
        border = BorderStroke(1.dp, lineColor()),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
    ) {
        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.ArrowBack, contentDescription = null, tint = brandInk())
            Spacer(modifier = Modifier.width(10.dp))
            Text(option.first, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
internal fun NightShiftFeedback(message: String) {
    Surface(
        color = successInk().copy(alpha = 0.12f),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(sy.medpro.watani.data.tr("التغذية الراجعة السريرية:"), fontWeight = FontWeight.Bold, color = successInk(), fontSize = 13.sp)
            Spacer(modifier = Modifier.height(4.dp))
            Text(sy.medpro.watani.data.tr(message), fontSize = 13.sp)
        }
    }
}

@Composable
internal fun NightShiftCompletedCard(shiftScore: Int, onRestart: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaroonPrimary),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(sy.medpro.watani.data.tr("تهانينا! لقد أنهيت المناوبة الليلية بنجاح"), color = GoldAccent, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Spacer(modifier = Modifier.height(8.dp))
            Text(sy.medpro.watani.data.tr("النتيجة النهائية للمناوبة: $shiftScore / 100"),
                color = Color.White, fontWeight = FontWeight.Bold,
                fontSize = 24.sp, lineHeight = 36.sp
            )
            Spacer(modifier = Modifier.height(12.dp))
            Button(shape = MaterialTheme.shapes.medium,
                onClick = onRestart,
                colors = ButtonDefaults.buttonColors(containerColor = GoldAccent)
            ) {
                Text(sy.medpro.watani.data.tr("إعادة المناوبة"), color = MaroonDeep, fontWeight = FontWeight.Bold)
            }
        }
    }
}
