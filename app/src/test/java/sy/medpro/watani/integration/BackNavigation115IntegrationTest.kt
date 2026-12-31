package sy.medpro.watani.integration

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import sy.medpro.watani.ui.drawer.LabsAndAbgScreen
import sy.medpro.watani.ui.ecg.EcgCourseScreen
import sy.medpro.watani.ui.features.ClinicalCalculatorsExpandedScreen
import sy.medpro.watani.ui.home.DamascusImportantScreen
import sy.medpro.watani.ui.ratecalc.RateCalcScreen
import sy.medpro.watani.ui.theme.WataniTheme
import java.util.concurrent.atomic.AtomicInteger

/**
 * 1.2.115 — رجوع خطوة خطوة (شكوى المالك: الدخول لقسم ثم
 * الرجوع كان يقفز للرئيسية، خصوصاً تخطيط القلب وأسئلة
 * دمشق الهامة). كل اختبار يدخل عميقاً ثم يضغط رجوع النظام
 * ويتحقق أن كل ضغطة تعود للشاشة السابقة مباشرة، وأن
 * الخروج للمستدعي لا يحدث إلا عند جذر القسم.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w800dp-h2400dp")
class BackNavigation115IntegrationTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() {
        IntegrationTestSupport.ensureFirebaseApp(context)
        IntegrationTestSupport.clearLocalState(context)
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
    fun ecgStripBankSessionBacksToCenterThenCourseHome() {
        val exits = AtomicInteger(0)
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                EcgCourseScreen(onBack = { exits.incrementAndGet() })
            }
        }
        composeRule.waitUntil(timeoutMillis = WAIT_MS) {
            composeRule.onAllNodes(hasText("بنك الشرائط الحقيقية"))
                .fetchSemanticsNodes().isNotEmpty()
        }
        scrollToText("بنك الشرائط الحقيقية")
        composeRule.onNodeWithText("بنك الشرائط الحقيقية").performClick()
        composeRule.waitForIdle()

        // مركز الجلسات: توسيع الجلسات الجاهزة مستوى داخلي.
        composeRule.waitUntil(timeoutMillis = WAIT_MS) {
            composeRule.onAllNodes(hasText("الجلسات الجاهزة", substring = true))
                .fetchSemanticsNodes().isNotEmpty()
        }
        scrollToText("الجلسات الجاهزة")
        composeRule.onNodeWithText("الجلسات الجاهزة", substring = true)
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("جلسة جاهزة رقم 1").assertIsDisplayed()

        // رجوع: طيّ القائمة فقط، ما زلنا بمركز الجلسات.
        pressSystemBack()
        assertEquals(0, exits.get())
        composeRule.onNodeWithText("جلسة جاهزة رقم 1").assertDoesNotExist()
        composeRule.onNodeWithText("بنك الشرائط الحقيقية").assertIsDisplayed()

        // بدء جلسة ثم رجوع: لمركز الجلسات لا لرئيسية الكورس.
        scrollToText("ابدأ جلسة")
        composeRule.onNodeWithText("ابدأ جلسة", substring = true)
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("ما التشخيص الأقرب لهذا الشريط؟")
            .assertIsDisplayed()
        pressSystemBack()
        assertEquals(0, exits.get())
        composeRule.onNodeWithText("ما التشخيص الأقرب لهذا الشريط؟")
            .assertDoesNotExist()
        composeRule.onNodeWithText("بنك الشرائط الحقيقية").assertIsDisplayed()

        // رجوع من المركز: رئيسية كورس القلب.
        pressSystemBack()
        assertEquals(0, exits.get())
        composeRule.onNodeWithText("كورس القلب المصغّر").assertIsDisplayed()

        // رجوع من جذر الكورس: خروج واحد للمستدعي.
        pressSystemBack()
        assertEquals(1, exits.get())
    }

    @Test
    fun ecgPatternsDetailBacksToListThenCourseHome() {
        val exits = AtomicInteger(0)
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                EcgCourseScreen(onBack = { exits.incrementAndGet() })
            }
        }
        composeRule.waitUntil(timeoutMillis = WAIT_MS) {
            composeRule.onAllNodes(hasText("مكتبة الأنماط"))
                .fetchSemanticsNodes().isNotEmpty()
        }
        scrollToText("مكتبة الأنماط")
        composeRule.onNodeWithText("مكتبة الأنماط").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("نظم جيبي طبيعي", substring = true)
            .assertIsDisplayed()
        composeRule.onNodeWithText("نظم جيبي طبيعي", substring = true)
            .performClick()
        composeRule.waitForIdle()

        pressSystemBack()
        assertEquals(0, exits.get())
        composeRule.onNodeWithText("رجفان أذيني", substring = true)
            .assertIsDisplayed()

        pressSystemBack()
        assertEquals(0, exits.get())
        composeRule.onNodeWithText("كورس القلب المصغّر").assertIsDisplayed()

        pressSystemBack()
        assertEquals(1, exits.get())
    }

    @Test
    fun damascusImportantExpandedSubjectFoldsBeforeExiting() {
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
        composeRule.waitUntil(timeoutMillis = WAIT_MS) {
            composeRule.onAllNodes(hasText("جراحة الأطفال"))
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("جراحة الأطفال").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("كل أسئلة المادة").assertIsDisplayed()

        // رجوع والمادة موسّعة: طيّها فقط، لا خروج من القسم.
        pressSystemBack()
        assertEquals(0, exits.get())
        composeRule.onNodeWithText("كل أسئلة المادة").assertDoesNotExist()
        composeRule.onNodeWithText("جراحة الأطفال").assertIsDisplayed()

        pressSystemBack()
        assertEquals(1, exits.get())
    }

    @Test
    fun groupedLabsTabBacksToPreviousTabBeforeExiting() {
        val exits = AtomicInteger(0)
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                LabsAndAbgScreen(onBack = { exits.incrementAndGet() })
            }
        }
        composeRule.onNodeWithText(
            "مختبر غازات الدم والشوارد (ABG Interpreter)"
        ).assertIsDisplayed()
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
    fun calculatorsCategoryBacksToPreviousCategory() {
        val exits = AtomicInteger(0)
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                ClinicalCalculatorsExpandedScreen(
                    onBack = { exits.incrementAndGet() }
                )
            }
        }
        fun categoryChip(name: String) = composeRule.onNode(
            hasText(name, substring = true) and isSelectable()
        )
        categoryChip("قلبية ووعائية").assertIsSelected()
        categoryChip("كلوية وشوارد").performClick()
        composeRule.waitForIdle()
        categoryChip("كلوية وشوارد").assertIsSelected()

        pressSystemBack()
        assertEquals(0, exits.get())
        categoryChip("قلبية ووعائية").assertIsSelected()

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

        pressSystemBack()
        assertEquals(0, exits.get())
        composeRule.onNodeWithText("معدل السنوات").assertIsSelected()

        pressSystemBack()
        assertEquals(1, exits.get())
    }

    companion object {
        private const val WAIT_MS = 15_000L

        @JvmStatic
        @org.junit.BeforeClass
        fun raiseIdlingTimeouts() {
            IntegrationTestSupport.raiseIdlingTimeouts()
        }
    }
}
