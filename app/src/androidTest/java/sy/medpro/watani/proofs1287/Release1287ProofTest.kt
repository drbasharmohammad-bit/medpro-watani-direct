package sy.medpro.watani.proofs1287

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.io.FileOutputStream
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import sy.medpro.watani.ui.anki.UserCards
import sy.medpro.watani.ui.anki.UserCardsHome
import sy.medpro.watani.ui.crossword.CrosswordPack
import sy.medpro.watani.ui.crossword.CrosswordPlayState
import sy.medpro.watani.ui.crossword.CrosswordSubjects
import sy.medpro.watani.ui.crossword.PlayLayout
import sy.medpro.watani.ui.host.DrawerHost
import sy.medpro.watani.ui.theme.ThemeMode
import sy.medpro.watani.ui.theme.WataniTheme

/**
 * Build 1.2.87 visual proofs on the real app (emulator):
 *
 *  - 1) الكلمات المتقاطعة بشكلها الكلاسيكي: المربع الكبير مهيمن
 *    بأعلى الشاشة بعرضها الكامل، خلايا بيضاء وعنابية عميقة
 *    مرقمة بالزوايا، أحرف معبأة داخل المربع نفسه، شريط التلميح
 *    تحته، ولوحة مفاتيح مدمجة بالأسفل — لا خانات منفصلة.
 *    اللوحة حقيقية من الحزمة (منوّعة، اللوحة الأولى).
 *  - 2) نفس اللوحة بعد التمرير: قائمتا «أفقي» و«عمودي» مرقمتين
 *    تحت المربع.
 *  - 3) الدرج: «بطاقات FSRS» و«أخطائي» و«المراجعة المتباعدة»
 *    و«سجل الاختبارات» بنود مستقلة أعلى الدرج خارج أي مجموعة.
 *  - 4) «بطاقاتي» مجمعة حسب المواد مثل المجموعة الجاهزة،
 *    والبطاقة بلا مادة بقسم «عام / غير مصنفة».
 *
 * Screenshots land in the target app's external files dir and are
 * pulled by scripts/run-1287-emulator-test.sh while the app is
 * still installed (the 1.2.81 mechanism).
 */
@RunWith(AndroidJUnit4::class)
class Release1287ProofTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun shoot(name: String) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        composeRule.waitForIdle()
        Thread.sleep(600)
        val bitmap = instrumentation.uiAutomation.takeScreenshot()
        val dir = instrumentation.context.getExternalFilesDir(null)
            ?: instrumentation.targetContext.getExternalFilesDir(null)
        val target = File(dir, name)
        FileOutputStream(target).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        bitmap.recycle()
        android.util.Log.i(
            "ProofShoot",
            "wrote ${target.absolutePath} exists=${target.exists()} len=${target.length()}"
        )
    }

    @Test
    fun crossword_gridDominatesWithCluesBelow() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val subject = CrosswordSubjects.mixed()
        val boards = CrosswordPack.loadSubject(context, subject)
        assertNotNull("crossword pack must load", boards)
        val board = boards!!.first()
        val state = CrosswordPlayState(context, subject, 0, board)
        // Fill the first word's letters inside the grid itself.
        val first = board.words[state.selectedWord]
        first.letters.dropLast(1).forEach { state.typeLetter(it) }
        composeRule.setContent {
            WataniTheme(mode = ThemeMode.LIGHT) {
                Column(modifier = Modifier.fillMaxSize()) {
                    PlayLayout(state = state, onBack = {})
                }
            }
        }
        composeRule.onNodeWithText("الكلمات المتقاطعة").assertIsDisplayed()
        shoot("1287_1_crossword_grid.png")
        // Scroll the page to the numbered clue lists under the grid.
        composeRule.onNode(hasScrollAction())
            .performScrollToNode(hasText("عمودي"))
        composeRule.onNodeWithText("أفقي").assertIsDisplayed()
        composeRule.onNodeWithText("عمودي").assertIsDisplayed()
        shoot("1287_2_crossword_clues.png")
    }

    @Test
    fun drawer_standaloneItemsOutsideGroups() {
        composeRule.setContent {
            WataniTheme(mode = ThemeMode.LIGHT) {
                Box(modifier = Modifier.fillMaxSize()) {
                    DrawerHost(
                        drawerOpen = true,
                        themeMode = ThemeMode.LIGHT,
                        girlMode = false,
                        onCloseDrawer = {},
                        onDrawerAction = {}
                    )
                }
            }
        }
        composeRule.onNodeWithText("بطاقات FSRS").assertIsDisplayed()
        composeRule.onNodeWithText("أخطائي").assertIsDisplayed()
        composeRule.onNodeWithText("المراجعة المتباعدة").assertIsDisplayed()
        composeRule.onNodeWithText("سجل الاختبارات").assertIsDisplayed()
        shoot("1287_3_drawer_standalone.png")
    }

    @Test
    fun myCards_groupedBySubject() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val seeded = listOf(
            UserCards.add(context, "ما أشيع سبب لقصور القلب؟", "مرض الشرايين الإكليلية", "القلبية"),
            UserCards.add(context, "علامة الجفاف عند الأطفال؟", "غؤور اليافوخ", "الأطفال"),
            UserCards.add(context, "بطاقة قديمة بلا مادة", "تبقى بقسم عام")
        )
        try {
            composeRule.setContent {
                WataniTheme(mode = ThemeMode.LIGHT) {
                    UserCardsHome(subjectNames = listOf("الأطفال", "القلبية"))
                }
            }
            composeRule.onNodeWithText("القلبية").assertIsDisplayed()
            composeRule.onNodeWithText("الأطفال").assertIsDisplayed()
            shoot("1287_4_my_cards_by_subject.png")
        } finally {
            seeded.forEach { UserCards.delete(context, it.id) }
        }
    }
}
