package sy.medpro.watani.integration

import android.content.Context
import android.util.Base64
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import sy.medpro.watani.data.ConceptUnitDto
import sy.medpro.watani.data.WataniRepository
import sy.medpro.watani.ui.concepts.CONCEPT_IMAGE_DESCRIPTION
import sy.medpro.watani.ui.concepts.ConceptUnitScreen
import sy.medpro.watani.ui.concepts.ConceptUnitsState
import sy.medpro.watani.ui.theme.WataniTheme

/**
 * Layer 3 — build 1.2.71, the doctor's-device concepts defects:
 *
 *  1. «هذه الوحدة غير متاحة على الجهاز حاليًا» appeared from the
 *     FIRST frame of every unit open (the state is seeded from the
 *     persisted summary with loaded=true and an empty unit list),
 *     over a skeleton that never got its chance, and a failed load
 *     left the message with no way to retry. The pack is seeded
 *     through the production read path and the summary is
 *     persisted by a real getConcepts() parse — the exact state
 *     the doctor's phone was in.
 *
 *  2. Image completion end to end at the screen seam: the check
 *     reports the pack incomplete while the referenced image is
 *     absent; once the file lands where the existing download
 *     path installs it, the same check passes and a fresh unit
 *     page draws the image.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w800dp-h1280dp")
class ConceptUnitLoading1271IntegrationTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val context: Context =
        androidx.test.core.app.ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() {
        IntegrationTestSupport.ensureFirebaseApp(context)
        IntegrationTestSupport.clearLocalState(context)
        File(context.filesDir, "concept_images").deleteRecursively()
        IntegrationTestSupport.seedSection(context, "concepts.json", PACK_JSON)
        // Persist the renderable summary exactly as a real pack
        // parse does — this is what seeds ConceptUnitsState with
        // loaded=true and an empty unit list on the next launch.
        val parsed = runBlocking { WataniRepository(context).getConcepts() }
        assertTrue("the seeded pack must parse", parsed != null)
        // The unit's clinical image is NOT on the device.
        assertFalse(
            WataniRepository(context).getConceptImageFile(IMG_PATH).exists()
        )
    }

    @Test
    fun existingUnit_neverShowsUnavailableDuringLoad_skeletonThenContent() {
        composeUnit(IMG_UNIT_ID)
        // The invariant, asserted on the first composed tree: for
        // a unit that EXISTS, the unavailable message must never
        // appear — the screen is in one of its two legal states,
        // loading (skeleton caption) or loaded (the unit's topic).
        // Asserting the skeleton specifically raced the load in
        // run 46869535783 (the tiny seeded pack can finish loading
        // before the first assertion runs); the false-final state
        // is the defect, and it is what is pinned here.
        composeRule.onAllNodesWithText("غير متاحة", substring = true)
            .assertCountEquals(0)
        val skeletonShown = composeRule
            .onAllNodesWithText("جاري تحميل الوحدة", substring = true)
            .fetchSemanticsNodes().isNotEmpty()
        val contentShown = composeRule.onAllNodesWithText(IMG_TOPIC)
            .fetchSemanticsNodes().isNotEmpty()
        assertTrue(
            "the screen must be loading (skeleton) or loaded (content)",
            skeletonShown || contentShown
        )
        // Then the content itself arrives.
        composeRule.waitUntil(timeoutMillis = WAIT_MS) {
            composeRule.onAllNodesWithText(IMG_TOPIC)
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onAllNodesWithText("غير متاحة", substring = true)
            .assertCountEquals(0)
    }

    @Test
    fun unknownUnit_afterLoadShowsUnavailable_withRetryButton() {
        composeUnit("TST-NO-SUCH-UNIT")
        // The REAL final state (load finished, unit truly absent):
        // the message is correct here — and it must carry a retry.
        composeRule.waitUntil(timeoutMillis = WAIT_MS) {
            composeRule.onAllNodesWithText("غير متاحة", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onAllNodesWithText("إعادة المحاولة", substring = true)
            .fetchSemanticsNodes()
            .also { nodes ->
                assertTrue("the final branch must offer a retry", nodes.isNotEmpty())
            }
    }

    @Test
    fun preloadedState_rendersTheUnitDirectly() {
        // The Library path: the caller already holds the loaded
        // units, so the screen must not re-run its own load at all.
        val envelope = runBlocking { WataniRepository(context).getConcepts() }!!
        val preloaded = ConceptUnitsState(
            units = envelope.units.orEmpty(),
            loaded = true,
            cacheLoadFinished = true,
            unitCount = envelope.units.orEmpty().size,
            subjectCount = 1
        )
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                ConceptUnitScreen(
                    unitId = IMG_UNIT_ID,
                    onBack = {},
                    onOpenQuestionById = {},
                    preloadedState = preloaded
                )
            }
        }
        composeRule.waitUntil(timeoutMillis = WAIT_MS) {
            composeRule.onAllNodesWithText(IMG_TOPIC)
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onAllNodesWithText("غير متاحة", substring = true)
            .assertCountEquals(0)
    }

    @Test
    fun imageMissing_unitPageDrawsNoImage_andCheckReportsIncomplete() {
        val repo = WataniRepository(context)
        val envelope = runBlocking { repo.getConcepts() }!!
        val units: List<ConceptUnitDto> = envelope.units.orEmpty()
        // The state the new Library card acts on: pack present,
        // referenced image absent → the check reports incomplete.
        assertFalse(repo.conceptImagesComplete(units))
        composeUnit(IMG_UNIT_ID)
        composeRule.waitUntil(timeoutMillis = WAIT_MS) {
            composeRule.onAllNodesWithText(IMG_TOPIC)
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()
        composeRule.onAllNodesWithContentDescription(
            CONCEPT_IMAGE_DESCRIPTION, useUnmergedTree = true
        ).assertCountEquals(0)
    }

    @Test
    fun imageCompletion_landsTheImageOnTheUnitPage() {
        val repo = WataniRepository(context)
        val envelope = runBlocking { repo.getConcepts() }!!
        val units: List<ConceptUnitDto> = envelope.units.orEmpty()
        assertFalse(repo.conceptImagesComplete(units))
        // The completion path lands the missing file exactly where
        // downloadConceptImage installs it (same directory, same
        // validity rule) — the check flips, and the unit page then
        // draws the image from the local cache.
        val landed = repo.getConceptImageFile(IMG_PATH)
        landed.parentFile?.mkdirs()
        landed.writeBytes(Base64.decode(TINY_PNG_B64, Base64.DEFAULT))
        assertTrue(repo.conceptImagesComplete(units))

        composeUnit(IMG_UNIT_ID)
        composeRule.waitUntil(timeoutMillis = WAIT_MS) {
            composeRule.onAllNodesWithContentDescription(
                CONCEPT_IMAGE_DESCRIPTION, useUnmergedTree = true
            ).fetchSemanticsNodes().size == 1
        }
    }

    private fun composeUnit(unitId: String) {
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                ConceptUnitScreen(
                    unitId = unitId,
                    onBack = {},
                    onOpenQuestionById = {}
                )
            }
        }
    }

    private companion object {
        const val WAIT_MS = 15_000L
        const val IMG_UNIT_ID = "TST-FIX-IMG"
        const val IMG_TOPIC = "وحدة الإصلاح ذات الصورة"
        const val IMG_PATH = "concept-images/tst_fix_img.png"

        /** A 24x24 PNG; the production loader decodes by content. */
        const val TINY_PNG_B64 =
            "iVBORw0KGgoAAAANSUhEUgAAABgAAAAYCAIAAABvFaqvAAAAIklEQVR4nGOME1JhoAZg" +
                "ooopowaNGjRq0KhBowaNGkQRAACfRgDEvQHL5QAAAABJRU5ErkJggg=="

        val PACK_JSON = """
            {"version":1,"units":[
              {"id":"$IMG_UNIT_ID","subject":"القلبية","topic":"$IMG_TOPIC",
               "weight":10,"watani":5,"damascus":2,
               "image":"$IMG_PATH",
               "explanation":[{"h":"المحور","body":"نص شرح وحدة الإصلاح."}]}
            ]}
        """.trimIndent()
    }
}
