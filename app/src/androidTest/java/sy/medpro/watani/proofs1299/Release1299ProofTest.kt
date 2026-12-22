package sy.medpro.watani.proofs1299

import android.content.Context
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.io.FileOutputStream
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import sy.medpro.watani.data.QuestionDto
import sy.medpro.watani.ui.drawer.ProfileScreen
import sy.medpro.watani.ui.quiz.QuizScreen
import sy.medpro.watani.ui.ratecalc.RATE_CALC_PREFS
import sy.medpro.watani.ui.ratecalc.RateCalcScreen
import sy.medpro.watani.ui.theme.ThemeMode
import sy.medpro.watani.ui.theme.WataniTheme

/**
 * 1.2.99 proof (owner orders): the rate calculator lives inside
 * the profile only and opens from there; the question screen
 * fills the display portrait and landscape with one stats line,
 * no keyword-highlight button anywhere, a celebration burst on
 * the correct answer and a plain wrong-answer state. Screenshots
 * are pulled by the crawl emulator script.
 */
@RunWith(AndroidJUnit4::class)
class Release1299ProofTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun shoot(name: String, settleMs: Long = 700) {
        composeRule.waitForIdle()
        Thread.sleep(settleMs)
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val bitmap = instrumentation.uiAutomation.takeScreenshot()
        val dir = instrumentation.targetContext.getExternalFilesDir(null)
        val target = File(dir, name)
        FileOutputStream(target).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        assertTrue("blank shot $name", target.length() > 5_000)
    }

    private fun setAnimatorScale(
        automation: android.app.UiAutomation,
        scale: Float
    ) {
        automation.adoptShellPermissionIdentity(
            android.Manifest.permission.WRITE_SECURE_SETTINGS
        )
        try {
            val resolver = InstrumentationRegistry.getInstrumentation()
                .targetContext.contentResolver
            android.provider.Settings.Global.putFloat(
                resolver,
                android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
                scale
            )
            val readBack = android.provider.Settings.Global.getFloat(
                resolver,
                android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
                -1f
            )
            android.util.Log.i("Proof1299", "animator scale set=$scale read=$readBack")
            org.junit.Assert.assertEquals(
                "animator scale readback", scale, readBack, 0.001f
            )
        } finally {
            automation.dropShellPermissionIdentity()
        }
    }

    private fun shootNow(name: String) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val bitmap = instrumentation.uiAutomation.takeScreenshot()
        val dir = instrumentation.targetContext.getExternalFilesDir(null)
        val target = File(dir, name)
        FileOutputStream(target).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        assertTrue("blank shot $name", target.length() > 5_000)
    }

    private fun proofQuestion(id: String, stem: String, correct: Int) = QuestionDto(
        id = id,
        text = stem,
        options = listOf(
            "اختبار رينيه سلبي في داء منيير",
            "اختبار ويبر ينحرف للأذن السليمة دائماً",
            "اختبار شواباخ يقارن بين الأذنين",
            "التوصيل العظمي أطول من الهوائي طبيعياً",
            "اختبار رينيه إيجابي في نقص التوصيل"
        ),
        optionLabels = null,
        correct = correct,
        correctIndices = listOf(correct),
        explanation = "شرح إثباتي قصير يظهر بعد الإجابة.",
        years = null,
        source = null,
        session = null,
        topics = null,
        free = null
    )

    @Test
    fun profileHostsRateCalculatorAndOpensIt() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val editor = context.getSharedPreferences(RATE_CALC_PREFS, Context.MODE_PRIVATE).edit()
        editor.clear()
        listOf("82.5", "84.1", "83.7", "85.2", "84.6").forEachIndexed { i, value ->
            editor.putString("year_avg_$i", value)
        }
        editor.putString("national_mark", "88")
        editor.putString("spec_mark", "85.5")
        editor.commit()

        var openCalc by mutableStateOf(false)
        composeRule.setContent {
            WataniTheme(mode = ThemeMode.LIGHT) {
                if (openCalc) {
                    RateCalcScreen(onBack = { openCalc = false })
                } else {
                    ProfileScreen(onBack = {}, onOpenRateCalc = { openCalc = true })
                }
            }
        }
        composeRule.onNodeWithText("حاسبة المعدل والمفاضلة").assertIsDisplayed()
        shoot("1299_1_profile_ratecalc.png")
        composeRule.onNodeWithText("حاسبة المعدل والمفاضلة").performScrollTo().performClick()
        composeRule.onNodeWithText("معدل السنوات").assertIsDisplayed()
        composeRule.onNodeWithText("الخمس والوطني").performClick()
        composeRule.onNodeWithText("معدل الخمس سنين").assertIsDisplayed()
        shoot("1299_2_ratecalc_five_national.png")
        composeRule.onNodeWithText("الاختصاصات").performScrollTo().performClick()
        composeRule.onNodeWithText("ابحث باسم الاختصاص").assertIsDisplayed()
        shoot("1299_3_ratecalc_specialties.png")
    }

    @Test
    fun quizWidePortraitLandscapeCelebrationAndWrong() {
        // محاكي CI يطفئ الحركة عالمياً (animator scale 0)؛
        // نعيدها لهذا الاختبار بهوية الشل حتى تظهر الحركة
        // الاحتفالية باللقطة، ثم نرجعها كما كانت.
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        setAnimatorScale(automation, 1f)
        Thread.sleep(400)
        val questions = listOf(
            proofQuestion("PROOF-1299-Q1", "في اختبارات السمع، أيّ مما يلي صحيح؟", correct = 0),
            proofQuestion("PROOF-1299-Q2", "أيّ مما يلي صحيح في اختبار ويبر؟", correct = 1)
        )
        composeRule.setContent {
            WataniTheme(mode = ThemeMode.LIGHT) {
                QuizScreen(title = "نقص السمع الحسي العصبي", questions = questions, onBack = {})
            }
        }
        composeRule.onNodeWithText("في اختبارات السمع", substring = true).assertIsDisplayed()
        // لا تظليل كلمات مفتاحية بعد اليوم — لا زر ولا شريحة.
        composeRule.onNodeWithText("تظليل الكلمات المفتاحية", substring = true)
            .assertDoesNotExist()
        shoot("1299_4_quiz_portrait.png")

        // صواب: الحركة الاحتفالية حول الخيار الصحيح. نجمّد
        // ساعة الاختبار قبل النقرة (النقرة العادية تنتظر خمول
        // الحركة فتنتهي قبل اللقطة)، ثم نقدّمها يدوياً لمنتصف
        // الانفجار ونلتقط.
        composeRule.mainClock.autoAdvance = false
        composeRule.onAllNodes(
            androidx.compose.ui.test.hasText("اختبار رينيه سلبي في داء منيير")
        )[0].performClick()
        composeRule.mainClock.advanceTimeBy(450)
        // الحركة الاحتفالية نفسها ظاهرة الآن حول الخيار الصحيح.
        composeRule.onNodeWithContentDescription("احتفال الإجابة الصحيحة")
            .assertIsDisplayed()
        shootNow("1299_5_quiz_correct_celebration.png")
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()

        // خطأ على السؤال الثاني (الاهتزاز دائم بلا مفتاح — يثبت
        // بالكود واختبار الوحدة؛ اللقطة لحالة الخطأ البصرية).
        composeRule.onNodeWithText("أيّ مما يلي صحيح في اختبار ويبر؟")
            .performScrollTo()
        // ثاني ظهور للنص هو خيار السؤال الثاني — إجابة خاطئة.
        composeRule.onAllNodes(
            androidx.compose.ui.test.hasText("اختبار رينيه سلبي في داء منيير")
        )[1].performScrollTo().performClick()
        shoot("1299_6_quiz_wrong.png")

        setAnimatorScale(automation, 0f)
    }


    @Test
    fun quizLandscapeFillsScreen() {
        // الأفقي يُضبط قبل تركيب المحتوى حتى لا يعيد التدوير
        // إنشاء النشاط ويفقد الشاشة.
        composeRule.activity.requestedOrientation =
            ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        Thread.sleep(1_200)
        composeRule.setContent {
            WataniTheme(mode = ThemeMode.LIGHT) {
                QuizScreen(
                    title = "نقص السمع الحسي العصبي",
                    questions = listOf(
                        proofQuestion("PROOF-1299-L1", "في اختبارات السمع، أيّ مما يلي صحيح؟", correct = 0)
                    ),
                    onBack = {}
                )
            }
        }
        composeRule.onNodeWithText("في اختبارات السمع", substring = true).assertIsDisplayed()
        shoot("1299_7_quiz_landscape.png")
        composeRule.activity.requestedOrientation =
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        Thread.sleep(800)
    }
}
