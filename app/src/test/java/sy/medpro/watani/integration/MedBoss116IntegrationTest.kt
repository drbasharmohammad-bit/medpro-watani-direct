package sy.medpro.watani.integration

import android.app.Application
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import sy.medpro.watani.ui.medboss.MedBossScreen
import sy.medpro.watani.ui.theme.WataniTheme
import sy.medpro.watani.ui.viewmodel.MainViewModel
import sy.medpro.watani.ui.viewmodel.ScreenState
import sy.medpro.watani.data.MedBossRef
import sy.medpro.watani.ui.viewmodel.resolveMedBossQuestions
import java.util.concurrent.atomic.AtomicInteger

/**
 * 1.2.116 — «ادرس مع MEDBOSS» علق على «جارٍ تجهيز القسم…» على
 * هاتف المالك مرتين (2026-12-28 و2027-01-01). السبب الجذري:
 * ملفات medboss/… على R2 خلف البوابة فقط، لكن قائمة البادئات
 * المقيّدة في التطبيق لم تحوِ medboss/، فذهب كل جلب إلى Pages
 * الذي يعيد 404، وأعادت سياسة التحميل المحاولة 6 مرات ×
 * جولتين. هذا الاختبار يمشي مسارات الفتح كما يمشيها الطالب
 * على كاش قديم (نص عادي بموقت قديم، صيغة ما قبل التشفير):
 * فتح القسم، كتاب، كتاب بلا فهرس مخفي، موضوع، أسئلة
 * بورد، رجوع خطوة خطوة، وإعادة فتح القسم من الكاش نفسه
 * (أوفلاين بعد التحميل). مسار بلا كاش وبلا شبكة يجب أن
 * ينتهي برسالة وزر إعادة محاولة لا بدوّار أبدي.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w800dp-h2400dp")
class MedBoss116IntegrationTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() {
        IntegrationTestSupport.ensureFirebaseApp(context)
        IntegrationTestSupport.clearLocalState(context)
        context.getSharedPreferences("medboss_position", Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    private fun seedPack() {
        IntegrationTestSupport.seedSection(
            context, "medboss/index.json",
            """
            {"version":"t","series":[
              {"key":"medboss","label":"MedBoss","books":[
                {"subject":"الدموية","file":"medboss/medboss/hematology.json",
                 "topics_count":1,
                 "counts":{"national":0,"damascus":0,"others":0,"board":1}},
                {"subject":"الجلدية","placeholder":true}]},
              {"key":"miniboss","label":"MiniBoss","books":[
                {"subject":"القلبية","placeholder":true}]}
            ]}
            """.trimIndent()
        )
        IntegrationTestSupport.seedSection(
            context, "medboss/medboss/hematology.json",
            """
            {"series":"medboss","subject":"الدموية","topics":[
              {"order":1,"title":"فقر الدم",
               "counts":{"national":0,"damascus":0,"others":0,"board":1},
               "refs":{"board":[{"id":"b1","file":"medboss/board/internal.json"}]}}
            ]}
            """.trimIndent()
        )
        IntegrationTestSupport.seedSection(
            context, "medboss/board/internal.json",
            """
            {"section":"بورد داخلية","count":1,"questions":[
              {"id":"b1","text":"سؤال بورد عن فقر الدم؟",
               "options":["خيار صحيح","خيار خاطئ"],
               "optionLabels":["أ","ب"],"correct":0,
               "correctIndices":[0],"explanation":"شرح",
               "classification":"بورد","section":"بورد داخلية",
               "title":"فقر الدم"}]}
            """.trimIndent()
        )
    }

    private fun waitText(text: String) {
        composeRule.waitUntil(timeoutMillis = WAIT_MS) {
            composeRule.onAllNodes(hasText(text, substring = true))
                .fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun oldCache_openBookTopicBoardQuestions_thenBackStepByStep() {
        seedPack()
        val exits = AtomicInteger(0)
        val viewModel = MainViewModel(context as Application)
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                MedBossScreen(viewModel) { exits.incrementAndGet() }
            }
        }
        // فتح القسم من الكاش القديم: الكتب والمكان الجاهز.
        waitText("الدموية")
        composeRule.onNodeWithText("الدموية").assertExists()
        // 1.2.120: a book with no index never shows to students.
        composeRule.onNodeWithText("الجلدية").assertDoesNotExist()
        composeRule.onNodeWithText("جارٍ تجهيز القسم", substring = true)
            .assertDoesNotExist()

        // فتح كتاب: مواضيعه بترتيب الفهرس.
        composeRule.onNodeWithText("الدموية").performClick()
        waitText("فقر الدم")
        composeRule.onNodeWithText("تحميل المادة للأوفلاين").assertExists()

        // فتح موضوع ثم تبويب البورد ثم بدء الأسئلة.
        composeRule.onNodeWithText("فقر الدم").performClick()
        waitText("البورد 1")
        composeRule.onNodeWithText("البورد 1").performClick()
        waitText("أسئلة البورد")
        val resolved = kotlinx.coroutines.runBlocking {
            viewModel.resolveMedBossQuestions(
                listOf(MedBossRef("b1", "medboss/board/internal.json"))
            )
        }
        assertEquals("resolved board questions", 1, resolved.size)
        composeRule.onNodeWithText("1 سؤالاً — اضغط للبدء").performClick()
        composeRule.waitUntil(timeoutMillis = WAIT_MS) {
            viewModel.uiState.value.screenState is ScreenState.Quiz ||
                composeRule.onAllNodes(hasText("تعذّر فتح الأسئلة", substring = true))
                    .fetchSemanticsNodes().isNotEmpty()
        }
        assertTrue(
            "quiz did not open; screen=" +
                viewModel.uiState.value.screenState,
            viewModel.uiState.value.screenState is ScreenState.Quiz
        )
        val quiz = viewModel.uiState.value.screenState as ScreenState.Quiz
        assertEquals(1, quiz.questions.size)
        assertEquals("سؤال بورد عن فقر الدم؟", quiz.questions.first().text)

        // رجوع النظام: موضوع ← كتاب ← قائمة الكتب ← خروج.
        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()
        assertEquals(0, exits.get())
        waitText("تحميل المادة للأوفلاين")
        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()
        assertEquals(0, exits.get())
        waitText("اختر المادة")
        // عند الجذر رجوع النظام للمضيف الحقيقي؛ هنا نتحقق أننا
        // عدنا لقائمة الكتب ولم نخرج قبلها خطوة واحدة زائدة.
        assertEquals(0, exits.get())
        composeRule.onNodeWithText("الدموية").assertExists()
    }

    @Test
    fun noCacheNoNetwork_endsWithErrorAndRetry_notEternalSpinner() {
        val viewModel = MainViewModel(context as Application)
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                MedBossScreen(viewModel) {}
            }
        }
        // بلا كاش وبلا توكن/شبكة في بيئة الاختبار: يجب أن
        // تنتهي حالة التجهيز برسالة وزر إعادة محاولة ضمن
        // مهلة الشاشة (30 ثانية) لا أن تعلّق أبداً.
        composeRule.waitUntil(timeoutMillis = 45_000L) {
            composeRule.onAllNodes(hasText("تعذّر تحميل القسم", substring = true))
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("إعادة المحاولة").assertExists()
        composeRule.onNodeWithText("جارٍ تجهيز القسم", substring = true)
            .assertDoesNotExist()
    }

    private companion object {
        const val WAIT_MS = 15_000L
    }
}
