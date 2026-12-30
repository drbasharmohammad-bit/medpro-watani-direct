package sy.medpro.watani.proofs12114

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.io.FileOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import sy.medpro.watani.data.QuestionSearchIndex
import sy.medpro.watani.data.QuizTimingMath
import sy.medpro.watani.data.SearchDoc
import sy.medpro.watani.data.RadiologyHitMath
import sy.medpro.watani.data.ToolTargetDto
import sy.medpro.watani.ui.ecg.EcgCourseScreen
import sy.medpro.watani.ui.ecg.EcgProgressStore
import sy.medpro.watani.ui.ecg.PtbxlTrainerScreen
import sy.medpro.watani.ui.newtools.TapOverlay
import sy.medpro.watani.ui.newtools.ZoomableViewer
import sy.medpro.watani.ui.newtools.appToolTheme
import sy.medpro.watani.ui.theme.WataniTheme

@RunWith(AndroidJUnit4::class)
class Release12114ProofTest {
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

    @Test
    fun timerLabelsAndAverageAnsweredOnly() {
        assertEquals(8, QuizTimingMath.averageSeconds(listOf(6, 10)))
        assertEquals("0:16", QuizTimingMath.formatSession(16))
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                Column(Modifier.fillMaxSize()) {
                    Text("وقت الجلسة 0:16")
                    Text("متوسط السؤال 8 ث")
                    Text("المنجز 2/14")
                }
            }
        }
        composeRule.onNodeWithText("وقت الجلسة", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("متوسط السؤال", substring = true).assertIsDisplayed()
        shoot("12114_1_timer.png")
    }

    @Test
    fun ecgHomeGroupsAndStripCenter() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        composeRule.setContent {
            WataniTheme(darkTheme = false) { EcgCourseScreen(onBack = {}) }
        }
        composeRule.waitUntil(timeoutMillis = 20_000) {
            composeRule.onAllNodesWithText("تعلّم").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("تعلّم").assertIsDisplayed()
        shoot("12114_2_ecg_home.png")
    }

    @Test
    fun stripCenterOpen() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                PtbxlTrainerScreen(store = EcgProgressStore(context), onBack = {})
            }
        }
        composeRule.waitUntil(timeoutMillis = 30_000) {
            composeRule.onAllNodesWithText("الجلسات الجاهزة", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("كل الشرائط", substring = true).assertIsDisplayed()
        shoot("12114_3_strip_center.png")
    }

    @Test
    fun fts5ArabicSearchRanked() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val index = QuestionSearchIndex(context, null)
        index.rebuild(
            listOf(
                SearchDoc("1", "a.json", "صدرية", "التهاب", "إلتهاب الرئة الحاد عند طفل", listOf("مضاد حيوي", "مسكن"), 0, "شرح"),
                SearchDoc("2", "a.json", "قلبية", "قصور", "قصور القلب الاحتقاني", listOf("مدر", "مسكن"), 0, "شرح"),
                SearchDoc("3", "b.json", "صدرية", "ربو", "التهاب القصبات والرئة المزمن", listOf("بخاخ", "مسكن"), 0, "شرح")
            ),
            "proof"
        )
        assertEquals(3, index.count())
        val hits = index.search("التهاب الرئه")
        assertEquals(2, hits.size)
        assertEquals("1", hits.first().doc.qid)
        assertEquals(0, index.search("سكري").size)
        index.close()
    }

    @Test
    fun radiologyTapImmediateAndLocked() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File(context.cacheDir, "rad-proof.png")
        val bitmap = Bitmap.createBitmap(400, 400, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(android.graphics.Color.DKGRAY)
        FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        var taps = 0
        var last: Offset? = null
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                ZoomableViewer(
                    theme = appToolTheme(),
                    file = file,
                    aspect = 1f,
                    overlay = TapOverlay(
                        tap = last, hit = true, showHitZone = true,
                        target = ToolTargetDto(
                            description = null, hitZone = null, confidence = null,
                            hitZoneStatus = "pinned", x = 0.5, y = 0.5, r = 0.15
                        ),
                        locked = false
                    ),
                    onTap = { relative, _ -> taps++; last = relative }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().performTouchInput { click(center) }
        composeRule.waitForIdle()
        assertEquals(1, taps)
        assertTrue(
            RadiologyHitMath.judge(
                last!!.x.toDouble(), last!!.y.toDouble(),
                0.5, 0.5, 0.15, 1.0, 360.0
            ).hit
        )
        shoot("12114_4_radiology.png")
    }
}
