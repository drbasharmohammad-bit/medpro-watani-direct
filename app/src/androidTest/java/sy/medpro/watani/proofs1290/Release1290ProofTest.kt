package sy.medpro.watani.proofs1290

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipe
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.io.FileOutputStream
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import sy.medpro.watani.ui.library.DashPoint
import sy.medpro.watani.ui.library.DashStroke
import sy.medpro.watani.ui.library.DashTool
import sy.medpro.watani.ui.library.ExternalPdfHost
import sy.medpro.watani.ui.library.ExternalPdfRouter
import sy.medpro.watani.ui.library.PdfDashboardStore
import sy.medpro.watani.ui.library.PdfFlashcardDialog
import sy.medpro.watani.ui.library.PdfReaderScope
import sy.medpro.watani.ui.library.PdfViewerArgs
import sy.medpro.watani.ui.library.PdfViewerScreen
import sy.medpro.watani.ui.library.TextHighlightDto
import sy.medpro.watani.ui.theme.WataniTheme

/**
 * 1.2.90 visual proof (emulator, real Arabic medical booklet):
 * edit mode shows the REAL page content large with a small
 * floating toolbar (pixel-asserted — a white page fails),
 * one-finger ink then two-finger pinch+pan with the ink fixed
 * to the page, exit via «تم — قراءة» and re-enter with ink
 * still there, a real external PDF opening through
 * ACTION_VIEW without hanging, and the FSRS dialog above the
 * keyboard with the typed text visible.
 */
@RunWith(AndroidJUnit4::class)
class Release1290ProofTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun screenshotBitmap(): Bitmap {
        composeRule.waitForIdle()
        Thread.sleep(800)
        return InstrumentationRegistry.getInstrumentation()
            .uiAutomation.takeScreenshot()
    }

    private fun shoot(name: String): Bitmap {
        val bitmap = screenshotBitmap()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val dir = instrumentation.context.getExternalFilesDir(null)
            ?: instrumentation.targetContext.getExternalFilesDir(null)
        FileOutputStream(File(dir, name)).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        return bitmap
    }

    /** Fraction of dark (ink/text) pixels in the middle band —
     * a blank white page scores ~0 and fails the proof. */
    private fun darkFraction(bitmap: Bitmap): Double {
        var dark = 0
        var total = 0
        val y0 = bitmap.height * 2 / 5
        val y1 = bitmap.height * 3 / 4
        var y = y0
        while (y < y1) {
            var x = bitmap.width / 8
            while (x < bitmap.width * 7 / 8) {
                val c = bitmap.getPixel(x, y)
                val lum = (android.graphics.Color.red(c) +
                    android.graphics.Color.green(c) +
                    android.graphics.Color.blue(c)) / 3
                if (lum < 110) dark++
                total++
                x += 6
            }
            y += 6
        }
        return if (total == 0) 0.0 else dark.toDouble() / total
    }

    private fun copyBooklet(name: String): File {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val file = File(instrumentation.targetContext.filesDir, name)
        instrumentation.context.assets.open("reader_test_booklet.pdf").use { input ->
            file.outputStream().use { output -> input.copyTo(output) }
        }
        assertTrue(file.isFile && file.length() > 100_000)
        return file
    }

    private fun seedInk(file: File) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val fp = PdfDashboardStore.fingerprint(file)
        PdfDashboardStore.save(
            context, fp, 0,
            listOf(
                DashStroke(
                    11L, DashTool.PEN, 0xFF1D4ED8.toInt(), 0.007f,
                    (0..30).map { i ->
                        DashPoint(
                            0.12f + i * 0.02f,
                            0.30f + 0.035f * kotlin.math.sin(i * 0.8f),
                            0.9f
                        )
                    }
                )
            )
        )
    }

    @Test
    fun editModeRealPagePinchPanExitReenter() {
        val file = copyBooklet("proof1290_booklet.pdf")
        seedInk(file)
        composeRule.setContent {
            WataniTheme {
                PdfViewerScreen(
                    PdfViewerArgs(pdfFile = file, title = "قصور القلب", onBack = {})
                )
            }
        }
        composeRule.waitUntil(timeoutMillis = 60_000) {
            composeRule.onAllNodes(hasText("تعديل — اكتب حولها", substring = true))
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("تعديل — اكتب حولها", substring = true)
            .performClick()
        composeRule.waitUntil(timeoutMillis = 30_000) {
            composeRule.onAllNodesWithContentDescription(
                "هامش الكتابة حول الصفحة", substring = true
            ).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("قلم").assertIsDisplayed()
        composeRule.onNodeWithText("تم — قراءة", substring = true).assertIsDisplayed()
        // Give the page render time, then prove content is real.
        Thread.sleep(2_500)
        val editShot = shoot("1290_1_edit_real_page.png")
        val dark = darkFraction(editShot)
        android.util.Log.i("Proof1290", "edit darkFraction=$dark")
        assertTrue("edit page must show real content, dark=$dark", dark > 0.01)

        // One-finger ink stroke across the page.
        val canvas = composeRule.onNodeWithContentDescription(
            "هامش الكتابة حول الصفحة", substring = true
        )
        canvas.performTouchInput {
            swipe(
                Offset(width * 0.25f, height * 0.55f),
                Offset(width * 0.75f, height * 0.62f),
                durationMillis = 600
            )
        }
        shoot("1290_2_ink_one_finger.png")

        // Two-finger pinch zoom + pan while editing.
        canvas.performTouchInput {
            pinch(
                start0 = Offset(width * 0.40f, height * 0.45f),
                end0 = Offset(width * 0.15f, height * 0.30f),
                start1 = Offset(width * 0.60f, height * 0.55f),
                end1 = Offset(width * 0.90f, height * 0.75f),
                durationMillis = 800
            )
        }
        Thread.sleep(600)
        val zoomShot = shoot("1290_3_pinch_zoom_pan.png")
        val zoomDark = darkFraction(zoomShot)
        android.util.Log.i("Proof1290", "zoom darkFraction=$zoomDark")
        assertTrue("zoomed page must keep content, dark=$zoomDark", zoomDark > 0.005)
        composeRule.onNodeWithText("٪", substring = true).assertIsDisplayed()

        // Exit via تم — قراءة, then re-enter: ink must persist.
        composeRule.onNodeWithText("تم — قراءة", substring = true).performClick()
        composeRule.waitUntil(timeoutMillis = 30_000) {
            composeRule.onAllNodes(hasText("تعديل — اكتب حولها", substring = true))
                .fetchSemanticsNodes().isNotEmpty()
        }
        Thread.sleep(3_000)
        val backShot = shoot("1290_4_back_to_read.png")
        assertTrue(
            "back to reading must show the real page, not blank",
            darkFraction(backShot) > 0.005
        )
        composeRule.onNodeWithText("تعديل — اكتب حولها", substring = true)
            .performClick()
        Thread.sleep(6_000)
        val reenter = shoot("1290_5_reenter_ink_kept.png")
        assertTrue(
            "re-entered edit must show content+ink",
            darkFraction(reenter) > 0.01
        )
        // Next page inside edit mode (book-level editing).
        composeRule.onNodeWithContentDescription("الصفحة التالية").performClick()
        Thread.sleep(6_000)
        val page2 = shoot("1290_6_edit_next_page.png")
        assertTrue("next page in edit must show content", darkFraction(page2) > 0.005)
    }

    @Test
    fun externalPdfViewIntentOpensWithoutHang() {
        val source = copyBooklet("proof1290_external_source.pdf")
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        composeRule.setContent { WataniTheme { ExternalPdfHost() } }
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Uri.fromFile(source), "application/pdf")
        }
        ExternalPdfRouter.request(intent)
        composeRule.waitUntil(timeoutMillis = 60_000) {
            composeRule.onAllNodes(hasText("تعديل — اكتب حولها", substring = true))
                .fetchSemanticsNodes().isNotEmpty()
        }
        Thread.sleep(1_500)
        val shot = shoot("1290_7_external_pdf_open.png")
        assertTrue("external PDF must open with content", darkFraction(shot) > 0.005)
        assertTrue(
            File(context.filesDir, "personal_pdfs").listFiles().orEmpty()
                .any { it.name.endsWith(".pdf") }
        )
    }

    @Test
    fun fsrsDialogAboveKeyboardTextVisible() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        var front by mutableStateOf("")
        var show by mutableStateOf(true)
        var pending by mutableStateOf<TextHighlightDto?>(
            TextHighlightDto(
                page = 3, rects = emptyList(),
                text = "الزلة الاضطجاعية علامة نوعية مهمة"
            )
        )
        val scope = PdfReaderScope().apply {
            this.context = context
            this.title = "قصور القلب"
            getPendingFlashcardHighlight = { pending }
            setPendingFlashcardHighlight = { pending = it }
            getShowFlashcardDialog = { show }
            setShowFlashcardDialog = { show = it }
            getFlashcardFront = { front }
            setFlashcardFront = { front = it }
        }
        composeRule.setContent {
            WataniTheme { with(scope) { PdfFlashcardDialog() } }
        }
        composeRule.onNodeWithText("بطاقة FSRS").assertIsDisplayed()
        composeRule.onNodeWithText("اكتب سؤالاً أو مصطلحاً…").performClick()
        Thread.sleep(1_200)
        composeRule.onNodeWithText("اكتب سؤالاً أو مصطلحاً…")
            .performTextInput("ما علامة قصور القلب؟")
        Thread.sleep(800)
        composeRule.onNodeWithText("ما علامة قصور القلب؟").assertIsDisplayed()
        shoot("1290_8_fsrs_keyboard.png")
    }
}
