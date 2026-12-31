@file:Suppress("TooManyFunctions") // 1.2.110 calculator tabs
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateMapOf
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

private const val TAB_REQUIRED = 3

private val RATE_TABS = listOf("معدل السنوات", "الخمس والوطني", "التخرج والمفاضلة", "العلامة المطلوبة", "الاختصاصات")

@Composable
@Suppress("LongMethod") // 1.2.115: back-step history added to this screen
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
    // 1.2.115: تاريخ تبويبات الحاسبة — الرجوع للتبويب
    // السابق قبل العودة للملف الشخصي.
    var tabHistory by remember { mutableStateOf<List<Int>>(emptyList()) }
    val stepBack: () -> Unit = {
        if (tabHistory.isNotEmpty()) {
            tab = tabHistory.last()
            tabHistory = tabHistory.dropLast(1)
        } else {
            onBack()
        }
    }
    androidx.activity.compose.BackHandler(enabled = tabHistory.isNotEmpty()) {
        stepBack()
    }
    // 1.2.102 — الحاسبة بالملف الشخصي فقط: بلا عدّاد ولا قفل.
    DrawerScreenScaffold(title = RATE_CALC_TITLE, onBack = stepBack) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding)
                .background(libScreenBackground()).padding(horizontal = 16.dp)
        ) {
            Spacer(Modifier.height(10.dp))
            Text(sy.medpro.watani.data.tr("احسب معدلك سنة بسنة، واعرف علامة الوطني التي تحتاجها والاختصاصات التي تفتحها لك."),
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
                        onClick = {
                            if (index != tab) {
                                tabHistory = sy.medpro.watani.ui.host
                                    .backStackPush(tabHistory, tab)
                                tab = index
                            }
                        },
                        label = { Text(sy.medpro.watani.data.tr(label), fontWeight = FontWeight.Bold) }
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Box(Modifier.weight(1f)) {
                when (tab) {
                    0 -> YearsTab(context, inputs, yearAverages)
                    1 -> FiveAndNationalTab(context, inputs, yearAverages, five)
                    2 -> GraduationTab(context, inputs, five)
                    TAB_REQUIRED -> RequiredMarkTab(context, inputs, five)
                    else -> SpecialtiesTab(
                        context, inputs,
                        graduationResultOf(inputs, five)?.diffImprove
                            ?: differentialOf(inputs, five)
                    )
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

internal const val RATE_MIN = 0.0
internal const val RATE_MAX = 100.0

private fun differentialOf(inputs: Map<String, String>, five: Double?): Double? {
    val national = RateCalcLogic.parseMark(inputs["national_mark"] ?: "")
    val fiveValue = five ?: RateCalcLogic.parseMark(inputs["five_avg"] ?: "")
    val valid = national != null && fiveValue != null &&
        national in RATE_MIN..RATE_MAX && fiveValue in RATE_MIN..RATE_MAX
    return if (valid) {
        RateCalcLogic.differentialAverage(fiveValue!!, national!!)
    } else {
        null
    }
}

internal data class RateFieldArgs(
    val label: String,
    val value: String,
    val maxHint: String,
    val numeric: Boolean = true
)

/** رقم واحد نظيف: أرقام عربية أو إنكليزية، نقطة عشرية واحدة، وسالب بالبداية فقط. */
internal fun sanitizeNumericInput(text: String): String {
    val out = StringBuilder()
    var dotSeen = false
    text.forEachIndexed { index, c ->
        when {
            c.isDigit() || c in '٠'..'٩' || c in '۰'..'۹' -> out.append(c)
            (c == '.' || c == ',' || c == '٫') && !dotSeen -> {
                out.append('.')
                dotSeen = true
            }
            c == '-' && index == 0 -> out.append(c)
        }
    }
    return out.toString()
}

@Composable
internal fun RateNumberField(
    args: RateFieldArgs,
    modifier: Modifier = Modifier,
    onChange: (String) -> Unit
) {
    OutlinedTextField(
        value = args.value,
        onValueChange = {
            onChange(if (args.numeric) sanitizeNumericInput(it) else it)
        },
        label = { Text(sy.medpro.watani.data.tr(args.label), fontSize = 13.sp) },
        suffix = { Text(args.maxHint, fontSize = 11.sp, color = libGoldText()) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            keyboardType = if (args.numeric) KeyboardType.Decimal else KeyboardType.Text
        ),
        modifier = modifier.fillMaxWidth()
    )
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
        Text(sy.medpro.watani.data.tr(year.title), fontSize = 17.sp, fontWeight = FontWeight.Bold, color = libAccentText())
        if (yearIndex == 0) {
            RateHintCard(
                "مواد النظري والعملي: تُجمع علامة المادة من 0.7 × النظري (من 100) + العملي (من 30) " +
                    "وتُقرَّب لأعلى عدد صحيح، ثم يُقسم مجموع المواد العشر على 10."
            )
        }
        YearSubjectFields(context, inputs, yearIndex, year)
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
        Text(sy.medpro.watani.data.tr("معدلات السنوات الخمس"), fontSize = 17.sp, fontWeight = FontWeight.Bold, color = libAccentText())
        RateHintCard("تُملأ من حسابك في «معدل السنوات» إن وجد، ويمكنك كتابة أي معدل يدويًا هنا.")
        RateCalcLogic.YEARS.forEachIndexed { i, year ->
            RateNumberField(
                RateFieldArgs(
                    label = sy.medpro.watani.data.tr("معدل ${year.title}"),
                    value = inputs["year_avg_$i"]
                        ?: yearAverages[i]?.let { fmtRate(it) } ?: "",
                    maxHint = "/100"
                )
            ) { saveRateInput(context, inputs, "year_avg_$i", it) }
        }
        if (five != null) {
            RateResultCard("معدل الخمس سنين", fmtRate(five))
        }
        Spacer(Modifier.height(4.dp))
        Text(sy.medpro.watani.data.tr("الوطني والمعدلان النهائيان"), fontSize = 17.sp, fontWeight = FontWeight.Bold, color = libAccentText())
        RateNumberField(
            RateFieldArgs(
                label = sy.medpro.watani.data.tr("علامتك في الامتحان الوطني"),
                value = inputs["national_mark"] ?: "",
                maxHint = "/100"
            )
        ) { saveRateInput(context, inputs, "national_mark", it) }
        val national = RateCalcLogic.parseMark(inputs["national_mark"] ?: "")
        if (five != null && national != null && national in RATE_MIN..RATE_MAX) {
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
        Text(sy.medpro.watani.data.tr("كم تحتاج في الوطني؟"), fontSize = 17.sp, fontWeight = FontWeight.Bold, color = libAccentText())
        RateHintCard(
            "اختر معدل التفاضل الذي تطمح له، وسنحسب علامة الوطني اللازمة له: " +
                "ضعف المعدل المرغوب ناقص معدل الخمس سنين."
        )
        RateNumberField(
            RateFieldArgs(
                label = sy.medpro.watani.data.tr("معدل الخمس سنين"),
                value = inputs["five_avg"] ?: five?.let { fmtRate(it) } ?: "",
                maxHint = "/100"
            )
        ) { saveRateInput(context, inputs, "five_avg", it) }
        RateNumberField(
            RateFieldArgs(
                label = sy.medpro.watani.data.tr("معدل التفاضل الذي تريده"),
                value = inputs["desired_diff"] ?: "",
                maxHint = "/100"
            )
        ) { saveRateInput(context, inputs, "desired_diff", it) }
        val fiveValue = RateCalcLogic.parseMark(inputs["five_avg"] ?: "") ?: five
        val desired = RateCalcLogic.parseMark(inputs["desired_diff"] ?: "")
        val bothValid = fiveValue != null && desired != null &&
            fiveValue in RATE_MIN..RATE_MAX && desired in RATE_MIN..RATE_MAX
        if (bothValid) {
            RequiredMarkResult(fiveValue!!, desired!!)
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun RequiredMarkResult(fiveValue: Double, desired: Double) {
    val required = RateCalcLogic.requiredNationalMark(fiveValue, desired)
    when {
        required > RATE_MAX -> RateResultCard(
            "علامة الوطني المطلوبة",
            fmtRate(required),
            "هذا المعدل غير ممكن حتى بعلامة وطني كاملة؛ أعلى معدل تفاضل ممكن لك هو " +
                fmtRate(RateCalcLogic.differentialAverage(fiveValue, RATE_MAX)) + "."
        )
        required <= RATE_MIN -> RateResultCard(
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
