package sy.medpro.watani.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.font.PDType0Font
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.text.PDFTextStripper
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import sy.medpro.watani.R
import java.io.ByteArrayOutputStream

/**
 * 1.2.70 Z3: the packaging strip removes ONLY the CJK CMap
 * collections from PDFBox's resources (see the androidResources
 * ignoreAssetsPattern in app/build.gradle.kts). This test is the behavioural half of
 * that item: PDFBox text extraction — the reader's fallback text
 * layer — still works for the two scripts this app actually
 * serves, Latin and Arabic, using fonts the app itself bundles.
 * (The CJK collections are never resolved by Identity/Latin
 * encodings; a failure here would mean the strip list reached
 * beyond CJK.)
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PdfBoxNonCjkExtractionTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun latinTextExtractsWithPdfBox() {
        PDFBoxResourceLoader.init(context)
        val text = extract(buildPdf { doc, page ->
            val font = PDType1Font.HELVETICA
            PDPageContentStream(doc, page).use { cs ->
                cs.beginText()
                cs.setFont(font, 14f)
                cs.newLineAtOffset(72f, 720f)
                cs.showText("Heart failure guideline")
                cs.endText()
            }
        })
        assertTrue("latin extraction lost: '$text'", text.contains("Heart failure"))
    }

    @Test
    fun arabicTextExtractsWithPdfBox() {
        PDFBoxResourceLoader.init(context)
        val text = extract(buildPdf { doc, page ->
            val fontStream = context.resources.openRawResource(R.font.noto_sans_arabic_regular)
            val font = PDType0Font.load(doc, fontStream)
            PDPageContentStream(doc, page).use { cs ->
                cs.beginText()
                cs.setFont(font, 20f)
                cs.newLineAtOffset(420f, 720f)
                cs.showText("القلب")
                cs.endText()
            }
        })
        // Extraction order of an RTL run depends on the stripper's
        // position sort; either reading of the word proves the
        // Arabic glyphs + ToUnicode resolved end to end.
        val normalized = PdfTextEngine.normalize(text)
        assertTrue(
            "arabic extraction lost: '$text'",
            normalized.contains("القلب") || normalized.contains("بلق")
        )
    }

    private fun buildPdf(draw: (PDDocument, PDPage) -> Unit): ByteArray {
        val doc = PDDocument()
        val page = PDPage()
        doc.addPage(page)
        draw(doc, page)
        val out = ByteArrayOutputStream()
        doc.save(out)
        doc.close()
        return out.toByteArray()
    }

    private fun extract(bytes: ByteArray): String {
        val doc = PDDocument.load(bytes)
        val text = PDFTextStripper().getText(doc)
        doc.close()
        return text
    }
}
