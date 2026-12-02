package sy.medpro.watani.conceptimg

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import sy.medpro.watani.data.WataniRepository
import sy.medpro.watani.ui.concepts.CONCEPT_IMAGE_DESCRIPTION
import sy.medpro.watani.ui.concepts.ConceptUnitImage
import sy.medpro.watani.ui.theme.WataniTheme
import java.io.File
import java.io.FileOutputStream

/**
 * Concept clinical image — VISUAL proof (build 1.2.70, IMG).
 *
 * A synthetic clinical-style image is generated ON the device
 * (burgundy frame flush with the bitmap's edges, a gold inner
 * line and an ECG-like trace across the middle) and written into
 * the app's concept_images cache under a published-style path.
 * The production [ConceptUnitImage] is then composed in the unit
 * page's own arrangement (header lines, image, explanation text)
 * and screenshotted for the supervisor's eye check:
 *
 *  - the frame's edges must be VISIBLE on all four sides — any
 *    crop of the image content would cut them;
 *  - the trace must cross the whole width, undistorted;
 *  - the text below must start right under the image (no empty
 *    band, no overlap).
 *
 * A second composition of a unit whose file is absent asserts no
 * image node exists (the no-gap contract) — it is not shot.
 * Screenshots are pulled by
 * scripts/run-conceptimg-emulator-test.sh.
 */
@RunWith(AndroidJUnit4::class)
class ConceptImageProofTest {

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

    /** The eye-check image: content touches every edge, so any
     * crop is visible at a glance. 600x375 (8:5). */
    private fun proofBitmap(): Bitmap {
        val w = 600
        val h = 375
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)
        val burgundy = Paint().apply {
            color = Color.rgb(0x6B, 0x12, 0x2A)
            style = Paint.Style.STROKE
            strokeWidth = 14f
        }
        // Frame flush with the edges (inset by half the stroke).
        canvas.drawRect(7f, 7f, w - 7f, h - 7f, burgundy)
        val gold = Paint().apply {
            color = Color.rgb(0xB8, 0x96, 0x4A)
            style = Paint.Style.STROKE
            strokeWidth = 5f
        }
        canvas.drawRect(26f, 26f, w - 26f, h - 26f, gold)
        // ECG-like trace across the middle, edge to edge.
        val trace = Paint().apply {
            color = Color.rgb(0x6B, 0x12, 0x2A)
            style = Paint.Style.STROKE
            strokeWidth = 6f
        }
        val mid = h / 2f
        val path = Path().apply {
            moveTo(0f, mid)
            var x = 0f
            while (x < w) {
                lineTo(x + 30f, mid)
                lineTo(x + 42f, mid - 14f)
                lineTo(x + 54f, mid)
                lineTo(x + 66f, mid + 22f)
                lineTo(x + 78f, mid - 88f)
                lineTo(x + 90f, mid + 30f)
                lineTo(x + 102f, mid)
                lineTo(x + 150f, mid)
                x += 150f
            }
        }
        canvas.drawPath(path, trace)
        return bmp
    }

    @Test
    fun conceptCard_withCachedImage() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.context
        // Seed the cache through the production path computation.
        val repo = WataniRepository(context)
        val file = repo.getConceptImageFile(PROOF_PATH)
        file.parentFile?.mkdirs()
        FileOutputStream(file).use { out ->
            proofBitmap().compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        assertTrue("proof image must be seeded", file.exists() && file.length() > 0)

        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(androidx.compose.material3.MaterialTheme.colorScheme.background)
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Text("القلبية", fontSize = 13.sp)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("احتشاء العضلة القلبية الحاد", fontSize = 19.sp)
                    Spacer(modifier = Modifier.height(14.dp))
                    ConceptUnitImage(imagePath = PROOF_PATH)
                    Spacer(modifier = Modifier.height(14.dp))
                    Text("شرح الفكرة", fontSize = 16.sp)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        "يُظهر التخطيط ارتفاع القطعة ST في الاتجاهات الأمامية — " +
                            "والصورة أعلاه من كاش الجهاز نفسه، بلا أي اتصال بالشبكة.",
                        fontSize = 14.sp
                    )
                }
            }
        }
        composeRule.waitUntil(timeoutMillis = WAIT_MS) {
            composeRule.onAllNodesWithContentDescription(
                CONCEPT_IMAGE_DESCRIPTION, useUnmergedTree = true
            ).fetchSemanticsNodes().size == 1
        }
        shoot("concept_image_proof.png")
    }

    @Test
    fun conceptCard_withMissingFile_showsNoImageNode() {
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Text("وحدة بلا ملف صورة على الجهاز", fontSize = 19.sp)
                    Spacer(modifier = Modifier.height(14.dp))
                    ConceptUnitImage(imagePath = MISSING_PATH)
                    Text("شرح الفكرة", fontSize = 16.sp)
                }
            }
        }
        composeRule.waitForIdle()
        Thread.sleep(800)
        composeRule.onAllNodesWithContentDescription(
            CONCEPT_IMAGE_DESCRIPTION, useUnmergedTree = true
        ).assertCountEquals(0)
    }

    private companion object {
        const val WAIT_MS = 15_000L
        const val PROOF_PATH = "concept-images/proof_stemi.png"
        const val MISSING_PATH = "concept-images/proof_absent.png"
    }
}
