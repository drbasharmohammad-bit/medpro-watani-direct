package sy.medpro.watani.ratecalc

import android.content.Context
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performClick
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
 * persistence path), all five tabs tapped through the real UI,
 * one screenshot each — preparatory marks with practicals, the
 * five/national results, the required national mark, and the
 * the graduation/unified-admission tab, and the offline specialty search over the bundled 2022–2026 limits.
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
    fun fiveTabsWithSeededInputs() {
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
        editor.putString("spec_mark", "86.850")
        editor.putString("spec_query", "قلبية")
        editor.putString("grad_prac", "25")
        editor.putString("grad_jan1", "80")
        editor.putString("grad_jan2", "90")
        editor.putString("grad_may1", "90")
        editor.putString("grad_may2", "90")
        editor.commit()

        composeRule.setContent {
            WataniTheme(mode = ThemeMode.LIGHT) { RateCalcScreen(onBack = {}) }
        }
        composeRule.onNodeWithText("السنة التحضيرية").assertIsDisplayed()
        // تحضيرية: ceil(0.7×84+26)=85 ×5 و88 ×5 ← 86.500
        composeRule.onNodeWithText("86.500").performScrollTo().assertIsDisplayed()
        shoot("ratecalc_1_years.png")

        composeRule.onNodeWithText("الخمس والوطني").performClick()
        composeRule.onNodeWithText("معدل الخمس سنين").assertIsDisplayed()
        // خمس: (86.5+82.5+84.1+83.7+85.2)/5=84.400، تفاضل مع 88 ← 86.200، مصدقة 85.000
        composeRule.onNodeWithText("84.400").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("86.200").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("85.000").performScrollTo().assertIsDisplayed()
        shoot("ratecalc_2_five_national.png")

        composeRule.onNodeWithText("التخرج والمفاضلة").performScrollTo()
        composeRule.onNodeWithText("التخرج والمفاضلة").performClick()
        composeRule.onNodeWithText("التخرج والمفاضلة الموحدة").assertIsDisplayed()
        // خمس 84.4، عملي 25، كانون 85، أيار 90 ← تفاضلي أيار 86.649
        composeRule.onNodeWithText("86.649").performScrollTo().assertIsDisplayed()
        shoot("ratecalc_3_graduation.png")

        composeRule.onNodeWithText("العلامة المطلوبة").performScrollTo()
        composeRule.onNodeWithText("العلامة المطلوبة").performClick()
        composeRule.onNodeWithText("كم تحتاج في الوطني؟").assertIsDisplayed()
        // مرغوب 87 وخمس 84.4 ← مطلوب 89.600
        composeRule.onNodeWithText("89.600").performScrollTo().assertIsDisplayed()
        shoot("ratecalc_4_required.png")

        // The last tab chip sits off-screen in the scrollable chip
        // row — scroll it into view before tapping.
        composeRule.onNodeWithText("الاختصاصات").performScrollTo()
        composeRule.onNodeWithText("الاختصاصات").performClick()
        composeRule.onNodeWithText("ابحث باسم الاختصاص").assertIsDisplayed()
        // بحث «قلبية» بمعدل 86.850: 79 حدًا يفتحه المعدل من 1417، والبطاقات ظاهرة بعد التمرير
        composeRule.onNodeWithText("النتائج: 79 من 1417 حدًا سابقًا")
            .performScrollTo().assertIsDisplayed()
        shoot("ratecalc_5_specialties.png")
        composeRule.onAllNodesWithText("الأمراض الباطنة القلبية")[0]
            .performScrollTo().assertIsDisplayed()
        shoot("ratecalc_6_specialty_cards.png")
    }
}
