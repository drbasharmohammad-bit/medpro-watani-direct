@file:Suppress("MaxLineLength") // نصوص عربية طويلة

package sy.medpro.watani.ui.features

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.lineColor
import sy.medpro.watani.ui.theme.successInk

// Wave 5 cluster 5 batch 5.2: the lab-values catalogue and the
// lab-quiz cards split out of LabValuesLabScreen / LabQuizTab
// (NewClinicalFeaturesScreens.kt, same package) — verbatim
// moves; behaviour unchanged.

internal val labValuesEntries = listOf(
    Triple(
        "الهيموغلوبين (Hb)",
        "ذكر: 13.5–17.5 g/dL • أنثى: 12.0–15.5 g/dL",
        "نقص الحاد يشير للنزف؛ الارتفاع يشير لكثرة الحمر الحقيقية (Polycythemia vera)."
    ),
    Triple("الصوديوم (Na+)", "135–145 mEq/L", "القيم الحرجة < 120 أو > 160 مح/لتر تهدد بالحياة وتسبب اختلاجات ووذمة أو نزف دماغي."),
    Triple("البوتاسيوم (K+)", "3.5–5.0 mEq/L", "فرط البوتاسيوم (> 6.0) يسبب تطاول PR وتموج T والانسمام بطيني."),
    Triple("الكرياتينين (Serum Cr)", "0.6–1.2 mg/dL", "المؤشر الأساسي لتقييم الوظيفة الكلوية وتصفية CrCl."),
    Triple("البيليروبين الكلي", "0.3–1.2 mg/dL", "الارتفاع المباشر يشير لركود صفراوي أو انسداد الطرق الصفراوية."),
    Triple("كريات الدم البيضاء (WBC)", "4,500–11,000 /μL", "الارتفاع يشير غالباً لعدوى أو التهاب حاد؛ الانخفاض يرفع خطر العدوى الشديدة."),
    Triple("العدلات % (Neutrophils %)", "40–70%", "ارتفاع النسبة مع ارتفاع WBC يرجح عدوى جرثومية حادة."),
    Triple("الصفيحات الدموية (Platelets)", "150,000–450,000 /μL", "خطر النزف العفوي يرتفع عندما تنخفض الصفيحات دون 10,000–20,000 /μL."),
    Triple("الحجم الكريوي الوسطي (MCV)", "80–100 fL", "< 80 صغير الكريات (نقص حديد، تالاسيميا) • > 100 كبير الكريات (عوز B12/فولات)."),
    Triple("غلوكوز الصيام (Fasting Glucose)", "70–99 mg/dL", "100–125 صياماً = ما قبل السكري؛ ≥ 126 في مناسبتين = داء سكري."),
    Triple("الهيموغلوبين السكري (HbA1c)", "<5.7%", "5.7–6.4% = ما قبل السكري؛ ≥ 6.5% = داء سكري؛ يعكس متوسط الغلوكوز لشهرين إلى ثلاثة."),
    Triple("ناقلة أمين الألانين (ALT)", "7–56 U/L", "ارتفاعها الشديد (> 10 أضعاف) يرجح أذية كبدية حادة خلوياً (التهاب كبد حاد)."),
    Triple("ناقلة أمين الأسبارتات (AST)", "10–40 U/L", "ترتفع في الأذية الكبدية وأيضاً في أذية العضلات واحتشاء القلب."),
    Triple("الفوسفاتاز القلوية (ALP)", "44–147 U/L", "الارتفاع مع ارتفاع البيليروبين يرجح ركوداً صفراوياً؛ ارتفاعها المعزول قد يكون عظمي المنشأ."),
    Triple("الألبومين (Albumin)", "3.5–5.0 g/dL", "انخفاضه يشير لسوء تغذية أو مرض كبدي مزمن أو فقدان بروتيني (كلوي أو معوي)."),
    Triple("الكالسيوم الكلي (Total Calcium)", "8.5–10.2 mg/dL", "يُصحح بإضافة 0.8 mg/dL لكل انخفاض 1 g/dL في ألبومين المصل عن 4.0."),
    Triple("المغنيسيوم (Magnesium)", "1.7–2.2 mg/dL", "نقصه يسبب نقص بوتاسيوم وكالسيوم مقاوماً للتصحيح واضطرابات نظم."),
    Triple("الفوسفات (Phosphate)", "2.5–4.5 mg/dL", "انخفاضه الشديد يسبب ضعفاً عضلياً وانحلالاً عضلياً؛ ارتفاعه يرافق القصور الكلوي."),
    Triple("يوريا الدم (Urea / BUN)", "7–20 mg/dL", "ارتفاعها مع كرياتينين طبيعي نسبياً يرجح نقص حجم أو نزفاً هضمياً علوياً أو حمية غنية بالبروتين."),
    Triple(
        "تروبونين عالي الحساسية (hs-Troponin)",
        "حسب الفحص: hs-cTnT أنثى <14 ng/L • ذكر <22 ng/L",
        "أي قيمة فوق الحد الأعلى المرجعي (المئين 99) تعني أذية عضلة قلبية؛ التشخيص النهائي يعتمد السياق السريري " +
            "والتغير التسلسلي."
    ),
    Triple("الهرمون المنبه للدرق (TSH)", "0.4–4.0 mIU/L", "ارتفاعه مع انخفاض T4 الحر = قصور درق أولي؛ انخفاضه مع ارتفاع T4 الحر = فرط درق."),
    Triple("زمن البروثرومبين (PT)", "11–13.5 sec", "يطول في عوز عوامل التخثر ونقص فيتامين K وأمراض الكبد؛ يختلف قليلاً حسب الكاشف المخبري."),
    Triple("النسبة المعيارية الدولية (INR)", "0.8–1.1", "الهدف العلاجي عند مميعات الوارفارين عادة 2.0–3.0 حسب الاستطباب."),
    Triple("زمن الثرومبوبلاستين الجزئي المنشط (aPTT)", "25–35 sec", "يطول عند استخدام الهيبارين غير المجزأ وعوز عوامل المسار الداخلي."),
    Triple("البروتين المتفاعل C (CRP)", "<10 mg/L", "يرتفع سريعاً في العدوى والالتهاب الحاد؛ قيم > 100 mg/L ترجح عدوى جرثومية شديدة."),
    Triple(
        "سرعة ترسب الكريات (ESR)",
        "ذكر: 0–15 mm/hr • أنثى: 0–20 mm/hr",
        "علامة التهابية بطيئة وغير نوعية؛ ترتفع مع العمر وفقر الدم وأمراض المناعة الذاتية."
    ),
    Triple(
        "كيناز الكرياتين (CK)",
        "ذكر: 55–170 U/L • أنثى: 30–135 U/L",
        "ارتفاعه الشديد يرجح انحلالاً عضلياً أو أذية عضلية؛ يرتفع باعتدال بعد الجهد العضلي الشديد."
    ),
    Triple("اللاكتات (Lactate)", "0.5–2.2 mmol/L", "≥ 4 mmol/L مع علامات نقص إرواء = صدمة وحماض لاكتيكي ويستدعي إنعاشاً فورياً.")
)

@Composable
internal fun LabValuesRow(lab: Triple<String, String, String>) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(lab.first, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
            Spacer(modifier = Modifier.height(2.dp))
            Text(sy.medpro.watani.data.tr("المجال الطبيعي: ${lab.second}"), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = successInk())
            Spacer(modifier = Modifier.height(4.dp))
            Text(lab.third, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f))
        }
    }
}

@Composable
internal fun LabQuizFinishedCard(score: Int, total: Int, onRestart: () -> Unit) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = brandInk().copy(alpha = 0.1f)),
        border = BorderStroke(1.dp, lineColor()),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(sy.medpro.watani.data.tr("انتهى الاختبار!"), fontWeight = FontWeight.Bold, fontSize = 18.sp, color = brandInk())
            Text(sy.medpro.watani.data.tr("نتيجتك: $score من $total"), fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Button(
                onClick = onRestart,
                colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                shape = MaterialTheme.shapes.medium
            ) {
                Text(sy.medpro.watani.data.tr("إعادة الاختبار"))
            }
        }
    }
}

@Composable
internal fun LabQuizQuestionCard(current: LabQuizCase) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(sy.medpro.watani.data.tr(current.valuesText), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
            Text(current.question, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
internal fun LabQuizOptionCard(
    option: String,
    isSelected: Boolean,
    submitted: Boolean,
    isCorrect: Boolean,
    onSelect: () -> Unit
) {
    val bg = when {
        submitted && isCorrect -> MaterialTheme.colorScheme.primaryContainer
        submitted && isSelected && !isCorrect -> MaterialTheme.colorScheme.errorContainer
        isSelected -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.surface
    }
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = bg),
        modifier = Modifier.fillMaxWidth().clickable(enabled = !submitted) { onSelect() }
    ) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = isSelected, onClick = { if (!submitted) onSelect() })
            Spacer(modifier = Modifier.width(8.dp))
            Text(option, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
internal fun LabQuizResultCard(
    current: LabQuizCase,
    selectedOption: Int?,
    isLast: Boolean,
    onNext: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(sy.medpro.watani.data.tr(if (selectedOption == current.correctIndex) "إجابة صحيحة ✓" else "إجابة خاطئة — الصحيح: ${current.options[current.correctIndex]}"),
                fontWeight = FontWeight.Bold, fontSize = 15.sp,
                color = if (selectedOption == current.correctIndex) successInk() else MaterialTheme.colorScheme.error
            )
            Text(current.explanation, fontSize = 13.sp, lineHeight = 22.sp)
        }
    }
    Button(
        onClick = onNext,
        colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth().height(52.dp)
    ) {
        Text(sy.medpro.watani.data.tr(if (isLast) "إنهاء الاختبار" else "السؤال التالي"), fontWeight = FontWeight.Bold, fontSize = 16.sp)
    }
}

@Composable
internal fun LabQuizSubmitButton(enabled: Boolean, onSubmit: () -> Unit) {
    Button(
        onClick = onSubmit,
        enabled = enabled,
        colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth().height(52.dp)
    ) {
        Text(sy.medpro.watani.data.tr("تأكيد الإجابة"), fontWeight = FontWeight.Bold, fontSize = 16.sp)
    }
}
