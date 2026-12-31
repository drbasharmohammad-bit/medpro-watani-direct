package sy.medpro.watani.ui.clinical

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.drawer.DrawerScreenScaffold
import sy.medpro.watani.ui.theme.MaroonPrimary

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
    var selectedTab by remember { mutableStateOf(initialTab) }
    // 1.2.115: تاريخ ألواح الحاسبات — الرجوع للوح السابق
    // خطوة خطوة قبل الخروج من الشاشة.
    var tabHistory by remember { mutableStateOf<List<BedsideClinicalTab>>(emptyList()) }
    val stepBack: () -> Unit = {
        if (tabHistory.isNotEmpty()) {
            selectedTab = tabHistory.last()
            tabHistory = tabHistory.dropLast(1)
        } else {
            onBack()
        }
    }
    BackHandler { stepBack() }

    DrawerScreenScaffold(
        title = sy.medpro.watani.data.tr("حاسبات العناية المشددة والسوائل والجرعات السريرية"),
        onBack = stepBack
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
                        onClick = {
                            if (tab != selectedTab) {
                                tabHistory = sy.medpro.watani.ui.host
                                    .backStackPush(tabHistory, selectedTab)
                                selectedTab = tab
                            }
                        },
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
