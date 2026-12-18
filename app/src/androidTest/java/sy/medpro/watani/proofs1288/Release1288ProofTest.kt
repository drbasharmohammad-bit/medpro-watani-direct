package sy.medpro.watani.proofs1288

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.io.FileOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import sy.medpro.watani.ui.crossword.CellPos
import sy.medpro.watani.ui.crossword.CrosswordEngine
import sy.medpro.watani.ui.crossword.CrosswordPack
import sy.medpro.watani.ui.crossword.CrosswordPlayState
import sy.medpro.watani.ui.crossword.CrosswordSubjects
import sy.medpro.watani.ui.crossword.PlayLayout
import sy.medpro.watani.ui.theme.ThemeMode
import sy.medpro.watani.ui.theme.WataniTheme

/**
 * Build 1.2.88 visual proof (emulator, real pack board):
 * the classic grid opens with free fixed given letters already
 * in place — gold dotted cells, maroon letters — before the
 * student types anything; every word carries at least one and
 * long words two. Light and dark captures. The state checks pin
 * the rules on the real board: typing on a given cell advances
 * without editing it, clearing a word keeps its givens, and the
 * paid hint never spends itself on a given letter.
 */
@RunWith(AndroidJUnit4::class)
class Release1288ProofTest {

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

    private fun clearProgress() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        context.getSharedPreferences("crossword_progress", 0).edit().clear().apply()
    }

    @Test
    fun crossword_opensWithGivenLettersLightAndDark() {
        clearProgress()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val subject = CrosswordSubjects.mixed()
        val boards = CrosswordPack.loadSubject(context, subject)
        assertNotNull("crossword pack must load", boards)
        val board = boards!!.first()
        val state = CrosswordPlayState(context, subject, 0, board)

        // Every word starts helped; long words twice; all correct.
        assertTrue(state.givenCells.isNotEmpty())
        for (word in board.words) {
            val count = CrosswordEngine.cellsOf(word)
                .count { it in state.givenCells }
            assertTrue("word ${word.letters} givens=$count", count >= 1)
            if (word.letters.length >= 8) {
                assertTrue("long word ${word.letters} givens=$count", count >= 2)
            }
        }
        for (pos in state.givenCells) {
            assertEquals(state.solution[pos], state.entries[pos])
        }
        val ratio = state.givenCells.size.toFloat() / state.solution.size
        assertTrue("given ratio $ratio", ratio <= 0.22f)

        var mode by mutableStateOf(ThemeMode.LIGHT)
        composeRule.setContent {
            WataniTheme(mode = mode) {
                Column(modifier = Modifier.fillMaxSize()) {
                    PlayLayout(state = state, onBack = {})
                }
            }
        }
        composeRule.onNodeWithText("الكلمات المتقاطعة").assertIsDisplayed()
        assertTrue(
            composeRule.onAllNodesWithContentDescription(
                "حرف معطى", substring = true
            ).fetchSemanticsNodes().isNotEmpty()
        )
        shoot("1288_1_crossword_given_light.png")

        mode = ThemeMode.DARK
        composeRule.waitForIdle()
        composeRule.onNodeWithText("الكلمات المتقاطعة").assertIsDisplayed()
        shoot("1288_2_crossword_given_dark.png")
    }

    @Test
    fun givenCellsAreFixedAndHintBuysNewLetter() {
        clearProgress()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val subject = CrosswordSubjects.mixed()
        val board = CrosswordPack.loadSubject(context, subject)!![1]
        val state = CrosswordPlayState(context, subject, 1, board)
        val word = board.words[state.selectedWord]
        val givenInWord = CrosswordEngine.cellsOf(word)
            .first { it in state.givenCells }
        val givenLetter = state.entries[givenInWord]

        // Typing on a given cell: no edit, cursor moves on.
        state.selectCell(givenInWord)
        state.typeLetter('ظ')
        assertEquals(givenLetter, state.entries[givenInWord])
        assertFalse(state.selectedCell == givenInWord)

        // Backspace and clear never remove a given letter.
        state.selectCell(givenInWord)
        state.backspace()
        assertEquals(givenLetter, state.entries[givenInWord])
        state.clearWord()
        assertEquals(givenLetter, state.entries[givenInWord])

        // The paid hint reveals a letter that was not given.
        val revealedBefore = state.revealed
        state.useHint()
        val newlyRevealed = state.revealed - revealedBefore
        assertEquals(1, newlyRevealed.size)
        assertFalse(newlyRevealed.single() in state.givenCells)
        assertEquals(
            state.solution[newlyRevealed.single()],
            state.entries[newlyRevealed.single()]
        )

        // Cursor after clear sits on an open, non-fixed cell.
        state.clearWord()
        val cursor: CellPos? = state.selectedCell
        assertNotNull(cursor)
        assertFalse(cursor in state.fixedCells)
    }
}
