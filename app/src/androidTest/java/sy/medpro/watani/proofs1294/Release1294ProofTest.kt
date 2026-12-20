package sy.medpro.watani.proofs1294

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipe
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import sy.medpro.watani.data.ConceptHighlightDto
import sy.medpro.watani.data.DownloadedSectionEntity
import sy.medpro.watani.data.ConceptSectionDto
import sy.medpro.watani.data.ConceptUnitDto
import sy.medpro.watani.data.ManifestFileEntry
import sy.medpro.watani.data.NewToolKind
import sy.medpro.watani.data.SectionCacheCrypto
import sy.medpro.watani.data.SectionStreamingVerify
import sy.medpro.watani.data.ToolsContent
import sy.medpro.watani.data.ToolsContentRepository
import sy.medpro.watani.data.WataniRepository
import sy.medpro.watani.ui.cases.GermanCasesScreen
import sy.medpro.watani.ui.concepts.ConceptUnitScreen
import sy.medpro.watani.ui.concepts.ConceptUnitsState
import sy.medpro.watani.ui.home.HomeDownloadState
import sy.medpro.watani.ui.home.UniversitySubjectsScreen
import sy.medpro.watani.ui.home.UniversitySubjectsState
import sy.medpro.watani.ui.home.UniversityTabContent
import sy.medpro.watani.ui.library.PdfDashboardEditSurface
import sy.medpro.watani.ui.newtools.AudioCasesToolScreen
import sy.medpro.watani.ui.simulator.ExamSimulatorScreen
import sy.medpro.watani.ui.theme.WataniTheme

/**
 * 1.2.94 proof (owner phone 1.2.93 verdict). SEEDED, disclosed:
 * the supportive pack, audio cases, German cases and concepts
 * unit are small seeded fixtures in the exact on-device shapes a
 * download lands in — the live server download itself (signed-in
 * device) stays for the owner's phone. What is real here: the
 * streaming verifier that rejected the supportive pack at 100%,
 * the simulator session + report explanation flow, the wizari
 * subject section navigation, the yellow highlight + badge
 * rendering, first-frame audio lists, and the reader surface.
 */
@RunWith(AndroidJUnit4::class)
class Release1294ProofTest {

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

    private fun supportivePack(): String {
        val questions = listOf(
            Triple("PAR-PROOF-1", "القلبية", "سؤال داعم تجريبي أول عن قصور القلب"),
            Triple("PAR-PROOF-2", "القلبية", "سؤال داعم تجريبي ثانٍ عن الذبحة"),
            Triple("PAR-PROOF-3", "القلبية", "سؤال داعم تجريبي ثالث عن النظم")
        ).joinToString(",") { (id, subject, stem) ->
            """{"id":"$id","subject":"$subject","topic":"إثبات","stem":"$stem",""" +
                """"options":["خيار أ","خيار ب","خيار ج","خيار د","خيار هـ"],""" +
                """"correct":0,"explanation":"شرح السؤال الداعم التجريبي الكامل"}"""
        }
        return """{"version":1,"count":3,"questions":[$questions]}"""
    }

    @Test
    fun supportivePackVerifiesSessionStartsReportExplanation() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        // The exact 1.2.93 phone failure: the staged pack reached
        // 100% then the streaming verifier rejected it as an
        // unknown family. It must now verify with its real count.
        val staged = File(context.cacheDir, "parallel-staged.json")
        staged.writeText(supportivePack())
        assertEquals(
            3,
            SectionStreamingVerify.verifySectionCountFile(
                "parallel_questions.json", staged
            )
        )
        // Land it as a completed download would (encrypted cache).
        val dir = File(context.filesDir, "sections_cache").apply { mkdirs() }
        SectionCacheCrypto.writeText(
            File(dir, "parallel_questions.json.json"), supportivePack()
        )
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                ExamSimulatorScreen(onBack = {})
            }
        }
        composeRule.onNodeWithText("أسئلة داعمة").performClick()
        composeRule.waitUntil(timeoutMillis = 15_000) {
            composeRule.onAllNodes(hasText("جاهزة على جهازك", substring = true))
                .fetchSemanticsNodes().isNotEmpty()
        }
        shoot("1294_1_supportive_ready.png")
composeRule.onNodeWithText("بدء الامتحان التجريبي الآن").performClick()
        composeRule.waitUntil(timeoutMillis = 15_000) {
            composeRule.onAllNodes(hasText("سؤال داعم تجريبي", substring = true))
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("الزمن المتبقي", substring = true)
            .assertIsDisplayed()
        shoot("1294_2_supportive_session.png")
        // Walk to the last question and finish into the report.
        repeat(2) {
composeRule.onNodeWithText("السؤال التالي").performClick()
            composeRule.waitForIdle()
        }
composeRule.onNodeWithText("إنهاء والتصحيح").performClick()
        composeRule.waitUntil(timeoutMillis = 15_000) {
            composeRule.onAllNodes(hasText("إظهار الشرح", substring = true))
                .fetchSemanticsNodes().isNotEmpty()
        }
        shoot("1294_3_report.png")
        composeRule.onAllNodesWithText("إظهار الشرح")[0].performScrollTo()
            .performClick()
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodes(
                hasText("شرح السؤال الداعم التجريبي الكامل", substring = true)
            ).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText(
            "شرح السؤال الداعم التجريبي الكامل", substring = true
        ).performScrollTo().assertIsDisplayed()
        shoot("1294_4_report_explanation.png")
    }

    @Test
    fun wizariSubjectsSectionOpensSubject() {
        val files = mapOf(
            "dawrat_jami3at/نماذج وزارية/القلبية.json" to ManifestFileEntry(
                hash = "proof", size = 1024L, count = 42, version = "proof"
            ),
            "dawrat_jami3at/نماذج وزارية/الهضمية والكبد.json" to ManifestFileEntry(
                hash = "proof", size = 1024L, count = 35, version = "proof"
            ),
            "dawrat_jami3at/damascus/القلبية.json" to ManifestFileEntry(
                hash = "proof", size = 1024L, count = 10, version = "proof"
            )
        )
        var openedKey by mutableStateOf<String?>(null)
        var openedSubject by mutableStateOf<String?>(null)
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                if (openedKey == null) {
                    UniversityTabContent(
                        files = files,
                        onOpenUniversity = { key, _ -> openedKey = key }
                    )
                } else {
                    UniversitySubjectsScreen(
                        state = UniversitySubjectsState(
                            universityName = "نماذج وزارية",
                            universityKey = "نماذج وزارية",
                            files = files,
                            downloads = HomeDownloadState(
                                downloadedSections = listOf(
                                    DownloadedSectionEntity(
                                        "dawrat_jami3at/نماذج وزارية/القلبية.json",
                                        "proof", "proof", 42, 1L
                                    ),
                                    DownloadedSectionEntity(
                                        "dawrat_jami3at/نماذج وزارية/الهضمية والكبد.json",
                                        "proof", "proof", 35, 1L
                                    )
                                ),
                                downloadingPaths = emptySet(),
                                downloadingProgress = emptyMap(),
                                bundleProgressByPath = emptyMap()
                            )
                        ),
                        onDownloadSection = { _, _ -> },
                        onOpenSubject = { path, name ->
                            openedSubject = "$path|$name"
                        },
                        onOpenYearsSubject = { _, _ -> },
                        onBack = {}
                    )
                }
            }
        }
        composeRule.onNodeWithText("نماذج وزارية").performScrollTo()
            .assertIsDisplayed()
        shoot("1294_5_wizari_section.png")
        composeRule.onNodeWithText("نماذج وزارية").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals("نماذج وزارية", openedKey)
        composeRule.onNodeWithText("القلبية").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("الهضمية والكبد").performScrollTo()
            .assertIsDisplayed()
        shoot("1294_6_wizari_subjects.png")
        composeRule.onAllNodesWithText("فتح القسم")[0].performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        assertTrue(
            "subject open: $openedSubject",
            openedSubject?.contains("نماذج وزارية/القلبية.json") == true
        )
    }

    @Test
    fun conceptsYellowHighlightBadgeFastEntry() {
        val unit = ConceptUnitDto(
            id = "proof1294-vf",
            subject = "القلبية",
            topic = "الرجفان البطيني",
            weight = 5,
            watani = 3,
            damascus = 0,
            explanation = listOf(
                ConceptSectionDto(
                    h = "العلاج الفوري",
                    body = "عند الرجفان البطيني العلاج هو الصدمة الكهربائية " +
                        "الفورية غير المتزامنة مع إنعاش قلبي رئوي عالي الجودة."
                )
            ),
            traps = emptyList(),
            selfTest = emptyList(),
            diffTable = null,
            crossLinks = emptyList(),
            mnemonic = null,
            highlights = listOf(
                ConceptHighlightDto(
                    text = "الصدمة الكهربائية الفورية غير المتزامنة",
                    qids = listOf("q1", "q2", "q3"),
                    wataniCount = 3,
                    lastCourse = "تشرين 2024"
                )
            )
        )
        val startedAt = System.currentTimeMillis()
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                ConceptUnitScreen(
                    unitId = unit.id!!,
                    onBack = {},
                    onOpenQuestionById = {},
                    preloadedState = ConceptUnitsState(
                        units = listOf(unit), loaded = true,
                        unitCount = 1, subjectCount = 1
                    )
                )
            }
        }
        composeRule.onAllNodesWithText("الرجفان البطيني", substring = true)[0]
            .assertIsDisplayed()
        val elapsed = System.currentTimeMillis() - startedAt
        println("CONCEPTS_ENTRY_ELAPSED_MS=" + elapsed)
        assertTrue("concepts entry took ${elapsed}ms", elapsed < 3000)
        composeRule.onNodeWithText("وطني ×3 — آخر دورة تشرين 2024", substring = true)
            .performScrollTo().assertIsDisplayed()
        shoot("1294_7_concepts_yellow_badge.png")
    }

    @Test
    fun audioEnglishGermanFirstFrameNoFlicker() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        // English: seed + warm the process cache (the drawer's
        // prewarm does this on the phone), entry must be instant.
        val repo = ToolsContentRepository(context)
        val case = """{"format_version":"1.0","tool":"audio_cases","id":"audio-01",
         "number":1,"slug":"proof-1","title":"Crushing Chest Pain at Dawn",
         "specialty":"Cardiology","intro":"Cardiology — English listening case.",
         "audio":{"file":"tools/audio_cases/audio/pack-01.mp3","sha256":"x",
                  "size":1,"duration_sec":59,"pack_offset":0,
                  "pack_length":1,"pack_sha256":"x","pack_size":1,
                  "extracted_file":"tools/audio_cases/audio/001-proof.mp3"},
         "transcript":"A man with crushing chest pain.",
         "investigations":[{"title":"ECG","body":"ST elevation."}],
         "steps":[{"n":1,"title":"Question","question":"Diagnosis?",
           "options":["STEMI","Reflux"],"correct_index":0,
           "why":"ST elevation.","points":100}],
         "reveal":"STEMI.","max_points":100,"investigation_cost":5}"""
        val bundle = "{\"format_version\":\"1.0\",\"tool\":\"audio_cases\"," +
            "\"count\":1,\"cases\":[" + case + "]}"
        val bundleFile = repo.localFile("tools/audio_cases/cases.json")
        bundleFile.parentFile?.mkdirs()
        bundleFile.writeText(bundle)
        val index = "{\"format_version\":\"1.0\",\"tools\":{" +
            "\"audio_cases\":{\"title_ar\":\"x\",\"status\":\"live\"," +
            "\"version\":2,\"case_count\":1,\"files\":[{" +
            "\"id\":\"b\",\"path\":\"tools/audio_cases/cases.json\"," +
            "\"sha256\":\"" + ToolsContent.sha256Hex(bundle.toByteArray()) +
            "\",\"size\":" + bundle.toByteArray().size + "}]}}}"
        File(repo.toolsDir(), "index.json").apply {
            parentFile?.mkdirs(); writeText(index)
        }
        assertEquals(1, repo.listLocalCases(NewToolKind.AUDIO_CASES).size)
        // German: seed the pack as downloaded and warm its cache.
        val germanPack = """{"version":1,"count":1,"cases":[{"id":"de-proof-1",""" +
            """"title":"Akuter Brustschmerz in der Nacht","specialty":"Kardiologie",""" +
            """"presentation":"Ein Mann mit Brustschmerz.",""" +
            """"diagnosisOptions":["STEMI","Reflux"],"correctDiagnosis":0,""" +
            """"explanation":"ST-Hebung."}]}"""
        val dir = File(context.filesDir, "sections_cache").apply { mkdirs() }
        SectionCacheCrypto.writeText(File(dir, "cases_de.json.json"), germanPack)
        runBlocking { WataniRepository(context).getCasesDeEnvelope() }
        assertTrue(WataniRepository.peekGermanCases()?.isNotEmpty() == true)

        var german by mutableStateOf(false)
        val startedAt = System.currentTimeMillis()
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                if (german) {
                    GermanCasesScreen(onBack = {})
                } else {
                    AudioCasesToolScreen(onBack = {}, onOpenMistakes = {})
                }
            }
        }
        composeRule.onNodeWithText("Crushing Chest Pain at Dawn", substring = true)
            .performScrollTo().assertIsDisplayed()
        val englishElapsed = System.currentTimeMillis() - startedAt
        println("AUDIO_EN_ENTRY_ELAPSED_MS=" + englishElapsed)
        assertTrue("english entry ${englishElapsed}ms", englishElapsed < 2000)
        shoot("1294_8_audio_english.png")
        val germanAt = System.currentTimeMillis()
        german = true
        composeRule.onNodeWithText("Akuter Brustschmerz", substring = true)
            .performScrollTo().assertIsDisplayed()
        val germanElapsed = System.currentTimeMillis() - germanAt
        println("AUDIO_DE_ENTRY_ELAPSED_MS=" + germanElapsed)
        assertTrue("german entry ${germanElapsed}ms", germanElapsed < 2000)
        shoot("1294_9_audio_german.png")
    }

    @Test
    fun readerReadingFirstEdgeBarPinchSelectSaveReopen() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val pdf = File(context.cacheDir, "proof1294-dash.pdf")
        pdf.writeBytes("%PDF-1.4 proof".toByteArray())
        val bitmap = Bitmap.createBitmap(
            600, 850, Bitmap.Config.ARGB_8888
        ).apply { eraseColor(android.graphics.Color.WHITE) }
        var textSelects = 0
        var reopened by mutableStateOf(0)
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                // Keyed by reopen count: a fresh surface instance
                // stands for closing and reopening the file.
                androidx.compose.runtime.key(reopened) {
                    PdfDashboardEditSurface(
                        pdfFile = pdf,
                        title = "كتاب القلبية الكامل للفحص النهائي",
                        initialPage = 0,
                        initialBitmap = bitmap,
                        totalPages = 3,
                        pageAspectFor = { 1.414f },
                        renderPageFast = { bitmap },
                        renderPageFull = { bitmap },
                        notesFor = { emptyList() },
                        onClose = {},
                        onTextSelect = { _, _, _ -> textSelects++ }
                    )
                }
            }
        }
        composeRule.waitForIdle()
        // First open IS the dotted dashboard in reading mode: the
        // edge bar (edit / text-select / classic) sits at the
        // screen edge, never floating over the page centre, and
        // the full title is shown unclipped.
        composeRule.onNodeWithText("كتاب القلبية الكامل للفحص النهائي")
            .assertIsDisplayed()
        val editBounds = composeRule.onNodeWithText("✎ تعديل")
            .fetchSemanticsNode().boundsInRoot
        val rootHeight = composeRule.onRoot().fetchSemanticsNode()
            .boundsInRoot.height
        assertTrue(
            "edit bar must hug the edge, top=${editBounds.top} of $rootHeight",
            editBounds.top > rootHeight * 0.55f
        )
        composeRule.onNodeWithText("تظليل نص").assertIsDisplayed()
        shoot("1294_10_reader_reading_first.png")
        // Two fingers pinch/pan in reading mode.
        composeRule.onNodeWithContentDescription("هامش الكتابة حول الصفحة")
            .performTouchInput {
                pinch(
                    Offset(width * 0.4f, height * 0.5f),
                    Offset(width * 0.25f, height * 0.5f),
                    Offset(width * 0.6f, height * 0.5f),
                    Offset(width * 0.8f, height * 0.5f),
                    300
                )
            }
        shoot("1294_11_reader_reading_pinch.png")
        // Direct text selection by press-drag in reading mode.
        composeRule.onNodeWithText("تظليل نص").performClick()
        composeRule.onNodeWithText("تظليل نص ✓").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("هامش الكتابة حول الصفحة")
            .performTouchInput {
                swipe(
                    Offset(width * 0.3f, height * 0.4f),
                    Offset(width * 0.7f, height * 0.42f), 400
                )
            }
        composeRule.waitForIdle()
        assertTrue("text select must fire, got $textSelects", textSelects >= 1)
        shoot("1294_12_reader_text_select.png")
        // Edit mode on the same surface: draw, pinch, save.
        composeRule.onNodeWithText("✎ تعديل").performClick()
        composeRule.onNodeWithText("قلم").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithContentDescription("هامش الكتابة حول الصفحة")
            .performTouchInput {
                swipe(
                    Offset(width * 0.3f, height * 0.45f),
                    Offset(width * 0.7f, height * 0.5f), 300
                )
            }
        composeRule.onNodeWithContentDescription("هامش الكتابة حول الصفحة")
            .performTouchInput {
                pinch(
                    Offset(width * 0.4f, height * 0.5f),
                    Offset(width * 0.25f, height * 0.5f),
                    Offset(width * 0.6f, height * 0.5f),
                    Offset(width * 0.8f, height * 0.5f),
                    300
                )
            }
        shoot("1294_13_reader_edit_draw_pinch.png")
        composeRule.onNodeWithText("💾 حفظ التعديلات").performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        // Reopen: reading dashboard again from the first frame.
        reopened++
        composeRule.waitForIdle()
        composeRule.onNodeWithText("✎ تعديل").assertIsDisplayed()
        composeRule.onNodeWithText("كتاب القلبية الكامل للفحص النهائي")
            .assertIsDisplayed()
        shoot("1294_14_reader_reopened.png")
    }
}
