package sy.medpro.watani.proofs1296

import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipeUp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.io.FileOutputStream
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import sy.medpro.watani.ui.library.PdfDashboardEditSurface
import sy.medpro.watani.ui.theme.WataniTheme

/**
 * 1.2.96 reader proof (owner photo 2026-12-21): fullscreen must
 * turn pages (thin side buttons + counter + swipe), the page
 * fills the screen, REAL activity rotation (not a landscape
 * box), REAL PDF pages rendered from the bundled booklet.
 */
@RunWith(AndroidJUnit4::class)
class Release1296ProofTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun shoot(name: String) {
        composeRule.waitForIdle()
        Thread.sleep(800)
        val bitmap = InstrumentationRegistry.getInstrumentation()
            .uiAutomation.takeScreenshot()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val dir = instrumentation.context.getExternalFilesDir(null)
            ?: instrumentation.targetContext.getExternalFilesDir(null)
        FileOutputStream(File(dir, name)).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        println("1296 shot $name ${bitmap.width}x${bitmap.height}")
    }

    @Test
    fun fullscreenTurnsPagesRealRotationRealPdf() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        // Real PDF: bundled booklet copied out, pages rendered
        // with the platform renderer for the proof surface.
        val pdf = File(context.cacheDir, "proof1296-booklet.pdf")
        instrumentation.context.assets.open("reader_test_booklet.pdf")
            .use { input -> pdf.outputStream().use { input.copyTo(it) } }
        val renderer = PdfRenderer(
            ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY)
        )
        val total = renderer.pageCount
        println("1296 booklet pages=$total")
        assertTrue("booklet needs >=3 pages", total >= 3)
        val bitmaps = (0 until minOf(total, 4)).map { i ->
            val page = renderer.openPage(i)
            val bmp = Bitmap.createBitmap(
                page.width * 2, page.height * 2, Bitmap.Config.ARGB_8888
            ).apply { eraseColor(android.graphics.Color.WHITE) }
            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            val aspect = page.height.toFloat() / page.width.toFloat()
            page.close()
            bmp to aspect
        }
        fun setReaderContent() = composeRule.setContent {
            WataniTheme(darkTheme = false) {
                Box(Modifier.fillMaxSize()) {
                    PdfDashboardEditSurface(
                        pdfFile = pdf,
                        title = "كتاب حقيقي — إثبات القارئ",
                        initialPage = 0,
                        initialBitmap = bitmaps[0].first,
                        totalPages = total,
                        pageAspectFor = { p -> bitmaps[p.coerceIn(0, bitmaps.size - 1)].second },
                        renderPageFast = { p -> bitmaps[p.coerceIn(0, bitmaps.size - 1)].first },
                        renderPageFull = { p -> bitmaps[p.coerceIn(0, bitmaps.size - 1)].first },
                        notesFor = { emptyList() },
                        onClose = {}
                    )
                }
            }
        }
        setReaderContent()
        composeRule.waitForIdle()
        shoot("1296_1_reader_portrait_fit.png")
        // Pinch timing, reading mode.
        val start = System.nanoTime()
        composeRule.onRoot()
            .performTouchInput {
                pinch(
                    Offset(width * 0.4f, height * 0.5f),
                    Offset(width * 0.25f, height * 0.5f),
                    Offset(width * 0.6f, height * 0.5f),
                    Offset(width * 0.8f, height * 0.5f),
                    300
                )
            }
        composeRule.waitForIdle()
        val ms = (System.nanoTime() - start) / 1_000_000
        println("1296 pinch reading: ${ms}ms for a 300ms gesture")
        assertTrue("pinch stalled: ${ms}ms", ms < 4_000)
        // Fullscreen: counter + side page buttons stay.
        composeRule.onNodeWithText("⛶ ملء الشاشة").performClick()
        composeRule.onNodeWithText("خروج من ملء الشاشة").assertIsDisplayed()
        composeRule.onNodeWithText("1 / $total").assertIsDisplayed()
        shoot("1296_2_fullscreen_portrait.png")
        // Turn page IN fullscreen with the thin side button.
        composeRule.onNodeWithContentDescription("الصفحة التالية بملء الشاشة")
            .performClick()
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodesWithText("2 / $total")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("2 / $total").assertIsDisplayed()
        shoot("1296_3_fullscreen_next_page.png")
        // Swipe up (vertical flipping) turns to the next page too.
        composeRule.onRoot()
            .performTouchInput { swipeUp() }
        composeRule.waitForIdle()
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodesWithText("3 / $total")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("3 / $total").assertIsDisplayed()
        shoot("1296_4_fullscreen_swipe_next.png")
        // REAL rotation to landscape while fullscreen. The
        // proof activity (unlike MainActivity, which declares
        // configChanges) is recreated by rotation and loses its
        // composition, so re-set the same reader content and
        // re-enter fullscreen in landscape — what is proven is
        // the landscape fullscreen layout + page turning.
        composeRule.activity.requestedOrientation =
            ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        Thread.sleep(1_500)
        setReaderContent()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("⛶ ملء الشاشة").performClick()
        composeRule.onNodeWithText("خروج من ملء الشاشة").assertIsDisplayed()
        // 1.2.101 vertical pager state survives rotation:
        // the student stays on page 3, never thrown to page 1.
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodesWithText("3 / $total")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("3 / $total").assertIsDisplayed()
        shoot("1296_5_fullscreen_landscape_real.png")
        // Page turn still works landscape fullscreen.
        composeRule.onNodeWithContentDescription("الصفحة التالية بملء الشاشة")
            .performClick()
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodesWithText("4 / $total")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("4 / $total").assertIsDisplayed()
        shoot("1296_6_fullscreen_landscape_prev.png")
        composeRule.activity.requestedOrientation =
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        Thread.sleep(1_000)
        setReaderContent()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("⛶ ملء الشاشة").performClick()
        composeRule.onNodeWithText("خروج من ملء الشاشة").performClick()
        composeRule.onNodeWithText("✎ داشبورد").assertIsDisplayed()
        renderer.close()
    }
}
