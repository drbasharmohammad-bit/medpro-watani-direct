package sy.medpro.watani.ui.ratecalc

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.library.libAccentText

/** قسم «العلامة المطلوبة» من حاسبة المعدل والمفاضلة (1.2.99). */
@Composable
internal fun RequiredMarkTab(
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
        if (RateCalcLogic.inRange(fiveValue) && RateCalcLogic.inRange(desired)) {
            RequiredResult(fiveValue ?: 0.0, desired ?: 0.0)
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun RequiredResult(fiveValue: Double, desired: Double) {
    val required = RateCalcLogic.requiredNationalMark(fiveValue, desired)
    when {
        required > RateCalcLogic.MAX_MARK -> RateResultCard(
            "علامة الوطني المطلوبة",
            fmtRate(required),
            "هذا المعدل غير ممكن حتى بعلامة وطني كاملة؛ أعلى معدل تفاضل ممكن لك هو " +
                fmtRate(
                    RateCalcLogic.differentialAverage(fiveValue, RateCalcLogic.MAX_MARK)
                ) + "."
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

/** معدل التفاضل من المدخلات المحفوظة إن اكتملت. */
internal fun differentialOf(inputs: Map<String, String>, five: Double?): Double? {
    val national = RateCalcLogic.parseMark(inputs["national_mark"] ?: "")
    val fiveValue = five ?: RateCalcLogic.parseMark(inputs["five_avg"] ?: "")
    val valid = RateCalcLogic.inRange(national) && RateCalcLogic.inRange(fiveValue)
    return if (valid) {
        RateCalcLogic.differentialAverage(fiveValue ?: 0.0, national ?: 0.0)
    } else {
        null
    }
}

