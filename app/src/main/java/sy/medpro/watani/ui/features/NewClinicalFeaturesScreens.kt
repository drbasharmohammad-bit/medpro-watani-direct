package sy.medpro.watani.ui.features

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.drawer.DrawerScreenScaffold
import sy.medpro.watani.ui.isExpandedWidth
import sy.medpro.watani.ui.isMediumWidth
import sy.medpro.watani.ui.clinical.calcSpecs
import sy.medpro.watani.ui.clinical.CalcSpec
import sy.medpro.watani.ui.clinical.scoreSpecIds
import sy.medpro.watani.ui.clinical.BedsideClinicalTab
import sy.medpro.watani.ui.clinical.BedsideDosingAndIcuSuiteScreen
import sy.medpro.watani.ui.clinical.CALC_CATEGORY_TITLES
import sy.medpro.watani.ui.clinical.calcCatalogCountOf
import sy.medpro.watani.ui.clinical.calcCatalogEntries
import sy.medpro.watani.ui.offline.OfflineClinicalCalculatorsScreen
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.brandInk

// 1. ABG & Electrolytes Lab (مختبر غازات الدم)
@Composable
fun AbgLabScreen(onBack: () -> Unit) {
    BackHandler { onBack() }
    val inputs = remember { AbgInputState() }
    var selectedTab by remember { mutableIntStateOf(0) }

    val anionGap = inputs.na - (inputs.cl + inputs.hco3)
    val primaryDisorder = when {
        inputs.ph < PH_ACIDOSIS_MAX ->
            if (inputs.pco2 > PCO2_RESP_ACIDOSIS_MIN) "حماض تنفسي (Respiratory Acidosis)" else "حماض استقلابي (Metabolic Acidosis)"
        inputs.ph > PH_ALKALOSIS_MIN ->
            if (inputs.pco2 < PCO2_RESP_ALKALOSIS_MAX) "قلاء تنفسي (Respiratory Alkalosis)" else "قلاء استقلابي (Metabolic Alkalosis)"
        else -> "درجة حموضة طبيعية (Normal pH)"
    }
    val anionGapStatus = if (anionGap > ANION_GAP_NORMAL_MAX) "حماض استقلابي ذو فجوة صواعدية مرتفعة (High Anion Gap HAGMA)"
            else "حماض استقلابي طبيعي الفجوة (Normal Anion Gap / NAGMA)"

    DrawerScreenScaffold(title = "مختبر غازات الدم والشوارد (ABG Interpreter)", onBack = onBack) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            TabRow(selectedTabIndex = selectedTab, containerColor = MaterialTheme.colorScheme.surface) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("محلل الغازات", fontWeight = FontWeight.Bold) })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("اختبار الغازات (Quiz)", fontWeight = FontWeight.Bold) })
            }
            if (selectedTab == 0) {
                // Tablet 1.2.75: on expanded windows the sliders sit
                // left and the interpretation card right, instead of
                // one stacked column — the student keeps the result
                // visible while moving a slider.
                if (isExpandedWidth()) {
                    Row(modifier = Modifier.fillMaxSize().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Column(
                            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            AbgHeaderCard()
                            AbgSlidersCard(inputs)
                        }
                        Column(
                            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            AbgInterpretationCard(
                                anionGap = anionGap,
                                primaryDisorder = primaryDisorder,
                                anionGapStatus = anionGapStatus,
                                ph = inputs.ph
                            )
                        }
                    }
                } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    item { AbgHeaderCard() }
                    item { AbgSlidersCard(inputs) }
                    item {
                        AbgInterpretationCard(
                            anionGap = anionGap,
                            primaryDisorder = primaryDisorder,
                            anionGapStatus = anionGapStatus,
                            ph = inputs.ph
                        )
                    }
                }
                }
            } else {
                LabQuizTab(cases = abgQuizCases)
            }
        }
    }
}

internal data class TrainerTrace(
    val title: String,
    val description: String,
    val isNormal: Boolean,
    val imageRes: Int,
    val attribution: String
)

// 2. ECG Trainer (مدرب تخطيط القلب مع عزل LTR للمخططات)
@Composable
fun EcgTrainerScreen(onBack: () -> Unit) {
    BackHandler { onBack() }
    var selectedTrace by remember { mutableIntStateOf(0) }
    val traces = ecgTrainerTraces

    DrawerScreenScaffold(title = "مدرب قراءة تخطيط القلب (ECG Trainer)", onBack = onBack) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            item { EcgTrainerHeader() }
            itemsIndexed(traces) { idx, trace ->
                EcgTraceCard(trace = trace, isSelected = selectedTrace == idx) { selectedTrace = idx }
            }
        }
    }
}

// 4. Night-Shift Simulator (محاكاة المناوبة الليلية الإسعافية)
@Composable
fun NightShiftSimulatorScreen(onBack: () -> Unit) {
    BackHandler { onBack() }
    var currentScenarioIndex by remember { mutableIntStateOf(0) }
    var shiftScore by remember { mutableIntStateOf(SHIFT_SCORE_START) }
    var feedbackMessage by remember { mutableStateOf("") }
    var isShiftCompleted by remember { mutableStateOf(false) }

    val scenarios = nightShiftScenarios

    DrawerScreenScaffold(title = "محاكاة المناوبة الليلية الإسعافية (Night-Shift ER)", onBack = onBack) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            item { NightShiftHeader(shiftScore) }

            if (!isShiftCompleted) {
                val sc = scenarios[currentScenarioIndex]
                item { NightShiftScenarioCard(scenario = sc, index = currentScenarioIndex, total = scenarios.size) }

                items(sc.second) { option ->
                    NightShiftOptionRow(option = option) {
                        shiftScore += option.second
                        feedbackMessage = sc.third
                        if (currentScenarioIndex < scenarios.size - 1) {
                            currentScenarioIndex++
                        } else {
                            isShiftCompleted = true
                        }
                    }
                }

                if (feedbackMessage.isNotEmpty()) {
                    item { NightShiftFeedback(feedbackMessage) }
                }
            } else {
                item {
                    NightShiftCompletedCard(shiftScore = shiftScore) {
                        currentScenarioIndex = 0
                        shiftScore = SHIFT_SCORE_START
                        isShiftCompleted = false
                        feedbackMessage = ""
                    }
                }
            }
        }
    }
}

// 5. Lab Values Lab (مختبر القيم المخبرية المتقدم)
@Composable
fun LabValuesLabScreen(onBack: () -> Unit) {
    BackHandler { onBack() }
    var searchQuery by remember { mutableStateOf("") }
    var selectedTab by remember { mutableIntStateOf(0) }
    val labs = labValuesEntries
    val filteredLabs = labs.filter { it.first.contains(searchQuery) || it.third.contains(searchQuery) }

    DrawerScreenScaffold(title = "مختبر القيم المخبرية والتحاليل (Lab Values)", onBack = onBack) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            TabRow(selectedTabIndex = selectedTab, containerColor = MaterialTheme.colorScheme.surface) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("القيم المخبرية", fontWeight = FontWeight.Bold) })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("اختبار المختبر (Quiz)", fontWeight = FontWeight.Bold) })
            }
            if (selectedTab == 0) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    item {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            label = { Text("بحث عن تحليل أو اختبار مخبري...") },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        )
                    }

                    items(filteredLabs) { lab ->
                        LabValuesRow(lab)
                    }
                }
            } else {
                LabQuizTab(cases = labQuizCases)
            }
        }
    }
}

// 6. Clinical Calculators — directory by specialty (دليل الحاسبات حسب الاختصاص)
// Reorganization (Nov 2026 — doctor's order): the calculators used to render
// as one chaotic screen — the 4 hardcoded calculators on top, then huge
// cards carrying formula + inputs + interpretation + example + source for
// every spec in the list. Now there is ONE directory screen: specialty
// chips with counts, and clean rows showing ONLY the calculator name plus
// one short description line (from calcCatalog.kt — the single
// classification source for all 66 tools). Tapping a row opens that
// calculator's own detail screen, which renders its full existing content
// unchanged: for specs the title, formula, inputs, the existing
// SpecComputeBlock, interpretation, worked example and source; for the 4
// hardcoded calculators their existing components as-is; CURB-65 / ABG open
// OfflineClinicalCalculatorsScreen on their tab; the 4 bedside panes open
// BedsideDosingAndIcuSuiteScreen on their tab. No medical content, formula
// or compute logic was changed — navigation and grouping only.
private val CALC_CATEGORIES: List<String> get() = CALC_CATEGORY_TITLES

@Composable
fun ClinicalCalculatorsExpandedScreen(
    onBack: () -> Unit,
    initialCategory: String = CALC_CATEGORY_TITLES.first()
) {
    val calcContext = androidx.compose.ui.platform.LocalContext.current
    // 1.2.70 C4: the 56 specs load from bundled JSON (calcSpecs).
    val allCalcSpecs = remember(calcContext) { calcSpecs(calcContext) }
    val specsById = remember(allCalcSpecs) { allCalcSpecs.associateBy { it.id } }
    var selectedCalcCategory by remember {
        mutableStateOf(
            if (initialCategory in CALC_CATEGORY_TITLES) initialCategory else CALC_CATEGORY_TITLES.first()
        )
    }
    var selectedToolKey by remember { mutableStateOf<String?>(null) }
    val backToDirectory: () -> Unit = { selectedToolKey = null }

    when (val key = selectedToolKey) {
        null -> CalculatorsDirectoryScreen(
            onBack = onBack,
            selectedCategory = selectedCalcCategory,
            onSelectCategory = { selectedCalcCategory = it },
            specsById = specsById,
            onOpenTool = { selectedToolKey = it }
        )
        "curb65" -> OfflineClinicalCalculatorsScreen(onBack = backToDirectory, initialTab = 0)
        "abg_interpreter" -> OfflineClinicalCalculatorsScreen(onBack = backToDirectory, initialTab = 1)
        "bedside_icu" -> BedsideDosingAndIcuSuiteScreen(
            initialTab = BedsideClinicalTab.ICU_INFUSIONS,
            onBack = backToDirectory
        )
        "bedside_fluids" -> BedsideDosingAndIcuSuiteScreen(
            initialTab = BedsideClinicalTab.FLUIDS_AND_BURNS,
            onBack = backToDirectory
        )
        "bedside_renal_abx" -> BedsideDosingAndIcuSuiteScreen(
            initialTab = BedsideClinicalTab.RENAL_ANTIBIOTICS,
            onBack = backToDirectory
        )
        "bedside_peds" -> BedsideDosingAndIcuSuiteScreen(
            initialTab = BedsideClinicalTab.PEDIATRIC_DOSING,
            onBack = backToDirectory
        )
        "wells_dvt", "wells_pe", "gcs", "cha2ds2vasc" -> HardcodedCalcDetailScreen(
            toolKey = key,
            onBack = backToDirectory
        )
        else -> {
            val spec = specsById[key]
            if (spec != null) {
                CalcSpecDetailScreen(spec = spec, onBack = backToDirectory)
            } else {
                CalculatorsDirectoryScreen(
                    onBack = onBack,
                    selectedCategory = selectedCalcCategory,
                    onSelectCategory = { selectedCalcCategory = it },
                    specsById = specsById,
                    onOpenTool = { selectedToolKey = it }
                )
            }
        }
    }
}

/**
 * شاشة الدليل: شرائح الاختصاصات العشرة مع عدّاد كل فئة، وصفوف نظيفة
 * بالاسم + سطر وصف قصير فقط — بلا صيغ ولا معايير ولا أرقام في القائمة.
 */
@Composable
private fun CalculatorsDirectoryScreen(
    onBack: () -> Unit,
    selectedCategory: String,
    onSelectCategory: (String) -> Unit,
    specsById: Map<String, CalcSpec>,
    onOpenTool: (String) -> Unit
) {
    BackHandler { onBack() }
    val visibleEntries = remember(selectedCategory) {
        calcCatalogEntries.filter { it.categoryTitleAr == selectedCategory }
    }
    // Tablet 1.2.75: hoisted — LazyColumn's scope is not @Composable.
    val mediumWidth = isMediumWidth()
    DrawerScreenScaffold(title = "الحاسبات الطبية", onBack = onBack) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            item {
                Text(
                    "كل الحاسبات مرتبة حسب الاختصاص الطبي — اختر اختصاصًا ثم اضغط أي حاسبة لفتحها كاملة بصيغتها ومدخلاتها وتفسيرها.",
                    fontSize = 13.sp, lineHeight = 20.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
                )
            }
            item {
                // Specialty bar: horizontally scrollable chips with the
                // catalog count of each of the 10 specialties.
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CALC_CATEGORIES.forEach { category ->
                        FilterChip(
                            selected = selectedCategory == category,
                            onClick = { onSelectCategory(category) },
                            label = { Text("$category (${calcCatalogCountOf(category)})", fontWeight = FontWeight.Bold) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MaroonPrimary, selectedLabelColor = Color.White)
                        )
                    }
                }
            }
            item {
                Text(
                    "حاسبات $selectedCategory (${visibleEntries.size})",
                    fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk(),
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            // Tablet 1.2.75: two columns at ≥600 dp (chunked rows
            // inside the LazyColumn, so the header and chips stay
            // above the grid); one column on phones, unchanged.
            if (mediumWidth) {
                val rows = visibleEntries.chunked(2)
                items(rows, key = { it.first().key }) { row ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        row.forEach { entry ->
                            val title = entry.titleAr ?: specsById[entry.key]?.titleAr ?: entry.key
                            Box(modifier = Modifier.weight(1f)) {
                                CalcDirectoryCard(title, entry.shortDescriptionAr) { onOpenTool(entry.key) }
                            }
                        }
                        if (row.size == 1) Spacer(modifier = Modifier.weight(1f))
                    }
                }
            } else {
            items(visibleEntries, key = { it.key }) { entry ->
                val title = entry.titleAr ?: specsById[entry.key]?.titleAr ?: entry.key
                CalcDirectoryCard(title, entry.shortDescriptionAr) { onOpenTool(entry.key) }
            }
            }
        }
    }
}

/** One calculator directory card (title + one-line description). */
@Composable
private fun CalcDirectoryCard(title: String, description: String, onOpen: () -> Unit) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth().clickable { onOpen() }
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
            Spacer(modifier = Modifier.height(4.dp))
            Text(description, fontSize = 13.sp, lineHeight = 20.sp)
        }
    }
}

/**
 * شاشة تفصيل مواصفة واحدة: المحتوى الكامل القائم كما هو حرفيًا —
 * العنوان والصيغة والمدخلات وكتلة الحساب القائمة والتفسير والمثال
 * المحسوب والمصدر، من حقول الـ CalcSpec نفسها دون أي إعادة كتابة.
 */
@Composable
private fun CalcSpecDetailScreen(spec: CalcSpec, onBack: () -> Unit) {
    BackHandler { onBack() }
    DrawerScreenScaffold(title = "الحاسبات الطبية", onBack = onBack) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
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
                        Text(spec.titleAr, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(spec.formula, fontSize = 13.sp, lineHeight = 20.sp)
                        Spacer(modifier = Modifier.height(8.dp))
                        if (spec.id in scoreSpecIds) {
                            // The 19 interactive scores render their items as
                            // choice chips inside SpecComputeBlock below; the
                            // numeric inputs list (with zero-ish defaults)
                            // would falsely imply an assessment already made.
                            Text("قيّم البنود التالية — تُحسب الدرجة فور اكتمالها:", fontWeight = FontWeight.Bold, color = brandInk(), fontSize = 12.sp)
                        } else {
                            Text("المدخلات:", fontWeight = FontWeight.Bold, color = brandInk(), fontSize = 12.sp)
                            spec.inputs.forEach { input ->
                                Text(
                                    "• ${input.labelAr} (${input.unit})" +
                                        (if (input.min != null && input.max != null) " — المجال: ${input.min} إلى ${input.max}" else "") +
                                        (if (input.default != null) " — الافتراضي: ${input.default}" else ""),
                                    fontSize = 13.sp, lineHeight = 20.sp
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        SpecComputeBlock(spec)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("التفسير:", fontWeight = FontWeight.Bold, color = brandInk(), fontSize = 12.sp)
                        Text(spec.interpretation, fontSize = 13.sp, lineHeight = 20.sp)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("مثال محسوب:", fontWeight = FontWeight.Bold, color = brandInk(), fontSize = 12.sp)
                        Text(spec.workedExample, fontSize = 13.sp, lineHeight = 20.sp)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("المصدر: ${spec.source}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                    }
                }
            }
        }
    }
}

data class LabQuizCase(
    val valuesText: String,
    val question: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String
)

val labQuizCases = listOf(
    LabQuizCase(
        valuesText = "Hb 7.2 g/dL, MCV 68 fL, ferritin 8 ng/mL",
        question = "ما النمط المخبري الأرجح؟",
        options = listOf("فقر دم بعوز فيتامين B12", "فقر دم بعوز الحديد", "فقر دم انحلالي", "فقر دم مرض مزمن"),
        correctIndex = 1,
        explanation = "فقر دم صغير الكريات (MCV منخفض) مع فيريتين منخفض جداً = عوز حديد."
    ),
    LabQuizCase(
        valuesText = "Hb 9.5 g/dL, MCV 118 fL, B12 90 pg/mL",
        question = "ما النمط المخبري الأرجح؟",
        options = listOf("فقر دم بعوز الحديد", "تالاسيميا", "فقر دم كبير الكريات بعوز B12", "فقر دم انحلالي"),
        correctIndex = 2,
        explanation = "فقر دم كبير الكريات (MCV مرتفع) مع B12 منخفض = فقر دم ضخم الأرومات بعوز B12."
    ),
    LabQuizCase(
        valuesText = "WBC 22,000 /μL, neutrophils 88%, CRP 180 mg/L",
        question = "ما النمط المخبري الأرجح؟",
        options = listOf("عدوى فيروسية", "قصور درق", "عدوى جرثومية حادة", "فقر دم"),
        correctIndex = 2,
        explanation = "كثرة بيض مع سيطرة عدلات وCRP مرتفع جداً = عدوى جرثومية حادة."
    ),
    LabQuizCase(
        valuesText = "Fasting glucose 210 mg/dL, HbA1c 9.2%",
        question = "ما النمط المخبري الأرجح؟",
        options = listOf("ما قبل السكري فقط", "نقص سكر", "متلازمة كوشينغ", "داء سكري"),
        correctIndex = 3,
        explanation = "غلوكوز صيام ≥ 126 mg/dL وHbA1c ≥ 6.5% = داء سكري، وليس ما قبل السكري."
    ),
    LabQuizCase(
        valuesText = "ALT 980 U/L, AST 720 U/L, ALP 90 U/L, bilirubin 3.5 mg/dL",
        question = "ما النمط المخبري الأرجح؟",
        options = listOf("أذية كبدية خلوية حادة (التهاب كبد)", "ركود صفراوي", "التهاب بنكرياس حاد", "قصور قلب"),
        correctIndex = 0,
        explanation = "ارتفاع هائل في الناقلات الأمينية مع ALP شبه طبيعية = أذية كبدية خلوية حادة."
    ),
    LabQuizCase(
        valuesText = "ALP 420 U/L, bilirubin 6.8 mg/dL, ALT 60 U/L, AST 55 U/L",
        question = "ما النمط المخبري الأرجح؟",
        options = listOf("أذية كبدية خلوية حادة", "التهاب كبد فيروسي حاد", "ركود صفراوي", "انحلال دم"),
        correctIndex = 2,
        explanation = "ارتفاع ALP والبيليروبين مع ارتفاع طفيف في الناقلات = نمط ركودي صفراوي."
    ),
    LabQuizCase(
        valuesText = "pH 7.52, HCO3 32 mEq/L, K 2.8 mEq/L, Cl 90 mEq/L",
        question = "ما النمط المخبري الأرجح؟",
        options = listOf("حماض تنفسي", "قلاء استقلابي ناقص البوتاسيوم", "حماض استقلابي عالي الفجوة", "قلاء تنفسي"),
        correctIndex = 1,
        explanation = "pH مرتفع مع HCO3 مرتفعة ونقص بوتاسيوم = قلاء استقلابي ناقص البوتاسيوم (إقياء أو مدرات)."
    ),
    LabQuizCase(
        valuesText = "K 6.8 mEq/L, Cr 4.2 mg/dL, urea 95 mg/dL",
        question = "ما النمط المخبري الأرجح؟",
        options = listOf("نقص بوتاسيوم", "فرط بوتاسيوم مع أذية كلوية حادة", "حماض تنفسي", "فرط كالسيوم"),
        correctIndex = 1,
        explanation = "فرط بوتاسيوم مهدد للحياة مع ارتفاع الكرياتينين واليوريا = أذية كلوية حادة مع فرط بوتاسيوم."
    ),
    LabQuizCase(
        valuesText = "Platelets 18,000 /μL, Hb 12.8 g/dL, WBC 6,500 /μL",
        question = "ما النمط المخبري الأرجح؟",
        options = listOf("فقر دم لا تنسجي", "ابيضاض دم حاد", "نقص صفيحات معزول شديد", "نقص صفيحات خفيف عابر"),
        correctIndex = 2,
        explanation = "صفيحات < 20,000 مع Hb وWBC طبيعيين = نقص صفيحات معزول شديد بخطر نزف عفوي."
    ),
    LabQuizCase(
        valuesText = "TSH 18 mIU/L, FT4 0.5 ng/dL",
        question = "ما النمط المخبري الأرجح؟",
        options = listOf("فرط درق", "قصور درق ثانوي (نخامي)", "متلازمة المريض السوي الدرق", "قصور درق أولي"),
        correctIndex = 3,
        explanation = "TSH مرتفع مع FT4 منخفض = قصور درق أولي (منشأ درقي)."
    ),
    LabQuizCase(
        valuesText = "TSH 0.05 mIU/L, FT4 3.2 ng/dL",
        question = "ما النمط المخبري الأرجح؟",
        options = listOf("قصور درق", "فرط درق", "قصور نخامي", "مقاومة هرمون درقي"),
        correctIndex = 1,
        explanation = "TSH مكبوت مع FT4 مرتفع = فرط درق."
    ),
    LabQuizCase(
        valuesText = "pH 7.18, HCO3 10 mEq/L, lactate 6.5 mmol/L, Na 140, Cl 102",
        question = "ما النمط المخبري الأرجح؟",
        options = listOf("حماض تنفسي", "قلاء استقلابي", "حماض استقلابي طبيعي الفجوة", "حماض لاكتيكي (حماض استقلابي عالي الفجوة)"),
        correctIndex = 3,
        explanation = "الفجوة الصواعدية = 140 − (102 + 10) = 28 mEq/L (مرتفعة) مع لاكتات 6.5 = حماض لاكتيكي."
    )
)

val abgQuizCases = listOf(
    LabQuizCase(
        valuesText = "pH 7.28, PaCO2 30 mmHg, HCO3 14 mEq/L, Na 140, Cl 108",
        question = "ما الاضطراب الحمضي-القاعدي الأرجح؟",
        options = listOf("حماض استقلابي عالي الفجوة", "حماض استقلابي طبيعي الفجوة", "حماض تنفسي", "قلاء استقلابي"),
        correctIndex = 0,
        explanation =
            "الفجوة الصواعدية = 140 − (108 + 14) = 18 mEq/L (مرتفعة) مع pH منخفض وHCO3 منخفضة = حماض استقلابي عالي " +
                "الفجوة؛ وPaCO2 المتوقعة بمعادلة وينتر = 1.5×14+8±2 = 29±2، والقيمة الفعلية 30 ضمنها، فالتعويض " +
                "التنفسي كافٍ."
    ),
    LabQuizCase(
        valuesText = "pH 7.30, PaCO2 34 mmHg, HCO3 16 mEq/L, Na 140, Cl 116",
        question = "ما الاضطراب الحمضي-القاعدي الأرجح؟",
        options = listOf("حماض استقلابي عالي الفجوة", "حماض استقلابي طبيعي الفجوة", "حماض تنفسي", "قلاء تنفسي"),
        correctIndex = 1,
        explanation =
            "الفجوة الصواعدية = 140 − (116 + 16) = 8 mEq/L (طبيعية) مع pH منخفض وHCO3 منخفضة = حماض استقلابي طبيعي " +
                "الفجوة (كإسهال أو حماض أنبوبي كلوي)؛ وPaCO2 المتوقعة بمعادلة وينتر = 1.5×16+8±2 = 32±2، والقيمة " +
                "الفعلية 34 ضمنها، فالتعويض كافٍ."
    ),
    LabQuizCase(
        valuesText = "pH 7.52, PaCO2 48 mmHg, HCO3 34 mEq/L, Na 140, Cl 98",
        question = "ما الاضطراب الحمضي-القاعدي الأرجح؟",
        options = listOf("قلاء تنفسي", "حماض استقلابي", "قلاء استقلابي", "حماض تنفسي"),
        correctIndex = 2,
        explanation =
            "الفجوة الصواعدية = 140 − (98 + 34) = 8 mEq/L (طبيعية)؛ pH مرتفع مع HCO3 مرتفعة = قلاء استقلابي أولي، " +
                "وارتفاع PaCO2 إلى 48 هو التعويض التنفسي المتوقع."
    ),
    LabQuizCase(
        valuesText = "pH 7.30, PaCO2 60 mmHg, HCO3 27 mEq/L, Na 140, Cl 102",
        question = "ما الاضطراب الحمضي-القاعدي الأرجح؟",
        options = listOf("حماض تنفسي", "حماض استقلابي", "قلاء تنفسي", "قلاء استقلابي"),
        correctIndex = 0,
        explanation =
            "الفجوة الصواعدية = 140 − (102 + 27) = 11 mEq/L (طبيعية)؛ pH منخفض مع PaCO2 مرتفعة = حماض تنفسي أولي " +
                "(نقص تهوية)، وHCO3 المرتفعة قليلاً تعويض كلوي مبكر."
    ),
    LabQuizCase(
        valuesText = "pH 7.50, PaCO2 26 mmHg, HCO3 20 mEq/L, Na 140, Cl 108",
        question = "ما الاضطراب الحمضي-القاعدي الأرجح؟",
        options = listOf("قلاء استقلابي", "قلاء تنفسي", "حماض تنفسي", "حماض استقلابي"),
        correctIndex = 1,
        explanation =
            "الفجوة الصواعدية = 140 − (108 + 20) = 12 mEq/L (ضمن الطبيعي)؛ pH مرتفع مع PaCO2 منخفضة = قلاء تنفسي " +
                "أولي (فرط تهوية)، وانخفاض HCO3 تعويض كلوي."
    ),
    LabQuizCase(
        valuesText = "pH 7.38, PaCO2 22 mmHg, HCO3 12 mEq/L, Na 140, Cl 106",
        question = "ما الاضطراب الحمضي-القاعدي الأرجح؟",
        options = listOf(
            "حماض استقلابي عالي الفجوة وحده معوض تعويضاً كافياً",
            "حماض استقلابي طبيعي الفجوة",
            "حماض استقلابي عالي الفجوة مع قلاء تنفسي مرافق",
            "قلاء استقلابي"
        ),
        correctIndex = 2,
        explanation =
            "الفجوة الصواعدية = 140 − (106 + 12) = 22 mEq/L (مرتفعة) = حماض استقلابي عالي الفجوة، لكن PaCO2 المتوقعة " +
                "بمعادلة وينتر = 1.5×12+8±2 = 26±2، والقيمة الفعلية 22 أقل منها، وpH شبه طبيعي رغم شدة الحماض = قلاء " +
                "تنفسي مرافق (اضطراب مختلط)."
    ),
    LabQuizCase(
        valuesText = "pH 7.42, PaCO2 40 mmHg, HCO3 24 mEq/L, Na 144, Cl 100",
        question = "ما الاضطراب الحمضي-القاعدي الأرجح؟",
        options = listOf("حماض استقلابي عالي الفجوة وحده", "حماض استقلابي طبيعي الفجوة", "قلاء تنفسي", "حماض استقلابي عالي الفجوة مع قلاء استقلابي مرافق"),
        correctIndex = 3,
        explanation =
            "الفجوة الصواعدية = 144 − (100 + 24) = 20 mEq/L (مرتفعة) تثبت حماضاً استقلابياً عالي الفجوة، لكن HCO3 لم " +
                "تنخفض كما يتوقع من الحماض وحده (بقيت 24 رغم ارتفاع الفجوة 8 فوق الطبيعي) وpH طبيعي = قلاء استقلابي " +
                "مرافق (اضطراب مختلط)."
    ),
    LabQuizCase(
        valuesText = "pH 7.40, PaCO2 40 mmHg, HCO3 24 mEq/L, Na 140, Cl 104",
        question = "ما الاضطراب الحمضي-القاعدي الأرجح؟",
        options = listOf("حماض استقلابي", "غازات دم طبيعية", "قلاء تنفسي", "حماض تنفسي"),
        correctIndex = 1,
        explanation = "الفجوة الصواعدية = 140 − (104 + 24) = 12 mEq/L (طبيعية)؛ pH وPaCO2 وHCO3 كلها ضمن المجال الطبيعي = غازات دم شرياني طبيعية بلا اضطراب."
    ),
    LabQuizCase(
        valuesText = "pH 7.25, PaCO2 45 mmHg, HCO3 15 mEq/L, Na 140, Cl 110",
        question = "ما الاضطراب الحمضي-القاعدي الأرجح؟ (فحص تعويض وينتر)",
        options = listOf(
            "حماض استقلابي عالي الفجوة مع حماض تنفسي مرافق",
            "حماض استقلابي عالي الفجوة معوض تعويضاً كافياً",
            "حماض تنفسي وحده",
            "حماض استقلابي طبيعي الفجوة"
        ),
        correctIndex = 0,
        explanation =
            "الفجوة الصواعدية = 140 − (110 + 15) = 15 mEq/L (مرتفعة) = حماض استقلابي عالي الفجوة، لكن PaCO2 المتوقعة " +
                "بمعادلة وينتر = 1.5×15+8±2 = 30.5±2، والقيمة الفعلية 45 أعلى بكثير = تعويض تنفسي غير كافٍ لوجود " +
                "حماض تنفسي مرافق (اضطراب مختلط)."
    ),
    LabQuizCase(
        valuesText = "pH 7.34, PaCO2 60 mmHg, HCO3 32 mEq/L, Na 140, Cl 100",
        question = "ما الاضطراب الحمضي-القاعدي الأرجح؟",
        options = listOf("حماض تنفسي حاد", "حماض استقلابي", "حماض تنفسي مزمن معوض كلوياً", "قلاء استقلابي"),
        correctIndex = 2,
        explanation =
            "الفجوة الصواعدية = 140 − (100 + 32) = 8 mEq/L (طبيعية)؛ PaCO2 مرتفعة جداً مع pH شبه طبيعي وHCO3 مرتفعة " +
                "جداً = حماض تنفسي مزمن مع تعويض كلوي كامل تقريباً (لا حماضاً حاداً، لأن الحاد لا يرفع HCO3 إلى هذا " +
                "الحد)."
    )
)

@Composable
private fun LabQuizTab(cases: List<LabQuizCase>) {
    var index by remember { mutableIntStateOf(0) }
    var selectedOption by remember { mutableStateOf<Int?>(null) }
    var submitted by remember { mutableStateOf(false) }
    var score by remember { mutableIntStateOf(0) }
    var finished by remember { mutableStateOf(false) }
    val current = cases.getOrNull(index)
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (finished) {
            LabQuizFinishedCard(score = score, total = cases.size) {
                index = 0; selectedOption = null; submitted = false; score = 0; finished = false
            }
        } else if (current != null) {
            Text("السؤال ${index + 1} من ${cases.size} — النقاط: $score", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = brandInk())
            LabQuizQuestionCard(current)
            current.options.forEachIndexed { optIdx, opt ->
                LabQuizOptionCard(
                    option = opt,
                    isSelected = selectedOption == optIdx,
                    submitted = submitted,
                    isCorrect = optIdx == current.correctIndex
                ) { selectedOption = optIdx }
            }
            if (!submitted) {
                LabQuizSubmitButton(enabled = selectedOption != null) {
                    if (selectedOption != null) {
                        submitted = true
                        if (selectedOption == current.correctIndex) score++
                    }
                }
            } else {
                LabQuizResultCard(
                    current = current,
                    selectedOption = selectedOption,
                    isLast = index + 1 >= cases.size
                ) {
                    if (index + 1 >= cases.size) finished = true
                    else { index++; selectedOption = null; submitted = false }
                }
            }
        }
    }
}
