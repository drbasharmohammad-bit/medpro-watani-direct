package sy.medpro.watani.coverage

import android.app.UiAutomation
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import sy.medpro.watani.data.ConceptUnitDto
import sy.medpro.watani.ui.concepts.ConceptsSubjectsScreen
import sy.medpro.watani.ui.theme.ThemeMode
import sy.medpro.watani.ui.theme.WataniTheme
import sy.medpro.watani.ui.theme.girlBackgroundBrush
import sy.medpro.watani.ui.tools.ToolsScreen
import java.io.File
import java.io.FileOutputStream

/**
 * Build 1.2.68 tablet-compat proof (owner order 2 Dec 2026: «توافق
 * التاب» — no stretched phone UI). The CI job resizes the emulator
 * display to a tablet window (1600x2560 @ density 320 = 800 dp
 * wide, smallest-width ≥ 600 dp) before running this suite. The
 * sections the theme audit touched must lay out by the app's own
 * tablet pattern (WidthBreakpoints / gridColumns from the 1.2.5
 * tablet pass): card grids widen by adding a column (2 → 3 here),
 * never by stretching the two phone tiles. Screenshots are pulled
 * and inspected one by one; the width probe assertion proves the
 * tablet breakpoint was really active while they were taken.
 */
class TabletLayoutProofTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Composable
    private fun ProofRoot(mode: ThemeMode, content: @Composable () -> Unit) {
        val backdrop = if (mode == ThemeMode.GIRL) {
            Modifier.background(girlBackgroundBrush())
        } else {
            Modifier.background(MaterialTheme.colorScheme.background)
        }
        Box(modifier = Modifier.fillMaxSize().then(backdrop)) { content() }
    }

    private fun shoot(name: String) {
        composeRule.waitForIdle()
        Thread.sleep(SETTLE_MS)
        dismissSystemDialogs()
        val automation: UiAutomation = InstrumentationRegistry.getInstrumentation().uiAutomation
        val bitmap = automation.takeScreenshot() ?: error("takeScreenshot returned null")
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dir = context.getExternalFilesDir(null) ?: context.filesDir
        FileOutputStream(File(dir, "$name.png")).use { out ->
            bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
        }
        bitmap.recycle()
    }

    private fun dismissSystemDialogs() {
        val automation: UiAutomation = InstrumentationRegistry.getInstrumentation().uiAutomation
        repeat(3) {
            val root = automation.rootInActiveWindow ?: return
            val node = root.findAccessibilityNodeInfosByText("Wait").firstOrNull()
                ?: root.findAccessibilityNodeInfosByText("Close app").firstOrNull()
            if (node == null) return
            if (node.text?.toString() == "Wait") {
                node.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)
                Thread.sleep(600)
            } else {
                return
            }
        }
    }

    /** Asserts the composition really sees a tablet-width window. */
    @Composable
    private fun AssertTabletWidth() {
        val widthDp = LocalConfiguration.current.screenWidthDp
        assertTrue(
            "tablet proof needs smallest width >= 600 dp, got $widthDp",
            widthDp >= 600
        )
    }

    private fun fakeUnits(): List<ConceptUnitDto> = listOf(
        ConceptUnitDto(
            id = "tab-u1", subject = "القلبية", topic = "احتشاء العضلة القلبية",
            weight = 5, watani = 12, damascus = 8,
            explanation = null, traps = null, selfTest = null,
            diffTable = null, crossLinks = null, mnemonic = null
        ),
        ConceptUnitDto(
            id = "tab-u2", subject = "القلبية", topic = "قصور القلب",
            weight = 4, watani = 9, damascus = 6,
            explanation = null, traps = null, selfTest = null,
            diffTable = null, crossLinks = null, mnemonic = null
        ),
        ConceptUnitDto(
            id = "tab-u3", subject = "التوليد", topic = "ما قبل الإرجاج",
            weight = 5, watani = 7, damascus = 5,
            explanation = null, traps = null, selfTest = null,
            diffTable = null, crossLinks = null, mnemonic = null
        ),
        ConceptUnitDto(
            id = "tab-u4", subject = "الباطنة", topic = "السكري",
            weight = 3, watani = 6, damascus = 4,
            explanation = null, traps = null, selfTest = null,
            diffTable = null, crossLinks = null, mnemonic = null
        )
    )

    @Test
    fun tools_dark_tablet() {
        composeRule.setContent {
            WataniTheme(mode = ThemeMode.DARK) {
                AssertTabletWidth()
                ProofRoot(ThemeMode.DARK) { ToolsScreen(onToolClick = {}) }
            }
        }
        shoot("tablet_dark_tools")
    }

    @Test
    fun tools_girl_tablet() {
        composeRule.setContent {
            WataniTheme(mode = ThemeMode.GIRL) {
                AssertTabletWidth()
                ProofRoot(ThemeMode.GIRL) { ToolsScreen(onToolClick = {}) }
            }
        }
        shoot("tablet_girl_tools")
    }

    @Test
    fun concepts_girl_tablet() {
        composeRule.setContent {
            WataniTheme(mode = ThemeMode.GIRL) {
                AssertTabletWidth()
                ProofRoot(ThemeMode.GIRL) {
                    ConceptsSubjectsScreen(units = fakeUnits(), onSubjectClick = {}, onBack = {})
                }
            }
        }
        shoot("tablet_girl_concepts")
    }

    // tabletCardsRoomy (owner's tablet report 2026-12-12): the
    // light theme is what the owner photographed — chapter and
    // subject cards crushed to 3 columns with titles breaking
    // mid-word. Long subject names prove the roomy 2-column grid.
    @Test
    fun tools_light_tablet() {
        composeRule.setContent {
            WataniTheme(mode = ThemeMode.LIGHT) {
                AssertTabletWidth()
                ProofRoot(ThemeMode.LIGHT) { ToolsScreen(onToolClick = {}) }
            }
        }
        shoot("tablet_light_tools")
    }

    @Test
    fun concepts_light_tablet() {
        val longNames = listOf(
            "الاضطرابات العضلية الهيكلية", "أخطاء الاستقلاب الوراثية",
            "السكري واضطرابات الغدد", "المشكلات التطورية والطفل ذو الاحتياجات الخاصة",
            "الحوادث والتسممات", "الصحة العالمية للطفل"
        )
        val units = longNames.mapIndexed { i, name ->
            ConceptUnitDto(
                id = "tab-long-$i", subject = name, topic = "موضوع $i",
                weight = 5, watani = 12, damascus = 8,
                explanation = null, traps = null, selfTest = null,
                diffTable = null, crossLinks = null, mnemonic = null
            )
        }
        composeRule.setContent {
            WataniTheme(mode = ThemeMode.LIGHT) {
                AssertTabletWidth()
                ProofRoot(ThemeMode.LIGHT) {
                    ConceptsSubjectsScreen(units = units, onSubjectClick = {}, onBack = {})
                }
            }
        }
        shoot("tablet_light_concepts")
    }

    private companion object {
        const val SETTLE_MS = 900L
    }
}
