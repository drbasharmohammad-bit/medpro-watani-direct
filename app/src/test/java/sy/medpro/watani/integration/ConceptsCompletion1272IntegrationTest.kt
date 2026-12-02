package sy.medpro.watani.integration

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import sy.medpro.watani.ui.concepts.ConceptsImagesIncompleteCard
import sy.medpro.watani.ui.theme.WataniTheme

/**
 * Layer 3 — 1.2.72 «استكمال الصور» card contract, against the
 * REAL [ConceptsImagesIncompleteCard] the Library composes:
 *
 *  - While the image phase runs, the card shows a LIVE counter
 *    (done/total) next to the completion state — on 1.2.71 the
 *    only signal was a bar frozen at 0.9, which is why an hour
 *    of slow fetching read as a hang on the doctor's device.
 *  - A real «إلغاء» button exists during the run and its tap
 *    reaches the caller's cancel callback (1.2.71 ignored taps:
 *    the one button was disabled and nothing else was offered).
 *  - A partially-finished run ends in a DECIDED state on the
 *    card: «بقيت N صورة» — never silence, never a fake success.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w800dp-h1280dp")
class ConceptsCompletion1272IntegrationTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun setUp() {
        val context =
            androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        IntegrationTestSupport.ensureFirebaseApp(context)
        IntegrationTestSupport.clearLocalState(context)
    }

    @Test
    fun runningCompletion_showsLiveCounterAndCancelReachesTheManager() {
        var cancelTaps = 0
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                ConceptsImagesIncompleteCard(
                    unitCount = 519,
                    downloading = true,
                    progress = 0.95f,
                    failed = false,
                    imagesDone = 118,
                    imagesTotal = 236,
                    imagesRemaining = 0,
                    onOpenClick = {},
                    onCompleteClick = {},
                    onCancelClick = { cancelTaps++ }
                )
            }
        }
        composeRule.waitForIdle()
        // The live counter, exactly as the student reads it.
        composeRule.onNodeWithText("118/236").assertIsDisplayed()
        composeRule.onNodeWithText("جارٍ استكمال الصور...").assertIsDisplayed()
        // The cancel affordance exists and the tap lands.
        composeRule.onNodeWithText("إلغاء").assertIsDisplayed()
        composeRule.onNodeWithText("إلغاء").performClick()
        assertTrue("cancel tap must reach the callback", cancelTaps == 1)
    }

    @Test
    fun partialCompletion_endsInADecidedRemainingState() {
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                ConceptsImagesIncompleteCard(
                    unitCount = 519,
                    downloading = false,
                    progress = 0.97f,
                    failed = false,
                    imagesDone = 224,
                    imagesTotal = 236,
                    imagesRemaining = 12,
                    onOpenClick = {},
                    onCompleteClick = {},
                    onCancelClick = {}
                )
            }
        }
        composeRule.waitForIdle()
        // The decided end state names what is left; the retry
        // button is offered again (it fetches only the missing).
        composeRule.onNodeWithText("بقيت 12 صورة", substring = true)
            .assertIsDisplayed()
        composeRule.onNodeWithText("استكمال الصور").assertIsDisplayed()
    }

    @Test
    fun hardFailure_keepsThePlainFailureMessage() {
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                ConceptsImagesIncompleteCard(
                    unitCount = 519,
                    downloading = false,
                    progress = 0.9f,
                    failed = true,
                    imagesDone = 0,
                    imagesTotal = 236,
                    imagesRemaining = 0,
                    onOpenClick = {},
                    onCompleteClick = {},
                    onCancelClick = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText(
            "تعذّر الاستكمال — تحقق من الاتصال وحاول مجددًا."
        ).assertIsDisplayed()
    }
}
