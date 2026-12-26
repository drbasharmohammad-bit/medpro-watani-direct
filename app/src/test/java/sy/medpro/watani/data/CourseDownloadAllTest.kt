package sy.medpro.watani.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** «تحميل الكل» + تنبيه الأسئلة الجديدة + حفظ التقدم عند التحديث. */
class CourseDownloadAllTest {

    private fun entry(count: Int, hash: String = "h$count") =
        ManifestFileEntry(hash = hash, size = 1000L, count = count, version = "v")

    private fun downloaded(path: String, count: Int, hash: String = "h$count") =
        DownloadedSectionEntity(path, "v", hash, count, 1L)

    @Test
    fun courseFilePathShapes() {
        assertTrue(isCourseFilePath("questions/القلبية.json"))
        assertTrue(isCourseFilePath("dawrat_jami3at/damascus/أذنية.json"))
        assertTrue(isCourseFilePath("dawrat_jami3at/important/أذنية.json"))
        // توأم السنوات ليس ملفاً مستقلاً: يسحبه تحميل المادة.
        assertFalse(isCourseFilePath("dawrat_jami3at/damascus_years/أذنية.json"))
        assertFalse(isCourseFilePath("dawrat_jami3at/doctorate/أذنية.json"))
        assertFalse(isCourseFilePath("uworld/القلبية.json"))
        assertFalse(isCourseFilePath("questions_en/القلبية.json"))
        assertFalse(isCourseFilePath("dawrat_sessions/2026.json"))
        assertFalse(isCourseFilePath("explanations/القلبية.json"))
    }

    @Test
    fun displayNameNamesSubjectAndUniversity() {
        assertEquals(
            "أذنية — جامعة دمشق",
            courseFileDisplayName("dawrat_jami3at/damascus/أذنية.json")
        )
        assertEquals("القلبية", courseFileDisplayName("questions/القلبية.json"))
    }

    @Test
    fun planDownloadsMissingAndStaleOnly() {
        val files = mapOf(
            "questions/القلبية.json" to entry(100),
            "questions/الأذنية.json" to entry(120),
            "dawrat_jami3at/damascus/أذنية.json" to entry(200),
            "dawrat_jami3at/damascus_years/أذنية.json" to entry(200),
            "dawrat_jami3at/aleppo/قلبية.json" to entry(90)
        )
        val onDevice = listOf(
            downloaded("questions/القلبية.json", 100),
            downloaded("questions/الأذنية.json", 100, hash = "old"),
            downloaded("dawrat_jami3at/damascus/أذنية.json", 200)
            // توأم السنوات غائب: المادة غير مكتملة فتنزل زوجاً.
        )
        val plan = planCourseDownloads(files, onDevice) { it != "dawrat_jami3at/aleppo/قلبية.json" }
        assertEquals(
            listOf("dawrat_jami3at/damascus/أذنية.json", "questions/الأذنية.json"),
            plan.toDownload
        )
        assertEquals(1, plan.alreadyCurrent)
        assertEquals(1, plan.lockedSkipped)
    }

    @Test
    fun noticesForCountIncreaseAndHashCorrectionOnDownloadedFiles() {
        val files = mapOf(
            "dawrat_jami3at/damascus/أذنية.json" to entry(230),
            "dawrat_jami3at/damascus_years/أذنية.json" to entry(230),
            "questions/القلبية.json" to entry(100, hash = "corrected"),
            "questions/الجلدية.json" to entry(80)
        )
        val onDevice = listOf(
            downloaded("dawrat_jami3at/damascus/أذنية.json", 200),
            downloaded("dawrat_jami3at/damascus_years/أذنية.json", 200),
            // تصحيح بنفس العدد وتغيّر البصمة: تنبيه تحديث.
            downloaded("questions/القلبية.json", 100, hash = "old")
            // الجلدية غير محمّلة: لا تنبيه.
        )
        val notices = detectCourseUpdateNotices(files, onDevice)
        assertEquals(2, notices.size)
        val ent = notices.first { it.path == "dawrat_jami3at/damascus/أذنية.json" }
        assertEquals("أذنية — جامعة دمشق", ent.displayName)
        assertEquals(30, ent.addedCount)
        val cardio = notices.first { it.path == "questions/القلبية.json" }
        assertEquals(0, cardio.addedCount)
        assertTrue(cardio.changedOnly)
    }

    @Test
    fun updateRemovingQuestionPreservesStudentAnswers() {
        val stored = QuizProgress(
            answers = mapOf("id:1" to 2, "id:removed" to 0),
            ruledOut = mapOf("id:removed" to setOf(1), "id:1" to setOf(3))
        )
        // بعد التحديث: id:removed غائب، والطالب ألغى شطب id:1.
        val current = QuizProgress(
            answers = mapOf("id:1" to 2, "id:new" to 4),
            ruledOut = emptyMap()
        )
        val merged = QuizProgressBook.mergePreservingAbsent(
            stored, current, presentQuestionKeys = setOf("id:1", "id:new")
        )
        // جواب السؤال المحذوف محفوظ ويعود إن عاد السؤال.
        assertEquals(0, merged.answers["id:removed"])
        assertEquals(4, merged.answers["id:new"])
        assertEquals(setOf(1), merged.ruledOut["id:removed"])
        // إلغاء شطب سؤال حاضر يبقى نافذاً.
        assertFalse(merged.ruledOut.containsKey("id:1"))
    }
}
