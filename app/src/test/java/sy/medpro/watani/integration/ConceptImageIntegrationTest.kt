package sy.medpro.watani.integration

import android.content.Context
import android.util.Base64
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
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
import sy.medpro.watani.data.WataniRepository
import sy.medpro.watani.ui.concepts.CONCEPT_IMAGE_DESCRIPTION
import sy.medpro.watani.ui.concepts.ConceptUnitScreen
import sy.medpro.watani.ui.theme.WataniTheme

/**
 * Layer 3 — 1.2.70 IMG end-to-end proof: a concepts pack is seeded
 * into the app's own sections_cache (the production read path,
 * legacy-migration included) with THREE units —
 *
 *  - TST-IMG: carries an `image` reference whose file IS seeded
 *    into the concept_images cache dir;
 *  - TST-MISSING: carries an `image` reference whose file is NOT
 *    on the device;
 *  - TST-PLAIN: carries no `image` field at all (the pre-IMG pack
 *    shape).
 *
 * The REAL [ConceptUnitScreen] is then composed offline (no
 * network is touched anywhere in this suite — the screens are
 * cache-first and the image composable reads local files only):
 *
 *  - TST-IMG draws its clinical image from the cache, above the
 *    explanation block;
 *  - TST-PLAIN and TST-MISSING draw NO image node at all — no
 *    placeholder, no reserved slot; the page is today's page.
 *
 * The repository completeness check behind the pack download's
 * bundle rule is asserted on the same fixtures: incomplete while
 * TST-MISSING's file is absent, complete once it lands, and an
 * unusable reference is refused without any fetch.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w800dp-h1280dp")
class ConceptImageIntegrationTest {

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
        // Only TST-IMG's image is on the device; TST-MISSING's is not.
        val repo = WataniRepository(context)
        val cached = repo.getConceptImageFile(IMG_PATH)
        cached.parentFile?.mkdirs()
        cached.writeBytes(Base64.decode(TINY_PNG_B64, Base64.DEFAULT))
    }

    @Test
    fun unitWithCachedImage_drawsItFromCacheAboveTheExplanation() {
        composeUnit(IMG_UNIT_ID)
        composeRule.waitUntil(timeoutMillis = WAIT_MS) {
            composeRule.onAllNodesWithContentDescription(
                CONCEPT_IMAGE_DESCRIPTION, useUnmergedTree = true
            ).fetchSemanticsNodes().size == 1
        }
        // The topic text legitimately appears on more than one
        // node of the composed page (header card + section label),
        // so existence is asserted over all matches, exactly as
        // the sibling tests below do — the ordering proof itself
        // lives in assertImageSitsAboveTheExplanation.
        composeRule.waitUntil(timeoutMillis = WAIT_MS) {
            composeRule.onAllNodesWithText(IMG_TOPIC)
                .fetchSemanticsNodes().isNotEmpty()
        }
        assertImageSitsAboveTheExplanation()
    }

    @Test
    fun unitWithoutImageField_drawsNoImageNode() {
        composeUnit(PLAIN_UNIT_ID)
        composeRule.waitUntil(timeoutMillis = WAIT_MS) {
            composeRule.onAllNodesWithText(PLAIN_TOPIC)
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onAllNodesWithContentDescription(
            CONCEPT_IMAGE_DESCRIPTION, useUnmergedTree = true
        ).assertCountEquals(0)
        // The rest of the page is intact — explanation included.
        composeRule.onNodeWithText("شرح الفكرة").assertExists()
    }

    @Test
    fun unitWithImageFieldButMissingFile_drawsNoImageNodeAndFetchesNothing() {
        composeUnit(MISSING_UNIT_ID)
        composeRule.waitUntil(timeoutMillis = WAIT_MS) {
            composeRule.onAllNodesWithText(MISSING_TOPIC)
                .fetchSemanticsNodes().isNotEmpty()
        }
        // Give the image loader its chance: the file is absent, so
        // the node must never appear (the screen fetches nothing).
        composeRule.waitForIdle()
        composeRule.onAllNodesWithContentDescription(
            CONCEPT_IMAGE_DESCRIPTION, useUnmergedTree = true
        ).assertCountEquals(0)
        composeRule.onNodeWithText("شرح الفكرة").assertExists()
    }

    @Test
    fun completenessCheckReflectsTheCacheAndBadReferencesAreRefused() {
        val repo = WataniRepository(context)
        val envelope = runBlocking { repo.getConcepts() }!!
        val units = envelope.units.orEmpty()
        assertTrue(units.size == 3)
        // TST-MISSING's file is absent: the bundle is incomplete.
        assertFalse(repo.conceptImagesComplete(units))
        // Land the missing file (what the pack download does):
        // the same check now passes.
        val missing = repo.getConceptImageFile(MISSING_PATH)
        missing.parentFile?.mkdirs()
        missing.writeBytes(Base64.decode(TINY_PNG_B64, Base64.DEFAULT))
        assertTrue(repo.conceptImagesComplete(units))
        // An unusable reference is refused with no fetch at all.
        val refused = runBlocking { repo.downloadConceptImage("../escape.png") }
        assertTrue(refused.isFailure)
        val blank = runBlocking { repo.downloadConceptImage("  ") }
        assertTrue(blank.isFailure)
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

    /** Composition-order proof (the QuestionFigures pattern):
     * depth-first semantics order = layout order — the image node
     * precedes the «شرح الفكرة» block title. */
    private fun assertImageSitsAboveTheExplanation() {
        val ordered = mutableListOf<androidx.compose.ui.semantics.SemanticsNode>()
        fun walk(node: androidx.compose.ui.semantics.SemanticsNode) {
            ordered += node
            node.children.forEach(::walk)
        }
        walk(composeRule.onRoot(useUnmergedTree = true).fetchSemanticsNode())
        fun descriptions(node: androidx.compose.ui.semantics.SemanticsNode): List<String> =
            if (androidx.compose.ui.semantics.SemanticsProperties.ContentDescription in node.config) {
                node.config[androidx.compose.ui.semantics.SemanticsProperties.ContentDescription]
            } else {
                emptyList()
            }
        fun nodeText(node: androidx.compose.ui.semantics.SemanticsNode): String =
            if (androidx.compose.ui.semantics.SemanticsProperties.Text in node.config) {
                node.config[androidx.compose.ui.semantics.SemanticsProperties.Text]
                    .joinToString("") { it.text }
            } else {
                ""
            }
        val imageIndex = ordered.indexOfFirst {
            CONCEPT_IMAGE_DESCRIPTION in descriptions(it)
        }
        val explanationIndex = ordered.indexOfFirst { nodeText(it) == "شرح الفكرة" }
        assertTrue("image node must exist", imageIndex >= 0)
        assertTrue("explanation title must exist", explanationIndex >= 0)
        assertTrue("image must sit above the explanation", imageIndex < explanationIndex)
    }

    private companion object {
        const val WAIT_MS = 15_000L
        const val IMG_UNIT_ID = "TST-IMG"
        const val MISSING_UNIT_ID = "TST-MISSING"
        const val PLAIN_UNIT_ID = "TST-PLAIN"
        const val IMG_TOPIC = "احتشاء العضلة القلبية بصورة"
        const val MISSING_TOPIC = "وحدة صورتها غير منزّلة"
        const val PLAIN_TOPIC = "وحدة بلا صورة أصلًا"
        const val IMG_PATH = "concept-images/tst_img.png"
        const val MISSING_PATH = "concept-images/tst_missing.png"

        /** A 24x24 PNG; the production loader decodes by content,
         * so these bytes stand in for a published image file. */
        const val TINY_PNG_B64 =
            "iVBORw0KGgoAAAANSUhEUgAAABgAAAAYCAIAAABvFaqvAAAAIklEQVR4nGOME1JhoAZg" +
                "ooopowaNGjRq0KhBowaNGkQRAACfRgDEvQHL5QAAAABJRU5ErkJggg=="

        val PACK_JSON = """
            {"version":1,"units":[
              {"id":"$IMG_UNIT_ID","subject":"القلبية","topic":"$IMG_TOPIC",
               "weight":10,"watani":5,"damascus":2,
               "image":"$IMG_PATH",
               "explanation":[{"h":"المحور","body":"نص شرح الوحدة ذات الصورة."}]},
              {"id":"$MISSING_UNIT_ID","subject":"القلبية","topic":"$MISSING_TOPIC",
               "weight":9,"watani":4,"damascus":1,
               "image":"$MISSING_PATH",
               "explanation":[{"h":"المحور","body":"نص شرح الوحدة ذات المرجع الناقص."}]},
              {"id":"$PLAIN_UNIT_ID","subject":"القلبية","topic":"$PLAIN_TOPIC",
               "weight":8,"watani":3,"damascus":1,
               "explanation":[{"h":"المحور","body":"نص شرح الوحدة بلا صورة."}]}
            ]}
        """.trimIndent()
    }
}
