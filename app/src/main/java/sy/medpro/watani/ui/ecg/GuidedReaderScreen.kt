package sy.medpro.watani.ui.ecg

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.isWideWindow
import sy.medpro.watani.data.EcgStripDto
import sy.medpro.watani.ui.theme.brandInk

private const val DEFAULT_HEART_RATE_BPM = 75
private const val RATE_OPTION_STEP_UP_BPM = 15
private const val RATE_OPTION_STEP_DOWN_BPM = 12
private const val RATE_OPTION_MIN_BPM = 35
private const val PICK_OPTION_COUNT = 3
internal const val LAST_STEP_INDEX = 4
internal const val MEASUREMENT_STEP_INDEX = 3
private const val STRIP_COLUMN_WEIGHT = 1.25f

/**
 * The guided reader (build 1.2.4): the student reads one real strip
 * through the five-step method. The first three steps are picks
 * (rate / rhythm / axis) checked against the strip's guided values;
 * the intervals step puts the calipers in his hands; the last step
 * reveals the documented findings and conclusion. Values are revealed
 * progressively — nothing about the diagnosis is visible up front.
 */
@Composable
fun GuidedReaderScreen(
    strip: EcgStripDto,
    store: EcgProgressStore,
    onBack: () -> Unit
) {
    val guided = strip.guided
    // 1.2.75 universal resume: the five-step read resumes at the
    // step the student reached; a finished read starts over.
    val ui = remember(strip.id) {
        GuidedReaderState().also { state ->
            val stripId = strip.id
            val saved = stripId?.let { store.guidedStep(it) } ?: 0
            state.step = if (stripId != null && store.isGuidedDone(stripId)) {
                0
            } else {
                saved.coerceIn(0, LAST_STEP_INDEX)
            }
        }
    }

    // Every step advance is saved; the finish (see
    // GuidedStepCard: markGuidedDone + finished = true) clears
    // the saved step with it.
    LaunchedEffect(ui.step, ui.finished) {
        val stripId = strip.id
        if (stripId != null) {
            if (ui.finished) {
                store.clearGuidedStep(stripId)
            } else {
                store.recordGuidedStep(stripId, ui.step)
            }
        }
    }

    val options = rememberGuidedStepOptions(strip)

    EcgSubScaffold(title = sy.medpro.watani.data.tr("القارئ الموجَّه"), onBack = onBack) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Tablet pass (1.2.5): at >=840 dp window width the
            // strips and the step panel sit side by side; narrower
            // windows keep the stacked phone order.
            if (isWideWindow()) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Column(
                        modifier = Modifier.weight(STRIP_COLUMN_WEIGHT),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        GuidedStripsBlock(strip)
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        GuidedPanel(ui, strip, options, store)
                    }
                }
            } else {
                GuidedStripsBlock(strip)
                GuidedPanel(ui, strip, options, store)
            }
        }
    }
}

/** Options for the pick steps, built once per strip: the
 * heart rate and its neighbours, the correct rhythm among
 * distractors, and the correct axis among distractors. */
@Composable
private fun rememberGuidedStepOptions(strip: EcgStripDto): GuidedStepOptions {
    val guided = strip.guided
    return remember(strip.id) {
        val hr = strip.hr ?: DEFAULT_HEART_RATE_BPM
        val rateOptions = listOf(
            hr,
            hr + RATE_OPTION_STEP_UP_BPM,
            (hr - RATE_OPTION_STEP_DOWN_BPM).coerceAtLeast(RATE_OPTION_MIN_BPM)
        ).distinct().map { it.toString() }.shuffled()
        val correctRhythm = guided?.rhythmAr ?: "نظم جيبي منتظم"
        val rhythmOptions = (listOf(correctRhythm) + listOf("نظم جيبي منتظم", "رجفان أذيني", "تسرّع جيبي", "حصار أذيني بطيني كامل")
            .filter { it != correctRhythm }).distinct().take(PICK_OPTION_COUNT).shuffled()
        val correctAxis = guided?.axisAr ?: "محور طبيعي"
        val axisOptions = (listOf(correctAxis) + listOf("محور طبيعي", "انحراف محور أيسر", "انحراف محور أيمن", "محور متطرّف")
            .filter { it != correctAxis }).distinct().take(PICK_OPTION_COUNT).shuffled()
        GuidedStepOptions(rateOptions, rhythmOptions, axisOptions)
    }
}

/** The guided reader's snapshot state (batch 5.7 extraction: the
 * screen's remembered step/pick/reveal state, grouped so the panel
 * children stay within the parameter budget; initial values and
 * mutation sites are the screen's own, verbatim). */
internal class GuidedReaderState {
    var step by mutableIntStateOf(0)
    var picked by mutableStateOf<String?>(null)
    var revealed by mutableStateOf(false)
    var correctPicks by mutableIntStateOf(0)
    var finished by mutableStateOf(false)
    var caliperText by mutableStateOf<String?>(null)
}

/** The three pick-step option lists (batch 5.7 holder). */
private class GuidedStepOptions(
    val rate: List<String>,
    val rhythm: List<String>,
    val axis: List<String>
)

private fun guidedOptionsForStep(s: Int, options: GuidedStepOptions): List<String> = when (s) {
    0 -> options.rate
    1 -> options.rhythm
    2 -> options.axis
    else -> emptyList()
}

private val GUIDED_STEP_TITLES = listOf("المعدّل", "النظم", "المحور", "الموجات والفواصل", "ST/T والخلاصة")

/** The strips column (batch 5.7 extraction of [GuidedReaderScreen]'s
 * strips block, verbatim). */
@Composable
private fun GuidedStripsBlock(strip: EcgStripDto) {
    // Age/sex only — the pattern category («الإقفار والاحتشاء»)
    // would hint the conclusion before the guided steps.
    Text(
        listOfNotNull(
            strip.age?.let { "العمر $it" },
            strip.sex
        ).joinToString(" • "),
        fontSize = 12.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    EcgTwelveLeadView(strip = strip, modifier = Modifier.fillMaxWidth())
    Text(sy.medpro.watani.data.tr("عرض الاتجاهات الاثني عشر — كبّر شريط النظم بالأسفل وقِس بالفرجار بالخطوة الرابعة."),
        fontSize = 11.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    EcgRhythmView(
        strip = strip,
        lead = strip.rhythmLead(),
        modifier = Modifier.fillMaxWidth().height(110.dp)
    )
}

/** The step panel: the finished card or the working step card
 * (batch 5.7 extraction of [GuidedReaderScreen]'s panel block). */
@Composable
private fun GuidedPanel(
    ui: GuidedReaderState,
    strip: EcgStripDto,
    options: GuidedStepOptions,
    store: EcgProgressStore
) {
    if (ui.finished) {
        GuidedFinishedCard(strip.guided, ui.correctPicks)
    } else {
        GuidedStepCard(ui, strip, options, store)
    }
}

@Composable
private fun GuidedFinishedCard(guided: sy.medpro.watani.data.EcgGuidedDto?, correctPicks: Int) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(sy.medpro.watani.data.tr("أنهيت قراءة هذا الشريط"), fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text(sy.medpro.watani.data.tr("إجابات صحيحة من أول محاولة: $correctPicks/3"), fontSize = 13.sp)
            guided?.conclusionAr?.let {
                Spacer(Modifier.height(8.dp))
                Text(sy.medpro.watani.data.tr("الخلاصة: $it"), fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
            val findings = guided?.findingsAr ?: emptyList()
            findings.forEach { finding ->
                Text(sy.medpro.watani.data.tr("• $finding"), fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun GuidedStepCard(
    ui: GuidedReaderState,
    strip: EcgStripDto,
    options: GuidedStepOptions,
    store: EcgProgressStore
) {
    val guided = strip.guided
    val step = ui.step
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(sy.medpro.watani.data.tr("الخطوة ${step + 1} من 5: ${GUIDED_STEP_TITLES[step]}"),
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = brandInk()
            )
            Spacer(Modifier.height(8.dp))
            GuidedStepPrompt(ui, strip)
            GuidedPickOptions(ui, strip, options)
            GuidedRevealSections(ui, strip)
            if (ui.revealed) {
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = {
                        if (step >= LAST_STEP_INDEX) {
                            strip.id?.let { store.markGuidedDone(it) }
                            ui.finished = true
                        } else {
                            ui.step++
                            ui.picked = null
                            ui.revealed = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(sy.medpro.watani.data.tr(if (step >= LAST_STEP_INDEX) "إنهاء القراءة" else "الخطوة التالية"))
                }
            }
        }
    }
}

/** The current step's prompt (and the measurement step's calipers)
 * (batch 5.7 extraction, verbatim). */
@Composable
private fun GuidedStepPrompt(ui: GuidedReaderState, strip: EcgStripDto) {
    when (ui.step) {
        0 -> Text(sy.medpro.watani.data.tr("ما معدّل القلب التقريبي بهذا الشريط؟ (استخدم طريقة 300 أو الفرجار)"), fontSize = 14.sp)
        1 -> Text(sy.medpro.watani.data.tr("ما النظم؟ ابحث عن موجات P وانتظام فواصل RR."), fontSize = 14.sp)
        2 -> Text(sy.medpro.watani.data.tr("ما اتجاه المحور؟ ابدأ بالاتجاهين I وaVF."), fontSize = 14.sp)
        MEASUREMENT_STEP_INDEX -> {
            Text(sy.medpro.watani.data.tr("قِس الفواصل بالفرجار: ضع العلامتين على قمّتي QRS متتاليتين ثم على بداية P وبداية QRS."), fontSize = 14.sp)
            Spacer(Modifier.height(10.dp))
            EcgCalipersView(
                strip = strip,
                modifier = Modifier.fillMaxWidth().height(120.dp),
                onMeasurement = { ms, hr ->
                    ui.caliperText = "المسافة بين العلامتين: ${ms.toInt()}ms" +
                        if (hr > 0) " — لو كانتا نبضتين متتاليتين فالمعدّل ≈ ${hr.toInt()}/دقيقة" else ""
                }
            )
            ui.caliperText?.let {
                Spacer(Modifier.height(6.dp))
                Text(it, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
        }
        else -> Text(sy.medpro.watani.data.tr("راجع ST وT اتجاهًا اتجاهًا، ثم اكشف الموجودات الموثّقة والخلاصة."), fontSize = 14.sp)
    }
}

/** The current step's pick options and, once revealed, the
 * documented answer line (batch 5.7 extraction, verbatim). */
@Composable
private fun GuidedPickOptions(
    ui: GuidedReaderState,
    strip: EcgStripDto,
    options: GuidedStepOptions
) {
    val step = ui.step
    val stepOptions = guidedOptionsForStep(step, options)
    if (stepOptions.isNotEmpty()) {
        Spacer(Modifier.height(10.dp))
        stepOptions.forEach { option ->
            val isPicked = ui.picked == option
            val isCorrect = option == guidedCorrectForStep(step, strip)
            GuidedPickOptionCard(ui, option, isPicked, isCorrect)
        }
        GuidedRevealedAnswerLine(ui, step, strip)
    }
}

/** The measurement/last steps' reveal sections (batch 5.7
 * extraction, verbatim). */
@Composable
private fun GuidedRevealSections(ui: GuidedReaderState, strip: EcgStripDto) {
    val guided = strip.guided
    GuidedMeasurementReveal(ui, guided)
    GuidedConclusionReveal(ui, guided)
}
