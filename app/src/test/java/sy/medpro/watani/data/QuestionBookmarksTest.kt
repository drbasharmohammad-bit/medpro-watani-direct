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
import sy.medpro.watani.ui.quiz.QuestionFeedbackContext
import sy.medpro.watani.ui.quiz.buildSavedQuestion

/**
 * 1.2.76 — save / bookmark a question: the local-only store
 * (same privacy rule as the notes). A saved question carries
 * its full re-askable payload, so the saved list always opens.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class QuestionBookmarksTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before
    fun clearStore() {
        // Guest prefs (no signed-in user under Robolectric) — the
        // store under test reads exactly this file.
        context.getSharedPreferences("watani_saved_questions", Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    private fun store() = SavedQuestionsStore(context)

    private fun feedback(key: String) = QuestionFeedbackContext(
        questionKey = key,
        questionId = "NAT-TST-0001",
        sourcePath = "questions/الأذنية.json",
        subject = "الأذنية",
        title = "الأذنية",
        questionTextSnippet = "فيما يخص نقص السمع"
    )

    private fun question() = QuestionDto(
        id = "NAT-TST-0001",
        text = "فيما يخص نقص السمع الحسي العصبي المفاجئ، أي مما يلي صحيح؟",
        options = listOf("أ", "ب", "ج", "د"),
        optionLabels = null,
        correct = 1,
        correctIndices = null,
        explanation = "الشرح هنا.",
        whyCorrect = "لأن ب صحيحة.",
        whyWrong = mapOf("0" to "أ خطأ.", "2" to "ج خطأ."),
        summary = "الخلاصة.",
        zubda = "الزبدة.",
        years = null,
        source = null,
        session = null,
        topics = null,
        free = null,
        qid = null
    )

    @Test
    fun buildSavedQuestionCarriesFullPayload() {
        val built = buildSavedQuestion(question(), feedback("q-1"), ltr = false)!!
        assertEquals("q-1", built.key)
        assertEquals("NAT-TST-0001", built.questionId)
        assertEquals("الأذنية", built.subject)
        assertEquals("فيما يخص نقص السمع الحسي العصبي المفاجئ، أي مما يلي صحيح؟", built.stem)
        assertEquals(listOf("أ", "ب", "ج", "د"), built.options)
        assertEquals(listOf(1), built.correctIndices)
        assertEquals("الشرح هنا.", built.explanation)
        assertEquals("لأن ب صحيحة.", built.whyCorrect)
        assertEquals("الخلاصة.", built.summary)
        assertEquals("الزبدة.", built.zubda)
        assertFalse(built.ltr)
    }

    @Test
    fun buildSavedQuestionReturnsNullWithoutKeyOrStem() {
        assertNull(buildSavedQuestion(question().copy(text = "  "), feedback("q-1"), false))
        assertNull(buildSavedQuestion(question(), feedback("   "), false))
    }

    @Test
    fun toDtoRoundTripKeepsGrading() {
        val built = buildSavedQuestion(question(), feedback("q-1"), ltr = false)!!
        val dto = built.toDto()
        assertEquals(listOf(1), getCorrectIndices(dto, dto.options))
        assertEquals("فيما يخص نقص السمع الحسي العصبي المفاجئ، أي مما يلي صحيح؟", dto.text)
        assertEquals("الشرح هنا.", dto.explanation)
    }

    @Test
    fun saveGetToggleDeleteEndToEnd() {
        val entry = buildSavedQuestion(question(), feedback("q-1"), false)!!
        assertFalse(store().hasSaved("q-1"))
        assertTrue(store().toggle(entry))
        assertTrue(store().hasSaved("q-1"))
        assertEquals("q-1", store().get("q-1")!!.key)
        assertFalse(store().toggle(entry))
        assertFalse(store().hasSaved("q-1"))
        assertFalse(store().delete("q-1"))
    }

    @Test
    fun saveReplacesPreviousEntryForSameQuestion() {
        val first = buildSavedQuestion(question(), feedback("q-1"), false)!!
        store().save(first)
        Thread.sleep(5)
        val second = buildSavedQuestion(question().copy(text = "نص جديد"), feedback("q-1"), false)!!
        store().save(second)
        assertEquals(1, store().list().size)
        assertEquals("نص جديد", store().get("q-1")!!.stem)
    }

    @Test
    fun listIsNewestFirst() {
        store().save(buildSavedQuestion(question(), feedback("q-1"), false)!!)
        Thread.sleep(5)
        store().save(buildSavedQuestion(question(), feedback("q-2"), false)!!)
        assertEquals(listOf("q-2", "q-1"), store().list().map { it.key })
    }

    @Test
    fun nullOptionElementBecomesEmptyStringNeverDropped() {
        // The real injection path (as in CrashFixes1275Test):
        // Moshi parses the JSON exactly as the app does, and the
        // null survives into the DTO.
        val moshi = com.squareup.moshi.Moshi.Builder()
            .add(com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory()).build()
        val dto = moshi.adapter(QuestionDto::class.java).fromJson(
            """{"id":"NAT-TST-0001","text":"سؤال؟","options":["أ",null,"ج"],"correct":2,"explanation":"e"}"""
        ) ?: error("test JSON must parse")
        val built = buildSavedQuestion(dto, feedback("q-1"), false)!!
        assertEquals(listOf("أ", "", "ج"), built.options)
        // The correct index still points at the same position.
        assertEquals(listOf(2), built.correctIndices)
    }

    @Test
    fun corruptStoredRowsAreSkippedInsteadOfCrashing() {
        val good = buildSavedQuestion(question(), feedback("q-1"), false)!!
        val raw = JSONArray()
            .put(JSONObject().put("key", "").put("stem", ""))
            .put(good.toJson())
            .put("a string, not an object")
        context.getSharedPreferences("watani_saved_questions", Context.MODE_PRIVATE)
            .edit().putString("entries_json", raw.toString()).commit()
        val loaded = store().load()
        assertEquals(1, loaded.size)
        assertEquals("q-1", loaded[0].key)
    }

    @Test
    fun corruptStoredJsonLoadsEmptyInsteadOfCrashing() {
        context.getSharedPreferences("watani_saved_questions", Context.MODE_PRIVATE)
            .edit().putString("entries_json", "not json at all").commit()
        assertEquals(emptyList<SavedQuestion>(), store().load())
    }

    @Test
    fun fromJsonRejectsRowsWithoutKeyOrStem() {
        assertNull(SavedQuestion.fromJson(JSONObject().put("stem", "نص")))
        assertNull(SavedQuestion.fromJson(JSONObject().put("key", "q-1")))
        assertNull(SavedQuestion.fromJson(JSONObject()))
    }

    @Test
    fun toJsonRoundTripPreservesAllFields() {
        val original = buildSavedQuestion(question(), feedback("q-7"), ltr = true)!!
        val restored = SavedQuestion.fromJson(original.toJson())!!
        assertEquals(original.key, restored.key)
        assertEquals(original.questionId, restored.questionId)
        assertEquals(original.sourcePath, restored.sourcePath)
        assertEquals(original.subject, restored.subject)
        assertEquals(original.title, restored.title)
        assertEquals(original.stem, restored.stem)
        assertEquals(original.options, restored.options)
        assertEquals(original.correctIndices, restored.correctIndices)
        assertEquals(original.explanation, restored.explanation)
        assertEquals(original.whyCorrect, restored.whyCorrect)
        assertEquals(original.whyWrong, restored.whyWrong)
        assertEquals(original.summary, restored.summary)
        assertEquals(original.zubda, restored.zubda)
        assertTrue(restored.ltr)
        assertEquals(original.savedAt, restored.savedAt)
    }
}
