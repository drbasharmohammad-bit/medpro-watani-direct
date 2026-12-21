package sy.medpro.watani.crawl

import android.app.Application
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.io.FileOutputStream
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import sy.medpro.watani.ui.home.BankSection
import sy.medpro.watani.ui.host.DrawerScreensActions
import sy.medpro.watani.ui.host.DrawerScreensHost
import sy.medpro.watani.ui.host.DrawerScreensState
import sy.medpro.watani.ui.host.TabContentHost
import sy.medpro.watani.ui.host.TabHostActions
import sy.medpro.watani.ui.host.TabHostCallbacks
import sy.medpro.watani.ui.host.TabHostState
import sy.medpro.watani.ui.host.drawerGroups
import sy.medpro.watani.ui.host.drawerStandaloneItems
import sy.medpro.watani.ui.theme.ThemeMode
import sy.medpro.watani.ui.theme.WataniTheme
import sy.medpro.watani.ui.tools.TOOL_GROUPS
import sy.medpro.watani.ui.viewmodel.AppTab
import sy.medpro.watani.ui.viewmodel.MainViewModel
import sy.medpro.watani.ui.viewmodel.UiState

/**
 * Full-surface crawl (owner order 2026-12-21: inspect the whole
 * app, every interface, the way software companies do). One
 * composition walks EVERY destination the student can reach
 * from the top level — all 11 tabs through the real
 * [TabContentHost], every drawer title and every tools tile
 * through the real [DrawerScreensHost] — screenshotting each
 * and failing on a blank/black frame. The destination lists
 * are derived from the production sources of truth
 * (AppTab.entries, drawerStandaloneItems + drawerGroups,
 * TOOL_GROUPS), so a new tab/tile/title is crawled
 * automatically and cannot silently escape coverage.
 *
 * Honest limits: no signed-in session is seeded (Google
 * sign-in is never faked in CI), so gated tabs render their
 * real locked/emulator-blocked state — that state is what is
 * photographed and named in the manifest. Navigation itself
 * (tap, back stack) is not exercised; each destination is
 * composed directly, proving "every screen renders real
 * content without crashing", which the old selective proofs
 * never covered (28 of ~125 screens).
 */
@RunWith(AndroidJUnit4::class)
class CrawlProofTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private sealed interface Dest {
        val id: String
        val label: String
        data class Tab(val tab: AppTab) : Dest {
            override val id = "tab_${tab.name.lowercase()}"
            override val label = "تبويب ${tab.title}"
        }
        data class Drawer(val title: String, val kind: String) : Dest {
            override val id = "drawer_${title.hashCode().toUInt().toString(16)}"
            override val label = "$kind $title"
        }
    }

    private val switchOrActionTitles = setOf(
        "حماية العين والوضعية", "اهتزاز عند الخطأ",
        "الوضع الليلي", "Girl", "تسجيل الخروج"
    )

    private fun destinations(): List<Dest> {
        val tabs = AppTab.entries.map { Dest.Tab(it) }
        val drawerTitles = (drawerStandaloneItems +
            drawerGroups.flatMap { it.second })
            .filter { it !in switchOrActionTitles }
            .distinct()
            .map { Dest.Drawer(it, "درج") }
        val toolTitles = TOOL_GROUPS.flatMap { it.tools }
            .map { it.target }
            .distinct()
            .filter { title -> drawerTitles.none { it.title == title } }
            .map { Dest.Drawer(it, "أداة") }
        return tabs + drawerTitles + toolTitles
    }

    @Composable
    private fun CrawlRoot(dest: Dest, viewModel: MainViewModel) {
        when (dest) {
            is Dest.Tab -> TabContentHost(
                tab = dest.tab,
                viewModel = viewModel,
                state = TabHostState(
                    uiState = UiState(),
                    downloadedSections = emptyList(),
                    casesList = emptyList(),
                    bankSection = BankSection.WATANI,
                    girlMode = false
                ),
                actions = TabHostActions(
                    requestTab = { true },
                    openToolOrDrawer = {},
                    onOpenActivationForTab = {},
                    onRequireActivation = {},
                    onOpenDrawerScreen = {},
                    onReaderFullscreenChange = {}
                ),
                callbacks = TabHostCallbacks(
                    onOpenSubject = { _, _, _ -> },
                    onBankSectionChange = {}
                )
            )
            is Dest.Drawer -> DrawerScreensHost(
                title = dest.title,
                viewModel = viewModel,
                state = DrawerScreensState(
                    mistakesAutoReview = false,
                    tipsInitialSubject = null
                ),
                actions = DrawerScreensActions(
                    onDrawerScreenChange = {},
                    onMistakesAutoReviewChange = {},
                    onTipsSubjectChange = {},
                    onShowActivationPrompt = {}
                )
            )
        }
    }

    /** Distinct sampled colours: a real screen has many; a
     * black FLAG_SECURE frame or an empty shell has ~1. */
    private fun sampledColours(bitmap: Bitmap): Int {
        val colours = HashSet<Int>()
        val stepX = (bitmap.width / SAMPLE_GRID).coerceAtLeast(1)
        val stepY = (bitmap.height / SAMPLE_GRID).coerceAtLeast(1)
        var x = 0
        while (x < bitmap.width) {
            var y = 0
            while (y < bitmap.height) {
                colours.add(bitmap.getPixel(x, y))
                y += stepY
            }
            x += stepX
        }
        return colours.size
    }

    @Test
    fun crawlEveryTopLevelDestination() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val app = instrumentation.targetContext.applicationContext as Application
        val viewModel = MainViewModel(app)
        val dests = destinations()
        assertTrue("crawl catalog too small: ${dests.size}", dests.size >= MIN_DESTINATIONS)

        var current by mutableStateOf<Dest>(dests.first())
        composeRule.setContent {
            WataniTheme(mode = ThemeMode.LIGHT) { CrawlRoot(current, viewModel) }
        }

        val dir = instrumentation.targetContext.getExternalFilesDir(null)
        val manifest = StringBuilder()
        val failures = mutableListOf<String>()
        dests.forEachIndexed { index, dest ->
            composeRule.runOnUiThread { current = dest }
            composeRule.waitForIdle()
            Thread.sleep(SETTLE_MS)
            val bitmap = instrumentation.uiAutomation.takeScreenshot()
            val colours = sampledColours(bitmap)
            val name = "crawl_%03d_%s.png".format(index + 1, dest.id)
            val target = File(dir, name)
            FileOutputStream(target).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            bitmap.recycle()
            val ok = colours >= MIN_COLOURS && target.length() > MIN_PNG_BYTES
            if (!ok) failures.add("${dest.label} colours=$colours bytes=${target.length()}")
            manifest.append(
                "{\"index\":${index + 1},\"id\":\"${dest.id}\"," +
                    "\"label\":\"${dest.label}\",\"file\":\"$name\"," +
                    "\"colours\":$colours,\"bytes\":${target.length()},\"ok\":$ok}\n"
            )
            android.util.Log.i("CrawlProof", "${dest.label} colours=$colours ok=$ok")
        }
        File(dir, "crawl-manifest.jsonl").writeText(manifest.toString())
        assertTrue(
            "blank/black destinations: $failures",
            failures.isEmpty()
        )
    }

    private companion object {
        const val MIN_DESTINATIONS = 50
        const val SETTLE_MS = 900L
        const val SAMPLE_GRID = 40
        const val MIN_COLOURS = 12
        const val MIN_PNG_BYTES = 10_000L
    }
}
