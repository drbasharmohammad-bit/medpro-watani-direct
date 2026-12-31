package sy.medpro.watani.proofs12115

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import sy.medpro.watani.ui.drawer.LabsAndAbgScreen
import sy.medpro.watani.ui.ecg.EcgCourseScreen
import sy.medpro.watani.ui.home.DamascusImportantScreen
import sy.medpro.watani.ui.ratecalc.RateCalcScreen
import sy.medpro.watani.ui.theme.WataniTheme

/**
 * إثبات 1.2.115 على محاكي حقيقي: رجوع النظام خطوة خطوة
 * داخل تخطيط القلب (جلسة ← مركز جلسات ← رئيسية الكورس)،
 * وأسئلة دمشق الهامة (مادة موسّعة تُطوى قبل الخروج)،
 * وتبويبات المجموعات وحاسبة المعدل. الخروج للمستدعي مرة
 * واحدة عند الجذر فقط — لا قفز للرئيسية.
 */
@RunWith(AndroidJUnit4::class)
class Release12115ProofTest {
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

    private fun scrollToText(text: String) {
        composeRule.onNode(hasScrollAction())
            .performScrollToNode(hasText(text, substring = true))
        composeRule.waitForIdle()
    }

    @Test
    fun ecgSessionBacksStepByStep() {
        val exits = AtomicInteger(0)
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                EcgCourseScreen(onBack = { exits.incrementAndGet() })
            }
        }
        composeRule.waitUntil(timeoutMillis = 30_000) {
            composeRule.onAllNodesWithText("بنك الشرائط الحقيقية")
                .fetchSemanticsNodes().isNotEmpty()
        }
        scrollToText("بنك الشرائط الحقيقية")
        composeRule.onNodeWithText("بنك الشرائط الحقيقية").performClick()
        composeRule.waitUntil(timeoutMillis = 30_000) {
            composeRule.onAllNodesWithText("ابدأ جلسة", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        shoot("12115_1_strip_center.png")
        scrollToText("ابدأ جلسة")
        composeRule.onNodeWithText("ابدأ جلسة", substring = true)
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("ما التشخيص الأقرب لهذا الشريط؟")
            .assertIsDisplayed()
        shoot("12115_2_strip_session.png")

        pressSystemBack()
        assertEquals(0, exits.get())
        composeRule.onNodeWithText("بنك الشرائط الحقيقية").assertIsDisplayed()
        composeRule.onNodeWithText("ما التشخيص الأقرب لهذا الشريط؟")
            .assertDoesNotExist()

        pressSystemBack()
        assertEquals(0, exits.get())
        composeRule.onNodeWithText("كورس القلب المصغّر").assertIsDisplayed()
        shoot("12115_3_ecg_home.png")

        pressSystemBack()
        assertEquals(1, exits.get())
    }

    @Test
    fun damascusImportantFoldsBeforeExit() {
        val exits = AtomicInteger(0)
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                // معالج جذر الهيكل: يحاكي BackNavHost بالتطبيق
                // (سحب الشاشة التفصيلية عند جذر القسم).
                androidx.activity.compose.BackHandler {
                    exits.incrementAndGet()
                }
                DamascusImportantScreen(
                    onSubjectTopicClick = { _, _ -> },
                    onBack = { exits.incrementAndGet() }
                )
            }
        }
        composeRule.waitUntil(timeoutMillis = 30_000) {
            composeRule.onAllNodesWithText("جراحة الأطفال")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("جراحة الأطفال").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("كل أسئلة المادة").assertIsDisplayed()
        shoot("12115_4_damascus_expanded.png")

        pressSystemBack()
        assertEquals(0, exits.get())
        composeRule.onNodeWithText("كل أسئلة المادة").assertDoesNotExist()
        composeRule.onNodeWithText("جراحة الأطفال").assertIsDisplayed()

        pressSystemBack()
        assertEquals(1, exits.get())
    }

    @Test
    fun groupedLabsAndRateCalcTabsBackStepByStep() {
        val exits = AtomicInteger(0)
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                LabsAndAbgScreen(onBack = { exits.incrementAndGet() })
            }
        }
        composeRule.onNodeWithText("مختبر القيم المخبرية").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(
            "مختبر القيم المخبرية والتحاليل (Lab Values)"
        ).assertIsDisplayed()
        pressSystemBack()
        assertEquals(0, exits.get())
        composeRule.onNodeWithText(
            "مختبر غازات الدم والشوارد (ABG Interpreter)"
        ).assertIsDisplayed()
        pressSystemBack()
        assertEquals(1, exits.get())
    }

    @Test
    fun rateCalcTabBacksToPreviousTab() {
        val exits = AtomicInteger(0)
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                androidx.activity.compose.BackHandler {
                    exits.incrementAndGet()
                }
                RateCalcScreen(onBack = { exits.incrementAndGet() })
            }
        }
        composeRule.onNodeWithText("معدل السنوات").assertIsSelected()
        composeRule.onNodeWithText("الاختصاصات")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("الاختصاصات").assertIsSelected()
        shoot("12115_5_ratecalc_tab.png")
        pressSystemBack()
        assertEquals(0, exits.get())
        composeRule.onNodeWithText("معدل السنوات").assertIsSelected()
        pressSystemBack()
        assertEquals(1, exits.get())
    }
}
