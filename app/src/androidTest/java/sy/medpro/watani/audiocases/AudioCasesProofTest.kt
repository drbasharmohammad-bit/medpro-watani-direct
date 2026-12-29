package sy.medpro.watani.audiocases

import android.app.UiAutomation
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.io.FileOutputStream
import org.junit.Rule
import org.junit.Test
import sy.medpro.watani.data.ClinicalCaseDto
import sy.medpro.watani.data.ToolsContent
import sy.medpro.watani.data.ToolsContentRepository
import sy.medpro.watani.ui.cases.CasePlayerScreen
import sy.medpro.watani.ui.newtools.AudioCaseGame
import sy.medpro.watani.ui.newtools.AudioCasePlayScreen
import sy.medpro.watani.ui.newtools.AudioCasesToolScreen
import sy.medpro.watani.ui.newtools.AudioStage
import sy.medpro.watani.ui.newtools.appToolTheme
import sy.medpro.watani.ui.theme.ThemeMode
import sy.medpro.watani.ui.theme.WataniTheme

/**
 * Audio-cases proof (200 English + German narration): renders the
 * real list / player / investigations / question / result screens
 * and a German case with its narration player, from seeded local
 * content (no network, no account). The same suite runs on the
 * phone emulator and on the tablet-sized window; screenshots are
 * pulled as CI artifacts and inspected.
 */
class AudioCasesProofTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @Composable
    private fun ProofRoot(content: @Composable () -> Unit) {
        Box(
            modifier = Modifier.fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) { content() }
    }

    private fun shoot(name: String) {
        composeRule.waitForIdle()
        Thread.sleep(SETTLE_MS)
        val automation: UiAutomation =
            InstrumentationRegistry.getInstrumentation().uiAutomation
        val bitmap = automation.takeScreenshot()
            ?: error("takeScreenshot returned null")
        val dir = context.getExternalFilesDir(null) ?: context.filesDir
        FileOutputStream(File(dir, "$name.png")).use { out ->
            bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
        }
        bitmap.recycle()
    }

    /** Two seconds of 440 Hz WAV — a real playable narration stand-in. */
    private fun wavBytes(): ByteArray {
        val sampleRate = 8000
        val samples = sampleRate * 2
        val data = ByteArray(44 + samples * 2)
        fun putInt(off: Int, v: Int) {
            for (i in 0..3) data[off + i] = (v shr (8 * i)).toByte()
        }
        fun putShort(off: Int, v: Int) {
            data[off] = v.toByte(); data[off + 1] = (v shr 8).toByte()
        }
        "RIFF".toByteArray().copyInto(data, 0)
        putInt(4, 36 + samples * 2)
        "WAVEfmt ".toByteArray().copyInto(data, 8)
        putInt(16, 16); putShort(20, 1); putShort(22, 1)
        putInt(24, sampleRate); putInt(28, sampleRate * 2)
        putShort(32, 2); putShort(34, 16)
        "data".toByteArray().copyInto(data, 36)
        putInt(40, samples * 2)
        for (i in 0 until samples) {
            val v = (kotlin.math.sin(2 * Math.PI * 440 * i / sampleRate) * 8000).toInt()
            putShort(44 + i * 2, v)
        }
        return data
    }

    private fun caseJson(number: Int, title: String, specialty: String): String {
        val wav = wavBytes()
        val sha = ToolsContent.sha256Hex(wav)
        val extracted = "tools/audio_cases/audio/00$number-proof.mp3"
        val repo = ToolsContentRepository(context)
        val file = repo.localFile(extracted)
        file.parentFile?.mkdirs()
        file.writeBytes(wav)
        return """
        {"format_version":"1.0","tool":"audio_cases","id":"audio-0$number",
         "number":$number,"slug":"proof-$number","title":"$title",
         "specialty":"$specialty","intro":"$specialty — English listening case.",
         "audio":{"file":"tools/audio_cases/audio/pack-01.mp3","sha256":"$sha",
                  "size":${wav.size},"duration_sec":59,"pack_offset":0,
                  "pack_length":${wav.size},"pack_sha256":"$sha",
                  "pack_size":${wav.size},"extracted_file":"$extracted"},
         "transcript":"A 68-year-old man with end-stage kidney disease missed two dialysis sessions and now feels weak, with a slow pulse of 42 and peaked T waves on the ECG. His potassium is 7.1 mmol/L.",
         "investigations":[
           {"title":"ECG","body":"Peaked T waves, widened QRS, rate 42/min."},
           {"title":"Serum potassium","body":"7.1 mmol/L (reference 3.5-5.1)."},
           {"title":"Arterial blood gas","body":"pH 7.21, bicarbonate 14 mmol/L."},
           {"title":"Chest X-ray","body":"Mild pulmonary oedema."}],
         "steps":[{"n":1,"title":"Question",
           "question":"What is the most appropriate immediate treatment?",
           "options":["Intravenous calcium gluconate","Oral potassium",
                      "Beta blocker","Reassurance and discharge"],
           "correct_index":0,
           "why":"Calcium stabilises the cardiac membrane in life-threatening hyperkalaemia while potassium is shifted and removed.",
           "points":100}],
         "reveal":"Life-threatening hyperkalaemia: stabilise the membrane with calcium, shift potassium with insulin-dextrose, then remove it with dialysis.",
         "max_points":100,"investigation_cost":5}
        """.trimIndent()
    }

    private fun seedLibrary() {
        val repo = ToolsContentRepository(context)
        val titles = listOf(
            "Vomiting, Thirst and Deep Breathing" to "Endocrinology",
            "Crushing Chest Pain at Dawn" to "Cardiology",
            "Sudden Breathlessness After Hip Surgery" to "Pulmonology",
            "Fever, Headache and a Purple Rash" to "Infectious Diseases",
            "Headache and Swelling at 36 Weeks" to "Obstetrics",
            "A Hot Swollen Knee" to "Rheumatology"
        )
        val cases = titles.mapIndexed { i, (t, sp) -> caseJson(i + 1, t, sp) }
        val bundle = "{\"format_version\":\"1.0\",\"tool\":\"audio_cases\"," +
            "\"count\":200,\"cases\":[" + cases.joinToString(",") + "]}"
        val bundleFile = repo.localFile("tools/audio_cases/cases.json")
        bundleFile.parentFile?.mkdirs()
        bundleFile.writeText(bundle)
        val index = """
        {"format_version":"1.0","generated":"2026-12-12T00:00:00Z","tools":{
          "audio_cases":{"title_ar":"حالات سريرية صوتية","status":"live",
            "version":2,"case_count":200,
            "files":[{"id":"audio-cases-bundle",
                      "path":"tools/audio_cases/cases.json",
                      "sha256":"${ToolsContent.sha256Hex(bundle.toByteArray())}",
                      "size":${bundle.toByteArray().size}}]}}}
        """.trimIndent()
        val indexFile = File(repo.toolsDir(), "index.json")
        indexFile.parentFile?.mkdirs()
        indexFile.writeText(index)
    }

    private fun proofGame(): AudioCaseGame {
        seedLibrary()
        val case = ToolsContent.parseCase(
            caseJson(1, "Weakness and a Slow Pulse After Missed Dialysis", "Cardiology")
        ) ?: error("proof case did not parse")
        return AudioCaseGame(context, ToolsContentRepository(context), case)
    }

    @Test
    fun audio_list() {
        seedLibrary()
        composeRule.setContent {
            WataniTheme(mode = ThemeMode.LIGHT) {
                ProofRoot { AudioCasesToolScreen(onBack = {}, onOpenMistakes = {}) }
            }
        }
        // Owner screenshot card 2026-12-13, verbatim: title tops
        // unshaved, «100 نقطة» whole, audio line whole.
        // Lazy list: the card may not be composed yet on a slower
        // runner — swipe until it exists, then scroll it into view.
        var swipes = 0
        while (composeRule.onAllNodesWithText(
                "Vomiting, Thirst and Deep Breathing",
                substring = true, useUnmergedTree = true
            ).fetchSemanticsNodes().isEmpty() && swipes < 6
        ) {
            composeRule.onRoot().performTouchInput { swipeUp() }
            composeRule.waitForIdle()
            swipes++
        }
        composeRule.onNodeWithText("Vomiting, Thirst and Deep Breathing", substring = true, useUnmergedTree = true)
            .performScrollTo()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Vomiting, Thirst and Deep Breathing", substring = true, useUnmergedTree = true)
            .assertIsDisplayed()
        // Several cards carry «100 نقطة» and the first in the tree
        // can sit off-screen on phone: scroll it into view first.
        composeRule.onAllNodesWithText("100 نقطة", substring = true)
            .onFirst().performScrollTo()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("100 نقطة", substring = true)
            .onFirst().assertIsDisplayed()
        shoot("audio_list")
    }

    @Test
    fun audio_case_player() {
        val game = proofGame()
        composeRule.setContent {
            WataniTheme(mode = ThemeMode.LIGHT) {
                ProofRoot {
                    AudioCasePlayScreen(
                        theme = appToolTheme(), game = game,
                        onExitToList = {}, onOpenMistakes = {}
                    )
                }
            }
        }
        shoot("audio_case_player")
    }

    @Test
    fun audio_investigations() {
        val game = proofGame()
        game.requestInvestigation(0)
        game.requestInvestigation(1)
        game.goToStage(AudioStage.INVESTIGATIONS)
        composeRule.setContent {
            WataniTheme(mode = ThemeMode.LIGHT) {
                ProofRoot {
                    AudioCasePlayScreen(
                        theme = appToolTheme(), game = game,
                        onExitToList = {}, onOpenMistakes = {}
                    )
                }
            }
        }
        shoot("audio_investigations")
    }

    @Test
    fun audio_question() {
        val game = proofGame()
        game.requestInvestigation(0)
        game.goToStage(AudioStage.QUESTION)
        composeRule.setContent {
            WataniTheme(mode = ThemeMode.LIGHT) {
                ProofRoot {
                    AudioCasePlayScreen(
                        theme = appToolTheme(), game = game,
                        onExitToList = {}, onOpenMistakes = {}
                    )
                }
            }
        }
        shoot("audio_question")
    }

    @Test
    fun audio_result() {
        val game = proofGame()
        game.requestInvestigation(0)
        game.requestInvestigation(1)
        game.recordAnswer(0)
        game.finish()
        composeRule.setContent {
            WataniTheme(mode = ThemeMode.LIGHT) {
                ProofRoot {
                    AudioCasePlayScreen(
                        theme = appToolTheme(), game = game,
                        onExitToList = {}, onOpenMistakes = {}
                    )
                }
            }
        }
        shoot("audio_result")
    }

    @Test
    fun german_case_audio() {
        val repo = ToolsContentRepository(context)
        val wav = wavBytes()
        val sha = ToolsContent.sha256Hex(wav)
        val slice = File(repo.toolsDir(), "cases_de_audio/audio/vp-pt-0023.mp3")
        slice.parentFile?.mkdirs()
        slice.writeBytes(wav)
        val transcript = "Neugeborenes, sechs Tage alt, wird mit " +
            "generalisierten Krämpfen in die Notaufnahme gebracht. " +
            "Die Temperatur beträgt 37,8 Grad Celsius, der Blutdruck " +
            "140 zu 90, der Puls 104 pro Minute."
        val index = """
        {"format_version":"1.0","kind":"cases_de_audio","count":436,
         "bundles":[{"file":"bundle-01.mp3","bytes":19052064,"sha256":"aa"}],
         "cases":[{"id":"vp-pt-0023","title":"Neugeborenes mit Krämpfen",
                   "duration_sec":55.8,"byte_length":${wav.size},
                   "sha256":"$sha","narration_text":"$transcript",
                   "bundle":"bundle-01.mp3","byte_start":0}]}
        """.trimIndent()
        val indexFile = repo.localFile(ToolsContentRepository.GERMAN_AUDIO_INDEX_PATH)
        indexFile.parentFile?.mkdirs()
        indexFile.writeText(index)
        val caseItem = ClinicalCaseDto(
            id = "vp-pt-0023",
            title = "Neugeborenes (6 Tage) in die Notaufnahme gebracht " +
                "mit generalisierten Krämpfen",
            specialty = "الأطفال", source = null, sourceNote = null,
            difficulty = null,
            presentation = transcript,
            history = emptyList(), examinations = emptyList(),
            tests = emptyList(),
            diagnosisOptions = listOf("Hypoglykämie", "Meningitis"),
            correctDiagnosis = 0,
            explanation = "Erklärung.", learningPoints = emptyList(),
            xpReward = 10, schemaV2 = false, openingVignette = null,
            historyBank = null, criticalFacts = null,
            legacyPresentation = null
        )
        composeRule.setContent {
            WataniTheme(mode = ThemeMode.LIGHT) {
                ProofRoot {
                    CasePlayerScreen(caseItem = caseItem, onBack = {}, german = true)
                }
            }
        }
        // Owner order 2026-12-13: the German case text appears
        // ONCE (narration transcript), never duplicated as the
        // header presentation below it.
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("Neugeborenes, sechs Tage alt", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        val copies = composeRule
            .onAllNodesWithText("Neugeborenes, sechs Tage alt", substring = true)
            .fetchSemanticsNodes().size
        assert(copies == 1) { "German case text shown $copies times, expected once" }
        shoot("german_case_audio")
    }

    private companion object {
        const val SETTLE_MS = 2500L
    }
}
