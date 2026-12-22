package sy.medpro.watani.proofs12100

import android.content.Context
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import java.io.File
import java.io.FileOutputStream
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import sy.medpro.watani.data.QuestionDto
import sy.medpro.watani.ui.quiz.QuizScreen
import sy.medpro.watani.ui.theme.ThemeMode
import sy.medpro.watani.ui.theme.WataniTheme

/**
 * 1.2.100 proof: the redesigned question screen on a real
 * emulator — slim top bar + one-line stats strip, the question
 * and ALL its options filling the screen in portrait and in real
 * landscape rotation, no keyword-highlight control anywhere, and
 * the correct-answer celebration caught mid-burst. Seeded
 * questions only (no account, no content pack); what is proven
 * is layout + feedback rendering, not the owner's phone feel.
 */
@RunWith(AndroidJUnit4::class)
class Release12100ProofTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun shoot(name: String, settleMs: Long = 700) {
        if (settleMs > 0) {
            composeRule.waitForIdle()
            Thread.sleep(settleMs)
        }
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val bitmap = instrumentation.uiAutomation.takeScreenshot()
        val dir = instrumentation.targetContext.getExternalFilesDir(null)
        val target = File(dir, name)
        FileOutputStream(target).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        assertTrue("blank shot $name", target.length() > 5_000)
    }

    private fun question(
        id: String,
        stem: String,
        correct: Int,
        options: List<String>
    ) = QuestionDto(
        id = id,
        text = stem,
        options = options,
        optionLabels = null,
        correct = correct,
        correctIndices = null,
        explanation = "شرح تجريبي للإثبات فقط.",
        years = null,
        source = null,
        session = null,
        topics = null,
        free = null
    )

    private fun setQuizContent() {
        val questions = listOf(
            question(
                "proof12100-1", "في اختبارات السمع، أيٌّ مما يلي صحيح؟", 0,
                listOf(
                    "تخطيط السمع النغمي يقيّم عتبة السمع بالتوصيلين الهوائي والعظمي",
                    "اختبار رينيه يقارن التوصيل العظمي بالهوائي في الأذن نفسها",
                    "اختبار ويبر يُجرى بوضع الشوكة الرنانة على منتصف الجبهة",
                    "منعكس الركابة يقيّم سلامة العصب الوجهي وقوس المنعكس"
                )
            ),
            question(
                "proof12100-2", "أيُّ اختبار يقارن التوصيلين في الأذن نفسها؟", 1,
                listOf("ويبر", "رينيه", "شواباخ", "بينغ")
            ),
            question(
                "proof12100-3", "أين توضع الشوكة الرنانة في اختبار ويبر؟", 2,
                listOf("على الخشاء", "أمام الصيوان", "على منتصف الجبهة", "على قمة الرأس")
            )
        )
        composeRule.setContent {
            WataniTheme(mode = ThemeMode.LIGHT) {
                QuizScreen(
                    title = "نقص السمع الحسي العصبي",
                    questions = questions,
                    onBack = {},
                    sourcePath = "proof12100",
                    subjectName = "أذنية"
                )
            }
        }
    }

    @Test
    fun slimChromeQuestionFillsScreenAndCelebration() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        // «اختبر نفسك» off: the immediate solution (and feedback) show.
        context.getSharedPreferences("self_test_mode", Context.MODE_PRIVATE)
            .edit().putBoolean("self_test_enabled", false).commit()

        setQuizContent()
        composeRule.waitForIdle()
        // Slim chrome: title, count, tool icons, one-line stats.
        composeRule.onNodeWithText("نقص السمع الحسي العصبي").assertIsDisplayed()
        composeRule.onNodeWithText("اختبر نفسك").assertIsDisplayed()
        composeRule.onNodeWithText("المنجز").assertIsDisplayed()
        composeRule.onNodeWithText("الدقة").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("القيم المخبرية").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("خلط الأسئلة").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("إعادة تعيين").assertIsDisplayed()
        // Keyword highlighting is gone — no control, no label.
        composeRule.onNodeWithText("تظليل", substring = true).assertDoesNotExist()
        composeRule.onNodeWithContentDescription("تظليل الدلالات السريرية")
            .assertDoesNotExist()
        // The question and its options are on screen.
        composeRule.onNodeWithText("في اختبارات السمع، أيٌّ مما يلي صحيح؟")
            .assertIsDisplayed()
        composeRule.onNodeWithText(
            "تخطيط السمع النغمي يقيّم عتبة السمع بالتوصيلين الهوائي والعظمي"
        ).assertIsDisplayed()
        shoot("12100_1_question_portrait.png")

        // Correct answer: catch the celebration mid-burst.
        val bounds = composeRule.onNodeWithText(
            "تخطيط السمع النغمي يقيّم عتبة السمع بالتوصيلين الهوائي والعظمي"
        ).fetchSemanticsNode().boundsInRoot
        // Real system touch (no uiautomator dependency in this
        // module): semantics clicks queue behind the test clock
        // and the celebration frame was captured unanswered.
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        val now = SystemClock.uptimeMillis()
        for (action in intArrayOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val event = MotionEvent.obtain(
                now, now + if (action == MotionEvent.ACTION_UP) 60 else 0,
                action, bounds.center.x, bounds.center.y, 0
            )
            event.source = InputDevice.SOURCE_TOUCHSCREEN
            automation.injectInputEvent(event, true)
            event.recycle()
        }
        Thread.sleep(300)
        shoot("12100_2_celebration_mid.png", settleMs = 0)
        Thread.sleep(320)
        shoot("12100_3_celebration_late.png", settleMs = 0)
        composeRule.waitForIdle()
        Thread.sleep(800)

        // Real rotation to landscape: options two per row, all visible.
        composeRule.activity.requestedOrientation =
            ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        Thread.sleep(1_500)
        setQuizContent()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("في اختبارات السمع، أيٌّ مما يلي صحيح؟")
            .assertIsDisplayed()
        composeRule.onNodeWithText(
            "اختبار رينيه يقارن التوصيل العظمي بالهوائي في الأذن نفسها"
        ).assertIsDisplayed()
        composeRule.onNodeWithText(
            "منعكس الركابة يقيّم سلامة العصب الوجهي وقوس المنعكس"
        ).assertIsDisplayed()
        composeRule.onNodeWithText("المنجز").assertIsDisplayed()
        shoot("12100_4_question_landscape.png")

        composeRule.activity.requestedOrientation =
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        Thread.sleep(1_000)
    }
}
