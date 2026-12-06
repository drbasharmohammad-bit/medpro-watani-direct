package sy.medpro.watani.ui.library

import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import sy.medpro.watani.data.WordBox

/**
 * Highlight export (1.2.75, P1-2): the exact shared wording of
 * the text form — header, one block per highlight sorted by page,
 * colour label and note — and the JSON form through the reader's
 * own adapter (null adapter = no JSON, the caller falls back to
 * the text form).
 */
class ReaderHighlightExportTest {

    private val moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()

    private fun highlight(page: Int, text: String, color: String? = null, note: String? = null) =
        TextHighlightDto(
            page = page,
            rects = listOf(WordBox(text = text, x0 = 0f, y0 = 0f, x1 = 0.1f, y1 = 0.05f)),
            text = text,
            color = color,
            note = note
        )

    @Test
    fun textFormSortsByPageAndShowsColourAndNote() {
        val text = ReaderHighlightExport.formatText(
            "كتاب القلب",
            listOf(
                highlight(4, "قصور القلب", color = "blue", note = "سؤال امتحان متكرر"),
                highlight(1, "تعريف")
            )
        )
        assertTrue(text.startsWith("تظليلاتي من كتاب: كتاب القلب\nعدد التظليلات: 2"))
        // Page 2 sorts before page 5, whatever the input order.
        assertTrue(text.indexOf("— الصفحة 2") < text.indexOf("— الصفحة 5"))
        assertTrue(text.contains("— الصفحة 5 • سؤال امتحان"))
        assertTrue(text.contains("ملاحظتي: سؤال امتحان متكرر"))
        // A highlight without colour or note shows the default
        // label and no note line.
        assertTrue(text.contains("— الصفحة 2 • مهم"))
        assertEquals(1, text.split("ملاحظتي:").size - 1)
    }

    @Test
    fun textFormOfEmptyListIsHeaderOnly() {
        val text = ReaderHighlightExport.formatText("كتاب", emptyList())
        assertEquals("تظليلاتي من كتاب: كتاب\nعدد التظليلات: 0", text)
    }

    @Test
    fun jsonFormUsesTheReaderAdapterAndRoundTrips() {
        val highlights = listOf(
            highlight(4, "قصور القلب", color = "blue", note = "سؤال امتحان متكرر")
        )
        val adapter = moshi.adapter<List<TextHighlightDto>>(
            Types.newParameterizedType(List::class.java, TextHighlightDto::class.java)
        )
        val json = ReaderHighlightExport.formatJson(adapter, highlights)
        assertEquals(highlights, adapter.fromJson(json!!))
        assertTrue(json.contains("سؤال امتحان متكرر"))
    }

    @Test
    fun jsonFormWithNullAdapterIsNull() {
        assertNull(ReaderHighlightExport.formatJson(null, listOf(highlight(0, "x"))))
    }
}
