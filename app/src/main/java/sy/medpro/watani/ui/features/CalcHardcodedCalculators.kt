@file:Suppress("MaxLineLength") // نصوص عربية طويلة

package sy.medpro.watani.ui.features

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import sy.medpro.watani.ui.drawer.DrawerScreenScaffold
import sy.medpro.watani.ui.isMediumWidth
import sy.medpro.watani.ui.isWideWindow
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.lineColor

// Wave 5 cluster 5 batch 5.2: moved verbatim from
// NewClinicalFeaturesScreens.kt (same package) — the spec-block
// family split out for the host file's TooManyFunctions cure;
// behaviour unchanged.

// Interactive clinical scores (replacing the former static text cards).
// Sources: Wells et al. DVT 2003 / PE 2000, Teasdale & Jennett GCS 1974,
// Lip et al. / ESC AF guideline CHA2DS2-VASc. All cutoffs verified
// against the published criteria before wiring.

/**
 * شاشة تفصيل إحدى الحاسبات الأربع المبرمجة مباشرة: مكوّنها القائم
 * كما هو دون أي تغيير في محتواه الداخلي.
 */
@Composable
internal fun HardcodedCalcDetailScreen(toolKey: String, onBack: () -> Unit) {
    BackHandler { onBack() }
    DrawerScreenScaffold(title = sy.medpro.watani.data.tr("الحاسبات الطبية"), onBack = onBack) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            when (toolKey) {
                "wells_dvt" -> item { WellsDvtCalculator() }
                "wells_pe" -> item { WellsPeCalculator() }
                "gcs" -> item { GcsCalculator() }
                else -> item { ChaCalculator() }
            }
        }
    }
}

@Composable
private fun ScoreResultCard(scoreText: String, band: String, action: String) {
    // Tablet 1.2.75: the result card is capped at 720 dp and centred
    // instead of stretching across a tablet.
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = brandInk().copy(alpha = 0.1f)),
        border = BorderStroke(1.dp, lineColor()),
        modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(sy.medpro.watani.data.tr("النتيجة: $scoreText"), fontWeight = FontWeight.Bold, fontSize = 17.sp, color = brandInk())
            Text(sy.medpro.watani.data.tr("التصنيف: $band"), fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Text(action, fontSize = 13.sp, lineHeight = 25.sp)
        }
    }
    }
}

/** One check row's data, so [CheckRowsGrid] can lay rows out. */
private class CheckRowSpec(
    val label: String,
    val points: String,
    val checked: Boolean,
    val onToggle: (Boolean) -> Unit
)

/**
 * Tablet 1.2.75: the check rows of the hardcoded scores render two
 * per row at ≥600 dp (chunked rows) and one per row on phones —
 * the same rows, the same order, the same state.
 */
@Composable
private fun CheckRowsGrid(specs: List<CheckRowSpec>) {
    if (isMediumWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            specs.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { spec ->
                        Box(modifier = Modifier.weight(1f)) {
                            CheckRow(spec.label, spec.points, spec.checked, spec.onToggle)
                        }
                    }
                    if (row.size == 1) Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    } else {
        specs.forEach { spec ->
            CheckRow(spec.label, spec.points, spec.checked, spec.onToggle)
        }
    }
}

@Composable
private fun CheckRow(label: String, points: String, checked: Boolean, onToggle: (Boolean) -> Unit) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth().clickable { onToggle(!checked) }
    ) {
        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = checked, onCheckedChange = { onToggle(it) })
            Spacer(modifier = Modifier.width(8.dp))
            Text(sy.medpro.watani.data.tr(label), fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            Text(points, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = brandInk())
        }
    }
}

@Composable
private fun WellsDvtCalculator() {
    val labels = listOf(
        "سرطان نشط (علاج خلال 6 أشهر أو تلطيفي)" to 1,
        "شلل أو ضعف أو جبس حديث بالطرف السفلي" to 1,
        "ملازمة الفراش ≥ 3 أيام أو جراحة كبرى خلال 12 أسبوعًا" to 1,
        "إيلام موضعي على مسار الوريد العميق" to 1,
        "تورم الساق بالكامل" to 1,
        "تورم الربلة ≥ 3 سم عن الساق الأخرى (10 سم تحت حدبة الظنبوب)" to 1,
        "وذمة انطباعية محصورة بالساق المصابة" to 1,
        "أوردة سطحية جانبية (غير دوالية)" to 1,
        "خثار وريدي عميق موثق سابقًا" to 1,
        "تشخيص بديل مساوٍ أو أرجح من الخثار" to WELLS_DVT_ALTERNATIVE_DIAGNOSIS_POINTS
    )
    val checked = remember { mutableStateListOf<Boolean>().apply { repeat(labels.size) { add(false) } } }
    val score = labels.indices.sumOf { if (checked[it]) labels[it].second else 0 }
    val (band, action) = when {
        score <= 0 -> "احتمال منخفض" to "D-dimer عالي الحساسية: إذا كان سلبيًا يُستبعد الخثار دون تصوير؛ وإذا كان إيجابيًا يُجرى إيكو دوبلكس مضغوط."
        score <= 2 -> "احتمال متوسط" to "يُجرى D-dimer مع إيكو دوبلكس مضغوط للأوردة القريبة حسب السياق السريري."
        else -> "احتمال مرتفع" to "إيكو دوبلكس مضغوط مباشرة؛ لا يُعتمد على D-dimer وحده لنفي الخثار."
    }
    val twoTier = if (score >= 2) "مرجح (Likely)" else "غير مرجح (Unlikely)"
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(sy.medpro.watani.data.tr("معيار Wells لخثار الأوردة العميقة (Wells DVT) — اختر الموجود لدى المريض:"), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
        CheckRowsGrid(labels.mapIndexed { idx, (label, pts) ->
            CheckRowSpec(label, if (pts >= 0) "+$pts" else "$pts", checked[idx]) { checked[idx] = it }
        })
        ScoreResultCard("$score", "$band — النموذج ثنائي المستوى: $twoTier", action)
        Text(sy.medpro.watani.data.tr("المصدر: Wells et al., Lancet 1997 / Wells 2003 (ثلاثي المستوى: ≤0 منخفض، 1-2 متوسط، ≥3 مرتفع؛ ثنائي " +
                "المستوى: ≤1 غير مرجح، ≥2 مرجح)."),
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
        )
    }
}

@Composable
private fun WellsPeCalculator() {
    val labels = listOf(
        "علامات سريرية لخثار وريدي عميق (تورم ساق + ألم بالجس)" to WELLS_PE_MAJOR_POINTS,
        "تشخيص بديل أقل ترجيحًا من الانصمام الرئوي" to WELLS_PE_MAJOR_POINTS,
        "سرعة قلب > 100 ضربة/دقيقة" to WELLS_PE_MINOR_POINTS,
        "تثبيت ≥ 3 أيام أو جراحة خلال الأسابيع الأربعة الماضية" to WELLS_PE_MINOR_POINTS,
        "خثار أو انصمام سابق موثق" to WELLS_PE_MINOR_POINTS,
        "نفث دموي" to 1.0,
        "خباثة (علاج جارٍ أو خلال 6 أشهر أو تلطيفي)" to 1.0
    )
    val checked = remember { mutableStateListOf<Boolean>().apply { repeat(labels.size) { add(false) } } }
    val score = labels.indices.sumOf { if (checked[it]) labels[it].second else 0.0 }
    val scoreText = if (score % 1.0 == 0.0) score.toInt().toString() else String.format(Locale.US, "%.1f", score)
    val (band, action) = when {
        score < 2.0 -> "احتمال منخفض" to "D-dimer عالي الحساسية: إذا كان سلبيًا يُستبعد الانصمام دون تصوير."
        score <= WELLS_PE_MODERATE_MAX -> "احتمال متوسط" to "D-dimer عالي الحساسية أو تصوير مقطعي وعائي رئوي (CTPA) حسب التوافر والسياق."
        else -> "احتمال مرتفع" to "تصوير مقطعي وعائي رئوي (CTPA) مباشرة؛ لا يُعتمد على D-dimer لنفي الانصمام."
    }
    val twoTier = if (score > WELLS_PE_TWO_TIER_THRESHOLD) "مرجح (Likely)" else "غير مرجح (Unlikely)"
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(sy.medpro.watani.data.tr("معيار Wells للانصمام الرئوي (Wells PE) — اختر الموجود لدى المريض:"), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
        CheckRowsGrid(labels.mapIndexed { idx, (label, pts) ->
            val ptsText = if (pts % 1.0 == 0.0) "+${pts.toInt()}" else "+$pts"
            CheckRowSpec(label, ptsText, checked[idx]) { checked[idx] = it }
        })
        ScoreResultCard(scoreText, "$band — النموذج ثنائي المستوى: $twoTier", action)
        Text(sy.medpro.watani.data.tr("المصدر: Wells et al., Thromb Haemost 2000 (ثلاثي المستوى: <2 منخفض، 2-6 متوسط، >6 مرتفع؛ ثنائي المستوى: " +
                "≤4 غير مرجح، >4 مرجح)."),
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
        )
    }
}

@Composable
private fun GcsRadioGroup(title: String, options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(sy.medpro.watani.data.tr(title), fontWeight = FontWeight.Bold, fontSize = 14.sp, color = brandInk())
        options.forEachIndexed { idx, opt ->
            val value = idx + 1
            Row(
                modifier = Modifier.fillMaxWidth().clickable { onSelect(value) }.padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(selected = selected == value, onClick = { onSelect(value) })
                Spacer(modifier = Modifier.width(8.dp))
                Text(opt, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun GcsCalculator() {
    // F-11: axes start UNSELECTED (null) and no result card is shown
    // until the examiner has actually chosen all three — the old
    // defaults (4/5/6) presented a ready-made "15/15 — إصابة خفيفة"
    // before any input, which could be misread as a real assessment.
    var eye by remember { mutableStateOf<Int?>(null) }
    var verbal by remember { mutableStateOf<Int?>(null) }
    var motor by remember { mutableStateOf<Int?>(null) }
    val total = if (eye != null && verbal != null && motor != null) eye!! + verbal!! + motor!! else null
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(sy.medpro.watani.data.tr("مقياس غلاسكو للغيبوبة (GCS) — اختر أفضل استجابة في كل محور:"), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
        // Tablet 1.2.75: the three GCS axes sit side by side at
        // ≥600 dp instead of one long stacked column.
        val eyeGroup: @Composable () -> Unit = {
            GcsRadioGroup("الاستجابة العينية (1-4)", listOf("لا يفتح عينيه (1)", "للألم (2)", "للصوت (3)", "تلقائيًا (4)"), eye ?: 0) { eye = it }
        }
        val verbalGroup: @Composable () -> Unit = {
            GcsRadioGroup(
                "الاستجابة اللفظية (1-5)",
                listOf("لا استجابة (1)", "أصوات غير مفهومة (2)", "كلمات غير مناسبة (3)", "مرتبك (4)", "موجه (5)"),
                verbal ?: 0
            ) { verbal = it }
        }
        val motorGroup: @Composable () -> Unit = {
            GcsRadioGroup(
                "الاستجابة الحركية (1-6)",
                listOf(
                    "لا استجابة (1)",
                    "بسط (2)",
                    "انثناء شاذ (3)",
                    "انسحاب من الألم (4)",
                    "يحدد الألم (5)",
                    "يطيع الأوامر (6)"
                ),
                motor ?: 0
            ) { motor = it }
        }
        if (isWideWindow()) { // tabletCardsRoomy: GCS three columns only on wide windows
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Box(modifier = Modifier.weight(1f)) { eyeGroup() }
                Box(modifier = Modifier.weight(1f)) { verbalGroup() }
                Box(modifier = Modifier.weight(1f)) { motorGroup() }
            }
        } else {
            eyeGroup()
            verbalGroup()
            motorGroup()
        }
        if (total != null) {
            val (band, action) = when (total) {
                in GCS_MILD_MIN..GCS_MILD_MAX -> "إصابة خفيفة" to "مراقبة وتصوير حسب الموجودات؛ إعادة التقييم المتكررة."
                in GCS_MODERATE_MIN..GCS_MODERATE_MAX -> "إصابة متوسطة" to "مراقبة حثيثة وتصوير دماغي؛ استشارة جراحة الأعصاب حسب السبب."
                else -> "إصابة وخيمة (غيبوبة)" to "تُقيَّم الحاجة لتأمين الطريق الهوائي والتنبيب فورًا مع الإنعاش والتصوير الإسعافي."
            }
            ScoreResultCard("$total / 15  (عيني $eye + لفظي $verbal + حركي $motor)", band, action)
        } else {
            Text(sy.medpro.watani.data.tr("اختر الاستجابة في المحاور الثلاثة لعرض النتيجة."), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
        }
        Text(sy.medpro.watani.data.tr("المصدر: Teasdale & Jennett 1974 (13-15 خفيف، 9-12 متوسط، ≤8 وخيم)."),
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
        )
    }
}

@Composable
private fun ChaCalculator() {
    var chf by remember { mutableStateOf(false) }
    var htn by remember { mutableStateOf(false) }
    var dm by remember { mutableStateOf(false) }
    var stroke by remember { mutableStateOf(false) }
    var vascular by remember { mutableStateOf(false) }
    var female by remember { mutableStateOf(false) }
    var ageGroup by remember { mutableIntStateOf(0) } // 0: <65, 1: 65-74 (+1), 2: ≥75 (+2)
    val score = chaScore(ChaFactors(ChaComorbidities(chf, htn, dm, stroke, vascular), female, ageGroup))
    val recommendation = chaRecommendation(female, score)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(sy.medpro.watani.data.tr("مقياس CHA2DS2-VASc (رجفان أذيني) — اختر الموجود لدى المريض:"), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
        CheckRowsGrid(
            listOf(
                CheckRowSpec("قصور قلب احتقاني أو خلل وظيفة بطين أيسر (C)", "+1", chf) { chf = it },
                CheckRowSpec("ارتفاع ضغط الدم (H)", "+1", htn) { htn = it },
                CheckRowSpec("داء سكري (D)", "+1", dm) { dm = it },
                CheckRowSpec("سكتة دماغية أو نوبة إقفارية عابرة أو انصمام جهازي سابق (S2)", "+2", stroke) { stroke = it },
                CheckRowSpec("مرض وعائي (احتشاء سابق أو مرض شرياني محيطي أو لويحة أبهرية) (V)", "+1", vascular) { vascular = it },
                CheckRowSpec("الجنس أنثى (Sc)", "+1", female) { female = it }
            )
        )
        Text(sy.medpro.watani.data.tr("الفئة العمرية (A):"), fontWeight = FontWeight.Bold, fontSize = 14.sp, color = brandInk())
        Row(modifier = Modifier.fillMaxWidth().clickable { ageGroup = 0 }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = ageGroup == 0, onClick = { ageGroup = 0 })
            Spacer(modifier = Modifier.width(8.dp))
            Text(sy.medpro.watani.data.tr("أقل من 65 سنة (0)"), fontSize = 14.sp, fontWeight = FontWeight.Medium)
        }
        Row(modifier = Modifier.fillMaxWidth().clickable { ageGroup = 1 }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = ageGroup == 1, onClick = { ageGroup = 1 })
            Spacer(modifier = Modifier.width(8.dp))
            Text(sy.medpro.watani.data.tr("65-74 سنة (+1)"), fontSize = 14.sp, fontWeight = FontWeight.Medium)
        }
        Row(modifier = Modifier.fillMaxWidth().clickable { ageGroup = 2 }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = ageGroup == 2, onClick = { ageGroup = 2 })
            Spacer(modifier = Modifier.width(8.dp))
            Text(sy.medpro.watani.data.tr("75 سنة أو أكثر (+2)"), fontSize = 14.sp, fontWeight = FontWeight.Medium)
        }
        ScoreResultCard(
            "$score",
            recommendation,
            "عتبات التوصية: الرجال ≥2 والنساء ≥3 → مضاد تخثر فموي؛ الرجال 1 والنساء 2 → يُنظر فيه؛ أقل من ذلك → لا " +
                "يُستطب."
        )
        Text(sy.medpro.watani.data.tr("المصدر: Lip et al. / ESC Atrial Fibrillation guideline (CHA2DS2-VASc)."),
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
        )
    }
}

// Lab quiz (library tab + quiz tab pattern, mirroring AuscultationTrainerScreen).
