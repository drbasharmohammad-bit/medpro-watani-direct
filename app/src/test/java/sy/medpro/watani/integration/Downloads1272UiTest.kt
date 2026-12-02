package sy.medpro.watani.integration

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import sy.medpro.watani.data.ManifestFileEntry
import sy.medpro.watani.ui.davidson.DavDownloadRow
import sy.medpro.watani.ui.davidson.DavStrings
import sy.medpro.watani.ui.home.SectionCard
import sy.medpro.watani.ui.theme.WataniTheme

/**
 * Layer 3 — build 1.2.72 downloads fold-in, the two visible
 * surfaces:
 *
 *  - D1: a bank section card in its bundle phase shows the
 *    bundle counter («جارٍ إكمال الشروحات 4/12») in place of the
 *    bare «جارٍ التحميل» — on 1.2.71 the phase after the section
 *    file landed was indistinguishable from a hang.
 *  - D2: the Davidson track download row shows the file counter
 *    while the manager's round runs, and a decided failure text
 *    when a round ends in failure — never silence.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w800dp-h1280dp")
class Downloads1272UiTest {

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
    fun sectionCard_bundlePhase_showsTheBundleCounter() {
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                SectionCard(
                    path = "questions/قلبية.json",
                    displayName = "قلبية",
                    entry = ManifestFileEntry(hash = null, size = null, count = 120, version = null),
                    isDownloaded = false,
                    isDownloading = true,
                    downloadProgress = 1f,
                    bundleProgressText = "جارٍ إكمال الشروحات 4/12",
                    onDownloadClick = {},
                    onOpenClick = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("جارٍ إكمال الشروحات 4/12", substring = true)
            .assertIsDisplayed()
    }

    @Test
    fun davidsonDownloadRow_showsCounterWhileRunning() {
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                DavDownloadRow(
                    downloading = true,
                    downloaded = false,
                    strings = DavStrings("ar"),
                    onDownload = {},
                    progressText = "جارٍ التحميل 3/25"
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("جارٍ التحميل 3/25").assertIsDisplayed()
    }

    @Test
    fun davidsonDownloadRow_failureIsADecidedText() {
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                DavDownloadRow(
                    downloading = false,
                    downloaded = false,
                    strings = DavStrings("ar"),
                    onDownload = {},
                    failureText = "فشل تحميل المسار — تحقق من الاتصال وحاول مجددًا."
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText(
            "فشل تحميل المسار — تحقق من الاتصال وحاول مجددًا."
        ).assertIsDisplayed()
    }
}
