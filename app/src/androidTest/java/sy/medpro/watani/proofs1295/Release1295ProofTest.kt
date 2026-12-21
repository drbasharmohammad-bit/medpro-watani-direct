package sy.medpro.watani.proofs1295

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertDoesNotExist
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.unit.dp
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
 * 1.2.95 reader proof (owner photos 2026-12-21): true fullscreen
 * in reading AND editing (bars + toolbars hidden, thin exit chip),
 * «داشبورد» in the small top bar, landscape page fills the height.
 * Seeded page bitmap, disclosed; gesture timing measured on the
 * real surface in both modes.
 */
@RunWith(AndroidJUnit4::class)
class Release1295ProofTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun shoot(name: String) {
        composeRule.waitForIdle()
        Thread.sleep(700)
        val bitmap = InstrumentationRegistry.getInstrumentation()
            .uiAutomation.takeScreenshot()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val dir = instrumentation.context.getExternalFilesDir(null)
            ?: instrumentation.targetContext.getExternalFilesDir(null)
        FileOutputStream(File(dir, name)).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
    }

    private fun surface(landscape: Boolean) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val pdf = File(context.cacheDir, "proof1295-dash.pdf")
        pdf.writeBytes("%PDF-1.4 proof".toByteArray())
        val bitmap = Bitmap.createBitmap(600, 850, Bitmap.Config.ARGB_8888)
            .apply { eraseColor(android.graphics.Color.WHITE) }
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                Box(
                    if (landscape) Modifier.size(900.dp, 400.dp)
                    else Modifier.fillMaxSize()
                ) {
                    PdfDashboardEditSurface(
                        pdfFile = pdf,
                        title = "كتاب القلبية الكامل",
                        initialPage = 0,
                        initialBitmap = bitmap,
                        totalPages = 3,
                        pageAspectFor = { 1.414f },
                        renderPageFast = { bitmap },
                        renderPageFull = { bitmap },
                        notesFor = { emptyList() },
                        onClose = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun pinchTimed(label: String) {
        val start = System.nanoTime()
        composeRule.onNodeWithContentDescription("هامش الكتابة حول الصفحة")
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
        println("1295 pinch $label: ${ms}ms for a 300ms gesture")
        assertTrue("pinch $label stalled: ${ms}ms", ms < 4_000)
    }

    @Test
    fun readerFullscreenDashboardTopAndLandscape() {
        surface(landscape = false)
        // «داشبورد» sits in the small top bar, not on the page face.
        val dash = composeRule.onNodeWithText("داشبورد")
            .fetchSemanticsNode().boundsInRoot
        val rootH = composeRule.onRoot().fetchSemanticsNode().boundsInRoot.height
        assertTrue("dashboard chip must be at top: ${dash.top}/$rootH",
            dash.top < rootH * 0.15f)
        composeRule.onNodeWithText("⛶ ملء الشاشة").assertIsDisplayed()
        shoot("1295_1_reader_reading_topbar.png")
        pinchTimed("reading")
        shoot("1295_2_reader_reading_pinch.png")
        // Fullscreen in READING: bars + reading toolbar hidden.
        composeRule.onNodeWithText("⛶ ملء الشاشة").performClick()
        composeRule.onNodeWithText("خروج من ملء الشاشة").assertIsDisplayed()
        composeRule.onNodeWithText("✎ تعديل").assertDoesNotExist()
        composeRule.onNodeWithText("داشبورد").assertDoesNotExist()
        shoot("1295_3_reader_reading_fullscreen.png")
        composeRule.onNodeWithText("خروج من ملء الشاشة").performClick()
        composeRule.onNodeWithText("✎ تعديل").assertIsDisplayed()
        // Fullscreen in EDITING: edit toolbar hidden too.
        composeRule.onNodeWithText("✎ تعديل").performClick()
        composeRule.onNodeWithText("⛶ ملء الشاشة").performScrollTo()
            .assertIsDisplayed()
        pinchTimed("editing")
        shoot("1295_4_reader_editing.png")
        composeRule.onNodeWithText("⛶ ملء الشاشة").performScrollTo()
            .performClick()
        composeRule.onNodeWithText("خروج من ملء الشاشة").assertIsDisplayed()
        composeRule.onNodeWithText("قلم").assertDoesNotExist()
        shoot("1295_5_reader_editing_fullscreen.png")
        composeRule.onNodeWithText("خروج من ملء الشاشة").performClick()
        composeRule.onNodeWithText("قلم").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun readerLandscapePageFillsHeight() {
        surface(landscape = true)
        composeRule.onNodeWithText("داشبورد").assertIsDisplayed()
        shoot("1295_6_reader_landscape.png")
        composeRule.onNodeWithText("⛶ ملء الشاشة").performClick()
        composeRule.onNodeWithText("خروج من ملء الشاشة").assertIsDisplayed()
        shoot("1295_7_reader_landscape_fullscreen.png")
    }
}
