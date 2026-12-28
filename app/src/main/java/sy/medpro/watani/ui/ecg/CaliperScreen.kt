package sy.medpro.watani.ui.ecg

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.EcgEnvelope
import sy.medpro.watani.ui.isWideWindow
import sy.medpro.watani.ui.theme.brandInk

private const val QTC_PROLONGED_THRESHOLD_MS = 470
private const val QTC_SHORT_THRESHOLD_MS = 350
private const val STRIP_PICKER_MAX = 6
private const val STRIP_COLUMN_WEIGHT = 1.3f

/**
 * Measurement bench (build 1.2.4): draggable calipers over a rhythm
 * strip with live Δt / implied-rate readout, plus a Bazett QTc helper.
 * All math is EcgMath (unit-tested); this screen is presentation only.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CaliperScreen(envelope: EcgEnvelope, onBack: () -> Unit) {
    val strips = envelope.strips ?: emptyList()
    val patternsById = remember(envelope) { (envelope.patterns ?: emptyList()).associateBy { it.id } }
    var selectedStripId by remember { mutableStateOf(strips.firstOrNull()?.id) }
    val strip = strips.firstOrNull { it.id == selectedStripId } ?: strips.firstOrNull()

    var readout by remember { mutableStateOf("") }
    var qtText by remember { mutableStateOf("") }
    var rrText by remember { mutableStateOf("") }
    val qt = qtText.toDoubleOrNull()
    val rr = rrText.toDoubleOrNull()
    val qtc = if (qt != null && rr != null) EcgMath.qtcBazettMs(qt, rr) else null

    EcgSubScaffold(title = sy.medpro.watani.data.tr("الفرجار والقياس"), onBack = onBack) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (strip == null) {
                Text(sy.medpro.watani.data.tr("لا شرائط متاحة للقياس بعد."), fontSize = 14.sp)
                return@Column
            }
            CaliperStripPicker(
                strips = strips,
                patternsById = patternsById,
                onSelect = { selectedStripId = it }
            )
            // Tablet pass (1.2.5): at ≥840 dp window width the strip and
            // the QTc bench sit side by side; narrower windows keep the
            // stacked phone order. Width-keyed, never orientation-keyed.
            if (isWideWindow()) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Column(
                        modifier = Modifier.weight(STRIP_COLUMN_WEIGHT),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CaliperStripBlock(strip = strip, readout = readout, onReadout = { readout = it })
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        CaliperQtcCard(
                            qtText = qtText,
                            rrText = rrText,
                            onQtChange = { qtText = it },
                            onRrChange = { rrText = it },
                            qtc = qtc
                        )
                    }
                }
            } else {
                CaliperStripBlock(strip = strip, readout = readout, onReadout = { readout = it })
                CaliperQtcCard(
                    qtText = qtText,
                    rrText = rrText,
                    onQtChange = { qtText = it },
                    onRrChange = { rrText = it },
                    qtc = qtc
                )
            }
        }
    }
}

/** The strip picker chips (batch 5.7 extraction of [CaliperScreen]'s
 * picker block, verbatim). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CaliperStripPicker(
    strips: List<sy.medpro.watani.data.EcgStripDto>,
    patternsById: Map<String?, sy.medpro.watani.data.EcgPatternDto>,
    onSelect: (String?) -> Unit
) {
    // Strip picker: a wrapping FlowRow at natural chip width.
    // The previous plain Row squeezed every chip into the
    // remaining row width on narrow screens — the labels were
    // measured a few dp wide and stacked glyph-over-glyph in a
    // tall narrow box (doctor's device screenshot, 1.2.4).
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        strips.take(STRIP_PICKER_MAX).forEach { candidate ->
            SuggestionChip(
                onClick = { onSelect(candidate.id) },
                label = {
                    Text(
                        patternsById[candidate.patternId]?.ar ?: (candidate.id ?: "شريط"),
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            )
        }
    }
}

/** The caliper strip + readout block (batch 5.7 extraction of
 * [CaliperScreen]'s strip block, verbatim). */
@Composable
private fun CaliperStripBlock(
    strip: sy.medpro.watani.data.EcgStripDto,
    readout: String,
    onReadout: (String) -> Unit
) {
    EcgCalipersView(
        strip = strip,
        modifier = Modifier.fillMaxWidth().height(150.dp),
        onMeasurement = { ms, hr ->
            onReadout(
                "Δt بين الفرجارين: ${ms.toInt()} مللي ثانية" +
                    if (hr > 0) "\nلو وُضعا على نبضتين متتاليتين: المعدّل ≈ ${hr.toInt()}/دقيقة" else ""
            )
        }
    )
    if (readout.isNotBlank()) {
        Text(readout, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = brandInk())
    }
    Text(sy.medpro.watani.data.tr("تلميح: الفرجار يلتصق بأقرب قمّة عند إفلاته. جرّب قياس PR (من بداية P إلى بداية QRS) وQT (من بداية QRS إلى نهاية T)."),
        fontSize = 12.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

/** The Bazett QTc calculator card (batch 5.7 extraction of
 * [CaliperScreen]'s QTc block, verbatim). */
@Composable
private fun CaliperQtcCard(
    qtText: String,
    rrText: String,
    onQtChange: (String) -> Unit,
    onRrChange: (String) -> Unit,
    qtc: Double?
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(sy.medpro.watani.data.tr("حاسبة QTc (بازيت)"), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = qtText,
                    onValueChange = { onQtChange(it.filter { ch -> ch.isDigit() || ch == '.' }) },
                    label = { Text(sy.medpro.watani.data.tr("QT (ms)")) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f),
                    singleLine = true
                )
                OutlinedTextField(
                    value = rrText,
                    onValueChange = { onRrChange(it.filter { ch -> ch.isDigit() || ch == '.' }) },
                    label = { Text(sy.medpro.watani.data.tr("RR (ms)")) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f),
                    singleLine = true
                )
            }
            if (qtc != null && qtc > 0) {
                Spacer(Modifier.height(10.dp))
                Text(sy.medpro.watani.data.tr("QTc ≈ ${qtc.toInt()}ms" + when {
                        qtc > QTC_PROLONGED_THRESHOLD_MS -> " — مطوَّل، راجع الأسباب (شوارد/أدوية/خلقي)."
                        qtc < QTC_SHORT_THRESHOLD_MS -> " — قصير، راجع الشوارد والسياق."
                        else -> " — ضمن الحدود المعتادة."
                    }),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}
