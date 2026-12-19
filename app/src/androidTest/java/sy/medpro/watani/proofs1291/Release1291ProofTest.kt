package sy.medpro.watani.proofs1291

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.io.FileOutputStream
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import sy.medpro.watani.data.FullDawraLock
import sy.medpro.watani.data.ManifestFileEntry
import sy.medpro.watani.ui.home.FullDawraEntryCard
import sy.medpro.watani.ui.home.FullDawraListScreen
import sy.medpro.watani.ui.home.FullDawraListState
import sy.medpro.watani.ui.theme.WataniTheme

/**
 * 1.2.91 visual proof: «دورة كاملة» by years is open — the entry
 * card carries no lock badge, and the dawra list renders the
 * named national sessions (2018–2025) from the manifest counts.
 */
@RunWith(AndroidJUnit4::class)
class Release1291ProofTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun shoot(name: String) {
        composeRule.waitForIdle()
        Thread.sleep(800)
        val bitmap = InstrumentationRegistry.getInstrumentation()
            .uiAutomation.takeScreenshot()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val dir = instrumentation.context.getExternalFilesDir(null)
            ?: instrumentation.targetContext.getExternalFilesDir(null)
        FileOutputStream(File(dir, name)).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
    }

    @Test
    fun entryCardOpenAndDawraListByYears() {
        assertFalse(FullDawraLock.isLocked)
        val files = linkedMapOf(
            "dawrat_sessions/آب وتموز 2025.json" to 240,
            "dawrat_sessions/تشرين 2024.json" to 240,
            "dawrat_sessions/أيار 2024.json" to 240,
            "dawrat_sessions/تشرين 2023.json" to 240,
            "dawrat_sessions/آذار 2023.json" to 241,
            "dawrat_sessions/أيلول 2022.json" to 239,
            "dawrat_sessions/آذار 2022.json" to 241,
            "dawrat_sessions/تشرين 2021.json" to 240,
            "dawrat_sessions/حزيران 2021.json" to 242,
            "dawrat_sessions/تشرين 2020.json" to 236,
            "dawrat_sessions/حزيران 2020.json" to 234,
            "dawrat_sessions/تشرين 2019.json" to 247,
            "dawrat_sessions/شباط 2019.json" to 182,
            "dawrat_sessions/تشرين 2018.json" to 242
        ).mapValues { (_, count) ->
            ManifestFileEntry(hash = "proof", size = 1L, count = count, version = "proof")
        }
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                Column(modifier = Modifier.padding(16.dp)) {
                    FullDawraEntryCard(onClick = {})
                }
            }
        }
        composeRule.onNodeWithText("دورة كاملة").assertIsDisplayed()
        composeRule.onNodeWithText(FullDawraLock.LOCK_BADGE).assertDoesNotExist()
        shoot("1291_1_dawra_entry_open.png")
    }

    @Test
    fun dawraListByYears() {
        val files = linkedMapOf(
            "dawrat_sessions/آب وتموز 2025.json" to 240,
            "dawrat_sessions/تشرين 2024.json" to 240,
            "dawrat_sessions/أيار 2024.json" to 240,
            "dawrat_sessions/تشرين 2023.json" to 240,
            "dawrat_sessions/آذار 2023.json" to 241,
            "dawrat_sessions/أيلول 2022.json" to 239,
            "dawrat_sessions/آذار 2022.json" to 241,
            "dawrat_sessions/تشرين 2021.json" to 240,
            "dawrat_sessions/حزيران 2021.json" to 242,
            "dawrat_sessions/تشرين 2020.json" to 236,
            "dawrat_sessions/حزيران 2020.json" to 234,
            "dawrat_sessions/تشرين 2019.json" to 247,
            "dawrat_sessions/شباط 2019.json" to 182,
            "dawrat_sessions/تشرين 2018.json" to 242
        ).mapValues { (_, count) ->
            ManifestFileEntry(hash = "proof", size = 1L, count = count, version = "proof")
        }
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                FullDawraListScreen(
                    state = FullDawraListState(
                        inputs = emptyList(),
                        loading = false,
                        files = files
                    ),
                    onDawraClick = {},
                    onBack = {}
                )
            }
        }
        composeRule.onNodeWithText("آب وتموز 2025").assertIsDisplayed()
        shoot("1291_2_dawra_list_years.png")
    }
}
