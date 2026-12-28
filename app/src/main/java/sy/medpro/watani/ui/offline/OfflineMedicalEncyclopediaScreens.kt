package sy.medpro.watani.ui.offline

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.R
import sy.medpro.watani.data.OfflineStudyVault
import sy.medpro.watani.ui.SlimSubBar
import sy.medpro.watani.ui.SlimBarTitle

data class MedicalEponymEntry(
    val id: String,
    val arabicName: String,
    val englishName: String,
    val specialty: String,
    val clinicalDescription: String,
    val associatedCondition: String,
    val nationalExamKey: String,
    val reference: String
)

enum class EcgWavePattern {
    STEMI_ANTERIOR,
    STEMI_INFERIOR,
    AFIB,
    AFLUTTER_SAWTOOTH,
    VTACH_MONOMORPHIC,
    HYPERKALEMIA_PEAKED_T,
    PERICARDITIS_CONCAVE_ST,
    COMPLETE_HEART_BLOCK
}

data class EcgAtlasCase(
    val id: String,
    val title: String,
    val pattern: EcgWavePattern,
    val imageRes: Int,
    val heartRateAndRhythm: String,
    val culpritOrMechanism: String,
    val ecgCriteria: List<String>,
    val firstLineManagement: String,
    val examTrap: String,
    val reference: String,
    val attribution: String
)

data class StudyPhaseAllocation(
    val id: String,
    val specialtyTitle: String,
    val examWeightPercent: Int,
    val allocatedDays: Int,
    val totalHours: Int,
    val keyTopicsChecklist: String
)

internal val offlineEponymsList = listOf(
    MedicalEponymEntry(
        id = "ep_courvoisier",
        arabicName = "قانون وعلامة كورفوازييه",
        englishName = "Courvoisier's Law",
        specialty = "الجراحة العامة",
        clinicalDescription = "مرارة مجسوسة متضخمة غير مؤلمة مترافقة مع يرقان انسدادي.",
        associatedCondition =
            "سرطان رأس البنكرياس أو أورام الطرق الصفراوية القاصية (وليس الحصيات الصفراوية لأن التهاب المرارة الحصوي " +
                "المزمن يؤدي لتليف المرارة فلا تتمدد).",
        nationalExamKey = "يرقان انسدادي غير مؤلم + مرارة مجسوسة غير مؤلمة + نقص وزن = سرطان رأس البنكرياس حتى يثبت العكس.",
        reference = "Bailey & Love's Surgery"
    ),
    MedicalEponymEntry(
        id = "ep_rovsing",
        arabicName = "علامة روفزينغ وعلامة البسواس والسادة",
        englishName = "Rovsing, Psoas & Obturator Signs",
        specialty = "الجراحة العامة",
        clinicalDescription =
            "• روفزينغ: ألم في الحفرة الحرقفية اليمنى عند جس الحفرة الحرقفية اليسرى.\n• البسواس: ألم عند بسط الفخذ " +
                "الأيمن (زائدة خلف الأعور).\n• السادة: ألم عند الدوران الداخلي للفخذ الأيمن المثني (زائدة حوضية).",
        associatedCondition = "التهاب الزائدة الدودية الحاد وتحديد توضعها التشريحي.",
        nationalExamKey = "إيجابية علامة البسواس تدل على زائدة خلف الأعور (Retrocecal)، بينما إيجابية السادة تدل على زائدة حوضية (Pelvic).",
        reference = "Sabiston Textbook of Surgery"
    ),
    MedicalEponymEntry(
        id = "ep_whipple",
        arabicName = "ثلاثية ويبل",
        englishName = "Whipple's Triad",
        specialty = "الباطنة والغدد",
        clinicalDescription =
            "1) أعراض نقص سكر الدم (تعرق، رجفان، تخليط) + 2) توثيق سكر دم منخفض (< 50 ملغ/دل) أثناء النوبة + 3) زوال " +
                "الأعراض فوراً بعد إعطاء الغلوكوز.",
        associatedCondition = "الورم الجزيري المفرز للأنسولين (Insulinoma).",
        nationalExamKey =
            "للتفريق بين الورم المفرز للأنسولين وحقن الأنسولين الخارجي: الببتيد C (C-peptide) يكون مرتفعاً في الـ " +
                "Insulinoma ومنخفضاً في الحقن الخارجي.",
        reference = "Harrison's Principles of Internal Medicine"
    ),
    MedicalEponymEntry(
        id = "ep_cushing_triad",
        arabicName = "ثلاثية كوشينغ العصبية",
        englishName = "Cushing's Triad",
        specialty = "العصبية والجراحة العصبية",
        clinicalDescription = "1) فرط التوتر الشرياني (اتساع ضغط النبض) + 2) بطء القلب الانعكاسي + 3) اضطراب نظم التنفس (Cheyne-Stokes).",
        associatedCondition = "ارتفاع التوتر داخل القحف الشديد (Increased ICP) والانفتاق الدماغي الوشيك.",
        nationalExamKey =
            "تعاكس تماماً علامات الصدمة النزفية (التي تتظاهر بهبوط ضغط وتسرع قلب). التدبير الإسعافي: رفع الرأس 30 " +
                "درجة، فرط تهوية معتدل، ومانيتول أو ملحي مفرط التوتر.",
        reference = "ATLS & Greenberg Neurosurgery"
    ),
    MedicalEponymEntry(
        id = "ep_virchow_node",
        arabicName = "عقدة فيرخوف وعلامة تروازييه",
        englishName = "Virchow's Node & Troisier's Sign",
        specialty = "الباطنة الهضمية والجراحة",
        clinicalDescription = "ضخامة عقدة لمفاوية فوق الترقوة اليسرى قاسية غير مؤلمة، وعقدة الأخت ماري جوزيف (Sister Mary Joseph) حول السرة.",
        associatedCondition = "سرطان المعدة المتقدم المنتقل عبر القناة الصدرية (أو أورام البطن والحوض).",
        nationalExamKey = "تضخم العقدة فوق الترقوة اليسرى لدى مريض يعاني من عسر هضم ونقص وزن وفقر دم بعوز الحديد يوجه لسرطان المعدة.",
        reference = "Oxford Handbook of Clinical Medicine"
    ),
    MedicalEponymEntry(
        id = "ep_horner",
        arabicName = "متلازمة هورنر",
        englishName = "Horner's Syndrome",
        specialty = "الباطنة الصدرية والعصبية",
        clinicalDescription =
            "الثلاثية الكلاسيكية: 1) تقبض الحدقة (Miosis) + 2) إطراق الجفن العلوي (Ptosis) + 3) غياب التعرق في نصف " +
                "الوجه الموافق (Anhidrosis) مع خوص ظاهري.",
        associatedCondition = "ورم قمة الرئة (ورم بانكوست Pancoast Tumor) لغزوه السلسلة الودية الرقبية، أو تسلخ الشريان السباتي، أو متلازمة فالنبرغ.",
        nationalExamKey = "مدخن لديه ألم كتف ينتشر للجانب الإنسي للذراع (C8-T1) مع ثلاثية هورنر = ورم بانكوست في قمة الرئة.",
        reference = "Harrison's Internal Medicine"
    ),
    MedicalEponymEntry(
        id = "ep_trousseau_chvostek",
        arabicName = "علامتا تروسو وشفوستيك",
        englishName = "Trousseau & Chvostek Signs",
        specialty = "الباطنة والجراحة",
        clinicalDescription =
            "• تروسو: تشنج رسغي مشطي (يد المولدة) عند نفخ كم جهاز الضغط فوق الضغط الانقباضي لمدة 3 دقائق.\n• " +
                "شفوستيك: تقلص عضلات الوجه المماثلة عند القرع على العصب الوجهي أمام الأذن.",
        associatedCondition = "نقص كالسيوم الدم الحاد (Hypocalcemia) — أشيع أسبابه الجراحية أذية أو استئصال جارات الدرق بالخطأ أثناء استئصال الدرق التام.",
        nationalExamKey = "علامة تروسو أكثر نوعية من علامة شفوستيك لنقص الكالسيوم. على تخطيط القلب يسبب نقص الكالسيوم تطاول القطعة QT.",
        reference = "Sabiston & Harrison's"
    ),
    MedicalEponymEntry(
        id = "ep_kawasaki",
        arabicName = "داء كاواساكي (المتلازمة الجلدية المخاطية العقدية)",
        englishName = "Kawasaki Disease (CRASH & Burn)",
        specialty = "طب الأطفال",
        clinicalDescription =
            "حمى مستمرة ≥ 5 أيام + 4 من 5 معايير: التهاب ملتحمة ثنائي الجانب غير قيحي، تغيرات فموية (لسان الفريز " +
                "وتشقق الشفاه)، طفح متعدد الأشكال، تغيرات بالأطراف (وذمة وتوسف)، وضخامة عقدة رقبية.",
        associatedCondition = "التهاب أوعية متوسطة الحجم عند الأطفال يصيب الشرايين الإكليلية.",
        nationalExamKey =
            "الاختلاط الأخطر هو أمهات دم الشرايين الإكليلية (تُكشف بالإيكو القلبي). العلاج النوعي الفوري: الغلوبولين " +
                "المناعي الوريدي (IVIG) + الأسبرين (الحالة الاستثنائية لإعطاء الأسبرين عند الأطفال).",
        reference = "Nelson Textbook of Pediatrics"
    ),
    MedicalEponymEntry(
        id = "ep_plummer_vinson",
        arabicName = "متلازمة بلومر-فينسون (باترسون-كيلي)",
        englishName = "Plummer-Vinson Syndrome",
        specialty = "الباطنة الهضمية والدمويات",
        clinicalDescription =
            "الثلاثية: 1) فقر دم بعوز الحديد + 2) عسر بلع للجوامل بسبب وترات المريء العلوية (Esophageal Webs) + 3) " +
                "التهاب لسان ضموري وتقعر الأظافر (Koilonychia).",
        associatedCondition = "عامل خطورة مؤهب لسرطان المريء حرشفي الخلايا (Squamous Cell Carcinoma) في القسم العلوي/المتوسط للمريء.",
        nationalExamKey = "تعالج الوترات وعسر البلع غالباً بتعويض الحديد وتوسيع المريء بالتنظير عند الحاجة مع المراقبة لنفي التسرطن.",
        reference = "Harrison's Internal Medicine"
    )
)

internal val offlineEcgCases = listOf(
    EcgAtlasCase(
        id = "ecg_stemi_ant",
        title = sy.medpro.watani.data.tr("احتشاء العضلة القلبية الأمامي الواسع (Anterior STEMI)"),
        pattern = EcgWavePattern.STEMI_ANTERIOR,
        imageRes = R.drawable.ecg_stemi_ant,
        heartRateAndRhythm = "نظم جيبي منتظم • 88 نبضة/دقيقة",
        culpritOrMechanism = "انسداد الشريان الأمامي بين البطينين النازل (LAD - Left Anterior Descending)",
        ecgCriteria = listOf(
            "ارتفاع القطعة ST المحدب في المساري الصدرية الأمامية (V1 إلى V4 أو V1 إلى V6).",
            "تغيرات مرآوية (تزحل ST للأسفل) في المساري السفلية (II, III, aVF).",
            "ظهور موجات Q المرضية لاحقاً في المساري الأمامية."
        ),
        firstLineManagement = "تفعيل بروتوكول القثطرة القلبية البدئية الفورية (Primary PCI خلال ≤ 90 دقيقة) + أسبرين مضغاً + مثبط P2Y12 + هيبارين.",
        examTrap = "الاحتشاء الأمامي الواسع يترافق مع صدمة قلبية المنشأ وحصار فرع الحزمة الأيسر الحديث (New LBBB يعامل معاملة STEMI).",
        reference = "ESC / AHA STEMI Guidelines",
        attribution = "المصدر: Cureus 2018 — CC BY",
    ),
    EcgAtlasCase(
        id = "ecg_stemi_inf",
        title = sy.medpro.watani.data.tr("احتشاء العضلة القلبية السفلي (Inferior STEMI)"),
        pattern = EcgWavePattern.STEMI_INFERIOR,
        imageRes = R.drawable.ecg_stemi_inf,
        heartRateAndRhythm = "بطء جيبي أو حصار أذيني بطيني • 56 نبضة/دقيقة",
        culpritOrMechanism = "انسداد الشريان الإكليلي الأيمن (RCA في 80% من الحالات) المغذي للعقدة AV والجدار السفلي",
        ecgCriteria = listOf(
            "ارتفاع القطعة ST في المساري السفلية (II, III, aVF).",
            "تزحل ST المرآوي للأسفل في المساري الجانبية (I, aVL).",
            "يجب طلب المساري اليمنى (V4R) لنفي إشراك البطين الأيمن."
        ),
        firstLineManagement = "إعادة التروية الفورية + سوائل وريدية في حال إشراك البطين الأيمن.",
        examTrap = "يُمنع إعطاء النترات (Nitroglycerin) والمورفين والمدرات عند ترافق الاحتشاء السفلي باحتشاء البطين الأيمن لتجنب الهبوط الصاعق للضغط.",
        reference = "Braunwald's Heart Disease",
        attribution = "المصدر: Patho — CC BY-SA 3.0",
    ),
    EcgAtlasCase(
        id = "ecg_afib",
        title = sy.medpro.watani.data.tr("الرجفان الأذيني (Atrial Fibrillation - AFib)"),
        pattern = EcgWavePattern.AFIB,
        imageRes = R.drawable.ecg_afib,
        heartRateAndRhythm = "لانظمي بشكل غير منتظم إطلاقاً (Irregularly Irregular) • 115 نبضة/دقيقة",
        culpritOrMechanism = "دارات عودة دخول متعددة وعشوائية في الأذينتين (غالباً من فوهات الأوردة الرئوية)",
        ecgCriteria = listOf(
            "غياب تام لموجات P الواضحة واستبدالها بتموجات رجفانية دقيقة للخط الأساسي.",
            "المسافات R-R غير متساوية إطلاقاً وبلا أي نمط متكرر.",
            "مركبات QRS ضيقة (إلا بوجود حصار غصن مرافق أو ممر إضافي WPW)."
        ),
        firstLineManagement =
            "إذا كان غير مستقر هيموديناميكياً -> صدمة كهربائية متزامنة فورية. إذا كان مستقراً -> ضبط السرعة بحاصرات " +
                "بيتا أو حاصرات الكالسيوم اللاثنائية الهيدروبيريدين (Diltiazem/Verapamil) + تقييم التميع بحرز " +
                "CHA2DS2-VASc.",
        examTrap =
            "الرجفان الأذيني الصمامي (تضيق التاجي المتوسط/الشديد أو صمام صنعي ميكانيكي) يُميّع حصراً بالوارفارين " +
                "وليس بمضادات التخثر الفموية المباشرة (DOACs).",
        reference = "ESC Atrial Fibrillation Guidelines",
        attribution = "المصدر: R.W. Koster (ECGPedia) — CC BY-SA 3.0",
    ),
    EcgAtlasCase(
        id = "ecg_flutter",
        title = sy.medpro.watani.data.tr("الرفرفة الأذينية (Atrial Flutter - Sawtooth Pattern)"),
        pattern = EcgWavePattern.AFLUTTER_SAWTOOTH,
        imageRes = R.drawable.ecg_flutter,
        heartRateAndRhythm = "نظم منتظم غالباً بسرعة بطينية ~150 نبضة/دقيقة (نقل 2:1)",
        culpritOrMechanism = "دارة عودة دخول كبيرة (Macro-reentry) في الأذينة اليمنى عبر البرزخ الأجوفي مثلث الشرف (Cavotricuspid Isthmus)",
        ecgCriteria = listOf(
            "موجات رفرفة F نموذجية بشكل «أسنان المنشار» (Sawtooth Waves) بسرعة أذينية 300/دقيقة أوضح ما تكون في المساري II, III, aVF.",
            "عند وجود تسرع قلب منتظم عريض أو ضيق بسرعة 150 نبضة/دقيقة بالضبط، فكّر فوراً بالرفرفة الأذينية مع حصار 2:1."
        ),
        firstLineManagement = "العلاج الشافي النهائي والأكثر فعالية هو الكي بالقثطرة للبرزخ الأجوفي مثلث الشرف (Catheter Ablation).",
        examTrap = "قواعد منع التخثر والوقاية من الصمات الدماغية في الرفرفة الأذينية مطابقة تماماً لقواعد الرجفان الأذيني.",
        reference = "AHA / ESC Supraventricular Tachycardia Guidelines",
        attribution = "المصدر: James Heilman, MD — CC BY-SA 4.0",
    ),
    EcgAtlasCase(
        id = "ecg_vtach",
        title = sy.medpro.watani.data.tr("تسرع القلب البطيني وحيد الشكل (Monomorphic Ventricular Tachycardia)"),
        pattern = EcgWavePattern.VTACH_MONOMORPHIC,
        imageRes = R.drawable.ecg_vtach,
        heartRateAndRhythm = "تسرع منتظم عريض المركب • 170 نبضة/دقيقة",
        culpritOrMechanism = "دارة عودة دخول حول ندبة احتشاء عضلي قلبي سابق في البطين",
        ecgCriteria = listOf(
            "مركبات QRS عريضة (> 120 ميلي ثانية) ومتشابهة الشكل ومتتالية بسرعة > 100/د.",
            "افتراق أذيني بطيني (AV Dissociation) + ضربات التحام (Fusion Beats) وضربات اقتناص (Capture Beats) وهي علامات واسمة لـ VT."
        ),
        firstLineManagement =
            "• نبض غائب (Pulseless VT): صدمة غير متزامنة (Defibrillation) + إنعاش قلبي رئوي.\n• نبض موجود وغير " +
                "مستقر: صدمة كهربائية متزامنة.\n• نبض موجود ومستقر: Amiodarone أو Procainamide وريدياً.",
        examTrap = "أي تسرع قلب عريض المركب لدى مريض لديه قصة احتشاء عضلة قلبية سابق يُعامل على أنه تسرع بطيني (VT) حتى يثبت العكس، ويُمنع إعطاء الفيراباميل.",
        reference = "AHA ACLS Guidelines",
        attribution = "المصدر: Glenlarson — ملكية عامة",
    ),
    EcgAtlasCase(
        id = "ecg_hyperk",
        title = sy.medpro.watani.data.tr("فرط بوتاسيوم الدم الحرج (Severe Hyperkalemia ECG)"),
        pattern = EcgWavePattern.HYPERKALEMIA_PEAKED_T,
        imageRes = R.drawable.ecg_hyperk,
        heartRateAndRhythm = "بطء توصيل متصاعد • 62 نبضة/دقيقة",
        culpritOrMechanism = "ارتفاع البوتاسيوم المصلي (> 6.5 mEq/L) بسبب قصور كلوي أو انحلال خلوي أو أدوية",
        ecgCriteria = listOf(
            "المرحلة المبكرة: موجات T مؤنفة طويلة كالخيمة (Tall Peaked T Waves) متناظرة القاعدة.",
            "المرحلة المتوسطة: تطاول PR، تسطح واختفاء موجة P، وتعريض مركب QRS.",
            "المرحلة النهائية قبل الرجفان البطيني: موجة الجيب (Sine Wave Pattern)."
        ),
        firstLineManagement =
            "الخطوة الأولى الفورية لحماية غشاء الخلية القلبية هي: غلوكونات الكالسيوم الوريدية (IV Calcium " +
                "Gluconate)، يتبعها الأنسولين مع الغلوكوز لإدخال البوتاسيوم للخلايا.",
        examTrap = "غلوكونات الكالسيوم لا تخفض رقم البوتاسيوم في الدم بل تثبت غشاء العضلة القلبية فوراً ريثما تعمل الأدوية الخافضة للبوتاسيوم.",
        reference = "Harrison's Internal Medicine",
        attribution = "المصدر: Agbayani وGonzales — CC BY 4.0",
    ),
    EcgAtlasCase(
        id = "ecg_pericarditis",
        title = sy.medpro.watani.data.tr("التهاب التامور الحاد (Acute Pericarditis)"),
        pattern = EcgWavePattern.PERICARDITIS_CONCAVE_ST,
        imageRes = R.drawable.ecg_pericarditis,
        heartRateAndRhythm = "تسرع جيبي • 96 نبضة/دقيقة",
        culpritOrMechanism = "التهاب وريقات التامور (غالباً فيروسي كوكساكي أو مجهول السبب أو بعد احتشاء متلازمة دريسلر)",
        ecgCriteria = listOf(
            "ارتفاع القطعة ST مقعر نحو الأعلى (Saddle-shaped / Concave) معمم في جميع المساري عدا aVR و V1.",
            "تزحل القطعة PR نحو الأسفل (PR Segment Depression) وهي العلامة الأكثر نوعية.",
            "غياب التغيرات المرآوية (عكس الـ STEMI)."
        ),
        firstLineManagement = "مضادات الالتهاب غير الستيروئيدية (NSAIDs أو الأسبرين في التهاب التامور تلو الاحتشاء) + الكولشيسين (Colchicine) لمنع النكس.",
        examTrap = "تجنب الستيروئيدات الجهازية كخط أول لأنها تزيد معدل نكس التهاب التامور عند سحبها.",
        reference = "ESC Pericardial Diseases Guidelines",
        attribution = "المصدر: James Heilman, MD — CC BY-SA 3.0",
    ),
    EcgAtlasCase(
        id = "ecg_chb",
        title = sy.medpro.watani.data.tr("حصار القلب التام من الدرجة الثالثة (3rd-Degree Complete Heart Block)"),
        pattern = EcgWavePattern.COMPLETE_HEART_BLOCK,
        imageRes = R.drawable.ecg_chb,
        heartRateAndRhythm = "بطء بطيني شديد منتظم • 35 نبضة/دقيقة مع افتراق أذيني بطيني تام",
        culpritOrMechanism = "انقطاع كامل للنقل الكهربائي بين الأذينتين والبطينين",
        ecgCriteria = listOf(
            "موجات P منتظمة بسرعتها الخاصة (~75-85/د) ومركبات QRS منتظمة بسرعتها الهروبية البطيئة (30-45/د).",
            "لا توجد أي علاقة ثابتة بين موجات P ومركبات QRS (مسافات PR متغيرة عشوائياً تماماً)."
        ),
        firstLineManagement = "تنظيم الخطى عبر الجلد مؤقتاً (Transcutaneous Pacing) ثم زرع ناظم خطى دائم (Permanent Pacemaker - PPM).",
        examTrap = "في حصار الدرجة الثانية Mobitz II وحصار الدرجة الثالثة التام يستطب زرع ناظم الخطى الدائم حتى لو كان المريض لا عرضياً.",
        reference = "ESC Cardiac Pacing Guidelines",
        attribution = "المصدر: James Heilman, MD — CC BY-SA 3.0",
    )
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EponymsAtlasScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        OfflineStudyVault.ensureInitialized(context)
    }
    val stats by OfflineStudyVault.statsFlow.collectAsStateWithLifecycle()

    var searchQuery by remember { mutableStateOf("") }
    var selectedSpecialty by remember { mutableStateOf("الكل") }
    val specialties = listOf(
        "الكل",
        "الجراحة العامة",
        "الباطنة الهضمية والجراحة",
        "الباطنة والغدد",
        "العصبية والجراحة العصبية",
        "الباطنة الصدرية والعصبية",
        "طب الأطفال"
    )

    val filtered = rememberEponymsFiltered(searchQuery, selectedSpecialty)

    Scaffold(
        topBar = {
            SlimSubBar(onBack = onBack) {
                Column {
                    SlimBarTitle("موسوعة المتلازمات والعلامات المسماة", maxFontSize = 15.sp, minFontSize = 11.sp)
                    Text(sy.medpro.watani.data.tr("تعمل أوفلاين 100% • Eponyms & Named Signs"), fontSize = 10.sp, lineHeight = 13.sp,
                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
                        maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            EponymsFilterHeader(
                searchQuery = searchQuery,
                selectedSpecialty = selectedSpecialty,
                specialties = specialties,
                onQueryChange = { searchQuery = it },
                onSpecialtyChange = { selectedSpecialty = it }
            )

            EponymsList(filtered, stats, context)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OfflineEcgAtlasScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    var selectedCase by remember { mutableStateOf(offlineEcgCases.first()) }

    Scaffold(
        topBar = {
            SlimSubBar(onBack = onBack) {
                Column {
                    SlimBarTitle("أطلس تخطيط القلب التفاعلي (ECG)", maxFontSize = 15.sp, minFontSize = 11.sp)
                    Text(sy.medpro.watani.data.tr("تخطيطات حقيقية أوفلاين 100% للحالات الامتحانية الحرجة"), fontSize = 10.sp, lineHeight = 13.sp,
                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
                        maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(MaterialTheme.colorScheme.background)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            item {
                EcgCasePicker(selectedCase) { selectedCase = it }
            }

            item {
                EcgCaseImageCard(selectedCase)
            }

            item {
                EcgCaseAnalysisCard(selectedCase)
            }

            item {
                StemiTableCard()
            }
        }
    }
}

/** أوزان المراحل المعيارية للمخطط (باطنة/جراحة/أطفال/نسائية/صغريات/مراجعة). */
private val STUDY_PHASE_WEIGHTS = listOf(PHASE_WT_INTERNAL, PHASE_WT_SURGERY, PHASE_WT_PEDS, PHASE_WT_OBGYN, PHASE_WT_MINORS, PHASE_WT_REVISION)

/**
 * توزيع أيام الدراسة على المراحل الست بأسلوب «أكبر باقٍ» (Largest Remainder)
 * بحساب صحيح كامل (لا فاصلة عائمة):
 * الحصة الدقيقة لكل مرحلة هي ‎totalDays × weight / 100‎؛ نأخذ الجزء الصحيح
 * ثم نوزّع الأيام المتبقية واحدًا واحدًا على أكبر البواقي (عند التعادل:
 * الوزن الأكبر أولًا، ثم ترتيب المرحلة).
 *
 * ضمانات موثّقة (مُتحقق منها آليًا لكل ‎d ∈ [1..120]‎):
 * - مجموع الأيام الموزعة = ‎totalDays‎ بالضبط دائمًا (الإصلاح: الصيغة القديمة
 *   بحدود ‎coerceAtLeast‎ كانت تجعل المجموع يتجاوز الأيام المتاحة عند
 *   الأعداد الصغيرة).
 * - عند ‎d ≥ 6‎: كل مرحلة ≥ يوم واحد، باستثناء الصغريات (الوزن 5) التي قد
 *   تكون صفرًا عند الأيام القليلة جدًا فقط (‎d ∈ {6,7,8,10,11,12}‎)،
 *   ومرحلة المراجعة ≥ يوم واحد دائمًا.
 * - عند ‎d < 6‎ يستحيل إعطاء كل مرحلة يومًا (المجموع = d)، فيُملأ بالترتيب
 *   التنازلي للبواقي كما تفرض الطريقة.
 */
fun allocateStudyPhaseDays(totalDays: Int): List<Int> {
    val d = totalDays.coerceAtLeast(1)
    val floors = STUDY_PHASE_WEIGHTS.map { (d * it) / PERCENT_FACTOR }
    val remainders = STUDY_PHASE_WEIGHTS.map { (d * it) % PERCENT_FACTOR }
    var leftover = d - floors.sum()
    val order = STUDY_PHASE_WEIGHTS.indices.sortedWith(
        compareByDescending<Int> { remainders[it] }
            .thenByDescending { STUDY_PHASE_WEIGHTS[it] }
            .thenBy { it }
    )
    val result = floors.toMutableList()
    var k = 0
    while (leftover > 0) {
        result[order[k % order.size]] += 1
        leftover -= 1
        k += 1
    }
    return result
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmartStudyPlannerScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        OfflineStudyVault.ensureInitialized(context)
    }
    val stats by OfflineStudyVault.statsFlow.collectAsStateWithLifecycle()

    val allocations = remember(stats.examDaysRemaining, stats.dailyStudyHours) {
        studyPhaseAllocations(stats)
    }

    Scaffold(
        topBar = {
            SlimSubBar(onBack = onBack) {
                Column {
                    SlimBarTitle("مخطط جدول الدراسة الذكي للامتحان الوطني", maxFontSize = 15.sp, minFontSize = 11.sp)
                    Text(sy.medpro.watani.data.tr("يعمل أوفلاين 100% • توزيع معياري حسب ثقل المواد"), fontSize = 10.sp, lineHeight = 13.sp,
                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
                        maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(MaterialTheme.colorScheme.background)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            item {
                PlannerSettingsCard(stats, context)
            }

            item {
                PlannerTotalsCard(stats)
            }

            items(allocations, key = { it.id }) { phase ->
                PlannerPhaseCard(phase, stats.completedPlanPhaseIds.contains(phase.id), context)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OfflineClinicalCalculatorsScreen(onBack: () -> Unit, initialTab: Int = 0) {
    BackHandler(onBack = onBack)
    var selectedTab by remember { mutableStateOf(initialTab.coerceIn(0, 1)) }

    // CURB-65 states
    val curbState = CurbState(
        confusion = remember { mutableStateOf(false) },
        urea = remember { mutableStateOf(false) },
        resp = remember { mutableStateOf(false) },
        bp = remember { mutableStateOf(false) },
        age65 = remember { mutableStateOf(false) }
    )

    // ABG states
    val abgState = AbgInputState(
        ph = remember { mutableStateOf("7.28") },
        pco2 = remember { mutableStateOf("26") },
        hco3 = remember { mutableStateOf("12") },
        na = remember { mutableStateOf("138") },
        cl = remember { mutableStateOf("100") }
    )

    Scaffold(
        topBar = {
            SlimSubBar(onBack = onBack) {
                Column {
                    SlimBarTitle("الحاسبات والمعايير السريرية الأوفلاين", maxFontSize = 15.sp, minFontSize = 11.sp)
                    Text(sy.medpro.watani.data.tr("CURB-65 • مفسر غازات الدم الشرياني ABG والفجوة الأنيونية"), fontSize = 10.sp, lineHeight = 13.sp,
                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
                        maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            CalcTabRow(selectedTab) { selectedTab = it }

            if (selectedTab == 0) {
                Curb65Tab(curbState)
            } else {
                AbgTab(abgState)
            }
        }
    }
}
