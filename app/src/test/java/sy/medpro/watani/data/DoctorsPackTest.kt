package sy.medpro.watani.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * «حسب الدكاترة» (1.2.108, DOCTORS_CLASSIFICATION_1_2_108):
 * the Damascus doctors pack rides the same ParallelEnvelope
 * with doctor/course/order/zubda added; the old packs parse
 * unchanged without them; doctors group per subject in pack
 * order (course newest first, file order inside a course);
 * the conversion carries zubda and the course tag the quiz
 * card displays. The bundled-asset assertions engage once
 * damascus_doctors.json and DOCTORS_COUNT land from the data
 * build — before that they assert the honest empty state, so
 * CI is green and truthful on both sides of the data drop.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DoctorsPackTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    // Course/order/zubda ride ParallelQuestionDto.copy at each
    // call site, keeping this fixture builder to three inputs.
    private fun question(
        id: String,
        subject: String,
        doctor: String?
    ) = ParallelQuestionDto(
        id = id,
        subject = subject,
        topic = doctor,
        stem = "نص السؤال $id",
        options = listOf("أ", "ب", "ج", "د"),
        correct = 0,
        explanation = "شرح $id",
        doctor = doctor
    )

    // Pack order: subject -> doctor -> course newest first ->
    // position inside the course file.
    private val pack = listOf(
        question("D1", "الصدرية", "أ.د. حسام البردان")
            .copy(course = "2026", order = 1, zubda = "زبدة 1"),
        question("D2", "الصدرية", "أ.د. حسام البردان")
            .copy(course = "2026", order = 2),
        question("D3", "الصدرية", "أ.د. حسام البردان")
            .copy(course = "دورة 2024", order = 5, zubda = "زبدة 3"),
        question("D4", "الصدرية", "أ.د. عمار الزين")
            .copy(course = "2025", order = 1),
        question("D5", "أذنية", "د. طبيب أذنية")
            .copy(course = "2026", order = 1),
        question("D6", "الصدرية", null)
            .copy(course = "2026", order = 9)
    )

    @Test
    fun doctorsGroupPerSubjectInPackOrderWithRealCounts() {
        assertEquals(
            listOf("أ.د. حسام البردان" to 3, "أ.د. عمار الزين" to 1),
            doctorsFor(pack, "الصدرية")
        )
        // The unattributed question belongs to no doctor.
        assertEquals(4, doctorsFor(pack, "الصدرية").sumOf { it.second })
        // A subject with no attributed doctors: no chip.
        assertTrue(doctorsFor(pack, "القلبية").isEmpty())
    }

    @Test
    fun subjectNameVariantsResolveToThePackSubject() {
        // Damascus file name vs bank subject name, both ways.
        assertEquals(
            listOf("د. طبيب أذنية" to 1),
            doctorsFor(pack, "الأذنية")
        )
        assertEquals(doctorsSubjectKey("أذنية"), doctorsSubjectKey("الأذنية"))
        assertEquals(doctorsSubjectKey("أمراض الصدر"), doctorsSubjectKey("الصدرية"))
        assertEquals(doctorsSubjectKey("طب التوليد"), doctorsSubjectKey("التوليد"))
    }

    @Test
    fun doctorQuestionsKeepCourseNewestFirstAndFileOrder() {
        val questions = doctorQuestionsFor(pack, "الصدرية", "أ.د. حسام البردان")
        assertEquals(listOf("D1", "D2", "D3"), questions.map { it.id })
        assertEquals(listOf("2026", "2026", "دورة 2024"), questions.map { it.course })
        assertEquals(listOf(1, 2, 5), questions.map { it.order })
        assertTrue(doctorQuestionsFor(pack, "الصدرية", "د. غير موجود").isEmpty())
    }

    @Test
    fun conversionCarriesZubdaAndTheDisplayedCourseTag() {
        val dto = pack[0].toImportantQuestionDto()
        assertEquals("زبدة 1", dto.zubda)
        // session is the chip the quiz card displays; a bare
        // year gains the «دورة» word, a named course keeps its.
        assertEquals("دورة 2026", dto.session)
        assertEquals("دورة 2024", pack[2].toImportantQuestionDto().session)
        assertNull(pack[3].toImportantQuestionDto().zubda)
        assertEquals(listOf(dto.correct), getCorrectIndices(dto, dto.options).map { it as Any })
    }

    @Test
    fun envelopeParsesDoctorsFieldsAndOldPacksUnchanged() {
        val moshi = sy.medpro.watani.security.NetworkFactory.moshi
        val doctorsJson = """
            {"version":1,"count":1,"questions":[
              {"id":"X1","subject":"الصدرية","topic":"أ.د. حسام البردان",
               "stem":"سؤال","options":["أ","ب"],"correct":1,
               "explanation":"شرح","doctor":"أ.د. حسام البردان",
               "course":"2024","order":7,"zubda":"الزبدة"}]}
        """.trimIndent()
        val parsed = moshi.adapter(ParallelEnvelope::class.java)
            .fromJson(doctorsJson)?.usableQuestions().orEmpty()
        assertEquals(1, parsed.size)
        assertEquals("أ.د. حسام البردان", parsed[0].doctorName())
        assertEquals("دورة 2024", parsed[0].courseTag())
        assertEquals(7, parsed[0].order)
        assertEquals("الزبدة", parsed[0].toImportantQuestionDto().zubda)

        // A pre-1.2.108 pack question (no new fields) parses
        // with them null and converts exactly as before.
        val oldJson = """
            {"version":1,"count":1,"questions":[
              {"id":"Y1","subject":"التوليد","topic":"موضوع",
               "stem":"سؤال","options":["أ","ب"],"correct":0,
               "explanation":"شرح"}]}
        """.trimIndent()
        val old = moshi.adapter(ParallelEnvelope::class.java)
            .fromJson(oldJson)?.usableQuestions().orEmpty()
        assertEquals(1, old.size)
        assertNull(old[0].doctor)
        assertNull(old[0].courseTag())
        assertNull(old[0].toImportantQuestionDto().session)
        assertNull(old[0].toImportantQuestionDto().zubda)
    }

    @Test
    fun bundledDoctorsPackMatchesItsDeclaredCountOnceLanded() {
        val questions = ImportantPacks.doctors(context)
        if (ImportantPacks.DOCTORS_COUNT > 0) {
            // Data build landed: the real pack, whole and unique.
            assertEquals(ImportantPacks.DOCTORS_COUNT, questions.size)
            assertEquals(questions.size, questions.map { it.id }.toSet().size)
            assertTrue(questions.all { it.doctorName() != null })
            assertTrue(questions.all { it.courseTag() != null })
        } else {
            // Before the data drop the asset is absent and the
            // loader yields empty (chip hidden, never a crash) —
            // or the asset landed first and only the count
            // constant still awaits the data report.
            assertTrue(questions.isEmpty() || questions.all { it.doctorName() != null })
        }
    }
}
