package sy.medpro.watani.ui.library

import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 1.2.90: one-finger tool / two-finger pan+pinch arbiter,
 * stroke cancellation on the second finger, ink coordinates
 * stable under zoom, and the external-PDF import (single-pass
 * copy+fingerprint, header validation, timeout).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PdfDashboardGestureTest {

    @Test
    fun arbiterOneFingerDrawsTwoFingersTransform() {
        assertEquals(
            DashGestureMode.DRAWING,
            DashGestureMath.modeFor(1, DashGestureMode.IDLE)
        )
        assertEquals(
            DashGestureMode.TRANSFORMING,
            DashGestureMath.modeFor(2, DashGestureMode.DRAWING)
        )
        assertTrue(DashGestureMath.cancelsStrokeOnSecondFinger(DashGestureMode.DRAWING))
        // One finger left after a pinch must not start a stroke.
        assertEquals(
            DashGestureMode.WAIT_ALL_UP,
            DashGestureMath.modeFor(1, DashGestureMode.TRANSFORMING)
        )
        assertEquals(
            DashGestureMode.IDLE,
            DashGestureMath.modeFor(0, DashGestureMode.WAIT_ALL_UP)
        )
    }

    @Test
    fun inkPointStableUnderPinchZoomAndPan() {
        val base = DashGestureMath.basePageRect(1080f, 2200f, 1.414f)
        // Page fills most of the width — never a small centred page.
        assertTrue(base[2] > 1080f * 0.8f)
        val ink = 0.35f to 0.42f
        val before = DashGestureMath.pageToScreen(ink.first, ink.second, base, DashTransform())
        val zoomed = DashGestureMath.pinch(
            DashTransform(), 500f, 900f, 200f, 560f, 860f, 420f
        )
        assertTrue(zoomed.scale > 2f)
        val after = DashGestureMath.pageToScreen(ink.first, ink.second, base, zoomed)
        val back = DashGestureMath.screenToPage(after.first, after.second, base, zoomed)
        assertEquals(ink.first, back.first, 0.0001f)
        assertEquals(ink.second, back.second, 0.0001f)
        // The ink moved on screen with the page (pan+zoom applied)…
        assertTrue(kotlin.math.abs(after.first - before.first) > 10f)
        // …and the centroid anchor holds: page point under the
        // fingers stays under them.
        val anchorPage = DashGestureMath.screenToPage(500f, 900f, base, DashTransform())
        val anchorScreen = DashGestureMath.pageToScreen(
            anchorPage.first, anchorPage.second, base, zoomed
        )
        assertEquals(560f, anchorScreen.first, 1f)
        assertEquals(860f, anchorScreen.second, 1f)
    }

    @Test
    fun clampKeepsPageOnScreen() {
        val thrown = DashTransform(scale = 2f, offsetX = -5000f, offsetY = 5000f)
        val clamped = DashGestureMath.clampTransform(thrown, 1080f, 2200f, 1.414f)
        val base = DashGestureMath.basePageRect(1080f, 2200f, 1.414f)
        val rect = DashGestureMath.transformedRect(base, clamped)
        assertTrue(rect[0] + rect[2] >= DashGestureMath.KEEP_VISIBLE_PX - 0.01f)
        assertTrue(rect[1] <= 2200f - DashGestureMath.KEEP_VISIBLE_PX + 0.01f)
        // An in-bounds transform is untouched.
        val fine = DashTransform(scale = 1.5f, offsetX = 10f, offsetY = -20f)
        assertEquals(
            fine,
            DashGestureMath.clampTransform(fine, 1080f, 2200f, 1.414f)
        )
    }

    @Test
    fun hideBarHeightIsCapped() {
        val stroke = DashStroke(
            1L, DashTool.HIDE, 0, 0.01f,
            listOf(DashPoint(0.1f, 0.1f), DashPoint(0.9f, 0.95f))
        )
        val r = DashInkMath.hideRect(stroke)
        assertTrue(r[3] - r[1] <= DashInkMath.MAX_HIDE_HEIGHT_FRAC + 0.0001f)
    }

    @Test
    fun pinchClampsScale() {
        val huge = DashGestureMath.pinch(
            DashTransform(), 0f, 0f, 10f, 0f, 0f, 10000f
        )
        assertEquals(DashGestureMath.MAX_SCALE, huge.scale, 0.001f)
        val tiny = DashGestureMath.pinch(
            DashTransform(), 0f, 0f, 10000f, 0f, 0f, 10f
        )
        assertEquals(DashGestureMath.MIN_SCALE, tiny.scale, 0.001f)
    }

    @Test
    fun fitPageFillsScreenVerticalFlipMarginsAndHideClips() {
        // Portrait A4-ish: width-limited, fills 100% width.
        val port = DashGestureMath.basePageRect(1080f, 2400f, 1.414f)
        assertEquals(1080f, port[2], 0.01f)
        assertEquals(0f, port[0], 0.01f)
        // Landscape: height-limited, fills 100% height, centred.
        val land = DashGestureMath.basePageRect(2400f, 1080f, 1.414f)
        assertEquals(1080f, land[3], 0.01f)
        assertEquals(0f, land[1], 0.01f)
        assertTrue(land[0] > 0f)
        // Min zoom is fit: pinch-out can never shrink the page
        // into a void again.
        assertEquals(1f, DashGestureMath.MIN_SCALE, 0.001f)
        // 1.2.101: flipping is vertical only, fit zoom only.
        assertEquals(1, DashGestureMath.verticalFlipTurn(20f, -300f, 1f))
        assertEquals(-1, DashGestureMath.verticalFlipTurn(20f, 300f, 1f))
        assertEquals(0, DashGestureMath.verticalFlipTurn(20f, -300f, 2f))
        assertEquals(0, DashGestureMath.verticalFlipTurn(10f, -60f, 1f))
        assertEquals(0, DashGestureMath.verticalFlipTurn(300f, -200f, 1f))
        // Dashboard activation expands dotted margins around
        // the page; off = page fills the screen (above).
        val dash = DashGestureMath.basePageRect(1080f, 2400f, 1.414f, 0.075f)
        assertTrue(dash[0] > 70f)
        assertTrue(dash[2] < 1080f * 0.87f)
        assertTrue(dash[1] > port[1])
        // Hide bar drawn in the margin clips to the page (no
        // stray red block beside it); fully outside = empty.
        val margin = DashStroke(
            2L, DashTool.HIDE, 0, 0.01f,
            listOf(DashPoint(1.2f, 0.2f), DashPoint(1.6f, 0.5f))
        )
        val r = DashInkMath.hideRect(margin)
        assertTrue(r[0] in 0f..1f && r[2] in 0f..1f)
        assertTrue(r[2] - r[0] < 0.005f)
    }

    @Test
    fun externalImportSinglePassProgressAndFingerprint() {
        val dir = Files.createTempDirectory("extpdf").toFile()
        val bytes = "%PDF-1.7\n".toByteArray() + ByteArray(200_000) { 7 }
        var lastProgress = 0L
        val result = ExternalPdfImporter.importFromStream(
            ByteArrayInputStream(bytes), dir, "كتاب"
        ) { lastProgress = it }
        assertTrue(result is ExternalImportResult.Ok)
        val pdf = (result as ExternalImportResult.Ok).pdf
        assertEquals(bytes.size.toLong(), pdf.file.length())
        assertEquals(bytes.size.toLong(), lastProgress)
        assertEquals(
            PdfDashboardStore.fingerprint(pdf.file) + ".pdf", pdf.file.name
        )
        // Re-import of the same bytes lands on the same copy.
        val again = ExternalPdfImporter.importFromStream(
            ByteArrayInputStream(bytes), dir, "كتاب"
        )
        assertEquals(pdf.file.name, (again as ExternalImportResult.Ok).pdf.file.name)
    }

    @Test
    fun externalImportRejectsNonPdfAndEmpty() {
        val dir = Files.createTempDirectory("extpdf2").toFile()
        val notPdf = ExternalPdfImporter.importFromStream(
            ByteArrayInputStream("hello".toByteArray()), dir, "x"
        )
        assertTrue(notPdf is ExternalImportResult.Failed)
        val empty = ExternalPdfImporter.importFromStream(
            ByteArrayInputStream(ByteArray(0)), dir, "x"
        )
        assertTrue(empty is ExternalImportResult.Failed)
        assertTrue(dir.listFiles().orEmpty().none { it.name.endsWith(".pdf") })
    }

    @Test
    fun externalImportTimeoutResolvesToNull() = runBlocking {
        val slow = ExternalPdfImporter.withImportTimeout(50L) {
            delay(5_000L)
            "never"
        }
        assertNull(slow)
        val fast = ExternalPdfImporter.withImportTimeout(5_000L) { "ok" }
        assertEquals("ok", fast)
        Unit
    }

    @Test
    fun landscapePageFillsHeightAndPinchMathIsFast() {
        // Owner's landscape photo: page must fill the height,
        // never sit small amid a void (1.2.95).
        val land = DashGestureMath.basePageRect(2400f, 1080f, 1.414f)
        assertTrue("landscape height ${land[3]}", land[3] >= 1080f * 0.98f)
        assertTrue(land[1] <= 1080f * 0.01f)
        // Reading and editing share this one transform; measure
        // 20k pinch+clamp steps (a long gesture stream) — the
        // math must stay far inside one 16ms frame budget each.
        var tr = DashTransform()
        val start = System.nanoTime()
        repeat(20_000) { i ->
            tr = DashGestureMath.clampTransform(
                DashGestureMath.pinch(
                    tr, 1000f, 500f, 300f,
                    1000f + (i % 40), 500f, 300f + (i % 60)
                ),
                2400f, 1080f, 1.414f
            )
        }
        val perStepUs = (System.nanoTime() - start) / 20_000 / 1_000.0
        println("pinch+clamp per step: $perStepUs us, scale=${tr.scale}")
        assertTrue("pinch math too slow: $perStepUs us/step", perStepUs < 100.0)
    }
}
