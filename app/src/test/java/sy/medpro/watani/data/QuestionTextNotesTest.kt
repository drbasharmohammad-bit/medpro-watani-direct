package sy.medpro.watani.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 1.2.76 — the written note on a question: local-only store
 * (same privacy rule as the voice note). A note is one row per
 * question, max 500 characters, never leaves the device.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class QuestionTextNotesTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before
    fun clearStore() {
        // Guest prefs (no signed-in user under Robolectric) — the
        // store under test reads exactly this file.
        context.getSharedPreferences("watani_text_notes", Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    private fun store() = TextNoteStore(context)

    private fun note(key: String, text: String) =
        buildTextNote(
            target = TextNoteTarget(
                questionKey = key,
                questionId = "NAT-TST-0001",
                sourcePath = "questions/الأذنية.json",
                subject = "الأذنية",
                title = "الأذنية"
            ),
            text = text
        )

    @Test
    fun saveAndGetRoundTrip() {
        val saved = note("q-1", "تذكير: الخيار ب هو الصحيح")!!
        store().save(saved)
        val got = store().get("q-1")
        assertNotNull(got)
        assertEquals("تذكير: الخيار ب هو الصحيح", got!!.text)
        assertEquals("NAT-TST-0001", got.questionId)
        assertTrue(store().hasNote("q-1"))
    }

    @Test
    fun saveReplacesPreviousNoteForSameQuestion() {
        store().save(note("q-1", "الأولى")!!)
        store().save(note("q-1", "الثانية")!!)
        assertEquals(1, store().list().size)
        assertEquals("الثانية", store().get("q-1")!!.text)
    }

    @Test
    fun deleteRemovesNoteAndReportsPresence() {
        store().save(note("q-1", "نص")!!)
        assertTrue(store().delete("q-1"))
        assertFalse(store().hasNote("q-1"))
        assertNull(store().get("q-1"))
        assertFalse(store().delete("q-1"))
    }

    @Test
    fun listIsNewestFirstAndIsolatedPerQuestion() {
        store().save(note("q-1", "أول")!!)
        Thread.sleep(5)
        store().save(note("q-2", "ثانٍ")!!)
        val list = store().list()
        assertEquals(listOf("q-2", "q-1"), list.map { it.questionKey })
        assertEquals("ثانٍ", store().get("q-2")!!.text)
    }

    @Test
    fun blankTextBuildsNothing() {
        assertNull(note("q-1", "   "))
        assertNull(note("q-1", ""))
    }

    @Test
    fun blankKeyBuildsNothing() {
        assertNull(note("  ", "نص"))
    }

    @Test
    fun overlongTextIsCappedAt500() {
        val built = note("q-1", "أ".repeat(600))!!
        assertEquals(TEXT_NOTE_MAX_CHARS, built.text.length)
        assertEquals("أ".repeat(TEXT_NOTE_MAX_CHARS), built.text)
    }

    @Test
    fun fromJsonRejectsRowsWithoutKeyOrText() {
        assertNull(TextNote.fromJson(JSONObject().put("text", "نص")))
        assertNull(TextNote.fromJson(JSONObject().put("questionKey", "q-1")))
        assertNull(TextNote.fromJson(JSONObject()))
    }

    @Test
    fun corruptStoredJsonLoadsEmptyInsteadOfCrashing() {
        context.getSharedPreferences("watani_text_notes", Context.MODE_PRIVATE)
            .edit().putString("notes_json", "not json at all").commit()
        assertEquals(emptyList<TextNote>(), store().load())
        context.getSharedPreferences("watani_text_notes", Context.MODE_PRIVATE)
            .edit().putString("notes_json", JSONArray().put("a string, not an object").toString()).commit()
        assertEquals(emptyList<TextNote>(), store().load())
    }

    @Test
    fun toJsonRoundTripPreservesAllFields() {
        val original = note("q-9", "ملاحظة")!!
        val restored = TextNote.fromJson(original.toJson())!!
        assertEquals(original.questionKey, restored.questionKey)
        assertEquals(original.questionId, restored.questionId)
        assertEquals(original.sourcePath, restored.sourcePath)
        assertEquals(original.subject, restored.subject)
        assertEquals(original.title, restored.title)
        assertEquals(original.text, restored.text)
        assertEquals(original.updatedAt, restored.updatedAt)
    }
}
