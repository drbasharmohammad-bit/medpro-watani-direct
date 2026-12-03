package sy.medpro.watani.conceptscomplete

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import sy.medpro.watani.ui.concepts.ConceptsImagesIncompleteCard
import sy.medpro.watani.ui.theme.WataniTheme
import java.io.File
import java.io.FileOutputStream

/**
 * «استكمال الصور» — VISUAL proof (build 1.2.72).
 *
 * The REAL [ConceptsImagesIncompleteCard] is composed in the two
 * states the doctor's 1.2.71 device never got to see properly:
 *
 *  1. RUNNING mid-image-phase (118 of 236 landed): the bar sits
 *     inside its last stretch AND the live counter «118/236» and
 *     the «إلغاء» button are on the card — on 1.2.71 this exact
 *     moment showed a bar frozen at 0.9 with no counter and no
 *     cancel, for over an hour.
 *  2. PARTIAL end state (12 images remaining): the decided
 *     «بقيت 12 صورة» line with the retry button offered again.
 *
 * Both compositions are asserted at the semantics level first
 * (the counter/cancel/remaining nodes must exist), then shot for
 * the supervisor's eye check. Screenshots are pulled by
 * scripts/run-conceptscomplete-emulator-test.sh.
 */
@RunWith(AndroidJUnit4::class)
class ConceptsCompletionProofTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun shoot(name: String) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        composeRule.waitForIdle()
        runCatching {
            val automation = instrumentation.uiAutomation
            for (window in automation.windows) {
                val root = window.root ?: continue
                val anrNodes = root.findAccessibilityNodeInfosByText("isn't responding")
                if (anrNodes.isNullOrEmpty()) continue
                val waitNode = root.findAccessibilityNodeInfosByText("Wait")
                    ?.firstOrNull()
                waitNode?.performAction(
                    android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK
                )
                Thread.sleep(900)
            }
        }
        Thread.sleep(600)
        val bitmap = instrumentation.uiAutomation.takeScreenshot()
        // 1.2.72 screenshot-path fix (diagnosed from run 46999699041's
        // artifact): write into the APP package's external files dir —
        // the run-dark pattern that demonstrably pulls back real PNGs.
        // The test package's dir (instrumentation.context, the old
        // first choice) is blocked for the host-side pull under scoped
        // storage, so both "screenshots" came back as ~118-byte
        // permission-denied error texts while the test itself passed.
        val dir = instrumentation.targetContext.getExternalFilesDir(null)
            ?: instrumentation.context.getExternalFilesDir(null)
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
    fun completionRunning_counterAndCancelOnTheCard() {
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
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
                        onCancelClick = {}
                    )
                }
            }
        }
        composeRule.waitUntil(timeoutMillis = WAIT_MS) {
            composeRule.onAllNodesWithText("118/236")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onAllNodesWithText("إلغاء").assertCountEquals(1)
        shoot("concepts_completion_progress.png")
    }

    @Test
    fun completionPartial_remainingStateOnTheCard() {
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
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
        }
        composeRule.waitUntil(timeoutMillis = WAIT_MS) {
            composeRule.onAllNodesWithText("بقيت 12 صورة", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        shoot("concepts_completion_partial.png")
    }

    private companion object {
        const val WAIT_MS = 15_000L
    }
}
