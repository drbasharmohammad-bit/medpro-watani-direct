@file:Suppress("LongParameterList", "TooManyFunctions", "LoopWithTooManyJumpStatements") // 1.2.85 new-feature UI/logic bundles; reviewed against detekt report.

package sy.medpro.watani.ui.ecg

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.EcgStripDto
import sy.medpro.watani.ui.theme.GoldAccentDark
import sy.medpro.watani.ui.theme.MaroonDark
import sy.medpro.watani.ui.theme.MaroonLight
import sy.medpro.watani.ui.theme.MaroonPrimary
import kotlin.math.ceil
import kotlin.math.floor

private const val GRID_MAJOR_EVERY_MM = 5
private const val BASE_PX_PER_MM = 4.2f
private const val MAX_ZOOM = 4f
private const val DEFAULT_STRIP_SECONDS = 10.0
private const val RHYTHM_STRIP_SECONDS = 10
private const val LEAD_WINDOW_SECONDS = 2.5
private const val MARKER_INITIAL_FRACTION = 0.25f
private const val MARKER_B_OFFSET_SECONDS = 0.8f
private const val GRID_MINOR_STROKE_PX = 0.7f
private const val GRID_MAJOR_STROKE_PX = 1.2f
private const val CALIPER_HANDLE_Y_PX = 10f

/**
 * Vector ECG rendering for the mini-course (build 1.2.4). Everything
 * is drawn on a Compose Canvas from the strip's numeric samples — no
 * images anywhere. Standard printout geometry: 25 mm/s horizontally,
 * 10 mm/mV vertically, minor grid every 1 mm and major every 5 mm in
 * the app's rose/maroon palette (never yellow).
 */
// D1 (Wave-5 cluster 4, coordinator ruling): the grid pair below
// IS this file's paper palette — each literal sits inside
// `val <Name> = Color(0x…)`, where the property name already names
// the value (the SeasonalCream pattern in Color.kt).
@Suppress("MagicNumber")
private val GridMinor = Color(0xFFF3DCDF)
@Suppress("MagicNumber")
private val GridMajor = Color(0xFFE0ACB2)
private val TraceColor = MaroonDark
private val CaliperA = MaroonPrimary
private val CaliperB = MaroonLight

/** Draws the paper grid for the visible viewport. */
private fun DrawScope.drawEcgGrid(pxPerMm: Float, offsetX: Float) {
    val firstMm = floor(-offsetX / pxPerMm).toInt()
    val lastMm = ceil((size.width - offsetX) / pxPerMm).toInt()
    for (mm in firstMm..lastMm) {
        val x = offsetX + mm * pxPerMm
        val major = mm % GRID_MAJOR_EVERY_MM == 0
        drawLine(
            color = if (major) GridMajor else GridMinor,
            start = Offset(x, 0f),
            end = Offset(x, size.height),
            strokeWidth = if (major) GRID_MAJOR_STROKE_PX else GRID_MINOR_STROKE_PX
        )
    }
    val centerY = size.height / 2f
    var mm = 0
    while (mm * pxPerMm <= size.height / 2f) {
        val major = mm % GRID_MAJOR_EVERY_MM == 0
        val color = if (major) GridMajor else GridMinor
        val w = if (major) GRID_MAJOR_STROKE_PX else GRID_MINOR_STROKE_PX
        drawLine(color, Offset(0f, centerY - mm * pxPerMm), Offset(size.width, centerY - mm * pxPerMm), w)
        if (mm > 0) {
            drawLine(color, Offset(0f, centerY + mm * pxPerMm), Offset(size.width, centerY + mm * pxPerMm), w)
        }
        mm++
    }
}

/** Draws [samples] starting at [startSample] for [count] samples. */
/** Geometry of one trace draw (bundled: the flat list hit the
 * parameter-list threshold and every call site builds all six). */
private data class EcgTraceSpec(
    val samples: List<Int>,
    val startSample: Int,
    val count: Int,
    val pxPerMm: Float,
    val offsetX: Float,
    val fs: Int
)

private fun DrawScope.drawEcgTrace(spec: EcgTraceSpec) {
    val samples = spec.samples
    val startSample = spec.startSample
    val count = spec.count
    val pxPerMm = spec.pxPerMm
    val offsetX = spec.offsetX
    val fs = spec.fs
    if (samples.isEmpty() || count <= 0) return
    val stepPx = (pxPerMm * EcgMath.mmPerSample(fs)).toFloat()
    val centerY = size.height / 2f
    val path = Path()
    var started = false
    val end = minOf(startSample + count, samples.size)
    for (i in startSample until end) {
        val x = offsetX + (i - startSample) * stepPx
        if (x < -stepPx || x > size.width + stepPx) {
            started = false
            continue
        }
        val y = centerY - (EcgMath.mmForMicrovolts(samples[i]) * pxPerMm).toFloat()
        if (!started) {
            path.moveTo(x, y)
            started = true
        } else {
            path.lineTo(x, y)
        }
    }
    drawPath(path = path, color = TraceColor, style = Stroke(width = 1.8f))
}

/**
 * One lead of a strip on standard grid, with pinch-zoom and horizontal
 * pan. [seconds] of samples are shown from the start of the recording.
 */
/** Display spec of one strip view (bundled for the same reason). */
data class EcgStripSpec(
    val samples: List<Int>,
    val fs: Int,
    val label: String?,
    val seconds: Double = DEFAULT_STRIP_SECONDS,
    val interactive: Boolean = true,
    /** Sample indices to mark with a gold rule + dot (post-answer
     * R-peak markers of the PTB-XL trainer); empty = plain strip. */
    val markers: List<Int> = emptyList()
)

@Composable
fun EcgStripView(
    spec: EcgStripSpec,
    modifier: Modifier = Modifier
) {
    val samples = spec.samples
    val fs = spec.fs
    val label = spec.label
    val seconds = spec.seconds
    val interactive = spec.interactive
    var zoom by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    val basePxPerMm = BASE_PX_PER_MM
    val totalSamples = minOf(samples.size, (seconds * fs).toInt())

    Box(modifier = modifier.background(sy.medpro.watani.ui.theme.EcgPaper)) {
        Canvas(
            modifier = Modifier
                .matchParentSize()
                .then(
                    if (interactive) {
                        Modifier.pointerInput(samples, fs) {
                            detectTransformGestures { _, pan, gestureZoom, _ ->
                                zoom = (zoom * gestureZoom).coerceIn(1f, MAX_ZOOM)
                                val pxPerMm = basePxPerMm * zoom
                                val stepPx = (pxPerMm * EcgMath.mmPerSample(fs)).toFloat()
                                val contentWidth = totalSamples * stepPx
                                val minOffset = minOf(0f, size.width - contentWidth)
                                offsetX = (offsetX + pan.x).coerceIn(minOffset, 0f)
                            }
                        }
                    } else {
                        Modifier
                    }
                )
        ) {
            val pxPerMm = basePxPerMm * zoom
            drawEcgGrid(pxPerMm, offsetX)
            drawEcgTrace(EcgTraceSpec(samples, 0, totalSamples, pxPerMm, offsetX, fs))
            drawEcgMarkers(spec.markers, samples, pxPerMm, offsetX, fs)
        }
        if (!label.isNullOrBlank()) {
            Text(text = sy.medpro.watani.data.tr(label),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = MaroonPrimary,
                modifier = Modifier.padding(6.dp)
            )
        }
    }
}

private const val MARKER_RULE_STROKE_PX = 2f
private const val MARKER_DOT_RADIUS_PX = 5f
private const val MARKER_RULE_ALPHA = 0.55f

/** Gold rules + dots at [markers] (sample indices), following the
 * same pan/zoom geometry as the trace. */
private fun DrawScope.drawEcgMarkers(
    markers: List<Int>,
    samples: List<Int>,
    pxPerMm: Float,
    offsetX: Float,
    fs: Int
) {
    if (markers.isEmpty() || samples.isEmpty()) return
    val stepPx = (pxPerMm * EcgMath.mmPerSample(fs)).toFloat()
    val centerY = size.height / 2f
    for (index in markers) {
        if (index !in samples.indices) continue
        val x = offsetX + index * stepPx
        if (x < 0f || x > size.width) continue
        drawLine(
            color = GoldAccentDark.copy(alpha = MARKER_RULE_ALPHA),
            start = Offset(x, 0f),
            end = Offset(x, size.height),
            strokeWidth = MARKER_RULE_STROKE_PX
        )
        val y = centerY - (EcgMath.mmForMicrovolts(samples[index]) * pxPerMm).toFloat()
        drawCircle(GoldAccentDark, radius = MARKER_DOT_RADIUS_PX, center = Offset(x, y))
    }
}

/** Convenience: one lead of an [EcgStripDto] as a scrolling rhythm view. */
@Composable
fun EcgRhythmView(
    strip: EcgStripDto,
    lead: String,
    modifier: Modifier = Modifier,
    seconds: Double = DEFAULT_STRIP_SECONDS,
    interactive: Boolean = true,
    markers: List<Int> = emptyList()
) {
    EcgStripView(
        spec = EcgStripSpec(
            samples = strip.leadSamples(lead),
            fs = strip.sampleRate(),
            label = lead,
            seconds = seconds,
            interactive = interactive,
            markers = markers
        ),
        modifier = modifier
    )
}

private fun DrawScope.drawStaticLead(
    samples: List<Int>,
    startSample: Int,
    count: Int,
    fs: Int
) {
    // Fit exactly [count] samples into the cell width.
    val secondsShown = if (fs > 0) count.toDouble() / fs else 0.0
    val pxPerMm = if (secondsShown > 0) {
        (size.width / (secondsShown * EcgMath.PAPER_SPEED_MM_PER_S)).toFloat()
    } else {
        BASE_PX_PER_MM
    }
    drawEcgGrid(pxPerMm, 0f)
    drawEcgTrace(EcgTraceSpec(samples, startSample, count, pxPerMm, 0f, fs))
}

@Composable
private fun EcgLeadCell(
    strip: EcgStripDto,
    lead: String,
    startSample: Int,
    count: Int,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false
) {
    Box(
        modifier = modifier
            .background(sy.medpro.watani.ui.theme.EcgPaper)
            .then(
                if (highlighted) {
                    Modifier.border(2.dp, GoldAccentDark)
                } else {
                    Modifier
                }
            )
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            drawStaticLead(strip.leadSamples(lead), startSample, count, strip.sampleRate())
        }
        Text(text = sy.medpro.watani.data.tr(if (highlighted) "$lead ◆" else lead),
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = if (highlighted) GoldAccentDark else MaroonPrimary,
            modifier = Modifier.padding(3.dp)
        )
    }
}

/**
 * Standard 12-lead print layout: 4 columns × 3 rows of 2.5 s windows
 * (I/aVR/V1/V4, II/aVL/V2/V5, III/aVF/V3/V6) plus a full-width 10 s
 * lead-II rhythm strip at the bottom.
 */
@Composable
fun EcgTwelveLeadView(
    strip: EcgStripDto,
    modifier: Modifier = Modifier,
    highlightedLeads: Set<String> = emptySet()
) {
    val fs = strip.sampleRate()
    val windowSamples = (LEAD_WINDOW_SECONDS * fs).toInt()
    val columns = listOf(
        listOf("I", "aVR", "V1", "V4"),
        listOf("II", "aVL", "V2", "V5"),
        listOf("III", "aVF", "V3", "V6")
    )
    Column(modifier = modifier) {
        columns.forEachIndexed { colIndex, leads ->
            Row(modifier = Modifier.fillMaxWidth()) {
                leads.forEach { lead ->
                    EcgLeadCell(
                        strip = strip,
                        lead = lead,
                        startSample = colIndex * windowSamples,
                        count = windowSamples,
                        modifier = Modifier
                            .weight(1f)
                            .height(64.dp),
                        highlighted = lead in highlightedLeads
                    )
                }
            }
        }
        EcgLeadCell(
            strip = strip,
            lead = strip.rhythmLead(),
            startSample = 0,
            count = minOf(strip.leadSamples(strip.rhythmLead()).size, RHYTHM_STRIP_SECONDS * fs),
            modifier = Modifier
                .fillMaxWidth()
                .height(72.dp)
        )
    }
}

/**
 * Rhythm strip with two draggable caliper markers. Markers snap to
 * the nearest peak when a drag ends. [onMeasurement] reports the
 * marker distance in ms and the heart rate IF the markers were read
 * as two consecutive R peaks.
 */
@Composable
fun EcgCalipersView(
    strip: EcgStripDto,
    modifier: Modifier = Modifier,
    onMeasurement: (deltaMs: Double, hrFromRr: Double) -> Unit = { _, _ -> }
) {
    val lead = strip.rhythmLead()
    val samples = strip.leadSamples(lead)
    val fs = strip.sampleRate()
    var markerA by remember(strip.id, lead) { mutableIntStateOf((samples.size * MARKER_INITIAL_FRACTION).toInt()) }
    var markerB by remember(strip.id, lead) {
        mutableIntStateOf((samples.size * MARKER_INITIAL_FRACTION).toInt() + (fs * MARKER_B_OFFSET_SECONDS).toInt())
    }
    val deltaMs = EcgMath.deltaMs(markerA, markerB, fs)
    val hr = EcgMath.heartRateFromRrMs(deltaMs)
    LaunchedEffect(deltaMs) { onMeasurement(deltaMs, hr) }

    Box(modifier = modifier.background(sy.medpro.watani.ui.theme.EcgPaper)) {
        EcgCaliperCanvas(
            spec = CaliperCanvasSpec(strip.id, lead, samples, fs, markerA, markerB),
            onMarkerA = { markerA = it },
            onMarkerB = { markerB = it }
        )
        Text(text = sy.medpro.watani.data.tr("$lead — اسحب الفرجارين إلى قمّتين متتاليتين"),
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = MaroonPrimary,
            modifier = Modifier.padding(6.dp)
        )
    }
}

/** Inputs of the calipers canvas (bundled). */
private data class CaliperCanvasSpec(
    val stripId: String?,
    val lead: String,
    val samples: List<Int>,
    val fs: Int,
    val markerA: Int,
    val markerB: Int
)

/** The calipers Canvas: drag gestures pick/move/snap the nearest
 * marker; the draw delegates to drawCaliperStrip. Gesture state
 * (active marker, canvas width) lives here, as it did inline. */
@Composable
private fun BoxScope.EcgCaliperCanvas(
    spec: CaliperCanvasSpec,
    onMarkerA: (Int) -> Unit,
    onMarkerB: (Int) -> Unit
) {
    val samples = spec.samples
    var canvasWidth by remember { mutableFloatStateOf(1f) }
    var activeMarker by remember { mutableStateOf(0) } // 0 = A, 1 = B
    Canvas(
        modifier = Modifier
            .matchParentSize()
            .pointerInput(spec.stripId, spec.lead, samples.size) {
                canvasWidth = size.width.toFloat()
                detectDragGestures(
                    onDragStart = { offset ->
                        if (samples.isNotEmpty()) {
                            val stepPx = size.width.toFloat() / samples.size
                            val touched = (offset.x / stepPx).toInt()
                            val distA = kotlin.math.abs(touched - spec.markerA)
                            val distB = kotlin.math.abs(touched - spec.markerB)
                            activeMarker = if (distA <= distB) 0 else 1
                        }
                    },
                    onDrag = { change, _ ->
                        if (samples.isNotEmpty()) {
                            val stepPx = size.width.toFloat() / samples.size
                            val idx = (change.position.x / stepPx).toInt()
                                .coerceIn(0, samples.lastIndex)
                            if (activeMarker == 0) onMarkerA(idx) else onMarkerB(idx)
                        }
                    },
                    onDragEnd = {
                        if (samples.isNotEmpty()) {
                            if (activeMarker == 0) {
                                onMarkerA(EcgMath.snapToPeak(samples, spec.markerA))
                            } else {
                                onMarkerB(EcgMath.snapToPeak(samples, spec.markerB))
                            }
                        }
                    }
                )
            }
    ) {
        canvasWidth = size.width
        drawCaliperStrip(samples, spec.fs, spec.markerA, spec.markerB)
    }
}

/** The calipers canvas content: grid + trace + the two marker
 * lines/handles (extracted from EcgCalipersView verbatim). */
private fun DrawScope.drawCaliperStrip(samples: List<Int>, fs: Int, markerA: Int, markerB: Int) {
    val secondsShown = if (fs > 0) samples.size.toDouble() / fs else DEFAULT_STRIP_SECONDS
    val pxPerMm = (size.width / (secondsShown * EcgMath.PAPER_SPEED_MM_PER_S)).toFloat()
    drawEcgGrid(pxPerMm, 0f)
    drawEcgTrace(EcgTraceSpec(samples, 0, samples.size, pxPerMm, 0f, fs))
    if (samples.isNotEmpty()) {
        val stepPx = size.width / samples.size
        val xA = markerA * stepPx
        val xB = markerB * stepPx
        drawLine(CaliperA, Offset(xA, 0f), Offset(xA, size.height), strokeWidth = 2.5f)
        drawLine(CaliperB, Offset(xB, 0f), Offset(xB, size.height), strokeWidth = 2.5f)
        drawCircle(CaliperA, radius = 7f, center = Offset(xA, CALIPER_HANDLE_Y_PX))
        drawCircle(CaliperB, radius = 7f, center = Offset(xB, CALIPER_HANDLE_Y_PX))
    }
}
