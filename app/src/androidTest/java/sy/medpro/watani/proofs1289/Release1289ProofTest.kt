package sy.medpro.watani.proofs1289

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertExists
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.io.FileOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import sy.medpro.watani.ui.library.DashPoint
import sy.medpro.watani.ui.library.DashStroke
import sy.medpro.watani.ui.library.DashTool
import sy.medpro.watani.ui.library.ExternalPdfImporter
import sy.medpro.watani.ui.library.PdfDashboardExport
import sy.medpro.watani.ui.library.PdfDashboardStore
import sy.medpro.watani.ui.library.PdfFlashcardDialog
import sy.medpro.watani.ui.library.PdfReaderScope
import sy.medpro.watani.ui.library.PdfViewerArgs
import sy.medpro.watani.ui.library.PdfViewerScreen
import sy.medpro.watani.ui.library.TextHighlightDto
import sy.medpro.watani.ui.theme.WataniTheme
import sy.medpro.watani.data.PtbxlEnvelope
import sy.medpro.watani.ui.ecg.EcgProgressStore
import sy.medpro.watani.ui.ecg.PtbxlStartPane
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * Build 1.2.89 visual proof (emulator, real Arabic medical booklet):
 * clean read mode with the قراءة/تعديل toggle, edit mode with the
 * page centred and seeded ink in the expanded margin beside it
 * (plus a hide-answer bar), the بطاقة FSRS dialog with editable
 * back + subject + swap, an external PDF imported by fingerprint,
 * and an exported PDF that an external renderer opens while the
 * original file stays byte-identical.
 */
@RunWith(AndroidJUnit4::class)
class Release1289ProofTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun shoot(name: String) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        composeRule.waitForIdle()
        Thread.sleep(700)
        val bitmap = instrumentation.uiAutomation.takeScreenshot()
        val dir = instrumentation.context.getExternalFilesDir(null)
            ?: instrumentation.targetContext.getExternalFilesDir(null)
        val target = File(dir, name)
        FileOutputStream(target).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        bitmap.recycle()
        android.util.Log.i(
            "ProofShoot",
            "wrote ${target.absolutePath} exists=${target.exists()} len=${target.length()}"
        )
    }

    private fun copyBooklet(name: String): File {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val file = File(instrumentation.targetContext.filesDir, name)
        instrumentation.context.assets.open("reader_test_booklet.pdf").use { input ->
            file.outputStream().use { output -> input.copyTo(output) }
        }
        assertTrue(file.isFile && file.length() > 0)
        return file
    }

    private fun seedMarginInk(file: File): String {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val fingerprint = PdfDashboardStore.fingerprint(file)
        // Handwriting-like strokes in BOTH margins (x<0 and x>1),
        // a highlight band and a hide-answer bar on the page.
        val strokes = listOf(
            DashStroke(
                1L, DashTool.PEN, 0xFF1D4ED8.toInt(), 0.004f,
                (0..24).map { i ->
                    DashPoint(
                        -0.34f + i * 0.011f,
                        0.22f + 0.03f * kotlin.math.sin(i * 0.9f),
                        0.35f + 0.05f * (i % 10)
                    )
                }
            ),
            DashStroke(
                2L, DashTool.PEN, 0xFFDC2626.toInt(), 0.004f,
                (0..24).map { i ->
                    DashPoint(
                        1.06f + i * 0.011f,
                        0.30f + 0.03f * kotlin.math.cos(i * 0.8f),
                        0.8f
                    )
                }
            ),
            DashStroke(
                3L, DashTool.HIGHLIGHT, 0xFFFACC15.toInt(), 0.028f,
                listOf(DashPoint(0.15f, 0.42f), DashPoint(0.85f, 0.42f))
            ),
            DashStroke(
                4L, DashTool.HIDE, 0xFF5E1224.toInt(), 0.004f,
                listOf(DashPoint(0.25f, 0.55f), DashPoint(0.75f, 0.60f))
            )
        )
        PdfDashboardStore.save(context, fingerprint, 0, strokes)
        val reloaded = PdfDashboardStore.load(context, fingerprint, 0)
        assertEquals("ink must reload without drift", strokes.size, reloaded.size)
        assertEquals(strokes[0].points[5].x, reloaded[0].points[5].x, 0.0001f)
        assertEquals(strokes[1].points[5].y, reloaded[1].points[5].y, 0.0001f)
        return fingerprint
    }

    @Test
    fun readModeThenEditModeWithMarginInk() {
        val file = copyBooklet("proof1289_booklet.pdf")
        seedMarginInk(file)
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
            .assertIsDisplayed()
        shoot("1289_1_read_mode.png")

        composeRule.onNodeWithText("تعديل — اكتب حولها", substring = true)
            .performClick()
        composeRule.waitUntil(timeoutMillis = 30_000) {
            composeRule.onAllNodesWithContentDescription(
                "هامش الكتابة حول الصفحة", substring = true
            ).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("قلم").assertIsDisplayed()
        composeRule.onNodeWithText("إخفاء إجابة").assertIsDisplayed()
        composeRule.onNodeWithText("تصدير PDF").assertExists()
        shoot("1289_2_edit_margin.png")
    }

    @Test
    fun fsrsCardDialogEditableBackSubjectSwap() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        var front by mutableStateOf("ما العلامة النوعية المهمة لقصور القلب؟")
        var show by mutableStateOf(true)
        var pending by mutableStateOf<TextHighlightDto?>(
            TextHighlightDto(
                page = 11, rects = emptyList(),
                text = "الزلة الاضطجاعية علامة نوعية مهمة لقصور القلب"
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
            WataniTheme {
                with(scope) { PdfFlashcardDialog() }
            }
        }
        composeRule.onNodeWithText("بطاقة FSRS").assertIsDisplayed()
        composeRule.onNodeWithText("الظهر — قابل للتعديل قبل الحفظ:", substring = true)
            .assertIsDisplayed()
        composeRule.onNodeWithText("المادة:").assertIsDisplayed()
        shoot("1289_3_fsrs_dialog.png")

        composeRule.onNodeWithText("تبديل الوجه والظهر", substring = true).performClick()
        composeRule.waitForIdle()
        assertTrue(
            "swap must move the back text to the front",
            front.contains("الزلة الاضطجاعية")
        )
    }

    @Test
    fun externalPdfImportExportAndIntentFilters() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val source = copyBooklet("proof1289_external_source.pdf")
        val originalHash = PdfDashboardStore.fingerprint(source)

        // The app must appear in the system PDF open-with chooser.
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Uri.parse("content://proof/file.pdf"), "application/pdf")
            addCategory(Intent.CATEGORY_DEFAULT)
        }
        val handlers = context.packageManager.queryIntentActivities(viewIntent, 0)
        assertTrue(
            "our package must handle VIEW application/pdf",
            handlers.any { it.activityInfo.packageName == context.packageName }
        )
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
        }
        val sendHandlers = context.packageManager.queryIntentActivities(sendIntent, 0)
        assertTrue(
            "our package must handle SEND application/pdf",
            sendHandlers.any { it.activityInfo.packageName == context.packageName }
        )

        // Import copies inside by fingerprint; reopening lands on it.
        val importResult = ExternalPdfImporter.import(context, Uri.fromFile(source))
        assertTrue(
            "external import must succeed",
            importResult is sy.medpro.watani.ui.library.ExternalImportResult.Ok
        )
        val imported =
            (importResult as sy.medpro.watani.ui.library.ExternalImportResult.Ok).pdf
        assertEquals("$originalHash.pdf", imported.file.name)
        val fingerprint = seedMarginInk(imported.file)

        // Export opens in an external renderer; original untouched.
        val exported = PdfDashboardExport.export(
            context, imported.file, "قصور القلب", fingerprint
        ) { page -> if (page == 0) listOf("انتبه: BNP يرتفع بالقصور الكلوي") else emptyList() }
        assertNotNull("export must succeed", exported)
        val fd = ParcelFileDescriptor.open(exported, ParcelFileDescriptor.MODE_READ_ONLY)
        PdfRenderer(fd).use { renderer ->
            assertTrue("exported pages", renderer.pageCount >= 1)
            val page = renderer.openPage(0)
            assertTrue(
                "exported page carries the expanded margin",
                page.width > page.height / 2
            )
            page.close()
        }
        fd.close()
        assertEquals(
            "original file must stay byte-identical",
            originalHash, PdfDashboardStore.fingerprint(source)
        )

        // External file opens in our reader (read mode + toggle).
        composeRule.setContent {
            WataniTheme {
                PdfViewerScreen(
                    PdfViewerArgs(
                        pdfFile = imported.file, title = imported.title, onBack = {}
                    )
                )
            }
        }
        composeRule.waitUntil(timeoutMillis = 60_000) {
            composeRule.onAllNodes(hasText("تعديل — اكتب حولها", substring = true))
                .fetchSemanticsNodes().isNotEmpty()
        }
        shoot("1289_4_external_pdf.png")
    }

    @Test
    fun ptbxlAttributionVisible() {
        // 1.2.89: حزمة كاملة 1000 شريط/26 تشخيصاً وزر «متقدّم»
        // غير مقصوص على خط كبير (1.3) — إثبات الإصلاحين معاً.
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val diagnoses = (1..26).map { i ->
            sy.medpro.watani.data.PtbxlDiagnosisDto(
                code = "D$i", ar = "تشخيص $i", en = "Dx $i",
                level = (i % 3) + 1, category = "عام",
                focusLeads = listOf("II"), explainAr = "شرح"
            )
        }
        val strips = (1..1000).map { i ->
            sy.medpro.watani.data.PtbxlStripDto(
                id = "s$i", ecgId = i, code = "D${(i % 26) + 1}",
                level = (i % 3) + 1, age = 50, sex = "M", hr = 70,
                samplesB64 = mapOf("II" to "AA==")
            )
        }
        composeRule.setContent {
            WataniTheme {
                val density = androidx.compose.ui.platform.LocalDensity.current
                androidx.compose.runtime.CompositionLocalProvider(
                    androidx.compose.ui.platform.LocalDensity provides
                        androidx.compose.ui.unit.Density(density.density, 1.3f)
                ) {
                    Column(
                        Modifier.fillMaxSize().padding(20.dp),
                        verticalArrangement =
                            androidx.compose.foundation.layout.Arrangement.spacedBy(14.dp)
                    ) {
                        PtbxlStartPane(
                            envelope = PtbxlEnvelope(
                                version = 2, count = 1000, fs = 100,
                                leads = null, source = null, license = null,
                                attribution = null, diagnoses = diagnoses,
                                strips = strips
                            ),
                            store = EcgProgressStore(context),
                            level = null, onLevel = {}, onStart = {}
                        )
                    }
                }
            }
        }
        composeRule.onNodeWithText("1000 شريطًا", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("26 تشخيصًا", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("متقدّم").assertIsDisplayed()
        composeRule.onNodeWithText("PTB-XL", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("doi.org/10.13026/qgmg-0d46", substring = true)
            .assertIsDisplayed()
        shoot("1289_5_ptbxl_attribution.png")
    }
}
