package sy.medpro.watani.ratecalc

import android.content.Context
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.io.FileOutputStream
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import sy.medpro.watani.ui.ratecalc.RATE_CALC_PREFS
import sy.medpro.watani.ui.ratecalc.RateCalcScreen
import sy.medpro.watani.ui.theme.ThemeMode
import sy.medpro.watani.ui.theme.WataniTheme

/**
 * 1.2.99 rate-calculator proof: seeded saved inputs (the real
 * persistence path), all four tabs tapped through the real UI,
 * one screenshot each — preparatory marks with practicals, the
 * five/national results, the required national mark, and the
 * offline specialty search over the bundled 2022–2024 limits.
 */
@RunWith(AndroidJUnit4::class)
class RateCalcProofTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun shoot(name: String) {
        composeRule.waitForIdle()
        Thread.sleep(700)
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val bitmap = instrumentation.uiAutomation.takeScreenshot()
        val dir = instrumentation.targetContext.getExternalFilesDir(null)
        val target = File(dir, name)
        FileOutputStream(target).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        assertTrue("blank shot $name", target.length() > 5_000)
    }

    @Test
    fun fourTabsWithSeededInputs() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val editor = context.getSharedPreferences(RATE_CALC_PREFS, Context.MODE_PRIVATE).edit()
        editor.clear()
        // تحضيرية كاملة: نظري 84 وعملي 26 للمواد العملية، 88 للباقي
        for (i in 0 until 10) {
            editor.putString("y0_m$i", if (i < 5) "84" else "88")
            if (i < 5) editor.putString("y0_p$i", "26")
        }
        listOf("82.5", "84.1", "83.7", "85.2").forEachIndexed { i, value ->
            editor.putString("year_avg_${i + 1}", value)
        }
        editor.putString("national_mark", "88")
        editor.putString("desired_diff", "87")
        editor.putString("spec_mark", "85.5")
        editor.commit()

        composeRule.setContent {
            WataniTheme(mode = ThemeMode.LIGHT) { RateCalcScreen(onBack = {}) }
        }
        composeRule.onNodeWithText("السنة التحضيرية").assertIsDisplayed()
        shoot("ratecalc_1_years.png")

        composeRule.onNodeWithText("الخمس والوطني").performClick()
        composeRule.onNodeWithText("معدل الخمس سنين").assertIsDisplayed()
        shoot("ratecalc_2_five_national.png")

        composeRule.onNodeWithText("العلامة المطلوبة").performClick()
        composeRule.onNodeWithText("كم تحتاج في الوطني؟").assertIsDisplayed()
        shoot("ratecalc_3_required.png")

        // The 4th tab chip sits off-screen in the scrollable chip
        // row — scroll it into view before tapping.
        composeRule.onNode(hasScrollAction())
            .performScrollToNode(hasText("الاختصاصات"))
        composeRule.onNodeWithText("الاختصاصات").performClick()
        composeRule.onNodeWithText("ابحث باسم الاختصاص").assertIsDisplayed()
        shoot("ratecalc_4_specialties.png")
    }
}
