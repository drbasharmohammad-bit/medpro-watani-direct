package sy.medpro.watani.data

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * Crash fix 1.2.75, Bug 3 (OutOfMemoryError in
 * `WataniRepository.stageSectionDownload`): the streaming section
 * verifier. The old count check did `tempFile.readText()` — the
 * whole section JSON as one String — just to count it; the
 * streaming verifier must accept exactly the files the String
 * verifier accepts (parity battery) and reject exactly the ones
 * it rejects, while never loading the file whole. The no-whole-
 * file-read property is structural (only [scanSectionFile] reads
 * the file, through Moshi's streaming [JsonReader], one buffer
 * at a time) plus the large-file test below, which the old
 * readText path could only pass by materializing the file.
 */
class SectionStreamingCountTest {

    private val moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()

    @Test
    fun streamingCountsLargeSubjectFile() {
        // 20,000 questions ≈ 1.5 MB of JSON: the streaming path
        // must return the same count from the file directly.
        val json = subjectJson(LARGE_FILE_QUESTION_COUNT)
        val file = writeTempFile(json)
        assertEquals(
            LARGE_FILE_QUESTION_COUNT,
            SectionStreamingVerify.verifySectionCountFile("questions/a.json", file)
        )
        assertEquals(
            SectionVerification.verifySectionCount("questions/a.json", json, moshi),
            SectionStreamingVerify.verifySectionCountFile("questions/a.json", file)
        )
    }

    @Test
    fun streamingAgreesWithStringVerifierAcrossFamilies() {
        val cases = listOf(
            "questions/a.json" to subjectJson(2),
            "dawrat_jami3at/damascus_years/a.json" to yearsJson(2),
            "cases.json" to """{"version":"1","count":2,"cases":[{"id":"1"},{"id":"2"}]}""",
            "guide.json" to """{"version":"1","groups":[{"title":"g"},{"title":"h"}]}""",
            "osce_procedures.json" to """[{"id":"1"},{"id":"2"}]""",
            "dosing_drills.json" to """[{"id":"1"},{"id":"2"}]""",
            "dawrat_sessions/x.json" to """[{"id":"1"},{"id":"2"}]""",
            "concepts.json" to """{"version":"1","units":[{"id":"1"},{"id":"2"}]}""",
            "reverse.json" to """{"version":"1","count":2,"rounds":[{"id":"1"},{"id":"2"}]}""",
            "ddx.json" to """{"version":"1","count":2,"cases":[{"id":"1"},{"id":"2"}]}""",
            "auscultation.json" to """{"count":2,"clips":[{"id":"1"},{"id":"2"}]}""",
            "osce.json" to """{"version":"1","count":2,"stations":[{"id":"1"},{"id":"2"}]}""",
            "ecg.json" to """{"version":1,"patterns":[{"id":"1"}],"strips":[{"id":"1"},{"id":"2"}]}""",
            "ecg_ptbxl.json" to
                """{"version":1,"count":2,"diagnoses":[{"code":"NORM"}],
                    "strips":[{"id":"1"},{"id":"2"}]}""",
            // Regression (owner phone, 1.2.93): the supportive
            // pack downloaded to 100% then died as an unknown
            // family because this parity case was missing.
            "parallel_questions.json" to
                """{"version":1,"count":2,"questions":[
                    {"id":"PAR-1","subject":"القلبية","topic":"قصور القلب",
                     "stem":"سؤال","options":["أ","ب"],"correct":0,"explanation":"شرح"},
                    {"id":"PAR-2","subject":"القلبية","topic":"قصور القلب",
                     "stem":"سؤال","options":["أ","ب"],"correct":1,"explanation":"شرح"}]}""",
            "firstaid/unit.json" to """{"unit":{},"quiz":[{"id":"1"},{"id":"2"}]}""",
            "firstaid/banks_step2.json" to
                """{"version":"1","count":2,"tests":[{"test":"t","questions":[{"n":1},{"n":2}]}]}""",
            "firstaid/step1bank/index.json" to
                """{"version":"1","total":3,"subjects":[{"code":"a","count":1},{"code":"b","count":2}]}""",
            "firstaid/step1bank/links.json" to
                """{"version":"1","units":{"u":["q1","q2"]},"sections":{"s":["q3"]}}""",
            "firstaid/step2bank_links.json" to
                """{"version":"1","units":{"u":[{"id":"q1"}]},"sections":{"s":[{"id":"q2"},{"id":"q3"}]}}""",
            "firstaid/step1bank/an.json" to
                """{"version":"1","count":2,"questions":[{"id":"1"},{"id":"2"}]}""",
            "firstaid/index_step1.json" to
                """{"version":"1","count":2,"units":[{"id":"1"},{"id":"2"}]}""",
            "firstaid/integration.json" to
                """{"version":"1","count":2,"links":[{"topicAr":"a"},{"topicAr":"b"}]}""",
            "uwenrich/a.json" to """{"version":"1","count":2,"records":{"q1":{},"q2":{}}}""",
            "uworlden/a.json" to """{"version":"1","count":2,"records":{"q1":{},"q2":{}}}""",
            "explanations/index.json" to
                """{"files":{"a":{"count":1},"b":{"count":2}}}""",
            "explanations/a.json" to """[{"id":"1"},{"id":"2"}]"""
        )
        for ((path, json) in cases) {
            val file = writeTempFile(json)
            assertEquals(
                "streaming must agree with the String verifier for $path",
                SectionVerification.verifySectionCount(path, json, moshi),
                SectionStreamingVerify.verifySectionCountFile(path, file)
            )
        }
    }

    @Test
    fun streamingRejectsLyingCount() {
        val file = writeTempFile(subjectJson(2, declared = LYING_DECLARED_COUNT))
        try {
            SectionStreamingVerify.verifySectionCountFile("questions/a.json", file)
            fail("a lying declared count must fail")
        } catch (e: IllegalStateException) {
            assertTrue((e.message ?: "").contains(LYING_DECLARED_COUNT.toString()))
        }
    }

    @Test
    fun streamingRejectsEmptySubjectAndUnknownFamilyAndMalformedJson() {
        try {
            SectionStreamingVerify.verifySectionCountFile(
                "questions/a.json", writeTempFile(subjectJson(0))
            )
            fail("zero parsed questions must fail")
        } catch (e: IllegalStateException) {
            assertTrue((e.message ?: "").contains("0"))
        }
        try {
            SectionStreamingVerify.verifySectionCountFile(
                "brand_new_pack.json", writeTempFile(subjectJson(2))
            )
            fail("an unknown family must fail")
        } catch (e: IllegalStateException) {
            assertTrue((e.message ?: "").contains("عائلة ملف غير معروفة"))
        }
        try {
            SectionStreamingVerify.verifySectionCountFile(
                "questions/a.json", writeTempFile("""{"version":"1","count":2,"topics":[{""")
            )
            fail("malformed JSON must fail")
        } catch (e: IllegalStateException) {
            assertTrue((e.message ?: "").isNotEmpty())
        }
    }

    // ---------- helpers ----------

    private fun subjectJson(count: Int, declared: Int = count): String {
        val q = """{"id":"1","text":"t","options":["a","b"],"correct":0,"explanation":"e"}"""
        val questions = (1..count).joinToString(",") { q }
        return """{"version":"1","count":$declared,"topics":[{"id":"t","name":"x","questions":[$questions]}],"sessions":[]}"""
    }

    private fun yearsJson(count: Int): String {
        val q = """{"id":"1","text":"t","options":["a","b"],"correct":0,"explanation":"e"}"""
        val questions = (1..count).joinToString(",") { q }
        return """{"version":"1","count":$count,"years":[{"year":2026,"name":"y","questions":[$questions]}]}"""
    }

    private fun writeTempFile(json: String): File {
        val dir = Files.createTempDirectory("streaming1275").toFile()
        val file = File(dir, "section.json")
        file.writeText(json, Charsets.UTF_8)
        file.deleteOnExit()
        dir.deleteOnExit()
        return file
    }

    companion object {
        private const val LARGE_FILE_QUESTION_COUNT = 20000
        private const val LYING_DECLARED_COUNT = 5
    }
}
