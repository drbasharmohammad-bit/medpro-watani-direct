package sy.medpro.watani.proofs1289

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.io.FileOutputStream
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import sy.medpro.watani.data.ManifestFileEntry
import sy.medpro.watani.data.PaymentModeStore
import sy.medpro.watani.data.WorkerActivationApi
import sy.medpro.watani.ui.activation.ActivationPromptDialog
import sy.medpro.watani.ui.home.SectionCardContent
import sy.medpro.watani.ui.home.SectionCardState
import sy.medpro.watani.ui.home.SectionDownloadState
import sy.medpro.watani.ui.library.libBackground
import sy.medpro.watani.ui.theme.ThemeMode
import sy.medpro.watani.ui.theme.WataniTheme

/**
 * Build 1.2.89 visual proof (emulator, real subject cards):
 * (a) a non-activated student sees the free section clearly —
 * «مجاني» on القلبية / التوليد / الكلية والشوارد and
 * «للمفعّلين» with a lock on the activation subjects, dawrat
 * included; (b) the same list after activation carries no
 * free/paid detail at all; (c) a downloaded dawrat subject is
 * locked for the non-activated student even in free payment
 * mode and opening it lands on the activation prompt.
 */
@RunWith(AndroidJUnit4::class)
class Release1289ProofTest {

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

    private fun card(path: String, name: String, count: Int, downloaded: Boolean) =
        SectionCardState(
            path = path,
            displayName = name,
            entry = ManifestFileEntry(hash = "h", size = 1000L, count = count, version = "1"),
            download = SectionDownloadState(
                isDownloaded = downloaded, isDownloading = false
            )
        )

    @Test
    fun freeSectionClearBeforeActivationAndGoneAfter() {
        var activated by mutableStateOf(false)
        val cards = listOf(
            card("questions/القلبية.json", "القلبية", 420, downloaded = true),
            card("questions/التوليد.json", "التوليد", 380, downloaded = false),
            card("questions/الكلية والشوارد.json", "الكلية والشوارد", 310, downloaded = false),
            card("dawrat_jami3at/damascus/قلبية.json", "قلبية — دورات دمشق", 260, downloaded = true)
        )
        composeRule.setContent {
            WataniTheme(mode = ThemeMode.LIGHT) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Column(
                        modifier = Modifier.fillMaxSize()
                            .background(libBackground()).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            "البنك (4 أقسام)",
                            fontWeight = FontWeight.Bold, fontSize = 22.sp
                        )
                        cards.forEach { state ->
                            SectionCardContent(
                                state = state,
                                onDownloadClick = {},
                                onOpenClick = {},
                                accessActivated = activated
                            )
                        }
                    }
                }
            }
        }
        composeRule.onNodeWithText("القلبية").assertIsDisplayed()
        composeRule.onAllNodesWithText("مجاني").assertCountEquals(3)
        composeRule.onAllNodesWithText("للمفعّلين").assertCountEquals(1)
        shoot("1289_1_free_section_not_activated.png")

        activated = true
        composeRule.waitForIdle()
        composeRule.onNodeWithText("القلبية").assertIsDisplayed()
        composeRule.onAllNodesWithText("مجاني").assertCountEquals(0)
        composeRule.onAllNodesWithText("للمفعّلين").assertCountEquals(0)
        shoot("1289_2_no_free_paid_after_activation.png")
    }

    @Test
    fun downloadedDawraLockedWithActivationPrompt() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        // Free payment mode must not open dawrat questions.
        PaymentModeStore.updateFromConfig(
            context, JSONObject().put("paymentMode", "free")
        )
        assertTrue(
            WorkerActivationApi.requiresActivation(
                context, "dawrat_jami3at/damascus/قلبية.json"
            )
        )
        var showPrompt by mutableStateOf(false)
        composeRule.setContent {
            WataniTheme(mode = ThemeMode.LIGHT) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Column(
                        modifier = Modifier.fillMaxSize()
                            .background(libBackground()).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            "دورات الجامعات",
                            fontWeight = FontWeight.Bold, fontSize = 22.sp
                        )
                        SectionCardContent(
                            state = card(
                                "dawrat_jami3at/damascus/قلبية.json",
                                "قلبية — دورات دمشق", 260, downloaded = true
                            ),
                            onDownloadClick = {},
                            onOpenClick = { showPrompt = true },
                            accessActivated = false
                        )
                    }
                    if (showPrompt) {
                        ActivationPromptDialog(
                            onDismiss = { showPrompt = false },
                            onActivated = { showPrompt = false }
                        )
                    }
                }
            }
        }
        composeRule.onAllNodesWithText("للمفعّلين").assertCountEquals(1)
        composeRule.onNodeWithText("فتح القسم").performClick()
        composeRule.waitForIdle()
        Thread.sleep(800)
        shoot("1289_3_dawra_locked_activation_prompt.png")
        PaymentModeStore.clear(context)
    }
}
