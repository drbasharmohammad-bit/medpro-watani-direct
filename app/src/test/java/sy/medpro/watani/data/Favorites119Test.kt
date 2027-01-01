package sy.medpro.watani.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import sy.medpro.watani.ui.quiz.buildFavoriteQuestion
import sy.medpro.watani.ui.quiz.syncFavoritePayload

/**
 * 1.2.119 — «المفضلة» end to end: the heart stores the full
 * question payload in its own per-account file (separate from
 * «أسئلتي المحفوظة»), removal deletes it, it survives a fresh
 * store instance (reopen), and legacy heart keys resolve
 * against the offline index by id or by exact stem.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Favorites119Test {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before
    fun clearStores() {
        listOf("watani_favorite_questions", "watani_saved_questions")
            .forEach { name ->
                context.getSharedPreferences(name, Context.MODE_PRIVATE)
                    .edit().clear().commit()
            }
    }

    private fun question() = QuestionDto(
        id = "NAT-FAV-0001",
        text = "ما أشيع سبب لالتهاب الأذن الوسطى الحاد عند الأطفال؟",
        options = listOf("المكورات الرئوية", "الفيروسات", "الفطريات", "الطفيليات"),
        optionLabels = null,
        correct = 0,
        correctIndices = null,
        explanation = "المكورات الرئوية هي الأشيع.",
        whyCorrect = null,
        whyWrong = null,
        summary = null,
        zubda = null,
        years = null,
        source = null,
        session = null,
        topics = null,
        free = null,
        qid = null
    )

    @Test
    fun heartPayloadSavesReopensAndDeletes() {
        val store = SavedQuestionsStore.favorites(context)
        assertTrue(store.list().isEmpty())

        syncFavoritePayload(
            context, question(), null, "الأذنية",
            favKey = "NAT-FAV-0001", isFavoriteAfterToggle = true
        )

        // A fresh store instance is the reopen: payload persists.
        val reopened = SavedQuestionsStore.favorites(context)
        assertEquals(1, reopened.list().size)
        val entry = reopened.list().first()
        assertEquals("NAT-FAV-0001", entry.key)
        assertEquals(question().text, entry.stem)
        assertEquals(question().options, entry.options)
        assertEquals(listOf(0), entry.correctIndices)
        assertEquals("المكورات الرئوية هي الأشيع.", entry.explanation)

        // Favorites never leak into «أسئلتي المحفوظة».
        assertTrue(SavedQuestionsStore(context).list().isEmpty())

        syncFavoritePayload(
            context, question(), null, "الأذنية",
            favKey = "NAT-FAV-0001", isFavoriteAfterToggle = false
        )
        assertTrue(SavedQuestionsStore.favorites(context).list().isEmpty())
    }

    @Test
    fun buildFavoriteQuestionKeysPayloadByHeartKey() {
        val built = buildFavoriteQuestion(
            question(), null, "الأذنية", favKey = "NAT-FAV-0001"
        )!!
        assertEquals("NAT-FAV-0001", built.key)
        assertEquals("NAT-FAV-0001", built.questionId)
        assertFalse(built.ltr)
        assertNull(
            buildFavoriteQuestion(
                question().copy(text = "  "), null, "الأذنية", "NAT-FAV-0001"
            )
        )
    }

    @Test
    fun legacyKeyResolvesByIdAndByStem() {
        val index = QuestionSearchIndex(context, dbName = null)
        try {
            index.rebuild(
                listOf(
                    SearchDoc(
                        qid = "NAT-FAV-0001",
                        sectionPath = "questions/الأذنية.json",
                        subject = "الأذنية",
                        topic = "التهاب الأذن",
                        text = question().text!!,
                        options = question().options!!,
                        correctIndex = 0,
                        explanation = "المكورات الرئوية هي الأشيع."
                    )
                ),
                fingerprint = "fav119"
            )
            val byId = index.findByQidOrText("NAT-FAV-0001")
            assertEquals(question().text, byId?.text)
            val byStem = index.findByQidOrText(question().text!!)
            assertEquals("NAT-FAV-0001", byStem?.qid)
            assertNull(index.findByQidOrText("NAT-UNKNOWN-9"))
            assertNull(index.findByQidOrText("  "))
        } finally {
            index.close()
        }
    }
}
