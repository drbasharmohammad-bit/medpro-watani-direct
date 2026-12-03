package sy.medpro.watani.ui.clinical

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.drawer.DrawerScreenScaffold
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.MaroonDeep
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.errorInk
import sy.medpro.watani.ui.theme.goldInk
import sy.medpro.watani.ui.theme.successInk
import sy.medpro.watani.ui.theme.warningInk
import java.util.Locale

enum class BedsideClinicalTab(val titleAr: String) {
    ICU_INFUSIONS("تسريب العناية (ICU Drips)"),
    FLUIDS_AND_BURNS("السوائل والشوارد والحروق"),
    RENAL_ANTIBIOTICS("الصادات والقصور الكلوي (Sanford)"),
    PEDIATRIC_DOSING("جرعات الأطفال (Harriet Lane)")
}

data class VasopressorDrug(
    val id: String,
    val nameAr: String,
    val nameEn: String,
    val standardDilutionMg: Float,
    val standardVolumeMl: Float,
    val minDoseMcgKgMin: Float,
    val maxDoseMcgKgMin: Float,
    val defaultDoseMcgKgMin: Float,
    val receptorProfile: String,
    val firstLineIndicationAr: String,
    val clinicalWarningAr: String
)

data class RenalDrugGuide(
    val nameEn: String,
    val classAr: String,
    val normalDose: String,
    val crCl30To50: String,
    val crCl10To29: String,
    val crClUnder10OrHd: String,
    val clinicalNoteAr: String
)

data class PediatricMedication(
    val nameAr: String,
    val nameEn: String,
    val indicationAr: String,
    val doseMgPerKg: Float,
    val frequencyAr: String,
    val maxSingleDoseMg: Float,
    val suspensionMgPer5Ml: Float, // 0f if IV/IM only
    val noteAr: String
)

object AccreditedBedsideCatalog {
    val icuDrugs = listOf(
        VasopressorDrug(
            id = "norepinephrine",
            nameAr = "النورإيبينفرين (Norepinephrine / Levophed)",
            nameEn = "Norepinephrine",
            standardDilutionMg = VASOPRESSOR_STANDARD_DILUTION_MG,
            standardVolumeMl = 250f, // 16 mcg/mL
            minDoseMcgKgMin = 0.05f,
            maxDoseMcgKgMin = 0.50f,
            defaultDoseMcgKgMin = 0.10f,
            receptorProfile = "α1 >>>> β1 (مقبض وعائي قوي مع أثر إيجابي التقلص المعتدل)",
            firstLineIndicationAr = "الخط الأول المطلق في الصدمة الإنتانية (Septic Shock) والصدمة التوزعية ومعظم حالات الصدمة القلبية.",
            clinicalWarningAr =
                "يُسرّب عبر قثطرة وريدية مركزية؛ في حال التسرب تحت الجلد (Extravasation) يُحقن الفينتولامين " +
                    "(Phentolamine) موضعياً فوراً لمنع النخر."
        ),
        VasopressorDrug(
            id = "epinephrine",
            nameAr = "الإيبينفرين / الأدرينالين (Epinephrine)",
            nameEn = "Epinephrine",
            standardDilutionMg = VASOPRESSOR_STANDARD_DILUTION_MG,
            standardVolumeMl = 250f, // 16 mcg/mL
            minDoseMcgKgMin = 0.02f,
            maxDoseMcgKgMin = 0.40f,
            defaultDoseMcgKgMin = 0.08f,
            receptorProfile = "β1 = β2 (بجرعات منخفضة) و α1 (بجرعات عالية)",
            firstLineIndicationAr = "الخط الأول في الصدمة التأقية (Anaphylactic Shock) والخط الثاني المضاف للنورإيبينفرين في الصدمة الإنتانية المعندة.",
            clinicalWarningAr = "قد يسبب تسرع قلب واضطرابات نظم وارتفاع لاكتات المصل العابر (تحلل الغليكوجين بوساطة β2)."
        ),
        VasopressorDrug(
            id = "dobutamine",
            nameAr = "الدوبوتامين (Dobutamine)",
            nameEn = "Dobutamine",
            standardDilutionMg = 250f,
            standardVolumeMl = 250f, // 1000 mcg/mL
            minDoseMcgKgMin = 2.0f,
            maxDoseMcgKgMin = 20.0f,
            defaultDoseMcgKgMin = 5.0f,
            receptorProfile = "β1 > β2 (مقوٍّ لعضلة القلب Inotrope مع توسع وعائي محيطي خفيف)",
            firstLineIndicationAr = "الصدمة القلبية (Cardiogenic Shock) وقصور القلب الحاد المترافق مع نقص نتاج قلبي شديد.",
            clinicalWarningAr = "قد يخفض الضغط الشرياني إذا كان المريض ناقص الحجم؛ يُشارك مع النورإيبينفرين إذا كان الضغط الانقباضي < 85 mmHg."
        ),
        VasopressorDrug(
            id = "dopamine",
            nameAr = "الدوبامين (Dopamine)",
            nameEn = "Dopamine",
            standardDilutionMg = 400f,
            standardVolumeMl = 250f, // 1600 mcg/mL
            minDoseMcgKgMin = 2.0f,
            maxDoseMcgKgMin = 20.0f,
            defaultDoseMcgKgMin = 7.0f,
            receptorProfile = "D1 (2-5) • β1 (5-10) • α1 (> 10 mcg/kg/min)",
            firstLineIndicationAr = "بطء القلب العرضي غير المستجيب للأتروبين أو بديل في الصدمة المترافقة ببطء قلب.",
            clinicalWarningAr = "لم يعد خطاً أول في الصدمة الإنتانية (Surviving Sepsis) لأنه يسبب تسرع قلب ولانظميات أكثر من النورإيبينفرين."
        )
    )

    val renalAntibiotics = listOf(
        RenalDrugGuide(
            nameEn = "Vancomycin (IV)",
            classAr = "Glycopeptide (MRSA & إيجابيات الغرام المعندة)",
            normalDose = "15–20 mg/kg كل 8–12 ساعة",
            crCl30To50 = "15 mg/kg كل 24 ساعة",
            crCl10To29 = "15 mg/kg كل 24–48 ساعة (حسب التركيز الأصغري Trough)",
            crClUnder10OrHd = "جرعة تحميل 15–25 mg/kg ثم إعادة الجرعة حسب Trough بعد التحال",
            clinicalNoteAr = "الهدف العلاجي لـ Trough هو 15–20 mcg/mL في الإنتانات الخطيرة (ذات الرئة، التهاب الشغاف، السحايا)."
        ),
        RenalDrugGuide(
            nameEn = "Meropenem (IV)",
            classAr = "Carbapenem (طيف واسع ومقاوم لـ ESBL)",
            normalDose = "1 g كل 8 ساعات (2 g كل 8 ساعات في التهاب السحايا)",
            crCl30To50 = "1 g كل 12 ساعة",
            crCl10To29 = "500 mg كل 12 ساعة",
            crClUnder10OrHd = "500 mg كل 24 ساعة (يُعطى بعد جلسة التحال الدموي)",
            clinicalNoteAr = "أقل إحداثاً للاختلاجات من الـ Imipenem."
        ),
        RenalDrugGuide(
            nameEn = "Piperacillin-Tazobactam (Zosyn)",
            classAr = "Antipseudomonal Penicillin + β-Lactamase Inhibitor",
            normalDose = "4.5 g IV كل 6 ساعات (أو كل 8 ساعات)",
            crCl30To50 = "3.375 g كل 6 ساعات (أو 4.5 g كل 8 ساعات)",
            crCl10To29 = "2.25 g كل 6–8 ساعات",
            crClUnder10OrHd = "2.25 g كل 8–12 ساعة + جرعة إضافية 0.75 g بعد التحال",
            clinicalNoteAr = "مشاركته مع Vancomycin تزيد خطر الأذية الكلوية الحادة؛ يفضل Cefepime أو Meropenem عند الإمكان."
        ),
        RenalDrugGuide(
            nameEn = "Ciprofloxacin (IV / PO)",
            classAr = "Fluoroquinolone (سلبيات الغرام والزائفة الزنجارية)",
            normalDose = "500–750 mg PO كل 12 ساعة (أو 400 mg IV كل 8–12 ساعة)",
            crCl30To50 = "500 mg PO كل 12 ساعة (لا تغيير غالباً إلا بالجرعات القصوى)",
            crCl10To29 = "250–500 mg PO كل 18–24 ساعة (أو 400 mg IV كل 24 ساعة)",
            crClUnder10OrHd = "250–500 mg كل 24 ساعة بعد جلسة التحال",
            clinicalNoteAr = "تجنبه في الحمل والأطفال ومرضى الوهن العضلي الوخيم وتطاول QT."
        ),
        RenalDrugGuide(
            nameEn = "Enoxaparin (Clexane - العلاجي)",
            classAr = "هيبارين منخفض الوزن الجزيئي (LMWH)",
            normalDose = "1 mg/kg تحت الجلد SC كل 12 ساعة",
            crCl30To50 = "1 mg/kg SC كل 12 ساعة (مراقبة حذرة)",
            crCl10To29 = "1 mg/kg SC كل 24 ساعة فقط! (نصف الجرعة اليومية)",
            crClUnder10OrHd = "يفضل التحويل إلى الهيبارين غير المجزأ (UFH) الوريدي",
            clinicalNoteAr = "في القصور الكلوي الشديد (CrCl < 30) يتراكم الـ Enoxaparin ويرتفع خطر النزف، لذا يُفضل الهيبارين العادي UFH لأن إطراحه غير كلوي."
        ),
        RenalDrugGuide(
            nameEn = "Ceftriaxone (Rocephin)",
            classAr = "سيفالوسبورين الجيل الثالث",
            normalDose = "1–2 g IV/IM كل 24 ساعة (2 g كل 12 ساعة في السحايا)",
            crCl30To50 = "لا يحتاج إلى أي تعديل كلوي!",
            crCl10To29 = "لا يحتاج إلى أي تعديل كلوي!",
            crClUnder10OrHd = "لا يحتاج تعديلاً (بشرط عدم تجاوز 2 g/day في القصور الكبدي والكلوي المشترك)",
            clinicalNoteAr = "يُطرح عبر الصفراء والكبد والكلية معاً، لذلك فهو الصاد المفضل في القصور الكلوي دون حاجة لتعديل الجرعة."
        )
    )

    val pediatricDrugs = listOf(
        PediatricMedication(
            nameAr = "باراسيتامول (Paracetamol / Acetaminophen)",
            nameEn = "Paracetamol",
            indicationAr = "خافض حرارة ومسكن ألم (الخط الأول الآمن منذ الولادة)",
            doseMgPerKg = 15f,
            frequencyAr = "كل 4–6 ساعات (بحد أقصى 5 جرعات/24 ساعة)",
            maxSingleDoseMg = CATALOG_MAX_SINGLE_DOSE_1000_MG,
            suspensionMgPer5Ml = 120f, // 120 mg / 5 mL standard syrup
            noteAr = "الجرعة السمية الحادة التي تستدعي N-Acetylcysteine هي > 150 mg/kg."
        ),
        PediatricMedication(
            nameAr = "إيبوبروفين (Ibuprofen - للأطفال > 6 أشهر)",
            nameEn = "Ibuprofen",
            indicationAr = "خافض حرارة ومضاد التهاب غير ستيروئيدي",
            doseMgPerKg = CATALOG_DOSE_10_MG_PER_KG,
            frequencyAr = "كل 6–8 ساعات بعد الطعام",
            maxSingleDoseMg = 400f,
            suspensionMgPer5Ml = 100f, // 100 mg / 5 mL
            noteAr = "يُتجنب عند الرضع دون 6 أشهر وفي حالات التجفاف أو الحماق."
        ),
        PediatricMedication(
            nameAr = "أموكسيسيلين عالي الجرعة (High-Dose Amoxicillin)",
            nameEn = "Amoxicillin (Otitis Media / Sinusitis)",
            indicationAr = "الخط الأول في التهاب الأذن الوسطى الحاد وذات الرئة المكتسبة بالمجتمع",
            doseMgPerKg = 45f, // 45 mg/kg per dose q12h = 90 mg/kg/day
            frequencyAr = "كل 12 ساعة (إجمالي 90 mg/kg/day)",
            maxSingleDoseMg = CATALOG_MAX_SINGLE_DOSE_1000_MG,
            suspensionMgPer5Ml = 250f, // 250 mg / 5 mL
            noteAr = "الجرعة العالية (80–90 mg/kg/day) ضرورية للتغلب على المكورات الرئوية ناقصة الحساسية للبنسلين."
        ),
        PediatricMedication(
            nameAr = "سيفترياكسون (Ceftriaxone IV/IM)",
            nameEn = "Ceftriaxone",
            indicationAr = "الإنتانات الجرثومية الشديدة والتهاب السحايا الجرثومي",
            doseMgPerKg = CATALOG_DOSE_50_MG_PER_KG,
            frequencyAr = "كل 24 ساعة (أو 50 mg/kg كل 12 ساعة في التهاب السحايا)",
            maxSingleDoseMg = 2000f,
            suspensionMgPer5Ml = 0f,
            noteAr = "مضاد استطباب عند الولدان (< 28 يوماً) لخطر اليرقان النووي وترسب أملاح الكالسيوم؛ يُستبدل بـ Cefotaxime."
        ),
        PediatricMedication(
            nameAr = "بريدنيزولون فموي (Prednisolone - نوبة الربو / الخانوق)",
            nameEn = "Prednisolone",
            indicationAr = "نوبات الربو الحادة والتهاب الحنجرة والرغامى (الخانوق)",
            doseMgPerKg = 1.5f,
            frequencyAr = "مرة واحدة صباحاً لمدة 3–5 أيام دون حاجة لسحب تدريجي",
            maxSingleDoseMg = CATALOG_MAX_SINGLE_DOSE_60_MG,
            suspensionMgPer5Ml = 15f, // 15 mg / 5 mL
            noteAr = "في الخانوق (Croup) يُفضل الديكساميثازون جرعة وحيدة 0.6 mg/kg."
        )
    )
}

@Composable
fun BedsideDosingAndIcuSuiteScreen(
    initialTab: BedsideClinicalTab = BedsideClinicalTab.ICU_INFUSIONS,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    var selectedTab by remember { mutableStateOf(initialTab) }

    DrawerScreenScaffold(
        title = "حاسبات العناية المشددة والسوائل والجرعات السريرية",
        onBack = onBack
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(padding)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BedsideClinicalTab.entries.forEach { tab ->
                    val selected = selectedTab == tab
                    FilterChip(
                        selected = selected,
                        onClick = { selectedTab = tab },
                        label = { Text(tab.titleAr, fontWeight = FontWeight.Bold, fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaroonPrimary,
                            selectedLabelColor = Color.White
                        ),
                        modifier = Modifier.testTag("bedside_tab_${tab.name.lowercase()}")
                    )
                }
            }

            when (selectedTab) {
                BedsideClinicalTab.ICU_INFUSIONS -> IcuInfusionCalculatorPane()
                BedsideClinicalTab.FLUIDS_AND_BURNS -> FluidsAndParklandCalculatorPane()
                BedsideClinicalTab.RENAL_ANTIBIOTICS -> SanfordRenalAntibioticsPane()
                BedsideClinicalTab.PEDIATRIC_DOSING -> HarrietLanePediatricDosingPane()
            }
        }
    }
}

@Composable
private fun IcuInfusionCalculatorPane() {
    var selectedDrug by remember { mutableStateOf(AccreditedBedsideCatalog.icuDrugs.first()) }
    var weightKg by remember { mutableFloatStateOf(VASOPRESSOR_DEFAULT_WEIGHT_KG) }
    var doseMcgKgMin by remember(selectedDrug) { mutableFloatStateOf(selectedDrug.defaultDoseMcgKgMin) }

    val concentrationMcgPerMl = remember(selectedDrug) {
        (selectedDrug.standardDilutionMg * MG_TO_MCG) / selectedDrug.standardVolumeMl
    }
    val totalMcgPerMin = weightKg * doseMcgKgMin
    val rateMlPerHour = (totalMcgPerMin * MINUTES_PER_HOUR_F) / concentrationMcgPerMl
    val microDropsPerMin = rateMlPerHour // In microdrip set (60 gtt/mL), gtt/min == mL/hr

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "اختر الدواء الوعائي الفعال (Vasopressor / Inotrope):",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = brandInk()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    AccreditedBedsideCatalog.icuDrugs.forEach { drug ->
                        val isSelected = selectedDrug.id == drug.id
                        Surface(
                            color = if (isSelected) brandInk().copy(alpha = 0.1f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = UNSELECTED_ALPHA),
                            shape = RoundedCornerShape(10.dp),
                            border = if (isSelected) BorderStroke(1.5.dp, brandInk()) else null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .clickable { selectedDrug = drug }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        drug.nameAr, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                                        color = if (isSelected) brandInk() else MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "التمديد القياسي: ${drug.standardDilutionMg.toInt()} mg في " +
                                                "${drug.standardVolumeMl.toInt()} mL " +
                                                "(${concentrationMcgPerMl.toInt()} mcg/mL)",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                                    )
                                }
                                RadioButton(selected = isSelected, onClick = { selectedDrug = drug })
                            }
                        }
                    }
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("وزن المريض:", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text("${weightKg.toInt()} كغ", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = brandInk())
                    }
                    Slider(
                        value = weightKg,
                        onValueChange = { weightKg = it },
                        valueRange = 40f..WEIGHT_SLIDER_MAX_KG,
                        colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.primary, activeTrackColor = MaterialTheme.colorScheme.primary)
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("الجرعة المطلوبة (mcg/kg/min):", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text(
                            text = String.format(Locale.US, "%.2f mcg/kg/min", doseMcgKgMin),
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = brandInk()
                        )
                    }
                    Slider(
                        value = doseMcgKgMin,
                        onValueChange = { doseMcgKgMin = it },
                        valueRange = selectedDrug.minDoseMcgKgMin..selectedDrug.maxDoseMcgKgMin,
                        colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.primary, activeTrackColor = MaterialTheme.colorScheme.primary)
                    )
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaroonDeep),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text("نتيجة سرعة مضخة التسريب الوريدي الفورية", color = GoldAccent, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = String.format(Locale.US, "%.1f mL/hr", rateMlPerHour),
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 26.sp
                            )
                            Text(
                                text = "أو ${microDropsPerMin.toInt()} قطرة/دقيقة (بجهاز الميكرودريب 60 gtt/mL)",
                                color = Color.White.copy(alpha = WHITE_OVERLAY_ALPHA),
                                fontSize = 12.sp
                            )
                        }
                        Surface(
                            color = GoldAccent.copy(alpha = 0.2f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                text = String.format(Locale.US, "%.1f mcg/min", totalMcgPerMin),
                                color = GoldAccent,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider(color = Color.White.copy(alpha = 0.15f))
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("• الطيف المستقبلات: ${selectedDrug.receptorProfile}", color = Color.White, fontSize = 12.sp)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("• الاستطباب الأول: ${selectedDrug.firstLineIndicationAr}", color = Color.White, fontSize = 12.sp)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("• تنبيه سريري: ${selectedDrug.clinicalWarningAr}", color = GoldAccent, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

@Composable
private fun FluidsAndParklandCalculatorPane() {
    var patientWeightKg by remember { mutableFloatStateOf(BURN_DEFAULT_WEIGHT_KG) }
    var burnTbsaPercent by remember { mutableFloatStateOf(BURN_DEFAULT_TBSA_PERCENT) }
    var measuredSerumNa by remember { mutableFloatStateOf(DEFAULT_SERUM_NA) }

    // Parkland Formula = 4 mL * Weight(kg) * %TBSA (2nd & 3rd degree burns)
    val totalParklandMl = PARKLAND_COEF * patientWeightKg * burnTbsaPercent
    val first8HoursMl = totalParklandMl / 2f
    val first8HoursRate = first8HoursMl / PARKLAND_FIRST_PERIOD_HOURS
    val next16HoursRate = (totalParklandMl / 2f) / PARKLAND_SECOND_PERIOD_HOURS

    // Free Water Deficit in Hypernatremia = TBW (0.6 * Wt) * ((Na / 140) - 1)
    val totalBodyWaterL = TBW_FACTOR * patientWeightKg
    val freeWaterDeficitL = if (measuredSerumNa > NA_REFERENCE_F) {
        totalBodyWaterL * ((measuredSerumNa / NA_REFERENCE_F) - 1f)
    } else 0f

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "1. معادلة باركلاند لإنعاش الحروق (Parkland Burn Resuscitation - ATLS)",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = brandInk()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("وزن المريض:", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text("${patientWeightKg.toInt()} كغ", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = brandInk())
                    }
                    Slider(
                        value = patientWeightKg,
                        onValueChange = { patientWeightKg = it },
                        valueRange = 15f..130f,
                        colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.primary, activeTrackColor = MaterialTheme.colorScheme.primary)
                    )

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("نسبة مساحة الحرق (TBSA % للدرجة 2 و 3):", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text("${burnTbsaPercent.toInt()}%", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = errorInk())
                    }
                    Slider(
                        value = burnTbsaPercent,
                        onValueChange = { burnTbsaPercent = it },
                        valueRange = TBSA_SLIDER_MIN_PERCENT..80f,
                        colors = SliderDefaults.colors(thumbColor = errorInk(), activeTrackColor = errorInk())
                    )

                    Surface(
                        color = brandInk().copy(alpha = 0.08f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "إجمالي رينجر لاكتات (Ringer's Lactate) لأول 24 ساعة: ${totalParklandMl.toInt()} mL",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = brandInk()
                            )
                            Text(
                                text = "• أول 8 ساعات (من لحظة حدوث الحرق): ${first8HoursMl.toInt()} mL بمعدل ${first8HoursRate.toInt()} mL/hr",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "• الـ 16 ساعة التالية: ${first8HoursMl.toInt()} mL بمعدل ${next16HoursRate.toInt()} mL/hr",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "ملاحظة ATLS: المعيار الأهم لكفاية الإنعاش هو الصبيب البولي (0.5 mL/kg/hr عند البالغ و 1 mL/kg/hr عند الطفل).",
                                fontSize = 11.sp,
                                color = successInk(),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "2. حاسبة عجز الماء الحر في فرط صوديوم الدم (Free Water Deficit)",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = brandInk()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("صوديوم المصل الحالي (Na+):", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text("${measuredSerumNa.toInt()} mEq/L", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = brandInk())
                    }
                    Slider(
                        value = measuredSerumNa,
                        onValueChange = { measuredSerumNa = it },
                        valueRange = 142f..175f,
                        colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.primary, activeTrackColor = MaterialTheme.colorScheme.primary)
                    )

                    Surface(
                        color = warningInk().copy(alpha = 0.14f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = String.format(Locale.US, "عجز الماء الحر المقدر: %.2f ليتر (%.0f mL)", freeWaterDeficitL, freeWaterDeficitL * ML_PER_L),
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = brandInk()
                            )
                            Text(
                                text =
                                    "• قاعدة الأمان الذهبية (Harrison's): لا يجوز خفض أو رفع صوديوم المصل بأكثر من " +
                                        "8–10 mEq/L خلال 24 ساعة لتجنب الوذمة الدماغية (في فرط الصوديوم) أو انحلال " +
                                        "النخاعين الجسري المركزي ODS (في نقص الصوديوم).",
                                fontSize = 12.sp,
                                color = brandInk(),
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SanfordRenalAntibioticsPane() {
    var ageYears by remember { mutableFloatStateOf(DEFAULT_AGE_YEARS) }
    var weightKg by remember { mutableFloatStateOf(CRCL_DEFAULT_WEIGHT_KG) }
    var serumCreatinine by remember { mutableFloatStateOf(DEFAULT_CREATININE) }
    var isFemale by remember { mutableStateOf(false) }

    // Cockcroft-Gault Formula: ((140 - Age) * Weight) / (72 * SCr) * (0.85 if female)
    val crCl = remember(ageYears, weightKg, serumCreatinine, isFemale) {
        val base = ((COCKCROFT_AGE_BASE - ageYears) * weightKg) / (COCKCROFT_DENOMINATOR_COEF * serumCreatinine.coerceAtLeast(CREATININE_FLOOR))
        if (isFemale) base * COCKCROFT_FEMALE_FACTOR else base
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "حاسبة تصفية الكرياتينين (Cockcroft-Gault CrCl)",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = brandInk()
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            FilterChip(
                                selected = !isFemale,
                                onClick = { isFemale = false },
                                label = { Text("ذكر", fontSize = 11.sp) }
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            FilterChip(
                                selected = isFemale,
                                onClick = { isFemale = true },
                                label = { Text("أنثى (×0.85)", fontSize = 11.sp) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        "العمر: ${ageYears.toInt()} سنة • الوزن: ${weightKg.toInt()} كغ • الكرياتينين: " +
                            "${String.format(Locale.US, "%.1f", serumCreatinine)} mg/dL",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Slider(
                        value = serumCreatinine,
                        onValueChange = { serumCreatinine = it },
                        valueRange = CRCL_SLIDER_MIN..6.0f,
                        colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.primary, activeTrackColor = MaterialTheme.colorScheme.primary)
                    )

                    Surface(
                        color = when {
                            crCl < CRCL_MODERATE_MIN -> errorInk().copy(alpha = 0.12f)
                            crCl < CRCL_NORMAL_MIN -> warningInk().copy(alpha = 0.15f)
                            else -> successInk().copy(alpha = 0.12f)
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = String.format(Locale.US, "تصفية الكرياتينين المقدرة: %.0f mL/min", crCl),
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = if (crCl < CRCL_MODERATE_MIN) errorInk() else brandInk()
                            )
                            Text(
                                text = when {
                                    crCl >= CRCL_NORMAL_MIN -> "لا حاجة لتعديل معظم الصادات"
                                    crCl >= CRCL_MODERATE_MIN -> "قصور متوسط (تعديل واجب)"
                                    else -> "قصور شديد (تخفيض حاسم)"
                                },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        items(AccreditedBedsideCatalog.renalAntibiotics, key = { it.nameEn }) { drug ->
            val recommendedDose = when {
                crCl >= CRCL_NORMAL_MIN -> drug.normalDose
                crCl >= CRCL_MODERATE_MIN -> drug.crCl30To50
                crCl >= CRCL_BAND_10_MIN -> drug.crCl10To29
                else -> drug.crClUnder10OrHd
            }
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(drug.nameEn, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = brandInk())
                    Text(drug.classAr, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                    Spacer(modifier = Modifier.height(8.dp))

                    Surface(
                        color = brandInk().copy(alpha = 0.09f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = "الجرعة الموصى بها لمريضك (CrCl = ${crCl.toInt()} mL/min):",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = brandInk()
                            )
                            Text(recommendedDose, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Text("• الجرعة النظامية: ${drug.normalDose}", fontSize = 12.sp)
                    Text("• CrCl 30–50: ${drug.crCl30To50}", fontSize = 12.sp)
                    Text("• CrCl 10–29: ${drug.crCl10To29}", fontSize = 12.sp)
                    Text("• CrCl < 10 / HD: ${drug.crClUnder10OrHd}", fontSize = 12.sp)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("ملاحظة Sanford: ${drug.clinicalNoteAr}", fontSize = 11.sp, color = goldInk(), fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun HarrietLanePediatricDosingPane() {
    var childWeightKg by remember { mutableFloatStateOf(CHILD_DEFAULT_WEIGHT_KG) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("وزن الطفل (Harriet Lane Weight Dosing):", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = brandInk())
                        Text(
                            text = String.format(Locale.US, "%.1f كغ", childWeightKg),
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = brandInk()
                        )
                    }
                    Slider(
                        value = childWeightKg,
                        onValueChange = { childWeightKg = it },
                        valueRange = CHILD_WEIGHT_RANGE_MIN_KG..45f,
                        colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.primary, activeTrackColor = MaterialTheme.colorScheme.primary)
                    )
                }
            }
        }

        items(AccreditedBedsideCatalog.pediatricDrugs, key = { it.nameEn }) { med ->
            val rawDoseMg = (childWeightKg * med.doseMgPerKg).coerceAtMost(med.maxSingleDoseMg)
            val suspensionMl = if (med.suspensionMgPer5Ml > 0f) {
                (rawDoseMg * SUSPENSION_VOLUME_ML) / med.suspensionMgPer5Ml
            } else 0f

            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(med.nameAr, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
                    Text(med.indicationAr, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                    Spacer(modifier = Modifier.height(8.dp))

                    Surface(
                        color = successInk().copy(alpha = 0.1f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    // F-12: show the dose with one decimal (the
                                    // same raw value the mL is derived from) —
                                    // truncating to Int showed "49 mg" beside
                                    // mL computed from 49.5 mg.
                                    text = "الجرعة الواحدة: ${String.format(java.util.Locale.US, "%.1f", rawDoseMg)} mg",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = successInk()
                                )
                                Text(med.frequencyAr, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            }
                            if (suspensionMl > 0f) {
                                Surface(
                                    color = brandInk(),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = String.format(Locale.US, "%.1f mL شراب", suspensionMl),
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text("• المعادلة المعتمدة: ${med.doseMgPerKg} mg/kg/dose (الحد الأقصى للجرعة: ${med.maxSingleDoseMg.toInt()} mg)", fontSize = 11.sp)
                    Text("• تنبيه Harriet Lane: ${med.noteAr}", fontSize = 11.sp, color = goldInk(), fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}
