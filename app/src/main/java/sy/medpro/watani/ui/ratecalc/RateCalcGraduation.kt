package sy.medpro.watani.ui.ratecalc

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.library.libAccentText

/**
 * 1.2.102 — تبويب التخرج والمفاضلة الموحدة: عملي السادسة،
 * كتلتا كانون مع الانحراف المعياري، تحسين أيار، مقارنة
 * الانسحاب، وقيمة العلامة الواحدة. المدخلات محفوظة محليًا،
 * ومعدل الخمس يأتي من حساب السنوات إن وجد.
 */
internal fun graduationResultOf(
    inputs: Map<String, String>,
    five: Double?
): GraduationResult? {
    fun mark(key: String) = RateCalcLogic.parseMark(inputs[key] ?: "")
    val fiveValue = mark("grad_five") ?: mark("five_avg") ?: five
    return GraduationCalc.compute(
        GraduationInput(
            five = fiveValue,
            practical30 = mark("grad_prac"),
            janBlock1 = mark("grad_jan1"),
            janBlock2 = mark("grad_jan2"),
            janSd1 = mark("grad_sd1"),
            janSd2 = mark("grad_sd2"),
            mayBlock1 = mark("grad_may1"),
            mayBlock2 = mark("grad_may2"),
            sixthWeight15 = inputs["grad_weight"] != "sixth"
        )
    )
}

@Composable
internal fun GraduationTab(
    context: Context,
    inputs: SnapshotStateMap<String, String>,
    five: Double?
) {
    val result = graduationResultOf(inputs, five)
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(sy.medpro.watani.data.tr("التخرج والمفاضلة الموحدة"),
            fontSize = 17.sp, fontWeight = FontWeight.Bold, color = libAccentText()
        )
        RateHintCard(
            "السنة السادسة = عملي السادسة (من 30) + 70% من الوطني، " +
                "والمعدل التفاضلي = 60% معدل التخرج + 40% أعلى وطني. " +
                "النجاح في كانون (60% فأكثر) يثبّت معدل التخرج، وتحسين أيار يرفع حصة الـ40% فقط."
        )
        GraduationFields(context, inputs, five)
        if (result == null) {
            RateHintCard("املأ معدل الخمس وعملي السادسة وكتلتي كانون ضمن حدودها، وستظهر النتائج هنا مباشرة.")
        } else {
            GraduationResults(context, inputs, result)
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun GraduationFields(
    context: Context,
    inputs: SnapshotStateMap<String, String>,
    five: Double?
) {
    GraduationPresets(context, inputs)
    Text(sy.medpro.watani.data.tr("وزن السنة السادسة في معدل التخرج"), fontWeight = FontWeight.Bold, fontSize = 14.sp)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
            selected = inputs["grad_weight"] != "sixth",
            onClick = { saveRateInput(context, inputs, "grad_weight", "15") },
            label = { Text(sy.medpro.watani.data.tr("85% خمس + 15% سادسة"), fontWeight = FontWeight.Bold) }
        )
        FilterChip(
            selected = inputs["grad_weight"] == "sixth",
            onClick = { saveRateInput(context, inputs, "grad_weight", "sixth") },
            label = { Text(sy.medpro.watani.data.tr("المتوسط السداسي"), fontWeight = FontWeight.Bold) }
        )
    }
    RateNumberField(
        RateFieldArgs(
            label = sy.medpro.watani.data.tr("معدل السنوات الخمس"),
            value = inputs["grad_five"] ?: five?.let { fmtRate(it) } ?: "",
            maxHint = "/100"
        )
    ) { saveRateInput(context, inputs, "grad_five", it) }
    RateNumberField(
        RateFieldArgs(
            label = sy.medpro.watani.data.tr("عملي السنة السادسة والمقابلات"),
            value = inputs["grad_prac"] ?: "",
            maxHint = "/30"
        )
    ) { saveRateInput(context, inputs, "grad_prac", it) }
    GraduationNationalFields(context, inputs)

}

@Composable
private fun GraduationNationalFields(
    context: Context,
    inputs: SnapshotStateMap<String, String>
) {
    Text(sy.medpro.watani.data.tr("الوطني — دورة كانون"), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = libAccentText())
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        RateNumberField(
            RateFieldArgs("الكتلة الأولى", inputs["grad_jan1"] ?: "", "/100"),
            modifier = Modifier.weight(1f)
        ) { saveRateInput(context, inputs, "grad_jan1", it) }
        RateNumberField(
            RateFieldArgs("انحرافها المعياري", inputs["grad_sd1"] ?: "", "+/-"),
            modifier = Modifier.weight(1f)
        ) { saveRateInput(context, inputs, "grad_sd1", it) }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        RateNumberField(
            RateFieldArgs("الكتلة الثانية", inputs["grad_jan2"] ?: "", "/100"),
            modifier = Modifier.weight(1f)
        ) { saveRateInput(context, inputs, "grad_jan2", it) }
        RateNumberField(
            RateFieldArgs("انحرافها المعياري", inputs["grad_sd2"] ?: "", "+/-"),
            modifier = Modifier.weight(1f)
        ) { saveRateInput(context, inputs, "grad_sd2", it) }
    }
    Text(sy.medpro.watani.data.tr("الوطني — تحسين أيار (اختياري)"),
        fontWeight = FontWeight.Bold, fontSize = 15.sp, color = libAccentText()
    )
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        RateNumberField(
            RateFieldArgs("الكتلة الأولى — أيار", inputs["grad_may1"] ?: "", "/100"),
            modifier = Modifier.weight(1f)
        ) { saveRateInput(context, inputs, "grad_may1", it) }
        RateNumberField(
            RateFieldArgs("الكتلة الثانية — أيار", inputs["grad_may2"] ?: "", "/100"),
            modifier = Modifier.weight(1f)
        ) { saveRateInput(context, inputs, "grad_may2", it) }
    }
}

@Composable
private fun GraduationPresets(context: Context, inputs: SnapshotStateMap<String, String>) {
    fun preset(values: Map<String, String>) {
        values.forEach { (key, value) -> saveRateInput(context, inputs, key, value) }
    }
    Text(sy.medpro.watani.data.tr("سيناريوهات جاهزة للتجربة"), fontWeight = FontWeight.Bold, fontSize = 14.sp)
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedButton(onClick = {
            preset(
                mapOf(
                    "grad_five" to "84.8", "grad_prac" to "25",
                    "grad_jan1" to "80", "grad_jan2" to "90",
                    "grad_sd1" to "", "grad_sd2" to "",
                    "grad_may1" to "90", "grad_may2" to "90"
                )
            )
        }) { Text(sy.medpro.watani.data.tr("الافتراضي: كانون 85 ← أيار 90")) }
        OutlinedButton(onClick = {
            preset(
                mapOf(
                    "grad_five" to "84.8", "grad_prac" to "25",
                    "grad_jan1" to "80", "grad_sd1" to "2",
                    "grad_jan2" to "90", "grad_sd2" to "",
                    "grad_may1" to "", "grad_may2" to ""
                )
            )
        }) { Text(sy.medpro.watani.data.tr("انحراف +2 بالأولى")) }
        OutlinedButton(onClick = {
            preset(
                mapOf(
                    "grad_five" to "84.8", "grad_prac" to "25",
                    "grad_jan1" to "80", "grad_jan2" to "84",
                    "grad_sd1" to "", "grad_sd2" to "",
                    "grad_may1" to "94", "grad_may2" to "94"
                )
            )
        }) { Text(sy.medpro.watani.data.tr("قفزة أيار 94")) }
    }
}

@Composable
private fun GraduationResults(
    context: Context,
    inputs: SnapshotStateMap<String, String>,
    result: GraduationResult
) {
    RateHintCard(
        if (result.janPassed) {
            "وطني كانون ${fmtRate(result.natJan)} — ناجح، ومعدل التخرج يثبّت على نتيجة كانون."
        } else {
            "وطني كانون ${fmtRate(result.natJan)} — أقل من 60، فلا تخرج في كانون وينتقل التخرج لأيار."
        }
    )
    RateResultCard(
        "المعدل التفاضلي — كانون",
        fmtRate(result.diffJan),
        "السادسة ${fmtRate(result.sixthJan)}، والتخرج ${fmtRate(result.gradJan)}، " +
            "والوطني ${fmtRate(result.natJan)}."
    )
    if (result.natMay != null) {
        RateResultCard(
            "المعدل التفاضلي — بعد تحسين أيار",
            fmtRate(result.diffImprove),
            "وطني أيار ${fmtRate(result.natMay)}، والمكسب عن كانون " +
                "${fmtRate(result.gainImprove)} درجة. هذا المعدل يفتح لك الاختصاصات في تبويب الاختصاصات."
        )
        if (result.diffMayFirst != null && result.gradMayFirst != null) {
            RateResultCard(
                "لو انسحبت وتخرجت أول مرة في أيار",
                fmtRate(result.diffMayFirst),
                "التخرج عندها ${fmtRate(result.gradMayFirst)}، والفرق عن التحسين " +
                    "${fmtRate(result.diffGapWithdraw ?: 0.0)} درجة — مقابل ضمان التخرج المبكر في كانون."
            )
        }
    }
    RateHintCard(
        "قيمة كل علامة إضافية في الوطني: ترفع معدل التخرج ${fmtRate(result.perPointGrad)} " +
            "والمعدل التفاضلي ${fmtRate(result.perPointDiff)} قبل التثبيت."
    )
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(onClick = { copyGraduationReport(context, result) }) { Text(sy.medpro.watani.data.tr("نسخ التقرير")) }
        OutlinedButton(onClick = {
            listOf(
                "grad_five", "grad_prac", "grad_jan1", "grad_jan2",
                "grad_sd1", "grad_sd2", "grad_may1", "grad_may2"
            ).forEach { saveRateInput(context, inputs, it, "") }
        }) { Text(sy.medpro.watani.data.tr("إعادة الضبط")) }
    }
}

private fun copyGraduationReport(context: Context, result: GraduationResult) {
    val lines = mutableListOf(
        "حاسبة المعدل والمفاضلة — ميد برو",
        "وطني كانون: ${fmtRate(result.natJan)}",
        "معدل السنة السادسة: ${fmtRate(result.sixthJan)}",
        "معدل التخرج: ${fmtRate(result.gradJan)}",
        "المعدل التفاضلي في كانون: ${fmtRate(result.diffJan)}"
    )
    if (result.natMay != null) {
        lines += "وطني أيار: ${fmtRate(result.natMay)}"
        lines += "المعدل التفاضلي بعد التحسين: ${fmtRate(result.diffImprove)}"
    }
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("معدلي", lines.joinToString("\n")))
}
