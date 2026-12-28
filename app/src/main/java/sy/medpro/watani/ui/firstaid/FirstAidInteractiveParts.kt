package sy.medpro.watani.ui.firstaid

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.FirstAidBranchingOptionDto
import sy.medpro.watani.data.FirstAidBranchingStepDto
import sy.medpro.watani.ui.theme.NotoSansArabicFontFamily

/** Batch 5.6 extraction from FirstAidInteractivePlayer.kt: the
 * branching-step body and the ordering lists, verbatim. */

@Composable
internal fun FaBranchingOption(
    option: FirstAidBranchingOptionDto,
    isPicked: Boolean,
    onClick: () -> Unit
) {
    val border = when {
        isPicked && option.correct == true -> faGreenText()
        isPicked -> faRedText()
        else -> faLine()
    }
    val bg = when {
        isPicked && option.correct == true -> faGreenTint()
        isPicked -> faRedTint()
        else -> faNeutralOptionBg()
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(15.dp))
            .background(bg)
            .border(1.5.dp, border, RoundedCornerShape(15.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            option.text.orEmpty(),
            fontFamily = NotoSansArabicFontFamily,
            fontSize = 13.3.sp, lineHeight = 22.sp, color = faInk()
        )
        if (isPicked && !option.feedback.isNullOrBlank()) {
            Text(
                option.feedback,
                fontFamily = NotoSansArabicFontFamily,
                fontSize = 12.3.sp, lineHeight = 21.sp,
                color = if (option.correct == true) faGreenText() else faRedText()
            )
        }
    }
}

/** The current branching step plus its position (bundle). */
internal data class FaBranchingStepUi(
    val step: FirstAidBranchingStepDto,
    val stepIndex: Int,
    val stepsCount: Int
)

@Composable
internal fun FaBranchingStep(
    ui: FaBranchingStepUi,
    picked: Int?,
    onPick: (Int) -> Unit,
    onAdvance: () -> Unit
) {
    val step = ui.step
    val stepIndex = ui.stepIndex
    val stepsCount = ui.stepsCount
    Text(sy.medpro.watani.data.tr("الخطوة ${step.step ?: stepIndex + 1} من $stepsCount"),
        fontFamily = NotoSansArabicFontFamily, fontWeight = FontWeight.Bold,
        fontSize = 11.5.sp, color = faGoldText()
    )
    Text(
        step.prompt.orEmpty(),
        fontFamily = NotoSansArabicFontFamily,
        fontSize = 14.sp, lineHeight = 25.sp, color = faInk()
    )
    val options = step.options.orEmpty().filter { !it.text.isNullOrBlank() }
    options.forEachIndexed { i, option ->
        FaBranchingOption(option, isPicked = picked == i) {
            if (picked == null || options[picked!!].correct != true) onPick(i)
        }
    }
    val pickedOption = picked?.let { options.getOrNull(it) }
    if (pickedOption?.correct == true) {
        if (!step.feedbackCorrect.isNullOrBlank()) {
            Text(
                step.feedbackCorrect,
                fontFamily = NotoSansArabicFontFamily,
                fontSize = 12.3.sp, lineHeight = 21.sp, color = faGreenText()
            )
        }
        FaPrimaryButton(
            text = if (stepIndex < stepsCount - 1) "الخطوة التالية" else "إنهاء الحالة",
            onClick = onAdvance
        )
    }
}

@Composable
internal fun FaOrderingChosen(chosen: List<String>, onRemove: (String) -> Unit) {
    Text(sy.medpro.watani.data.tr("ترتيبك الحالي (انقر خطوة لإزالتها):"),
        fontFamily = NotoSansArabicFontFamily, fontWeight = FontWeight.Bold,
        fontSize = 12.sp, color = faAccentText()
    )
    chosen.forEachIndexed { i, stepText ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(faChipCodeBg())
                .clickable { onRemove(stepText) }
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Text(sy.medpro.watani.data.tr("${i + 1}."), fontFamily = NotoSansArabicFontFamily,
                fontWeight = FontWeight.Bold, fontSize = 13.sp, color = faAccentText()
            )
            Text(sy.medpro.watani.data.tr(stepText), fontFamily = NotoSansArabicFontFamily,
                fontSize = 13.sp, lineHeight = 21.sp, color = faInk()
            )
        }
    }
}

@Composable
internal fun FaOrderingRemaining(remaining: List<String>, onChoose: (String) -> Unit) {
    Text(sy.medpro.watani.data.tr("اختر الخطوة التالية:"),
        fontFamily = NotoSansArabicFontFamily, fontWeight = FontWeight.Bold,
        fontSize = 12.sp, color = faAccentText()
    )
    remaining.forEach { stepText ->
        Box2StepOption(stepText) { onChoose(stepText) }
    }
}

@Composable
internal fun FaOrderingVerdict(verdict: Boolean?, canCheck: Boolean, onCheck: () -> Unit) {
    if (canCheck) {
        FaPrimaryButton(
            text = "تحقق من الترتيب",
            onClick = onCheck
        )
    }
    when (verdict) {
        true -> Text(sy.medpro.watani.data.tr("ترتيب صحيح — أحسنت."),
            fontFamily = NotoSansArabicFontFamily, fontWeight = FontWeight.Bold,
            fontSize = 13.sp, color = faGreenText()
        )
        false -> Text(sy.medpro.watani.data.tr("الترتيب غير صحيح — راجع الخطوات وحاول مجددًا."),
            fontFamily = NotoSansArabicFontFamily, fontWeight = FontWeight.Bold,
            fontSize = 13.sp, color = faRedText()
        )
        null -> Unit
    }
}
