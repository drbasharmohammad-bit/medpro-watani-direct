package sy.medpro.watani.data

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Build 1.2.56 — layer 2: the Davidson unit JSON contract, field
 * for field as the content pipeline produces it (blocks with
 * box kinds and internal source anchors, exit test, stepped
 * case, cards, terms), plus the index shape.
 */
class DavidsonUnitContractTest {

    private val moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()

    @Test
    fun unitParsesEveryContractField() {
        val json = """
            {
              "id": "ch27-u1", "lang": "en", "chapter": 27,
              "chapterTitle": "Stroke", "bookPages": "1187-1210",
              "blocks": [
                {"type": "heading", "boxKind": null, "title": "Stroke",
                 "text": null, "rows": null,
                 "source": {"chapter": 27, "pages": "1187", "chunks": ["c1"]}},
                {"type": "box", "boxKind": "emergency", "title": "Emergency",
                 "text": "Thrombolyse fast", "rows": [["a", "b"]],
                 "source": {"chapter": 27, "pages": "1190", "chunks": ["c2", "c3"]}}
              ],
              "exit_test": [
                {"stem": "First step?", "options": ["CT", "MRI"], "key": 0,
                 "source_pages": "1191"}
              ],
              "case": {"title": "A case", "steps": [
                {"text": "Patient arrives", "source_pages": "1192",
                 "choices": [{"text": "CT head", "correct": true,
                              "feedback": "Exclude bleed first"}]}
              ]},
              "cards": [{"front": "FAST?", "back": "Face Arm Speech Time"}],
              "terms": [{"en": "Stroke", "ar": "سكتة", "note": "CVA"}]
            }
        """.trimIndent()
        val unit = moshi.adapter(DavidsonUnitDto::class.java).fromJson(json)
        assertNotNull(unit)
        unit!!
        assertEquals("ch27-u1", unit.id)
        assertEquals("en", unit.lang)
        assertEquals(27, unit.chapter)
        assertEquals("Stroke", unit.chapterTitle)
        assertEquals("1187-1210", unit.bookPages)
        assertEquals(2, unit.blocks!!.size)
        assertEquals("emergency", unit.blocks[1].boxKind)
        assertEquals(listOf(listOf("a", "b")), unit.blocks[1].rows)
        assertEquals(listOf("c2", "c3"), unit.blocks[1].source!!.chunks)
        assertEquals(0, unit.exitTest!![0].key)
        assertTrue(unit.case!!.steps!![0].choices!![0].correct!!)
        assertEquals("Face Arm Speech Time", unit.cards!![0].back)
        assertEquals("سكتة", unit.terms!![0].ar)
    }

    @Test
    fun indexParses() {
        val json = """
            {"lang": "ar", "title": "دافيدسون",
             "units": [{"id": "ch27-u1", "chapter": 27,
                        "chapterTitle": "السكتة", "bookPages": "1187-1210"}]}
        """.trimIndent()
        val index = moshi.adapter(DavidsonIndexDto::class.java).fromJson(json)
        assertNotNull(index)
        assertEquals("ar", index!!.lang)
        assertEquals("ch27-u1", index.units!![0].id)
        assertEquals(27, index.units[0].chapter)
    }
}
