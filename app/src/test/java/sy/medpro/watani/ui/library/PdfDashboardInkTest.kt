package sy.medpro.watani.ui.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 1.2.89 dashboard ink: pressure curve, margin coordinates,
 * insert-space, eraser and JSON round-trip (no drift on reopen). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PdfDashboardInkTest {

    private fun stroke(
        id: Long,
        tool: DashTool = DashTool.PEN,
        points: List<DashPoint>
    ) = DashStroke(id, tool, 0xFF5E1224.toInt(), 0.004f, points)

    @Test
    fun pressureWidthSwellsWithPressure() {
        val light = DashInkMath.sampleWidth(0.004f, 0.1f)
        val mid = DashInkMath.sampleWidth(0.004f, 0.5f)
        val hard = DashInkMath.sampleWidth(0.004f, 0.95f)
        assertTrue(light < mid)
        assertTrue(mid < hard)
        assertEquals(0f, DashInkMath.easedPressure(0f), 0.001f)
        assertEquals(1f, DashInkMath.easedPressure(1f), 0.001f)
    }

    @Test
    fun marginCoordinatesSurviveJsonRoundTrip() {
        val strokes = listOf(
            stroke(
                1L,
                points = listOf(
                    DashPoint(-0.30f, 0.20f, 0.8f),
                    DashPoint(-0.12f, 0.24f, 0.4f),
                    DashPoint(1.25f, 0.60f, 0.6f)
                )
            ),
            stroke(
                2L, DashTool.HIDE,
                listOf(DashPoint(0.2f, 0.3f), DashPoint(0.7f, 0.36f))
            )
        )
        val decoded = PdfDashboardStore.decode(PdfDashboardStore.encode(strokes))
        assertEquals(strokes.size, decoded.size)
        for ((a, b) in strokes.zip(decoded)) {
            assertEquals(a.tool, b.tool)
            assertEquals(a.points.size, b.points.size)
            for ((pa, pb) in a.points.zip(b.points)) {
                assertEquals(pa.x, pb.x, 0.0001f)
                assertEquals(pa.y, pb.y, 0.0001f)
                assertEquals(pa.pressure, pb.pressure, 0.0001f)
            }
        }
    }

    @Test
    fun insertSpaceShiftsOnlyBelowTheLine() {
        val above = stroke(1L, points = listOf(DashPoint(0.1f, 0.2f)))
        val below = stroke(2L, points = listOf(DashPoint(1.2f, 0.8f)))
        val crossing = stroke(
            3L,
            points = listOf(DashPoint(0.1f, 0.4f), DashPoint(0.1f, 0.6f))
        )
        val out = DashInkMath.insertSpace(listOf(above, below, crossing), 0.5f, 0.1f)
        assertEquals(0.2f, out[0].points[0].y, 0.0001f)
        assertEquals(0.9f, out[1].points[0].y, 0.0001f)
        assertEquals(0.4f, out[2].points[0].y, 0.0001f)
        assertEquals(0.7f, out[2].points[1].y, 0.0001f)
    }

    @Test
    fun eraserDropsOnlyTouchedStrokes() {
        val near = stroke(1L, points = listOf(DashPoint(-0.2f, 0.3f)))
        val far = stroke(2L, points = listOf(DashPoint(1.2f, 0.9f)))
        val out = DashInkMath.eraseAt(listOf(near, far), -0.2f, 0.3f, 0.03f, 1.414f)
        assertEquals(listOf(2L), out.map { it.id })
    }

    @Test
    fun hideRectNormalisesCorners() {
        val bar = stroke(
            1L, DashTool.HIDE,
            listOf(DashPoint(0.7f, 0.4f), DashPoint(0.2f, 0.3f))
        )
        val r = DashInkMath.hideRect(bar)
        assertEquals(0.2f, r[0], 0.0001f)
        assertEquals(0.3f, r[1], 0.0001f)
        assertEquals(0.7f, r[2], 0.0001f)
        assertEquals(0.4f, r[3], 0.0001f)
    }
}
