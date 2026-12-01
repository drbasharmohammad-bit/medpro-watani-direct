package sy.medpro.watani.ui.quiz

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import sy.medpro.watani.data.UworldEnrichDto
import sy.medpro.watani.data.UworldImageDto

/**
 * The 1.2.65 figure-placement rule (the doctor's order): a figure the
 * question itself carries (stem/attached) belongs to the question area
 * BEFORE answering; a pure explanation figure stays in the explanation.
 * These tests pin the partition itself, then replay it over the REAL
 * published enrichment record of UW-2025-CARD-001 — a stem-image
 * question restored to the bank on 1 Dec 2026 — parsed with the app's
 * own model classes, so the data-to-code path is covered end to end.
 */
class QuestionFiguresPartitionTest {

    private fun img(file: String?, position: String?) =
        UworldImageDto(file = file, position = position, w = 100, h = 50)

    @Test
    fun stemAndAttachedGoToTheQuestionAreaInRecordOrder() {
        val enrich = UworldEnrichDto(
            stats = null,
            images = listOf(
                img("a.webp", "explanation"),
                img("b.webp", "stem"),
                img("c.webp", "explanation"),
                img("d.webp", "attached")
            )
        )
        assertEquals(listOf("b.webp", "d.webp"), questionAreaFigureFiles(enrich))
        assertEquals(listOf("a.webp", "c.webp"), explanationFigureFiles(enrich))
    }

    @Test
    fun explanationOnlyRecordLeavesTheQuestionAreaEmpty() {
        val enrich = UworldEnrichDto(
            stats = null,
            images = listOf(img("a.webp", "explanation"), img("b.webp", "explanation"))
        )
        assertTrue(questionAreaFigureFiles(enrich).isEmpty())
        assertEquals(listOf("a.webp", "b.webp"), explanationFigureFiles(enrich))
    }

    @Test
    fun nullAndImagelessRecordsProduceNoFigures() {
        assertTrue(questionAreaFigureFiles(null).isEmpty())
        assertTrue(explanationFigureFiles(null).isEmpty())
        val empty = UworldEnrichDto(stats = null, images = null)
        assertTrue(questionAreaFigureFiles(empty).isEmpty())
        assertTrue(explanationFigureFiles(empty).isEmpty())
    }

    @Test
    fun blankFilesDuplicatesAndUnknownPositionsAreDropped() {
        val enrich = UworldEnrichDto(
            stats = null,
            images = listOf(
                img(null, "stem"),
                img("", "attached"),
                img("  ", "explanation"),
                img("x.webp", "stem"),
                img("x.webp", "stem"),
                img("v.mp4", "video")
            )
        )
        assertEquals(listOf("x.webp"), questionAreaFigureFiles(enrich))
        assertTrue(explanationFigureFiles(enrich).isEmpty())
    }

    /** The real record, byte for byte as published in
     * uwenrich/القلبية.json after the 1 Dec 2026 restoration: the
     * question's ECG strip (20551.webp, stem) is what the stem's
     * bradycardia case is solved from, 19778.webp is attached, and
     * three figures belong to the explanation. */
    @Test
    fun restoredStemQuestionRecordPartitionsAsPublished() {
        val moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()
        val record = moshi.adapter(UworldEnrichDto::class.java).fromJson(REAL_RECORD_JSON)!!
        assertEquals(5071, record.stats?.peopleTaken)
        assertEquals(
            listOf("20551.webp", "19778.webp"),
            questionAreaFigureFiles(record)
        )
        assertEquals(
            listOf("20837.webp", "19810.webp", "19534.webp"),
            explanationFigureFiles(record)
        )
    }

    private companion object {
        const val REAL_RECORD_JSON = """{"stats": {"people_taken": 5071, "correct_taken": 3195, "percent_correct": 63.0, "choice_percents": [6, 4""" +
            """, 63, 11, 17], "difficulty": "medium"}, "images": [{"file": "20551.webp", "position": "stem", "w": 1200, """ +
            """"h": 189}, {"file": "20837.webp", "position": "explanation", "w": 700, "h": 515}, {"file": "19810.webp", """ +
            """"position": "explanation", "w": 1200, "h": 480}, {"file": "19534.webp", "position": "explanation", "w": 1""" +
            """200, "h": 1063}, {"file": "19778.webp", "position": "attached", "w": 700, "h": 515}]}"""
    }
}
