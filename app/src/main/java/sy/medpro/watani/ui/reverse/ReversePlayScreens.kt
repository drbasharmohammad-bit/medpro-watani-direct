package sy.medpro.watani.ui.reverse

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.ReverseFeatureDto
import sy.medpro.watani.data.ReverseOptionDto
import sy.medpro.watani.data.ReverseRoundDto
import sy.medpro.watani.ui.theme.MaroonPrimary

// Wave 5 cluster 5 batch 5.2: the three reverse plays split out
// of ReverseTrainerScreen.kt (same package); the feature rows
// are child composables here and in ReversePlayParts.kt —
// verbatim moves; behaviour unchanged.

@Composable
internal fun BuildPlay(
    round: ReverseRoundDto,
    onFinished: (ReverseRoundDto, Int, Int) -> Unit,
    onExit: () -> Unit,
    onReplay: () -> Unit
) {
    val features = round.features.orEmpty()
    // Fixed shuffled order for this round (seeded by the round id).
    val displayOrder = remember(round.id) { seededShuffledIndices(round.id ?: "build", features.size) }
    var selected by remember(round.id) { mutableStateOf<Set<Int>>(emptySet()) }
    var result by remember(round.id) { mutableStateOf<BuildResult?>(null) }
    val finished = result != null

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        DiagnosisHeader(round, "اختر كل السمات المنتمية لهذا التشخيص، واترك سمات الشبيه.")
        displayOrder.forEach { index ->
            BuildFeatureRow(
                feature = features[index],
                isSelected = index in selected,
                finished = finished,
                onToggle = { selected = if (index in selected) selected - index else selected + index },
                onCheckedChange = { checked -> selected = if (checked) selected + index else selected - index }
            )
        }
        if (!finished) {
            Button(
                shape = MaterialTheme.shapes.medium,
                onClick = {
                    val scored = scoreBuild(round, selected)
                    result = scored
                    onFinished(round, scored.score, scored.maxScore)
                },
                modifier = Modifier.fillMaxWidth().height(50.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary)
            ) { Text(sy.medpro.watani.data.tr("إنهاء الجولة وعرض النتيجة"), fontWeight = FontWeight.Bold, fontSize = 16.sp) }
        } else {
            val scored = result!!
            if (scored.missedDiscriminating.isNotEmpty()) {
                BuildMissedCard(scored.missedDiscriminating)
            }
            ResultCard(scored.score, scored.maxScore, scored.rating, round)
            RoundEndButtons(onExit, onReplay)
        }
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
internal fun BuildFeatureRow(
    feature: ReverseFeatureDto,
    isSelected: Boolean,
    finished: Boolean,
    onToggle: () -> Unit,
    onCheckedChange: (Boolean) -> Unit
) {
    val bg = buildFeatureRowBackground(feature = feature, isSelected = isSelected, finished = finished)
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = bg),
        modifier = Modifier.fillMaxWidth().clickable(enabled = !finished) { onToggle() }
    ) {
        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
            Checkbox(checked = isSelected, onCheckedChange = if (finished) null else onCheckedChange)
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(feature.text ?: "", fontSize = 15.sp, fontWeight = FontWeight.Medium)
                if (finished) {
                    BuildFeatureStatus(feature = feature, isSelected = isSelected)
                }
            }
        }
    }
}

// The row's background decision of BuildFeatureRow, extracted
// verbatim so the row itself stays under the complexity
// threshold: finished rows are tinted by belonging/intruder
// and selection, live rows only by selection.
@Composable
internal fun buildFeatureRowBackground(
    feature: ReverseFeatureDto,
    isSelected: Boolean,
    finished: Boolean
): androidx.compose.ui.graphics.Color = when {
    finished && feature.isBelonging() && isSelected -> MaterialTheme.colorScheme.primaryContainer
    finished && feature.isIntruder() && isSelected -> MaterialTheme.colorScheme.errorContainer
    finished && feature.isBelonging() && !isSelected -> MaterialTheme.colorScheme.tertiaryContainer
    isSelected -> MaterialTheme.colorScheme.secondaryContainer
    else -> MaterialTheme.colorScheme.surface
}

@Composable
internal fun IntruderPlay(
    round: ReverseRoundDto,
    onFinished: (ReverseRoundDto, Int, Int) -> Unit,
    onExit: () -> Unit,
    onReplay: () -> Unit
) {
    val features = round.features.orEmpty()
    val displayOrder = remember(round.id) { seededShuffledIndices((round.id ?: "intruder") + ":intruder", features.size) }
    var picked by remember(round.id) { mutableStateOf<Int?>(null) }
    var finished by remember(round.id) { mutableStateOf(false) }
    var score by remember(round.id) { mutableIntStateOf(0) }
    val correctIndex = remember(round.id) { intruderIndex(round) }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        DiagnosisHeader(round, "أربع سمات تنتمي لهذا التشخيص وواحدة دخيلة من الشبيه — حدّد الدخيلة.")
        displayOrder.forEach { index ->
            IntruderFeatureRow(
                feature = features[index],
                isPicked = picked == index,
                finished = finished,
                isCorrectIndex = index == correctIndex,
                onPick = { picked = index }
            )
        }
        if (!finished) {
            Button(
                shape = MaterialTheme.shapes.medium,
                onClick = {
                    picked?.let { pickedIndex ->
                        score = scoreIntruder(round, pickedIndex)
                        finished = true
                        onFinished(round, score, intruderMaxScore())
                    }
                },
                enabled = picked != null,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary)
            ) { Text(sy.medpro.watani.data.tr("تأكيد الاختيار"), fontWeight = FontWeight.Bold, fontSize = 16.sp) }
        } else {
            ResultCard(score, intruderMaxScore(), if (score > 0) "أصبت الدخيل 🎯" else "فاتك الدخيل — راجع الشروح", round)
            RoundEndButtons(onExit, onReplay)
        }
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
internal fun IntruderFeatureRow(
    feature: ReverseFeatureDto,
    isPicked: Boolean,
    finished: Boolean,
    isCorrectIndex: Boolean,
    onPick: () -> Unit
) {
    val bg = when {
        finished && isCorrectIndex -> MaterialTheme.colorScheme.primaryContainer
        finished && isPicked && !isCorrectIndex -> MaterialTheme.colorScheme.errorContainer
        isPicked -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.surface
    }
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = bg),
        modifier = Modifier.fillMaxWidth().clickable(enabled = !finished) { onPick() }
    ) {
        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
            RadioButton(selected = isPicked, onClick = { if (!finished) onPick() })
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(feature.text ?: "", fontSize = 15.sp, fontWeight = FontWeight.Medium)
                if (finished) {
                    IntruderFeatureStatus(feature = feature, isCorrectIndex = isCorrectIndex)
                }
            }
        }
    }
}

@Composable
internal fun CompletePlay(
    round: ReverseRoundDto,
    onFinished: (ReverseRoundDto, Int, Int) -> Unit,
    onExit: () -> Unit,
    onReplay: () -> Unit
) {
    val options = round.options.orEmpty()
    val displayOrder = remember(round.id) { seededShuffledIndices((round.id ?: "complete") + ":complete", options.size) }
    var picked by remember(round.id) { mutableStateOf<Int?>(null) }
    var finished by remember(round.id) { mutableStateOf(false) }
    var score by remember(round.id) { mutableIntStateOf(0) }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        DiagnosisHeader(round, "الصورة أدناه شبه مكتملة — اختر السمة الحاسمة الناقصة.")
        CompletePresentedCard(round = round, finished = finished)
        displayOrder.forEach { index ->
            CompleteOptionRow(
                option = options[index],
                isPicked = picked == index,
                finished = finished,
                onPick = { picked = index }
            )
        }
        if (!finished) {
            Button(
                shape = MaterialTheme.shapes.medium,
                onClick = {
                    picked?.let { pickedIndex ->
                        score = scoreComplete(round, pickedIndex)
                        finished = true
                        onFinished(round, score, completeMaxScore())
                    }
                },
                enabled = picked != null,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary)
            ) { Text(sy.medpro.watani.data.tr("تأكيد الاختيار"), fontWeight = FontWeight.Bold, fontSize = 16.sp) }
        } else {
            val rating = when (score) {
                COMPLETE_KEY_POINTS -> "أمسكت السمة الحاسمة 🎯"
                COMPLETE_TRUE_WEAK_POINTS -> "صحيحة طبيًا لكنها ليست الحاسمة"
                else -> "هذه سمة الشبيه — راجع قاعدة التمييز"
            }
            ResultCard(score, completeMaxScore(), rating, round)
            RoundEndButtons(onExit, onReplay)
        }
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
internal fun CompleteOptionRow(
    option: ReverseOptionDto,
    isPicked: Boolean,
    finished: Boolean,
    onPick: () -> Unit
) {
    val bg = when {
        finished && option.verdict == ReverseVerdicts.KEY -> MaterialTheme.colorScheme.primaryContainer
        finished && isPicked && option.verdict != ReverseVerdicts.KEY -> MaterialTheme.colorScheme.errorContainer
        isPicked -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.surface
    }
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = bg),
        modifier = Modifier.fillMaxWidth().clickable(enabled = !finished) { onPick() }
    ) {
        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
            RadioButton(selected = isPicked, onClick = { if (!finished) onPick() })
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(option.text ?: "", fontSize = 15.sp, fontWeight = FontWeight.Medium)
                if (finished) {
                    CompleteOptionStatus(option = option)
                }
            }
        }
    }
}
