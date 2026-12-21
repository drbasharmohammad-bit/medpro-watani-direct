package sy.medpro.watani.ui.ratecalc

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import sy.medpro.watani.ui.drawer.DrawerScreenScaffold
import sy.medpro.watani.ui.library.LibColors
import sy.medpro.watani.ui.library.libAccentText
import sy.medpro.watani.ui.library.libGoldText
import sy.medpro.watani.ui.library.libGoldTint
import sy.medpro.watani.ui.library.libScreenBackground

/**
 * حاسبة المعدل والمفاضلة (1.2.99): معدل كل سنة بموادها، معدل
 * الخمس سنين، معدل التفاضل والمعدل الجامعي على المصدقة، علامة
 * الوطني المطلوبة، وبحث الاختصاصات بحدود المفاضلات السابقة.
 * كل شيء محلي ويعمل بلا اتصال، والمدخلات محفوظة على الجهاز.
 */
const val RATE_CALC_TITLE = "حاسبة المعدل والمفاضلة"
const val RATE_CALC_PREFS = "rate_calc_inputs"

private val RATE_TABS = listOf("معدل السنوات", "الخمس والوطني", "العلامة المطلوبة", "الاختصاصات")

internal fun fmtRate(value: Double): String = String.format(Locale.US, "%.3f", value)

@Composable
fun RateCalcScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val inputs = remember { loadRateInputs(context) }
    var tab by remember { mutableIntStateOf(0) }
    val yearAverages = remember(inputs.toMap()) { computedYearAverages(inputs) }
    val five = RateCalcLogic.fiveYearsAverage(
        RateCalcLogic.YEARS.indices.map { i ->
            RateCalcLogic.parseMark(inputs["year_avg_$i"] ?: "") ?: yearAverages[i]
        }
    )
    var counted by remember { mutableStateOf(false) }
    LaunchedEffect(five) {
        if (five != null && !counted) {
            counted = true
            sy.medpro.watani.data.ToolUsageStore.recordUse(context, "rate_calculator")
        }
    }
    DrawerScreenScaffold(title = RATE_CALC_TITLE, onBack = onBack) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding)
                .background(libScreenBackground()).padding(horizontal = 16.dp)
        ) {
            Spacer(Modifier.height(10.dp))
            Text(
                "احسب معدلك سنة بسنة، واعرف علامة الوطني التي تحتاجها والاختصاصات التي تفتحها لك.",
                fontSize = 13.5.sp, lineHeight = 20.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RATE_TABS.forEachIndexed { index, label ->
                    FilterChip(
                        selected = tab == index,
                        onClick = { tab = index },
                        label = { Text(label, fontWeight = FontWeight.Bold) }
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Box(Modifier.weight(1f)) {
                when (tab) {
                    0 -> YearsTab(context, inputs, yearAverages)
                    1 -> FiveAndNationalTab(context, inputs, yearAverages, five)
                    2 -> RequiredMarkTab(context, inputs, five)
                    else -> SpecialtiesTab(context, inputs, differentialOf(inputs, five))
                }
            }
        }
    }
}

private fun loadRateInputs(context: Context): SnapshotStateMap<String, String> {
    val prefs = context.getSharedPreferences(RATE_CALC_PREFS, Context.MODE_PRIVATE)
    val map = mutableStateMapOf<String, String>()
    prefs.all.forEach { (key, value) -> (value as? String)?.let { map[key] = it } }
    return map
}

internal fun saveRateInput(
    context: Context,
    inputs: SnapshotStateMap<String, String>,
    key: String,
    value: String
) {
    inputs[key] = value
    context.getSharedPreferences(RATE_CALC_PREFS, Context.MODE_PRIVATE)
        .edit().putString(key, value).apply()
}

private fun computedYearAverages(inputs: Map<String, String>): List<Double?> =
    RateCalcLogic.YEARS.indices.map { yearIndex ->
        val year = RateCalcLogic.YEARS[yearIndex]
        RateCalcLogic.yearAverage(
            yearIndex,
            year.subjects.indices.map { RateCalcLogic.parseMark(inputs["y${yearIndex}_m$it"] ?: "") },
            year.subjects.indices.map { RateCalcLogic.parseMark(inputs["y${yearIndex}_p$it"] ?: "") }
        )
    }

private fun differentialOf(inputs: Map<String, String>, five: Double?): Double? {
    val national = RateCalcLogic.parseMark(inputs["national_mark"] ?: "") ?: return null
    val fiveValue = five ?: RateCalcLogic.parseMark(inputs["five_avg"] ?: "") ?: return null
    if (national < 0.0 || national > 100.0 || fiveValue < 0.0 || fiveValue > 100.0) return null
    return RateCalcLogic.differentialAverage(fiveValue, national)
}

@Composable
internal fun RateNumberField(
    label: String,
    value: String,
    maxHint: String,
    modifier: Modifier = Modifier,
    numeric: Boolean = true,
    onChange: (String) -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = {
            onChange(
                if (numeric) it.filter { c -> c.isDigit() || c == '.' || c == ',' || c == '٫' } else it
            )
        },
        label = { Text(label, fontSize = 13.sp) },
        suffix = { Text(maxHint, fontSize = 11.sp, color = libGoldText()) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            keyboardType = if (numeric) KeyboardType.Decimal else KeyboardType.Text
        ),
        modifier = modifier.fillMaxWidth()
    )
}

@Composable
internal fun RateResultCard(title: String, value: String, note: String? = null) {
    Box(
        modifier = Modifier.fillMaxWidth()
            .background(LibColors.MaroonBrush, RoundedCornerShape(20.dp))
            .padding(horizontal = 18.dp, vertical = 16.dp)
    ) {
        Column {
            Text(title, color = LibColors.GoldSoft, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(value, color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            if (note != null) {
                Spacer(Modifier.height(4.dp))
                Text(note, color = Color.White, fontSize = 12.5.sp, lineHeight = 18.sp)
            }
        }
    }
}

@Composable
internal fun RateHintCard(text: String) {
    Box(
        modifier = Modifier.fillMaxWidth()
            .background(libGoldTint(), RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Text(text, fontSize = 12.5.sp, lineHeight = 19.sp, color = libGoldText())
    }
}

@Composable
private fun YearsTab(
    context: Context,
    inputs: SnapshotStateMap<String, String>,
    yearAverages: List<Double?>
) {
    var yearIndex by remember { mutableIntStateOf(0) }
    val year = RateCalcLogic.YEARS[yearIndex]
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            RateCalcLogic.YEARS.forEachIndexed { index, item ->
                FilterChip(
                    selected = yearIndex == index,
                    onClick = { yearIndex = index },
                    label = { Text(item.title.removePrefix("السنة "), fontWeight = FontWeight.Bold) }
                )
            }
        }
        Text(year.title, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = libAccentText())
        if (yearIndex == 0) {
            RateHintCard(
                "مواد النظري والعملي: تُجمع علامة المادة من 0.7 × النظري (من 100) + العملي (من 30) " +
                    "وتُقرَّب لأعلى عدد صحيح، ثم يُقسم مجموع المواد العشر على 10."
            )
        }
        year.subjects.forEachIndexed { i, subject ->
            if (subject.hasPractical) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    RateNumberField(
                        label = "${subject.name} — نظري",
                        value = inputs["y${yearIndex}_m$i"] ?: "",
                        maxHint = "/100",
                        modifier = Modifier.weight(1f)
                    ) { saveRateInput(context, inputs, "y${yearIndex}_m$i", it) }
                    RateNumberField(
                        label = "${subject.name} — عملي",
                        value = inputs["y${yearIndex}_p$i"] ?: "",
                        maxHint = "/30",
                        modifier = Modifier.weight(1f)
                    ) { saveRateInput(context, inputs, "y${yearIndex}_p$i", it) }
                }
            } else {
                RateNumberField(
                    label = subject.name,
                    value = inputs["y${yearIndex}_m$i"] ?: "",
                    maxHint = "/100"
                ) { saveRateInput(context, inputs, "y${yearIndex}_m$i", it) }
            }
        }
        val average = yearAverages[yearIndex]
        if (average != null) {
            RateResultCard("معدل ${year.title}", fmtRate(average))
        } else {
            RateHintCard("املأ علامات مواد ${year.title} كلها ضمن حدودها، وسيظهر معدلك هنا مباشرة.")
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun FiveAndNationalTab(
    context: Context,
    inputs: SnapshotStateMap<String, String>,
    yearAverages: List<Double?>,
    five: Double?
) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("معدلات السنوات الخمس", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = libAccentText())
        RateHintCard("تُملأ من حسابك في «معدل السنوات» إن وجد، ويمكنك كتابة أي معدل يدويًا هنا.")
        RateCalcLogic.YEARS.forEachIndexed { i, year ->
            RateNumberField(
                label = "معدل ${year.title}",
                value = inputs["year_avg_$i"]
                    ?: yearAverages[i]?.let { fmtRate(it) } ?: "",
                maxHint = "/100"
            ) { saveRateInput(context, inputs, "year_avg_$i", it) }
        }
        if (five != null) {
            RateResultCard("معدل الخمس سنين", fmtRate(five))
        }
        Spacer(Modifier.height(4.dp))
        Text("الوطني والمعدلان النهائيان", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = libAccentText())
        RateNumberField(
            label = "علامتك في الامتحان الوطني",
            value = inputs["national_mark"] ?: "",
            maxHint = "/100"
        ) { saveRateInput(context, inputs, "national_mark", it) }
        val national = RateCalcLogic.parseMark(inputs["national_mark"] ?: "")
        if (five != null && national != null && national in 0.0..100.0) {
            RateResultCard(
                "معدل التفاضل على الدراسات والصحة",
                fmtRate(RateCalcLogic.differentialAverage(five, national)),
                "نصف معدل الخمس سنين + نصف علامة الوطني."
            )
            RateResultCard(
                "المعدل الجامعي على مصدقة التخرج",
                fmtRate(RateCalcLogic.universityAverage(five, national)),
                "مجموع السنوات الست مقسومًا على ستة: (معدل الخمس × 5 + الوطني) ÷ 6."
            )
        } else {
            RateHintCard("أكمل معدلات السنوات الخمس وعلامة الوطني ليظهر معدل التفاضل والمعدل الجامعي.")
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun RequiredMarkTab(
    context: Context,
    inputs: SnapshotStateMap<String, String>,
    five: Double?
) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("كم تحتاج في الوطني؟", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = libAccentText())
        RateHintCard(
            "اختر معدل التفاضل الذي تطمح له، وسنحسب علامة الوطني اللازمة له: " +
                "ضعف المعدل المرغوب ناقص معدل الخمس سنين."
        )
        RateNumberField(
            label = "معدل الخمس سنين",
            value = inputs["five_avg"] ?: five?.let { fmtRate(it) } ?: "",
            maxHint = "/100"
        ) { saveRateInput(context, inputs, "five_avg", it) }
        RateNumberField(
            label = "معدل التفاضل الذي تريده",
            value = inputs["desired_diff"] ?: "",
            maxHint = "/100"
        ) { saveRateInput(context, inputs, "desired_diff", it) }
        val fiveValue = RateCalcLogic.parseMark(inputs["five_avg"] ?: "") ?: five
        val desired = RateCalcLogic.parseMark(inputs["desired_diff"] ?: "")
        if (fiveValue != null && desired != null &&
            fiveValue in 0.0..100.0 && desired in 0.0..100.0
        ) {
            val required = RateCalcLogic.requiredNationalMark(fiveValue, desired)
            when {
                required > 100.0 -> RateResultCard(
                    "علامة الوطني المطلوبة",
                    fmtRate(required),
                    "هذا المعدل غير ممكن حتى بعلامة وطني كاملة؛ أعلى معدل تفاضل ممكن لك هو " +
                        fmtRate(RateCalcLogic.differentialAverage(fiveValue, 100.0)) + "."
                )
                required <= 0.0 -> RateResultCard(
                    "علامة الوطني المطلوبة",
                    "0",
                    "معدل الخمس سنين وحده يكفي لهذا الهدف، لكن لا بد من اجتياز الوطني نفسه."
                )
                else -> RateResultCard(
                    "علامة الوطني المطلوبة",
                    fmtRate(required),
                    "تحتاج هذه العلامة أو أعلى في الامتحان الوطني لتصل إلى معدل التفاضل المرغوب."
                )
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}
