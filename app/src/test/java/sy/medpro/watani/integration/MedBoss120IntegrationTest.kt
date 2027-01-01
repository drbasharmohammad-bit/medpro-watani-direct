package sy.medpro.watani.integration

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import sy.medpro.watani.data.MedBossRef
import sy.medpro.watani.ui.viewmodel.MainViewModel
import sy.medpro.watani.ui.viewmodel.MedBossDownloadState
import sy.medpro.watani.ui.viewmodel.downloadMedBossBookOffline
import sy.medpro.watani.ui.viewmodel.resolveMedBossQuestions
import sy.medpro.watani.ui.viewmodel.startMedBossBookDownload

/**
 * 1.2.120 — المالك: «التحميل بقسم MEDBOSS مو شغال وفي بطء
 * بالتنقل». كتاب واحد نسخته الأوفلاين 12–95 ملفاً مرجعياً
 * بمجموع 27–148 ميغا؛ المسار القديم حمّلها واحداً واحداً،
 * وفكّ تشفير كل ملف محلي ليثبت وجوده، وقطع كل ملف عند
 * 120 ثانية، ومات التحميل بمغادرة الشاشة. هذا الاختبار يمشي
 * مسار الطالب على كاش محلي كامل: تحميل المادة يكتمل فوراً
 * بتقدم حقيقي بالملفات والبايتات، حالة التحميل تعيش في
 * الـViewModel وتنتهي مكتملة، وحل أسئلة البورد يعمل مرتين
 * (الثانية من ذاكرة التحليل) بالنتيجة نفسها.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w800dp-h2400dp")
class MedBoss120IntegrationTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() {
        IntegrationTestSupport.ensureFirebaseApp(context)
        IntegrationTestSupport.clearLocalState(context)
    }

    private fun seedPack() {
        IntegrationTestSupport.seedSection(
            context, "medboss/index.json",
            """
            {"version":"t","series":[
              {"key":"medboss","label":"MedBoss","books":[
                {"subject":"الدموية","file":"medboss/medboss/hematology.json",
                 "topics_count":1,
                 "counts":{"national":0,"damascus":0,"others":0,"board":1}}]},
              {"key":"miniboss","label":"MiniBoss","books":[
                {"subject":"القلبية","placeholder":true}]}
            ]}
            """.trimIndent()
        )
        IntegrationTestSupport.seedSection(
            context, "medboss/medboss/hematology.json",
            """
            {"series":"medboss","subject":"الدموية","topics":[
              {"order":1,"title":"فقر الدم",
               "counts":{"national":0,"damascus":0,"others":0,"board":1},
               "refs":{"board":[{"id":"b1","file":"medboss/board/internal.json"}]}}
            ]}
            """.trimIndent()
        )
        IntegrationTestSupport.seedSection(
            context, "medboss/board/internal.json",
            """
            {"section":"بورد داخلية","count":1,"questions":[
              {"id":"b1","text":"سؤال بورد عن فقر الدم؟",
               "options":["خيار صحيح","خيار خاطئ"],
               "optionLabels":["أ","ب"],"correct":0,
               "correctIndices":[0],"explanation":"شرح",
               "classification":"بورد","section":"بورد داخلية",
               "title":"فقر الدم"}]}
            """.trimIndent()
        )
    }

    @Test
    fun downloadBook_allLocal_completesWithRealProgress() {
        seedPack()
        val viewModel = MainViewModel(context as Application)
        var lastDone = -1
        var lastTotal = -1
        var lastBytes = -1L
        val failed = runBlocking {
            viewModel.downloadMedBossBookOffline(
                "medboss/medboss/hematology.json"
            ) { progress ->
                lastDone = progress.doneFiles
                lastTotal = progress.totalFiles
                lastBytes = progress.doneBytes
            }
        }
        assertEquals("failed files", 0, failed)
        assertEquals("book + board file", 2, lastTotal)
        assertEquals("both landed", 2, lastDone)
        assertTrue("byte progress is real", lastBytes > 0L)
    }

    @Test
    fun startDownload_stateLivesInViewModel_andFinishes() {
        seedPack()
        val viewModel = MainViewModel(context as Application)
        viewModel.startMedBossBookDownload("medboss/medboss/hematology.json")
        val deadline = System.currentTimeMillis() + 15_000L
        var state = MedBossDownloadState.states.value[
            "medboss/medboss/hematology.json"
        ]
        while (state?.finished != true &&
            System.currentTimeMillis() < deadline
        ) {
            // viewModelScope rides the main looper, paused under
            // Robolectric until idled.
            org.robolectric.Shadows.shadowOf(
                android.os.Looper.getMainLooper()
            ).idle()
            Thread.sleep(50L)
            state = MedBossDownloadState.states.value[
                "medboss/medboss/hematology.json"
            ]
        }
        assertTrue("download finished", state?.finished == true)
        assertEquals("no failed files", 0, state?.failedFiles)
        assertEquals("all files done", state?.totalFiles, state?.doneFiles)
    }

    @Test
    fun resolveBoardQuestions_twice_sameResultFromCache() {
        seedPack()
        val viewModel = MainViewModel(context as Application)
        val refs = listOf(MedBossRef("b1", "medboss/board/internal.json"))
        val first = runBlocking { viewModel.resolveMedBossQuestions(refs) }
        val second = runBlocking { viewModel.resolveMedBossQuestions(refs) }
        assertEquals(1, first.size)
        assertEquals(first.map { it.id }, second.map { it.id })
        assertEquals("سؤال بورد عن فقر الدم؟", second.first().text)
    }
}
