package sy.medpro.watani.proofs12119

import android.content.Context
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import sy.medpro.watani.data.SavedQuestion
import sy.medpro.watani.data.QuestionSearchIndex
import sy.medpro.watani.data.SavedQuestionsStore
import sy.medpro.watani.data.SearchDoc
import sy.medpro.watani.ui.drawer.FavoritesScreen
import sy.medpro.watani.ui.theme.WataniTheme

/**
 * إثبات 1.2.119 على محاكي حقيقي: «المفضلة» تعرض السؤال
 * بنصه لا بمعرفه الخام، والنقرة تفتحه بخياراته، ورجوع
 * النظام يعود للقائمة خطوة واحدة، والحذف يفرغها. قبل
 * الإصلاح كان الصف نصاً خاماً غير قابل للنقر أصلاً.
 */
@RunWith(AndroidJUnit4::class)
class Release12119ProofTest {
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

    private fun pressSystemBack() {
        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()
    }

    @Test
    fun favoritesRowOpensQuestionAndBacksToList() {
        val context = InstrumentationRegistry.getInstrumentation()
            .targetContext
        val stem = "ما أشيع سبب لالتهاب الأذن الوسطى الحاد عند الأطفال؟"
        // Seed exactly what the heart writes: fav_list key plus
        // the full payload in the favorites store.
        context.getSharedPreferences("watani_favorites", Context.MODE_PRIVATE)
            .edit().clear()
            .putStringSet("fav_list", setOf("NAT-FAV-0001")).commit()
        val store = SavedQuestionsStore.favorites(context)
        store.list().forEach { store.delete(it.key) }
        store.save(
            SavedQuestion(
                key = "NAT-FAV-0001",
                questionId = "NAT-FAV-0001",
                sourcePath = "questions/الأذنية.json",
                subject = "الأذنية",
                title = "الأذنية",
                stem = stem,
                options = listOf("المكورات الرئوية", "الفيروسات", "الفطريات"),
                correctIndices = listOf(0),
                explanation = "المكورات الرئوية هي الأشيع.",
                whyCorrect = null,
                whyWrong = null,
                summary = null,
                zubda = null,
                ltr = false,
                savedAt = System.currentTimeMillis()
            )
        )

        val exits = AtomicInteger(0)
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                FavoritesScreen(onBack = { exits.incrementAndGet() })
            }
        }
        composeRule.waitUntil(timeoutMillis = 30_000) {
            composeRule.onAllNodesWithText(stem, substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        // The raw id is never the row label.
        composeRule.onNodeWithText("NAT-FAV-0001").assertDoesNotExist()
        shoot("12119_1_favorites_list.png")

        composeRule.onNodeWithText(stem, substring = true).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("المكورات الرئوية").assertIsDisplayed()
        composeRule.onNodeWithText("الفيروسات").assertIsDisplayed()
        shoot("12119_2_favorite_open.png")

        pressSystemBack()
        assertEquals(0, exits.get())
        composeRule.onNodeWithText(stem, substring = true)
            .assertIsDisplayed()

        // Delete empties the list and the payload store.
        composeRule.onNodeWithContentDescription("إلغاء الحفظ")
            .performClick()
        composeRule.waitForIdle()
        assertTrue(
            composeRule.onAllNodesWithText(stem, substring = true)
                .fetchSemanticsNodes().isEmpty()
        )
        assertTrue(SavedQuestionsStore.favorites(context).list().isEmpty())
        shoot("12119_3_favorites_empty.png")
    }

    @Test
    fun legacyKeyResolvesByIdAndByStem() {
        val context = InstrumentationRegistry.getInstrumentation()
            .targetContext
        val stem = "ما أشيع سبب لالتهاب الأذن الوسطى الحاد عند الأطفال؟"
        val index = QuestionSearchIndex(context, dbName = null)
        try {
            index.rebuild(
                listOf(
                    SearchDoc(
                        qid = "NAT-FAV-0001",
                        sectionPath = "questions/الأذنية.json",
                        subject = "الأذنية",
                        topic = "التهاب الأذن",
                        text = stem,
                        options = listOf("المكورات الرئوية", "الفيروسات"),
                        correctIndex = 0,
                        explanation = "المكورات الرئوية هي الأشيع."
                    )
                ),
                fingerprint = "fav119"
            )
            assertEquals(stem, index.findByQidOrText("NAT-FAV-0001")?.text)
            assertEquals("NAT-FAV-0001", index.findByQidOrText(stem)?.qid)
            assertEquals(null, index.findByQidOrText("NAT-UNKNOWN-9"))
            assertEquals(null, index.findByQidOrText("  "))
        } finally {
            index.close()
        }
    }
}
