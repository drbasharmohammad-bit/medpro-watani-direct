package sy.medpro.watani.quiz

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import sy.medpro.watani.data.QuestionDto
import sy.medpro.watani.ui.quiz.QuestionCardOverflowButton
import sy.medpro.watani.ui.quiz.QuestionFeedbackContext
import sy.medpro.watani.ui.theme.WataniTheme

/**
 * 1.2.80-fix regression test: in 1.2.80 the report/voice/text
 * dialogs' state lived INSIDE the overflow menu's DropdownMenu,
 * so tapping any of them closed the menu and destroyed the
 * dialog state (the dialog never opened) and composing an
 * AlertDialog inside a Popup that closes in the same frame
 * crashed the app. These tests open the ⋮ menu on a real
 * question card, tap each item, and assert the dialog appears,
 * the menu is closed, and the app stays alive.
 */
@RunWith(AndroidJUnit4::class)
class OverflowMenuDialogsTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun setContent() {
        val question = QuestionDto(
            id = "test-q1",
            text = "سؤال اختبار؟",
            options = listOf("أ", "ب"),
            optionLabels = null,
            correct = null,
            correctIndices = null,
            explanation = null,
            years = null,
            source = null,
            session = null,
            topics = null,
            free = null
        )
        val feedback = QuestionFeedbackContext(
            questionKey = "test-q1",
            questionId = "test-q1",
            sourcePath = "test",
            subject = "اختبار",
            title = "سؤال اختبار",
            questionTextSnippet = "سؤال اختبار؟"
        )
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                QuestionCardOverflowButton(
                    question = question,
                    subjectLabel = "اختبار",
                    feedback = feedback
                )
            }
        }
    }

    private fun openMenu() {
        composeRule.onNodeWithContentDescription("خيارات إضافية").performClick()
        composeRule.onNodeWithText("مشاركة السؤال").assertExists()
    }

    private fun assertMenuClosed() {
        composeRule.onNodeWithText("مشاركة السؤال").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("خيارات إضافية").assertExists()
    }

    @Test
    fun reportDialog_opensFromMenuAndMenuCloses() {
        setContent()
        openMenu()
        composeRule.onNodeWithContentDescription("إبلاغ عن هذا السؤال").performClick()
        composeRule.onNodeWithText("إبلاغ عن هذا السؤال").assertExists()
        assertMenuClosed()
        composeRule.onNodeWithText("إلغاء").performClick()
        composeRule.onNodeWithText("إبلاغ عن هذا السؤال").assertDoesNotExist()
    }

    @Test
    fun voiceNoteDialog_opensFromMenuAndMenuCloses() {
        setContent()
        openMenu()
        composeRule.onNodeWithContentDescription("ملاحظة صوتية على هذا السؤال").performClick()
        composeRule.onNodeWithText("ملاحظة صوتية على هذا السؤال").assertExists()
        assertMenuClosed()
        composeRule.onNodeWithText("إلغاء").performClick()
        composeRule.onNodeWithText("ملاحظة صوتية على هذا السؤال").assertDoesNotExist()
    }

    @Test
    fun textNoteDialog_opensFromMenuAndMenuCloses() {
        setContent()
        openMenu()
        composeRule.onNodeWithContentDescription("ملاحظة كتابية على هذا السؤال").performClick()
        composeRule.onNodeWithText("ملاحظة كتابية على هذا السؤال").assertExists()
        assertMenuClosed()
        composeRule.onNodeWithText("إلغاء").performClick()
        composeRule.onNodeWithText("ملاحظة كتابية على هذا السؤال").assertDoesNotExist()
    }

    @Test
    fun shareItem_closesMenuWithoutCrash() {
        setContent()
        openMenu()
        composeRule.onNodeWithText("مشاركة السؤال").performClick()
        assertMenuClosed()
    }
}
