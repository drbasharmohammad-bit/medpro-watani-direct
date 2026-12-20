package sy.medpro.watani.proofs1293

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import sy.medpro.watani.data.ManifestFileEntry
import sy.medpro.watani.data.QuestionDto
import sy.medpro.watani.data.QuizSectionSpan
import sy.medpro.watani.data.dawraSessionPath
import sy.medpro.watani.ui.home.FullDawraDetailScreen
import sy.medpro.watani.ui.home.FullDawraDetailState
import sy.medpro.watani.ui.home.FullDawraListScreen
import sy.medpro.watani.ui.home.FullDawraListState
import sy.medpro.watani.ui.home.UniversityTabContent
import sy.medpro.watani.ui.quiz.QuizScreen
import sy.medpro.watani.ui.quiz.SelfTestModePrefs
import sy.medpro.watani.ui.simulator.ExamSimulatorScreen
import sy.medpro.watani.data.NewToolKind
import sy.medpro.watani.data.ToolsContent
import sy.medpro.watani.data.ToolsContentRepository
import sy.medpro.watani.ui.newtools.AudioCasesToolScreen
import sy.medpro.watani.ui.library.PdfDashboardEditSurface
import sy.medpro.watani.ui.library.PersonalFilesScreen
import sy.medpro.watani.ui.theme.WataniTheme

/**
 * 1.2.93 visual proof (owner's three orders):
 * 1. A full dawra downloads BY ITSELF on open — animated
 *    progress bar with percentage, explicit retry on failure.
 * 2. Pull-to-refresh on the dawra screens.
 * 3. «اختبر نفسك» switch at the top of the full-dawra questions:
 *    ON hides the solution/explanation after answering, OFF
 *    reveals it immediately, and the choice is saved.
 * 4. The simulator setup offers subject + question type + time,
 *    and the sitting's question is the normal question card.
 */
@RunWith(AndroidJUnit4::class)
class Release1293ProofTest {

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

    private fun sessionFiles(name: String): Map<String, ManifestFileEntry> =
        mapOf(
            dawraSessionPath(name) to ManifestFileEntry(
                hash = "proof", size = 1024L, count = 240, version = "proof"
            )
        )

    @Test
    fun dawraAutoDownloadsWithProgressOnOpen() {
        val name = "أيار 2026"
        val path = dawraSessionPath(name)
        val requested = mutableListOf<String>()
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                FullDawraDetailScreen(
                    state = FullDawraDetailState(
                        dawraName = name,
                        inputs = emptyList(),
                        files = sessionFiles(name),
                        downloadedSections = emptyList(),
                        downloadingPaths = setOf(path),
                        downloadingProgress = mapOf(path to 0.45f)
                    ),
                    onDownloadSection = { p, _ -> requested += p },
                    onStart = {},
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()
        // The download started by itself on open — no tap at all.
        assertEquals(listOf(path), requested)
        composeRule.onNodeWithText("جارٍ تنزيل أسئلة دورة $name كاملة…")
            .assertIsDisplayed()
        composeRule.onNodeWithText("45%").assertIsDisplayed()
        shoot("1293_1_dawra_auto_download_progress.png")
    }

    @Test
    fun dawraAutoDownloadFailureShowsExplicitRetry() {
        val name = "أيار 2026"
        val path = dawraSessionPath(name)
        val requested = mutableListOf<String>()
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                FullDawraDetailScreen(
                    state = FullDawraDetailState(
                        dawraName = name,
                        inputs = emptyList(),
                        files = sessionFiles(name),
                        downloadedSections = emptyList(),
                        downloadingPaths = emptySet(),
                        downloadError = "فشل تحميل القسم — تحقق من الاتصال وحاول مجددًا."
                    ),
                    onDownloadSection = { p, _ -> requested += p },
                    onStart = {},
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()
        assertEquals(listOf(path), requested)
        composeRule.onNodeWithText("تعذّر تنزيل أسئلة دورة $name كاملة")
            .assertIsDisplayed()
        composeRule.onNodeWithText("إعادة تنزيل الدورة").assertIsDisplayed()
        shoot("1293_2_dawra_auto_download_retry.png")
        composeRule.onNodeWithText("إعادة تنزيل الدورة").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(path, path), requested)
    }

    @Test
    fun dawraListPullToRefresh() {
        var refreshes = 0
        val files = linkedMapOf(
            "dawrat_sessions/آب وتموز 2025.json" to 240,
            "dawrat_sessions/تشرين 2024.json" to 240,
            "dawrat_sessions/أيار 2024.json" to 240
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
                    onBack = {},
                    onRefresh = { refreshes++ }
                )
            }
        }
        composeRule.onNodeWithText("آب وتموز 2025").assertIsDisplayed()
        composeRule.onRoot().performTouchInput {
            swipe(
                start = Offset(center.x, center.y),
                end = Offset(center.x, center.y + 900f),
                durationMillis = 600
            )
        }
        composeRule.waitForIdle()
        assertTrue("pull-to-refresh must fire onRefresh", refreshes >= 1)
        shoot("1293_3_dawra_pull_refresh.png")
    }

    private fun proofQuestion(id: String, stem: String): QuestionDto = QuestionDto(
        id = id,
        text = stem,
        options = listOf("الإجابة الصحيحة", "خيار خاطئ أول", "خيار خاطئ ثانٍ"),
        optionLabels = null,
        correct = 0,
        correctIndices = listOf(0),
        explanation = "هذا هو شرح الحل الكامل للسؤال.",
        years = null,
        source = null,
        session = null,
        topics = null,
        free = null
    )

    @Test
    fun selfTestSwitchHidesThenRevealsSolution() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        SelfTestModePrefs.setEnabled(context, true)
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                QuizScreen(
                    title = "دورة أيار 2026",
                    questions = listOf(
                        proofQuestion("proof1293-q1", "سؤال الدورة الكاملة الأول؟"),
                        proofQuestion("proof1293-q2", "سؤال الدورة الكاملة الثاني؟")
                    ),
                    onBack = {},
                    sections = listOf(QuizSectionSpan("القلبية", 0, 2))
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("اختبر نفسك").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("مفتاح اختبر نفسك").assertIsOn()
        // Answer (wrong) — with the mode ON nothing is revealed:
        // no explanation button, accuracy hidden.
        composeRule.onNodeWithText("خيار خاطئ أول").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("إظهار الشرح").assertDoesNotExist()
        composeRule.onNodeWithText("الدقة مخفية بوضع اختبر نفسك").assertIsDisplayed()
        shoot("1293_4_self_test_on_hidden.png")
        // Turn it OFF from the top — the solution appears at once
        // and the choice is saved on the device.
        composeRule.onNodeWithContentDescription("مفتاح اختبر نفسك").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("مفتاح اختبر نفسك").assertIsOff()
        composeRule.onNodeWithText("إظهار الشرح").assertIsDisplayed()
        assertEquals(false, SelfTestModePrefs.isEnabled(context))
        shoot("1293_5_self_test_off_revealed.png")
    }

    @Test
    fun selfTestSwitchOnOrdinaryQuestionScreen() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        SelfTestModePrefs.setEnabled(context, true)
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                QuizScreen(
                    title = "القلبية",
                    questions = listOf(
                        proofQuestion("proof1293-ord1", "سؤال عادي من مادة القلبية؟")
                    ),
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("اختبر نفسك").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("مفتاح اختبر نفسك").assertIsOn()
        composeRule.onNodeWithText("خيار خاطئ أول").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("إظهار الشرح").assertDoesNotExist()
        shoot("1293_8_self_test_ordinary_screen.png")
        SelfTestModePrefs.setEnabled(context, false)
    }

    @Test
    fun audioCasesRepeatEntryShowsCasesFirstFrame() {
        // 1.2.93 flicker fix: seed one local case, parse it once
        // (fills the process cache), then a fresh entry must show
        // the case immediately — no empty/syncing blink — and
        // fast (measured, asserted under 2s on the emulator).
        val context = InstrumentationRegistry.getInstrumentation().targetContext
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
        val startedAt = System.currentTimeMillis()
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                AudioCasesToolScreen(onBack = {}, onOpenMistakes = {})
            }
        }
        composeRule.onNodeWithText("Crushing Chest Pain at Dawn", substring = true)
            .performScrollTo().assertIsDisplayed()
        val elapsed = System.currentTimeMillis() - startedAt
        assertTrue("repeat entry took ${elapsed}ms", elapsed < 2000)
        shoot("1293_9_audio_cases_no_flicker.png")
    }

    @Test
    fun personalFilesDrawerSectionListsSavedFiles() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dir = File(context.filesDir, "personal_pdfs")
        dir.mkdirs()
        File(dir, "proof1293.pdf").writeBytes(
            "%PDF-1.4 proof".toByteArray()
        )
        File(dir, "proof1293.title").writeText("ملخص القلبية — ملفي")
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                PersonalFilesScreen(onBack = {})
            }
        }
        composeRule.onNodeWithText("ملفاتي المفتوحة").assertIsDisplayed()
        composeRule.onNodeWithText("ملخص القلبية — ملفي")
            .assertIsDisplayed()
        shoot("1293_10_personal_files.png")
    }

    @Test
    fun dashboardDottedPenTypesSaveAndSideNav() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val pdf = File(context.cacheDir, "proof1293-dash.pdf")
        pdf.writeBytes("%PDF-1.4 proof".toByteArray())
        val bitmap = android.graphics.Bitmap.createBitmap(
            600, 850, android.graphics.Bitmap.Config.ARGB_8888
        ).apply { eraseColor(android.graphics.Color.WHITE) }
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                PdfDashboardEditSurface(
                    pdfFile = pdf,
                    title = "كتاب تجريبي بعنوان طويل للفحص",
                    initialPage = 0,
                    initialBitmap = bitmap,
                    totalPages = 3,
                    pageAspectFor = { 1.414f },
                    renderPageFast = { bitmap },
                    renderPageFull = { bitmap },
                    notesFor = { emptyList() },
                    onClose = {}
                )
            }
        }
        composeRule.waitForIdle()
        // Reading is the first surface: dotted dashboard, small
        // edge bar (edit / text-select / classic), side nav.
        composeRule.onNodeWithText("✎ تعديل").assertIsDisplayed()
        composeRule.onNodeWithText("تظليل نص").assertIsDisplayed()
        composeRule.onNodeWithText("أدوات القراءة").assertIsDisplayed()
        shoot("1293_11a_dashboard_reading_first.png")
        composeRule.onNodeWithText("✎ تعديل").performClick()
        composeRule.onNodeWithText("قلم").assertIsDisplayed()
        composeRule.onNodeWithText("رصاص").performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("فرشاة").performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("💾 حفظ التعديلات").performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithContentDescription("الصفحة التالية كبيرة")
            .assertIsDisplayed()
        composeRule.onNodeWithText("إخفاء إجابة").performScrollTo()
            .assertIsDisplayed()
        shoot("1293_11_dashboard_dotted_pens.png")
        // Reader audit paths: draw with pen, draw with pencil,
        // pan with the hand, undo, save, turn the page.
        composeRule.onNodeWithContentDescription("هامش الكتابة حول الصفحة")
            .performTouchInput {
                swipe(Offset(width * 0.3f, height * 0.4f),
                    Offset(width * 0.7f, height * 0.45f), 300)
            }
        composeRule.onNodeWithText("رصاص").performScrollTo().performClick()
        composeRule.onNodeWithContentDescription("هامش الكتابة حول الصفحة")
            .performTouchInput {
                swipe(Offset(width * 0.3f, height * 0.55f),
                    Offset(width * 0.65f, height * 0.6f), 300)
            }
        composeRule.onNodeWithText("يد").performScrollTo().performClick()
        composeRule.onNodeWithContentDescription("هامش الكتابة حول الصفحة")
            .performTouchInput {
                swipe(Offset(width * 0.5f, height * 0.5f),
                    Offset(width * 0.35f, height * 0.42f), 300)
            }
        shoot("1293_12_dashboard_draw_hand_pan.png")
        composeRule.onNodeWithText("تراجع").performScrollTo().performClick()
        composeRule.onNodeWithText("💾 حفظ التعديلات").performScrollTo()
            .performClick()
        composeRule.onNodeWithContentDescription("الصفحة التالية كبيرة")
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("صفحة 2 من 3", substring = true)
            .assertIsDisplayed()
        shoot("1293_13_dashboard_page2_save.png")
        // GoodNotes-matched tools + smoothness measurement:
        // ball pen, lasso select+move, paper template cycle,
        // timed hand-pan (no hang, no flicker path).
        composeRule.onNodeWithText("جاف").performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("تحديد").performScrollTo()
            .performClick()
        composeRule.onNodeWithContentDescription("هامش الكتابة حول الصفحة")
            .performTouchInput {
                swipe(Offset(width * 0.2f, height * 0.3f),
                    Offset(width * 0.8f, height * 0.7f), 300)
            }
        composeRule.onNodeWithText("ورق: منقط").performScrollTo()
            .performClick()
        composeRule.onNodeWithText("ورق: مربعات").performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("يد").performScrollTo().performClick()
        val panAt = System.currentTimeMillis()
        repeat(3) {
            composeRule.onNodeWithContentDescription(
                "هامش الكتابة حول الصفحة"
            ).performTouchInput {
                swipe(Offset(width * 0.6f, height * 0.6f),
                    Offset(width * 0.4f, height * 0.45f), 200)
            }
        }
        val panElapsed = System.currentTimeMillis() - panAt
        println("READER_PAN_ELAPSED_MS=" + panElapsed)
        assertTrue("reader pan took ${panElapsed}ms", panElapsed < 5000)
        val pinchAt = System.currentTimeMillis()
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
        val pinchElapsed = System.currentTimeMillis() - pinchAt
        println("READER_PINCH_ELAPSED_MS=" + pinchElapsed)
        assertTrue(
            "reader pinch took ${pinchElapsed}ms", pinchElapsed < 5000
        )
        shoot("1293_14_dashboard_lasso_paper_ball.png")
    }

    @Test
    fun importantSectionBesideUniversitiesAndWizariModels() {
        val files = mapOf(
            "dawrat_jami3at/damascus/القلبية.json" to ManifestFileEntry(
                hash = "proof", size = 1024L, count = 10, version = "proof"
            ),
            "dawrat_jami3at/watani_important/القلبية.json" to ManifestFileEntry(
                hash = "proof", size = 1024L, count = 10, version = "proof"
            )
        )
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                UniversityTabContent(files = files, onOpenUniversity = { _, _ -> })
            }
        }
        composeRule.onNodeWithText("دورات هامة للوطني").performScrollTo()
            .assertIsDisplayed()
        shoot("1293_15_important_beside_universities.png")
    }

    @Test
    fun wizariModelsSectionInNationalDawrat() {
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                FullDawraListScreen(
                    state = FullDawraListState(
                        inputs = emptyList(),
                        loading = false,
                        files = mapOf(
                            "dawrat_sessions/نماذج وزارية.json" to
                                ManifestFileEntry(
                                    hash = "proof", size = 1024L,
                                    count = 240, version = "proof"
                                ),
                            "dawrat_sessions/أيار 2026.json" to
                                ManifestFileEntry(
                                    hash = "proof", size = 1024L,
                                    count = 240, version = "proof"
                                )
                        )
                    ),
                    onDawraClick = {},
                    onBack = {}
                )
            }
        }
        // Header + the model row itself both carry the name.
        assertTrue(
            composeRule.onAllNodesWithText("نماذج وزارية", substring = true)
                .fetchSemanticsNodes().size >= 2
        )
        shoot("1293_16_wizari_models.png")
    }

    @Test
    fun simulatorSetupOffersSubjectTypeAndTime() {
        composeRule.setContent {
            WataniTheme(darkTheme = false) {
                ExamSimulatorScreen(onBack = {})
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("نوع الأسئلة:").assertIsDisplayed()
        composeRule.onNodeWithText("أسئلة الوطني").assertIsDisplayed()
        composeRule.onNodeWithText("أسئلة داعمة").assertIsDisplayed()
        composeRule.onNodeWithText("الوقت:").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("60 دقيقة").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("المادة:").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("كل المواد").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("القلبية").performScrollTo().assertIsDisplayed()
        shoot("1293_6_simulator_choices.png")
        // Pick a subject and a time, then start: the sitting's
        // question is the normal question card (subject label +
        // options, solution hidden).
        composeRule.onNodeWithText("القلبية").performScrollTo().performClick()
        composeRule.onNodeWithText("60 دقيقة").performScrollTo().performClick()
        composeRule.waitForIdle()
        val startAt = System.currentTimeMillis()
        composeRule.onNodeWithText("بدء الامتحان التجريبي الآن").performClick()
        composeRule.waitUntil(timeoutMillis = 15000) {
            composeRule.onAllNodes(
                androidx.compose.ui.test.hasText("الزمن المتبقي:", substring = true)
            ).fetchSemanticsNodes().isNotEmpty()
        }
        val startElapsed = System.currentTimeMillis() - startAt
        println("EXAM_START_ELAPSED_MS=" + startElapsed)
        assertTrue(
            "exam start took ${startElapsed}ms",
            startElapsed < 10000
        )
        shoot("1293_7_simulator_normal_question_card.png")
    }
}
